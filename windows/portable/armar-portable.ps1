# Arma D011-portable-<version>.zip en la VM (Z:\d011\salida). Usa el venv del paso 2
# (PySide6-Essentials + Addons + mutagen) y el Python embebible oficial de python.org.
# Nada sin firma: D011.exe = pythonw.exe, D011-consola.exe = python.exe (firmados por la PSF).
$ErrorActionPreference = "Stop"
$Z = "Z:\d011"
$Version = ([regex]::Match((Get-Content "$Z\fuentes\reproductor.py" -Raw), 'VERSION = "([^"]+)"')).Groups[1].Value
"Version $Version (de reproductor.py)"
$B = "C:\claude-build\d011"
$SP = "$B\venv\Lib\site-packages"
$P = "$B\portable\D011"
if (Test-Path "$B\portable") { Remove-Item -Recurse -Force "$B\portable" }
New-Item -ItemType Directory -Force $P | Out-Null

"Python embebible..."
# Primero a C: (Expand-Archive leyendo directo de Z:, la carpeta virtiofs, falla con
# "Error al ejecutar la operacion de paginacion"; Copy-Item no)
Copy-Item "$Z\python-3.14.10-embed-amd64.zip" "$B\embed.zip" -Force
Expand-Archive "$B\embed.zip" $P
Remove-Item "$B\embed.zip"
Copy-Item "$P\pythonw.exe" "$P\D011.exe"
Copy-Item "$P\python.exe" "$P\D011-consola.exe"
Remove-Item "$P\python.exe", "$P\pythonw.exe", "$P\python314._pth"
Copy-Item "$Z\portable\python314._pth", "$Z\portable\LEEME.txt" $P

"Programa..."
New-Item -ItemType Directory "$P\app" | Out-Null
Copy-Item "$Z\fuentes\reproductor.py", "$Z\fuentes\biblioteca.py", "$Z\portable\sitecustomize.py" "$P\app\"
# La interfaz (.ui de Qt Designer y estilo.qss) va al lado de reproductor.py
Copy-Item -Recurse "$Z\fuentes\interfaz" "$P\app\interfaz"
Copy-Item -Recurse "$Z\fuentes\imagenes" "$P\app\imagenes"

"Bibliotecas..."
$D = "$P\Lib\site-packages"
New-Item -ItemType Directory -Force "$D\PySide6" | Out-Null
Copy-Item -Recurse "$SP\shiboken6" "$D\shiboken6"
Copy-Item -Recurse "$SP\mutagen" "$D\mutagen"
# De PySide6: el codigo Python (sin herramientas ni ejemplos) y solo los binarios que usa el reproductor
$raiz = "$SP\PySide6"
Get-ChildItem $raiz -Recurse -Include *.py, *.conf |
    Where-Object { $_.FullName -notmatch '\\PySide6\\(scripts|examples|include|typesystems|glue|doc)\\' } |
    ForEach-Object {
        $destino = Join-Path "$D\PySide6" $_.FullName.Substring($raiz.Length + 1)
        New-Item -ItemType Directory -Force (Split-Path $destino) | Out-Null
        Copy-Item $_.FullName $destino
    }
$binarios = @(
    "pyside6.abi3.dll", "Qt6Core.dll", "Qt6Gui.dll", "Qt6Widgets.dll", "Qt6Multimedia.dll", "Qt6Network.dll", "Qt6Svg.dll",
    "Qt6UiTools.dll", "Qt6OpenGLWidgets.dll", "Qt6OpenGL.dll",   # para cargar los .ui (QUiLoader)
    "QtCore.pyd", "QtGui.pyd", "QtWidgets.pyd", "QtMultimedia.pyd", "QtNetwork.pyd", "QtUiTools.pyd",
    "avcodec-63.dll", "avformat-63.dll", "avutil-61.dll", "swresample-7.dll", "swscale-10.dll",
    "MSVCP140.dll", "MSVCP140_1.dll", "MSVCP140_2.dll", "VCRUNTIME140.dll", "VCRUNTIME140_1.dll")
foreach ($b in $binarios) { Copy-Item "$raiz\$b" "$D\PySide6\" }
$plugins = @(
    "platforms\qwindows.dll", "styles\qmodernwindowsstyle.dll",
    "imageformats\qjpeg.dll", "imageformats\qico.dll", "imageformats\qwebp.dll", "imageformats\qgif.dll",
    "imageformats\qsvg.dll", "iconengines\qsvgicon.dll",
    "multimedia\ffmpegmediaplugin.dll", "multimedia\windowsmediaplugin.dll")
foreach ($plugin in $plugins) {   # ojo: PowerShell no distingue mayusculas, $p pisaria a $P
    $destino = "$D\PySide6\plugins\$plugin"
    New-Item -ItemType Directory -Force (Split-Path $destino) | Out-Null
    Copy-Item "$raiz\plugins\$plugin" $destino
}
Get-ChildItem $P -Recurse -Directory -Filter __pycache__ | Remove-Item -Recurse -Force

"Firmas:"
$sinFirma = Get-ChildItem $P -Recurse -Include *.exe, *.dll, *.pyd |
    Where-Object { (Get-AuthenticodeSignature $_.FullName).Status -ne "Valid" }
$total = (Get-ChildItem $P -Recurse -Include *.exe, *.dll, *.pyd).Count
"  binarios: $total, sin firma valida: $($sinFirma.Count)"
$sinFirma | ForEach-Object { "  SIN FIRMA: $($_.FullName)" }
"  tamano: {0:N0} MB" -f ((Get-ChildItem $P -Recurse -File | Measure-Object Length -Sum).Sum / 1MB)
