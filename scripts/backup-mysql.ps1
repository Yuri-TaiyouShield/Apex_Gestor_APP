#requires -Version 5.1
[CmdletBinding()]
param(
    [string]$OutputDirectory = ".\backups",
    [int]$RetentionDays = 0,
    [switch]$PruneExpired,
    [string]$EnvFile = "",
    [ValidateSet("auto", "native", "container")]
    [string]$Mode = "auto",
    [string]$ContainerName = "",
    [string]$TargetHost = "",
    [int]$TargetPort = 0,
    [string]$DatabaseName = "",
    [switch]$NoCompress,
    [string]$WebhookUrl = ""
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

$RepoRoot = Split-Path -Parent $PSScriptRoot

function Resolve-CallerPath {
    param([string]$InputPath)
    return $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($InputPath)
}

function Get-MergedEnvMap {
    param([string]$PathToEnv)

    $map = @{}
    foreach ($entry in [Environment]::GetEnvironmentVariables("Process").GetEnumerator()) {
        $map[[string]$entry.Key] = [string]$entry.Value
    }

    if ([string]::IsNullOrWhiteSpace($PathToEnv) -or -not (Test-Path -LiteralPath $PathToEnv -PathType Leaf)) {
        return $map
    }

    foreach ($rawLine in [System.IO.File]::ReadAllLines($PathToEnv, [System.Text.Encoding]::UTF8)) {
        $line = $rawLine.Trim()
        if ([string]::IsNullOrWhiteSpace($line) -or $line.StartsWith("#")) {
            continue
        }
        if ($line.StartsWith("export ")) {
            $line = $line.Substring(7).Trim()
        }
        $eqIndex = $line.IndexOf("=")
        if ($eqIndex -le 0) {
            continue
        }
        $key = $line.Substring(0, $eqIndex).Trim()
        if ($key -notmatch '^[A-Za-z_][A-Za-z0-9_]*$') {
            continue
        }
        if ($map.ContainsKey($key) -and -not [string]::IsNullOrEmpty([string]$map[$key])) {
            continue
        }
        $val = $line.Substring($eqIndex + 1).Trim()
        if (($val.StartsWith('"') -and $val.EndsWith('"') -and $val.Length -ge 2) -or
            ($val.StartsWith("'") -and $val.EndsWith("'") -and $val.Length -ge 2)) {
            $val = $val.Substring(1, $val.Length - 2)
        }
        $map[$key] = $val
    }

    return $map
}

function Get-EnvValue {
    param(
        [hashtable]$Map,
        [string]$Key
    )
    if ($Map.ContainsKey($Key)) {
        return [string]$Map[$Key]
    }
    return ""
}

function Resolve-MysqlTool {
    param([string]$ToolName)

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

function Test-ContainerRunning {
    param([string]$Name)

    if ([string]::IsNullOrWhiteSpace($Name)) {
        return $false
    }
    $dockerCmd = Get-Command docker -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($null -eq $dockerCmd) {
        return $false
    }
    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = $dockerCmd.Source
    $psi.Arguments = "inspect -f `"{{.State.Running}}`" $(Quote-Arg $Name)"
    $psi.UseShellExecute = $false
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true
    $psi.CreateNoWindow = $true
    $proc = [System.Diagnostics.Process]::Start($psi)
    $out = $proc.StandardOutput.ReadToEnd()
    $null = $proc.StandardError.ReadToEnd()
    $proc.WaitForExit()
    return ($proc.ExitCode -eq 0 -and $out.Trim() -eq "true")
}

function Resolve-DbContainerAuto {
    param([string]$RequestedName)

    if (-not [string]::IsNullOrWhiteSpace($RequestedName)) {
        return $RequestedName
    }

    $dockerCmd = Get-Command docker -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($null -ne $dockerCmd) {
        $psi = New-Object System.Diagnostics.ProcessStartInfo
        $psi.FileName = $dockerCmd.Source
        $psi.Arguments = 'ps --filter "label=com.docker.compose.service=apex-db" --filter "status=running" --format "{{.Names}}"'
        $psi.UseShellExecute = $false
        $psi.RedirectStandardOutput = $true
        $psi.RedirectStandardError = $true
        $psi.CreateNoWindow = $true
        $proc = [System.Diagnostics.Process]::Start($psi)
        $out = $proc.StandardOutput.ReadToEnd()
        $null = $proc.StandardError.ReadToEnd()
        $proc.WaitForExit()
        if ($proc.ExitCode -eq 0 -and -not [string]::IsNullOrWhiteSpace($out)) {
            $first = ($out -split "`r?`n" | Where-Object { -not [string]::IsNullOrWhiteSpace($_) } | Select-Object -First 1)
            if (-not [string]::IsNullOrWhiteSpace($first)) {
                return $first.Trim()
            }
        }
    }

    foreach ($candidate in @(
        "apex-gestor-prod-apex-db-1",
        "apex-gestor-banco-de-dados",
        "apex-gestor-dev-apex-db-1",
        "apex-gestor-test-apex-db-1",
        "apex-gestor-db"
    )) {
        if (Test-ContainerRunning -Name $candidate) {
            return $candidate
        }
    }

    return "apex-gestor-db"
}

function Send-FailureWebhook {
    param(
        [string]$Url,
        [string]$Database,
        [string]$ErrorMessage
    )
    if ([string]::IsNullOrWhiteSpace($Url)) {
        return
    }
    try {
        $payload = @{
            event     = "apex_mysql_backup_failed"
            status    = "FAILED"
            database  = $Database
            host      = $env:COMPUTERNAME
            timestamp = (Get-Date).ToUniversalTime().ToString("o")
            error     = $ErrorMessage
        } | ConvertTo-Json -Compress
        Invoke-RestMethod -Uri $Url -Method Post -ContentType "application/json" -Body $payload -TimeoutSec 10 | Out-Null
    } catch {
        Write-Warning "Falha ao enviar alerta para webhook: $($_.Exception.Message)"
    }
}

function Compress-FileGzip {
    param(
        [string]$SourcePath,
        [string]$DestPath
    )
    $inStream = [System.IO.File]::OpenRead($SourcePath)
    $outStream = [System.IO.File]::Create($DestPath)
    $gzipStream = New-Object System.IO.Compression.GZipStream($outStream, [System.IO.Compression.CompressionMode]::Compress)
    try {
        $inStream.CopyTo($gzipStream, 65536)
    } finally {
        $gzipStream.Dispose()
        $outStream.Dispose()
        $inStream.Dispose()
    }
}

function Protect-BackupAesGcm {
    param(
        [string]$InputPath,
        [string]$OutputPath,
        [string]$Passphrase
    )
    $nodeCmd = Get-Command node -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($null -eq $nodeCmd) {
        throw "Node.js 20+ e necessario no Windows para criptografia AES-256-GCM do backup."
    }
    $script = @'
const crypto = require('node:crypto');
const fs = require('node:fs');
const [inFile, outFile] = process.argv.slice(1);
const keyStr = process.env.APEX_BACKUP_KEY_TMP || '';
if (!keyStr || keyStr.length < 16) {
  console.error('APEX_BACKUP_ENCRYPTION_KEY deve ter ao menos 16 caracteres.');
  process.exit(1);
}
const magic = Buffer.from('APEXGCM1', 'ascii');
const salt = crypto.randomBytes(16);
const iv = crypto.randomBytes(12);
const key = crypto.pbkdf2Sync(keyStr, salt, 200000, 32, 'sha256');
const cipher = crypto.createCipheriv('aes-256-gcm', key, iv);
const outFd = fs.openSync(outFile, 'w+', 0o600);
try {
  fs.writeSync(outFd, magic);
  fs.writeSync(outFd, salt);
  fs.writeSync(outFd, iv);
  const tagOffset = magic.length + salt.length + iv.length;
  fs.writeSync(outFd, Buffer.alloc(16));
  const inFd = fs.openSync(inFile, 'r');
  try {
    const buf = Buffer.allocUnsafe(65536);
    let bytesRead;
    while ((bytesRead = fs.readSync(inFd, buf, 0, buf.length, null)) > 0) {
      const enc = cipher.update(buf.subarray(0, bytesRead));
      if (enc.length > 0) fs.writeSync(outFd, enc);
    }
    const finalChunk = cipher.final();
    if (finalChunk.length > 0) fs.writeSync(outFd, finalChunk);
    const tag = cipher.getAuthTag();
    fs.writeSync(outFd, tag, 0, tag.length, tagOffset);
  } finally {
    fs.closeSync(inFd);
  }
} finally {
  fs.closeSync(outFd);
}
'@
    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = $nodeCmd.Source
    $psi.Arguments = "-e $(Quote-Arg $script) $(Quote-Arg $InputPath) $(Quote-Arg $OutputPath)"
    $psi.UseShellExecute = $false
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true
    $psi.CreateNoWindow = $true
    $psi.EnvironmentVariables["APEX_BACKUP_KEY_TMP"] = $Passphrase
    $proc = [System.Diagnostics.Process]::Start($psi)
    $stdout = $proc.StandardOutput.ReadToEnd()
    $stderr = $proc.StandardError.ReadToEnd()
    $proc.WaitForExit()
    if ($proc.ExitCode -ne 0) {
        if (Test-Path -LiteralPath $OutputPath) { Remove-Item -LiteralPath $OutputPath -Force -ErrorAction SilentlyContinue }
        throw "Criptografia AES-256-GCM falhou: $($stderr.Trim()) $($stdout.Trim())"
    }
}

function Invoke-DumpProcess {
    param(
        [string]$EffectiveMode,
        [string]$NativeDumpPath,
        [string]$ResolvedContainer,
        [string]$DbHost,
        [string]$DbPortRaw,
        [string]$EffectiveUser,
        [string]$EffectivePassword,
        [string]$DbName,
        [string]$DumpFile,
        [bool]$IncludeBinlogPos
    )

    $dumpArgs = @(
        "--single-transaction",
        "--routines",
        "--triggers",
        "--events",
        "--hex-blob",
        "--default-character-set=utf8mb4",
        "--set-gtid-purged=OFF"
    )
    if ($IncludeBinlogPos) {
        $dumpArgs += @("--source-data=2", "--flush-logs")
    }
    $dumpArgs += "--user=$EffectiveUser"

    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.UseShellExecute = $false
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true
    $psi.CreateNoWindow = $true
    $psi.EnvironmentVariables["MYSQL_PWD"] = $EffectivePassword

    if ($EffectiveMode -eq "native") {
        $psi.FileName = $NativeDumpPath
        $argsList = @("--host=$DbHost", "--port=$DbPortRaw") + $dumpArgs + @("--result-file=$DumpFile", $DbName)
        $psi.Arguments = ($argsList | ForEach-Object { Quote-Arg $_ }) -join " "
        $proc = [System.Diagnostics.Process]::Start($psi)
        $stdoutTask = $proc.StandardOutput.ReadToEndAsync()
        $stderrText = $proc.StandardError.ReadToEnd()
        $proc.WaitForExit()
        $null = $stdoutTask.GetAwaiter().GetResult()
        return @{ ExitCode = $proc.ExitCode; Stderr = $stderrText }
    } else {
        $dockerCmd = Get-Command docker -ErrorAction Stop | Select-Object -First 1
        $psi.FileName = $dockerCmd.Source
        $execArgs = @("exec", "-i", "-e", "MYSQL_PWD", $ResolvedContainer, "mysqldump", "--host=127.0.0.1", "--port=3306") + $dumpArgs + @($DbName)
        $psi.Arguments = ($execArgs | ForEach-Object { Quote-Arg $_ }) -join " "
        $proc = [System.Diagnostics.Process]::Start($psi)
        $stderrTask = $proc.StandardError.ReadToEndAsync()
        $outStream = [System.IO.File]::Open($DumpFile, [System.IO.FileMode]::Create, [System.IO.FileAccess]::Write, [System.IO.FileShare]::None)
        try {
            $proc.StandardOutput.BaseStream.CopyTo($outStream, 65536)
        } finally {
            $outStream.Dispose()
        }
        $proc.WaitForExit()
        $stderrText = $stderrTask.GetAwaiter().GetResult()
        return @{ ExitCode = $proc.ExitCode; Stderr = $stderrText }
    }
}

$resolvedEnvPath = if ([string]::IsNullOrWhiteSpace($EnvFile)) { Join-Path $RepoRoot ".env" } else { Resolve-CallerPath $EnvFile }
$envMap = Get-MergedEnvMap -PathToEnv $resolvedEnvPath

$effectiveWebhook = if (-not [string]::IsNullOrWhiteSpace($WebhookUrl)) { $WebhookUrl } else { Get-EnvValue $envMap "APEX_BACKUP_WEBHOOK_URL" }
$dbNameForAlert = if (-not [string]::IsNullOrWhiteSpace($DatabaseName)) { $DatabaseName } else { Get-EnvValue $envMap "DB_NAME" }

try {
    $dbHost = if (-not [string]::IsNullOrWhiteSpace($TargetHost)) { $TargetHost } else { Get-EnvValue $envMap "DB_HOST" }
    if ([string]::IsNullOrWhiteSpace($dbHost)) { $dbHost = "127.0.0.1" }

    $dbPortRaw = if ($TargetPort -gt 0) { [string]$TargetPort } else { Get-EnvValue $envMap "DB_PORT" }
    if ([string]::IsNullOrWhiteSpace($dbPortRaw)) { $dbPortRaw = "3306" }
    if ($dbPortRaw -notmatch '^\d+$') {
        throw "Valor invalido para DB_PORT: $dbPortRaw"
    }

    $dbName = $dbNameForAlert
    $dbUsername = Get-EnvValue $envMap "DB_USERNAME"
    if ([string]::IsNullOrWhiteSpace($dbUsername)) {
        $legacyUser = Get-EnvValue $envMap "DB_USER"
        if (-not [string]::IsNullOrWhiteSpace($legacyUser)) {
            Write-Warning "Variavel DB_USER esta obsoleta; padronize para DB_USERNAME."
            $dbUsername = $legacyUser
        }
    }
    $dbPassword = Get-EnvValue $envMap "DB_PASSWORD"

    foreach ($pair in @(
        @{ Name = "DB_NAME"; Value = $dbName },
        @{ Name = "DB_USERNAME"; Value = $dbUsername },
        @{ Name = "DB_PASSWORD"; Value = $dbPassword }
    )) {
        if ([string]::IsNullOrWhiteSpace($pair.Value)) {
            throw "Variavel obrigatoria ausente: $($pair.Name)"
        }
    }

    $resolvedContainer = Resolve-DbContainerAuto -RequestedName $ContainerName
    $nativeDump = Resolve-MysqlTool -ToolName "mysqldump"
    $envDbMode = Get-EnvValue $envMap "DB_MODE"
    $effectiveMode = $Mode
    if ($effectiveMode -eq "auto") {
        $explicitNativeTarget = (-not [string]::IsNullOrWhiteSpace($TargetHost)) -or ($TargetPort -gt 0)
        if (-not $explicitNativeTarget -and -not [string]::IsNullOrWhiteSpace($envDbMode) -and $envDbMode.Trim().ToLowerInvariant() -eq "container") {
            if (-not (Test-ContainerRunning -Name $resolvedContainer)) {
                throw "DB_MODE=container configurada, mas o container '$resolvedContainer' nao esta em execucao. Inicie a stack Docker ou informe -Mode native."
            }
            $effectiveMode = "container"
        } elseif ($null -ne $nativeDump) {
            $effectiveMode = "native"
        } elseif (Test-ContainerRunning -Name $resolvedContainer) {
            $effectiveMode = "container"
        } else {
            throw "Nem 'mysqldump' nativo nem o container em execucao '$resolvedContainer' estao disponiveis."
        }
    }

    if ($effectiveMode -eq "native" -and $null -eq $nativeDump) {
        throw "Modo native selecionado, mas 'mysqldump' nao foi encontrado."
    }
    if ($effectiveMode -eq "container" -and -not (Test-ContainerRunning -Name $resolvedContainer)) {
        throw "Container MySQL '$resolvedContainer' nao esta em execucao."
    }

    $resolvedOutput = Resolve-CallerPath $OutputDirectory
    New-Item -ItemType Directory -Force -Path $resolvedOutput | Out-Null

    $timestamp = Get-Date -Format "yyyyMMdd-HHmmss"
    $rawSqlFile = Join-Path $resolvedOutput "apex-$dbName-$timestamp.sql"

    $effectiveUser = $dbUsername
    $effectivePass = $dbPassword
    $backupUserEnv = Get-EnvValue $envMap "BACKUP_DB_USERNAME"
    $backupPassEnv = Get-EnvValue $envMap "BACKUP_DB_PASSWORD"
    $rootPassEnv = Get-EnvValue $envMap "MYSQL_ROOT_PASSWORD"

    if (-not [string]::IsNullOrWhiteSpace($backupUserEnv) -and -not [string]::IsNullOrWhiteSpace($backupPassEnv)) {
        $effectiveUser = $backupUserEnv
        $effectivePass = $backupPassEnv
    } elseif ($effectiveMode -eq "container") {
        if (-not [string]::IsNullOrWhiteSpace($rootPassEnv)) {
            $effectiveUser = "root"
            $effectivePass = $rootPassEnv
        } else {
            $containerUser = Get-EnvValue $envMap "CONTAINER_DB_USERNAME"
            if (-not [string]::IsNullOrWhiteSpace($containerUser)) {
                $effectiveUser = $containerUser
            } elseif ($effectiveUser -eq "root") {
                Write-Warning "Modo container usa usuario de aplicacao nao-root ('apex_app') quando .env mantem DB_USERNAME=root."
                $effectiveUser = "apex_app"
            }
        }
    }

    $pitrIncluded = $true
    $dumpResult = Invoke-DumpProcess -EffectiveMode $effectiveMode -NativeDumpPath $nativeDump -ResolvedContainer $resolvedContainer `
        -DbHost $dbHost -DbPortRaw $dbPortRaw -EffectiveUser $effectiveUser -EffectivePassword $effectivePass `
        -DbName $dbName -DumpFile $rawSqlFile -IncludeBinlogPos $true

    if ($dumpResult.ExitCode -ne 0 -and $dumpResult.Stderr -match 'RELOAD|FLUSH_TABLES|BINLOG_ADMIN|REPLICATION CLIENT|Access denied') {
        Write-Warning "Usuario '$effectiveUser' sem privilegio RELOAD/REPLICATION CLIENT para --source-data=2 --flush-logs; executando fallback sem coordenada de binlog PITR."
        $pitrIncluded = $false
        $dumpResult = Invoke-DumpProcess -EffectiveMode $effectiveMode -NativeDumpPath $nativeDump -ResolvedContainer $resolvedContainer `
            -DbHost $dbHost -DbPortRaw $dbPortRaw -EffectiveUser $effectiveUser -EffectivePassword $effectivePass `
            -DbName $dbName -DumpFile $rawSqlFile -IncludeBinlogPos $false
    }

    if ($dumpResult.ExitCode -ne 0) {
        if (Test-Path -LiteralPath $rawSqlFile) { Remove-Item -LiteralPath $rawSqlFile -Force -ErrorAction SilentlyContinue }
        throw "mysqldump falhou (exit $($dumpResult.ExitCode)): $($dumpResult.Stderr.Trim())"
    }

    $rawFileInfo = Get-Item -LiteralPath $rawSqlFile
    if ($rawFileInfo.Length -le 0) {
        Remove-Item -LiteralPath $rawSqlFile -Force -ErrorAction SilentlyContinue
        throw "Backup vazio: $rawSqlFile"
    }

    $headStream = [System.IO.File]::OpenRead($rawSqlFile)
    $headText = ""
    try {
        $sliceLen = [int]([Math]::Min(8192L, $rawFileInfo.Length))
        $buf = New-Object byte[] $sliceLen
        $read = $headStream.Read($buf, 0, $buf.Length)
        $headText = [System.Text.Encoding]::UTF8.GetString($buf, 0, $read)
        if ($headText -notmatch '(?i)(MySQL dump|mysqldump|CREATE\s+TABLE|SET\s+@|/\*!|INSERT\s+INTO|DROP\s+TABLE)') {
            throw "Arquivo de backup gerado nao possui cabecalho SQL valido: $rawSqlFile"
        }
    } finally {
        $headStream.Dispose()
    }

    $binlogFile = ""
    $binlogPos = ""
    if ($headText -match "(?:SOURCE_LOG_FILE|MASTER_LOG_FILE)='([^']+)',\s*(?:SOURCE_LOG_POS|MASTER_LOG_POS)=(\d+)") {
        $binlogFile = $Matches[1]
        $binlogPos = $Matches[2]
    }

    $finalFile = $rawSqlFile
    if (-not $NoCompress) {
        $gzFile = "$rawSqlFile.gz"
        Compress-FileGzip -SourcePath $rawSqlFile -DestPath $gzFile
        Remove-Item -LiteralPath $rawSqlFile -Force
        $finalFile = $gzFile
    }

    $encKey = Get-EnvValue $envMap "APEX_BACKUP_ENCRYPTION_KEY"
    $isEncrypted = $false
    if (-not [string]::IsNullOrWhiteSpace($encKey)) {
        $encFile = "$finalFile.enc"
        Protect-BackupAesGcm -InputPath $finalFile -OutputPath $encFile -Passphrase $encKey
        Remove-Item -LiteralPath $finalFile -Force
        $finalFile = $encFile
        $isEncrypted = $true
    }

    $finalInfo = Get-Item -LiteralPath $finalFile
    $checksum = (Get-FileHash -LiteralPath $finalFile -Algorithm SHA256).Hash.ToLowerInvariant()
    $shaFile = "$finalFile.sha256"
    $utf8NoBom = New-Object System.Text.UTF8Encoding($false)
    [System.IO.File]::WriteAllText($shaFile, "$checksum *$($finalInfo.Name)`n", $utf8NoBom)

    $binlogPosNum = if ([string]::IsNullOrWhiteSpace($binlogPos)) { $null } else { [int64]$binlogPos }
    $manifestObj = [ordered]@{
        file           = $finalInfo.Name
        sizeBytes      = $finalInfo.Length
        sha256         = $checksum
        database       = $dbName
        mode           = $effectiveMode
        compressed     = (-not $NoCompress)
        encrypted      = $isEncrypted
        pitrBinlog     = $pitrIncluded
        binlogFile     = $binlogFile
        binlogPos      = $binlogPos
        binlogPosition = $binlogPosNum
        createdAtUtc   = (Get-Date).ToUniversalTime().ToString("o")
    }
    $manifestFile = "$finalFile.manifest.json"
    [System.IO.File]::WriteAllText($manifestFile, ($manifestObj | ConvertTo-Json -Depth 4), $utf8NoBom)

    $s3Uri = Get-EnvValue $envMap "APEX_BACKUP_S3_URI"
    if (-not [string]::IsNullOrWhiteSpace($s3Uri)) {
        $s3Base = $s3Uri.TrimEnd("/")
        $awsCmd = Get-Command aws -ErrorAction SilentlyContinue | Select-Object -First 1
        $rcloneCmd = Get-Command rclone -ErrorAction SilentlyContinue | Select-Object -First 1
        $s3Endpoint = Get-EnvValue $envMap "APEX_BACKUP_S3_ENDPOINT"
        if ($null -ne $awsCmd) {
            foreach ($artifact in @($finalFile, $shaFile, $manifestFile)) {
                $awsArgs = @("s3", "cp", $artifact, "$s3Base/$([IO.Path]::GetFileName($artifact))")
                if (-not [string]::IsNullOrWhiteSpace($s3Endpoint)) {
                    $awsArgs += @("--endpoint-url", $s3Endpoint)
                }
                & $awsCmd.Source @awsArgs
                if ($LASTEXITCODE -ne 0) {
                    throw "Upload S3/R2 falhou para '$artifact' (exit $LASTEXITCODE)."
                }
            }
            Write-Output "Upload off-site S3/R2 concluido para: $s3Base"
        } elseif ($null -ne $rcloneCmd) {
            foreach ($artifact in @($finalFile, $shaFile, $manifestFile)) {
                & $rcloneCmd.Source copy $artifact $s3Base
                if ($LASTEXITCODE -ne 0) {
                    throw "Upload rclone falhou para '$artifact' (exit $LASTEXITCODE)."
                }
            }
            Write-Output "Upload off-site rclone concluido para: $s3Base"
        } else {
            throw "APEX_BACKUP_S3_URI configurado, mas nem 'aws' CLI nem 'rclone' foram encontrados."
        }
    }

    if ($PruneExpired -and $RetentionDays -gt 0) {
        $cutoff = (Get-Date).AddDays(-1 * $RetentionDays)
        Get-ChildItem -LiteralPath $resolvedOutput -Filter "apex-*.sql*" -File |
            Where-Object {
                $_.Name -notmatch '\.(sha256|manifest\.json)$' -and
                $_.FullName -ne $finalInfo.FullName -and
                $_.LastWriteTime -lt $cutoff
            } |
            ForEach-Object {
                Remove-Item -LiteralPath $_.FullName -Force
                foreach ($ext in @(".sha256", ".manifest.json")) {
                    $sidecar = "$($_.FullName)$ext"
                    if (Test-Path -LiteralPath $sidecar -PathType Leaf) {
                        Remove-Item -LiteralPath $sidecar -Force
                    }
                }
            }
    }

    Write-Output "Backup criado ($effectiveMode): $finalFile ($($finalInfo.Length) bytes) [gzip=$(-not $NoCompress), aes256gcm=$isEncrypted, pitr=$pitrIncluded]"
    if (-not [string]::IsNullOrWhiteSpace($binlogFile)) {
        Write-Output "Coordenada PITR: binlog=$binlogFile pos=$binlogPos"
    }
    Write-Output "SHA-256 gravado: $shaFile ($checksum)"
    Write-Output "Manifest gravado: $manifestFile"
    if (-not $PruneExpired) {
        Write-Output "Backups anteriores preservados (use -PruneExpired -RetentionDays <N> para limpeza explicita)."
    } else {
        Write-Output "Retencao aplicada: $RetentionDays dias."
    }
} catch {
    Send-FailureWebhook -Url $effectiveWebhook -Database $dbNameForAlert -ErrorMessage $_.Exception.Message
    throw
}
