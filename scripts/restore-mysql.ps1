#requires -Version 5.1
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [Alias("BackupFile")]
    [string]$SqlFile,
    [switch]$AllowDataLoss,
    [string]$ConfirmDatabase = "",
    [string]$EnvFile = "",
    [ValidateSet("auto", "native", "container")]
    [string]$Mode = "auto",
    [string]$ContainerName = "apex-gestor-db",
    [string]$Environment = "",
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

function Assert-NotProduction {
    param(
        [string]$ExplicitEnvironment,
        [hashtable]$EnvMap
    )

    $candidates = @(
        $ExplicitEnvironment,
        (Get-EnvValue $EnvMap "SPRING_PROFILES_ACTIVE"),
        (Get-EnvValue $EnvMap "APEX_ENV"),
        (Get-EnvValue $EnvMap "APP_ENV")
    )
    foreach ($candidate in $candidates) {
        if ([string]::IsNullOrWhiteSpace($candidate)) {
            continue
        }
        foreach ($token in ($candidate -split '[,;\s]+')) {
            $norm = $token.Trim().ToLowerInvariant()
            if ($norm -eq "prod" -or $norm -eq "production") {
                throw "BLOQUEADO: restore automatico em ambiente de producao ('$token') e proibido por seguranca."
            }
        }
    }
}

function Resolve-MysqlClient {
    $cmd = Get-Command mysql -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($null -ne $cmd) {
        return $cmd.Source
    }
    if ($env:OS -match 'Windows' -or $env:ComSpec) {
        $candidates = @(
            (Join-Path $env:ProgramFiles "MySQL\MySQL Server 8.4\bin\mysql.exe"),
            (Join-Path $env:ProgramFiles "MySQL\MySQL Server 8.0\bin\mysql.exe")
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

Assert-NotProduction -ExplicitEnvironment $Environment -EnvMap $envMap

if (-not $AllowDataLoss) {
    throw "Restore sobrescreve dados. Reexecute com -AllowDataLoss apos confirmar o banco alvo."
}

$resolvedSqlFile = Resolve-CallerPath $SqlFile
if (-not (Test-Path -LiteralPath $resolvedSqlFile -PathType Leaf)) {
    throw "Arquivo de backup nao encontrado: $resolvedSqlFile"
}

$fileInfo = Get-Item -LiteralPath $resolvedSqlFile
if ($fileInfo.Length -le 0) {
    throw "Arquivo de backup vazio (0 bytes): $resolvedSqlFile"
}

$shaFile = "$resolvedSqlFile.sha256"
if (-not (Test-Path -LiteralPath $shaFile -PathType Leaf)) {
    throw "Arquivo de checksum SHA-256 obrigatorio nao encontrado: $shaFile"
}

$shaRaw = ([System.IO.File]::ReadAllText($shaFile, [System.Text.Encoding]::UTF8)).Trim()
if ($shaRaw -notmatch '^\s*([A-Fa-f0-9]{64})(?:[ \t]+\*?([^\r\n]+))?\s*$') {
    throw "Formato invalido no arquivo SHA-256: $shaFile"
}
$expectedHash = $Matches[1].ToLowerInvariant()
$recordedFileName = if ($Matches[2]) { $Matches[2].Trim() } else { "" }
if (-not [string]::IsNullOrWhiteSpace($recordedFileName) -and
    ([IO.Path]::GetFileName($recordedFileName) -ne $fileInfo.Name)) {
    throw "Arquivo SHA-256 referencia '$recordedFileName', divergente de '$($fileInfo.Name)'."
}

$actualHash = (Get-FileHash -LiteralPath $resolvedSqlFile -Algorithm SHA256).Hash.ToLowerInvariant()
if ($actualHash -ne $expectedHash) {
    throw "Checksum SHA-256 divergente para '$resolvedSqlFile'. Esperado: $expectedHash | Obtido: $actualHash"
}

$headStream = [System.IO.File]::OpenRead($resolvedSqlFile)
try {
    $sliceLen = [int]([Math]::Min(4096L, $fileInfo.Length))
    $buf = New-Object byte[] $sliceLen
    $read = $headStream.Read($buf, 0, $buf.Length)
    $headSlice = $buf[0..([Math]::Max(0, $read - 1))]
    if ($headSlice -contains 0) {
        throw "Arquivo de backup contem bytes nulos no cabecalho (nao parece dump SQL textual): $resolvedSqlFile"
    }
    $headText = [System.Text.Encoding]::UTF8.GetString($buf, 0, $read)
    if ($headText -notmatch '(?i)(MySQL dump|mysqldump|CREATE\s+|SET\s+|/\*!|INSERT\s+INTO|DROP\s+TABLE|-- )') {
        throw "Integridade basica falhou: cabecalho do arquivo nao parece um dump SQL valido."
    }
} finally {
    $headStream.Dispose()
}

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

if ([string]::IsNullOrWhiteSpace($ConfirmDatabase)) {
    if (-not [Environment]::UserInteractive) {
        throw "Confirmacao explicita obrigatoria em modo nao interativo: informe -ConfirmDatabase `"$dbName`"."
    }
    $typed = Read-Host "CONFIRMACAO: Digite exatamente '$dbName' para aplicar o restore e sobrescrever dados em $($dbHost):$($dbPortRaw)/$dbName"
    if ($typed -ne $dbName) {
        throw "Restore cancelado: confirmacao divergente do banco alvo '$dbName'."
    }
} elseif ($ConfirmDatabase -ne $dbName) {
    throw "ConfirmDatabase '$ConfirmDatabase' diverge do banco alvo '$dbName'. Operacao abortada."
}

$nativeMysql = Resolve-MysqlClient
$envDbMode = Get-EnvValue $envMap "DB_MODE"
$effectiveMode = $Mode
if ($effectiveMode -eq "auto") {
    $explicitNativeTarget = (-not [string]::IsNullOrWhiteSpace($TargetHost)) -or ($TargetPort -gt 0)
    if (-not $explicitNativeTarget -and -not [string]::IsNullOrWhiteSpace($envDbMode) -and $envDbMode.Trim().ToLowerInvariant() -eq "container") {
        if (-not (Test-ContainerRunning -Name $ContainerName)) {
            throw "DB_MODE=container configurada, mas o container '$ContainerName' nao esta em execucao. Inicie a stack Docker ou informe -Mode native."
        }
        $effectiveMode = "container"
    } elseif ($null -ne $nativeMysql) {
        $effectiveMode = "native"
    } elseif (Test-ContainerRunning -Name $ContainerName) {
        $effectiveMode = "container"
    } else {
        throw "Nem 'mysql' nativo nem o container em execucao '$ContainerName' estao disponiveis."
    }
}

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

$psi = New-Object System.Diagnostics.ProcessStartInfo
if ($effectiveMode -eq "native") {
    if ($null -eq $nativeMysql) {
        throw "Modo native selecionado, mas cliente 'mysql' nao foi encontrado."
    }
    $psi.FileName = $nativeMysql
    $argsList = @(
        "--host=$dbHost",
        "--port=$dbPortRaw",
        "--user=$effectiveUser",
        "--database=$dbName",
        "--binary-mode=1",
        "--default-character-set=utf8mb4"
    )
    $psi.Arguments = ($argsList | ForEach-Object { Quote-Arg $_ }) -join " "
} else {
    $dockerCmd = Get-Command docker -ErrorAction Stop | Select-Object -First 1
    if (-not (Test-ContainerRunning -Name $ContainerName)) {
        throw "Container MySQL '$ContainerName' nao esta em execucao."
    }
    $psi.FileName = $dockerCmd.Source
    $argsList = @(
        "exec",
        "-i",
        "-e",
        "MYSQL_PWD",
        $ContainerName,
        "mysql",
        "--host=127.0.0.1",
        "--port=3306",
        "--user=$effectiveUser",
        "--database=$dbName",
        "--binary-mode=1",
        "--default-character-set=utf8mb4"
    )
    $psi.Arguments = ($argsList | ForEach-Object { Quote-Arg $_ }) -join " "
}

$psi.UseShellExecute = $false
$psi.RedirectStandardInput = $true
$psi.RedirectStandardOutput = $true
$psi.RedirectStandardError = $true
$psi.CreateNoWindow = $true
$psi.EnvironmentVariables["MYSQL_PWD"] = $dbPassword

$proc = [System.Diagnostics.Process]::Start($psi)
$stdoutTask = $proc.StandardOutput.ReadToEndAsync()
$stderrTask = $proc.StandardError.ReadToEndAsync()

$inStream = [System.IO.File]::OpenRead($resolvedSqlFile)
try {
    $inStream.CopyTo($proc.StandardInput.BaseStream, 65536)
    $proc.StandardInput.BaseStream.Flush()
} finally {
    $inStream.Dispose()
    $proc.StandardInput.Close()
}

$proc.WaitForExit()
$null = $stdoutTask.GetAwaiter().GetResult()
$stderrText = $stderrTask.GetAwaiter().GetResult()
if ($proc.ExitCode -ne 0) {
    throw "Restore MySQL falhou (exit $($proc.ExitCode)): $($stderrText.Trim())"
}

Write-Output "SHA-256 validado ($actualHash)."
Write-Output "Restore aplicado com streaming binario ($effectiveMode) em $($dbHost):$($dbPortRaw)/$dbName"
Write-Output "Execute a validacao descrita em docs/operacao/backup-restore.md antes de liberar trafego."
