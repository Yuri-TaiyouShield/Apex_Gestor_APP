$ErrorActionPreference = 'Stop'

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$envFile = Join-Path $repoRoot '.env'

$composeArgs = @('compose')
if (Test-Path -LiteralPath $envFile) {
    $composeArgs += @('--env-file', $envFile)
}
$composeArgs += @(
    '-f', (Join-Path $repoRoot 'compose.yaml'),
    '-f', (Join-Path $repoRoot 'compose.dev.yaml'),
    '--profile', 'full',
    '--profile', 'messaging',
    'stop'
)

$previous = $ErrorActionPreference
$ErrorActionPreference = 'Continue'
try {
    & docker @composeArgs
    $exitCode = $LASTEXITCODE
} finally {
    $ErrorActionPreference = $previous
}

if ($exitCode -ne 0) {
    throw "Falha ao interromper stack Compose em $repoRoot (exit code $exitCode)."
}
