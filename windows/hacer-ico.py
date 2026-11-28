#!/usr/bin/env python3
"""Arma d011.ico (ícono del .exe y del instalador) a partir de imagenes/icono.png.

La imagen se centra en un cuadrado transparente para que no se deforme.
Uso: hacer-ico.py CARPETA_DEL_PROYECTO
"""
import sys
from pathlib import Path

from PIL import Image

proyecto = Path(sys.argv[1])
imagen = Image.open(proyecto / "imagenes" / "icono.png").convert("RGBA")
lado = max(imagen.size)
cuadrado = Image.new("RGBA", (lado, lado), (0, 0, 0, 0))
cuadrado.paste(imagen, ((lado - imagen.width) // 2, (lado - imagen.height) // 2))
cuadrado = cuadrado.resize((256, 256), Image.Resampling.LANCZOS)
cuadrado.save(proyecto / "d011.ico", sizes=[(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)])
