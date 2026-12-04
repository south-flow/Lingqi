@echo off
setlocal
cd /d "%~dp0"
set "PYTHONPATH=%~dp0..\.local-deps;%~dp0"
set "MKL_THREADING_LAYER=SEQUENTIAL"
rem Model settings and credentials are loaded from techroute_backend\.env.
if not defined TECHROUTE_PYTHON if exist D:\anaconda\python.exe set "TECHROUTE_PYTHON=D:\anaconda\python.exe"
echo Keep this window open. Phone and PC must use the same trusted Wi-Fi.
echo In App Settings use http://PC-LAN-IP:8001 . Do not expose this port to the Internet.
ipconfig
call Start-Backend.cmd --mode api --lan --port 8001 --no-gui
pause
