# DartVision NEO: project-local, SHA-256 verified Windows build.
# If Windows blocks this downloaded script, use: python tools/build-apk.py
# No execution-policy changes are necessary.
$ErrorActionPreference = 'Stop'
$Project = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
& python (Join-Path $Project 'tools/build-apk.py') @args
if ($LASTEXITCODE -ne 0) { throw "NEO build failed with exit code $LASTEXITCODE; see evidence/<date>/build-*/build.log" }
