@echo off
setlocal
cd /d "%~dp0"
set "PY=python"
where py.exe >nul 2>nul && set "PY=py -3.12"
%PY% -c "import sys" >nul 2>nul || set "PY=python"
set "SRC=%USERPROFILE%\Downloads"
echo Ordner mit deinen Originaldateien eingeben.
set /p "SRC=Ordner (Enter = Downloads): "
%PY% Build\import_originals.py "%SRC%"
if errorlevel 1 (echo IMPORT NICHT VOLLSTAENDIG. & pause & exit /b 1)
echo Import fertig. Jetzt BUILD-UND-SETUP.bat starten.
pause
