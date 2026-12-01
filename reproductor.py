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

Interfaz: la ventana, el panel, los diálogos y el cuadro de la
introducción están en la carpeta «interfaz» (ventana.ui, intro.ui, ocultar.ui,
ocultas.ui), que se editan con Qt Designer, y el estilo en interfaz/estilo.qss.
Este archivo solo busca los widgets por su nombre (objectName) y los conecta: se
pueden mover, cambiar textos, tamaños y ayudas, pero no renombrarlos ni borrarlos.

Arrastrar canciones o carpetas a la ventana las carga (con Ctrl, o soltándolas
sobre la lista, se agregan al final). Al cerrar recuerda la lista, el tema,
el punto donde iba, el volumen y los modos.

Biblioteca (desde la 1.3.0, ver biblioteca.py): secciones con todas las canciones,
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

from PySide6.QtCore import QEvent, QFile, QIODevice, QObject, QPoint, QRect, QSettings, QStandardPaths, Qt, QTimer, QUrl, Signal
from PySide6.QtGui import (
    QColor, QDesktopServices, QFont, QFontMetrics, QIcon, QKeySequence, QPainter, QPainterPath, QPen, QPixmap, QShortcut,
)
from PySide6.QtMultimedia import QAudioFormat, QAudioOutput, QMediaMetaData, QMediaPlayer
from PySide6.QtUiTools import QUiLoader
from PySide6.QtWidgets import (
    QAbstractItemView,
    QApplication,
    QButtonGroup,
    QDialog,
    QFileDialog,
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
    QSplitter,
    QStackedWidget,
    QStyle,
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
VERSION = "1.6.0"
EXTENSIONES_IMAGEN = (".png", ".jpg", ".jpeg", ".webp")
EXTENSIONES_AUDIO = ("mp3", "wav", "flac", "ogg", "opus", "m4a", "aac", "wma")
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
INTRO_REVISION = 2   # 1: la 1.5.0; 2: con los paneles de la 1.6.0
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
    (("lista", "aleatorio", "repetir"), "≡ СПИСОК = muestra u oculta la biblioteca y la cola\n⤨ СЛУЧ = aleatorio\n"
                                        "↻ = repetir: ВЫКЛ (no), ВСЕ (toda la lista) u ОДИН (una sola)"),
    (("volumen",), "◁)) es el volumen. También con ↑ y ↓."),
    (("secciones", "biblioteca"), "Aquí está tu música. A la izquierda eliges qué ver:\nТРЕКИ = canciones · "
                                  "АЛЬБОМЫ = álbumes · АРТИСТЫ = artistas · ПАПКИ = carpetas\n\nПОИСК = buscar. "
                                  "Doble clic reproduce; clic derecho, más opciones."),
    (("cola",), "ОЧЕРЕДЬ = la cola: lo que va a sonar. Arrastra para cambiar el orden y Supr quita.\n\n"
                "Las líneas entre las partes se arrastran para cambiar su tamaño; me acuerdo de cómo las dejas."),
    (("menu",), "Si te olvidas de algo, esta introducción queda en ⋮, junto con los créditos.\n\n"
                "Конец. Ahora sí: a escuchar música."),
)

# La interfaz: los .ui (Qt Designer) y el estilo, en la carpeta «interfaz» al lado de este archivo
# (empaquetado con PyInstaller, __file__ queda en la carpeta interna, donde también va «interfaz»)
CARPETA_INTERFAZ = Path(__file__).resolve().parent / "interfaz"
ESTILO = (CARPETA_INTERFAZ / "estilo.qss").read_text(encoding="utf-8")


class ErrorInterfaz(RuntimeError):
    """Un .ui que no se pudo cargar o al que le falta un widget que usa el código."""


def cargar_ui(nombre, padre=None):
    """Crea los widgets de interfaz/<nombre> (hechos con Qt Designer) y devuelve el de más arriba."""
    cargador = QUiLoader()
    # Los widgets propios que aparecen «promovidos» en los .ui
    for clase in (BarraTiempo, Visualizador):
        cargador.registerCustomWidget(clase)
    archivo = QFile(str(CARPETA_INTERFAZ / nombre))
    if not archivo.open(QIODevice.OpenModeFlag.ReadOnly):
        raise ErrorInterfaz(f"no se encontró {archivo.fileName()}")
    try:
        ui = cargador.load(archivo, padre)
    finally:
        archivo.close()
    if ui is None:
        raise ErrorInterfaz(f"no se pudo leer {nombre}: {cargador.errorString()}")
    ui.setProperty("archivo_ui", nombre)
    return ui


def llenar_con_ui(contenedor, nombre):
    """Carga el .ui y lo pone ocupando todo contenedor (que toma su título y, si es un diálogo, su tamaño)."""
    ui = cargar_ui(nombre, contenedor)
    tam = ui.size()
    capa = QVBoxLayout(contenedor)
    capa.setContentsMargins(0, 0, 0, 0)
    capa.addWidget(ui)
    if ui.windowTitle():
        contenedor.setWindowTitle(ui.windowTitle())
    if isinstance(contenedor, QDialog):
        contenedor.resize(tam)
    return ui


def hijo(ui, nombre, clase=QWidget):
    """El widget con ese objectName dentro del .ui; si alguien lo borró o renombró en Designer, lo dice claro."""
    widget = ui.findChild(clase, nombre)
    if widget is None:
        raise ErrorInterfaz(f"falta el widget «{nombre}» ({clase.__name__}) en interfaz/{ui.property('archivo_ui')}")
    return widget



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

    def __init__(self, padre=None):   # el cargador de .ui la crea con el padre
        super().__init__(Qt.Orientation.Horizontal, padre)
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

    def __init__(self, padre=None):
        super().__init__(padre)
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
        self._opciones = opciones
        ui = llenar_con_ui(self, "ocultar.ui")
        capa = hijo(ui, "opciones").layout()
        self._grupo = QButtonGroup(self)
        for i, (_, visible) in enumerate(opciones):
            boton = QRadioButton(visible)
            boton.setChecked(i == 0)
            self._grupo.addButton(boton, i)
            capa.addWidget(boton)
        hijo(ui, "botonOcultar", QPushButton).clicked.connect(self.accept)
        hijo(ui, "botonCancelar", QPushButton).clicked.connect(self.reject)

    def elegida(self):
        return self._opciones[max(0, self._grupo.checkedId())][0]


class DialogoOcultas(QDialog):
    """La lista negra, para volver a mostrar carpetas."""

    def __init__(self, ventana):
        super().__init__(ventana)
        self.ventana = ventana
        ui = llenar_con_ui(self, "ocultas.ui")
        self.lista = hijo(ui, "listaOcultas", QListWidget)
        hijo(ui, "botonMostrar", QPushButton).clicked.connect(self._mostrar)
        hijo(ui, "botonCerrar", QPushButton).clicked.connect(self.accept)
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

        # La tarjeta de Doll (interfaz/intro.ui): su ancho en Designer es el que usa al ubicarse
        self.tarjeta = cargar_ui("intro.ui", self)
        self.ancho_tarjeta = self.tarjeta.width()
        self.avatar = hijo(self.tarjeta, "introAvatar", QLabel)
        if not avatar.isNull():
            lado = self.avatar.width() - 2
            self.avatar.setPixmap(avatar.scaled(
                lado, lado, Qt.AspectRatioMode.KeepAspectRatio, Qt.TransformationMode.SmoothTransformation))
        else:
            self.avatar.setText("D011")
        self.etiqueta_paso = hijo(self.tarjeta, "introPaso", QLabel)
        self.texto = hijo(self.tarjeta, "introTexto", QLabel)
        self.boton_saltar = hijo(self.tarjeta, "introSaltar", QPushButton)
        self.boton_atras = hijo(self.tarjeta, "introAtras", QPushButton)
        self.boton_siguiente = hijo(self.tarjeta, "introSiguiente", QPushButton)
        self.boton_saltar.clicked.connect(self.terminar)
        self.boton_atras.clicked.connect(lambda: self.ir(self.paso - 1))
        self.boton_siguiente.clicked.connect(self.siguiente)
        self.texto_siguiente = self.boton_siguiente.text()

        self._maquina = QTimer(self, interval=14)
        self._maquina.timeout.connect(self._escribir)
        ventana.installEventFilter(self)
        self.setGeometry(ventana.rect())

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
        self.boton_siguiente.setText("ENTENDIDO" if paso == len(self.pasos) - 1 else self.texto_siguiente)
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
        ancho = min(self.ancho_tarjeta, self.width() - 24)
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

    def _armar_interfaz(self):
        """Carga interfaz/ventana.ui (Qt Designer) y conecta sus widgets, que se buscan por su nombre."""
        self.ui = ui = llenar_con_ui(self, "ventana.ui")

        def boton(nombre, accion):
            b = hijo(ui, nombre, QPushButton)
            b.clicked.connect(accion)
            return b

        self.boton_menu = boton("menuGeneral", self._menu_general)
        self.pantalla = hijo(ui, "pantalla", QLabel)
        self.visualizador = hijo(ui, "visualizador", Visualizador)
        self.portada = hijo(ui, "portada", QLabel)
        self.tam_portada = max(16, self.portada.minimumWidth() - 2)   # sin el borde

        self.barra = hijo(ui, "barraTiempo", BarraTiempo)
        self.barra.sliderReleased.connect(lambda: self.player.setPosition(self.barra.value()))
        self.barra.sliderMoved.connect(lambda _: self._actualizar_visor())

        self.boton_anterior = boton("botonAnterior", lambda: self.anterior())
        self.boton_reproducir = boton("botonReproducir", lambda: self.reproducir())
        self.boton_pausa = boton("botonPausa", lambda: self.pausar())
        self.boton_stop = boton("botonStop", lambda: self.detener())
        self.boton_siguiente = boton("botonSiguiente", lambda: self.siguiente())
        self.boton_abrir = boton("botonAbrir", self._menu_abrir)

        self.boton_lista = boton("botonLista", self._mostrar_lista)
        self.boton_aleatorio = boton("botonAleatorio", self._cambiar_aleatorio)
        self.boton_repetir = boton("botonRepetir", self._cambiar_repetir)
        self.etiqueta_volumen = hijo(ui, "etiquetaVolumen", QLabel)
        self.volumen = hijo(ui, "volumen", QSlider)
        self.valor_volumen = hijo(ui, "valorVolumen", QLabel)
        self.volumen.valueChanged.connect(self._cambiar_volumen)
        # El volumen va en la salida de audio, no en la canción: vale desde
        # el principio y se mantiene al cambiar de tema.
        self._cambiar_volumen(self.volumen.value())
        self._mostrar_modos()

        # Como Elisa: el reproductor arriba y, abajo, tres paneles (secciones | biblioteca | cola);
        # entre las partes hay divisores que se arrastran, y sus tamaños se guardan al cerrar
        self.divisor_principal = hijo(ui, "divisorPrincipal", QSplitter)
        self.divisor_principal.setStretchFactor(0, 0)   # al agrandar la ventana crecen los paneles
        self.divisor_principal.setStretchFactor(1, 1)
        self.panel_secciones = hijo(ui, "panelSecciones")
        self.panel_biblioteca = hijo(ui, "panelBiblioteca")
        self.panel_cola = hijo(ui, "panelCola")
        self.resumen_cola = hijo(ui, "resumenCola", QLabel)
        boton("botonMenuCola", self._menu_cola)

        self.panel_lista = hijo(ui, "lista", QListWidget)
        self.panel_lista.customContextMenuRequested.connect(self._menu_lista)
        self.panel_lista.itemDoubleClicked.connect(lambda item: self.tocar_fila(self.panel_lista.row(item)))
        self.panel_lista.model().rowsMoved.connect(lambda *_: QTimer.singleShot(0, self._lista_reordenada))
        self._armar_biblioteca()
        self.panel.hide()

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
                self.tam_portada, self.tam_portada,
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
        ajustar = ajustar_tamano and not (self.isMaximized() or self.isFullScreen())
        if not visible and ajustar:
            # Para volver igual: el alto de la ventana y dónde estaba el divisor de arriba
            self._antes_de_ocultar = (self.height(), self.divisor_principal.saveState())
            alto = self.height() - (self.panel.height() + self.divisor_principal.handleWidth())
        self.panel.setVisible(visible)
        # El panel está dentro del divisor, dentro del widget del .ui: que el tamaño mínimo de la
        # ventana se recalcule ya (si no, al ocultarlo sigue contando y la ventana no se achica)
        QApplication.sendPostedEvents(None, QEvent.Type.LayoutRequest)
        self.ui.layout().activate()
        self.layout().activate()
        if ajustar:
            if visible:
                alto, estado = getattr(self, "_antes_de_ocultar", (self.height() + 320, None))
                self.resize(self.width(), alto)
                if estado is not None:
                    self.divisor_principal.restoreState(estado)
            else:
                self.resize(self.width(), alto)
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
        self._resumir_cola()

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
        self._acciones_cola(menu)
        menu.exec(self.panel_lista.viewport().mapToGlobal(punto))

    def _menu_cola(self):
        """El ⋮ de la cabecera de la cola (como los botones de la lista de Elisa)."""
        menu = QMenu(self)
        if self.lista:
            menu.addAction("Ir a la que suena", self._ir_a_la_actual)
            menu.addSeparator()
        self._acciones_cola(menu)
        boton = self.sender() if isinstance(self.sender(), QPushButton) else self.panel_lista
        menu.exec(boton.mapToGlobal(boton.rect().bottomLeft()))

    def _acciones_cola(self, menu):
        if self.lista:
            menu.addAction("Vaciar la lista", self.vaciar_lista)
        menu.addAction("Agregar archivos…", lambda: self.abrir(archivos=True, agregar=True))
        menu.addAction("Agregar carpeta…", lambda: self.abrir(archivos=False, agregar=True))

    def _ir_a_la_actual(self):
        item = self.panel_lista.item(self.indice)
        if item is not None:
            self.panel_lista.scrollToItem(item, QAbstractItemView.ScrollHint.PositionAtCenter)

    def _resumir_cola(self):
        """El pie de la cola: cuántas canciones y cuánto duran (las que se sabe por la biblioteca)."""
        total, sabidas = 0, 0
        for ruta in self.lista:
            c = self.por_ruta.get(os.path.normcase(ruta)) if hasattr(self, "por_ruta") else None
            if c is not None and c.duracion:
                total += c.duracion
                sabidas += 1
        if not self.lista:
            self.resumen_cola.setText("Vacía. [+] ТРЕКИ para abrir canciones o una carpeta.")
            return
        horas, resto = divmod(total // 1000, 3600)
        duracion = f"{horas}:{resto // 60:02d}:{resto % 60:02d}" if horas else formato_tiempo(total)
        aprox = "" if sabidas == len(self.lista) else "≥ "
        canciones = "canción" if len(self.lista) == 1 else "canciones"
        self.resumen_cola.setText(f"{len(self.lista)} {canciones} · {aprox}{duracion}" if total else
                                  f"{len(self.lista)} {canciones}")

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
        punto = self.panel_cola.mapFrom(self, evento.position().toPoint())
        sobre_lista = self._lista_abierta() and self.panel_cola.rect().contains(punto)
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

        ui = self.ui
        self.panel = hijo(ui, "panel", QSplitter)
        self.panel.setStretchFactor(0, 0)
        self.panel.setStretchFactor(1, 1)   # la biblioteca es la que crece
        self.panel.setStretchFactor(2, 0)
        self.buscador = hijo(ui, "buscador", QLineEdit)
        # Solo con clic o Ctrl+F (focusPolicy del .ui): si no, al abrir se quedaría con el foco y
        # Espacio, S, R… se escribirían ahí
        self.setFocusPolicy(Qt.FocusPolicy.ClickFocus)
        self._reloj_busqueda = QTimer(self, singleShot=True, interval=200)
        self._reloj_busqueda.timeout.connect(self._refrescar_biblioteca)
        self.buscador.textChanged.connect(lambda _: self._reloj_busqueda.start())
        self.boton_menu_biblioteca = hijo(ui, "botonMenuBiblioteca", QPushButton)
        self.boton_menu_biblioteca.clicked.connect(self._menu_biblioteca)
        self.estado_biblioteca = hijo(ui, "estadoBiblioteca", QLabel)

        # Secciones (como en Elisa): una lista a la izquierda que elige qué muestra el panel del medio.
        # Tipos: 1 canciones, 2 álbumes, 3 artistas, 4 carpetas = filas 0-3 de «secciones» y páginas 0-3 de «vistas»
        self.secciones = hijo(ui, "secciones", QListWidget)
        self.vistas = hijo(ui, "vistas", QStackedWidget)
        self.titulo_seccion = hijo(ui, "tituloSeccion", QLabel)
        self.arbol_canciones = self._preparar_arbol(hijo(ui, "arbolCanciones", QTreeWidget))
        self.vistas_grupo = {}
        for tipo, sufijo in ((2, "Albumes"), (3, "Artistas"), (4, "Carpetas")):
            pila = hijo(ui, "pila" + sufijo, QStackedWidget)
            lista = hijo(ui, "lista" + sufijo, QListWidget)
            lista.itemDoubleClicked.connect(lambda item, t=tipo: self._abrir_grupo(t, item.data(ROL_RUTA)))
            lista.customContextMenuRequested.connect(lambda punto, t=tipo, l=lista: self._menu_grupo(t, l, punto))
            hijo(ui, "volver" + sufijo, QPushButton).clicked.connect(lambda _=False, t=tipo: self._cerrar_grupo(t))
            hijo(ui, "todo" + sufijo, QPushButton).clicked.connect(
                lambda _=False, t=tipo: self._grupo_abierto_hacer(t, "cargar"))
            hijo(ui, "cola" + sufijo, QPushButton).clicked.connect(
                lambda _=False, t=tipo: self._grupo_abierto_hacer(t, "agregar"))
            titulo = hijo(ui, "titulo" + sufijo, QLabel)
            arbol = self._preparar_arbol(hijo(ui, "arbol" + sufijo, QTreeWidget))
            pila.setCurrentIndex(0)
            self.vistas_grupo[tipo] = (pila, lista, titulo, arbol)
        if self.secciones.count() != 4 or self.vistas.count() != 4:
            raise ErrorInterfaz("interfaz/ventana.ui: «secciones» y «vistas» tienen que tener 4 elementos "
                                "(canciones, álbumes, artistas, carpetas)")
        self.secciones.currentRowChanged.connect(self._cambio_seccion)
        self.secciones.setCurrentRow(0)
        self._cambio_seccion(0)

        # Lo de la última vez enseguida; la búsqueda nueva arranca apenas se muestra la ventana
        self._poner_canciones(bib.desde_cache(bib.cargar_cache(self._archivo_cache())))
        QTimer.singleShot(400, self.buscar_musica)

    def _seccion(self):
        """Qué muestra la biblioteca: 1 canciones, 2 álbumes, 3 artistas, 4 carpetas."""
        return max(0, self.secciones.currentRow()) + 1

    def _cambio_seccion(self, fila):
        if fila < 0:
            return
        self.vistas.setCurrentIndex(fila)
        # El título del panel es el nombre de la sección, sin el símbolo de adelante
        texto = self.secciones.item(fila).text()
        self.titulo_seccion.setText(texto.split(" ", 1)[-1] if " " in texto else texto)
        self._refrescar_biblioteca()

    def _preparar_arbol(self, arbol):
        """Lo que Designer no guarda de las listas de canciones: cómo se reparten las columnas, y las señales."""
        cabecera = arbol.header()
        cabecera.setStretchLastSection(False)
        cabecera.setSectionResizeMode(0, QHeaderView.ResizeMode.Stretch)
        cabecera.setSectionResizeMode(1, QHeaderView.ResizeMode.Interactive)
        cabecera.setSectionResizeMode(2, QHeaderView.ResizeMode.Interactive)
        cabecera.setSectionResizeMode(3, QHeaderView.ResizeMode.ResizeToContents)
        arbol.setColumnWidth(1, 130)
        arbol.setColumnWidth(2, 130)
        arbol.itemDoubleClicked.connect(lambda item, _col, a=arbol: self._tocar_de_arbol(a, item))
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
        if not hasattr(self, "vistas_grupo"):   # todavía armando la ventana
            return
        corriendo = self.indexador is not None and self.indexador.corriendo
        self._mostrar_estado_biblioteca("ИНДЕКСАЦИЯ…" if corriendo else None)
        if not self._lista_abierta():
            return
        tipo = self._seccion()
        texto = self.buscador.text()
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
        tipo = self._seccion()
        arbol = self.arbol_canciones if tipo == 1 else self.vistas_grupo[tipo][3] if tipo in self.vistas_grupo else None
        if arbol is None:
            return
        actual = os.path.normcase(self.lista[self.indice]) if self.lista else None
        for i in range(arbol.topLevelItemCount()):
            item = arbol.topLevelItem(i)
            self._resaltar(item, os.path.normcase(item.data(0, ROL_RUTA)) == actual)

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
        elif self._seccion() in self._abiertos:
            self._cerrar_grupo(self._seccion())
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
            "secciones": [self.panel_secciones],
            "biblioteca": [self.panel_biblioteca],
            "cola": [self.panel_cola],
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
        self._ajustes().setValue("intro_vista", INTRO_REVISION)
        self.setFocus()

    def intro_pendiente(self):
        # «intro_vista» era True/False en la 1.5.0 (= revisión 1); si la introducción cambia mucho
        # (como con los paneles de la 1.6.0), se sube INTRO_REVISION y vuelve a salir una vez
        visto = str(self._ajustes().value("intro_vista", "0")).lower()
        revision = 1 if visto == "true" else int(visto) if visto.isdigit() else 0
        return revision < INTRO_REVISION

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
        # En las versiones con pestañas la 0 era la cola (ahora está siempre a la vista, en su panel)
        self.secciones.setCurrentRow(min(4, max(1, int(ajustes.value("pestana", 1)))) - 1)
        # Desde la 1.3.0 el panel (con la biblioteca) arranca abierto
        if ajustes.value("lista_visible", True, type=bool):
            self._mostrar_lista(True, ajustar_tamano=False)
        geometria = ajustes.value("geometria")
        if geometria is None or not self.restoreGeometry(geometria):
            self.resize(980 if self._lista_abierta() else 620,
                        max(self.sizeHint().height(), 720 if self._lista_abierta() else 0))
        # Los tamaños de las partes (divisores). La primera vez con los tres paneles, la ventana de
        # antes (620 de ancho) queda angosta: se ensancha
        # (cada uno en su clave como un QByteArray: en el registro de Windows una lista de binarios no es fiable)
        principal, paneles = ajustes.value("divisor_principal"), ajustes.value("divisor_paneles")
        if principal is not None and paneles is not None:
            self.divisor_principal.restoreState(principal)
            self.panel.restoreState(paneles)
        else:
            self.panel.setSizes([150, 520, 300])
            if self._lista_abierta() and self.width() < 980:
                self.resize(980, self.height())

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
        ajustes.setValue("pestana", self._seccion())
        ajustes.setValue("geometria", self.saveGeometry())
        # Con los paneles ocultos, el divisor de arriba les daría tamaño 0: se guarda el de antes de ocultarlos
        if self._lista_abierta():
            ajustes.setValue("divisor_principal", self.divisor_principal.saveState())
        elif getattr(self, "_antes_de_ocultar", None):
            ajustes.setValue("divisor_principal", self._antes_de_ocultar[1])
        ajustes.setValue("divisor_paneles", self.panel.saveState())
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
