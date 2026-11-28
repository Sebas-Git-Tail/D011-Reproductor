. Z:\d011\pasos\comun.ps1
Titulo 2 5 "bajar PySide6, mutagen y PyInstaller"
Decir "Probando la conexion a internet (pypi.org)..."
try { $null = Invoke-WebRequest "https://pypi.org/simple/pip/" -UseBasicParsing -Method Head -TimeoutSec 20 }
catch { Fallo "sin conexion a pypi.org: $_" }
if (-not (Test-Path "$VENV\python.exe")) {
    Decir "Creando un entorno virtual de Python..."
    Correr "$PY -m venv $B\venv"
}
Correr "$VENV\python.exe -m pip install --disable-pip-version-check --upgrade pip"
Correr "$VENV\python.exe -m pip install --disable-pip-version-check PySide6-Essentials==6.12.0 PySide6-Addons==6.12.0 mutagen pyinstaller"
Listo
