# Novedades

## 2.0.0 (PC) y 1.8.0 (Android) (18/12/2026) — Borrar del disco, la PC en C++ y versión para Linux

Las dos:

- «Borrar del disco…» en el menú de una canción (de la biblioteca o de la cola), pedido por D011.
  Pregunta antes y la saca también de la cola; si era la que sonaba, sigue la siguiente.
  - PC: va a la papelera (se puede recuperar). También en el clic derecho de varias elegidas.
  - Android: lo confirma Android con su propio cuadro (desde Android 11; antes, uno de D011). También
    en la barra de selección de la biblioteca (mantener apretado). En Android no hay papelera.

PC (Windows y Linux):

- Reescrito en C++ con Qt 6: un solo programa, sin Python. Se ve y se maneja igual que la 1.6.0
  (la misma ventana, los mismos .ui de `interfaz/` y la misma configuración: la lista, la biblioteca y
  las carpetas ocultas siguen ahí al actualizar).
- **Versión para Linux**: paquete de Arch (`packaging/PKGBUILD`), con acceso en el menú y «Abrir con».
- Windows: instalador y portable nuevos. La 1.x instalada se actualiza encima (se borra lo viejo de
  PyInstaller). Ojo: como `D011.exe` ya no es el Python firmado, el «Control de aplicaciones
  inteligente» de Windows 11 también frena la portable.

## 1.7.0 (03/12/2026) — Doll en la cabecera (Android)

- Android: el dibujo de Doll (de dummblyx) aparece arriba a la izquierda, junto a
  «[ СИСТЕМА: D011.Mp3 ]», en un cuadrado con el borde rojo del visor. Tocarlo abre los créditos.
- Windows no cambia (sigue en la 1.6.0).

## 1.6.0 (01/12/2026) — ventana como Elisa (Windows) e interfaz como Phocid (Android)

Android:

- Se maneja como Phocid, pero con la estética de siempre: negro y rojo holográfico, letra de
  terminal (ahora incluida en la app, así se ve igual en todos los celulares), Doll de fondo,
  «[ СИСТЕМА: D011.Mp3 ]» arriba, las pestañas y los botones en ruso (ТРЕКИ, АЛЬБОМЫ, ИГРАТЬ,
  ПРЕД, СЛЕД, СЛУЧ, ↻ ВЫКЛ/ВСЕ/ОДИН…), el visor con «Статус:» y las barras que se mueven con la
  música. En Preferencias se puede cambiar a los colores de Material You o de la carátula.
- La pantalla es como la de Phocid: buscador arriba, «Reproducir todo», ⋮ y pestañas que se
  deslizan (Pistas, Álbumes, Artistas, Artistas del álbum, Géneros, Listas de reproducción y
  Carpetas), con la carátula de cada canción y un ⋮ en cada fila.
- Pantallas de álbum (carátula grande y números de pista), artista (sus álbumes en tarjetas),
  género, lista y carpeta (con subcarpetas), con «Buscar en lista».
- Mantener apretado elige varias: barra flotante para elegir todo, invertir, reproducir,
  reproducir siguiente, a la fila, a una lista o compartir.
- Listas de reproducción, con Favoritos (♡ en el reproductor): crear, renombrar, editar
  (arrastrando ≡), ordenar, eliminar, exportar e importar .m3u8 y crear un acceso directo.
- Abajo, lo que suena; tocarlo o deslizarlo hacia arriba abre el reproductor: carátula grande,
  panel con el color de la carátula, ♡, y debajo «A continuación» (se ordena arrastrando ≡).
  En su ⋮: limpiar la fila, guardarla como lista, temporizador de sueño, velocidad y tono.
- Letra de las canciones que la traen en las etiquetas (sincronizada o de corrido).
- «Ver configuración»: orden y cuadrícula de cada lista. Detalles de cada canción.
- Preferencias como las de Phocid: color (D011, Material You, uno elegido o el de la carátula que
  suena), Doll de fondo, letra de terminal, forma de las carátulas, escala, pestañas,
  botones de la notificación, reproducir al conectar auriculares, ecualizador del sistema y más.
- Ya no hay volumen propio (se usa el del celular); СТОП está en el ⋮ del reproductor («Detener»).
- La introducción de Doll explica la pantalla nueva y vuelve a salir una vez al actualizar.

Windows:


- Windows: la ventana se reparte como la de Elisa (el reproductor de KDE). Arriba queda el
  reproductor de siempre y abajo tres paneles: las secciones (01 ТРЕКИ, 02 АЛЬБОМЫ, 03 АРТИСТЫ,
  04 ПАПКИ) a la izquierda, la biblioteca en el medio y la cola (ОЧЕРЕДЬ) a la derecha.
- Las líneas entre las partes se arrastran para cambiarles el tamaño, y la próxima vez quedan
  como se dejaron. ≡ СПИСОК sigue ocultando los paneles para dejar solo el reproductor.
- La cola está siempre a la vista, con un ⋮ («Ir a la que suena», vaciar, agregar) y abajo
  cuántas canciones son y cuánto duran. El buscador ahora busca solo en la biblioteca.
- La introducción de Doll explica los paneles nuevos y los divisores; como la ventana cambió,
  vuelve a salir una vez al actualizar.
- Android: interfaz nueva, como la de Phocid (ver abajo).
- [Sebastián] La interfaz de PC está en `interfaz/*.ui` (Qt Designer) y `interfaz/estilo.qss`;
  ver `interfaz/LEEME.md`.

## 1.5.0 (01/12/2026) — introducción de Doll

- La primera vez que se abre (también al actualizar), Doll explica los botones uno por uno, en
  Android y en Windows: oscurece la pantalla, deja a la vista el control del que habla, con
  borde rojo, y al lado aparece su cuadro con la traducción del ruso y qué hace cada uno
  (ТРЕКИ, ИГРАТЬ, ПАУЗА, СТОП, ПРЕД/СЛЕД, la barra de tiempo, СПИСОК, СЛУЧ, repetir, volumen,
  las pestañas de la biblioteca y ⋮).
- Botones «‹ ATRÁS», «SIGUIENTE ›» y «SALTAR»; tocar en cualquier lado también sigue. En
  Windows, además, Enter/Espacio/→ siguen, ← vuelve y Esc la cierra. En Android, «atrás» la
  cierra.
- Se puede volver a ver cuando se quiera desde ⋮ → «Ver la introducción».

## 1.4.0 (30/11/2026) — fondo de Doll

- Imagen de Doll de fondo en toda la ventana, en Android y en Windows. Va apagada y detrás de los
  paneles, así que no tapa los textos ni las carátulas de las canciones.
- Android: en pantallas angostas el texto de los botones se achica solo para entrar entero (antes
  «ИГРАТЬ» se cortaba). En las pantallas normales queda igual que antes.
- «Acerca de» nuevo con los créditos: logo de Glitch Productions, imagen de interfaz de dummblyx e
  ícono de destructorrobo (no tenemos nada que ver con Glitch Productions).
- Windows: botón ⋮ arriba a la derecha con «Acerca de D011».

## 1.3.0 (28/11/2026) — biblioteca

- Biblioteca con pestañas, en Android y en Windows: ОЧЕРЕДЬ (la cola de siempre), ТРЕКИ (todas
  las canciones), АЛЬБОМЫ, АРТИСТЫ y ПАПКИ (cada carpeta donde haya música).
- Encuentra la música sola: en Android, toda la que tiene el celular (pide el permiso de «Música
  y audio»); en Windows, la de la carpeta del usuario y la de los otros discos y pendrives. Se
  puede sumar otra carpeta desde ⋮ → «Buscar música también en…».
- Buscador arriba de las pestañas: busca por título, artista, álbum, archivo o carpeta, sin
  importar tildes ni mayúsculas (en Windows, Ctrl+F; Esc lo borra).
- Carpetas ocultas (lista negra): mantener apretada una canción o carpeta (clic derecho en
  Windows) → «Ocultar carpeta…» y elegir qué nivel ocultar, con sus subcarpetas. Las notas de voz
  de WhatsApp arrancan ocultas. Se vuelven a mostrar desde «Carpetas ocultas…».
- Tocar una canción (doble clic en Windows) reproduce la lista que se ve desde ahí. En álbumes,
  artistas y carpetas: «▶ TODO» y «+ COLA».
- «Reproducir después»: pone canciones justo detrás de la que suena (también con aleatorio).
- Android: botón ⤢ para agrandar el panel (el visor queda en una línea).
- Windows: «Abrir la carpeta» en el menú de cada canción y carpeta; la biblioteca se guarda y la
  próxima vez aparece enseguida mientras se vuelve a buscar.
- El panel arranca abierto.

## 1.2.0 (28/11/2026) — versión para Android

- D011 para Android, hecho en Kotlin: el mismo visor, los mismos botones en ruso, la carátula, las
  barras que se mueven con la música, la lista, aleatorio y repetir.
- Abre canciones sueltas o carpetas enteras (con subcarpetas) con el selector de Android, sin pedir
  permiso de almacenamiento. También «Abrir con D011» y «Compartir» desde otras apps.
- Sigue sonando con la pantalla apagada o la app cerrada, con controles en la notificación, en la
  pantalla bloqueada y en los auriculares (lo que en la PC son las teclas multimedia). Pausa sola al
  desenchufar los auriculares o cuando entra una llamada.
- Lista: tocar un tema lo reproduce, mantenerlo apretado elige varios para quitarlos y arrastrar
  desde «≡» los reordena.
- Recuerda la lista, el tema, el punto donde iba, el volumen y los modos.
- Se actualiza sola: al abrir se fija si hay una versión nueva en el servidor y ofrece instalarla
  (también en ⋮ → «Buscar actualizaciones»).
- En Android no se pueden reproducir archivos .wma (Android no los trae).
- La versión de PC sigue en la 1.1.0 (no cambió).

## 1.1.0 (28/11/2026)

- Barra de progreso: un clic salta a ese punto, y se puede arrastrar.
- Visualizador: barras rojas que se mueven con la música, abajo del texto del visor.
- Lista de temas (≡ СПИСОК): doble clic para elegir, arrastrar para reordenar, clic derecho
  para quitar, vaciar o agregar.
- Aleatorio (⤨ СЛУЧ) y repetir (↻: no, todos, uno).
- Arrastrar canciones o carpetas a la ventana. El botón [+] también abre carpetas enteras.
- Título y artista de las etiquetas, en el visor y en la lista.
- Recuerda la lista, el tema, el punto donde iba, el volumen, los modos y el tamaño de la ventana.
- Teclas: Espacio, flechas, L, S, R, Ctrl+O, Supr y las teclas multimedia (en Windows, también
  con la ventana minimizada).
- Formatos nuevos: m4a, aac y wma.
- «Anterior» vuelve al principio del tema si ya pasaron 3 segundos.
- Los archivos dañados que quedaban «sonando» en 00:00 ahora se detectan y se saltean.
- En Windows, los símbolos de stop y de advertencia ya no salen como emoji de color.
- Al abrir la lista, la ventana no se sale de la pantalla.

## 1.0.0 (28/11/2026)

- Primera versión en PySide6 (antes tkinter + VLC): pasa solo al tema siguiente, carátula de cada
  canción, aviso y salto de archivos rotos, imágenes en rutas fijas del sistema.
- Instalador para Windows y versión portable que pasa el «Control de aplicaciones inteligente».
