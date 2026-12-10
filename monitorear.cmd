@echo off
cd /d "%~dp0"
powershell.exe -NoProfile -File "%~dp0monitorear.ps1" %*
pause
