@echo off
powershell.exe -NoProfile -File "%~dp0maintenance.ps1" %*
exit /b %ERRORLEVEL%
