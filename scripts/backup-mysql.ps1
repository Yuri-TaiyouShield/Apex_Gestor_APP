#requires -Version 5.1
[CmdletBinding()]
param(
    [string]$OutputDirectory = ".\backups",
    [int]$RetentionDays = 0,
    [switch]$PruneExpired,
    [string]$EnvFile = "",
    [ValidateSet("auto", "native", "container")]
    [string]$Mode = "auto",
    [string]$ContainerName = "apex-gestor-db",
    [string]$TargetHost = "",
    [int]$TargetPort = 0,
    [string]$DatabaseName = ""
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

$resolvedEnvPath = if ([string]::IsNullOrWhiteSpace($EnvFile)) { Join-Path $RepoRoot ".env" } else { Resolve-CallerPath $EnvFile }
$envMap = Get-MergedEnvMap -PathToEnv $resolvedEnvPath

$dbHost = if (-not [string]::IsNullOrWhiteSpace($TargetHost)) { $TargetHost } else { Get-EnvValue $envMap "DB_HOST" }
if ([string]::IsNullOrWhiteSpace($dbHost)) { $dbHost = "127.0.0.1" }

$dbPortRaw = if ($TargetPort -gt 0) { [string]$TargetPort } else { Get-EnvValue $envMap "DB_PORT" }
if ([string]::IsNullOrWhiteSpace($dbPortRaw)) { $dbPortRaw = "3306" }
if ($dbPortRaw -notmatch '^\d+$') {
    throw "Valor invalido para DB_PORT: $dbPortRaw"
}

$dbName = if (-not [string]::IsNullOrWhiteSpace($DatabaseName)) { $DatabaseName } else { Get-EnvValue $envMap "DB_NAME" }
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

$nativeDump = Resolve-MysqlTool -ToolName "mysqldump"
$envDbMode = Get-EnvValue $envMap "DB_MODE"
$effectiveMode = $Mode
if ($effectiveMode -eq "auto") {
    $explicitNativeTarget = (-not [string]::IsNullOrWhiteSpace($TargetHost)) -or ($TargetPort -gt 0)
    if (-not $explicitNativeTarget -and -not [string]::IsNullOrWhiteSpace($envDbMode) -and $envDbMode.Trim().ToLowerInvariant() -eq "container") {
        if (-not (Test-ContainerRunning -Name $ContainerName)) {
            throw "DB_MODE=container configurada, mas o container '$ContainerName' nao esta em execucao. Inicie a stack Docker ou informe -Mode native."
        }
        $effectiveMode = "container"
    } elseif ($null -ne $nativeDump) {
        $effectiveMode = "native"
    } elseif (Test-ContainerRunning -Name $ContainerName) {
        $effectiveMode = "container"
    } else {
        throw "Nem 'mysqldump' nativo nem o container em execucao '$ContainerName' estao disponiveis."
    }
}

$resolvedOutput = Resolve-CallerPath $OutputDirectory
New-Item -ItemType Directory -Force -Path $resolvedOutput | Out-Null

$timestamp = Get-Date -Format "yyyyMMdd-HHmmss"
$dumpFile = Join-Path $resolvedOutput "apex-$dbName-$timestamp.sql"

$dumpCommonArgs = @(
    "--single-transaction",
    "--routines",
    "--events",
    "--triggers",
    "--hex-blob",
    "--default-character-set=utf8mb4",
    "--set-gtid-purged=OFF"
)

$effectiveUser = $dbUsername
if ($effectiveMode -eq "container") {
    $containerUser = Get-EnvValue $envMap "CONTAINER_DB_USERNAME"
    if (-not [string]::IsNullOrWhiteSpace($containerUser)) {
        $effectiveUser = $containerUser
    } elseif ($effectiveUser -eq "root") {
        Write-Warning "Modo container usa usuario de aplicacao nao-root ('apex_app') quando .env mantem DB_USERNAME=root."
        $effectiveUser = "apex_app"
    }
}
$dumpCommonArgs += "--user=$effectiveUser"

if ($effectiveMode -eq "native") {
    if ($null -eq $nativeDump) {
        throw "Modo native selecionado, mas 'mysqldump' nao foi encontrado."
    }
    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = $nativeDump
    $argsList = @(
        "--host=$dbHost",
        "--port=$dbPortRaw"
    ) + $dumpCommonArgs + @(
        "--result-file=$dumpFile",
        $dbName
    )
    $psi.Arguments = ($argsList | ForEach-Object { Quote-Arg $_ }) -join " "
    $psi.UseShellExecute = $false
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true
    $psi.CreateNoWindow = $true
    $psi.EnvironmentVariables["MYSQL_PWD"] = $dbPassword

    $proc = [System.Diagnostics.Process]::Start($psi)
    $stdoutTask = $proc.StandardOutput.ReadToEndAsync()
    $stderrText = $proc.StandardError.ReadToEnd()
    $proc.WaitForExit()
    $null = $stdoutTask.GetAwaiter().GetResult()
    if ($proc.ExitCode -ne 0) {
        if (Test-Path -LiteralPath $dumpFile) { Remove-Item -LiteralPath $dumpFile -Force -ErrorAction SilentlyContinue }
        throw "mysqldump falhou (exit $($proc.ExitCode)): $($stderrText.Trim())"
    }
} else {
    $dockerCmd = Get-Command docker -ErrorAction Stop | Select-Object -First 1
    if (-not (Test-ContainerRunning -Name $ContainerName)) {
        throw "Container MySQL '$ContainerName' nao esta em execucao."
    }
    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = $dockerCmd.Source
    $execArgs = @(
        "exec",
        "-i",
        "-e",
        "MYSQL_PWD",
        $ContainerName,
        "mysqldump",
        "--host=127.0.0.1",
        "--port=3306"
    ) + $dumpCommonArgs + @($dbName)
    $psi.Arguments = ($execArgs | ForEach-Object { Quote-Arg $_ }) -join " "
    $psi.UseShellExecute = $false
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true
    $psi.CreateNoWindow = $true
    $psi.EnvironmentVariables["MYSQL_PWD"] = $dbPassword

    $proc = [System.Diagnostics.Process]::Start($psi)
    $stderrTask = $proc.StandardError.ReadToEndAsync()
    $outStream = [System.IO.File]::Open($dumpFile, [System.IO.FileMode]::Create, [System.IO.FileAccess]::Write, [System.IO.FileShare]::None)
    try {
        $proc.StandardOutput.BaseStream.CopyTo($outStream, 65536)
    } finally {
        $outStream.Dispose()
    }
    $proc.WaitForExit()
    $stderrText = $stderrTask.GetAwaiter().GetResult()
    if ($proc.ExitCode -ne 0) {
        if (Test-Path -LiteralPath $dumpFile) { Remove-Item -LiteralPath $dumpFile -Force -ErrorAction SilentlyContinue }
        throw "mysqldump via container '$ContainerName' falhou (exit $($proc.ExitCode)): $($stderrText.Trim())"
    }
}

$file = Get-Item -LiteralPath $dumpFile
if ($file.Length -le 0) {
    Remove-Item -LiteralPath $dumpFile -Force -ErrorAction SilentlyContinue
    throw "Backup vazio: $dumpFile"
}

$headStream = [System.IO.File]::OpenRead($dumpFile)
try {
    $sliceLen = [int]([Math]::Min(4096L, $file.Length))
    $buf = New-Object byte[] $sliceLen
    $read = $headStream.Read($buf, 0, $buf.Length)
    $headText = [System.Text.Encoding]::UTF8.GetString($buf, 0, $read)
    if ($headText -notmatch '(?i)(MySQL dump|mysqldump|CREATE\s+TABLE|SET\s+@|/\*!|INSERT\s+INTO|DROP\s+TABLE)') {
        $headStream.Dispose()
        Remove-Item -LiteralPath $dumpFile -Force -ErrorAction SilentlyContinue
        throw "Arquivo de backup gerado nao possui cabecalho SQL valido: $dumpFile"
    }
} finally {
    $headStream.Dispose()
}

$checksum = (Get-FileHash -LiteralPath $dumpFile -Algorithm SHA256).Hash.ToLowerInvariant()
$shaFile = "$dumpFile.sha256"
[System.IO.File]::WriteAllText($shaFile, "$checksum *$($file.Name)`n", (New-Object System.Text.UTF8Encoding($false)))

if ($PruneExpired -and $RetentionDays -gt 0) {
    $cutoff = (Get-Date).AddDays(-1 * $RetentionDays)
    Get-ChildItem -LiteralPath $resolvedOutput -Filter "apex-*.sql" -File |
        Where-Object { $_.FullName -ne $file.FullName -and $_.LastWriteTime -lt $cutoff } |
        ForEach-Object {
            Remove-Item -LiteralPath $_.FullName -Force
            $sidecar = "$($_.FullName).sha256"
            if (Test-Path -LiteralPath $sidecar -PathType Leaf) {
                Remove-Item -LiteralPath $sidecar -Force
            }
        }
}

Write-Output "Backup criado ($effectiveMode): $dumpFile ($($file.Length) bytes)"
Write-Output "SHA-256 gravado: $shaFile ($checksum)"
if (-not $PruneExpired) {
    Write-Output "Backups anteriores preservados (use -PruneExpired -RetentionDays <N> para limpeza explicita)."
} else {
    Write-Output "Retencao aplicada: $RetentionDays dias."
}
