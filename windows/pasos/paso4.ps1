. Z:\d011\pasos\comun.ps1
Titulo 4 5 "armar el instalador con Inno Setup"
Set-Location "$B\src"
$version = ([regex]::Match((Get-Content reproductor.py -Raw), 'VERSION = "([^"]+)"')).Groups[1].Value
if (-not $version) { Fallo "no encontre VERSION en reproductor.py" }
Decir "Version $version (de reproductor.py)"
Correr "C:\herr\InnoSetup6\ISCC.exe /DVersion=$version d011.iss"
New-Item -ItemType Directory -Force "$Z\salida" | Out-Null
$setup = "salida\D011-Setup-$version.exe"
Copy-Item $setup "$Z\salida\" -Force
$mb = (Get-Item $setup).Length / 1MB
Decir ("Instalador listo: D011-Setup-$version.exe ({0:N1} MB)" -f $mb)
Listo
