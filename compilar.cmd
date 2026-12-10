@echo off
setlocal
cd /d "%~dp0"
set "STOCKFLOW_JDK=C:\Program Files\Apache NetBeans\jdk"
if not exist "%STOCKFLOW_JDK%\bin\javac.exe" set "STOCKFLOW_JDK=%JAVA_HOME%"
if not exist build mkdir build
dir /s /b src\main\java\*.java > build\sources.txt
"%STOCKFLOW_JDK%\bin\javac.exe" --release 17 -encoding UTF-8 -cp "lib\*" -d build @build\sources.txt
if errorlevel 1 (pause & exit /b 1)
copy /y src\main\resources\* build\ > nul
"%STOCKFLOW_JDK%\bin\jar.exe" --create --file stockflow-1.0.0.jar --main-class stockflow.App -C build .
echo Compilacion terminada. Ejecute iniciar.cmd.
pause
