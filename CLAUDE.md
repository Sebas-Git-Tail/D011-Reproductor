# D011 Reproductor

Reproductor de música con la estética de Doll (*Murder Drones*): negro, rojo holográfico, textos en ruso y letra de
terminal. Lo pidió un amigo de Sebastián. Hay dos versiones independientes, con versiones propias:
- **Android:** Kotlin + Jetpack Compose + Media3/ExoPlayer, en `android/`. Se maneja como Phocid, con la estética de Doll.
- **PC (Windows y Linux):** C++17 + Qt 6 (Widgets, Multimedia, UiTools) + TagLib, en `pc/`, con las
  pantallas en `interfaz/*.ui` (Qt Designer, se cargan al abrir) y el estilo en `interfaz/estilo.qss`. La
  ventana es como la de Elisa. Hasta la 1.6.0 era Python + PySide6 (está en el historial de git).

## Compilar y probar
Android (pruebas JVM + APK firmado en `Salida/`). Al terminar, que no quede Gradle abierto:
```bash
cd android && ./Compilar-para-Android.sh
```
PC (compila y corre `pruebas/prueba_reproductor.cpp` sin ventana visible y en silencio; necesita ffmpeg):
```bash
cmake -S . -B build -G Ninja && cmake --build build && ctest --test-dir build --output-on-failure
```
Linux: `cd packaging && makepkg -f` arma el paquete. Windows: `windows/Compilar-en-Windows.bat` en la VM
`claude-win`, con `C:\Qt\aqt\6.10.0\mingw_64` (el Qt de siempre de la VM no trae Qt Multimedia; ese se
bajó con aqtinstall). La imagen de la VM no tiene `tar.exe` ni internet asegurado: pasarle
`taglib-2.3.2.tar.gz` en `windows/` (lo toma el CMakeLists, con su SHA256).
Antes de dar algo por terminado tienen que pasar las pruebas de la versión que tocaste.

## Reglas
- **La estética es lo central:** negro, rojo holográfico, botones y pestañas en ruso, «[ СИСТЕМА: D011.Mp3 ]» y Doll de
  fondo. Lo nuevo sigue ese estilo. Las imágenes de Doll son de sus autores (créditos en la app y en `README.md`).
- Versiones separadas: Android en `versionName`/`versionCode` (`mayor*10000+menor*100+parche`) de
  `android/app/build.gradle.kts`, y PC en `project(D011 VERSION …)` de `CMakeLists.txt`. `NOVEDADES.md` dice qué
  versión cambió.
- Android firma con la clave de Android-Manager (`~/.android/android-manager.keystore`): tiene que ser la misma de
  siempre, o no se instala encima.
- Windows: desde la 2.0.0 `D011.exe` va sin firmar (Sebastián aceptó que el «Control de aplicaciones
  inteligente» lo frene). TagLib se compila estática adentro del exe.
- La configuración (`QSettings("D011","D011")`, mismas claves) y `biblioteca.json` son los de la versión en
  Python: no cambiarles el formato, así quien actualiza no pierde nada.

## Versiones y publicación
- `NOVEDADES.md`: una sección por versión, con la fecha y para qué plataforma es.
- Commits en español, con la versión adelante (`D011 1.7.0 (Android): …`).
- Desde la PC: commit y `git push` a `origin` (el servidor). El APK se deja en `/D011/` del servidor, desde donde la
  app se actualiza sola. Los releases de GitHub (repo público) se hacen desde el servidor. Todo, solo con el OK de
  Sebastián.
