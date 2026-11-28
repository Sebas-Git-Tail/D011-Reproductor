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

# g) lista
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
    if marcado_a is None and "ОШИБКА" in w.pantalla.text() and "dañado" in w.pantalla.text():
        marcado_a = (paso + 1) * 0.2
    if nombre() == "1 uno.mp3":
        break
ok(marcado_a is not None, f"archivo roto: el vigía lo marca (a los {marcado_a} s)")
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
