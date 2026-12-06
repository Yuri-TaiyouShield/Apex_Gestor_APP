#requires -Version 5.1
[CmdletBinding()]
param(
    [string]$EnvFile = "",
    [ValidateSet("auto", "native", "container")]
    [string]$Mode = "auto",
    [string]$ContainerName = "",
    [string]$SourceDatabase = "",
    [string]$TargetHost = "",
    [int]$TargetPort = 0,
    [switch]$UseLocalMySql,
    [switch]$KeepArtifacts
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

$RepoRoot = Split-Path -Parent $PSScriptRoot
$BackupScript = Join-Path $PSScriptRoot "backup-mysql.ps1"
$RestoreScript = Join-Path $PSScriptRoot "restore-mysql.ps1"

$stamp = Get-Date -Format "yyyyMMddHHmmss"
$workDir = Join-Path ([System.IO.Path]::GetTempPath()) "apex-backup-drill-$stamp"
New-Item -ItemType Directory -Force -Path $workDir | Out-Null

# Chave efemera exclusivamente para o drill local/CI de criptografia AES-256-GCM
$drillKey = -join ((48..57 + 65..90 + 97..122) | Get-Random -Count 32 | ForEach-Object { [char]$_ })
$prevKey = $env:APEX_BACKUP_ENCRYPTION_KEY
$env:APEX_BACKUP_ENCRYPTION_KEY = $drillKey

$sourceSchema = $SourceDatabase
$verifySchema = if ($UseLocalMySql) { "apex_backup_drill_dst" } else { "apex_restore_verify_$stamp" }
$createdEphemeralContainer = ""
$cleanupDropVerifyDb = $false
$cleanupDropSourceDb = $false

function Resolve-MysqlTool {
    param([string]$ToolName = "mysql")
    $cmd = Get-Command $ToolName -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($null -ne $cmd) {
        return $cmd.Source
    }
    if ($env:OS -match 'Windows' -or $env:ComSpec) {
        $candidates = @(
            (Join-Path $env:ProgramFiles "MySQL\MySQL Server 8.4\bin\$ToolName.exe"),
            (Join-Path $env:ProgramFiles "MySQL\MySQL Server 8.0\bin\$ToolName.exe")
        )
        foreach ($candidate in $candidates) {
            if (-not [string]::IsNullOrWhiteSpace($candidate) -and (Test-Path -LiteralPath $candidate -PathType Leaf)) {
                return $candidate
            }
        }
    }
    return $null
}

function Quote-Arg {
    param([string]$Arg)
    if ($Arg -notmatch '[\s"]') {
        return $Arg
    }
    $escaped = $Arg -replace '(\\*)"', '$1$1\"' -replace '(\\+)$', '$1$1'
    return '"' + $escaped + '"'
}

function Invoke-MySqlQuery {
    param(
        [string]$EffectiveMode,
        [string]$Container,
        [string]$DbHost,
        [string]$DbPort,
        [string]$DbUser,
        [string]$DbPass,
        [string]$Sql
    )
    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.UseShellExecute = $false
    $psi.RedirectStandardInput = $true
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true
    $psi.CreateNoWindow = $true
    $psi.EnvironmentVariables["MYSQL_PWD"] = $DbPass
    if ($EffectiveMode -eq "container") {
        $psi.FileName = (Get-Command docker -ErrorAction Stop | Select-Object -First 1).Source
        $argsList = @("exec", "-i", "-e", "MYSQL_PWD", $Container, "mysql", "--host=127.0.0.1", "--port=3306", "--user=$DbUser", "--default-character-set=utf8mb4", "-N", "-B")
        $psi.Arguments = ($argsList | ForEach-Object { Quote-Arg $_ }) -join " "
    } else {
        $mysqlCli = Resolve-MysqlTool -ToolName "mysql"
        if ($null -eq $mysqlCli) {
            throw "Cliente 'mysql' nao encontrado no PATH nem em Program Files."
        }
        $psi.FileName = $mysqlCli
        $argsList = @("--host=$DbHost", "--port=$DbPort", "--user=$DbUser", "--default-character-set=utf8mb4", "-N", "-B")
        $psi.Arguments = ($argsList | ForEach-Object { Quote-Arg $_ }) -join " "
    }
    $proc = [System.Diagnostics.Process]::Start($psi)
    $outTask = $proc.StandardOutput.ReadToEndAsync()
    $errTask = $proc.StandardError.ReadToEndAsync()
    $utf8NoBom = New-Object System.Text.UTF8Encoding($false)
    $bytes = $utf8NoBom.GetBytes($Sql)
    $proc.StandardInput.BaseStream.Write($bytes, 0, $bytes.Length)
    $proc.StandardInput.BaseStream.Flush()
    $proc.StandardInput.Close()
    $proc.WaitForExit()
    $out = $outTask.GetAwaiter().GetResult()
    $err = $errTask.GetAwaiter().GetResult()
    if ($proc.ExitCode -ne 0) {
        throw "Query MySQL falhou (exit $($proc.ExitCode)): $($err.Trim())"
    }
    return $out.Trim()
}

function Grant-VerifySchemaIfNeeded {
    param(
        [string]$EffectiveMode,
        [string]$Container,
        [string]$DbHost,
        [string]$DbPort,
        [string]$AdminUser,
        [string]$AdminPass,
        [string]$AppUser,
        [string]$TargetSchema
    )
    if ([string]::IsNullOrWhiteSpace($AppUser) -or $AppUser -eq $AdminUser -or $AppUser -eq "root") {
        return
    }
    $escapedUser = $AppUser.Replace("'", "''")
    $granteesRaw = Invoke-MySqlQuery -EffectiveMode $EffectiveMode -Container $Container -DbHost $DbHost -DbPort $DbPort -DbUser $AdminUser -DbPass $AdminPass `
        -Sql "SELECT CONCAT('''', REPLACE(User, '''', ''''''), '''@''', REPLACE(Host, '''', ''''''), '''') FROM mysql.user WHERE User='$escapedUser' ORDER BY Host;"
    if ([string]::IsNullOrWhiteSpace($granteesRaw)) {
        return
    }
    foreach ($grantee in ($granteesRaw -split "`r?`n" | Where-Object { -not [string]::IsNullOrWhiteSpace($_) })) {
        $null = Invoke-MySqlQuery -EffectiveMode $EffectiveMode -Container $Container -DbHost $DbHost -DbPort $DbPort -DbUser $AdminUser -DbPass $AdminPass `
            -Sql "GRANT ALL PRIVILEGES ON ``$TargetSchema``.* TO $($grantee.Trim());"
    }
}

$effectiveMode = $Mode
$resolvedContainer = $ContainerName
$dbHost = "127.0.0.1"
$dbPort = "3306"
$adminUser = "root"
$adminPass = ""

try {
    $envMap = @{}
    foreach ($entry in [Environment]::GetEnvironmentVariables("Process").GetEnumerator()) {
        $envMap[[string]$entry.Key] = [string]$entry.Value
    }
    $resolvedEnvPath = if ([string]::IsNullOrWhiteSpace($EnvFile)) { Join-Path $RepoRoot ".env" } else { $EnvFile }
    if (Test-Path -LiteralPath $resolvedEnvPath -PathType Leaf) {
        foreach ($rawLine in [System.IO.File]::ReadAllLines($resolvedEnvPath, [System.Text.Encoding]::UTF8)) {
            $line = $rawLine.Trim()
            if ([string]::IsNullOrWhiteSpace($line) -or $line.StartsWith("#")) { continue }
            if ($line.StartsWith("export ")) { $line = $line.Substring(7).Trim() }
            $eq = $line.IndexOf("=")
            if ($eq -le 0) { continue }
            $k = $line.Substring(0, $eq).Trim()
            if (-not $envMap.ContainsKey($k) -or [string]::IsNullOrWhiteSpace($envMap[$k])) {
                $v = $line.Substring($eq + 1).Trim().Trim('"').Trim("'")
                $envMap[$k] = $v
            }
        }
    }

    if ($UseLocalMySql -and (-not [string]::IsNullOrWhiteSpace($ContainerName) -or $Mode -eq "container")) {
        throw "-UseLocalMySql nao pode ser combinado com -ContainerName ou -Mode container."
    }

    if ($UseLocalMySql -and [string]::IsNullOrWhiteSpace($sourceSchema)) {
        $sourceSchema = "apex_backup_drill_src"
    } elseif ([string]::IsNullOrWhiteSpace($sourceSchema)) {
        $sourceSchema = if ($envMap.ContainsKey("DB_NAME") -and -not [string]::IsNullOrWhiteSpace($envMap["DB_NAME"])) { $envMap["DB_NAME"] } else { "apex_db" }
    }

    $dbHost = if (-not [string]::IsNullOrWhiteSpace($TargetHost)) { $TargetHost } elseif ($envMap.ContainsKey("DB_HOST") -and -not [string]::IsNullOrWhiteSpace($envMap["DB_HOST"])) { $envMap["DB_HOST"] } else { "127.0.0.1" }
    $dbPort = if ($TargetPort -gt 0) { [string]$TargetPort } elseif ($envMap.ContainsKey("DB_PORT") -and -not [string]::IsNullOrWhiteSpace($envMap["DB_PORT"])) { $envMap["DB_PORT"] } else { "3306" }
    $dbUser = if ($envMap.ContainsKey("DB_USERNAME") -and -not [string]::IsNullOrWhiteSpace($envMap["DB_USERNAME"])) { $envMap["DB_USERNAME"] } else { "apex_app" }
    $dbPass = if ($envMap.ContainsKey("DB_PASSWORD")) { $envMap["DB_PASSWORD"] } else { "" }

    if ($UseLocalMySql) {
        $effectiveMode = "native"
        if ([string]::IsNullOrWhiteSpace($dbPass) -and $envMap.ContainsKey("MYSQL_ROOT_PASSWORD") -and -not [string]::IsNullOrWhiteSpace($envMap["MYSQL_ROOT_PASSWORD"])) {
            $dbUser = "root"
            $dbPass = $envMap["MYSQL_ROOT_PASSWORD"]
        }
    } elseif ($effectiveMode -eq "auto") {
        $dockerCmd = Get-Command docker -ErrorAction SilentlyContinue
        if ($null -ne $dockerCmd -and -not [string]::IsNullOrWhiteSpace($resolvedContainer)) {
            $effectiveMode = "container"
        } elseif ($null -ne (Resolve-MysqlTool -ToolName "mysql") -and -not [string]::IsNullOrWhiteSpace($dbPass)) {
            $effectiveMode = "native"
        } else {
            $effectiveMode = "container"
        }
    }

    if ($effectiveMode -eq "container" -and [string]::IsNullOrWhiteSpace($resolvedContainer)) {
        $found = (& docker ps --filter "label=com.docker.compose.service=apex-db" --filter "status=running" --format "{{.Names}}" 2>$null | Select-Object -First 1)
        if (-not [string]::IsNullOrWhiteSpace($found)) {
            $resolvedContainer = $found.Trim()
        }
    }

    if ($effectiveMode -eq "container" -and [string]::IsNullOrWhiteSpace($resolvedContainer)) {
        throw "Nenhum container MySQL em execucao encontrado para o drill de backup/restore. Inicie a stack dev/test ou informe -ContainerName / -Mode native / -UseLocalMySql."
    }

    if ($effectiveMode -eq "native" -and $null -eq (Resolve-MysqlTool -ToolName "mysql")) {
        throw "Cliente 'mysql' nao encontrado para modo native."
    }

    $adminUser = if ($effectiveMode -eq "container" -and $envMap.ContainsKey("MYSQL_ROOT_PASSWORD") -and -not [string]::IsNullOrWhiteSpace($envMap["MYSQL_ROOT_PASSWORD"])) {
        "root"
    } elseif ($effectiveMode -eq "native" -and [string]::IsNullOrWhiteSpace($dbPass) -and $envMap.ContainsKey("MYSQL_ROOT_PASSWORD") -and -not [string]::IsNullOrWhiteSpace($envMap["MYSQL_ROOT_PASSWORD"])) {
        "root"
    } else {
        $dbUser
    }
    $adminPass = if ($adminUser -eq "root" -and $envMap.ContainsKey("MYSQL_ROOT_PASSWORD") -and -not [string]::IsNullOrWhiteSpace($envMap["MYSQL_ROOT_PASSWORD"])) {
        $envMap["MYSQL_ROOT_PASSWORD"]
    } else {
        $dbPass
    }

    if ($UseLocalMySql) {
        $existingDrill = Invoke-MySqlQuery -EffectiveMode $effectiveMode -Container $resolvedContainer -DbHost $dbHost -DbPort $dbPort -DbUser $adminUser -DbPass $adminPass `
            -Sql "SELECT COUNT(*) FROM information_schema.schemata WHERE schema_name IN ('$sourceSchema','$verifySchema');"
        if ([int]$existingDrill -gt 0) {
            throw "Schema de drill '$sourceSchema' ou '$verifySchema' ja existe no MySQL local. Remova manualmente antes de executar para evitar perda acidental."
        }
        Write-Output "[0/5] Criando e semeando schema isolado de origem '$sourceSchema' no MySQL 8.4 local..."
        $null = Invoke-MySqlQuery -EffectiveMode $effectiveMode -Container $resolvedContainer -DbHost $dbHost -DbPort $dbPort -DbUser $adminUser -DbPass $adminPass `
            -Sql "CREATE DATABASE ``$sourceSchema`` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
        $cleanupDropSourceDb = $true
        Grant-VerifySchemaIfNeeded -EffectiveMode $effectiveMode -Container $resolvedContainer -DbHost $dbHost -DbPort $dbPort -AdminUser $adminUser -AdminPass $adminPass -AppUser $dbUser -TargetSchema $sourceSchema

        $seedSql = @"
USE ``$sourceSchema``;
CREATE TABLE drill_clientes (
  id INT PRIMARY KEY AUTO_INCREMENT,
  nome VARCHAR(80) NOT NULL,
  criado_em DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;
CREATE TABLE drill_vendas (
  id INT PRIMARY KEY AUTO_INCREMENT,
  cliente_id INT NOT NULL,
  valor_total DECIMAL(12,2) NOT NULL,
  status VARCHAR(24) NOT NULL,
  CONSTRAINT fk_drill_vendas_cliente FOREIGN KEY (cliente_id) REFERENCES drill_clientes(id)
) ENGINE=InnoDB;
INSERT INTO drill_clientes (nome) VALUES ('Cliente Drill Alpha'), ('Cliente Drill Beta');
INSERT INTO drill_vendas (cliente_id, valor_total, status) VALUES (1, 149.90, 'CONCLUIDA'), (2, 89.50, 'CONCLUIDA'), (1, 25.00, 'ABERTA');
"@
        $null = Invoke-MySqlQuery -EffectiveMode $effectiveMode -Container $resolvedContainer -DbHost $dbHost -DbPort $dbPort -DbUser $adminUser -DbPass $adminPass -Sql $seedSql
    }

    Write-Output "[1/5] Executando backup criptografado (gzip + AES-256-GCM + SHA-256 + manifest) de '$sourceSchema'..."
    $backupParams = @{
        OutputDirectory = $workDir
        Mode            = $effectiveMode
        DatabaseName    = $sourceSchema
    }
    if (-not [string]::IsNullOrWhiteSpace($EnvFile)) { $backupParams["EnvFile"] = $EnvFile }
    if (-not [string]::IsNullOrWhiteSpace($resolvedContainer)) { $backupParams["ContainerName"] = $resolvedContainer }
    if (-not [string]::IsNullOrWhiteSpace($TargetHost)) { $backupParams["TargetHost"] = $TargetHost }
    if ($TargetPort -gt 0) { $backupParams["TargetPort"] = $TargetPort }
    & $BackupScript @backupParams | ForEach-Object { Write-Output $_ }

    $encFile = Get-ChildItem -LiteralPath $workDir -Filter "apex-$sourceSchema-*.sql.gz.enc" -File | Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if ($null -eq $encFile) {
        throw "Artefato .sql.gz.enc nao encontrado apos backup."
    }
    $shaPath = "$($encFile.FullName).sha256"
    $manifestPath = "$($encFile.FullName).manifest.json"
    if (-not (Test-Path -LiteralPath $shaPath -PathType Leaf)) {
        throw "Sidecar .sha256 ausente: $shaPath"
    }
    if (-not (Test-Path -LiteralPath $manifestPath -PathType Leaf)) {
        throw "Sidecar .manifest.json ausente: $manifestPath"
    }

    $actualSha = (Get-FileHash -LiteralPath $encFile.FullName -Algorithm SHA256).Hash.ToLowerInvariant()
    $recordedSha = ((Get-Content -LiteralPath $shaPath -Raw -Encoding UTF8).Trim() -split '\s+')[0].ToLowerInvariant()
    if ($actualSha -ne $recordedSha) {
        throw "Divergencia SHA-256 no sidecar: esperado=$recordedSha obtido=$actualSha"
    }
    $manifest = Get-Content -LiteralPath $manifestPath -Raw -Encoding UTF8 | ConvertFrom-Json
    if ($manifest.file -ne $encFile.Name -or $manifest.database -ne $sourceSchema -or [string]$manifest.sha256 -ne $actualSha -or -not $manifest.encrypted -or -not $manifest.compressed) {
        throw "Manifesto .manifest.json inconsistente com artefato criptografado."
    }

    Write-Output "[2/5] Criando schema isolado '$verifySchema'..."
    $null = Invoke-MySqlQuery -EffectiveMode $effectiveMode -Container $resolvedContainer -DbHost $dbHost -DbPort $dbPort -DbUser $adminUser -DbPass $adminPass `
        -Sql "CREATE DATABASE IF NOT EXISTS ``$verifySchema`` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
    $cleanupDropVerifyDb = $true
    Grant-VerifySchemaIfNeeded -EffectiveMode $effectiveMode -Container $resolvedContainer -DbHost $dbHost -DbPort $dbPort -AdminUser $adminUser -AdminPass $adminPass -AppUser $dbUser -TargetSchema $verifySchema

    Write-Output "[3/5] Executando restore (SHA-256 + AES-256-GCM + gunzip) em '$verifySchema'..."
    $restoreParams = @{
        SqlFile         = $encFile.FullName
        AllowDataLoss   = $true
        ConfirmDatabase = $verifySchema
        DatabaseName    = $verifySchema
        Mode            = $effectiveMode
        Environment     = "test"
    }
    if (-not [string]::IsNullOrWhiteSpace($EnvFile)) { $restoreParams["EnvFile"] = $EnvFile }
    if (-not [string]::IsNullOrWhiteSpace($resolvedContainer)) { $restoreParams["ContainerName"] = $resolvedContainer }
    if (-not [string]::IsNullOrWhiteSpace($TargetHost)) { $restoreParams["TargetHost"] = $TargetHost }
    if ($TargetPort -gt 0) { $restoreParams["TargetPort"] = $TargetPort }
    & $RestoreScript @restoreParams | ForEach-Object { Write-Output $_ }

    Write-Output "[4/5] Verificando contagem exata de tabelas, linhas e integridade em '$verifySchema'..."
    $srcTablesListRaw = Invoke-MySqlQuery -EffectiveMode $effectiveMode -Container $resolvedContainer -DbHost $dbHost -DbPort $dbPort -DbUser $adminUser -DbPass $adminPass `
        -Sql "SELECT table_name FROM information_schema.tables WHERE table_schema='$sourceSchema' AND table_type='BASE TABLE' ORDER BY table_name;"
    $dstTablesListRaw = Invoke-MySqlQuery -EffectiveMode $effectiveMode -Container $resolvedContainer -DbHost $dbHost -DbPort $dbPort -DbUser $adminUser -DbPass $adminPass `
        -Sql "SELECT table_name FROM information_schema.tables WHERE table_schema='$verifySchema' AND table_type='BASE TABLE' ORDER BY table_name;"

    $srcTableNames = @($srcTablesListRaw -split "`r?`n" | Where-Object { -not [string]::IsNullOrWhiteSpace($_) } | ForEach-Object { $_.Trim() })
    $dstTableNames = @($dstTablesListRaw -split "`r?`n" | Where-Object { -not [string]::IsNullOrWhiteSpace($_) } | ForEach-Object { $_.Trim() })

    if ($dstTableNames.Count -le 0 -or $dstTableNames.Count -ne $srcTableNames.Count) {
        throw "Divergencia na contagem de tabelas: origem=$($srcTableNames.Count) vs restaurado=$($dstTableNames.Count)"
    }

    $totalRows = 0
    $rowReport = New-Object System.Collections.Generic.List[string]
    foreach ($tbl in $srcTableNames) {
        if ($dstTableNames -notcontains $tbl) {
            throw "Tabela '$tbl' presente na origem nao encontrada no schema restaurado '$verifySchema'."
        }
        $srcCount = [int64](Invoke-MySqlQuery -EffectiveMode $effectiveMode -Container $resolvedContainer -DbHost $dbHost -DbPort $dbPort -DbUser $adminUser -DbPass $adminPass `
            -Sql "SELECT COUNT(*) FROM ``$sourceSchema``.``$tbl``;")
        $dstCount = [int64](Invoke-MySqlQuery -EffectiveMode $effectiveMode -Container $resolvedContainer -DbHost $dbHost -DbPort $dbPort -DbUser $adminUser -DbPass $adminPass `
            -Sql "SELECT COUNT(*) FROM ``$verifySchema``.``$tbl``;")
        if ($srcCount -ne $dstCount) {
            throw "Divergencia de linhas na tabela '$tbl': origem=$srcCount vs restaurado=$dstCount"
        }
        $totalRows += $dstCount
        $rowReport.Add("${tbl}=${dstCount}")
    }

    $flywayExists = [int](Invoke-MySqlQuery -EffectiveMode $effectiveMode -Container $resolvedContainer -DbHost $dbHost -DbPort $dbPort -DbUser $adminUser -DbPass $adminPass `
        -Sql "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='$verifySchema' AND table_name='flyway_schema_history';")
    if ($flywayExists -gt 0) {
        $failedFlyway = [int](Invoke-MySqlQuery -EffectiveMode $effectiveMode -Container $resolvedContainer -DbHost $dbHost -DbPort $dbPort -DbUser $adminUser -DbPass $adminPass `
            -Sql "SELECT COUNT(*) FROM ``$verifySchema``.flyway_schema_history WHERE success=0;")
        if ($failedFlyway -gt 0) {
            throw "Encontradas $failedFlyway migrations Flyway com success=0 no banco restaurado."
        }
    }

    $details = $rowReport -join ", "
    Write-Output "[5/5] DRILL PASS: origem=$($srcTableNames.Count) tabelas | restaurado=$($dstTableNames.Count) tabelas | total_linhas=$totalRows ($details) | sha256=$actualSha | arquivo=$($encFile.Name)"
} finally {
    if ($cleanupDropVerifyDb) {
        try {
            $null = Invoke-MySqlQuery -EffectiveMode $effectiveMode -Container $resolvedContainer -DbHost $dbHost -DbPort $dbPort -DbUser $adminUser -DbPass $adminPass `
                -Sql "DROP DATABASE IF EXISTS ``$verifySchema``;"
            Write-Output "[cleanup] Schema temporario '$verifySchema' removido."
        } catch {
            Write-Warning "Nao foi possivel remover schema temporario '$verifySchema': $($_.Exception.Message)"
        }
    }
    if ($cleanupDropSourceDb) {
        try {
            $null = Invoke-MySqlQuery -EffectiveMode $effectiveMode -Container $resolvedContainer -DbHost $dbHost -DbPort $dbPort -DbUser $adminUser -DbPass $adminPass `
                -Sql "DROP DATABASE IF EXISTS ``$sourceSchema``;"
            Write-Output "[cleanup] Schema temporario '$sourceSchema' removido."
        } catch {
            Write-Warning "Nao foi possivel remover schema temporario '$sourceSchema': $($_.Exception.Message)"
        }
    }
    if (-not [string]::IsNullOrWhiteSpace($createdEphemeralContainer)) {
        & docker rm -f $createdEphemeralContainer 2>$null | Out-Null
    }
    if ($null -eq $prevKey) {
        Remove-Item Env:APEX_BACKUP_ENCRYPTION_KEY -ErrorAction SilentlyContinue
    } else {
        $env:APEX_BACKUP_ENCRYPTION_KEY = $prevKey
    }
    if (-not $KeepArtifacts -and (Test-Path -LiteralPath $workDir)) {
        Remove-Item -LiteralPath $workDir -Recurse -Force -ErrorAction SilentlyContinue
    }
}
