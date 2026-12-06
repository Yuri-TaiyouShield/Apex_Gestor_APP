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
    [string]$ContainerName = "",
    [string]$Environment = "",
    [string]$TargetHost = "",
    [int]$TargetPort = 0,
    [string]$DatabaseName = "",
    [string]$PitrStopDateTime = "",
    [string]$BinlogDir = "",
    [string]$ManifestFile = "",
    [switch]$SkipGtids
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

function Unprotect-BackupAesGcm {
    param(
        [string]$InputPath,
        [string]$OutputPath,
        [string]$Passphrase
    )
    if ([string]::IsNullOrWhiteSpace($Passphrase)) {
        throw "Arquivo de backup esta criptografado (AES-256-GCM), mas APEX_BACKUP_ENCRYPTION_KEY nao foi definida."
    }
    $nodeCmd = Get-Command node -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($null -eq $nodeCmd) {
        throw "Node.js 20+ e necessario no Windows para descriptografar backup AES-256-GCM."
    }
    $script = @'
const crypto = require('node:crypto');
const fs = require('node:fs');
const [inFile, outFile] = process.argv.slice(1);
const keyStr = process.env.APEX_BACKUP_KEY_TMP || '';
const stat = fs.statSync(inFile);
if (stat.size < 52) {
  console.error('Arquivo criptografado truncado.');
  process.exit(1);
}
const inFd = fs.openSync(inFile, 'r');
try {
  const header = Buffer.alloc(52);
  fs.readSync(inFd, header, 0, 52, 0);
  if (header.subarray(0, 8).toString('ascii') !== 'APEXGCM1') {
    console.error('Cabecalho APEXGCM1 invalido.');
    process.exit(1);
  }
  const salt = header.subarray(8, 24);
  const iv = header.subarray(24, 36);
  const tag = header.subarray(36, 52);
  const key = crypto.pbkdf2Sync(keyStr, salt, 200000, 32, 'sha256');
  const decipher = crypto.createDecipheriv('aes-256-gcm', key, iv);
  decipher.setAuthTag(tag);
  const outFd = fs.openSync(outFile, 'w', 0o600);
  try {
    const buf = Buffer.allocUnsafe(65536);
    let pos = 52;
    while (pos < stat.size) {
      const toRead = Math.min(buf.length, stat.size - pos);
      const bytesRead = fs.readSync(inFd, buf, 0, toRead, pos);
      if (bytesRead <= 0) break;
      pos += bytesRead;
      const dec = decipher.update(buf.subarray(0, bytesRead));
      if (dec.length > 0) fs.writeSync(outFd, dec);
    }
    const finalChunk = decipher.final();
    if (finalChunk.length > 0) fs.writeSync(outFd, finalChunk);
  } finally {
    fs.closeSync(outFd);
  }
} finally {
  fs.closeSync(inFd);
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
        throw "Descriptografia AES-256-GCM falhou (chave incorreta ou arquivo adulterado): $($stderr.Trim()) $($stdout.Trim())"
    }
}

function Expand-FileGzip {
    param(
        [string]$SourcePath,
        [string]$DestPath
    )
    $inStream = [System.IO.File]::OpenRead($SourcePath)
    $gzipStream = New-Object System.IO.Compression.GZipStream($inStream, [System.IO.Compression.CompressionMode]::Decompress)
    $outStream = [System.IO.File]::Create($DestPath)
    try {
        $gzipStream.CopyTo($outStream, 65536)
    } finally {
        $outStream.Dispose()
        $gzipStream.Dispose()
        $inStream.Dispose()
    }
}

$resolvedEnvPath = if ([string]::IsNullOrWhiteSpace($EnvFile)) { Join-Path $RepoRoot ".env" } else { Resolve-CallerPath $EnvFile }
$envMap = Get-MergedEnvMap -PathToEnv $resolvedEnvPath

Assert-NotProduction -ExplicitEnvironment $Environment -EnvMap $envMap

if (-not $AllowDataLoss) {
    throw "Restore sobrescreve dados. Reexecute com -AllowDataLoss apos confirmar o banco alvo."
}

$resolvedInputFile = Resolve-CallerPath $SqlFile
if (-not (Test-Path -LiteralPath $resolvedInputFile -PathType Leaf)) {
    throw "Arquivo de backup nao encontrado: $resolvedInputFile"
}

$fileInfo = Get-Item -LiteralPath $resolvedInputFile
if ($fileInfo.Length -le 0) {
    throw "Arquivo de backup vazio (0 bytes): $resolvedInputFile"
}

$shaFile = "$resolvedInputFile.sha256"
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

$actualHash = (Get-FileHash -LiteralPath $resolvedInputFile -Algorithm SHA256).Hash.ToLowerInvariant()
if ($actualHash -ne $expectedHash) {
    throw "Checksum SHA-256 divergente para '$resolvedInputFile'. Esperado: $expectedHash | Obtido: $actualHash"
}

$tempFiles = New-Object System.Collections.Generic.List[string]
try {
    $workingFile = $resolvedInputFile

    $magicBuf = New-Object byte[] 8
    $fsMagic = [System.IO.File]::OpenRead($workingFile)
    try {
        $magicRead = $fsMagic.Read($magicBuf, 0, 8)
    } finally {
        $fsMagic.Dispose()
    }
    $magicAscii = [System.Text.Encoding]::ASCII.GetString($magicBuf, 0, $magicRead)

    if ($magicAscii -eq "APEXGCM1" -or $workingFile.EndsWith(".enc", [System.StringComparison]::OrdinalIgnoreCase)) {
        $decTemp = [System.IO.Path]::GetTempFileName()
        $tempFiles.Add($decTemp)
        $encKey = Get-EnvValue $envMap "APEX_BACKUP_ENCRYPTION_KEY"
        Unprotect-BackupAesGcm -InputPath $workingFile -OutputPath $decTemp -Passphrase $encKey
        $workingFile = $decTemp
    }

    $gzMagic = New-Object byte[] 2
    $fsGz = [System.IO.File]::OpenRead($workingFile)
    try {
        $gzRead = $fsGz.Read($gzMagic, 0, 2)
    } finally {
        $fsGz.Dispose()
    }
    if (($gzRead -ge 2 -and $gzMagic[0] -eq 0x1F -and $gzMagic[1] -eq 0x8B) -or
        $resolvedInputFile.EndsWith(".gz", [System.StringComparison]::OrdinalIgnoreCase) -or
        $resolvedInputFile.EndsWith(".gz.enc", [System.StringComparison]::OrdinalIgnoreCase)) {
        $sqlTemp = [System.IO.Path]::GetTempFileName()
        $tempFiles.Add($sqlTemp)
        Expand-FileGzip -SourcePath $workingFile -DestPath $sqlTemp
        $workingFile = $sqlTemp
    }

    $resolvedSqlInfo = Get-Item -LiteralPath $workingFile
    $headStream = [System.IO.File]::OpenRead($workingFile)
    try {
        $sliceLen = [int]([Math]::Min(4096L, $resolvedSqlInfo.Length))
        $buf = New-Object byte[] $sliceLen
        $read = $headStream.Read($buf, 0, $buf.Length)
        $headSlice = $buf[0..([Math]::Max(0, $read - 1))]
        if ($headSlice -contains 0) {
            throw "Arquivo de backup contem bytes nulos no cabecalho (nao parece dump SQL textual): $resolvedInputFile"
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

    $resolvedContainer = Resolve-DbContainerAuto -RequestedName $ContainerName
    $nativeMysql = Resolve-MysqlClient -ToolName "mysql"
    $envDbMode = Get-EnvValue $envMap "DB_MODE"
    $effectiveMode = $Mode
    if ($effectiveMode -eq "auto") {
        $explicitNativeTarget = (-not [string]::IsNullOrWhiteSpace($TargetHost)) -or ($TargetPort -gt 0)
        if (-not $explicitNativeTarget -and -not [string]::IsNullOrWhiteSpace($envDbMode) -and $envDbMode.Trim().ToLowerInvariant() -eq "container") {
            if (-not (Test-ContainerRunning -Name $resolvedContainer)) {
                throw "DB_MODE=container configurada, mas o container '$resolvedContainer' nao esta em execucao. Inicie a stack Docker ou informe -Mode native."
            }
            $effectiveMode = "container"
        } elseif ($null -ne $nativeMysql) {
            $effectiveMode = "native"
        } elseif (Test-ContainerRunning -Name $resolvedContainer) {
            $effectiveMode = "container"
        } else {
            throw "Nem 'mysql' nativo nem o container em execucao '$resolvedContainer' estao disponiveis."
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
        if (-not (Test-ContainerRunning -Name $resolvedContainer)) {
            throw "Container MySQL '$resolvedContainer' nao esta em execucao."
        }
        $psi.FileName = $dockerCmd.Source
        $argsList = @(
            "exec",
            "-i",
            "-e",
            "MYSQL_PWD",
            $resolvedContainer,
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

    $inStream = [System.IO.File]::OpenRead($workingFile)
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

    if (-not [string]::IsNullOrWhiteSpace($PitrStopDateTime)) {
        if ([string]::IsNullOrWhiteSpace($BinlogDir) -or -not (Test-Path -LiteralPath $BinlogDir -PathType Container)) {
            throw "PITR solicitado (-PitrStopDateTime), mas -BinlogDir nao foi informado ou nao existe."
        }
        $mysqlbinlog = Resolve-MysqlClient -ToolName "mysqlbinlog"
        if ($null -eq $mysqlbinlog) {
            throw "PITR solicitado, mas 'mysqlbinlog' nao foi encontrado no PATH."
        }

        $resolvedManifest = if (-not [string]::IsNullOrWhiteSpace($ManifestFile)) { Resolve-CallerPath $ManifestFile } else { "$resolvedInputFile.manifest.json" }
        if (-not (Test-Path -LiteralPath $resolvedManifest -PathType Leaf)) {
            throw "PITR exige manifesto com coordenadas de binlog (binlogFile/binlogPosition), mas '$resolvedManifest' nao foi encontrado."
        }
        $manifestJson = Get-Content -LiteralPath $resolvedManifest -Raw -Encoding UTF8 | ConvertFrom-Json
        $startBinlogFile = if ($null -ne $manifestJson.binlogFile) { [string]$manifestJson.binlogFile } else { "" }
        $startBinlogPosRaw = if ($null -ne $manifestJson.binlogPosition -and -not [string]::IsNullOrWhiteSpace([string]$manifestJson.binlogPosition)) {
            [string]$manifestJson.binlogPosition
        } elseif ($null -ne $manifestJson.binlogPos) {
            [string]$manifestJson.binlogPos
        } else {
            ""
        }
        if ([string]::IsNullOrWhiteSpace($startBinlogFile) -or $startBinlogPosRaw -notmatch '^\d+$' -or [int64]$startBinlogPosRaw -le 0) {
            throw "Manifesto '$resolvedManifest' nao contem coordenadas PITR validas (binlogFile='$startBinlogFile', binlogPosition='$startBinlogPosRaw')."
        }
        if ($startBinlogFile -notmatch '^(.+)\.(\d+)$') {
            throw "Formato de arquivo binlog invalido no manifesto: '$startBinlogFile'."
        }
        $binlogPrefix = $Matches[1]
        $startBinlogSeq = [int64]$Matches[2]

        $allBinlogs = Get-ChildItem -LiteralPath $BinlogDir -Filter "$binlogPrefix.*" -File |
            Where-Object { $_.Extension -ne ".index" -and $_.Name -match ('^' + [regex]::Escape($binlogPrefix) + '\.\d+$') } |
            Sort-Object {
                if ($_.Name -match '\.(\d+)$') { [int64]$Matches[1] } else { 0L }
            }
        if (-not $allBinlogs) {
            throw "Nenhum arquivo $binlogPrefix.* encontrado em '$BinlogDir'."
        }

        $hasStartFile = $allBinlogs | Where-Object { $_.Name -eq $startBinlogFile } | Select-Object -First 1
        if ($null -eq $hasStartFile) {
            throw "Binlog inicial '$startBinlogFile' referenciado pelo manifesto nao foi encontrado em '$BinlogDir'."
        }

        $binlogFiles = @(
            $allBinlogs | Where-Object {
                if ($_.Name -match '\.(\d+)$') {
                    [int64]$Matches[1] -ge $startBinlogSeq
                } else {
                    [string]::CompareOrdinal($_.Name, $startBinlogFile) -ge 0
                }
            } | Select-Object -ExpandProperty FullName
        )

        $gtidEnabled = $SkipGtids.IsPresent
        if (-not $gtidEnabled) {
            $gtidPsi = New-Object System.Diagnostics.ProcessStartInfo
            $gtidPsi.FileName = $psi.FileName
            if ($effectiveMode -eq "native") {
                $gtidPsi.Arguments = (@("--host=$dbHost", "--port=$dbPortRaw", "--user=$effectiveUser", "-N", "-B", "-e", "SELECT @@GLOBAL.gtid_mode;") | ForEach-Object { Quote-Arg $_ }) -join " "
            } else {
                $gtidPsi.Arguments = (@("exec", "-i", "-e", "MYSQL_PWD", $resolvedContainer, "mysql", "--host=127.0.0.1", "--port=3306", "--user=$effectiveUser", "-N", "-B", "-e", "SELECT @@GLOBAL.gtid_mode;") | ForEach-Object { Quote-Arg $_ }) -join " "
            }
            $gtidPsi.UseShellExecute = $false
            $gtidPsi.RedirectStandardOutput = $true
            $gtidPsi.RedirectStandardError = $true
            $gtidPsi.CreateNoWindow = $true
            $gtidPsi.EnvironmentVariables["MYSQL_PWD"] = $dbPassword
            $gtidProc = [System.Diagnostics.Process]::Start($gtidPsi)
            $gtidOut = $gtidProc.StandardOutput.ReadToEnd()
            $null = $gtidProc.StandardError.ReadToEnd()
            $gtidProc.WaitForExit()
            if ($gtidProc.ExitCode -eq 0 -and $gtidOut.Trim().ToUpperInvariant().StartsWith("ON")) {
                $gtidEnabled = $true
            }
        }

        $pitrSql = [System.IO.Path]::GetTempFileName()
        $tempFiles.Add($pitrSql)
        $pitrArgs = @("--database=$dbName", "--start-position=$startBinlogPosRaw", "--stop-datetime=$PitrStopDateTime")
        if ($gtidEnabled) {
            $pitrArgs += "--skip-gtids"
        }
        $pitrArgs += "--result-file=$pitrSql"
        $pitrArgs += $binlogFiles
        & $mysqlbinlog @pitrArgs
        if ($LASTEXITCODE -ne 0) {
            throw "mysqlbinlog falhou ao extrair eventos a partir de '${startBinlogFile}:${startBinlogPosRaw}' ate '$PitrStopDateTime'."
        }
        $pitrPsi = New-Object System.Diagnostics.ProcessStartInfo
        $pitrPsi.FileName = $psi.FileName
        $pitrPsi.Arguments = $psi.Arguments
        $pitrPsi.UseShellExecute = $false
        $pitrPsi.RedirectStandardInput = $true
        $pitrPsi.RedirectStandardOutput = $true
        $pitrPsi.RedirectStandardError = $true
        $pitrPsi.CreateNoWindow = $true
        $pitrPsi.EnvironmentVariables["MYSQL_PWD"] = $dbPassword
        $pitrProc = [System.Diagnostics.Process]::Start($pitrPsi)
        $pitrOutTask = $pitrProc.StandardOutput.ReadToEndAsync()
        $pitrErrTask = $pitrProc.StandardError.ReadToEndAsync()
        $pitrStream = [System.IO.File]::OpenRead($pitrSql)
        try {
            $pitrStream.CopyTo($pitrProc.StandardInput.BaseStream, 65536)
            $pitrProc.StandardInput.BaseStream.Flush()
        } finally {
            $pitrStream.Dispose()
            $pitrProc.StandardInput.Close()
        }
        $pitrProc.WaitForExit()
        $null = $pitrOutTask.GetAwaiter().GetResult()
        $pitrErr = $pitrErrTask.GetAwaiter().GetResult()
        if ($pitrProc.ExitCode -ne 0) {
            throw "Replay PITR falhou (exit $($pitrProc.ExitCode)): $($pitrErr.Trim())"
        }
        Write-Output "PITR aplicado via mysqlbinlog a partir de '${startBinlogFile}:${startBinlogPosRaw}' (skip-gtids=$gtidEnabled) ate '$PitrStopDateTime'."
    }

    Write-Output "SHA-256 validado ($actualHash)."
    Write-Output "Restore aplicado com streaming binario ($effectiveMode) em $($dbHost):$($dbPortRaw)/$dbName"
    Write-Output "Execute a validacao descrita em docs/operacao/backup-restore.md antes de liberar trafego."
} finally {
    foreach ($tmp in $tempFiles) {
        if (-not [string]::IsNullOrWhiteSpace($tmp) -and (Test-Path -LiteralPath $tmp)) {
            Remove-Item -LiteralPath $tmp -Force -ErrorAction SilentlyContinue
        }
    }
}
