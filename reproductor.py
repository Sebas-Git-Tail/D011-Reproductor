#!/usr/bin/env python3
r"""D011.EXE — reproductor de música con estética de Doll (Murder Drones).

Versión en PySide6 (Qt 6). Reproduce con QtMultimedia, así que no hace falta
tener VLC instalado.

Dependencias:
    pip install PySide6 mutagen
    En Arch: pacman -S pyside6 qt6-multimedia-ffmpeg python-mutagen
    mutagen es opcional: sin él no se muestran las carátulas de las canciones
    (el título y el artista los saca Qt igual).

Imágenes (se usa la primera carpeta donde estén):
    Windows: C:\Program Files\D011\imagenes\
    Linux:   /usr/share/d011/imagenes/   o   /usr/local/share/d011/imagenes/
    macOS:   /Library/Application Support/D011/imagenes/
    Por último, la carpeta «imagenes» al lado de este archivo (para probar
    sin instalar nada).

    portada.png / .jpg / .jpeg / .webp -> carátula cuando la canción no trae una
    icono.png / .jpg / .jpeg / .webp   -> ícono de la ventana (si falta, usa la portada)
    fondo.png / .jpg / .jpeg / .webp   -> imagen de fondo de la ventana (se dibuja apagada)

Teclas:
    Espacio          reproducir / pausar
    ← / →            retroceder / adelantar 5 segundos
    Ctrl+← / Ctrl+→  tema anterior / siguiente
    ↑ / ↓            subir / bajar el volumen
    L                mostrar u ocultar la lista
    S / R            aleatorio / repetir (no, todos, uno)
    Ctrl+O           abrir archivos
    Supr             quitar de la lista los temas elegidos
    Teclas multimedia del teclado (▶︎⏸ ⏭ ⏮ ⏹): en Windows andan aunque la
    ventana no esté adelante.

Arrastrar canciones o carpetas a la ventana las carga (con Ctrl, o soltándolas
sobre la lista, se agregan al final). Al cerrar recuerda la lista, el tema,
el punto donde iba, el volumen y los modos.

Biblioteca (desde la 1.3.0, ver biblioteca.py): pestañas con todas las canciones,
álbumes, artistas y carpetas que encuentra en la carpeta del usuario y en los otros
discos, con buscador y carpetas ocultas (lista negra). D011_BIBLIOTECA=carpeta[:otra]
cambia dónde busca (lo usan las pruebas).
"""

import base64
import math
import os
import random
import re
import sys
import threading
from array import array
from pathlib import Path

from PySide6.QtCore import QEvent, QObject, QPoint, QRect, QSettings, QStandardPaths, Qt, QTimer, QUrl, Signal
from PySide6.QtGui import (
    QColor, QDesktopServices, QFont, QFontMetrics, QIcon, QKeySequence, QPainter, QPainterPath, QPen, QPixmap, QShortcut,
)
from PySide6.QtMultimedia import QAudioFormat, QAudioOutput, QMediaMetaData, QMediaPlayer
from PySide6.QtWidgets import (
    QAbstractItemView,
    QApplication,
    QButtonGroup,
    QDialog,
    QDialogButtonBox,
    QFileDialog,
    QFrame,
    QGridLayout,
    QHBoxLayout,
    QHeaderView,
    QLabel,
    QLineEdit,
    QListWidget,
    QListWidgetItem,
    QMenu,
    QMessageBox,
    QPushButton,
    QRadioButton,
    QSizePolicy,
    QSlider,
    QStackedWidget,
    QStyle,
    QTabWidget,
    QTreeWidget,
    QTreeWidgetItem,
    QVBoxLayout,
    QWidget,
)

import biblioteca as bib

try:
    from PySide6.QtMultimedia import QtAudio
except ImportError:  # Qt anterior a 6.7
    from PySide6.QtMultimedia import QAudio as QtAudio

try:
    from PySide6.QtMultimedia import QAudioBufferOutput
except ImportError:  # Qt anterior a 6.8: sin visualización
    QAudioBufferOutput = None

try:
    import mutagen
    from mutagen.flac import Picture
except ImportError:
    mutagen = None

NOMBRE_APP = "D011"
VERSION = "1.5.0"
EXTENSIONES_IMAGEN = (".png", ".jpg", ".jpeg", ".webp")
EXTENSIONES_AUDIO = ("mp3", "wav", "flac", "ogg", "opus", "m4a", "aac", "wma")
TAM_PORTADA = 110
SALTO_MS = 5000  # ← / → adelantan o retroceden esto
REPETIR = ("no", "todo", "uno")
ROL_RUTA = Qt.ItemDataRole.UserRole
ROL_ACTUAL = Qt.ItemDataRole.UserRole + 1

# --- Colores (estética Doll / Murder Drones) ---
NEGRO = "#0a0a0a"        # Negro profundo
ROJO = "#ff0033"         # Rojo holográfico / ojos de Doll
ROJO_OSCURO = "#330008"  # Fondo del visor
TEXTO = "#e0e0e0"        # Blanco grisáceo
# Imagen de fondo: opacidad con la que se dibuja, y los fondos de los paneles grandes, apenas
# transparentes para que se adivine detrás sin molestar al leer (los mismos valores que en Android)
ALFA_FONDO = 0.22
VISOR_PANEL = "rgba(51, 0, 8, 209)"     # ROJO_OSCURO al 82 %
FONDO_PANEL = "rgba(5, 0, 2, 209)"      # #050002 al 82 %

# El texto del «Acerca de» (el mismo que en Android); lo pidieron en el Discord el 29/11
CREDITOS = (
    "Este es un proyecto creado únicamente por diversión; el personaje y las imágenes son "
    "propiedad de sus respectivos artistas:\n\n"
    "Logo: Glitch Productions\n"
    "Imagen de interfaz: dummblyx\n"
    "Ícono: pin de destructorrobo\n\n"
    "*Nota: no tenemos nada que ver con Glitch Productions."
)

# Introducción: la primera vez, Doll señala cada control y explica qué hace (los botones están en
# ruso y no todos entienden los símbolos; lo pidieron en el Discord el 01/12). Cada paso: qué partes
# de la ventana se iluminan y el texto. Los pasos cuyas partes no se ven (p. ej. el panel cerrado)
# se saltan. Android tiene los mismos pasos en Intro.kt, con «tocar» en vez de «clic».
PASOS_INTRO = (
    ((), "Привет. Soy Doll.\n\nLos botones de este reproductor están en ruso, así que te los voy a "
         "explicar una sola vez. Presta atención."),
    (("abrir",), "[+] ТРЕКИ = pistas.\n\nAquí abres canciones o una carpeta entera, o las agregas a la "
                 "lista. También puedes arrastrar archivos a la ventana."),
    (("reproducir", "pausa", "stop"), "▶ ИГРАТЬ = reproducir\n❚❚ ПАУЗА = pausa\n■ СТОП = detener "
                                      "(vuelve al principio)\n\nLa barra espaciadora también pausa y sigue."),
    (("anterior", "siguiente"), "<< ПРЕД = canción anterior\n>> СЛЕД = canción siguiente\n\n"
                                "Con Ctrl+← y Ctrl+→ también."),
    (("barra",), "Esta barra es el tiempo de la canción: haz clic o arrastra para ir a otra parte.\n\n"
                 "← y → adelantan o atrasan 5 segundos."),
    (("lista", "aleatorio", "repetir"), "≡ СПИСОК = muestra u oculta la lista\n⤨ СЛУЧ = aleatorio\n"
                                        "↻ = repetir: ВЫКЛ (no), ВСЕ (toda la lista) u ОДИН (una sola)"),
    (("volumen",), "◁)) es el volumen. También con ↑ y ↓."),
    (("panel",), "Aquí está tu música:\nОЧЕРЕДЬ = cola · ТРЕКИ = canciones · АЛЬБОМЫ = álbumes · "
                 "АРТИСТЫ = artistas · ПАПКИ = carpetas\n\nПОИСК = buscar. Doble clic reproduce; "
                 "clic derecho, más opciones."),
    (("menu",), "Si te olvidas de algo, esta introducción queda en ⋮, junto con los créditos.\n\n"
                "Конец. Ahora sí: a escuchar música."),
)

ESTILO = f"""
QWidget {{ color: {TEXTO}; }}
QDialog, QMessageBox {{ background: {NEGRO}; }}
QLabel#titulo {{ color: {ROJO}; font-size: 14pt; font-weight: bold; }}
QLabel#subtitulo {{ color: #888888; font-size: 9pt; }}
QFrame#visor {{ background: {VISOR_PANEL}; border: 1px solid {ROJO}; }}
QLabel#cabeceraVisor {{
    color: {ROJO}; background: transparent; border: none;
    font-size: 8pt; font-weight: bold;
}}
QLabel#pantalla {{
    background: #050002; border: none; padding: 4px 10px; font-size: 11pt;
}}
QLabel#portada {{
    background: #050505; border: 1px solid {ROJO};
    color: #550015; font-weight: bold;
}}
QPushButton {{
    background: #1c1c1c; color: {ROJO}; border: 1px solid #3a0010;
    font-size: 10pt; font-weight: bold; padding: 4px 10px;
}}
QPushButton:hover {{ border-color: {ROJO}; }}
QPushButton:pressed {{ background: {ROJO}; color: #ffffff; }}
QPushButton:checked {{ background: #3a0010; color: #ffffff; border-color: {ROJO}; }}
QPushButton#chico {{ font-size: 9pt; padding: 2px 8px; }}
QPushButton#menuGeneral {{ background: transparent; border: none; font-size: 16pt; padding: 0 8px; }}
QLabel#etiquetaVolumen {{ font-size: 11pt; }}
QLabel#valorVolumen {{ color: {ROJO}; }}
QSlider::groove:horizontal {{ height: 6px; background: #222222; }}
QSlider::sub-page:horizontal {{ background: {ROJO}; }}
QSlider::handle:horizontal {{ background: {ROJO}; width: 12px; margin: -5px 0; }}
QSlider#barraTiempo::groove:horizontal {{ height: 4px; background: #1c1c1c; }}
QSlider#barraTiempo::handle:horizontal {{ width: 10px; margin: -4px 0; }}
QListWidget#lista {{
    background: transparent; border: 1px solid #3a0010; outline: none; font-size: 10pt;
}}
QListWidget#lista::item {{ padding: 2px 6px; }}
QListWidget#lista::item:selected {{ background: {ROJO_OSCURO}; color: #ffffff; }}
QScrollBar:vertical {{ background: transparent; width: 10px; margin: 0; }}
QScrollBar::handle:vertical {{ background: #3a0010; min-height: 24px; }}
QScrollBar::add-line:vertical, QScrollBar::sub-line:vertical {{ height: 0; }}
QScrollBar:horizontal {{ background: transparent; height: 10px; margin: 0; }}
QScrollBar::handle:horizontal {{ background: #3a0010; min-width: 24px; }}
QScrollBar::add-line:horizontal, QScrollBar::sub-line:horizontal {{ width: 0; }}
QScrollBar::add-page, QScrollBar::sub-page {{ background: none; }}  /* sin esto Windows pinta un tramado */
QMenu {{ background: #111111; color: {TEXTO}; border: 1px solid {ROJO}; }}
QMenu::item {{ padding: 4px 18px; }}
QMenu::item:selected {{ background: {ROJO}; color: #ffffff; }}
QToolTip {{ background: #111111; color: {TEXTO}; border: 1px solid {ROJO}; }}
QLabel#pie {{ color: {ROJO}; font-size: 8pt; font-style: italic; }}
QFrame#introTarjeta {{ background: rgba(5, 0, 2, 240); border: 1px solid {ROJO}; }}
QFrame#introTarjeta QLabel {{ background: transparent; border: none; }}
QLabel#introNombre {{ color: {ROJO}; font-size: 12pt; font-weight: bold; }}
QLabel#introPaso {{ color: #888888; font-size: 9pt; }}
QLabel#introTexto {{ font-size: 10pt; }}
QFrame#introTarjeta QLabel#introAvatar {{ border: 1px solid {ROJO}; background: #050505; }}
QTabWidget::pane {{ border: 1px solid #3a0010; background: {FONDO_PANEL}; top: -1px; }}
QTabBar::tab {{
    background: #120004; color: #888888; padding: 5px 10px; border: 1px solid #3a0010;
    border-bottom: none; font-size: 9pt;
}}
QTabBar::tab:selected {{ color: {ROJO}; font-weight: bold; border-color: {ROJO}; background: {FONDO_PANEL}; }}
QLineEdit#buscador {{
    background: #0a0003; color: {TEXTO}; border: 1px solid #3a0010; padding: 4px 6px;
    selection-background-color: {ROJO};
}}
QLineEdit#buscador:focus {{ border-color: {ROJO}; }}
QLabel#estadoBiblioteca {{ color: #666666; font-size: 8pt; }}
QTreeWidget, QListWidget#grupos {{
    background: transparent; border: none; outline: none; font-size: 10pt;
    alternate-background-color: rgba(40, 0, 12, 90);
}}
QTreeWidget::item, QListWidget#grupos::item {{ padding: 2px 4px; }}
QTreeWidget::item:selected, QListWidget#grupos::item:selected {{ background: {ROJO_OSCURO}; color: #ffffff; }}
QHeaderView::section {{ background: #120004; color: {ROJO}; border: none; border-right: 1px solid #3a0010; padding: 3px 6px; }}
QDialog {{ border: 1px solid {ROJO}; }}
QRadioButton::indicator:checked {{ background: {ROJO}; border: 1px solid {ROJO}; border-radius: 6px; }}
QRadioButton::indicator:unchecked {{ border: 1px solid #888888; border-radius: 6px; }}
"""


# ------------------------------------------------------------------- archivos

def carpetas_imagenes():
    """Carpetas donde se buscan las imágenes, en orden de preferencia."""
    if sys.platform == "win32":
        # ProgramW6432 apunta al «Program Files» de 64 bits aunque Python sea de 32.
        bases = [os.environ.get(v) for v in ("ProgramW6432", "ProgramFiles", "ProgramFiles(x86)")]
        carpetas = [Path(b) / NOMBRE_APP / "imagenes" for b in bases if b]
        if not carpetas:
            carpetas = [Path(r"C:\Program Files") / NOMBRE_APP / "imagenes"]
    elif sys.platform == "darwin":
        carpetas = [Path("/Library/Application Support") / NOMBRE_APP / "imagenes"]
    else:
        nombre = NOMBRE_APP.lower()
        carpetas = [
            Path("/usr/share") / nombre / "imagenes",
            Path("/usr/local/share") / nombre / "imagenes",
        ]
    if getattr(sys, "frozen", False):  # empaquetado con PyInstaller: al lado del .exe
        carpetas.append(Path(sys.executable).resolve().parent / "imagenes")
    carpetas.append(Path(__file__).resolve().parent / "imagenes")
    return list(dict.fromkeys(carpetas))  # sin repetidos, manteniendo el orden


def buscar_imagen(nombre):
    for carpeta in carpetas_imagenes():
        for extension in EXTENSIONES_IMAGEN:
            ruta = carpeta / (nombre + extension)
            if ruta.is_file():
                return ruta
    return None


def es_audio(ruta):
    return ruta.lower().rsplit(".", 1)[-1] in EXTENSIONES_AUDIO


def orden_natural(texto):
    """Clave para ordenar «2 tema» antes que «10 tema»."""
    return [int(parte) if parte.isdigit() else parte.lower() for parte in re.split(r"(\d+)", texto)]


def expandir_rutas(rutas):
    """Archivos sueltos tal cual; de las carpetas, todos los audios de adentro (con subcarpetas)."""
    resultado = []
    for ruta in rutas:
        if os.path.isdir(ruta):
            encontrados = []
            for raiz, carpetas, archivos in os.walk(ruta):
                carpetas.sort(key=orden_natural)
                for nombre in sorted(archivos, key=orden_natural):
                    if es_audio(nombre):
                        encontrados.append(os.path.join(raiz, nombre))
            resultado.extend(encontrados)
        elif os.path.isfile(ruta):
            resultado.append(ruta)
    return resultado


def leer_portada(ruta):
    """Bytes de la carátula incrustada en el archivo de audio, o None."""
    if mutagen is None:
        return None
    try:
        audio = mutagen.File(ruta)
    except Exception:
        return None
    if audio is None:
        return None

    imagenes = []  # (tipo, datos); el tipo 3 es la tapa
    for imagen in getattr(audio, "pictures", None) or []:  # FLAC
        imagenes.append((imagen.type, imagen.data))
    etiquetas = audio.tags
    if etiquetas is not None:
        if hasattr(etiquetas, "getall"):  # ID3 (mp3, wav)
            for apic in etiquetas.getall("APIC"):
                imagenes.append((apic.type, apic.data))
        else:
            try:
                for tapa in etiquetas.get("covr", None) or []:  # MP4 (m4a)
                    imagenes.append((3, bytes(tapa)))
                for bloque in etiquetas.get("metadata_block_picture", None) or []:  # ogg, opus
                    try:
                        imagen = Picture(base64.b64decode(bloque))
                        imagenes.append((imagen.type, imagen.data))
                    except Exception:
                        pass
            except Exception:
                pass
    if not imagenes:
        return None
    imagenes.sort(key=lambda par: par[0] != 3)  # la tapa primero
    return imagenes[0][1]


def leer_etiquetas(ruta):
    """(título, artista) de las etiquetas del archivo; lo que falte queda en None."""
    if mutagen is None:
        return None, None
    try:
        audio = mutagen.File(ruta, easy=True)
    except Exception:
        return None, None
    if audio is None or not audio.tags:
        return None, None

    def primero(*claves):
        for clave in claves:
            try:
                valor = audio.tags.get(clave)
            except Exception:
                valor = None
            if valor:
                texto = str(valor[0] if isinstance(valor, list) else valor).strip()
                if texto:
                    return texto
        return None

    # minúsculas: mp3, flac, ogg, m4a; con mayúscula: wma
    return primero("title", "Title"), primero("artist", "Author", "albumartist")


def formato_tiempo(ms):
    minutos, segundos = divmod(max(0, ms) // 1000, 60)
    return f"{minutos:02d}:{segundos:02d}"


# ----------------------------------------------------------------- controles

class BarraTiempo(QSlider):
    """Barra de progreso: un clic salta a ese punto (no de a pasos) y se puede arrastrar."""

    def __init__(self):
        super().__init__(Qt.Orientation.Horizontal, objectName="barraTiempo")
        self.setFocusPolicy(Qt.FocusPolicy.NoFocus)
        self.setCursor(Qt.CursorShape.PointingHandCursor)
        self.setRange(0, 0)

    def mousePressEvent(self, evento):
        if evento.button() == Qt.MouseButton.LeftButton and self.maximum() > 0:
            valor = QStyle.sliderValueFromPosition(
                self.minimum(), self.maximum(), int(evento.position().x()), self.width()
            )
            self.setValue(valor)  # el control queda debajo del mouse y se puede arrastrar
        super().mousePressEvent(evento)


class Visualizador(QWidget):
    """Barras rojas con el espectro del audio que está sonando.

    Sin numpy (sus binarios no vienen firmados y la versión portable para Windows
    tiene que llevar solo binarios firmados): un filtro de Goertzel por banda en
    Python puro, sobre los últimos 512 valores, unas 30 veces por segundo.
    """

    BANDAS = 20
    MUESTRAS = 512
    FRECUENCIA = 22050

    def __init__(self):
        super().__init__()
        self.setFixedHeight(30)
        self.setSizePolicy(QSizePolicy.Policy.Expanding, QSizePolicy.Policy.Fixed)
        n = self.MUESTRAS
        self._muestras = array("h", bytes(2 * n))
        self._ventana = [0.5 - 0.5 * math.cos(2 * math.pi * i / (n - 1)) for i in range(n)]
        # 60 Hz a 10 kHz en escala logarítmica, como se escucha
        frecuencias = [60 * (10000 / 60) ** (i / (self.BANDAS - 1)) for i in range(self.BANDAS)]
        self._coeficientes = [2 * math.cos(2 * math.pi * f / self.FRECUENCIA) for f in frecuencias]
        self._referencia = (n / 4 * 32768) ** 2  # senoidal a todo volumen con ventana de Hann
        self._niveles = [0.0] * self.BANDAS
        self._picos = [0.0] * self.BANDAS
        self._objetivo = [0.0] * self.BANDAS
        self._activo = False
        self._datos_nuevos = False
        self._reloj = QTimer(self)
        self._reloj.setInterval(33)
        self._reloj.timeout.connect(self._tic)
        self._reloj.start()

    @classmethod
    def formato(cls):
        formato = QAudioFormat()
        formato.setSampleRate(cls.FRECUENCIA)
        formato.setChannelCount(1)
        formato.setSampleFormat(QAudioFormat.SampleFormat.Int16)
        return formato

    def recibir(self, buffer):
        crudo = buffer.constData()
        if not crudo:  # al terminar un tema llegan bloques vacíos
            return
        datos = array("h")
        datos.frombytes(bytes(crudo))
        if len(datos) >= self.MUESTRAS:
            self._muestras = datos[-self.MUESTRAS:]
        else:
            self._muestras = self._muestras[len(datos):] + datos
        self._datos_nuevos = True

    def poner_activo(self, activo):
        self._activo = activo

    def niveles(self):
        return list(self._niveles)

    def _analizar(self):
        x = [m * v for m, v in zip(self._muestras, self._ventana)]
        resultado = []
        for c in self._coeficientes:
            s1 = s2 = 0.0
            for valor in x:
                s1, s2 = valor + c * s1 - s2, s1
            potencia = s1 * s1 + s2 * s2 - c * s1 * s2
            decibeles = 10 * math.log10(potencia / self._referencia + 1e-12)
            resultado.append(min(1.0, max(0.0, (decibeles + 60) / 60)))  # de -60 dB a 0 dB
        return resultado

    def _tic(self):
        if not self._activo:
            self._objetivo = [0.0] * self.BANDAS
        elif self._datos_nuevos:
            self._datos_nuevos = False
            self._objetivo = self._analizar()
        cambio = False
        for i, objetivo in enumerate(self._objetivo):
            nivel = self._niveles[i]
            nuevo = objetivo if objetivo > nivel else max(objetivo, nivel - 0.05)  # sube de golpe, baja despacio
            pico = max(nuevo, self._picos[i] - 0.015)
            if nuevo != nivel or pico != self._picos[i]:
                cambio = True
            self._niveles[i], self._picos[i] = nuevo, pico
        if cambio:
            self.update()

    def paintEvent(self, evento):
        pintor = QPainter(self)
        pintor.fillRect(self.rect(), QColor("#050002"))
        n = self.BANDAS
        separacion = 3
        ancho = max(2.0, (self.width() - 12 - separacion * (n - 1)) / n)
        alto = self.height() - 4
        for i in range(n):
            x = 6 + i * (ancho + separacion)
            h = round(self._niveles[i] * alto)
            if h > 0:
                color = QColor(ROJO)
                color.setAlpha(110 + round(145 * self._niveles[i]))
                pintor.fillRect(round(x), self.height() - 2 - h, round(ancho), h, color)
            if self._picos[i] > 0.02:
                y = self.height() - 2 - round(self._picos[i] * alto)
                pintor.fillRect(round(x), y, round(ancho), 2, QColor("#ff8899"))
        pintor.end()


# -------------------------------------------------------------------- ventana

class Indexador(QObject):
    """Busca la música en un hilo aparte y avisa con señales (llegan en el hilo de la ventana)."""

    avance = Signal(str)
    listo = Signal(object)

    def __init__(self, raices, archivo_cache):
        super().__init__()
        self.raices = raices
        self.archivo_cache = archivo_cache
        self.corriendo = False
        self._cancelar = False

    def empezar(self):
        self.corriendo = True
        threading.Thread(target=self._correr, name="d011-biblioteca", daemon=True).start()

    def cancelar(self):
        self._cancelar = True

    def _correr(self):
        cancelado = lambda: self._cancelar
        try:
            rutas = bib.buscar_archivos(self.raices, cancelado, lambda n: self.avance.emit(f"ИНДЕКСАЦИЯ: {n} archivos…"))
            if self._cancelar:
                return
            cache = bib.cargar_cache(self.archivo_cache)
            canciones, nueva = bib.indexar(rutas, cache, cancelado,
                                           lambda i, n: self.avance.emit(f"ИНДЕКСАЦИЯ: etiquetas {i}/{n}…"))
            if self._cancelar:
                return
            try:
                bib.guardar_cache(self.archivo_cache, nueva)
            except OSError:
                pass
            self.corriendo = False
            self.listo.emit(canciones)
        except Exception as e:  # que un error raro no deje la biblioteca «buscando» para siempre
            self.corriendo = False
            self.avance.emit(f"ERR: {e}")
        finally:
            self.corriendo = False


class DialogoOcultar(QDialog):
    """Elegir qué nivel ocultar: la carpeta o alguna de las que la contienen (con sus subcarpetas)."""

    def __init__(self, padre, opciones):
        super().__init__(padre)
        self.setWindowTitle("Ocultar carpeta")
        self._opciones = opciones
        capa = QVBoxLayout(self)
        texto = QLabel("Sus canciones (y las de sus subcarpetas) dejan de aparecer en la biblioteca.\n"
                       "Los archivos no se tocan.")
        capa.addWidget(texto)
        self._grupo = QButtonGroup(self)
        for i, (_, visible) in enumerate(opciones):
            boton = QRadioButton(visible)
            boton.setChecked(i == 0)
            self._grupo.addButton(boton, i)
            capa.addWidget(boton)
        botones = QDialogButtonBox(QDialogButtonBox.StandardButton.Ok | QDialogButtonBox.StandardButton.Cancel)
        botones.button(QDialogButtonBox.StandardButton.Ok).setText("OCULTAR")
        botones.button(QDialogButtonBox.StandardButton.Cancel).setText("Cancelar")
        botones.accepted.connect(self.accept)
        botones.rejected.connect(self.reject)
        capa.addWidget(botones)

    def elegida(self):
        return self._opciones[max(0, self._grupo.checkedId())][0]


class DialogoOcultas(QDialog):
    """La lista negra, para volver a mostrar carpetas."""

    def __init__(self, ventana):
        super().__init__(ventana)
        self.ventana = ventana
        self.setWindowTitle("Carpetas ocultas")
        self.resize(520, 300)
        capa = QVBoxLayout(self)
        capa.addWidget(QLabel("Estas carpetas (y sus subcarpetas) no aparecen en la biblioteca."))
        self.lista = QListWidget(objectName="grupos")
        capa.addWidget(self.lista, 1)
        fila = QHBoxLayout()
        mostrar = QPushButton("MOSTRAR DE NUEVO")
        mostrar.clicked.connect(self._mostrar)
        cerrar = QPushButton("Cerrar")
        cerrar.clicked.connect(self.accept)
        fila.addWidget(mostrar)
        fila.addStretch()
        fila.addWidget(cerrar)
        capa.addLayout(fila)
        self._llenar()

    def _llenar(self):
        self.lista.clear()
        for ruta in sorted(self.ventana.negra):
            item = QListWidgetItem(bib.ruta_visible(ruta, self.ventana.raices))
            item.setData(ROL_RUTA, ruta)
            item.setToolTip(ruta)
            self.lista.addItem(item)
        if not self.ventana.negra:
            self.lista.addItem("(ninguna: para ocultar una, clic derecho en una canción o una carpeta)")

    def _mostrar(self):
        for item in self.lista.selectedItems():
            if item.data(ROL_RUTA):
                self.ventana.mostrar_carpeta(item.data(ROL_RUTA))
        self._llenar()


class IntroDoll(QWidget):
    """
    La introducción: tapa la ventana con un velo oscuro, deja a la vista (con borde rojo) los
    controles del paso y, al lado, la tarjeta de Doll con la explicación, que se escribe de a poco.
    Siguiente: botón, Enter, Espacio, → o clic en cualquier lado. Esc la cierra.
    """

    MARGEN = 6          # aire alrededor de lo que se ilumina
    ANCHO_TARJETA = 430

    def __init__(self, ventana, pasos, avatar, al_terminar):
        super().__init__(ventana)
        self.ventana = ventana
        self.pasos = pasos              # [(lista de widgets, texto)]
        self.al_terminar = al_terminar
        self.paso = -1
        self.texto_completo = ""
        self.letras = 0
        self.setFocusPolicy(Qt.FocusPolicy.StrongFocus)
        self.setCursor(Qt.CursorShape.ArrowCursor)

        self.tarjeta = QFrame(self, objectName="introTarjeta")
        capa = QVBoxLayout(self.tarjeta)
        capa.setContentsMargins(12, 10, 12, 10)
        capa.setSpacing(8)
        arriba = QHBoxLayout()
        arriba.setSpacing(10)
        self.avatar = QLabel(objectName="introAvatar")
        self.avatar.setFixedSize(58, 58)
        self.avatar.setAlignment(Qt.AlignmentFlag.AlignCenter)
        if not avatar.isNull():
            self.avatar.setPixmap(avatar.scaled(
                56, 56, Qt.AspectRatioMode.KeepAspectRatio, Qt.TransformationMode.SmoothTransformation))
        else:
            self.avatar.setText("D011")
        columna = QVBoxLayout()
        columna.setSpacing(0)
        columna.addWidget(QLabel("DOLL", objectName="introNombre"))
        self.etiqueta_paso = QLabel(objectName="introPaso")
        columna.addWidget(self.etiqueta_paso)
        columna.addStretch()
        arriba.addWidget(self.avatar, 0, Qt.AlignmentFlag.AlignTop)
        arriba.addLayout(columna, 1)
        capa.addLayout(arriba)
        self.texto = QLabel(objectName="introTexto")
        self.texto.setWordWrap(True)
        self.texto.setAlignment(Qt.AlignmentFlag.AlignLeft | Qt.AlignmentFlag.AlignTop)
        capa.addWidget(self.texto, 1)
        botones = QHBoxLayout()
        botones.setSpacing(6)
        self.boton_saltar = self._boton("SALTAR", self.terminar)
        self.boton_atras = self._boton("‹ ATRÁS", lambda: self.ir(self.paso - 1))
        self.boton_siguiente = self._boton("SIGUIENTE ›", self.siguiente)
        botones.addWidget(self.boton_saltar)
        botones.addStretch()
        botones.addWidget(self.boton_atras)
        botones.addWidget(self.boton_siguiente)
        capa.addLayout(botones)

        self._maquina = QTimer(self, interval=14)
        self._maquina.timeout.connect(self._escribir)
        ventana.installEventFilter(self)
        self.setGeometry(ventana.rect())

    def _boton(self, texto, accion):
        boton = QPushButton(texto, objectName="chico")
        boton.setFocusPolicy(Qt.FocusPolicy.NoFocus)
        boton.setCursor(Qt.CursorShape.PointingHandCursor)
        boton.clicked.connect(accion)
        return boton

    # --------------------------------------------------------------- pasos

    def empezar(self):
        self.show()
        self.raise_()
        self.setFocus()
        self.ir(0)

    def ir(self, paso):
        if not 0 <= paso < len(self.pasos):
            return
        self.paso = paso
        self.texto_completo = self.pasos[paso][1]
        self.etiqueta_paso.setText(f"ПОМОЩЬ · {paso + 1:02d}/{len(self.pasos):02d}")
        self.boton_atras.setVisible(paso > 0)   # desactivado se veía igual que activo
        self.boton_siguiente.setText("ENTENDIDO" if paso == len(self.pasos) - 1 else "SIGUIENTE ›")
        self.letras = 0
        self._acomodar()
        self.texto.setText("")
        self._maquina.start()

    def siguiente(self):
        if self.letras < len(self.texto_completo):   # primero termina de escribir
            self._completar()
        elif self.paso < len(self.pasos) - 1:
            self.ir(self.paso + 1)
        else:
            self.terminar()

    def terminar(self):
        self._maquina.stop()
        self.ventana.removeEventFilter(self)
        self.hide()
        self.deleteLater()
        self.al_terminar()

    def _escribir(self):
        self.letras = min(len(self.texto_completo), self.letras + 2)
        self.texto.setText(self.texto_completo[: self.letras])
        if self.letras >= len(self.texto_completo):
            self._maquina.stop()

    def _completar(self):
        self.letras = len(self.texto_completo)
        self.texto.setText(self.texto_completo)
        self._maquina.stop()

    # ------------------------------------------------------- dónde va cada cosa

    def zona(self):
        """Rectángulo (en la ventana) que se ilumina en este paso, o None si no hay nada que señalar."""
        if self.paso < 0:
            return None
        rect = QRect()
        for w in self.pasos[self.paso][0]:
            if w.isVisible():
                rect = rect.united(QRect(w.mapTo(self.ventana, QPoint(0, 0)), w.size()))
        if rect.isNull():
            return None
        m = self.MARGEN
        return rect.adjusted(-m, -m, m, m)

    def _acomodar(self):
        """Ubica la tarjeta debajo de la zona si entra; si no, arriba; si no, en el medio."""
        self.setGeometry(self.ventana.rect())
        ancho = min(self.ANCHO_TARJETA, self.width() - 24)
        # El alto, con el texto entero (así no salta mientras se escribe)
        self.texto.setText(self.texto_completo)
        alto = self.tarjeta.layout().heightForWidth(ancho)
        if alto <= 0:
            alto = self.tarjeta.sizeHint().height()
        self.texto.setText(self.texto_completo[: self.letras])
        self.tarjeta.setFixedSize(ancho, alto)
        zona = self.zona()
        separacion = 12
        if zona is None:
            x = (self.width() - ancho) // 2
            y = (self.height() - alto) // 2
        else:
            x = max(12, min(zona.center().x() - ancho // 2, self.width() - ancho - 12))
            if zona.bottom() + separacion + alto <= self.height() - 8:
                y = zona.bottom() + separacion
            elif zona.top() - separacion - alto >= 8:
                y = zona.top() - separacion - alto
            else:   # la zona es muy alta (el panel): la tarjeta va encima, abajo de todo
                y = self.height() - alto - 12
        y = max(8, y)   # en una ventana muy baja, que al menos se vea el principio
        self.tarjeta.move(x, y)
        self.update()

    def eventFilter(self, objeto, evento):
        if objeto is self.ventana and evento.type() == QEvent.Type.Resize and self.paso >= 0:
            self._acomodar()
        return False

    def paintEvent(self, evento):
        pintor = QPainter(self)
        pintor.setRenderHint(QPainter.RenderHint.Antialiasing)
        velo = QPainterPath()
        velo.addRect(self.rect().toRectF())
        zona = self.zona()
        if zona is not None:
            hueco = QPainterPath()
            hueco.addRect(zona.toRectF())
            velo = velo.subtracted(hueco)
        pintor.fillPath(velo, QColor(0, 0, 0, 200))
        if zona is not None:
            pintor.setPen(QPen(QColor(ROJO), 2))
            pintor.drawRect(zona)
        pintor.end()

    # -------------------------------------------------------- mouse y teclado

    def mousePressEvent(self, evento):
        evento.accept()     # que no llegue a lo de abajo

    def mouseReleaseEvent(self, evento):
        evento.accept()
        if evento.button() == Qt.MouseButton.LeftButton:
            self.siguiente()

    def wheelEvent(self, evento):
        evento.accept()

    TECLAS = {
        Qt.Key.Key_Return: "siguiente", Qt.Key.Key_Enter: "siguiente", Qt.Key.Key_Space: "siguiente",
        Qt.Key.Key_Right: "siguiente", Qt.Key.Key_Left: "atras", Qt.Key.Key_Backspace: "atras",
        Qt.Key.Key_Escape: "terminar",
    }

    def event(self, evento):
        # Los atajos de la ventana (Espacio, ←, →, Esc…) no deben actuar mientras se ve la introducción
        if evento.type() == QEvent.Type.ShortcutOverride:
            evento.accept()
            return True
        return super().event(evento)

    def keyPressEvent(self, evento):
        que = self.TECLAS.get(evento.key())
        if que == "siguiente":
            self.siguiente()
        elif que == "atras":
            self.ir(self.paso - 1)
        elif que == "terminar":
            self.terminar()
        evento.accept()


class ReproductorDoll(QWidget):
    def __init__(self):
        super().__init__()
        self.setWindowTitle("D011.EXE")
        self.setMinimumWidth(540)
        self.setAcceptDrops(True)

        self.lista = []          # rutas, en el orden de la lista
        self.indice = 0          # tema actual (posición en self.lista)
        self.orden = []          # orden de reproducción (mezclado si está en aleatorio)
        self.pos_orden = 0
        self.aleatorio = False
        self.repetir = "no"
        self.titulos = {}        # ruta -> (título, artista) ya leídos
        self.ultimo_error = ""
        self.errores_seguidos = 0
        self._posicion_pendiente = None
        self._color_pantalla = None
        self._teclas_globales = {}
        # Vigía: algunos archivos dañados quedan «sonando» en 0:00 sin que Qt avise ningún error
        self._ultima_posicion = -1
        self._segundos_quieto = 0
        self._vigia = QTimer(self)
        self._vigia.setInterval(1000)
        self._vigia.timeout.connect(self._vigilar)
        self._vigia.start()

        self.audio = QAudioOutput(self)
        self.player = QMediaPlayer(self)
        self.player.setAudioOutput(self.audio)
        self.player.mediaStatusChanged.connect(self._cambio_estado_media)
        self.player.errorOccurred.connect(self._error_reproduccion)
        self.player.playbackStateChanged.connect(self._cambio_estado_reproduccion)
        self.player.positionChanged.connect(self._cambio_posicion)
        self.player.durationChanged.connect(self._cambio_duracion)
        self.player.metaDataChanged.connect(self._cambio_metadatos)

        ruta_portada = buscar_imagen("portada")
        self.portada_defecto = QPixmap(str(ruta_portada)) if ruta_portada else QPixmap()
        ruta_fondo = buscar_imagen("fondo")
        self.fondo = QPixmap(str(ruta_fondo)) if ruta_fondo else QPixmap()
        self._fondo_escalado = QPixmap()
        ruta_icono = buscar_imagen("icono") or ruta_portada
        if ruta_icono:
            icono = QIcon(str(ruta_icono))
            if not icono.isNull():
                self.setWindowIcon(icono)

        self._armar_interfaz()
        if QAudioBufferOutput is not None:
            self.salida_buffers = QAudioBufferOutput(Visualizador.formato(), self)
            self.salida_buffers.audioBufferReceived.connect(self.visualizador.recibir)
            self.player.setAudioBufferOutput(self.salida_buffers)
        self._armar_atajos()
        self._cargar_ajustes()
        self._poner_portada(None)
        self._actualizar_visor()

    # ------------------------------------------------------------- interfaz

    def _boton(self, texto, accion, ayuda, chico=False, marcable=False):
        boton = QPushButton(texto)
        if chico:
            boton.setObjectName("chico")
        boton.setToolTip(ayuda)
        boton.setCheckable(marcable)
        boton.setFocusPolicy(Qt.FocusPolicy.NoFocus)  # las teclas las maneja la ventana
        boton.setCursor(Qt.CursorShape.PointingHandCursor)
        boton.clicked.connect(accion)
        return boton

    def _armar_interfaz(self):
        raiz = QVBoxLayout(self)
        raiz.setContentsMargins(25, 15, 25, 10)
        raiz.setSpacing(6)

        # Título centrado y, en la misma fila, «⋮» a la derecha (como en Android)
        cabecera = QGridLayout()
        cabecera.setSpacing(0)
        for fila_cabecera, (texto, nombre) in enumerate((
            ("[ СИСТЕМА: D011.Mp3 ]", "titulo"),
            ("ПРИВЕТ - Absolute Solver Audio Core", "subtitulo"),
        )):
            etiqueta = QLabel(texto, objectName=nombre)
            etiqueta.setAlignment(Qt.AlignmentFlag.AlignCenter)
            cabecera.addWidget(etiqueta, fila_cabecera, 0)
        self.boton_menu = self._boton("⋮", self._menu_general, "Más opciones", True)
        self.boton_menu.setObjectName("menuGeneral")
        cabecera.addWidget(self.boton_menu, 0, 0, 2, 1, Qt.AlignmentFlag.AlignRight | Qt.AlignmentFlag.AlignVCenter)
        raiz.addLayout(cabecera)
        raiz.addSpacing(8)

        # Visor estilo terminal: texto y barras a la izquierda, carátula a la derecha
        visor = QFrame(objectName="visor")
        capa_visor = QVBoxLayout(visor)
        capa_visor.setContentsMargins(6, 4, 6, 6)
        capa_visor.setSpacing(2)
        capa_visor.addWidget(QLabel(">> SYSTEM_LOG // AUDIO_STREAM_OUTPUT", objectName="cabeceraVisor"))
        cuerpo = QHBoxLayout()
        cuerpo.setSpacing(6)
        columna = QVBoxLayout()
        columna.setSpacing(4)
        self.pantalla = QLabel(objectName="pantalla")
        self.pantalla.setAlignment(Qt.AlignmentFlag.AlignLeft | Qt.AlignmentFlag.AlignVCenter)
        # Que un nombre largo no empuje la carátula: se recorta con «…»
        self.pantalla.setSizePolicy(QSizePolicy.Policy.Ignored, QSizePolicy.Policy.Preferred)
        self.visualizador = Visualizador()
        columna.addWidget(self.pantalla, 1)
        columna.addWidget(self.visualizador)
        self.portada = QLabel(objectName="portada")
        self.portada.setFixedSize(TAM_PORTADA + 2, TAM_PORTADA + 2)
        self.portada.setAlignment(Qt.AlignmentFlag.AlignCenter)
        cuerpo.addLayout(columna, 1)
        cuerpo.addWidget(self.portada, 0, Qt.AlignmentFlag.AlignTop)
        capa_visor.addLayout(cuerpo)
        raiz.addWidget(visor)

        # Barra de progreso
        self.barra = BarraTiempo()
        self.barra.setToolTip("Clic o arrastrar para ir a otra parte del tema (← / → : 5 segundos)")
        self.barra.sliderReleased.connect(lambda: self.player.setPosition(self.barra.value()))
        self.barra.sliderMoved.connect(lambda _: self._actualizar_visor())
        raiz.addSpacing(4)
        raiz.addWidget(self.barra)
        raiz.addSpacing(6)

        # Controles principales
        controles = QHBoxLayout()
        controles.setSpacing(6)
        controles.addStretch()
        self.boton_abrir = self._boton("[+]\nТРЕКИ", self._menu_abrir, "Abrir o agregar archivos y carpetas (Ctrl+O)")
        self.boton_anterior = self._boton("<<\nПРЕД", lambda: self.anterior(), "Tema anterior (Ctrl+←)")
        self.boton_reproducir = self._boton("▶\nИГРАТЬ", lambda: self.reproducir(), "Reproducir")
        self.boton_pausa = self._boton("❚❚\nПАУЗА", lambda: self.pausar(), "Pausa (Espacio)")
        self.boton_stop = self._boton("■\nСТОП", lambda: self.detener(), "Detener")
        self.boton_siguiente = self._boton(">>\nСЛЕД", lambda: self.siguiente(), "Tema siguiente (Ctrl+→)")
        for boton in (
            self.boton_anterior, self.boton_reproducir, self.boton_pausa,
            self.boton_stop, self.boton_siguiente, self.boton_abrir,
        ):
            boton.setMinimumSize(70, 46)
            controles.addWidget(boton)
        controles.addStretch()
        raiz.addLayout(controles)
        raiz.addSpacing(6)

        # Lista, modos y volumen en una fila
        fila = QHBoxLayout()
        fila.setSpacing(6)
        self.boton_lista = self._boton("≡ СПИСОК", self._mostrar_lista, "Mostrar u ocultar la lista (L)", True, True)
        self.boton_aleatorio = self._boton("⤨ СЛУЧ", self._cambiar_aleatorio, "Aleatorio (S)", True, True)
        self.boton_repetir = self._boton("", self._cambiar_repetir, "Repetir: no / todos / uno (R)", True)
        for boton in (self.boton_lista, self.boton_aleatorio, self.boton_repetir):
            boton.setMinimumHeight(28)
            fila.addWidget(boton)
        fila.addStretch()
        self.etiqueta_volumen = etiqueta_volumen = QLabel("◁))", objectName="etiquetaVolumen")
        etiqueta_volumen.setToolTip("Volumen (↑ / ↓)")
        self.volumen = QSlider(Qt.Orientation.Horizontal)
        self.volumen.setRange(0, 100)
        self.volumen.setFixedWidth(120)
        self.volumen.setFocusPolicy(Qt.FocusPolicy.NoFocus)
        self.volumen.setToolTip("Volumen (↑ / ↓)")
        self.valor_volumen = QLabel(objectName="valorVolumen")
        self.valor_volumen.setFixedWidth(28)
        self.volumen.valueChanged.connect(self._cambiar_volumen)
        fila.addWidget(etiqueta_volumen)
        fila.addWidget(self.volumen)
        fila.addWidget(self.valor_volumen)
        raiz.addLayout(fila)
        # El volumen va en la salida de audio, no en la canción: vale desde
        # el principio y se mantiene al cambiar de tema.
        self.volumen.setValue(70)
        self._mostrar_modos()

        # Lista de temas (oculta al principio)
        self.panel_lista = QListWidget(objectName="lista")
        self.panel_lista.setFocusPolicy(Qt.FocusPolicy.NoFocus)
        self.panel_lista.setSelectionMode(QAbstractItemView.SelectionMode.ExtendedSelection)
        self.panel_lista.setDragDropMode(QAbstractItemView.DragDropMode.InternalMove)
        self.panel_lista.setMinimumHeight(120)
        self.panel_lista.setContextMenuPolicy(Qt.ContextMenuPolicy.CustomContextMenu)
        self.panel_lista.customContextMenuRequested.connect(self._menu_lista)
        self.panel_lista.itemDoubleClicked.connect(lambda item: self.tocar_fila(self.panel_lista.row(item)))
        self.panel_lista.model().rowsMoved.connect(lambda *_: QTimer.singleShot(0, self._lista_reordenada))
        # La cola va en la primera pestaña del panel, junto a la biblioteca
        self._armar_biblioteca()
        self.panel.hide()
        raiz.addWidget(self.panel, 1)

        raiz.addStretch(0)
        # «/!\» y no «⚠»: en Windows el ⚠ sale como emoji amarillo (Qt ignora el selector U+FE0E)
        pie = QLabel("[ /!\\ WARNING: PROTOCOL OVERRIDE ENGAGED ]", objectName="pie")
        pie.setAlignment(Qt.AlignmentFlag.AlignCenter)
        raiz.addWidget(pie)

    def _armar_atajos(self):
        atajos = (
            ("Space", self.alternar),
            ("Left", lambda: self.saltar(-SALTO_MS)),
            ("Right", lambda: self.saltar(SALTO_MS)),
            ("Ctrl+Left", lambda: self.anterior(aviso=False)),
            ("Ctrl+Right", lambda: self.siguiente(aviso=False)),
            ("Up", lambda: self.volumen.setValue(self.volumen.value() + 5)),
            ("Down", lambda: self.volumen.setValue(self.volumen.value() - 5)),
            ("L", lambda: self.boton_lista.click()),
            ("S", lambda: self.boton_aleatorio.click()),
            ("R", lambda: self.boton_repetir.click()),
            ("Ctrl+O", lambda: self.abrir(archivos=True, agregar=False)),
            ("Del", self.quitar_elegidos),
            ("Ctrl+F", self._ir_al_buscador),
            ("Esc", self._escape),
        )
        for teclas, accion in atajos:
            QShortcut(QKeySequence(teclas), self, activated=accion)
        # Teclas multimedia con la ventana adelante (en Windows además se registran globales)
        for tecla, accion in (
            (Qt.Key.Key_MediaTogglePlayPause, self.alternar),
            (Qt.Key.Key_MediaPlay, self.alternar),
            (Qt.Key.Key_MediaPause, lambda: self.pausar(aviso=False)),
            (Qt.Key.Key_MediaNext, lambda: self.siguiente(aviso=False)),
            (Qt.Key.Key_MediaPrevious, lambda: self.anterior(aviso=False)),
            (Qt.Key.Key_MediaStop, lambda: self.detener(aviso=False)),
        ):
            QShortcut(QKeySequence(tecla), self, activated=accion)

    def resizeEvent(self, evento):
        super().resizeEvent(evento)
        self._actualizar_visor()  # recalcula el recorte del nombre

    def _poner_portada(self, datos):
        imagen = QPixmap()
        if datos:
            imagen.loadFromData(datos)
        if imagen.isNull():
            imagen = self.portada_defecto
        if imagen.isNull():
            self.portada.setText("NO\nSIGNAL")
        else:
            self.portada.setPixmap(imagen.scaled(
                TAM_PORTADA, TAM_PORTADA,
                Qt.AspectRatioMode.KeepAspectRatio,
                Qt.TransformationMode.SmoothTransformation,
            ))

    def _mostrar_modos(self):
        self.boton_aleatorio.setChecked(self.aleatorio)
        texto = {"no": "↻ ВЫКЛ", "todo": "↻ ВСЕ", "uno": "↻ ОДИН"}[self.repetir]
        self.boton_repetir.setText(texto)
        self.boton_repetir.setStyleSheet(
            f"background: #3a0010; color: #ffffff; border-color: {ROJO};" if self.repetir != "no" else ""
        )

    def _texto_tema(self, ruta):
        titulo, artista = self.titulos.get(ruta, (None, None))
        if not titulo and not artista:   # si está en la biblioteca, ya se leyeron sus etiquetas
            c = self.por_ruta.get(os.path.normcase(ruta))
            if c:
                titulo, artista = c.titulo, c.artista
        if titulo and artista:
            return f"{artista} — {titulo}"
        return titulo or Path(ruta).name

    def _actualizar_visor(self, *_):
        if self.player.source().isEmpty():
            texto = "[!] ОЧЕРЕДЬ ПУСТА.\n[!] НЕТ ТРЕКОВ В ПАМЯТИ...\n[!] ОЖИДАНИЕ АУДИОФАЙЛА..."
            color = "#666666"
        else:
            metricas = QFontMetrics(self.pantalla.font())
            ancho = max(60, self.pantalla.width() - 24)

            def recortar(linea):
                return metricas.elidedText(linea, Qt.TextElideMode.ElideRight, ancho)

            ruta = self.player.source().toLocalFile()
            titulo, artista = self.titulos.get(ruta, (None, None))
            estado_reproduccion = self.player.playbackState()
            if self.ultimo_error:
                estado, color = "ОШИБКА", ROJO
                ultima = recortar(f"ERR: {self.ultimo_error}")
            else:
                if estado_reproduccion == QMediaPlayer.PlaybackState.PlayingState:
                    estado, color = "ИГРАЕТ", "#ff3333"
                elif estado_reproduccion == QMediaPlayer.PlaybackState.PausedState:
                    estado, color = "ПРИОСТАНОВЛЕНО", "#ffaa00"
                else:
                    estado, color = "РЕЖИМ ОЖИДАНИЯ", "#888888"
                ultima = "SOLVER: ACTIVE_NODE_OK"
            extras = ""
            if len(self.lista) > 1:
                extras += f"  {self.indice + 1}/{len(self.lista)}"
            if self.aleatorio:
                extras += "  ⤨"
            if self.repetir != "no":
                extras += "  ↻" + ("1" if self.repetir == "uno" else "")
            posicion = self.barra.value() if self.barra.isSliderDown() else self.player.position()
            tiempo = f"{formato_tiempo(posicion)} / {formato_tiempo(self.player.duration())}"
            texto = "\n".join((
                recortar(f"ТРЕК: {titulo or Path(ruta).name}"),
                recortar(f"ИСП.: {artista or '—'}"),
                f"Статус: [{estado}]{extras}",
                f"ВРЕМЯ: [ {tiempo} ]",
                ultima,
            ))
        self.pantalla.setText(texto)
        if color != self._color_pantalla:  # no re-aplicar el estilo en cada tic
            self._color_pantalla = color
            self.pantalla.setStyleSheet(f"color: {color};")

    # ------------------------------------------------------------- la lista

    def _lista_abierta(self):
        # isHidden y no isVisible: antes de mostrar la ventana, isVisible da False igual
        return not self.panel.isHidden()

    def _mostrar_lista(self, visible, ajustar_tamano=True):
        if visible == self._lista_abierta():
            self.boton_lista.setChecked(visible)
            return
        self.boton_lista.setChecked(visible)
        alto = 320
        self.panel.setVisible(visible)
        if ajustar_tamano and not (self.isMaximized() or self.isFullScreen()):
            self.resize(self.width(), self.height() + (alto if visible else -alto))
            self._entrar_en_pantalla()
        if visible:
            self._refrescar_lista()
            self._refrescar_biblioteca()

    def _entrar_en_pantalla(self):
        """Si al crecer la ventana se sale por abajo, la sube; si ni así entra, la achica."""
        pantalla = self.screen().availableGeometry() if self.screen() else None
        if pantalla is None or not self.isVisible():
            return
        marco = self.frameGeometry()
        sobra = marco.height() - pantalla.height()
        if sobra > 0:
            self.resize(self.width(), max(self.minimumSizeHint().height(), self.height() - sobra))
            marco = self.frameGeometry()
        if marco.bottom() > pantalla.bottom():
            self.move(self.x(), max(pantalla.top(), self.y() - (marco.bottom() - pantalla.bottom())))

    def _refrescar_lista(self):
        if not self._lista_abierta():
            return
        self.panel_lista.clear()
        for fila, ruta in enumerate(self.lista):
            item = QListWidgetItem(self._texto_tema(ruta))
            item.setData(ROL_RUTA, ruta)
            item.setToolTip(ruta)
            self.panel_lista.addItem(item)
        self._marcar_actual()
        self._filtrar_cola()

    def _marcar_actual(self):
        for fila in range(self.panel_lista.count()):
            item = self.panel_lista.item(fila)
            actual = fila == self.indice and bool(self.lista)
            item.setData(ROL_ACTUAL, actual)
            ruta = item.data(ROL_RUTA)
            item.setText(("▶ " if actual else "   ") + self._texto_tema(ruta))
            fuente = item.font()
            fuente.setBold(actual)
            item.setFont(fuente)
            item.setForeground(QColor(ROJO if actual else TEXTO))
        if 0 <= self.indice < self.panel_lista.count():
            self.panel_lista.scrollToItem(self.panel_lista.item(self.indice))

    def _lista_reordenada(self):
        """Después de arrastrar temas dentro de la lista."""
        rutas, nuevo = [], self.indice
        for fila in range(self.panel_lista.count()):
            item = self.panel_lista.item(fila)
            rutas.append(item.data(ROL_RUTA))
            if item.data(ROL_ACTUAL):
                nuevo = fila
        if rutas == self.lista and nuevo == self.indice:
            return
        self.lista, self.indice = rutas, nuevo
        self._rehacer_orden()
        self._marcar_actual()
        self._actualizar_visor()

    def _menu_lista(self, punto):
        item = self.panel_lista.itemAt(punto)
        menu = QMenu(self)
        if item is not None:
            menu.addAction("Reproducir", lambda: self.tocar_fila(self.panel_lista.row(item)))
            menu.addAction("Quitar de la lista (Supr)", self.quitar_elegidos)
            menu.addSeparator()
        if self.lista:
            menu.addAction("Vaciar la lista", self.vaciar_lista)
        menu.addAction("Agregar archivos…", lambda: self.abrir(archivos=True, agregar=True))
        menu.addAction("Agregar carpeta…", lambda: self.abrir(archivos=False, agregar=True))
        menu.exec(self.panel_lista.viewport().mapToGlobal(punto))

    def tocar_fila(self, fila):
        if 0 <= fila < len(self.lista):
            self.indice = fila
            self.errores_seguidos = 0
            self._rehacer_orden()
            self._tocar_actual()

    def quitar_elegidos(self):
        if not self._lista_abierta() or self.pestanas.currentIndex() != 0:
            return
        filas = sorted({self.panel_lista.row(item) for item in self.panel_lista.selectedItems()}, reverse=True)
        if not filas:
            return
        quitando_actual = self.indice in filas
        sonando = self.player.playbackState() == QMediaPlayer.PlaybackState.PlayingState
        for fila in filas:
            del self.lista[fila]
            if fila < self.indice:
                self.indice -= 1
        if not self.lista:
            self.vaciar_lista()
            return
        self.indice = min(self.indice, len(self.lista) - 1)
        self._rehacer_orden()
        if quitando_actual:
            self._tocar_actual(reproducir=sonando)
        self._refrescar_lista()
        self._actualizar_visor()

    def vaciar_lista(self):
        self.lista, self.indice, self.orden, self.pos_orden = [], 0, [], 0
        self.ultimo_error = ""
        self.player.stop()
        self.player.setSource(QUrl())
        self._poner_portada(None)
        self._refrescar_lista()
        self._actualizar_visor()

    # --------------------------------------------------------- abrir y soltar

    def _menu_abrir(self):
        menu = QMenu(self)
        menu.addAction("Abrir archivos…  (Ctrl+O)", lambda: self.abrir(archivos=True, agregar=False))
        menu.addAction("Abrir carpeta…", lambda: self.abrir(archivos=False, agregar=False))
        menu.addSeparator()
        menu.addAction("Agregar archivos a la lista…", lambda: self.abrir(archivos=True, agregar=True))
        menu.addAction("Agregar carpeta a la lista…", lambda: self.abrir(archivos=False, agregar=True))
        menu.exec(self.boton_abrir.mapToGlobal(self.boton_abrir.rect().bottomLeft()))

    def abrir(self, archivos, agregar):
        if archivos:
            patrones = " ".join(f"*.{e} *.{e.upper()}" for e in EXTENSIONES_AUDIO)
            rutas, _ = QFileDialog.getOpenFileNames(
                self, "Seleccionar archivos de audio", "", f"Archivos de audio ({patrones})"
            )
        else:
            carpeta = QFileDialog.getExistingDirectory(self, "Seleccionar una carpeta con música")
            rutas = [carpeta] if carpeta else []
        rutas = expandir_rutas(rutas)
        if rutas:
            self.agregar_rutas(rutas) if agregar else self.cargar_rutas(rutas)

    def cargar_rutas(self, rutas, reproducir=True, indice=0, posicion=None):
        """Reemplaza la lista. `rutas` pueden ser archivos o carpetas."""
        rutas = expandir_rutas(rutas)
        if not rutas:
            return
        self.lista = rutas
        self.indice = min(max(0, indice), len(rutas) - 1)
        self.errores_seguidos = 0
        self._rehacer_orden()
        self._posicion_pendiente = posicion
        self._tocar_actual(reproducir)
        self._refrescar_lista()

    def agregar_rutas(self, rutas):
        """Agrega al final; si no había nada, carga y reproduce."""
        rutas = expandir_rutas(rutas)
        if not rutas:
            return
        if not self.lista:
            self.cargar_rutas(rutas)
            return
        self.lista.extend(rutas)
        self._rehacer_orden()
        self._refrescar_lista()
        self._actualizar_visor()

    def dragEnterEvent(self, evento):
        # Con la introducción abierta no se sueltan archivos (sonarían por debajo del velo)
        if evento.mimeData().hasUrls() and getattr(self, "intro", None) is None:
            evento.acceptProposedAction()

    def dragMoveEvent(self, evento):
        if evento.mimeData().hasUrls() and getattr(self, "intro", None) is None:
            evento.acceptProposedAction()

    def dropEvent(self, evento):
        rutas = [url.toLocalFile() for url in evento.mimeData().urls() if url.isLocalFile()]
        if not rutas:
            return
        sobre_lista = self._lista_abierta() and self.panel.geometry().contains(evento.position().toPoint())
        con_ctrl = bool(evento.modifiers() & Qt.KeyboardModifier.ControlModifier)
        if sobre_lista or con_ctrl:
            self.agregar_rutas(rutas)
        else:
            self.cargar_rutas(rutas)
        evento.acceptProposedAction()

    # ----------------------------------------------------------- reproducción

    def _rehacer_orden(self):
        """Orden de reproducción: el de la lista, o mezclado empezando por el tema actual."""
        n = len(self.lista)
        self.orden = list(range(n))
        if self.aleatorio and n > 1:
            resto = [i for i in self.orden if i != self.indice]
            random.shuffle(resto)
            self.orden = [self.indice] + resto
        self.pos_orden = self.orden.index(self.indice) if n else 0

    def _avanzar(self, paso, automatico=False):
        """Mueve self.indice según el orden. False si se terminó la lista (y no hay que repetir)."""
        n = len(self.lista)
        if not n:
            return False
        posicion = self.pos_orden + paso
        if 0 <= posicion < n:
            self.pos_orden = posicion
        elif automatico and self.repetir == "no":
            return False
        elif posicion >= n and self.aleatorio and n > 1:
            # vuelta nueva, mezclada otra vez, sin repetir el último tema al empezar
            actual = self.indice
            nuevo = list(range(n))
            random.shuffle(nuevo)
            if nuevo[0] == actual:
                nuevo.append(nuevo.pop(0))
            self.orden, self.pos_orden = nuevo, 0
        else:
            self.pos_orden = posicion % n
        self.indice = self.orden[self.pos_orden]
        return True

    def _tocar_actual(self, reproducir=True):
        if not self.lista:
            return
        ruta = self.lista[self.indice]
        self.ultimo_error = ""
        self._ultima_posicion, self._segundos_quieto = -1, 0
        if ruta not in self.titulos:
            c = self.por_ruta.get(os.path.normcase(ruta))
            titulo, artista = (c.titulo, c.artista) if c and (c.titulo or c.artista) else leer_etiquetas(ruta)
            if titulo or artista:
                self.titulos[ruta] = (titulo, artista)
        self._poner_portada(leer_portada(ruta))
        self.player.setSource(QUrl.fromLocalFile(ruta))
        if reproducir:
            self.player.play()
        self._marcar_actual()
        self._marcar_actual_biblioteca()
        self._actualizar_visor()

    def alternar(self):
        """Reproducir o pausar (Espacio y la tecla ▶︎⏸)."""
        if self.player.playbackState() == QMediaPlayer.PlaybackState.PlayingState:
            self.player.pause()
        else:
            self.reproducir(aviso=False)

    def reproducir(self, aviso=True):
        if not self.player.source().isEmpty():
            self.player.play()
        elif self.lista:
            self._tocar_actual()
        elif aviso:
            QMessageBox.warning(self, "Предупреждение!", "Сначала загрузите трек.")

    def pausar(self, aviso=True):
        if self.player.source().isEmpty():
            if aviso:
                QMessageBox.warning(self, "внимание", "Очередь пуста.")
        elif self.player.playbackState() == QMediaPlayer.PlaybackState.PlayingState:
            self.player.pause()
        elif self.player.playbackState() == QMediaPlayer.PlaybackState.PausedState:
            self.player.play()

    def detener(self, aviso=True):
        if self.player.source().isEmpty():
            if aviso:
                QMessageBox.warning(self, "Ошибка [!]", "Нечего останавливать.")
        else:
            self.player.stop()

    def siguiente(self, aviso=True):
        if not self.lista:
            if aviso:
                QMessageBox.warning(self, "внимание!", "Репертуар пуст. Загрузите треки.")
            return
        self._avanzar(1)
        self.errores_seguidos = 0
        self._tocar_actual()

    def anterior(self, aviso=True):
        if not self.lista:
            if aviso:
                QMessageBox.warning(self, "Предупреждение!", "[!] ПЛЕЙЛИСТ ПУСТ.")
            return
        # Como en casi todos los reproductores: si ya avanzó un poco, vuelve al principio del tema
        if self.player.position() > 3000 and not self.ultimo_error:
            self.player.setPosition(0)
            return
        self._avanzar(-1)
        self.errores_seguidos = 0
        self._tocar_actual()

    def saltar(self, ms):
        if self.player.isSeekable() and self.player.duration() > 0:
            self.player.setPosition(min(max(0, self.player.position() + ms), self.player.duration() - 500))

    def _cambiar_aleatorio(self):
        self.aleatorio = not self.aleatorio
        self._rehacer_orden()
        self._mostrar_modos()
        self._actualizar_visor()

    def _cambiar_repetir(self):
        self.repetir = REPETIR[(REPETIR.index(self.repetir) + 1) % len(REPETIR)]
        self._mostrar_modos()
        self._actualizar_visor()

    def _cambiar_volumen(self, valor):
        # La barra va en escala «de oído» (logarítmica); Qt quiere lineal.
        lineal = QtAudio.convertVolume(
            valor / 100,
            QtAudio.VolumeScale.LogarithmicVolumeScale,
            QtAudio.VolumeScale.LinearVolumeScale,
        )
        self.audio.setVolume(lineal)
        self.valor_volumen.setText(str(valor))

    def _cambio_posicion(self, posicion):
        if posicion > 0:
            self.errores_seguidos = 0  # este tema sí suena
        if not self.barra.isSliderDown():
            self.barra.blockSignals(True)
            self.barra.setValue(posicion)
            self.barra.blockSignals(False)
        self._actualizar_visor()

    def _cambio_duracion(self, duracion):
        self.barra.setRange(0, max(0, duracion))
        self._actualizar_visor()

    def _cambio_estado_reproduccion(self, estado):
        self.visualizador.poner_activo(estado == QMediaPlayer.PlaybackState.PlayingState)
        self._actualizar_visor()

    def _cambio_metadatos(self):
        """Si mutagen no dio título o artista, usa los que lee Qt."""
        ruta = self.player.source().toLocalFile()
        if not ruta or ruta in self.titulos:
            return
        datos = self.player.metaData()
        titulo = datos.stringValue(QMediaMetaData.Key.Title).strip() or None
        artista = (datos.stringValue(QMediaMetaData.Key.ContributingArtist)
                   or datos.stringValue(QMediaMetaData.Key.AlbumArtist)).strip() or None
        if titulo or artista:
            self.titulos[ruta] = (titulo, artista)
            self._marcar_actual()
            self._actualizar_visor()

    def _cambio_estado_media(self, estado):
        listo = (QMediaPlayer.MediaStatus.LoadedMedia, QMediaPlayer.MediaStatus.BufferedMedia)
        if estado in listo and self._posicion_pendiente:
            self.player.setPosition(self._posicion_pendiente)  # donde había quedado al cerrar
            self._posicion_pendiente = None
        if estado == QMediaPlayer.MediaStatus.EndOfMedia:
            if self.repetir == "uno":
                self.player.setPosition(0)
                self.player.play()
            elif self._avanzar(1, automatico=True):
                self._tocar_actual()
            elif self.lista:
                # Terminó la lista: queda cargado el primer tema, en pausa.
                self.pos_orden = 0
                self.indice = self.orden[0]
                self._tocar_actual(reproducir=False)
            return
        self._actualizar_visor()

    def _error_reproduccion(self, error, mensaje):
        if error == QMediaPlayer.Error.NoError:
            return
        self.ultimo_error = mensaje or "no se pudo reproducir"
        self.errores_seguidos += 1
        self._actualizar_visor()
        # Pasa solo al siguiente, salvo que ya hayan fallado todos seguidos.
        if len(self.lista) > 1 and self.errores_seguidos < len(self.lista):
            indice = self.indice
            QTimer.singleShot(1500, lambda: self._saltar_por_error(indice))

    def _vigilar(self):
        if self.player.playbackState() != QMediaPlayer.PlaybackState.PlayingState or self.ultimo_error:
            self._segundos_quieto = 0
            return
        posicion = self.player.position()
        if posicion == self._ultima_posicion:
            self._segundos_quieto += 1
        else:
            self._ultima_posicion, self._segundos_quieto = posicion, 0
        if self._segundos_quieto >= 3:
            self._segundos_quieto = 0
            self._error_reproduccion(QMediaPlayer.Error.FormatError, "el archivo no suena (¿dañado?)")

    def _saltar_por_error(self, indice):
        if indice != self.indice or not self.ultimo_error:
            return  # mientras tanto se eligió otro tema
        self._avanzar(1)
        self._tocar_actual()

    # ------------------------------------------------------------------ biblioteca

    def _armar_biblioteca(self):
        self.canciones = []        # todas las encontradas (también las de carpetas ocultas)
        self.por_ruta = {}
        self.indexador = None
        self._volver_a_buscar = False
        self._abiertos = {}        # pestaña → clave del álbum/artista/carpeta abierto
        self._grupos = {}          # pestaña → {clave: Grupo}
        ajustes = self._ajustes()
        self.negra = set(str(x) for x in (ajustes.value("lista_negra", [], type=list) or []))
        self.raices = self._raices()

        self.panel = QWidget()
        capa = QVBoxLayout(self.panel)
        capa.setContentsMargins(0, 0, 0, 0)
        capa.setSpacing(4)
        fila = QHBoxLayout()
        fila.setSpacing(6)
        self.buscador = QLineEdit(objectName="buscador")
        self.buscador.setPlaceholderText("> ПОИСК: título, artista, álbum…  (Ctrl+F)")
        self.buscador.setClearButtonEnabled(True)
        # Solo con clic o Ctrl+F: si no, al abrir se quedaría con el foco y Espacio, S, R… se escribirían ahí
        self.buscador.setFocusPolicy(Qt.FocusPolicy.ClickFocus)
        self.setFocusPolicy(Qt.FocusPolicy.ClickFocus)
        self._reloj_busqueda = QTimer(self, singleShot=True, interval=200)
        self._reloj_busqueda.timeout.connect(self._refrescar_biblioteca)
        self.buscador.textChanged.connect(lambda _: self._reloj_busqueda.start())
        self.boton_menu_biblioteca = self._boton("⋮", self._menu_biblioteca, "Carpetas ocultas y dónde buscar música", True)
        self.boton_menu_biblioteca.setMinimumHeight(26)
        fila.addWidget(self.buscador, 1)
        fila.addWidget(self.boton_menu_biblioteca)
        capa.addLayout(fila)
        self.estado_biblioteca = QLabel(objectName="estadoBiblioteca")
        capa.addWidget(self.estado_biblioteca)

        self.pestanas = QTabWidget()
        self.pestanas.setDocumentMode(False)
        self.pestanas.tabBar().setFocusPolicy(Qt.FocusPolicy.NoFocus)
        self.pestanas.addTab(self.panel_lista, "ОЧЕРЕДЬ")
        self.arbol_canciones = self._arbol()
        self.pestanas.addTab(self.arbol_canciones, "ТРЕКИ")
        self.vistas_grupo = {}
        for tipo, nombre in ((2, "АЛЬБОМЫ"), (3, "АРТИСТЫ"), (4, "ПАПКИ")):
            pila = QStackedWidget()
            lista = QListWidget(objectName="grupos")
            lista.setFocusPolicy(Qt.FocusPolicy.NoFocus)
            lista.itemDoubleClicked.connect(lambda item, t=tipo: self._abrir_grupo(t, item.data(ROL_RUTA)))
            lista.setContextMenuPolicy(Qt.ContextMenuPolicy.CustomContextMenu)
            lista.customContextMenuRequested.connect(lambda punto, t=tipo, l=lista: self._menu_grupo(t, l, punto))
            detalle = QWidget()
            capa_detalle = QVBoxLayout(detalle)
            capa_detalle.setContentsMargins(0, 0, 0, 0)
            capa_detalle.setSpacing(2)
            cabecera = QHBoxLayout()
            volver = self._boton("‹", lambda _=False, t=tipo: self._cerrar_grupo(t), "Volver (Esc)", True)
            titulo = QLabel(objectName="cabeceraVisor")
            todo = self._boton("▶ TODO", lambda _=False, t=tipo: self._grupo_abierto_hacer(t, "cargar"), "Reproducir todo", True)
            cola = self._boton("+ COLA", lambda _=False, t=tipo: self._grupo_abierto_hacer(t, "agregar"), "Agregar todo a la cola", True)
            cabecera.addWidget(volver)
            cabecera.addWidget(titulo, 1)
            cabecera.addWidget(todo)
            cabecera.addWidget(cola)
            capa_detalle.addLayout(cabecera)
            arbol = self._arbol()
            capa_detalle.addWidget(arbol, 1)
            pila.addWidget(lista)
            pila.addWidget(detalle)
            self.vistas_grupo[tipo] = (pila, lista, titulo, arbol)
            self.pestanas.addTab(pila, nombre)
        self.pestanas.currentChanged.connect(lambda _: self._refrescar_biblioteca())
        capa.addWidget(self.pestanas, 1)

        # Lo de la última vez enseguida; la búsqueda nueva arranca apenas se muestra la ventana
        self._poner_canciones(bib.desde_cache(bib.cargar_cache(self._archivo_cache())))
        QTimer.singleShot(400, self.buscar_musica)

    def _arbol(self):
        arbol = QTreeWidget()
        arbol.setColumnCount(4)
        arbol.setHeaderLabels(["Título", "Artista", "Álbum", "⏱"])
        arbol.setRootIsDecorated(False)
        arbol.setUniformRowHeights(True)
        arbol.setAlternatingRowColors(True)
        arbol.setFocusPolicy(Qt.FocusPolicy.NoFocus)
        arbol.setSelectionMode(QAbstractItemView.SelectionMode.ExtendedSelection)
        cabecera = arbol.header()
        cabecera.setStretchLastSection(False)
        cabecera.setSectionResizeMode(0, QHeaderView.ResizeMode.Stretch)
        cabecera.setSectionResizeMode(1, QHeaderView.ResizeMode.Interactive)
        cabecera.setSectionResizeMode(2, QHeaderView.ResizeMode.Interactive)
        cabecera.setSectionResizeMode(3, QHeaderView.ResizeMode.ResizeToContents)
        arbol.setColumnWidth(1, 130)
        arbol.setColumnWidth(2, 130)
        arbol.itemDoubleClicked.connect(lambda item, _col, a=arbol: self._tocar_de_arbol(a, item))
        arbol.setContextMenuPolicy(Qt.ContextMenuPolicy.CustomContextMenu)
        arbol.customContextMenuRequested.connect(lambda punto, a=arbol: self._menu_canciones(a, punto))
        return arbol

    def _raices(self):
        prueba = os.environ.get("D011_BIBLIOTECA")
        if prueba:
            return [r for r in prueba.split(os.pathsep) if os.path.isdir(r)]
        extra = [str(x) for x in (self._ajustes().value("carpetas_extra", [], type=list) or []) if os.path.isdir(str(x))]
        return list(dict.fromkeys(bib.raices_por_defecto() + extra))

    def _archivo_cache(self):
        carpeta = QStandardPaths.writableLocation(QStandardPaths.StandardLocation.AppDataLocation)
        return os.path.join(carpeta or os.path.expanduser("~"), "biblioteca.json")

    def buscar_musica(self):
        """Vuelve a recorrer las carpetas en un hilo aparte (la ventana sigue respondiendo)."""
        if self.indexador is not None and self.indexador.corriendo:
            self._volver_a_buscar = True
            return
        self.indexador = Indexador(self.raices, self._archivo_cache())
        self.indexador.avance.connect(self._avance_biblioteca)
        self.indexador.listo.connect(self._biblioteca_lista)
        self.indexador.empezar()
        self._mostrar_estado_biblioteca("ИНДЕКСАЦИЯ: buscando música…")

    def _avance_biblioteca(self, texto):
        self._mostrar_estado_biblioteca(texto)

    def _biblioteca_lista(self, canciones):
        self._poner_canciones(canciones)
        if self._volver_a_buscar:
            self._volver_a_buscar = False
            QTimer.singleShot(0, self.buscar_musica)

    def _poner_canciones(self, canciones):
        self.canciones = canciones
        self.por_ruta = {os.path.normcase(c.ruta): c for c in canciones}
        ajustes = self._ajustes()
        # La primera vez, las notas de voz de WhatsApp quedan ocultas (se pueden volver a mostrar)
        if canciones and not ajustes.value("ocultas_iniciales", False, type=bool):
            nuevas = bib.ocultas_al_empezar(canciones)
            if nuevas:
                self.negra |= nuevas
                self._guardar_negra()
            ajustes.setValue("ocultas_iniciales", True)
        self._refrescar_biblioteca()
        self._refrescar_lista()

    def _mostrar_estado_biblioteca(self, extra=None):
        visibles = len(bib.visibles(self.canciones, self.negra))
        ocultas = len(self.canciones) - visibles
        texto = f"{visibles} треков" + (f" · {ocultas} en carpetas ocultas" if ocultas else "")
        if not self.canciones and not (self.indexador and self.indexador.corriendo):
            texto = "No se encontró música. ⋮ → «Buscar música también en…»"
        self.estado_biblioteca.setText(texto + (f"   [{extra}]" if extra else ""))

    def _guardar_negra(self):
        self._ajustes().setValue("lista_negra", sorted(self.negra))

    def _refrescar_biblioteca(self):
        if not hasattr(self, "pestanas"):
            return
        corriendo = self.indexador is not None and self.indexador.corriendo
        self._mostrar_estado_biblioteca("ИНДЕКСАЦИЯ…" if corriendo else None)
        if not self._lista_abierta():
            return
        tipo = self.pestanas.currentIndex()
        texto = self.buscador.text()
        if tipo == 0:
            self._filtrar_cola()
            return
        visibles = bib.visibles(self.canciones, self.negra)
        if tipo == 1:
            self._llenar_arbol(self.arbol_canciones, bib.buscar(bib.canciones_ordenadas(visibles), texto))
            return
        if tipo == 2:
            grupos = bib.albumes(visibles)
        elif tipo == 3:
            grupos = bib.artistas(visibles)
        else:
            grupos = bib.carpetas(visibles, self.raices)
        self._grupos[tipo] = {g.clave: g for g in grupos}
        pila, lista, titulo, arbol = self.vistas_grupo[tipo]
        abierto = self._grupos[tipo].get(self._abiertos.get(tipo))
        if abierto is not None:
            titulo.setText(f"{abierto.nombre}  ·  {abierto.detalle}")
            self._llenar_arbol(arbol, bib.buscar(abierto.canciones, texto))
            pila.setCurrentIndex(1)
            return
        self._abiertos.pop(tipo, None)
        lista.clear()
        for g in bib.buscar_grupos(grupos, texto):
            item = QListWidgetItem(f"{g.nombre}\n    {g.detalle}  ·  {len(g.canciones)}")
            item.setData(ROL_RUTA, g.clave)
            if tipo == 4:
                item.setToolTip(g.canciones[0].carpeta)
            lista.addItem(item)
        pila.setCurrentIndex(0)

    def _llenar_arbol(self, arbol, canciones):
        arbol.clear()
        actual = os.path.normcase(self.lista[self.indice]) if self.lista else None
        items = []
        for c in canciones:
            item = QTreeWidgetItem([c.titulo_visible, c.artista or "—", c.album or "",
                                    formato_tiempo(c.duracion) if c.duracion else ""])
            item.setData(0, ROL_RUTA, c.ruta)
            item.setToolTip(0, c.ruta)
            item.setTextAlignment(3, Qt.AlignmentFlag.AlignRight | Qt.AlignmentFlag.AlignVCenter)
            if os.path.normcase(c.ruta) == actual:
                self._resaltar(item, True)
            items.append(item)
        arbol.addTopLevelItems(items)

    def _resaltar(self, item, actual):
        for col in range(4):
            fuente = item.font(col)
            fuente.setBold(actual)
            item.setFont(col, fuente)
            item.setForeground(col, QColor(ROJO if actual else TEXTO))

    def _marcar_actual_biblioteca(self):
        """El tema que suena, en rojo en la pestaña que se ve."""
        if not self._lista_abierta():
            return
        tipo = self.pestanas.currentIndex()
        arbol = self.arbol_canciones if tipo == 1 else self.vistas_grupo[tipo][3] if tipo in self.vistas_grupo else None
        if arbol is None:
            return
        actual = os.path.normcase(self.lista[self.indice]) if self.lista else None
        for i in range(arbol.topLevelItemCount()):
            item = arbol.topLevelItem(i)
            self._resaltar(item, os.path.normcase(item.data(0, ROL_RUTA)) == actual)

    def _filtrar_cola(self):
        """Con el buscador, en la cola quedan a la vista solo los temas que coinciden."""
        palabras = bib.normalizar(self.buscador.text()).split() if hasattr(self, "buscador") else []
        for fila in range(self.panel_lista.count()):
            item = self.panel_lista.item(fila)
            texto = bib.normalizar(item.text() + " " + os.path.basename(item.data(ROL_RUTA) or ""))
            item.setHidden(bool(palabras) and not all(p in texto for p in palabras))

    def _abrir_grupo(self, tipo, clave):
        self._abiertos[tipo] = clave
        self._refrescar_biblioteca()

    def _cerrar_grupo(self, tipo):
        self._abiertos.pop(tipo, None)
        self._refrescar_biblioteca()

    def _grupo_abierto_hacer(self, tipo, que):
        grupo = self._grupos.get(tipo, {}).get(self._abiertos.get(tipo))
        if grupo is not None:
            rutas = [c.ruta for c in grupo.canciones]
            self.cargar_rutas(rutas) if que == "cargar" else self.agregar_rutas(rutas)

    def _ir_al_buscador(self):
        if not self._lista_abierta():
            self._mostrar_lista(True)
        self.buscador.setFocus()
        self.buscador.selectAll()

    def _escape(self):
        if self.buscador.text():
            self.buscador.clear()
        elif self.pestanas.currentIndex() in self._abiertos:
            self._cerrar_grupo(self.pestanas.currentIndex())
        self.setFocus()

    def _tocar_de_arbol(self, arbol, item):
        """Doble clic en una canción: suena la lista que se ve, desde esa canción."""
        rutas = [arbol.topLevelItem(i).data(0, ROL_RUTA) for i in range(arbol.topLevelItemCount())]
        elegida = item.data(0, ROL_RUTA)
        rutas = [r for r in rutas if os.path.isfile(r)]
        if elegida in rutas:
            self.cargar_rutas(rutas, indice=rutas.index(elegida))

    def _menu_canciones(self, arbol, punto):
        item = arbol.itemAt(punto)
        if item is None:
            return
        if not item.isSelected():
            arbol.clearSelection()
            item.setSelected(True)
        rutas = [i.data(0, ROL_RUTA) for i in arbol.selectedItems()]
        carpeta = os.path.dirname(item.data(0, ROL_RUTA))
        menu = QMenu(self)
        menu.addAction("Reproducir", lambda: self.cargar_rutas(rutas))
        menu.addAction("Reproducir después", lambda: self.reproducir_despues(rutas))
        menu.addAction("Agregar a la cola", lambda: self.agregar_rutas(rutas))
        menu.addSeparator()
        menu.addAction("Ocultar carpeta…", lambda: self.ocultar_carpeta(carpeta))
        menu.addAction("Abrir la carpeta", lambda: QDesktopServices.openUrl(QUrl.fromLocalFile(carpeta)))
        menu.exec(arbol.viewport().mapToGlobal(punto))

    def _menu_grupo(self, tipo, lista, punto):
        item = lista.itemAt(punto)
        grupo = self._grupos.get(tipo, {}).get(item.data(ROL_RUTA)) if item else None
        if grupo is None:
            return
        rutas = [c.ruta for c in grupo.canciones]
        menu = QMenu(self)
        menu.addAction("Abrir", lambda: self._abrir_grupo(tipo, grupo.clave))
        menu.addAction("Reproducir", lambda: self.cargar_rutas(rutas))
        menu.addAction("Reproducir después", lambda: self.reproducir_despues(rutas))
        menu.addAction("Agregar a la cola", lambda: self.agregar_rutas(rutas))
        if tipo == 4:
            carpeta = grupo.canciones[0].carpeta
            menu.addSeparator()
            menu.addAction("Ocultar carpeta…", lambda: self.ocultar_carpeta(carpeta))
            menu.addAction("Abrir la carpeta", lambda: QDesktopServices.openUrl(QUrl.fromLocalFile(carpeta)))
        menu.exec(lista.viewport().mapToGlobal(punto))

    def _menu_general(self):
        menu = QMenu(self)
        menu.addAction("Ver la introducción", self.mostrar_intro)
        menu.addAction("Acerca de D011", self.acerca_de)
        menu.exec(self.boton_menu.mapToGlobal(self.boton_menu.rect().bottomLeft()))

    def _partes_intro(self):
        """Los widgets que señala cada clave de PASOS_INTRO."""
        return {
            "abrir": [self.boton_abrir],
            "reproducir": [self.boton_reproducir],
            "pausa": [self.boton_pausa],
            "stop": [self.boton_stop],
            "anterior": [self.boton_anterior],
            "siguiente": [self.boton_siguiente],
            "barra": [self.barra],
            "lista": [self.boton_lista],
            "aleatorio": [self.boton_aleatorio],
            "repetir": [self.boton_repetir],
            "volumen": [self.etiqueta_volumen, self.volumen, self.valor_volumen],
            "panel": [self.panel],
            "menu": [self.boton_menu],
        }

    def mostrar_intro(self):
        if getattr(self, "intro", None) is not None:
            return
        partes = self._partes_intro()
        pasos = []
        for claves, texto in PASOS_INTRO:
            widgets = [w for clave in claves for w in partes[clave]]
            # Lo que no está a la vista (el panel cerrado) no se explica
            if not claves or any(w.isVisible() for w in widgets):
                pasos.append((widgets, texto))
        avatar = buscar_imagen("icono") or buscar_imagen("portada")
        self.intro = IntroDoll(self, pasos, QPixmap(str(avatar)) if avatar else QPixmap(), self._intro_terminada)
        self.intro.empezar()

    def _intro_terminada(self):
        self.intro = None
        self._ajustes().setValue("intro_vista", True)
        self.setFocus()

    def intro_pendiente(self):
        return not self._ajustes().value("intro_vista", False, type=bool)

    def acerca_de(self):
        caja = QMessageBox(self)
        caja.setWindowTitle("Acerca de D011")
        caja.setText(f"D011 {VERSION}")
        caja.setInformativeText(CREDITOS)
        caja.setIconPixmap(self.windowIcon().pixmap(64, 64))
        caja.exec()

    def paintEvent(self, evento):
        # Negro y, encima, la imagen de fondo apagada, cubriendo toda la ventana sin deformarse
        pintor = QPainter(self)
        pintor.fillRect(self.rect(), QColor(NEGRO))
        if not self.fondo.isNull():
            if self._fondo_escalado.size() != self.size() * self.devicePixelRatioF():
                escalada = self.fondo.scaled(
                    self.size() * self.devicePixelRatioF(),
                    Qt.AspectRatioMode.KeepAspectRatioByExpanding,
                    Qt.TransformationMode.SmoothTransformation,
                )
                tam = self.size() * self.devicePixelRatioF()
                x = (escalada.width() - tam.width()) // 2
                y = (escalada.height() - tam.height()) // 2
                self._fondo_escalado = escalada.copy(x, y, tam.width(), tam.height())
                self._fondo_escalado.setDevicePixelRatio(self.devicePixelRatioF())
            pintor.setOpacity(ALFA_FONDO)
            pintor.drawPixmap(0, 0, self._fondo_escalado)
        pintor.end()

    def _menu_biblioteca(self):
        menu = QMenu(self)
        menu.addAction("Carpetas ocultas…", self.ver_ocultas)
        menu.addAction("Volver a buscar música", self.buscar_musica)
        menu.addAction("Buscar música también en…", self._agregar_carpeta_biblioteca)
        extra = [str(x) for x in (self._ajustes().value("carpetas_extra", [], type=list) or [])]
        if extra:
            sacar = menu.addMenu("Dejar de buscar en")
            for carpeta in extra:
                sacar.addAction(carpeta, lambda c=carpeta: self._sacar_carpeta_biblioteca(c))
        menu.exec(self.boton_menu_biblioteca.mapToGlobal(self.boton_menu_biblioteca.rect().bottomLeft()))

    def _agregar_carpeta_biblioteca(self):
        carpeta = QFileDialog.getExistingDirectory(self, "Buscar música también en esta carpeta")
        if not carpeta:
            return
        ajustes = self._ajustes()
        extra = [str(x) for x in (ajustes.value("carpetas_extra", [], type=list) or [])]
        if carpeta not in extra:
            ajustes.setValue("carpetas_extra", extra + [carpeta])
        self.raices = self._raices()
        self.buscar_musica()

    def _sacar_carpeta_biblioteca(self, carpeta):
        ajustes = self._ajustes()
        extra = [str(x) for x in (ajustes.value("carpetas_extra", [], type=list) or []) if str(x) != carpeta]
        ajustes.setValue("carpetas_extra", extra)
        self.raices = self._raices()
        self.buscar_musica()

    def ocultar_carpeta(self, carpeta):
        opciones = bib.ancestros(carpeta, self.raices)
        if not opciones:
            return
        dialogo = DialogoOcultar(self, [(r, bib.ruta_visible(r, self.raices)) for r in opciones])
        if dialogo.exec() == QDialog.DialogCode.Accepted:
            self.negra.add(dialogo.elegida())
            self._guardar_negra()
            self._refrescar_biblioteca()

    def ver_ocultas(self):
        DialogoOcultas(self).exec()

    def mostrar_carpeta(self, carpeta):
        self.negra.discard(carpeta)
        self._guardar_negra()
        self._refrescar_biblioteca()

    def reproducir_despues(self, rutas):
        """Los pone justo después del tema actual (también con aleatorio: suenan a continuación)."""
        rutas = expandir_rutas(rutas)
        if not rutas:
            return
        if not self.lista:
            self.cargar_rutas(rutas)
            return
        desde, n = self.indice + 1, len(rutas)
        self.lista[desde:desde] = rutas
        orden = [i + n if i >= desde else i for i in self.orden]
        p = orden.index(self.indice)
        self.orden = orden[: p + 1] + list(range(desde, desde + n)) + orden[p + 1:]
        self.pos_orden = p
        self._refrescar_lista()
        self._actualizar_visor()

    # ------------------------------------------------- ajustes que se recuerdan

    def _ajustes(self):
        return QSettings(NOMBRE_APP, NOMBRE_APP)

    def _cargar_ajustes(self):
        ajustes = self._ajustes()
        self.volumen.setValue(int(ajustes.value("volumen", 70)))
        self.aleatorio = ajustes.value("aleatorio", False, type=bool)
        repetir = str(ajustes.value("repetir", "no"))
        self.repetir = repetir if repetir in REPETIR else "no"
        self._mostrar_modos()
        self.pestanas.setCurrentIndex(min(4, max(0, int(ajustes.value("pestana", 1)))))
        # Desde la 1.3.0 el panel (con la biblioteca) arranca abierto
        if ajustes.value("lista_visible", True, type=bool):
            self._mostrar_lista(True, ajustar_tamano=False)
        geometria = ajustes.value("geometria")
        if geometria is None or not self.restoreGeometry(geometria):
            self.resize(620, max(self.sizeHint().height(), 680 if self._lista_abierta() else 0))

    def restaurar_lista(self):
        """Vuelve a cargar la lista de la última vez (sin reproducir), si los archivos siguen ahí."""
        ajustes = self._ajustes()
        guardadas = ajustes.value("lista", [], type=list) or []
        actual = str(ajustes.value("actual", ""))
        rutas = [r for r in guardadas if isinstance(r, str) and os.path.isfile(r)]
        if not rutas:
            return
        indice = rutas.index(actual) if actual in rutas else 0
        posicion = int(ajustes.value("posicion", 0)) if actual in rutas else 0
        self.cargar_rutas(rutas, reproducir=False, indice=indice, posicion=posicion or None)

    def guardar_ajustes(self):
        ajustes = self._ajustes()
        ajustes.setValue("volumen", self.volumen.value())
        ajustes.setValue("aleatorio", self.aleatorio)
        ajustes.setValue("repetir", self.repetir)
        ajustes.setValue("lista_visible", self._lista_abierta())
        ajustes.setValue("pestana", self.pestanas.currentIndex())
        ajustes.setValue("geometria", self.saveGeometry())
        ajustes.setValue("lista", list(self.lista))
        ajustes.setValue("actual", self.lista[self.indice] if self.lista else "")
        ajustes.setValue("posicion", self.player.position() if self.lista else 0)
        ajustes.sync()

    def closeEvent(self, evento):
        if self.indexador is not None:
            self.indexador.cancelar()
        self.guardar_ajustes()
        self._soltar_teclas_globales()
        super().closeEvent(evento)

    # ---------------------------------------- teclas multimedia en Windows

    def showEvent(self, evento):
        super().showEvent(evento)
        if sys.platform == "win32" and not self._teclas_globales:
            self._registrar_teclas_globales()

    def _registrar_teclas_globales(self):
        """Las teclas multimedia andan aunque D011 esté minimizado o atrás.

        Si otro programa ya las tomó (Spotify, por ejemplo), quedan solo con la ventana adelante.
        """
        try:
            import ctypes
            user32 = ctypes.windll.user32
            ventana = int(self.winId())
            sin_repetir = 0x4000  # MOD_NOREPEAT
            for numero, tecla, accion in (
                (1, 0xB3, self.alternar),                           # VK_MEDIA_PLAY_PAUSE
                (2, 0xB0, lambda: self.siguiente(aviso=False)),     # VK_MEDIA_NEXT_TRACK
                (3, 0xB1, lambda: self.anterior(aviso=False)),      # VK_MEDIA_PREV_TRACK
                (4, 0xB2, lambda: self.detener(aviso=False)),       # VK_MEDIA_STOP
            ):
                if user32.RegisterHotKey(ventana, numero, sin_repetir, tecla):
                    self._teclas_globales[numero] = accion
        except Exception:
            self._teclas_globales = {}

    def _soltar_teclas_globales(self):
        if not self._teclas_globales:
            return
        try:
            import ctypes
            for numero in self._teclas_globales:
                ctypes.windll.user32.UnregisterHotKey(int(self.winId()), numero)
        except Exception:
            pass
        self._teclas_globales = {}

    def nativeEvent(self, tipo, mensaje):
        if self._teclas_globales:
            nombre = tipo.data() if hasattr(tipo, "data") else bytes(tipo)
            if nombre == b"windows_generic_MSG":
                import ctypes.wintypes
                msg = ctypes.wintypes.MSG.from_address(int(mensaje))
                if msg.message == 0x0312 and msg.wParam in self._teclas_globales:  # WM_HOTKEY
                    self._teclas_globales[msg.wParam]()
                    return True, 0
        return super().nativeEvent(tipo, mensaje)


def ejecutar(argv):
    """Abre la ventana y devuelve el código de salida. argv[0] es el programa; el resto, archivos o carpetas."""
    if sys.platform == "win32":
        # Para que la barra de tareas muestre el ícono propio y no el de Python
        try:
            import ctypes
            ctypes.windll.shell32.SetCurrentProcessExplicitAppUserModelID("D011.Reproductor")
        except Exception:
            pass
    app = QApplication(argv)
    app.setApplicationName(NOMBRE_APP)
    app.setApplicationVersion(VERSION)
    fuente = QFont()
    fuente.setFamilies(["Consolas", "DejaVu Sans Mono", "Liberation Mono", "Noto Sans Mono"])
    fuente.setStyleHint(QFont.StyleHint.Monospace)
    fuente.setPointSize(10)
    app.setFont(fuente)
    app.setStyleSheet(ESTILO)

    ventana = ReproductorDoll()
    ventana.show()
    # Archivos o carpetas pasados al abrir (reproductor.py tema.mp3 carpeta/, o «Abrir con»);
    # si no hay, la lista de la última vez.
    rutas = [a for a in app.arguments()[1:] if os.path.exists(a)]
    if rutas:
        ventana.cargar_rutas(rutas)
    else:
        ventana.restaurar_lista()
    # La primera vez (también al actualizar desde una versión sin introducción), Doll explica los botones
    if ventana.intro_pendiente():
        QTimer.singleShot(300, ventana.mostrar_intro)
    return app.exec()


def main():
    sys.exit(ejecutar(sys.argv))


if __name__ == "__main__":
    main()
