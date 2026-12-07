# D011 Reproductor

Reproductor de música con la estética de Doll (*Murder Drones*): negro, rojo holográfico, textos en ruso y letra de
terminal. Lo pidió un amigo de Sebastián. Hay dos versiones independientes, con versiones propias:
- **Android:** Kotlin + Jetpack Compose + Media3/ExoPlayer, en `android/`. Se maneja como Phocid, con la estética de Doll.
- **PC (Windows y Linux):** Python + PySide6, en `reproductor.py` y `biblioteca.py`, con las pantallas en
  `interfaz/*.ui` (Qt Designer) y el estilo en `interfaz/estilo.qss`. La ventana es como la de Elisa.

## Compilar y probar
Android (pruebas JVM + APK firmado en `Salida/`). Al terminar, que no quede Gradle abierto:
```bash
cd android && ./Compilar-para-Android.sh
```
PC (sin ventana visible y en silencio; necesita ffmpeg, Pillow y mutagen):
```bash
python3 pruebas/prueba_reproductor.py
```
Antes de dar algo por terminado tienen que pasar las pruebas de la versión que tocaste.

## Reglas
- **La estética es lo central:** negro, rojo holográfico, botones y pestañas en ruso, «[ СИСТЕМА: D011.Mp3 ]» y Doll de
  fondo. Lo nuevo sigue ese estilo. Las imágenes de Doll son de sus autores (créditos en la app y en `README.md`).
- Versiones separadas: Android en `versionName`/`versionCode` (`mayor*10000+menor*100+parche`) de
  `android/app/build.gradle.kts`, y PC en `VERSION` de `reproductor.py`. `NOVEDADES.md` dice qué versión cambió.
- Android firma con la clave de Android-Manager (`~/.android/android-manager.keystore`): tiene que ser la misma de
  siempre, o no se instala encima.
- Windows: no meter binarios sin firmar (por Smart App Control). Por eso el visualizador es Python puro, sin numpy.
  La versión portable se arma con `windows/portable/armar-portable.ps1` en la VM.
- PySide6-Essentials no trae QtMultimedia: hace falta `PySide6-Addons`.

## Versiones y publicación
- `NOVEDADES.md`: una sección por versión, con la fecha y para qué plataforma es.
- Commits en español, con la versión adelante (`D011 1.7.0 (Android): …`).
- Desde la PC: commit y `git push` a `origin` (el servidor). El APK se deja en `/D011/` del servidor, desde donde la
  app se actualiza sola. Los releases de GitHub (repo público) se hacen desde el servidor. Todo, solo con el OK de
  Sebastián.
