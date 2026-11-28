@echo off
setlocal
cd /d "%~dp0"
set "PY=python"
where py.exe >nul 2>nul && set "PY=py -3.12"
%PY% -c "import sys; assert sys.version_info[:2]>=(3,11)" >nul 2>nul || set "PY=py -3.13"
%PY% -c "import sys; assert sys.version_info[:2]>=(3,11)" >nul 2>nul || set "PY=python"
set "SRC=%USERPROFILE%\Downloads"
echo Ordner mit den Originaldateien angeben (auch Unterordner werden durchsucht).
set /p "SRC=Ordner (Enter = Downloads): "
%PY% Build\import_originals.py "%SRC%" || goto :error
%PY% Build\make_full_zip.py || goto :error
echo Gesamt-ZIP liegt im uebergeordneten Ordner. Danach BUILD-UND-SETUP.bat starten.
pause
exit /b 0
:error
echo ABBRUCH: Originale, Python und Fehlermeldung pruefen.
pause
exit /b 1
