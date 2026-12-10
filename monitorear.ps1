param([int]$Puerto=8080,[int]$Muestras=5,[int]$IntervaloSegundos=5)
$ErrorActionPreference='Stop'
if($Puerto -lt 1 -or $Puerto -gt 65535 -or $Muestras -lt 1 -or $IntervaloSegundos -lt 1){throw 'Parametros invalidos'}
$dest=Join-Path $PSScriptRoot 'logs'
New-Item -ItemType Directory -Path $dest -Force | Out-Null
$output=Join-Path $dest ('salud-'+[DateTime]::Now.ToString('yyyyMMdd-HHmmss')+'.csv')
for($i=0;$i -lt $Muestras;$i++){
 $watch=[Diagnostics.Stopwatch]::StartNew()
 try{$response=Invoke-WebRequest -Uri "http://127.0.0.1:$Puerto/salud" -UseBasicParsing -TimeoutSec 5; $estado=if($response.StatusCode -eq 200 -and ($response.Content|ConvertFrom-Json).status -eq 'UP'){'UP'}else{'DOWN'}}catch{$estado='DOWN'}
 $watch.Stop()
 $row=[pscustomobject]@{fecha=[DateTimeOffset]::Now.ToString('o');estado=$estado;latencia_ms=$watch.ElapsedMilliseconds}
 $row | Export-Csv -LiteralPath $output -NoTypeInformation -Append -Encoding UTF8
 Write-Output $row
 if($i -lt $Muestras-1){Start-Sleep -Seconds $IntervaloSegundos}
}
Write-Output "Muestras guardadas en $output"
