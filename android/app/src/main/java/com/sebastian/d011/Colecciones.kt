package com.sebastian.d011

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ManageSearch
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

// ----------------------------------------------------------------- arrastrar para ordenar

/** Lo que se está arrastrando desde la manija (≡) y cuánto se movió. */
class Arrastre {
    var clave by mutableStateOf<Any?>(null)
    var dy by mutableFloatStateOf(0f)
}

/** La manija ≡: al arrastrarla, la fila se mueve y cambia de lugar al pasar la mitad de la vecina. */
fun Modifier.manija(a: Arrastre, clave: Any, alto: Float, indice: () -> Int, total: () -> Int, mover: (Int, Int) -> Unit) =
    pointerInput(clave) {
        detectDragGestures(
            onDragStart = { a.clave = clave; a.dy = 0f },
            onDragEnd = { a.clave = null; a.dy = 0f },
            onDragCancel = { a.clave = null; a.dy = 0f },
        ) { cambio, d ->
            cambio.consume()
            a.dy += d.y
            val i = indice()
            if (i < 0) return@detectDragGestures
            if (a.dy > alto / 2 && i < total() - 1) {
                mover(i, i + 1)
                a.dy -= alto
            } else if (a.dy < -alto / 2 && i > 0) {
                mover(i, i - 1)
                a.dy += alto
            }
        }
    }

fun Modifier.arrastrada(a: Arrastre, clave: Any) =
    if (a.clave == clave) zIndex(1f).graphicsLayer { translationY = a.dy } else this

// ------------------------------------------------------------------ esqueleto común

/** Lo de «Buscar en lista»: el texto, qué filas coinciden y en cuál está parado. */
private class BusquedaEnLista {
    var activa by mutableStateOf(false)
    var texto by mutableStateOf("")
    var actual by mutableIntStateOf(0)
}

/**
 * Lo que comparten las pantallas de álbum, artista, género, lista y carpeta: la barra de arriba
 * (o la de la selección), «Buscar en lista», la lista y la barra flotante.
 */
@Composable
private fun Esqueleto(
    app: EstadoApp,
    est: EstadoVista,
    titulo: String,
    elementos: List<Elemento>,
    lugarVista: Dialogo.VerVista?,
    cuadricula: Int = 0,
    cabecera: (@Composable () -> Unit)? = null,
    menuExtra: ConstructorMenu.() -> Unit = {},
    onTocar: (Int) -> Unit,
    menuFila: (Int) -> List<OpcionMenu>,
    quitar: ((List<Int>) -> Unit)? = null,
) {
    val seleccion = remember { Seleccion() }
    val busqueda = remember { BusquedaEnLista() }
    val estadoLista = rememberLazyListState()
    val todas = elementos.flatMap { it.canciones }
    val palabras = Indice.palabras(busqueda.texto)
    val coincidencias = if (!busqueda.activa || palabras.isEmpty()) emptyList()
    else elementos.indices.filter { Indice.coincide(elementos[it].titulo + " " + (elementos[it].subtitulo ?: ""), palabras) }
    val enfocado = coincidencias.getOrNull(busqueda.actual.coerceIn(0, maxOf(0, coincidencias.size - 1))) ?: -1
    val extra = if (cabecera != null) 1 else 0
    LaunchedEffect(enfocado) {
        if (enfocado >= 0) estadoLista.animateScrollToItem(enfocado + extra)
    }
    BackHandler(seleccion.activa || busqueda.activa) {
        if (seleccion.activa) seleccion.limpiar() else { busqueda.activa = false; busqueda.texto = "" }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            val opcionesArriba = {
                menu {
                    item("Buscar en lista", Icons.AutoMirrored.Filled.ManageSearch) { busqueda.activa = true; busqueda.actual = 0 }
                    item("Reproducir siguiente", Icons.Filled.ChevronRight) { app.reproducirSiguiente(todas) }
                    item("Añadir a la fila", Icons.Filled.Add) { app.aLaFila(todas) }
                    item("Añadir a lista de reproducción", Icons.AutoMirrored.Filled.PlaylistAdd) { app.aLista(todas) }
                    item("Compartir", Icons.Filled.Share) { app.compartir(todas) }
                    menuExtra()
                    with(app) { general(lugarVista) }
                }
            }
            if (seleccion.activa) {
                BarraSuperior(Indice.plural(seleccion.claves.size, "elemento seleccionado", "elementos seleccionados"), { seleccion.limpiar() }) {
                    IconButton(onClick = { app.reproducir(elementos.filter { it.clave in seleccion.claves }.flatMap { it.canciones }) }) {
                        Icon(Icons.AutoMirrored.Filled.PlaylistPlay, "Reproducir todo")
                    }
                    BotonMas(opcionesArriba)
                }
            } else {
                BarraSuperior(titulo, { app.atras() }) {
                    IconButton(onClick = { app.reproducir(todas) }) { Icon(Icons.AutoMirrored.Filled.PlaylistPlay, "Reproducir todo") }
                    BotonMas(opcionesArriba)
                }
            }
            VistaElementos(
                app, elementos, cuadricula, seleccion, est.temaActual?.uri,
                onTocar = { i -> if (seleccion.activa) seleccion.alternar(elementos[i].clave) else onTocar(i) },
                menu = menuFila,
                inicialDe = { i -> inicialDe(elementos.getOrNull(i)?.titulo) },
                cabecera = cabecera,
                resaltados = coincidencias.toSet(), enfocado = enfocado, estadoLista = estadoLista,
                abajo = if (busqueda.activa || seleccion.activa) 80 else 0,
            )
        }
        if (seleccion.activa) PildoraSeleccion(app, seleccion, elementos, Modifier.align(Alignment.BottomCenter), quitar = quitar)
        else if (busqueda.activa) PildoraBuscar(busqueda, coincidencias.size, Modifier.align(Alignment.BottomCenter))
    }
}

/** La píldora de «Buscar en lista»: el texto, «1/28», anterior, siguiente y cerrar. */
@Composable
private fun PildoraBuscar(b: BusquedaEnLista, total: Int, modifier: Modifier) {
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { foco.requestFocus() }
    BarraFlotante(modifier.fillMaxWidth()) {
        Box(Modifier.weight(1f).padding(start = 16.dp)) {
            BasicTextField(
                value = b.texto, onValueChange = { b.texto = it; b.actual = 0 }, singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = LocalContentColor.current),
                cursorBrush = SolidColor(LocalContentColor.current),
                modifier = Modifier.fillMaxWidth().focusRequester(foco),
            )
        }
        if (b.texto.isNotEmpty()) Text(
            if (total == 0) "0/0" else "${b.actual.coerceIn(0, total - 1) + 1}/$total",
            style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 8.dp),
        )
        IconButton(onClick = { if (total > 0) b.actual = (b.actual - 1 + total) % total }) { Icon(Icons.Filled.KeyboardArrowUp, "Resultado anterior") }
        IconButton(onClick = { if (total > 0) b.actual = (b.actual + 1) % total }) { Icon(Icons.Filled.KeyboardArrowDown, "Siguiente resultado") }
        IconButton(onClick = { b.activa = false; b.texto = "" }) { Icon(Icons.Filled.Close, "Cerrar") }
    }
}

private val ORDEN_CANCIONES = listOf(
    Orden.NUMERO, Orden.TITULO, Orden.ARTISTA, Orden.ALBUM, Orden.ANIO, Orden.AGREGADO, Orden.MODIFICADO, Orden.ARCHIVO, Orden.DURACION,
)

private fun numeroDe(c: Cancion) = when {
    c.numero == 0 -> "-"
    c.disco > 0 -> "${c.disco}-${c.numero}"
    else -> c.numero.toString()
}

// --------------------------------------------------------- álbum, artista y género

@Composable
fun PantallaColeccion(app: EstadoApp, est: EstadoVista, clave: String) {
    val todas by Biblioteca.canciones.collectAsState()
    val negra by Biblioteca.negra.collectAsState()
    val visibles = remember(todas, negra) { Indice.visibles(todas, negra) }
    val grupo = remember(visibles, clave) { Indice.grupo(visibles, clave) }
    if (grupo == null) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            BarraSuperior("", { app.atras() })
            Text("Vacía", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
        }
        return
    }
    val esAlbum = grupo.tipo == TipoGrupo.ALBUM
    val lugar = "coleccion_" + grupo.tipo.name.lowercase()
    val defecto = Vista(0, if (esAlbum) Orden.NUMERO else if (grupo.tipo == TipoGrupo.GENERO) Orden.TITULO else Orden.ALBUM, true)
    val v = app.prefs.vista(lugar, defecto)
    val canciones = remember(grupo, v) { Indice.ordenarCanciones(grupo.canciones, v.orden, v.ascendente) }
    val elementos = remember(canciones) {
        canciones.map { c ->
            when (grupo.tipo) {
                TipoGrupo.ALBUM -> elementoCancion(c, listOfNotNull(c.artistaVisible, Indice.duracionLarga(c.duracion)).joinToString(" · "), numeroDe(c))
                TipoGrupo.GENERO -> elementoCancion(c, listOfNotNull(c.artistaVisible ?: Indice.SIN_ARTISTA, Indice.duracionLarga(c.duracion)).joinToString(" · "))
                else -> elementoCancion(c, listOfNotNull(c.album, Indice.duracionLarga(c.duracion)).joinToString(" · "))
            }
        }
    }
    val albumes = remember(grupo) { if (esAlbum) emptyList() else Indice.albumesDe(grupo.canciones) }
    val resumen = Indice.pistas(canciones.size) + " · " + Indice.duracionLarga(grupo.duracion)
    Esqueleto(
        app, est, grupo.nombre, elementos,
        lugarVista = Dialogo.VerVista(lugar, ORDEN_CANCIONES, defecto, false),
        cabecera = {
            Column {
                if (esAlbum) {
                    Caratula(grupo.canciones.firstOrNull()?.uri, Modifier.fillMaxWidth().aspectRatio(1f), androidx.compose.ui.graphics.RectangleShape, Caratulas.GRANDE)
                } else if (albumes.isNotEmpty()) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        itemsIndexed(albumes, key = { _, g -> g.clave }) { _, g ->
                            TarjetaElemento(
                                elementoGrupo(g), null, false,
                                onTocar = { app.ir(Destino.Coleccion(g.clave)) },
                                menu = { app.menuGrupo(g.canciones) },
                                modifier = Modifier.width(144.dp),
                            )
                        }
                    }
                }
                EncabezadoLista(resumen)
            }
        },
        onTocar = { i -> app.tocar(canciones, i) },
        menuFila = { i -> app.menuCancion(canciones, i) },
    )
}

// ------------------------------------------------------------------------- listas

/** Lo de las listas en los menús: editar, renombrar, exportar, eliminar y acceso directo. */
fun ConstructorMenu.opcionesLista(app: EstadoApp, id: String, visibles: List<Cancion>) {
    val l = Listas.lista(id) ?: return
    item("Editar lista de reproducción", Icons.Filled.Edit) { app.ir(Destino.EditarLista(id)) }
    if (!l.esFavoritos) item("Renombrar lista de reproducción", Icons.Filled.DriveFileRenameOutline) { app.dialogo = Dialogo.Renombrar(id) }
    item("Exportar lista de reproducción", Icons.Filled.FileUpload) { app.acciones.exportarLista(id) }
    item("Compartir como .m3u8", Icons.Filled.Share) { app.compartirTexto(l.nombre, Listas.m3u(l, visibles)) }
    if (!l.esFavoritos) item("Eliminar lista de reproducción", Icons.Filled.Delete) { app.dialogo = Dialogo.BorrarListas(listOf(id)) }
    division()
    item("Crear acceso directo", Icons.AutoMirrored.Filled.AddToHomeScreen) { app.acciones.crearAcceso(id) }
}

@Composable
fun PantallaLista(app: EstadoApp, est: EstadoVista, id: String) {
    val todas by Biblioteca.canciones.collectAsState()
    val negra by Biblioteca.negra.collectAsState()
    val listas by Listas.listas.collectAsState()
    val visibles = remember(todas, negra) { Indice.visibles(todas, negra) }
    val l = listas.firstOrNull { it.id == id }
    if (l == null) {
        LaunchedEffect(Unit) { app.atras() }
        return
    }
    val lugar = "coleccion_lista"
    val defecto = Vista(0, Orden.PERSONALIZADO, true)
    val v = app.prefs.vista(lugar, defecto)
    // Las de la lista con su posición (para quitar la que corresponde aunque se repita)
    val enLista = remember(l, todas) {
        val porRuta = todas.associateBy { it.ruta }
        l.entradas.mapIndexedNotNull { i, e -> (Biblioteca.buscarPorUri(e.uri) ?: porRuta[e.ruta])?.let { i to it } }
    }
    val ordenadas = remember(enLista, v) {
        if (v.orden == Orden.PERSONALIZADO) (if (v.ascendente) enLista else enLista.reversed())
        else {
            val c = Indice.comparadorCanciones(v.orden)
            enLista.sortedWith { a, b -> c.compare(a.second, b.second) }.let { if (v.ascendente) it else it.reversed() }
        }
    }
    val canciones = ordenadas.map { it.second }
    val elementos = remember(ordenadas) {
        ordenadas.map { (pos, c) -> elementoCancion(c, listOfNotNull(c.artistaVisible ?: Indice.SIN_ARTISTA, Indice.duracionLarga(c.duracion)).joinToString(" · "), clave = "$pos|${c.uri}") }
    }
    Esqueleto(
        app, est, l.nombre, elementos,
        lugarVista = Dialogo.VerVista(lugar, listOf(Orden.PERSONALIZADO) + ORDEN_CANCIONES.drop(1), defecto, false),
        cabecera = { EncabezadoLista(Indice.pistas(canciones.size) + " · " + Indice.duracionLarga(canciones.sumOf { it.duracion })) },
        menuExtra = { division(); opcionesLista(app, id, visibles) },
        onTocar = { i -> app.tocar(canciones, i) },
        menuFila = { i ->
            app.menuCancion(canciones, i) {
                item("Eliminar de la lista de reproducción", Icons.Filled.Remove) {
                    app.dialogo = Dialogo.QuitarDeLista(id, listOf(ordenadas[i].first))
                }
            }
        },
        quitar = { indices -> app.dialogo = Dialogo.QuitarDeLista(id, indices.map { ordenadas[it].first }) },
    )
}

/** Editar una lista: cambiar el orden arrastrando desde ≡, quitar canciones u ordenarla de una vez. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PantallaEditarLista(app: EstadoApp, id: String) {
    val todas by Biblioteca.canciones.collectAsState()
    val listas by Listas.listas.collectAsState()
    val l = listas.firstOrNull { it.id == id }
    if (l == null) {
        LaunchedEffect(Unit) { app.atras() }
        return
    }
    val porRuta = remember(todas) { todas.associateBy { it.ruta } }
    // Una clave fija por entrada para poder arrastrar (aunque la canción esté dos veces)
    var claves by remember(id) { mutableStateOf(l.entradas.indices.map { it.toLong() }) }
    var siguiente by remember(id) { mutableStateOf(l.entradas.size.toLong()) }
    if (claves.size != l.entradas.size) {
        claves = l.entradas.indices.map { siguiente + it }
        siguiente += l.entradas.size
    }
    val arrastre = remember { Arrastre() }
    val alto = with(LocalDensity.current) { ALTO_FILA.toPx() }
    fun mover(de: Int, a: Int) {
        val e = l.entradas.toMutableList()
        val k = claves.toMutableList()
        e.add(a, e.removeAt(de))
        k.add(a, k.removeAt(de))
        claves = k
        Listas.reemplazar(id, e)
    }
    fun ordenar(o: Orden) {
        val c = Indice.comparadorCanciones(o)
        val pares = l.entradas.map { it to (Biblioteca.buscarPorUri(it.uri) ?: porRuta[it.ruta]) }
        val (con, sin) = pares.partition { it.second != null }
        Listas.reemplazar(id, con.sortedWith { a, b -> c.compare(a.second!!, b.second!!) }.map { it.first } + sin.map { it.first })
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        BarraSuperior("Editar lista de reproducción “${l.nombre}”", { app.atras() }) {
            BotonMas({
                menu {
                    for (o in listOf(Orden.TITULO, Orden.ARTISTA, Orden.ALBUM, Orden.ANIO, Orden.AGREGADO, Orden.ARCHIVO))
                        item("Ordenar por: ${o.texto.lowercase()}", Icons.AutoMirrored.Filled.Sort) { ordenar(o) }
                    division()
                    item("Eliminar pistas inválidas", Icons.Filled.DeleteSweep) { Listas.quitarInvalidas(id, todas) }
                }
            })
        }
        LazyColumn(Modifier.fillMaxSize()) {
            itemsIndexed(l.entradas.zip(claves), key = { _, p -> p.second }) { i, (e, k) ->
                val c = Biblioteca.buscarPorUri(e.uri) ?: porRuta[e.ruta]
                Row(
                    Modifier.arrastrada(arrastre, k).then(if (arrastre.clave == k) Modifier else Modifier.animateItem())
                        .fillMaxWidth().height(ALTO_FILA),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.width(56.dp).height(ALTO_FILA)
                            .manija(arrastre, k, alto, { claves.indexOf(k) }, { claves.size }, ::mover),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.DragHandle, "Mover", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    if (c != null) CaratulaFila(c.uri) else IconoCaratula(Icons.Filled.FolderOpen, Modifier.size(40.dp), LocalFormaArte.current)
                    Column(Modifier.weight(1f).padding(start = 16.dp)) {
                        Text(
                            c?.tituloVisible ?: e.ruta.substringAfterLast('/').ifEmpty { "(no está en la biblioteca)" },
                            style = MaterialTheme.typography.bodyLarge, maxLines = 1,
                            color = if (c == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            if (c == null) "Pista no válida" else listOfNotNull(c.artista, Indice.duracionLarga(c.duracion)).joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { Listas.quitar(id, listOf(i)) }) { Icon(Icons.Filled.Close, "Eliminar de la lista de reproducción") }
                }
            }
        }
    }
}

// ------------------------------------------------------------------------ carpetas

@Composable
fun PantallaCarpeta(app: EstadoApp, est: EstadoVista, ruta: String) {
    val todas by Biblioteca.canciones.collectAsState()
    val negra by Biblioteca.negra.collectAsState()
    val visibles = remember(todas, negra) { Indice.visibles(todas, negra) }
    val prefs = app.prefs
    val carpeta = remember(visibles, ruta, prefs.raizCarpetas) {
        Indice.arbol(visibles, prefs.raizCarpetas.ifEmpty { null }).buscar(ruta) ?: Indice.arbol(visibles, ruta)
    }
    val lugar = "coleccion_carpeta"
    val defecto = Vista(0, Orden.ARCHIVO, true)
    val v = prefs.vista(lugar, defecto)
    val subcarpetas = remember(carpeta, v) {
        Indice.ordenarCarpetas(carpeta.subcarpetas, if (v.orden == Orden.ARCHIVO || v.orden == Orden.TITULO) Orden.NOMBRE else v.orden, v.ascendente)
    }
    val canciones = remember(carpeta, v) { Indice.ordenarCanciones(carpeta.canciones, v.orden, v.ascendente) }
    val elementos = remember(subcarpetas, canciones) {
        subcarpetas.map(::elementoCarpeta) + canciones.map { elementoCancion(it, Indice.duracionLarga(it.duracion)) }
    }
    val partes = mutableListOf<String>()
    if (carpeta.subcarpetas.isNotEmpty()) partes += Indice.carpetas(carpeta.subcarpetas.size)
    partes += Indice.pistas(carpeta.todas.size)
    partes += Indice.duracionLarga(carpeta.duracion)
    Esqueleto(
        app, est, carpeta.nombre, elementos,
        lugarVista = Dialogo.VerVista(lugar, listOf(Orden.ARCHIVO, Orden.TITULO, Orden.ARTISTA, Orden.ALBUM, Orden.AGREGADO, Orden.MODIFICADO, Orden.DURACION), defecto, false),
        cabecera = { EncabezadoLista(partes.joinToString(" · ")) },
        menuExtra = { item("Ocultar carpeta…", Icons.Filled.FolderOpen) { app.dialogo = Dialogo.Ocultar(carpeta.ruta) } },
        onTocar = { i ->
            val e = elementos[i]
            if (e.tipo == TipoArte.CARPETA) app.ir(Destino.CarpetaD(e.clave.removePrefix("carpeta:")))
            else app.tocar(canciones, i - subcarpetas.size)
        },
        menuFila = { i ->
            val e = elementos[i]
            if (e.tipo == TipoArte.CARPETA) app.menuGrupo(e.canciones) {
                item("Ocultar carpeta…", Icons.Filled.FolderOpen) { app.dialogo = Dialogo.Ocultar(e.clave.removePrefix("carpeta:")) }
            } else app.menuCancion(canciones, i - subcarpetas.size)
        },
    )
}
