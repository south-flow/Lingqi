@echo off
setlocal
cd /d "%~dp0" || exit /b 2
set "TECHROUTE_PYTHON_ARGS="
if defined TECHROUTE_PYTHON goto run
where conda.exe >nul 2>&1 && goto useConda
where python.exe >nul 2>&1 && goto usePython
where py.exe >nul 2>&1 && goto usePy
goto missingPython

:useConda
set "TECHROUTE_PYTHON=conda.exe"
set "TECHROUTE_PYTHON_ARGS=run --no-capture-output -n codex python"
goto run

:usePython
set "TECHROUTE_PYTHON=python.exe"
goto run

:usePy
set "TECHROUTE_PYTHON=py.exe"
set "TECHROUTE_PYTHON_ARGS=-3.11"

:run
"%TECHROUTE_PYTHON%" %TECHROUTE_PYTHON_ARGS% -X utf8 -m techroute_backend.launch_windows %*
set "backend_exit=%errorlevel%"
if "%backend_exit%"=="10" goto run
if "%backend_exit%"=="9009" goto missingPython
if "%backend_exit%"=="1" if /i "%TECHROUTE_PYTHON%"=="conda.exe" goto missingPython
exit /b %backend_exit%

:missingPython
echo Python 3.11 or the Conda codex environment is unavailable. Set TECHROUTE_PYTHON to the full path of python.exe. 1>&2
for %%A in (%*) do if /i "%%~A"=="--check" exit /b 2
for %%A in (%*) do if /i "%%~A"=="--no-gui" exit /b 2
powershell.exe -NoLogo -NoProfile -Command "Add-Type -AssemblyName System.Windows.Forms; [void][System.Windows.Forms.MessageBox]::Show('Python 3.11 or the Conda codex environment is unavailable. Set TECHROUTE_PYTHON to the full path of python.exe.', 'TechRoute Backend')"
exit /b 2
