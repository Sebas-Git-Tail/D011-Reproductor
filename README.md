# D011 Reproductor

Reproductor de música con estética de Doll (*Murder Drones*): negro, rojo holográfico,
textos en ruso y letra de terminal. Para PC (Windows y Linux) está hecho en C++ con Qt 6; para
Android, en Kotlin (ver «Android»).

## Qué hace

- En la PC, ventana como la de Elisa (KDE): el reproductor arriba y abajo tres paneles (secciones,
  biblioteca y cola) con divisores para cambiarles el tamaño, que se recuerda. En Android, se
  maneja como Phocid (pestañas, listas de reproducción, letra, temporizador, velocidad) con la
  misma estética de Doll.
- Biblioteca (canciones, álbumes, artistas y carpetas) con buscador. Encuentra
  sola la música de la carpeta del usuario y de los otros discos (en Android, la del celular), y
  deja ocultar carpetas (por ejemplo, las notas de voz de WhatsApp, que arrancan ocultas).
- Reproduce mp3, flac, ogg, opus, wav, m4a, aac y wma. No necesita VLC.
- Muestra título, artista y carátula de cada canción (si el archivo los trae).
- Barra de progreso para adelantar o volver, y barras que se mueven con la música.
- Lista de temas: doble clic para elegir, arrastrar para reordenar, clic derecho para quitar.
- «Borrar del disco…» (clic derecho en una canción): pregunta antes y la manda a la papelera.
- Aleatorio y repetir (no / todos / uno).
- Arrastrar canciones o carpetas a la ventana (con Ctrl, o soltándolas sobre la lista, se agregan).
- Recuerda la lista, el tema, el punto donde iba, el volumen y los modos.
- Si un archivo está dañado, lo avisa y pasa al siguiente.
- La primera vez, Doll explica qué hace cada botón (están en ruso); se vuelve a ver desde ⋮ →
  «Ver la introducción».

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
| Ctrl+F | buscar en la biblioteca |
| Esc | borrar la búsqueda / volver de un álbum, artista o carpeta |

Las teclas multimedia del teclado también andan. En Windows, aunque la ventana esté minimizada.

## Cambiar la interfaz

La ventana de PC está hecha con archivos `.ui` de Qt Designer y un `estilo.qss`, en la carpeta
[`interfaz`](interfaz/LEEME.md): se pueden mover botones, cambiar textos, tamaños y colores sin
programar. Ahí está cómo abrirlos y qué nombres no hay que tocar.

## Compilarlo (PC)

El código está en `pc/` (C++17, Qt 6.8 o más nuevo, TagLib para las etiquetas y carátulas).
En Arch Linux: `pacman -S cmake ninja qt6-base qt6-multimedia qt6-multimedia-ffmpeg qt6-tools taglib`.

```
cmake -S . -B build -G Ninja
cmake --build build
build/d011 [canciones o carpetas]
```

Para instalarlo como paquete: `cd packaging && makepkg -si`.

La biblioteca está en `pc/biblioteca.cpp`. Guarda lo que encontró en `biblioteca.json` (carpeta de
datos de la app). `D011_BIBLIOTECA=carpeta[:otra]` cambia dónde busca.

## Imágenes

`portada.*` (carátula cuando la canción no trae una), `icono.*` (ícono de la ventana) y `fondo.*` (imagen
de fondo, que se dibuja apagada detrás de todo), en `.png`, `.jpg` o `.webp`. Se buscan en este orden:

- Windows: `C:\Program Files\D011\imagenes\`
- Linux: `/usr/share/d011/imagenes/` o `/usr/local/share/d011/imagenes/`
- La carpeta `imagenes/` al lado del programa
- Las que vienen adentro del programa

Este es un proyecto creado únicamente por diversión; el personaje y las imágenes son propiedad de sus
respectivos artistas: logo, **Glitch Productions**; imagen de interfaz, **dummblyx**; ícono, un pin de
**destructorrobo**. No tenemos nada que ver con Glitch Productions.

## Windows

`windows/Compilar-en-Windows.bat` (en una máquina con Windows, Qt 6 para MinGW con Qt Multimedia,
CMake, Ninja e Inno Setup) compila y arma las dos formas de distribuirlo:

- **Instalador** (`D011-Setup-<versión>.exe`): instala en `C:\Program Files\D011`.
- **Portable** (`D011-portable-<versión>.zip`): se descomprime y se abre `D011.exe`.

Windows 11 con el «Control de aplicaciones inteligente» activado los bloquea, porque no están firmados.
La versión sale del `project(D011 VERSION …)` de `CMakeLists.txt`.

## Android

Versión en Kotlin (Jetpack Compose + Media3/ExoPlayer) en `android/`. Hace lo mismo que la de PC
(salvo .wma), sigue sonando en segundo plano con controles en la notificación y los auriculares, y
se actualiza sola desde el servidor de la casa (carpeta `/D011/`, archivo `D011-<versión>.apk`).

```
cd android
./Compilar-para-Android.sh      # pruebas + APK firmado en ../Salida/D011-<versión>.apk
```

Necesita el SDK de Android (`ANDROID_HOME`, por defecto `~/Android/Sdk`) y Java 17. La versión sale
de `versionName` en `android/app/build.gradle.kts`. Android 8 o más nuevo.

## Pruebas

```
cmake --build build && ctest --test-dir build --output-on-failure
```

Sin ventana visible y en silencio: genera tonos de prueba en una carpeta temporal y revisa la lista,
las teclas, la barra, los modos, las etiquetas, las carátulas, el visualizador, los archivos dañados,
la biblioteca, «Borrar del disco» y que se acuerde de todo al volver a abrir. Necesita `ffmpeg`.
Con `build/prueba_reproductor --captura ventana.png` guarda cómo se ve la ventana al final.
