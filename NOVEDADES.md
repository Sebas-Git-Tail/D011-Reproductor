# Novedades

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
