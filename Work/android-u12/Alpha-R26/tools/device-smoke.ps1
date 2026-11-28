# Starts the verified de.dartvision.neo.dev build on the explicitly selected A55.
param(
    [Parameter(Mandatory)][string]$Serial,
    [Parameter(Mandatory)][string]$ApkSha256
)

$ErrorActionPreference = 'Stop'
python -B (Join-Path $PSScriptRoot 'device_smoke.py') --serial $Serial --apk-sha256 $ApkSha256
exit $LASTEXITCODE
