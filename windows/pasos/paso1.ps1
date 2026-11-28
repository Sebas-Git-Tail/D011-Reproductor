. Z:\d011\pasos\comun.ps1
Titulo 1 5 "instalar Python 3.14"
if (Test-Path $PY) {
    Decir "Python ya estaba instalado en C:\herr\Python314"
} else {
    Decir "Copiando el instalador oficial de python.org..."
    Copy-Item "$Z\python-3.14.10-amd64.exe" "$env:TEMP\" -Force
    Decir "Instalando Python 3.14.10 en C:\herr\Python314 (sin preguntas)..."
    $p = Start-Process "$env:TEMP\python-3.14.10-amd64.exe" -Wait -PassThru -ArgumentList `
        "/quiet", "InstallAllUsers=0", "TargetDir=C:\herr\Python314", "Include_launcher=0", "Include_test=0", `
        "Include_doc=0", "Include_tcltk=0", "Shortcuts=0", "PrependPath=0", "AssociateFiles=0"
    if ($p.ExitCode -ne 0) { Fallo "el instalador de Python devolvio $($p.ExitCode)" }
}
Correr "$PY --version"
Listo
