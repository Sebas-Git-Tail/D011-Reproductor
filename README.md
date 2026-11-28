# D011 Reproductor

Reproductor de música con estética de Doll (*Murder Drones*): negro, rojo holográfico,
textos en ruso y letra de terminal. Hecho en Python con PySide6 (Qt 6).

## Qué hace

- Reproduce mp3, flac, ogg, opus, wav, m4a, aac y wma. No necesita VLC.
- Muestra título, artista y carátula de cada canción (si el archivo los trae).
- Barra de progreso para adelantar o volver, y barras que se mueven con la música.
- Lista de temas: doble clic para elegir, arrastrar para reordenar, clic derecho para quitar.
- Aleatorio y repetir (no / todos / uno).
- Arrastrar canciones o carpetas a la ventana (con Ctrl, o soltándolas sobre la lista, se agregan).
- Recuerda la lista, el tema, el punto donde iba, el volumen y los modos.
- Si un archivo está dañado, lo avisa y pasa al siguiente.

## Teclas

| Tecla | Hace |
|---|---|
| Espacio | reproducir / pausar |
| ← / → | retroceder / adelantar 5 segundos |
| Ctrl+← / Ctrl+→ | tema anterior / siguiente |
| ↑ / ↓ | volumen |
| L | mostrar u ocultar la lista |
| S | aleatorio |
| R | repetir |
| Ctrl+O | abrir archivos |
| Supr | quitar de la lista los temas elegidos |

Las teclas multimedia del teclado también andan. En Windows, aunque la ventana esté minimizada.

## Usarlo desde el código

```
pip install PySide6 mutagen
python reproductor.py [canciones o carpetas]
```

En Arch Linux: `pacman -S pyside6 qt6-multimedia-ffmpeg python-mutagen`.
`mutagen` es opcional: sin él no hay carátulas (el título y el artista los lee Qt igual).

## Imágenes

`portada.*` (carátula cuando la canción no trae una) e `icono.*` (ícono de la ventana), en `.png`, `.jpg`
o `.webp`. Se buscan en este orden:

- Windows: `C:\Program Files\D011\imagenes\`
- Linux: `/usr/share/d011/imagenes/` o `/usr/local/share/d011/imagenes/`
- La carpeta `imagenes/` al lado de `reproductor.py` (o del `.exe`)

Las de este repositorio son dibujos de fans: la portada es de **dummblyx** (en Twitter) y el ícono es un pin
de **destructorrobo** (en DeviantArt). Son de sus autores.

## Windows

Hay dos formas de distribuirlo. Las dos se arman en una máquina virtual con Windows (ver `windows/`):

- **Instalador** (`D011-Setup-<versión>.exe`, Inno Setup + PyInstaller): instala en `C:\Program Files\D011`.
  Windows 11 con el «Control de aplicaciones inteligente» activado lo bloquea, porque no está firmado.
- **Portable** (`D011-portable-<versión>.zip`): se descomprime y se abre `D011.exe`. No lleva nada sin
  firma (`D011.exe` es el `pythonw.exe` oficial de python.org con otro nombre; ver
  `windows/portable/sitecustomize.py`), así que el «Control de aplicaciones inteligente» lo deja abrir.

Pasos: `windows/pasos/paso1..5.ps1` (Python, dependencias, PyInstaller, Inno Setup, instalar y probar) y
`windows/portable/armar-portable.ps1`. La versión sale de `VERSION` en `reproductor.py`.

## Pruebas

```
python3 pruebas/prueba_reproductor.py
```

Sin ventana visible y en silencio: genera tonos de prueba en una carpeta temporal y revisa la lista,
las teclas, la barra, los modos, las etiquetas, las carátulas, el visualizador, los archivos dañados
y que se acuerde de todo al volver a abrir. Necesita `ffmpeg`, `Pillow` y `mutagen`.
