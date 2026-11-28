# DartVision NEO: Android-Protokoll fuer Fehlersuche. VOR WEITERGABE DATENSCHUTZ PRUEFEN.
$ErrorActionPreference='Stop'
$Project=Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
$Sdk=if($env:ANDROID_HOME){$env:ANDROID_HOME}else{Join-Path $env:LOCALAPPDATA 'Android\Sdk'}
$Adb=Join-Path $Sdk 'platform-tools\adb.exe'
if(-not(Test-Path $Adb)){throw "adb fehlt: $Adb"}
$Out=Join-Path $Project 'evidence\neo-android-log.txt'
& $Adb logcat -d -v threadtime -t 3000 | Select-String 'AndroidRuntime|de.dartvision.neo|CameraX|ARCore' | Set-Content -LiteralPath $Out -Encoding UTF8
Write-Host "Protokoll erstellt: $Out"
Write-Host 'Vor dem Teilen auf persoenliche Informationen pruefen.' -ForegroundColor Yellow
