#requires -Version 5.1
[CmdletBinding()]
param(
    [string]$EnvFile = "",
    [ValidateSet("auto", "native", "container")]
    [string]$Mode = "auto",
    [string]$ContainerName = "",
    [string]$SourceDatabase = "",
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

$verifySchema = "apex_restore_verify_$stamp"
$sourceSchema = $SourceDatabase
$createdEphemeralContainer = ""
$cleanupDropVerifyDb = $false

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
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true
    $psi.CreateNoWindow = $true
    $psi.EnvironmentVariables["MYSQL_PWD"] = $DbPass
    if ($EffectiveMode -eq "container") {
        $psi.FileName = (Get-Command docker -ErrorAction Stop).Source
        $psi.Arguments = "exec -i -e MYSQL_PWD $Container mysql --host=127.0.0.1 --port=3306 --user=$DbUser -N -B -e `"$Sql`""
    } else {
        $mysqlCli = Get-Command mysql -ErrorAction Stop
        $psi.FileName = $mysqlCli.Source
        $psi.Arguments = "--host=$DbHost --port=$DbPort --user=$DbUser -N -B -e `"$Sql`""
    }
    $proc = [System.Diagnostics.Process]::Start($psi)
    $out = $proc.StandardOutput.ReadToEnd()
    $err = $proc.StandardError.ReadToEnd()
    $proc.WaitForExit()
    if ($proc.ExitCode -ne 0) {
        throw "Query MySQL falhou (exit $($proc.ExitCode)): $($err.Trim())"
    }
    return $out.Trim()
}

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
            $eq = $line.IndexOf("=")
            if ($eq -le 0) { continue }
            $k = $line.Substring(0, $eq).Trim()
            if (-not $envMap.ContainsKey($k) -or [string]::IsNullOrWhiteSpace($envMap[$k])) {
                $v = $line.Substring($eq + 1).Trim().Trim('"').Trim("'")
                $envMap[$k] = $v
            }
        }
    }

    if ([string]::IsNullOrWhiteSpace($sourceSchema)) {
        $sourceSchema = if ($envMap.ContainsKey("DB_NAME") -and -not [string]::IsNullOrWhiteSpace($envMap["DB_NAME"])) { $envMap["DB_NAME"] } else { "apex_db" }
    }
    $dbHost = if ($envMap.ContainsKey("DB_HOST") -and -not [string]::IsNullOrWhiteSpace($envMap["DB_HOST"])) { $envMap["DB_HOST"] } else { "127.0.0.1" }
    $dbPort = if ($envMap.ContainsKey("DB_PORT") -and -not [string]::IsNullOrWhiteSpace($envMap["DB_PORT"])) { $envMap["DB_PORT"] } else { "3306" }
    $dbUser = if ($envMap.ContainsKey("DB_USERNAME") -and -not [string]::IsNullOrWhiteSpace($envMap["DB_USERNAME"])) { $envMap["DB_USERNAME"] } else { "apex_app" }
    $dbPass = if ($envMap.ContainsKey("DB_PASSWORD")) { $envMap["DB_PASSWORD"] } else { "" }

    $effectiveMode = $Mode
    $resolvedContainer = $ContainerName
    if ($effectiveMode -eq "auto") {
        $dockerCmd = Get-Command docker -ErrorAction SilentlyContinue
        if ($null -ne $dockerCmd -and -not [string]::IsNullOrWhiteSpace($resolvedContainer)) {
            $effectiveMode = "container"
        } elseif ($null -ne (Get-Command mysql -ErrorAction SilentlyContinue) -and -not [string]::IsNullOrWhiteSpace($dbPass)) {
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
        throw "Nenhum container MySQL em execucao encontrado para o drill de backup/restore. Inicie a stack dev/test ou informe -ContainerName / -Mode native."
    }

    Write-Output "[1/5] Executando backup criptografado (gzip + AES-256-GCM + SHA-256) de '$sourceSchema'..."
    $backupParams = @{
        OutputDirectory = $workDir
        Mode            = $effectiveMode
        DatabaseName    = $sourceSchema
    }
    if (-not [string]::IsNullOrWhiteSpace($EnvFile)) { $backupParams["EnvFile"] = $EnvFile }
    if (-not [string]::IsNullOrWhiteSpace($resolvedContainer)) { $backupParams["ContainerName"] = $resolvedContainer }
    & $BackupScript @backupParams | ForEach-Object { Write-Output $_ }

    $encFile = Get-ChildItem -LiteralPath $workDir -Filter "apex-$sourceSchema-*.sql.gz.enc" -File | Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if ($null -eq $encFile) {
        throw "Artefato .sql.gz.enc nao encontrado apos backup."
    }
    if (-not (Test-Path -LiteralPath "$($encFile.FullName).sha256" -PathType Leaf)) {
        throw "Sidecar .sha256 ausente."
    }

    Write-Output "[2/5] Criando schema isolado '$verifySchema'..."
    $adminUser = if ($effectiveMode -eq "container" -and $envMap.ContainsKey("MYSQL_ROOT_PASSWORD") -and -not [string]::IsNullOrWhiteSpace($envMap["MYSQL_ROOT_PASSWORD"])) { "root" } else { $dbUser }
    $adminPass = if ($adminUser -eq "root") { $envMap["MYSQL_ROOT_PASSWORD"] } else { $dbPass }
    $null = Invoke-MySqlQuery -EffectiveMode $effectiveMode -Container $resolvedContainer -DbHost $dbHost -DbPort $dbPort -DbUser $adminUser -DbPass $adminPass `
        -Sql "CREATE DATABASE IF NOT EXISTS ``$verifySchema`` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci; GRANT ALL PRIVILEGES ON ``$verifySchema``.* TO '$dbUser'@'%';"
    $cleanupDropVerifyDb = $true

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
    & $RestoreScript @restoreParams | ForEach-Object { Write-Output $_ }

    Write-Output "[4/5] Verificando contagem de tabelas e integridade em '$verifySchema'..."
    $srcTables = [int](Invoke-MySqlQuery -EffectiveMode $effectiveMode -Container $resolvedContainer -DbHost $dbHost -DbPort $dbPort -DbUser $adminUser -DbPass $adminPass `
        -Sql "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='$sourceSchema' AND table_type='BASE TABLE';")
    $dstTables = [int](Invoke-MySqlQuery -EffectiveMode $effectiveMode -Container $resolvedContainer -DbHost $dbHost -DbPort $dbPort -DbUser $adminUser -DbPass $adminPass `
        -Sql "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='$verifySchema' AND table_type='BASE TABLE';")

    if ($dstTables -le 0 -or $dstTables -ne $srcTables) {
        throw "Divergencia na contagem de tabelas: origem=$srcTables vs restaurado=$dstTables"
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

    $sampleRowCheck = Invoke-MySqlQuery -EffectiveMode $effectiveMode -Container $resolvedContainer -DbHost $dbHost -DbPort $dbPort -DbUser $adminUser -DbPass $adminPass `
        -Sql "SELECT COALESCE(SUM(table_rows),0) FROM information_schema.tables WHERE table_schema='$verifySchema' AND table_type='BASE TABLE';"

    Write-Output "[5/5] DRILL PASS: origem=$srcTables tabelas | restaurado=$dstTables tabelas | rows_aprox=$sampleRowCheck | arquivo=$($encFile.Name)"
} finally {
    if ($cleanupDropVerifyDb) {
        try {
            $null = Invoke-MySqlQuery -EffectiveMode $effectiveMode -Container $resolvedContainer -DbHost $dbHost -DbPort $dbPort -DbUser $adminUser -DbPass $adminPass `
                -Sql "DROP DATABASE IF EXISTS ``$verifySchema``;"
        } catch {
            Write-Warning "Nao foi possivel remover schema temporario '$verifySchema': $($_.Exception.Message)"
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
