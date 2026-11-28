# Funciones comunes de los pasos: cada paso se ve en su propia ventana (para el video)
# y deja la misma salida en Z:\d011\logs\pasoN.log.
$ErrorActionPreference = "Stop"
$Z = "Z:\d011"
$B = "C:\claude-build\d011"
$PY = "C:\herr\Python314\python.exe"
$VENV = "$B\venv\Scripts"
New-Item -ItemType Directory -Force "$Z\logs", $B | Out-Null

function Titulo($n, $total, $texto) {
    $Host.UI.RawUI.WindowTitle = "Claude Code - paso $n de ${total}: $texto"
    try {
        $Host.UI.RawUI.BackgroundColor = "Black"
        $Host.UI.RawUI.BufferSize = New-Object Management.Automation.Host.Size(110, 3000)
        $Host.UI.RawUI.WindowSize = New-Object Management.Automation.Host.Size(110, 32)
    } catch {}
    Clear-Host
    Write-Host ""
    Write-Host "  Claude Code trabajando en la VM de Windows" -ForegroundColor DarkGray
    Write-Host "  Paso $n de ${total}: $texto" -ForegroundColor Red
    Write-Host ("  " + ("-" * 70)) -ForegroundColor DarkRed
    Write-Host ""
    $script:LOG = "$Z\logs\paso$n.log"
    Set-Content -Path $script:LOG -Value "Paso ${n}: $texto" -Encoding UTF8
}
function Decir($t) {
    Write-Host "  > $t" -ForegroundColor Cyan
    Add-Content -Path $script:LOG -Value "> $t" -Encoding UTF8
}
function Correr([string]$linea) {
    # cmd une la salida normal y la de errores; se muestra en vivo y va al log
    Write-Host "  `$ $linea" -ForegroundColor Yellow
    Add-Content -Path $script:LOG -Value "`$ $linea" -Encoding UTF8
    cmd /c "$linea 2>&1" | ForEach-Object {
        Write-Host "    $_"
        Add-Content -Path $script:LOG -Value $_ -Encoding UTF8
    }
    if ($LASTEXITCODE -ne 0) { Fallo "el comando termino con codigo $LASTEXITCODE" }
}
function Fallo($t) {
    Write-Host "  [ERROR] $t" -ForegroundColor Red
    Add-Content -Path $script:LOG -Value "[ERROR] $t" -Encoding UTF8
    Start-Sleep -Seconds 8
    exit 1
}
function Listo {
    Write-Host ""
    Write-Host "  [OK] Paso terminado" -ForegroundColor Green
    Add-Content -Path $script:LOG -Value "[OK]" -Encoding UTF8
    Start-Sleep -Seconds 4
    exit 0
}
