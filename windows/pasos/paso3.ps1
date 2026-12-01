. Z:\d011\pasos\comun.ps1
Titulo 3 5 "empaquetar el programa con PyInstaller"
Decir "Copiando el codigo fuente desde la carpeta compartida..."
if (Test-Path "$B\src") { Remove-Item -Recurse -Force "$B\src" }
Copy-Item -Recurse "$Z\fuentes" "$B\src"
Set-Location "$B\src"
Decir "Comprobando que esten los modulos de Qt que usa el reproductor..."
Correr "$VENV\python.exe -c `"import PySide6.QtWidgets, PySide6.QtMultimedia, mutagen; print('QtWidgets, QtMultimedia y mutagen: OK')`""
Correr "$VENV\pyinstaller.exe --noconfirm --clean --windowed --name D011 --icon d011.ico --add-data interfaz;interfaz reproductor.py"
$mb = (Get-ChildItem -Recurse "dist\D011" | Measure-Object Length -Sum).Sum / 1MB
Decir ("Programa empaquetado en dist\D011: {0:N0} MB" -f $mb)
Listo
