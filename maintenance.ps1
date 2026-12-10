param(
    [Parameter(Mandatory=$true)][ValidateSet('backup','restore')][string]$Action,
    [Parameter(Mandatory=$true)][string]$Source,
    [Parameter(Mandatory=$true)][string]$Destination
)
$ErrorActionPreference = 'Stop'
$java = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/java.exe' } elseif (Test-Path 'C:/Program Files/Apache NetBeans/jdk/bin/java.exe') { 'C:/Program Files/Apache NetBeans/jdk/bin/java.exe' } else { 'java' }
$jar = Join-Path $PSScriptRoot 'stockflow-1.0.0.jar'
if (-not (Test-Path -LiteralPath $jar)) { $jar = Join-Path $PSScriptRoot 'target/stockflow-1.0.0.jar' }
if (-not (Test-Path -LiteralPath $jar)) { throw 'Compile/package stockflow-1.0.0.jar before running maintenance.' }
$classpath = $jar + ';' + (Join-Path $PSScriptRoot 'lib/*')
& $java -cp $classpath stockflow.maintenance.MaintenanceCli $Action $Source $Destination
exit $LASTEXITCODE
