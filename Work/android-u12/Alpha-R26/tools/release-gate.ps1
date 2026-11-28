# FAIL CLOSED: Erkennung und Marktfreigabe werden nur nach echten Messungen genehmigt.
$ErrorActionPreference='Stop'
$Project=Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
& python (Join-Path $Project 'tools\codex_gate_check.py')
if($LASTEXITCODE -ne 0){throw 'Gate-Evidenz ist inkonsistent; Release bleibt ROT'}
Write-Host 'VISION BOARD DETECTION: OFFEN'
Write-Host 'AUTO CALIBRATION ON REAL BOARDS: OFFEN'
Write-Host 'DART TIP MODEL: NICHT IMPLEMENTIERT'
Write-Host 'AUTONOMOUS SCORING: DEAKTIVIERT'
Write-Host 'FULL ARCORE CAMERA PATH: NICHT IMPLEMENTIERT'
Write-Host 'DATABASE RESTORE / CRASH REAL DEVICE: OFFEN'
Write-Host 'VOICE ON REAL DEVICE: OFFEN'
Write-Host 'SIGNED RELEASE / POLICY: OFFEN'
Write-Host 'MARKET RELEASE ROT – keine Freigabe' -ForegroundColor Red
