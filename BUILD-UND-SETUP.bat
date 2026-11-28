@echo off
setlocal EnableExtensions
cd /d "%~dp0"
echo DARTVISION NEO ULTIMATE - Windows Build
set "PY="
py -3.12 -c "import sys" >nul 2>nul && set "PY=py -3.12"
if not defined PY py -3.13 -c "import sys" >nul 2>nul && set "PY=py -3.13"
if not defined PY set "PY=python"
%PY% -c "import sys; assert sys.platform=='win32' and (3,12)<=sys.version_info[:2]<=(3,13)" || goto :prereq
set "ISCC="
for /f "delims=" %%I in ('where ISCC.exe 2^>nul') do if not defined ISCC set "ISCC=%%I"
if not defined ISCC if exist "%ProgramFiles(x86)%\Inno Setup 6\ISCC.exe" set "ISCC=%ProgramFiles(x86)%\Inno Setup 6\ISCC.exe"
if not defined ISCC if exist "%ProgramFiles%\Inno Setup 6\ISCC.exe" set "ISCC=%ProgramFiles%\Inno Setup 6\ISCC.exe"
if not defined ISCC if exist "%LOCALAPPDATA%\Programs\Inno Setup 6\ISCC.exe" set "ISCC=%LOCALAPPDATA%\Programs\Inno Setup 6\ISCC.exe"
if not defined ISCC goto :prereq
%PY% Build\prepare.py --verify-only || goto :error
set "V=%CD%\.venv\Scripts\python.exe"
if exist "%V%" (
  "%V%" -c "import sys; raise SystemExit(0 if (3,12)<=sys.version_info[:2]<=(3,13) else 1)"
  if errorlevel 1 (
    echo Virtuelle Umgebung verwendet nicht Python 3.12/3.13 und wird neu erzeugt.
    rmdir /s /q .venv
    if exist "%V%" goto :error
  )
)
if not exist "%V%" %PY% -m venv .venv || goto :error
set "V=%CD%\.venv\Scripts\python.exe"
"%V%" -m pip install -r Build\requirements-win.txt || goto :error
"%V%" -m pip freeze > Evidence\windows-dependencies.txt
pushd Trainer
"%V%" -m pytest tests -q > ..\Evidence\windows-trainer-tests.log 2>&1
set "RC=%ERRORLEVEL%"
popd
type Evidence\windows-trainer-tests.log
if not "%RC%"=="0" goto :error
"%V%" -m pytest Build\test_integration.py -q || goto :error
"%V%" -m PyInstaller --noconfirm --clean --windowed --name DartVision-NEO-Ultimate --paths Trainer --workpath Build\pyinstaller --specpath Build launcher.py || goto :error
"%V%" Build\prepare.py || goto :error
"%ISCC%" Build\Ultimate.iss || goto :error
if not exist "Output\DartVision-NEO-Ultimate-Setup.exe" goto :error
"%V%" -c "import hashlib,pathlib; p=pathlib.Path('Output/DartVision-NEO-Ultimate-Setup.exe'); print(hashlib.file_digest(p.open('rb'),'sha256').hexdigest()+'  '+p.name)" > Output\SHA256.txt
if errorlevel 1 goto :error
echo.
echo FERTIG: %CD%\Output\DartVision-NEO-Ultimate-Setup.exe
if /I "%DV_BUILD_ONLY%"=="1" goto :done
choice /C JN /M "Setup jetzt starten"
if errorlevel 2 goto :done
start "" "%CD%\Output\DartVision-NEO-Ultimate-Setup.exe"
:done
if /I not "%DV_BUILD_ONLY%"=="1" pause
exit /b 0
:prereq
echo Python 3.12/3.13 x64 und Inno Setup 6 erforderlich. Siehe Docs\START-HIER.html.
:error
echo BUILD ABGEBROCHEN - keine Installation gestartet.
if /I not "%DV_BUILD_ONLY%"=="1" pause
exit /b 1
