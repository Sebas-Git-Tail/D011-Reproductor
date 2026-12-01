"""Pruebas de D011 sin ventana visible y en silencio (volumen 0 mientras suena).

Uso (Linux): python3 pruebas/prueba_reproductor.py
Necesita ffmpeg, Pillow y mutagen. Genera tonos de prueba en una carpeta temporal,
usa una configuración aparte (no toca la tuya) y sale con código 1 si algo falla.
Opcional: --captura ARCHIVO.png guarda cómo se ve la ventana al final.
"""
import base64, os, shutil, subprocess, sys, tempfile
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent
D = tempfile.mkdtemp(prefix="d011-prueba-")
CAPTURA = sys.argv[sys.argv.index("--captura") + 1] if "--captura" in sys.argv else None
os.environ["QT_QPA_PLATFORM"] = "offscreen"
os.environ["XDG_CONFIG_HOME"] = os.path.join(D, "config")  # QSettings aparte
os.environ["XDG_DATA_HOME"] = os.path.join(D, "datos")     # caché de la biblioteca aparte
sys.path.insert(0, str(RAIZ))
os.chdir(D)
from PIL import Image
from mutagen.id3 import ID3, APIC, TIT2, TPE1
from mutagen.mp4 import MP4, MP4Cover

M = os.path.join(D, "musica")
shutil.rmtree(M, ignore_errors=True)
os.makedirs(os.path.join(M, "sub"))


def tono(salida, frec, seg, *extra):
    subprocess.run(["ffmpeg", "-nostdin", "-loglevel", "error", "-y", "-f", "lavfi", "-i",
                    f"sine=frequency={frec}:duration={seg}", *extra, salida], check=True)


def png(color):
    p = os.path.join(D, f"tapa-{color}.png"); Image.new("RGB", (200, 200), color).save(p); return open(p, "rb").read()


tono(f"{M}/1 uno.mp3", 440, 8)
t = ID3(f"{M}/1 uno.mp3"); t.add(TIT2(encoding=3, text="Título Uno")); t.add(TPE1(encoding=3, text="Artista A"))
t.add(APIC(encoding=3, mime="image/png", type=3, data=png("red"))); t.save()
tono(f"{M}/2 dos.m4a", 660, 3, "-c:a", "aac")
m = MP4(f"{M}/2 dos.m4a"); m["\xa9nam"] = ["Título Dos"]; m["\xa9ART"] = ["Artista B"]
m["covr"] = [MP4Cover(png("blue"), imageformat=MP4Cover.FORMAT_PNG)]; m.save()
tono(f"{M}/10 diez.wma", 880, 3, "-c:a", "wmav2", "-metadata", "title=Título Diez", "-metadata", "artist=Artista C")
tono(f"{M}/sub/3 tres.aac", 550, 3, "-c:a", "aac")
open(f"{M}/notas.txt", "w").write("no es audio")
open(f"{M}/sub/roto.flac", "wb").write(os.urandom(4000))
# Otra carpeta para la biblioteca, con notas de voz de WhatsApp (arrancan ocultas)
O = os.path.join(D, "otra")
VOZ = os.path.join(O, "WhatsApp", "Media", "WhatsApp Voice Notes", "202648")
os.makedirs(VOZ)
tono(f"{VOZ}/PTT-1.opus", 300, 2, "-c:a", "libopus")
os.makedirs(os.path.join(O, ".oculta"))
tono(f"{O}/.oculta/no.mp3", 300, 1)              # carpeta oculta: no se busca ahí
os.environ["D011_BIBLIOTECA"] = M + os.pathsep + O

import reproductor as r
from PySide6.QtCore import Qt, QMimeData, QUrl, QPointF
from PySide6.QtGui import QDropEvent
from PySide6.QtWidgets import QApplication
from PySide6.QtMultimedia import QMediaPlayer
from PySide6.QtTest import QTest

resultados = []


def ok(cond, msg):
    resultados.append(("OK  " if cond else "MAL ") + msg)


app = QApplication([])
app.setStyleSheet(r.ESTILO)
w = r.ReproductorDoll()
w.volumen.setValue(0)
w.show()
w.activateWindow()
QTest.qWaitForWindowExposed(w)
QTest.qWait(200)
nombre = lambda: os.path.basename(w.player.source().toLocalFile())
Est = QMediaPlayer.PlaybackState

# a) carpetas: orden natural, subcarpetas, filtra lo que no es audio
rutas = r.expandir_rutas([M])
ok([os.path.relpath(x, M) for x in rutas] == ["1 uno.mp3", "2 dos.m4a", "10 diez.wma", "sub/3 tres.aac", "sub/roto.flac"],
   f"carpeta expandida en orden: {[os.path.relpath(x, M) for x in rutas]}")

# b) cargar la carpeta: suena el primero con título/artista y carátula
w.cargar_rutas([M])
QTest.qWait(1500)
ok(w.player.playbackState() == Est.PlayingState and nombre() == "1 uno.mp3", f"suena el primero ({nombre()})")
ok("Título Uno" in w.pantalla.text() and "Artista A" in w.pantalla.text(), "visor con título y artista (mp3)")
color = lambda: w.portada.pixmap().toImage().pixelColor(55, 55).name()
ok(color() == "#ff0000", f"carátula del mp3 ({color()})")

# j) visualizador con un tono de 440 Hz
QTest.qWait(800)
niveles = w.visualizador.niveles()
ok(max(niveles) > 0.4, f"visualizador se mueve (máximo {max(niveles):.2f}, banda {niveles.index(max(niveles))})")

# c) barra de progreso: rango, clic al 75 %
ok(abs(w.barra.maximum() - 8000) < 300, f"barra con la duración ({w.barra.maximum()} ms)")
QTest.mouseClick(w.barra, Qt.MouseButton.LeftButton, Qt.KeyboardModifier.NoModifier,
                 QPointF(w.barra.width() * 0.75, w.barra.height() / 2).toPoint())
QTest.qWait(500)
ok(5300 < w.player.position() < 6800, f"clic en la barra al 75 % → {w.player.position()} ms")

# d) teclas
QTest.keyClick(w, Qt.Key.Key_Left); QTest.qWait(400)
ok(500 < w.player.position() < 2300, f"← retrocede 5 s → {w.player.position()} ms")
QTest.keyClick(w, Qt.Key.Key_Space); QTest.qWait(300)
ok(w.player.playbackState() == Est.PausedState, "Espacio pausa")
QTest.qWait(1000)
ok(max(w.visualizador.niveles()) < 0.05, f"en pausa las barras bajan ({max(w.visualizador.niveles()):.2f})")
QTest.keyClick(w, Qt.Key.Key_Space); QTest.qWait(300)
ok(w.player.playbackState() == Est.PlayingState, "Espacio sigue")
QTest.keyClick(w, Qt.Key.Key_Right, Qt.KeyboardModifier.ControlModifier); QTest.qWait(1200)
ok(nombre() == "2 dos.m4a", f"Ctrl+→ pasa al siguiente ({nombre()})")
ok("Título Dos" in w.pantalla.text() and "Artista B" in w.pantalla.text(), "visor con título y artista (m4a)")
ok(color() == "#0000ff", f"carátula del m4a ({color()})")
QTest.keyClick(w, Qt.Key.Key_MediaNext); QTest.qWait(1200)
ok(nombre() == "10 diez.wma", f"tecla multimedia ⏭ ({nombre()})")
ok("Título Diez" in w.pantalla.text(), f"título del wma: {w.pantalla.text().splitlines()[0]}")
QTest.keyClick(w, Qt.Key.Key_Left, Qt.KeyboardModifier.ControlModifier); QTest.qWait(1200)
ok(nombre() == "2 dos.m4a", f"Ctrl+← vuelve ({nombre()})")
QTest.keyClick(w, Qt.Key.Key_MediaTogglePlayPause); QTest.qWait(300)
ok(w.player.playbackState() == Est.PausedState, "tecla multimedia ▶︎⏸ pausa")
w.player.stop(); QTest.qWait(200)
QTest.keyClick(w, Qt.Key.Key_Up); QTest.keyClick(w, Qt.Key.Key_Up)
ok(w.volumen.value() == 10, f"↑ sube el volumen (detenido): {w.volumen.value()}")
QTest.keyClick(w, Qt.Key.Key_Down); QTest.keyClick(w, Qt.Key.Key_Down); QTest.keyClick(w, Qt.Key.Key_Down)
ok(w.volumen.value() == 0, f"↓ baja el volumen: {w.volumen.value()}")

# g) lista (desde la 1.3.0 el panel arranca abierto)
ok(w._lista_abierta(), "el panel arranca abierto")
QTest.keyClick(w, Qt.Key.Key_L); QTest.qWait(100)
ok(not w._lista_abierta(), "L oculta el panel")
QTest.keyClick(w, Qt.Key.Key_L); QTest.qWait(200)
ok(w._lista_abierta() and w.panel_lista.count() == 5, f"L muestra la lista ({w.panel_lista.count()} temas)")
ok(w.panel_lista.item(1).text().startswith("▶") and "Artista B — Título Dos" in w.panel_lista.item(1).text(),
   f"tema actual marcado: {w.panel_lista.item(1).text()!r}")
w.tocar_fila(3); QTest.qWait(1200)
ok(nombre() == "3 tres.aac", f"doble clic (fila 3) → {nombre()}")
w.panel_lista.model().moveRow(w.panel_lista.model().index(3, 0).parent(), 3, w.panel_lista.model().index(0, 0).parent(), 0)
QTest.qWait(200)
ok(os.path.basename(w.lista[0]) == "3 tres.aac" and w.indice == 0, f"reordenar sigue al tema actual (indice {w.indice}, {[os.path.basename(x) for x in w.lista]})")
w.panel_lista.clearSelection(); w.panel_lista.item(4).setSelected(True)
QTest.keyClick(w, Qt.Key.Key_Delete); QTest.qWait(200)
ok(len(w.lista) == 4 and not any("roto" in x for x in w.lista), f"Supr quita el elegido ({[os.path.basename(x) for x in w.lista]})")

# e) aleatorio: recorre todos sin repetir
w.player.stop()
QTest.keyClick(w, Qt.Key.Key_S); QTest.qWait(100)
ok(w.aleatorio and sorted(w.orden) == list(range(4)) and w.orden[0] == w.indice, f"S activa aleatorio, orden {w.orden}")
vistos = [w.indice]
for _ in range(3):
    w._avanzar(1); vistos.append(w.indice)
ok(sorted(vistos) == list(range(4)), f"aleatorio pasa por todos una vez: {vistos}")
QTest.keyClick(w, Qt.Key.Key_S)

# f) repetir
QTest.keyClick(w, Qt.Key.Key_R); QTest.keyClick(w, Qt.Key.Key_R)
ok(w.repetir == "uno" and "ОДИН" in w.boton_repetir.text(), f"R dos veces → repetir uno ({w.boton_repetir.text()})")
corto = w.lista.index(next(x for x in w.lista if x.endswith("2 dos.m4a")))
w.tocar_fila(corto); QTest.qWait(4200)
ok(nombre() == "2 dos.m4a" and w.player.playbackState() == Est.PlayingState and w.player.position() < 2500,
   f"repetir uno: vuelve a empezar el mismo ({nombre()}, {w.player.position()} ms)")
QTest.keyClick(w, Qt.Key.Key_R)
ok(w.repetir == "no", "R otra vez → no repetir")
w.tocar_fila(len(w.lista) - 1); QTest.qWait(4500)
ok(w.indice == 0 and w.player.playbackState() != Est.PlayingState, f"sin repetir: al terminar queda el primero, parado ({nombre()})")
w.repetir = "todo"
w.tocar_fila(len(w.lista) - 1); QTest.qWait(4500)
ok(w.indice == 0 and w.player.playbackState() == Est.PlayingState, f"repetir todos: del último pasa al primero sonando ({nombre()})")
w.player.stop()

# h) soltar archivos: reemplaza; con Ctrl agrega
def soltar(rutas, mods=Qt.KeyboardModifier.NoModifier):
    datos = QMimeData(); datos.setUrls([QUrl.fromLocalFile(x) for x in rutas])
    ev = QDropEvent(QPointF(20, 20), Qt.DropAction.CopyAction, datos, Qt.MouseButton.LeftButton, mods)
    w.dropEvent(ev)
soltar([f"{M}/sub"]); QTest.qWait(1000)
ok([os.path.basename(x) for x in w.lista] == ["3 tres.aac", "roto.flac"] and nombre() == "3 tres.aac", f"soltar carpeta reemplaza: {[os.path.basename(x) for x in w.lista]}")
soltar([f"{M}/1 uno.mp3"], Qt.KeyboardModifier.ControlModifier); QTest.qWait(200)
ok(len(w.lista) == 3 and w.lista[-1].endswith("1 uno.mp3"), "soltar con Ctrl agrega al final")

# l) error: el roto avisa y salta
w.tocar_fila(1)
marcado_a = None
for paso in range(45):  # mirar cada 200 ms durante 9 s
    QTest.qWait(200)
    # Son bytes al azar: a veces Qt da el error enseguida y a veces lo detecta el vigía («¿dañado?»)
    if marcado_a is None and "ОШИБКА" in w.pantalla.text():
        marcado_a = (paso + 1) * 0.2
    if nombre() == "1 uno.mp3":
        break
ok(marcado_a is not None, f"archivo roto: se marca el error (a los {marcado_a} s)")
ok(nombre() == "1 uno.mp3", f"archivo roto: después pasa al siguiente ({nombre()}, a los {(paso + 1) * 0.2:.1f} s)")

# i) se acuerda de todo
w.player.setPosition(4000); QTest.qWait(400)
w.aleatorio = True; w.repetir = "uno"; w.volumen.setValue(0)
pos_guardada = w.player.position()
w.guardar_ajustes(); w.player.stop()
w2 = r.ReproductorDoll()
w2.show(); w2.restaurar_lista(); QTest.qWait(1200)
ok([os.path.basename(x) for x in w2.lista] == [os.path.basename(x) for x in w.lista], "recuerda la lista")
ok(os.path.basename(w2.player.source().toLocalFile()) == "1 uno.mp3" and w2.player.playbackState() != Est.PlayingState,
   "recuerda el tema (sin reproducir)")
ok(abs(w2.player.position() - pos_guardada) < 600, f"recuerda la posición ({pos_guardada} → {w2.player.position()} ms)")
ok(w2.aleatorio and w2.repetir == "uno" and w2.volumen.value() == 0 and w2._lista_abierta(), "recuerda modos, volumen y lista abierta")

# m) biblioteca
w2.player.stop()
# QTest.qWait no suelta el GIL: el hilo de la biblioteca casi no avanzaría. time.sleep sí.
import time
for _ in range(200):
    if w.indexador is not None and not w.indexador.corriendo and w.canciones:
        break
    time.sleep(0.05)
    app.processEvents()
nombres = sorted(c.nombre for c in w.canciones)
ok(nombres == sorted(["1 uno.mp3", "2 dos.m4a", "10 diez.wma", "3 tres.aac", "roto.flac", "PTT-1.opus"]),
   f"biblioteca: encuentra todo menos lo de carpetas ocultas ({nombres})")
uno = w.por_ruta.get(os.path.normcase(f"{M}/1 uno.mp3"))
ok(uno is not None and uno.titulo == "Título Uno" and uno.artista == "Artista A" and 7000 < uno.duracion < 9000,
   f"biblioteca: etiquetas y duración ({uno})")
ok(any(x.endswith("WhatsApp Voice Notes") for x in w.negra), f"notas de voz de WhatsApp ocultas al empezar ({w.negra})")
w.secciones.setCurrentRow(0); QTest.qWait(100)
arbol = w.arbol_canciones
ok(arbol.topLevelItemCount() == 5, f"ТРЕКИ sin las notas de voz ({arbol.topLevelItemCount()})")
w.buscador.setText("titulo DOS"); QTest.qWait(400)
ok(arbol.topLevelItemCount() == 1 and arbol.topLevelItem(0).text(0) == "Título Dos", "buscar sin tildes ni mayúsculas")
w.buscador.setText("artista"); QTest.qWait(400)
ok(arbol.topLevelItemCount() == 3, f"buscar por artista ({arbol.topLevelItemCount()})")
w.buscador.clear(); QTest.qWait(400)
w.secciones.setCurrentRow(3); QTest.qWait(100)
pila, lista_carpetas, _, arbol_carpeta = w.vistas_grupo[4]
ok(lista_carpetas.count() == 2, f"ПАПКИ: dos carpetas a la vista ({lista_carpetas.count()})")
w.negra.add(os.path.join(M, "sub")); w._refrescar_biblioteca()
ok(lista_carpetas.count() == 1, "ocultar una carpeta la saca")
w.mostrar_carpeta(os.path.join(M, "sub"))
ok(lista_carpetas.count() == 2, "mostrarla de nuevo")
op = r.bib.ancestros(VOZ, w.raices)
ok(op == [VOZ, os.path.dirname(VOZ), os.path.dirname(os.path.dirname(VOZ)), os.path.join(O, "WhatsApp")],
   f"niveles para ocultar, sin llegar a la raíz ({[os.path.relpath(x, O) for x in op]})")
w._abrir_grupo(4, "carpeta:" + os.path.join(M, "sub"))
ok(pila.currentIndex() == 1 and arbol_carpeta.topLevelItemCount() == 2, "abrir una carpeta muestra sus canciones")
w._grupo_abierto_hacer(4, "cargar"); QTest.qWait(800)
ok([os.path.basename(x) for x in w.lista] == ["3 tres.aac", "roto.flac"], f"▶ TODO carga la carpeta ({[os.path.basename(x) for x in w.lista]})")
w._cerrar_grupo(4)
ok(pila.currentIndex() == 0, "‹ vuelve a la lista de carpetas")
w.secciones.setCurrentRow(1); QTest.qWait(100)
ok(w.vistas_grupo[2][1].count() == 2, f"АЛЬБОМЫ: sin etiqueta, una por carpeta ({w.vistas_grupo[2][1].count()})")
w.secciones.setCurrentRow(2); QTest.qWait(100)
ok(w.vistas_grupo[3][1].count() == 4, f"АРТИСТЫ: A, B, C y sin artista ({w.vistas_grupo[3][1].count()})")
w.secciones.setCurrentRow(0); QTest.qWait(100)
dos = next(arbol.topLevelItem(i) for i in range(arbol.topLevelItemCount()) if arbol.topLevelItem(i).text(0) == "Título Dos")
w._tocar_de_arbol(arbol, dos); QTest.qWait(1000)
ok(nombre() == "2 dos.m4a" and len(w.lista) == 5, f"doble clic en ТРЕКИ suena la lista desde ahí ({nombre()}, {len(w.lista)})")
dos = next(arbol.topLevelItem(i) for i in range(arbol.topLevelItemCount()) if arbol.topLevelItem(i).text(0) == "Título Dos")
ok(dos.foreground(0).color().name() == r.ROJO, "la canción que suena, en rojo en la biblioteca")
w.reproducir_despues([f"{M}/1 uno.mp3"])
ok(len(w.lista) == 6 and w.lista[w.indice + 1].endswith("1 uno.mp3"), "reproducir después: queda a continuación")
w.siguiente(aviso=False); QTest.qWait(800)
ok(nombre() == "1 uno.mp3", f"…y es lo que suena después ({nombre()})")
w.aleatorio = True; w._rehacer_orden()
w.reproducir_despues([f"{M}/sub/3 tres.aac"]); w._avanzar(1)
ok(w.lista[w.indice].endswith("3 tres.aac"), "reproducir después también con aleatorio")
w.aleatorio = False; w.player.stop()
cache = r.bib.cargar_cache(w._archivo_cache())
ok(len(cache) == 6, f"caché de etiquetas guardada ({len(cache)})")
w3 = r.ReproductorDoll()
ok(len(w3.canciones) == 6, "la segunda vez la biblioteca aparece enseguida (de la caché)")
w3.player.stop()

# Interfaz en .ui (Qt Designer): si falta un widget, el error dice cuál y en qué archivo; y ningún
# botón toma el foco (si no, Espacio apretaría el último botón tocado en vez de pausar)
try:
    r.hijo(w3.ui, "noExiste")
    ok(False, "un widget que falta en el .ui da error")
except r.ErrorInterfaz as e:
    ok("noExiste" in str(e) and "ventana.ui" in str(e), f"un widget que falta en el .ui da un error claro ({e})")
from PySide6.QtWidgets import QPushButton
con_foco = [b.objectName() for b in w3.ui.findChildren(QPushButton) if b.focusPolicy() != Qt.FocusPolicy.NoFocus]
ok(not con_foco, f"ningún botón de ventana.ui toma el foco ({con_foco})")

# Como Elisa: paneles con divisores; los tamaños se guardan y vuelven, y la cola tiene su resumen
w3.show(); QTest.qWaitForWindowExposed(w3); w3._mostrar_lista(True); QTest.qWait(50)
w3.panel.setSizes([130, 400, 260]); QTest.qWait(50)
tam = w3.panel.sizes()
w3.guardar_ajustes(); w4 = r.ReproductorDoll(); w4.resize(w3.size()); w4.show(); QTest.qWaitForWindowExposed(w4); QTest.qWait(50)
ok(w4.panel.sizes() == tam, f"recuerda el tamaño de los paneles ({w4.panel.sizes()} = {tam})")
w4.player.stop(); w4.close()
w3.cargar_rutas([f"{M}/1 uno.mp3", f"{M}/2 dos.m4a"], reproducir=False); QTest.qWait(100)
ok(w3.resumen_cola.text().startswith("2 canciones"), f"resumen de la cola ({w3.resumen_cola.text()!r})")
w3.secciones.setCurrentRow(2); QTest.qWait(50)
ok(w3.vistas.currentIndex() == 2 and w3.titulo_seccion.text() == "АРТИСТЫ", "elegir una sección cambia la vista y el título")
w3.secciones.setCurrentRow(0)
# Cerrar con los paneles ocultos no les guarda tamaño 0: al volver a abrir y mostrarlos, vuelven como estaban
alto_divisor = w3.divisor_principal.sizes()[1]
w3._mostrar_lista(False); w3.guardar_ajustes(); w3._mostrar_lista(True)
w5 = r.ReproductorDoll(); w5.resize(w3.size()); w5.show(); QTest.qWaitForWindowExposed(w5); w5._mostrar_lista(True); QTest.qWait(50)
ok(w5.divisor_principal.sizes()[1] >= alto_divisor - 2,
   f"cerrar con los paneles ocultos no los achica ({w5.divisor_principal.sizes()[1]} ≥ {alto_divisor})")
w5.player.stop(); w5.close()

# Introducción de Doll: pendiente la primera vez, tapa los atajos, se puede ir y volver, y se recuerda
ok(w3.intro_pendiente(), "la introducción está pendiente la primera vez")
w3._ajustes().setValue("intro_vista", True)   # así quedaba en la 1.5.0
ok(w3.intro_pendiente(), "quien la vio en la 1.5.0 la vuelve a ver una vez (cambió la ventana)")
w3.show(); QTest.qWaitForWindowExposed(w3)
w3._mostrar_lista(True); w3.mostrar_intro(); QTest.qWait(50)
intro = w3.intro
ok(intro is not None and len(intro.pasos) == len(r.PASOS_INTRO), f"la introducción tiene todos los pasos ({len(intro.pasos)})")
volumen_antes = w3.volumen.value()
QTest.keyClick(intro, Qt.Key.Key_Space); QTest.keyClick(intro, Qt.Key.Key_Up); QTest.qWait(50)
ok(w3.player.playbackState() != Est.PlayingState and w3.volumen.value() == volumen_antes,
   "con la introducción abierta, Espacio y ↑ no tocan el reproductor")
QTest.keyClick(intro, Qt.Key.Key_Return); QTest.qWait(30)
QTest.keyClick(intro, Qt.Key.Key_Space); QTest.qWait(30)   # termina de escribir el paso 2
zona = intro.zona()
abrir = r.QRect(w3.boton_abrir.mapTo(w3, r.QPoint(0, 0)), w3.boton_abrir.size())
ok(intro.paso == 1 and zona is not None and zona.contains(abrir) and intro.texto.text() == r.PASOS_INTRO[1][1],
   "el paso 2 ilumina [+] ТРЕКИ con su texto entero")
ok(not intro.tarjeta.geometry().intersects(zona), "la tarjeta no tapa lo que explica")
QTest.keyClick(intro, Qt.Key.Key_Left); QTest.qWait(30)
ok(intro.paso == 0, "← vuelve al paso anterior")
QTest.keyClick(intro, Qt.Key.Key_Escape); QTest.qWait(50)
ok(w3.intro is None and not w3.intro_pendiente(), "Esc la cierra y no vuelve a salir sola")
w3._mostrar_lista(False); w3.mostrar_intro(); QTest.qWait(30)
ok(len(w3.intro.pasos) == len(r.PASOS_INTRO) - 2, "con el panel cerrado se saltan los pasos de la biblioteca y la cola")
w3.intro.terminar(); w3.hide()

# captura con la lista abierta y sonando (en silencio)
if CAPTURA:
    w2.volumen.setValue(0); w2.player.play(); QTest.qWait(1500)
    w2.grab().save(CAPTURA)
w2.player.stop(); w.player.stop()
print("\n".join(resultados))
bien = sum(x.startswith("OK") for x in resultados)
print(f"\n{bien}/{len(resultados)} bien")
shutil.rmtree(D, ignore_errors=True)
sys.exit(0 if bien == len(resultados) else 1)
