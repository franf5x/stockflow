@echo off
setlocal
cd /d "%~dp0"
set "STOCKFLOW_JDK=C:\Program Files\Apache NetBeans\jdk"
if not exist "%STOCKFLOW_JDK%\bin\java.exe" set "STOCKFLOW_JDK=%JAVA_HOME%"
if not exist "%STOCKFLOW_JDK%\bin\java.exe" (
 echo Configure JAVA_HOME con JDK 17 o superior.
 pause
 exit /b 1
)
echo Abra http://127.0.0.1:8080 en su navegador.
"%STOCKFLOW_JDK%\bin\java.exe" -cp "stockflow-0.3.0.jar;lib\*" stockflow.App
pause
