"""Biblioteca de D011: busca música en las carpetas del usuario y en los otros discos.

Sin Qt, para poder probarlo solo. La ventana lo usa desde un hilo aparte.

- Recorre la carpeta del usuario y los otros discos (en Windows) o lo montado en /run/media,
  /media y /mnt (en Linux), sin entrar a carpetas del sistema, ocultas, ni con un «.nomedia».
- Lee título, artista, álbum, número de pista y duración con mutagen (si está instalado) y los
  guarda en una caché: la segunda vez solo lee los archivos nuevos o cambiados.
- La lista negra son carpetas (con todas sus subcarpetas) que no se muestran: por ejemplo las
  notas de voz de WhatsApp, que arrancan ocultas.

Lo mismo hace la versión de Android (android/…/Indice.kt).
"""

import json
import os
import re
import string
import sys
import unicodedata
from dataclasses import dataclass, field

try:
    import mutagen
except ImportError:
    mutagen = None

EXTENSIONES = ("mp3", "wav", "flac", "ogg", "oga", "opus", "m4a", "aac", "wma")
SIN_ARTISTA = "(sin artista)"
SIN_ALBUM = "(sin álbum)"

# Carpetas donde nunca hay música del usuario (en minúsculas)
SALTEAR = {
    "appdata", "$recycle.bin", "system volume information", "windows", "program files",
    "program files (x86)", "programdata", "recovery", "perflogs", "$windows.~bt", "$windows.~ws",
    "node_modules", "__pycache__", "site-packages", "proc", "sys", "dev", "snap",
}
OCULTAS_AL_EMPEZAR = {"whatsapp voice notes", "whatsapp business voice notes"}


@dataclass
class Cancion:
    ruta: str
    titulo: str | None = None
    artista: str | None = None
    album: str | None = None
    pista: int = 0          # disco*1000 + pista, como Android (0 = sin número)
    duracion: int = 0       # ms
    carpeta: str = field(init=False)
    nombre: str = field(init=False)

    def __post_init__(self):
        self.carpeta = os.path.dirname(self.ruta)
        self.nombre = os.path.basename(self.ruta)

    @property
    def titulo_visible(self):
        return self.titulo or os.path.splitext(self.nombre)[0]


@dataclass
class Grupo:
    clave: str
    nombre: str
    detalle: str
    canciones: list


def es_audio(nombre):
    return nombre.lower().rsplit(".", 1)[-1] in EXTENSIONES if "." in nombre else False


def orden_natural(texto):
    """«2 tema» antes que «10 tema», sin distinguir mayúsculas."""
    return [(0, int(p), "") if p.isdigit() else (1, 0, p.lower()) for p in re.split(r"(\d+)", texto)]


# ----------------------------------------------------------------------------- dónde buscar

def raices_por_defecto():
    """La carpeta del usuario y, además, los otros discos o lo que esté montado."""
    casa = os.path.expanduser("~")
    raices = [casa]
    if sys.platform == "win32":
        try:
            import ctypes
            mascara = ctypes.windll.kernel32.GetLogicalDrives()
            sistema = os.environ.get("SystemDrive", "C:").upper().rstrip("\\")
            for i, letra in enumerate(string.ascii_uppercase):
                if not mascara & (1 << i):
                    continue
                raiz = f"{letra}:\\"
                # 3 = disco fijo, 2 = extraíble (pendrive). Del disco del sistema alcanza con la carpeta del usuario.
                if ctypes.windll.kernel32.GetDriveTypeW(raiz) in (2, 3) and f"{letra}:" != sistema:
                    raices.append(raiz)
        except Exception:
            pass
    elif sys.platform == "darwin":
        if os.path.isdir("/Volumes"):
            raices += [os.path.join("/Volumes", n) for n in os.listdir("/Volumes")]
    else:
        usuario = os.environ.get("USER", "")
        for base in (f"/run/media/{usuario}", f"/media/{usuario}", "/mnt"):
            if os.path.isdir(base):
                try:
                    raices += [os.path.join(base, n) for n in sorted(os.listdir(base))]
                except OSError:
                    pass
    vistas, resultado = set(), []
    for r in raices:
        n = os.path.normcase(os.path.abspath(r))
        if os.path.isdir(r) and n not in vistas:
            vistas.add(n)
            resultado.append(os.path.abspath(r))
    return resultado


def buscar_archivos(raices, cancelar=None, progreso=None):
    """Todas las rutas de audio dentro de las raíces (sin repetir)."""
    encontrados, vistos = [], set()
    for raiz in raices:
        pila = [raiz]
        while pila:
            if cancelar and cancelar():
                return encontrados
            carpeta = pila.pop()
            try:
                with os.scandir(carpeta) as it:
                    entradas = list(it)
            except OSError:
                continue
            if any(e.name == ".nomedia" for e in entradas):
                continue
            for e in entradas:
                try:
                    if e.is_dir(follow_symlinks=False):
                        nombre = e.name.lower()
                        if not e.name.startswith(".") and nombre not in SALTEAR:
                            pila.append(e.path)
                    elif e.is_file() and es_audio(e.name):
                        clave = os.path.normcase(e.path)
                        if clave not in vistos:
                            vistos.add(clave)
                            encontrados.append(e.path)
                except OSError:
                    continue
            if progreso and len(encontrados) % 200 == 0:
                progreso(len(encontrados))
    return encontrados


# ------------------------------------------------------------------------------- etiquetas

def _numero(texto):
    """«3/12» → 3."""
    m = re.match(r"\s*(\d+)", str(texto or ""))
    return int(m.group(1)) if m else 0


def leer_cancion(ruta):
    """Título, artista, álbum, pista y duración (lo que falte queda vacío)."""
    c = Cancion(ruta)
    if mutagen is None:
        return c
    try:
        audio = mutagen.File(ruta, easy=True)
    except Exception:
        audio = None
    if audio is None:
        return c
    try:
        c.duracion = int((audio.info.length or 0) * 1000)
    except Exception:
        pass
    etiquetas = audio.tags or {}

    def primero(*claves):
        for clave in claves:
            try:
                valor = etiquetas.get(clave)
            except Exception:
                valor = None
            if valor:
                texto = str(valor[0] if isinstance(valor, list) else valor).strip()
                if texto:
                    return texto
        return None

    # minúsculas: mp3, flac, ogg, m4a; con mayúscula: wma
    c.titulo = primero("title", "Title")
    c.artista = primero("artist", "Author", "albumartist")
    c.album = primero("album", "WM/AlbumTitle")
    c.pista = _numero(primero("discnumber")) * 1000 + _numero(primero("tracknumber", "WM/TrackNumber"))
    return c


def cargar_cache(archivo):
    try:
        with open(archivo, encoding="utf-8") as f:
            datos = json.load(f)
        return datos if isinstance(datos, dict) else {}
    except (OSError, ValueError):
        return {}


def guardar_cache(archivo, cache):
    os.makedirs(os.path.dirname(archivo), exist_ok=True)
    temporal = archivo + ".tmp"
    with open(temporal, "w", encoding="utf-8") as f:
        json.dump(cache, f, ensure_ascii=False)
    os.replace(temporal, archivo)


def indexar(rutas, cache, cancelar=None, progreso=None):
    """Canciones de las rutas, usando la caché {ruta: [mtime, tamaño, título, artista, álbum, pista, ms]}.

    Devuelve (canciones, caché nueva). Solo lee las etiquetas de lo nuevo o cambiado.
    """
    canciones, nueva = [], {}
    for i, ruta in enumerate(rutas):
        if cancelar and cancelar():
            break
        try:
            st = os.stat(ruta)
        except OSError:
            continue
        guardado = cache.get(ruta)
        if isinstance(guardado, list) and len(guardado) == 7 and guardado[0] == int(st.st_mtime) and guardado[1] == st.st_size:
            c = Cancion(ruta, guardado[2], guardado[3], guardado[4], guardado[5], guardado[6])
        else:
            c = leer_cancion(ruta)
        nueva[ruta] = [int(st.st_mtime), st.st_size, c.titulo, c.artista, c.album, c.pista, c.duracion]
        canciones.append(c)
        if progreso and i % 100 == 0:
            progreso(i, len(rutas))
    return canciones, nueva


def desde_cache(cache):
    """Las canciones de la última vez, para mostrar algo enseguida mientras se vuelve a buscar."""
    return [Cancion(r, d[2], d[3], d[4], d[5], d[6]) for r, d in cache.items() if isinstance(d, list) and len(d) == 7]


# ------------------------------------------------------------------------------ lista negra

def _norm(ruta):
    return os.path.normcase(os.path.normpath(ruta))


def oculta(carpeta, negra):
    """¿La carpeta está en la lista negra (ella o alguna de las que la contienen)?"""
    c = _norm(carpeta)
    for n in negra:
        o = _norm(n)
        if c == o or c.startswith(o.rstrip(os.sep) + os.sep):
            return True
    return False


def visibles(canciones, negra):
    if not negra:
        return list(canciones)
    return [c for c in canciones if not oculta(c.carpeta, negra)]


def raiz_de(carpeta, raices):
    c = _norm(carpeta)
    candidatas = [r for r in raices if c == _norm(r) or c.startswith(_norm(r).rstrip(os.sep) + os.sep)]
    return max(candidatas, key=len) if candidatas else None


def ruta_visible(carpeta, raices):
    """«Música/Rock» si está en la carpeta del usuario; si no, la ruta entera («D:\\Música»)."""
    casa = os.path.expanduser("~")
    if raiz_de(carpeta, [casa]):
        relativa = os.path.relpath(carpeta, casa)
        return "~" if relativa == "." else relativa
    return carpeta


def ancestros(carpeta, raices, maximo=5):
    """La carpeta y las que la contienen, sin llegar a la raíz de búsqueda (ocultaría todo)."""
    raiz = raiz_de(carpeta, raices)
    lista, c = [], os.path.normpath(carpeta)
    while len(lista) < maximo:
        if raiz and _norm(c) == _norm(raiz):
            break
        padre = os.path.dirname(c)
        if padre == c:                       # raíz del disco
            break
        lista.append(c)
        c = padre
    return lista


def ocultas_al_empezar(canciones):
    """Las carpetas de notas de voz de WhatsApp que hay, para ocultarlas la primera vez."""
    resultado = set()
    for carpeta in {c.carpeta for c in canciones}:
        partes = carpeta.split(os.sep)
        for i, p in enumerate(partes):
            if i > 0 and p.lower() in OCULTAS_AL_EMPEZAR:
                resultado.add(os.sep.join(partes[: i + 1]))
                break
    return resultado


# ---------------------------------------------------------------------------------- buscar

def normalizar(texto):
    """Minúsculas y sin tildes («Canción» → «cancion»)."""
    return "".join(ch for ch in unicodedata.normalize("NFD", texto.lower()) if unicodedata.category(ch) != "Mn")


def _palabras(busqueda):
    return [p for p in normalizar(busqueda).split() if p]


def buscar(canciones, busqueda):
    palabras = _palabras(busqueda)
    if not palabras:
        return list(canciones)
    resultado = []
    for c in canciones:
        texto = normalizar(" ".join(x for x in (c.titulo, c.artista, c.album, c.nombre, os.path.basename(c.carpeta)) if x))
        if all(p in texto for p in palabras):
            resultado.append(c)
    return resultado


def buscar_grupos(grupos, busqueda):
    """El grupo aparece si coincide su nombre o alguna de sus canciones."""
    palabras = _palabras(busqueda)
    if not palabras:
        return list(grupos)
    resultado = []
    for g in grupos:
        texto = normalizar(g.nombre + " " + g.detalle)
        if all(p in texto for p in palabras) or buscar(g.canciones, busqueda):
            resultado.append(g)
    return resultado


# ------------------------------------------------------------------------ ordenar y agrupar

def _por_pista(c):
    return (c.pista if c.pista > 0 else 10**9, orden_natural(c.nombre))


def canciones_ordenadas(canciones):
    return sorted(canciones, key=lambda c: (orden_natural(c.titulo_visible), orden_natural(c.nombre)))


def albumes(canciones):
    grupos = {}
    for c in canciones:  # sin etiqueta de álbum, cada carpeta es un álbum aparte
        grupos.setdefault(("a", c.album) if c.album else ("c", c.carpeta), []).append(c)
    resultado = []
    for clave, cs in grupos.items():
        artistas = sorted({c.artista for c in cs if c.artista})
        detalle = SIN_ARTISTA if not artistas else artistas[0] if len(artistas) == 1 else "varios"
        nombre = cs[0].album or os.path.basename(cs[0].carpeta) or SIN_ALBUM
        resultado.append(Grupo(f"album:{clave}", nombre, detalle, sorted(cs, key=_por_pista)))
    return sorted(resultado, key=lambda g: orden_natural(g.nombre))


def artistas(canciones):
    grupos = {}
    for c in canciones:
        grupos.setdefault(c.artista or SIN_ARTISTA, []).append(c)
    resultado = []
    for artista, cs in grupos.items():
        n = len({c.album for c in cs if c.album})
        ordenadas = sorted(cs, key=lambda c: (orden_natural(c.album or "\uffff"), _por_pista(c)))
        resultado.append(Grupo(f"artista:{artista}", artista, "1 álbum" if n == 1 else f"{n} álbumes", ordenadas))
    return sorted(resultado, key=lambda g: orden_natural(g.nombre))


def carpetas(canciones, raices):
    grupos = {}
    for c in canciones:
        grupos.setdefault(c.carpeta, []).append(c)
    resultado = []
    for carpeta, cs in grupos.items():
        visible = ruta_visible(carpeta, raices)
        padre = os.path.dirname(visible) or ("~" if visible != "~" else "")
        resultado.append(Grupo(f"carpeta:{carpeta}", os.path.basename(carpeta) or carpeta, padre,
                               sorted(cs, key=lambda c: orden_natural(c.nombre))))
    # Parte por parte, así cada carpeta queda seguida de sus subcarpetas
    return sorted(resultado, key=lambda g: [orden_natural(p) for p in re.split(r"[\\/]", os.path.join(g.detalle, g.nombre))])
