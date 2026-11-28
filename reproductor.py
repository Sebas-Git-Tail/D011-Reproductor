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
"""

import base64
import math
import os
import random
import re
import sys
from array import array
from pathlib import Path

from PySide6.QtCore import QSettings, Qt, QTimer, QUrl
from PySide6.QtGui import QColor, QFont, QFontMetrics, QIcon, QKeySequence, QPainter, QPixmap, QShortcut
from PySide6.QtMultimedia import QAudioFormat, QAudioOutput, QMediaMetaData, QMediaPlayer
from PySide6.QtWidgets import (
    QAbstractItemView,
    QApplication,
    QFileDialog,
    QFrame,
    QHBoxLayout,
    QLabel,
    QListWidget,
    QListWidgetItem,
    QMenu,
    QMessageBox,
    QPushButton,
    QSizePolicy,
    QSlider,
    QStyle,
    QVBoxLayout,
    QWidget,
)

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
VERSION = "1.1.0"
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

ESTILO = f"""
QWidget {{ background: {NEGRO}; color: {TEXTO}; }}
QLabel#titulo {{ color: {ROJO}; font-size: 14pt; font-weight: bold; }}
QLabel#subtitulo {{ color: #888888; font-size: 9pt; }}
QFrame#visor {{ background: {ROJO_OSCURO}; border: 1px solid {ROJO}; }}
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
QLabel#etiquetaVolumen {{ font-size: 11pt; }}
QLabel#valorVolumen {{ color: {ROJO}; }}
QSlider::groove:horizontal {{ height: 6px; background: #222222; }}
QSlider::sub-page:horizontal {{ background: {ROJO}; }}
QSlider::handle:horizontal {{ background: {ROJO}; width: 12px; margin: -5px 0; }}
QSlider#barraTiempo::groove:horizontal {{ height: 4px; background: #1c1c1c; }}
QSlider#barraTiempo::handle:horizontal {{ width: 10px; margin: -4px 0; }}
QListWidget#lista {{
    background: #050002; border: 1px solid #3a0010; outline: none; font-size: 10pt;
}}
QListWidget#lista::item {{ padding: 2px 6px; }}
QListWidget#lista::item:selected {{ background: {ROJO_OSCURO}; color: #ffffff; }}
QScrollBar:vertical {{ background: {NEGRO}; width: 10px; margin: 0; }}
QScrollBar::handle:vertical {{ background: #3a0010; min-height: 24px; }}
QScrollBar::add-line:vertical, QScrollBar::sub-line:vertical {{ height: 0; }}
QMenu {{ background: #111111; color: {TEXTO}; border: 1px solid {ROJO}; }}
QMenu::item {{ padding: 4px 18px; }}
QMenu::item:selected {{ background: {ROJO}; color: #ffffff; }}
QToolTip {{ background: #111111; color: {TEXTO}; border: 1px solid {ROJO}; }}
QLabel#pie {{ color: {ROJO}; font-size: 8pt; font-style: italic; }}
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

        for texto, nombre in (
            ("[ СИСТЕМА: D011.Mp3 ]", "titulo"),
            ("ПРИВЕТ - Absolute Solver Audio Core", "subtitulo"),
        ):
            etiqueta = QLabel(texto, objectName=nombre)
            etiqueta.setAlignment(Qt.AlignmentFlag.AlignCenter)
            raiz.addWidget(etiqueta)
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
        for boton in (
            self._boton("<<\nПРЕД", lambda: self.anterior(), "Tema anterior (Ctrl+←)"),
            self._boton("▶\nИГРАТЬ", lambda: self.reproducir(), "Reproducir"),
            self._boton("❚❚\nПАУЗА", lambda: self.pausar(), "Pausa (Espacio)"),
            self._boton("■\nСТОП", lambda: self.detener(), "Detener"),
            self._boton(">>\nСЛЕД", lambda: self.siguiente(), "Tema siguiente (Ctrl+→)"),
            self.boton_abrir,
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
        etiqueta_volumen = QLabel("◁))", objectName="etiquetaVolumen")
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
        self.panel_lista.hide()
        raiz.addWidget(self.panel_lista, 1)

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
        return not self.panel_lista.isHidden()

    def _mostrar_lista(self, visible, ajustar_tamano=True):
        if visible == self._lista_abierta():
            self.boton_lista.setChecked(visible)
            return
        self.boton_lista.setChecked(visible)
        alto = 220
        self.panel_lista.setVisible(visible)
        if ajustar_tamano and not (self.isMaximized() or self.isFullScreen()):
            self.resize(self.width(), self.height() + (alto if visible else -alto))
            self._entrar_en_pantalla()
        if visible:
            self._refrescar_lista()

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
        if not self._lista_abierta():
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
        if evento.mimeData().hasUrls():
            evento.acceptProposedAction()

    def dragMoveEvent(self, evento):
        if evento.mimeData().hasUrls():
            evento.acceptProposedAction()

    def dropEvent(self, evento):
        rutas = [url.toLocalFile() for url in evento.mimeData().urls() if url.isLocalFile()]
        if not rutas:
            return
        sobre_lista = self._lista_abierta() and self.panel_lista.geometry().contains(evento.position().toPoint())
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
            titulo, artista = leer_etiquetas(ruta)
            if titulo or artista:
                self.titulos[ruta] = (titulo, artista)
        self._poner_portada(leer_portada(ruta))
        self.player.setSource(QUrl.fromLocalFile(ruta))
        if reproducir:
            self.player.play()
        self._marcar_actual()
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
        if ajustes.value("lista_visible", False, type=bool):
            self._mostrar_lista(True, ajustar_tamano=False)
        geometria = ajustes.value("geometria")
        if geometria is None or not self.restoreGeometry(geometria):
            self.resize(560, self.sizeHint().height())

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
        ajustes.setValue("geometria", self.saveGeometry())
        ajustes.setValue("lista", list(self.lista))
        ajustes.setValue("actual", self.lista[self.indice] if self.lista else "")
        ajustes.setValue("posicion", self.player.position() if self.lista else 0)
        ajustes.sync()

    def closeEvent(self, evento):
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
    return app.exec()


def main():
    sys.exit(ejecutar(sys.argv))


if __name__ == "__main__":
    main()
