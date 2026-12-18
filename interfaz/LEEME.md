# Interfaz de D011 (versión de PC)

La ventana, el panel de la biblioteca, los diálogos y el cuadro de la introducción de Doll están
en estos archivos `.ui`, que se editan con **Qt Designer** (arrastrando cosas, sin programar):

| Archivo | Qué es |
|---|---|
| `ventana.ui` | la ventana entera, como Elisa: arriba el reproductor (visor, barra de tiempo, botones, volumen) y abajo tres paneles, secciones \| biblioteca \| cola, separados por divisores que se arrastran |
| `intro.ui` | el cuadro de Doll de la introducción (su ancho es el que usa en la ventana) |
| `ocultar.ui` | el diálogo «Ocultar carpeta» (los botones de opción los agrega el programa en `opciones`) |
| `ocultas.ui` | el diálogo «Carpetas ocultas» |
| `estilo.qss` | colores, letras y bordes de todo (como CSS) |

D011 los carga al abrir: si cambiás un `.ui` y volvés a abrir el reproductor, ya se ve (no hace falta compilar).

## Abrirlos

- **Linux (Arch):** `pacman -S qt6-tools` y, desde la carpeta del proyecto:
  `designer6 -stylesheet interfaz/estilo.qss interfaz/ventana.ui`
- **Windows:** el Designer que viene con Qt (`designer.exe`, en la carpeta `bin` de Qt):
  `designer -stylesheet interfaz\estilo.qss interfaz\ventana.ui`

Con `-stylesheet` Designer muestra los colores de Doll (también en sus propios menús). Sin eso
se ve gris, pero se edita igual.

## Qué se puede cambiar

Textos, ayudas (toolTip), tamaños, márgenes, el orden y la ubicación de las cosas, agregar
etiquetas o espacios, y los colores en `estilo.qss`.

## Qué no hay que tocar

- **Los nombres (objectName)** de los widgets que usa el programa, ni borrarlos. Si falta uno, al
  abrir sale un error que dice cuál y en qué archivo. Son:
  - `ventana.ui`: `menuGeneral`, `pantalla`, `visualizador`, `portada`, `barraTiempo`,
    `botonAnterior`, `botonReproducir`, `botonPausa`, `botonStop`, `botonSiguiente`, `botonAbrir`,
    `botonLista`, `botonAleatorio`, `botonRepetir`, `etiquetaVolumen`, `volumen`, `valorVolumen`,
    `divisorPrincipal`, `panel`, `panelSecciones`, `secciones`, `panelBiblioteca`, `tituloSeccion`,
    `buscador`, `botonMenuBiblioteca`, `vistas`, `estadoBiblioteca`, `panelCola`, `botonMenuCola`,
    `lista`, `resumenCola`, `arbolCanciones` y, por cada una de `Albumes`, `Artistas` y `Carpetas`:
    `pila…`, `lista…`, `volver…`, `titulo…`, `todo…`, `cola…`, `arbol…` (por ejemplo `pilaAlbumes`).
  - `intro.ui`: `introAvatar`, `introPaso`, `introTexto`, `introSaltar`, `introAtras`, `introSiguiente`.
  - `ocultar.ui`: `opciones`, `botonOcultar`, `botonCancelar`.
  - `ocultas.ui`: `listaOcultas`, `botonMostrar`, `botonCerrar`.
- **Las cuatro secciones y sus páginas, en el mismo orden**: los elementos de `secciones` (se les
  puede cambiar el texto) y las páginas de `vistas` van en el orden canciones, álbumes, artistas,
  carpetas. El título del panel del medio es el texto de la sección sin lo que va antes del
  primer espacio («01 ТРЕКИ» → «ТРЕКИ»).
- **Lo que está dentro de los divisores** (`divisorPrincipal`: el reproductor y `panel`; `panel`:
  los tres paneles): se pueden reordenar, pero no sacar de ahí. Los tamaños que deja cada uno se
  guardan al cerrar.
- **`focusPolicy` de los botones en `NoFocus`**: si un botón toma el foco, Espacio lo aprieta en
  vez de pausar. Las pruebas lo controlan.
- `barraTiempo` y `visualizador` son widgets propios del programa («promovidos» a `BarraTiempo` y
  `Visualizador`): en Designer se ven como un control común, pero se pueden mover.

Varios widgets con el mismo aspecto tienen la propiedad dinámica **`clase`** (`chico`,
`cabeceraVisor`, `cabeceraPanel`, `grupos`), que es la que usa `estilo.qss`; a un botón nuevo se le puede poner
`clase = chico` para que quede igual a los demás.

Después de cambiar algo, conviene correr las pruebas: `cmake --build build && ctest --test-dir build`.
