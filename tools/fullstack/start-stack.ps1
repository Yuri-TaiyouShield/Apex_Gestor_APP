$ErrorActionPreference = 'Stop'

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$envFile = Join-Path $repoRoot '.env'
if (-not (Test-Path -LiteralPath $envFile)) {
    throw "Arquivo .env nao encontrado em $repoRoot. Copie .env.example para .env e defina DB_PASSWORD e APEX_JWT_SECRET antes de iniciar."
}

function Get-DotEnvPort {
    param(
        [string]$Path,
        [string]$Key,
        [int]$DefaultPort
    )
    foreach ($line in Get-Content -LiteralPath $Path -Encoding UTF8) {
        $trimmed = $line.Trim()
        if (-not $trimmed -or $trimmed.StartsWith('#') -or -not $trimmed.Contains('=')) {
            continue
        }
        $parts = $trimmed.Split('=', 2)
        if ($parts[0].Trim() -eq $Key) {
            $raw = $parts[1].Trim().Trim("'`"")
            $parsed = 0
            if ([int]::TryParse($raw, [ref]$parsed) -and $parsed -ge 1 -and $parsed -le 65535) {
                return $parsed
            }
        }
    }
    return $DefaultPort
}

function Invoke-NativeCompose {
    param([string[]]$Arguments)
    $previous = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        & docker @Arguments
        return $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previous
    }
}

$apiPort = Get-DotEnvPort -Path $envFile -Key 'HOST_API_PORT' -DefaultPort 8080
$webStaffPort = Get-DotEnvPort -Path $envFile -Key 'HOST_WEB_STAFF_PORT' -DefaultPort 4200
$webClientPort = Get-DotEnvPort -Path $envFile -Key 'HOST_WEB_CLIENT_PORT' -DefaultPort 4201

$composeArgs = @(
    'compose',
    '--env-file', $envFile,
    '-f', (Join-Path $repoRoot 'compose.yaml'),
    '-f', (Join-Path $repoRoot 'compose.dev.yaml'),
    '--profile', 'full',
    'up', '-d', '--build'
)

$exitCode = Invoke-NativeCompose -Arguments $composeArgs
if ($exitCode -ne 0) {
    throw "Falha ao subir stack Compose em $repoRoot (exit code $exitCode)."
}

$apiHealthUrl = "http://127.0.0.1:$apiPort/actuator/health"
$staffHealthUrl = "http://127.0.0.1:$webStaffPort/healthz"
$clientHealthUrl = "http://127.0.0.1:$webClientPort/healthz"

for ($attempt = 1; $attempt -le 60; $attempt++) {
    try {
        $health = Invoke-RestMethod -Uri $apiHealthUrl -TimeoutSec 3
        $staffResp = Invoke-WebRequest -Uri $staffHealthUrl -UseBasicParsing -TimeoutSec 3
        $clientResp = Invoke-WebRequest -Uri $clientHealthUrl -UseBasicParsing -TimeoutSec 3
        if ($health.status -eq 'UP' -and $staffResp.StatusCode -eq 200 -and $clientResp.StatusCode -eq 200) {
            Write-Host "API pronta: $apiHealthUrl"
            Write-Host "Web Staff pronto: http://127.0.0.1:$webStaffPort"
            Write-Host "Web Client pronto: http://127.0.0.1:$webClientPort"
            exit 0
        }
    } catch {
        Start-Sleep -Seconds 2
    }
}

throw "Servicos nao ficaram prontos em $apiHealthUrl / :$webStaffPort / :$webClientPort. Consulte: docker compose -f `"$repoRoot\compose.yaml`" -f `"$repoRoot\compose.dev.yaml`" logs"
