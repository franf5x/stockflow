@echo off
setlocal
cd /d "%~dp0"
if not defined JAVA_HOME set "JAVA_HOME=C:\Program Files\Apache NetBeans\jdk"
set "STOCKFLOW_MAVEN=C:\Program Files\Apache NetBeans\java\maven\bin\mvn.cmd"
if not exist "%STOCKFLOW_MAVEN%" set "STOCKFLOW_MAVEN=mvn.cmd"
call "%STOCKFLOW_MAVEN%" -B verify dependency:copy-dependencies -DincludeScope=runtime -DoutputDirectory=lib
if errorlevel 1 exit /b 1
copy /y target\stockflow-1.0.0.jar stockflow-1.0.0.jar > nul
echo Compilacion y pruebas terminadas. Ejecute iniciar.cmd.
