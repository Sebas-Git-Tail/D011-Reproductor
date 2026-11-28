"""Arranque de D011 portable para Windows.

D011.exe es una copia sin tocar de pythonw.exe (de python.org, firmado por la Python Software
Foundation) y D011-consola.exe una de python.exe. Como no hay ningún ejecutable sin firma,
el «Control de aplicaciones inteligente» de Windows 11 los deja correr.

Python carga este archivo solo al iniciar. Si el ejecutable se llama D011.exe o
D011-consola.exe, abre el reproductor con los archivos que se le hayan pasado
(arrastrados encima o con «Abrir con»).
"""
import os
import sys


def _mostrar_error(texto):
    try:
        carpeta = os.path.join(os.environ.get("LOCALAPPDATA", os.path.expanduser("~")), "D011")
        os.makedirs(carpeta, exist_ok=True)
        with open(os.path.join(carpeta, "error.log"), "a", encoding="utf-8") as registro:
            registro.write(texto + "\n")
    except OSError:
        carpeta = None
    try:
        import ctypes
        aviso = texto[-1500:]
        if carpeta:
            aviso += f"\n\n(Guardado en {carpeta}\\error.log)"
        ctypes.windll.user32.MessageBoxW(None, aviso, "D011 - error", 0x10)
    except Exception:
        pass


def _arrancar():
    nombre = os.path.basename(sys.executable).lower()
    if nombre not in ("d011.exe", "d011-consola.exe"):
        return
    argumentos = [a for a in sys.argv if a]
    # «D011-consola.exe script.py» o «-c …» funciona como un Python normal (para diagnosticar)
    if argumentos and (argumentos[0] in ("-c", "-m") or argumentos[0].lower().endswith((".py", ".pyw"))):
        return
    try:
        import reproductor
        codigo = reproductor.ejecutar([sys.executable] + argumentos)
    except BaseException:
        import traceback
        _mostrar_error(traceback.format_exc())
        codigo = 1
    for flujo in (sys.stdout, sys.stderr):
        try:
            flujo.flush()
        except Exception:
            pass
    # Salir acá mismo: si no, Python seguiría arrancando e intentaría ejecutar
    # el primer archivo de audio como si fuera un programa.
    os._exit(codigo)


_arrancar()
