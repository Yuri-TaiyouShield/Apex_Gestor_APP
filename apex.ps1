param(
    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$CliArgs
)

$ErrorActionPreference = 'Stop'

$nodeCmd = Get-Command node -ErrorAction SilentlyContinue
if (-not $nodeCmd) {
    Write-Error 'Node.js 20+ nao encontrado no PATH. Execute .\scripts\bootstrap-env.ps1 -CheckOnly para diagnosticar.'
    exit 1
}

$cliPath = Join-Path $PSScriptRoot 'scripts\infra\apex-cli.mjs'
if (-not (Test-Path -LiteralPath $cliPath)) {
    Write-Error "CLI nao encontrada em $cliPath"
    exit 1
}

$previousPref = $ErrorActionPreference
$ErrorActionPreference = 'Continue'
try {
    $nodeMajorRaw = & $nodeCmd.Source -p "process.versions.node.split('.')[0]" 2>$null
    $nodeMajor = 0
    if (-not [int]::TryParse([string]$nodeMajorRaw, [ref]$nodeMajor) -or $nodeMajor -lt 20) {
        $foundVer = (& $nodeCmd.Source -v 2>$null)
        Write-Error "Node.js 20+ e obrigatorio (encontrado: $foundVer)."
        exit 1
    }

    if ($CliArgs -and $CliArgs.Count -gt 0) {
        & $nodeCmd.Source $cliPath @CliArgs
    } else {
        & $nodeCmd.Source $cliPath '--help'
    }
    $exitCode = $LASTEXITCODE
} finally {
    $ErrorActionPreference = $previousPref
}

exit $exitCode
