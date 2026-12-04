$ErrorActionPreference = "Stop"
$repoRoot = Resolve-Path (Join-Path (Join-Path $PSScriptRoot "..") "..")
$auditScript = Join-Path (Join-Path $repoRoot "scripts") "audit-spring-data-jpa.cjs"

if (-not (Test-Path $auditScript)) {
    Write-Error "Script de auditoria nao encontrado em $auditScript"
    exit 1
}

node $auditScript
if ($LASTEXITCODE -ne 0) {
    exit $LASTEXITCODE
}
