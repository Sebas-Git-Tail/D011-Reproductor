. Z:\d011\pasos\comun.ps1
Titulo 5 5 "instalar y probar"
Decir "Ejecutando el instalador (modo silencioso: solo la barra de progreso)..."
$version = ([regex]::Match((Get-Content "$B\src\reproductor.py" -Raw), 'VERSION = "([^"]+)"')).Groups[1].Value
$p = Start-Process "$B\src\salida\D011-Setup-$version.exe" -Wait -PassThru -ArgumentList `
    "/SILENT", "/SUPPRESSMSGBOXES", "/NORESTART", "/TASKS=escritorio", "/LOG=$B\instalacion.log"
if ($p.ExitCode -ne 0) { Fallo "el instalador devolvio $($p.ExitCode)" }
$app = Join-Path $env:ProgramFiles "D011"
Decir "Instalado en $app :"
Get-ChildItem $app | ForEach-Object { Write-Host "      $($_.Name)"; Add-Content $LOG "  $($_.Name)" }
Decir "Imagenes en $app\imagenes :"
Get-ChildItem "$app\imagenes" | ForEach-Object { Write-Host "      $($_.Name)"; Add-Content $LOG "  imagenes\$($_.Name)" }
if (-not (Test-Path "$app\D011.exe")) { Fallo "no esta D011.exe" }
Decir "Abriendo D011 con una cancion de prueba..."
$musica = Join-Path $env:USERPROFILE "Music"
New-Item -ItemType Directory -Force $musica | Out-Null
Copy-Item "$Z\fuentes\demo-d011.mp3" $musica -Force
Start-Process "$app\D011.exe" -ArgumentList "`"$musica\demo-d011.mp3`""
Start-Sleep -Seconds 5
# Que sea la ventana del reproductor y no un cartel de error de PyInstaller
$ventana = Get-Process D011 -ErrorAction SilentlyContinue | Where-Object { $_.MainWindowTitle -eq "D011.EXE" }
if ($ventana) { Decir "D011 esta abierto (ventana D011.EXE)" } else {
    $titulos = (Get-Process D011 -ErrorAction SilentlyContinue | ForEach-Object { $_.MainWindowTitle }) -join ", "
    Fallo "D011 no abrio bien (ventanas: $titulos)"
}
Listo
