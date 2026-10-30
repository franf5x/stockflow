@echo off
setlocal
cd /d "%~dp0"
set "STOCKFLOW_JDK=C:\Program Files\Apache NetBeans\jdk"
if not exist "%STOCKFLOW_JDK%\bin\java.exe" set "STOCKFLOW_JDK=%JAVA_HOME%"
echo Detenga StockFlow. Abra http://localhost:8082
echo JDBC URL: jdbc:h2:./datos/stockflow
echo Usuario: sa. Clave vacia. Exclusivamente demo local.
"%STOCKFLOW_JDK%\bin\java.exe" -cp "lib\*" org.h2.tools.Console -web -webPort 8082
pause
