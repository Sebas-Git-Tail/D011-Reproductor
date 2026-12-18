package com.sebastian.d011

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecentActors
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Deselect
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** Cómo se dibuja el «arte» de un elemento de lista. */
enum class TipoArte { CANCION, CARPETA, FAVORITOS, NUMERO }

/** Un elemento de una lista o cuadrícula (una canción, un álbum, una carpeta, una lista…). */
class Elemento(
    val clave: String,
    val titulo: String,
    val subtitulo: String?,
    val uriArte: String?,
    val tipo: TipoArte,
    val canciones: List<Cancion>,
    val numero: String? = null,
    /** Si es una canción, cuál (para resaltar la que suena). */
    val cancion: Cancion? = null,
)

/** La selección múltiple (mantener apretado un elemento). */
class Seleccion {
    var claves by mutableStateOf(emptySet<String>())
    val activa get() = claves.isNotEmpty()
    fun alternar(k: String) { claves = if (k in claves) claves - k else claves + k }
    fun limpiar() { claves = emptySet() }
}

fun elementoCancion(c: Cancion, subtitulo: String, numero: String? = null, clave: String = c.uri) =
    Elemento(clave, c.tituloVisible, subtitulo, c.uri, if (numero != null) TipoArte.NUMERO else TipoArte.CANCION, listOf(c), numero, c)

fun elementoGrupo(g: Grupo) = Elemento(g.clave, g.nombre, g.detalle, g.canciones.firstOrNull()?.uri, TipoArte.CANCION, g.canciones)

fun elementoCarpeta(c: Carpeta) = Elemento(c.clave, c.nombre, Indice.detalleCarpeta(c), null, TipoArte.CARPETA, c.todas)

fun elementoLista(l: ListaRep, cs: List<Cancion>) = Elemento(
    "lista:" + l.id, l.nombre, Indice.pistas(cs.size), if (l.esFavoritos) null else cs.firstOrNull()?.uri,
    if (l.esFavoritos) TipoArte.FAVORITOS else TipoArte.CANCION, cs,
)

private fun iconoPestana(p: Pestana): ImageVector = when (p) {
    Pestana.PISTAS -> Icons.Filled.MusicNote
    Pestana.ALBUMES -> Icons.Filled.Album
    Pestana.ARTISTAS -> Icons.Filled.Person
    Pestana.ARTISTAS_ALBUM -> Icons.Filled.RecentActors
    Pestana.GENEROS -> Icons.Filled.Category
    Pestana.LISTAS -> Icons.AutoMirrored.Filled.QueueMusic
    Pestana.CARPETAS -> Icons.Filled.Folder
}

/** Qué se puede elegir en «Ver configuración» de cada pestaña, y cómo arranca. */
fun opcionesPestana(p: Pestana): Pair<List<Orden>, Vista> = when (p) {
    Pestana.PISTAS -> listOf(Orden.TITULO, Orden.ARTISTA, Orden.ALBUM, Orden.ARTISTA_ALBUM, Orden.ANIO, Orden.AGREGADO, Orden.MODIFICADO, Orden.ARCHIVO, Orden.DURACION) to Vista(0, Orden.TITULO, true)
    Pestana.ALBUMES -> listOf(Orden.NOMBRE, Orden.ARTISTA_ALBUM, Orden.ANIO, Orden.AGREGADO, Orden.MODIFICADO, Orden.CANT_PISTAS) to Vista(0, Orden.NOMBRE, true)
    Pestana.ARTISTAS, Pestana.ARTISTAS_ALBUM -> listOf(Orden.NOMBRE, Orden.CANT_ALBUMES, Orden.CANT_PISTAS) to Vista(0, Orden.NOMBRE, true)
    Pestana.GENEROS -> listOf(Orden.NOMBRE, Orden.CANT_PISTAS) to Vista(0, Orden.NOMBRE, true)
    Pestana.LISTAS -> listOf(Orden.PERSONALIZADO, Orden.NOMBRE, Orden.CANT_PISTAS, Orden.MODIFICADO) to Vista(0, Orden.PERSONALIZADO, true)
    Pestana.CARPETAS -> listOf(Orden.NOMBRE, Orden.CANT_PISTAS, Orden.MODIFICADO) to Vista(0, Orden.NOMBRE, true)
}

fun dialogoVista(lugar: String, p: Pair<List<Orden>, Vista>, conCuadricula: Boolean = true) =
    Dialogo.VerVista(lugar, p.first, p.second, conCuadricula)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Inicio(app: EstadoApp, est: EstadoVista, actualizacion: EstadoActualizacion) {
    val prefs = app.prefs
    val estado by Biblioteca.estado.collectAsState()
    val todas by Biblioteca.canciones.collectAsState()
    val negra by Biblioteca.negra.collectAsState()
    val listas by Listas.listas.collectAsState()
    val visibles = remember(todas, negra) { Indice.visibles(todas, negra) }
    val pestanas = prefs.pestanasVisibles()
    var busqueda by rememberSaveable { mutableStateOf("") }
    val seleccion = remember { Seleccion() }
    val inicial = pestanas.indexOfFirst { it.id == prefs.pestanaActual }.coerceAtLeast(0)
    val pager = rememberPagerState(inicial) { pestanas.size }
    val alcance = rememberCoroutineScope()
    val actual = pestanas.getOrElse(pager.currentPage) { pestanas[0] }
    LaunchedEffect(actual) {
        prefs.pestanaActual = actual.id
        seleccion.limpiar()
    }
    var pedirPermiso by rememberSaveable { mutableStateOf(true) }

    // Lo que muestra cada pestaña (con la búsqueda y el orden de «Ver configuración»)
    fun elementos(p: Pestana): List<Elemento> {
        val (_, defecto) = opcionesPestana(p)
        val v = prefs.vista("inicio_" + p.id, defecto)
        return when (p) {
            Pestana.PISTAS -> Indice.ordenarCanciones(Indice.buscar(visibles, busqueda), v.orden, v.ascendente)
                .map { elementoCancion(it, listOfNotNull(it.artistaVisible ?: Indice.SIN_ARTISTA, it.album).joinToString(" · ")) }
            Pestana.ALBUMES -> Indice.ordenarGrupos(Indice.buscarGrupos(Indice.albumes(visibles), busqueda), v.orden, v.ascendente).map(::elementoGrupo)
            Pestana.ARTISTAS -> Indice.ordenarGrupos(Indice.buscarGrupos(Indice.artistas(visibles), busqueda), v.orden, v.ascendente).map(::elementoGrupo)
            Pestana.ARTISTAS_ALBUM -> Indice.ordenarGrupos(Indice.buscarGrupos(Indice.artistasDelAlbum(visibles), busqueda), v.orden, v.ascendente).map(::elementoGrupo)
            Pestana.GENEROS -> Indice.ordenarGrupos(Indice.buscarGrupos(Indice.generos(visibles), busqueda), v.orden, v.ascendente).map(::elementoGrupo)
            Pestana.LISTAS -> {
                val pal = Indice.palabras(busqueda)
                val ls = listas.filter { Indice.coincide(it.nombre, pal) }.map { it to Listas.canciones(it, visibles) }
                val ordenadas = when (v.orden) {
                    Orden.NOMBRE -> ls.sortedWith { a, b -> Archivos.ordenNatural.compare(a.first.nombre, b.first.nombre) }
                    Orden.CANT_PISTAS -> ls.sortedBy { it.second.size }
                    Orden.MODIFICADO -> ls.sortedBy { it.first.modificada }
                    else -> ls
                }.let { if (v.ascendente) it else it.reversed() }
                ordenadas.map { (l, cs) -> elementoLista(l, cs) }
            }
            Pestana.CARPETAS -> {
                val raiz = Indice.arbol(visibles, prefs.raizCarpetas.ifEmpty { null })
                val pal = Indice.palabras(busqueda)
                Indice.ordenarCarpetas(raiz.subcarpetas.filter { Indice.coincide(it.nombre, pal) }, v.orden, v.ascendente).map(::elementoCarpeta) +
                    Indice.buscar(raiz.canciones, busqueda).map { elementoCancion(it, Indice.duracionLarga(it.duracion)) }
            }
        }
    }

    val elementosActuales = remember(actual, visibles, listas, busqueda, prefs.vista("inicio_" + actual.id, opcionesPestana(actual).second)) { elementos(actual) }

    fun tocar(p: Pestana, lista: List<Elemento>, i: Int) {
        val e = lista[i]
        if (seleccion.activa) { seleccion.alternar(e.clave); return }
        when {
            e.cancion != null -> {
                val cs = lista.mapNotNull { it.cancion }
                app.tocar(cs, cs.indexOf(e.cancion).coerceAtLeast(0))
            }
            e.tipo == TipoArte.CARPETA -> app.ir(Destino.CarpetaD(e.clave.removePrefix("carpeta:")))
            e.clave.startsWith("lista:") -> app.ir(Destino.Lista(e.clave.removePrefix("lista:")))
            else -> app.ir(Destino.Coleccion(e.clave))
        }
    }

    fun menuDe(lista: List<Elemento>, i: Int): List<OpcionMenu> {
        val e = lista[i]
        val c = e.cancion
        if (c != null) {
            val cs = lista.mapNotNull { it.cancion }
            return app.menuCancion(cs, cs.indexOf(c).coerceAtLeast(0))
        }
        return app.menuGrupo(e.canciones) {
            if (e.tipo == TipoArte.CARPETA) item("Ocultar carpeta…", Icons.Filled.FolderOpen) { app.dialogo = Dialogo.Ocultar(e.clave.removePrefix("carpeta:")) }
            if (e.clave.startsWith("lista:")) {
                val id = e.clave.removePrefix("lista:")
                division()
                opcionesLista(app, id, visibles)
            }
        }
    }

    BackHandler(seleccion.activa) { seleccion.limpiar() }
    BackHandler(!seleccion.activa && busqueda.isNotEmpty()) { busqueda = "" }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            if (seleccion.activa) {
                BarraSuperior(Indice.plural(seleccion.claves.size, "elemento seleccionado", "elementos seleccionados"), { seleccion.limpiar() }) {
                    IconButton(onClick = {
                        app.reproducir(elementosActuales.filter { it.clave in seleccion.claves }.flatMap { it.canciones })
                    }) { Icon(Icons.AutoMirrored.Filled.PlaylistPlay, "Reproducir todo") }
                    BotonMas({ menu { with(app) { general(dialogoVista("inicio_" + actual.id, opcionesPestana(actual))) } } })
                }
            } else {
                if (LocalDoll.current) CabeceraSistema { app.dialogo = Dialogo.AcercaDe }
                Row(
                    Modifier.fillMaxWidth().height(if (LocalDoll.current) 64.dp else 84.dp).padding(start = 16.dp, end = 4.dp, top = if (LocalDoll.current) 0.dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Buscador(busqueda, { busqueda = it }, Modifier.weight(1f).marcaIntro(app.marcas, "buscar"))
                    Spacer(Modifier.width(8.dp))
                    IconButton(
                        onClick = { app.reproducir(elementosActuales.flatMap { it.canciones }) },
                        modifier = Modifier.marcaIntro(app.marcas, "todo"),
                    ) { Icon(Icons.AutoMirrored.Filled.PlaylistPlay, "Reproducir todo") }
                    BotonMas({
                        menu {
                            item("Abrir archivos…", Icons.Filled.LibraryMusic) { app.acciones.abrir(archivos = true, agregar = false) }
                            item("Abrir carpeta…", Icons.Filled.FolderOpen) { app.acciones.abrir(archivos = false, agregar = false) }
                            item("Añadir archivos a la fila…", Icons.Filled.LibraryAdd) { app.acciones.abrir(archivos = true, agregar = true) }
                            if (actual == Pestana.LISTAS) {
                                division()
                                item("Nueva lista de reproducción", Icons.Filled.Add) { app.dialogo = Dialogo.NuevaLista(emptyList()) }
                                item("Importar lista de reproducción", Icons.Filled.FileDownload) { app.acciones.importarLista() }
                            }
                            with(app) { general(dialogoVista("inicio_" + actual.id, opcionesPestana(actual))) }
                        }
                    }, Modifier.marcaIntro(app.marcas, "menu"))
                }
            }
            AvisoActualizacion(actualizacion, app.acciones)

            val pestanasUI = @Composable {
                pestanas.forEachIndexed { i, p ->
                    val elegida = i == pager.currentPage
                    Tab(
                        selected = elegida,
                        onClick = { alcance.launch { pager.animateScrollToPage(i) } },
                        selectedContentColor = MaterialTheme.colorScheme.primary,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        text = if (prefs.estiloPestanas != 1) ({
                            Text(
                                if (LocalDoll.current) p.ruso else p.texto, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                                fontWeight = if (LocalDoll.current && elegida) androidx.compose.ui.text.font.FontWeight.Bold else null,
                            )
                        }) else null,
                        icon = if (prefs.estiloPestanas != 0) ({ Icon(iconoPestana(p), p.texto) }) else null,
                    )
                }
            }
            if (prefs.pestanasDesplazables)
                PrimaryScrollableTabRow(
                    selectedTabIndex = pager.currentPage, modifier = Modifier.marcaIntro(app.marcas, "pestanas"),
                    containerColor = Color.Transparent, tabs = pestanasUI,
                    divider = { androidx.compose.material3.HorizontalDivider(color = if (LocalDoll.current) BORDE else MaterialTheme.colorScheme.outlineVariant) },
                )
            else
                PrimaryTabRow(
                    selectedTabIndex = pager.currentPage, modifier = Modifier.marcaIntro(app.marcas, "pestanas"),
                    containerColor = Color.Transparent, tabs = pestanasUI,
                    divider = { androidx.compose.material3.HorizontalDivider(color = if (LocalDoll.current) BORDE else MaterialTheme.colorScheme.outlineVariant) },
                )

            Box(Modifier.weight(1f).fillMaxWidth().marcaIntro(app.marcas, "lista")) {
                when (estado) {
                    Biblioteca.Estado.SIN_PERMISO -> SinPermiso(app)
                    Biblioteca.Estado.BUSCANDO -> Text(
                        "[…] ИНДЕКСАЦИЯ: buscando música…", color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center),
                    )
                    Biblioteca.Estado.LISTA -> HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 0, key = { pestanas[it].id }) { pagina ->
                        val p = pestanas[pagina]
                        val lista = if (p == actual) elementosActuales else remember(p, visibles, listas, busqueda) { elementos(p) }
                        val vista = prefs.vista("inicio_" + p.id, opcionesPestana(p).second)
                        if (lista.isEmpty()) {
                            Text(
                                if (busqueda.isNotEmpty()) "[!] Nada coincide." else "[!] Vacía.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                            )
                        } else {
                            VistaElementos(
                                app, lista, vista.cuadricula, seleccion, uriSonando = est.temaActual?.uri,
                                onTocar = { tocar(p, lista, it) }, menu = { menuDe(lista, it) },
                                inicialDe = { i -> inicialDe(lista.getOrNull(i)?.titulo) },
                            )
                        }
                    }
                }
            }
            if (LocalDoll.current) Advertencia()
        }
        if (seleccion.activa) {
            PildoraSeleccion(
                app, seleccion, elementosActuales,
                Modifier.align(Alignment.BottomCenter),
                borrarListas = if (actual == Pestana.LISTAS) ({ ids -> app.dialogo = Dialogo.BorrarListas(ids.map { it.removePrefix("lista:") }) }) else null,
            )
        }
        if (estado == Biblioteca.Estado.SIN_PERMISO && pedirPermiso && !app.intro) {
            AlertDialog(
        modifier = Modifier.bordeDoll(), titleContentColor = colorTitulo(),
                onDismissRequest = { pedirPermiso = false },
                title = { Text("Se requiere permiso") },
                text = { Text("Se requiere permiso para leer tus archivos de audio para la biblioteca. Por favor, concédelo para continuar (D011 solo lee: no borra ni cambia nada).") },
                confirmButton = { TextButton(onClick = { pedirPermiso = false; app.acciones.pedirPermisoMusica() }) { Text("Conceder") } },
                dismissButton = { TextButton(onClick = { pedirPermiso = false }) { Text("Ahora no") } },
            )
        }
    }
}

/** El buscador del inicio: una píldora con la lupa (filtra la pestaña que se ve). */
@Composable
private fun Buscador(texto: String, onTexto: (String) -> Unit, modifier: Modifier) {
    val foco = LocalFocusManager.current
    val c = MaterialTheme.colorScheme
    val doll = LocalDoll.current
    Row(
        (if (doll) modifier.height(48.dp).background(FONDO_PANEL).border(1.dp, BORDE)
        else modifier.height(48.dp).clip(CircleShape).background(c.surfaceContainerHigh)).padding(start = if (doll) 12.dp else 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (doll) Text(">", color = ROJO, style = MaterialTheme.typography.bodyLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        else Icon(Icons.Filled.Search, null, tint = c.onSurface)
        Box(Modifier.weight(1f).padding(start = if (doll) 10.dp else 16.dp), contentAlignment = Alignment.CenterStart) {
            if (texto.isEmpty()) Text(
                if (doll) "ПОИСК: título, artista…" else "Buscar", style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant, maxLines = 1,
            )
            BasicTextField(
                value = texto, onValueChange = onTexto, singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.onSurface),
                cursorBrush = SolidColor(c.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { foco.clearFocus() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (texto.isNotEmpty()) IconButton(onClick = { onTexto(""); foco.clearFocus() }) { Icon(Icons.Filled.Close, "Limpiar") }
        else Spacer(Modifier.width(12.dp))
    }
}

@Composable
private fun SinPermiso(app: EstadoApp) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "Se requiere permiso para leer tus archivos de audio.", style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = { app.acciones.pedirPermisoMusica() }) { Text("Conceder") }
        TextButton(onClick = { app.acciones.abrir(archivos = true, agregar = false) }) { Text("O abrir archivos sueltos…") }
    }
}

/** El aviso de versión nueva (arriba del inicio). */
@Composable
private fun AvisoActualizacion(a: EstadoActualizacion, acciones: Acciones) {
    val d = a.disponible ?: return
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Text(
                a.texto.ifEmpty { "Hay una versión nueva de D011: ${d.texto} (tienes la ${BuildConfig.VERSION_NAME})." },
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            a.progreso?.let { p -> LinearProgressIndicator(progress = { p.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { if (!a.ocupado) a.disponible = null }) { Text("Ahora no") }
                TextButton(onClick = { if (!a.ocupado) acciones.actualizar() }) { Text(if (a.ocupado) "Descargando…" else "Actualizar") }
            }
        }
    }
}

/**
 * Una lista (o cuadrícula, según «Ver configuración») de elementos, con la barra de desplazamiento.
 * [cabecera] va arriba de todo (la carátula del álbum, las tarjetas del artista…).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VistaElementos(
    app: EstadoApp,
    lista: List<Elemento>,
    cuadricula: Int,
    seleccion: Seleccion,
    uriSonando: String?,
    onTocar: (Int) -> Unit,
    menu: (Int) -> List<OpcionMenu>,
    inicialDe: (Int) -> String?,
    cabecera: (@Composable () -> Unit)? = null,
    resaltados: Set<Int> = emptySet(),
    enfocado: Int = -1,
    estadoLista: LazyListState = rememberLazyListState(),
    extraFila: ((Int) -> (@Composable () -> Unit)?)? = null,
    abajo: Int = 0,
) {
    val prefs = app.prefs
    val extra = if (cabecera != null) 1 else 0
    Box(Modifier.fillMaxSize()) {
        if (cuadricula <= 0) {
            LazyColumn(state = estadoLista, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = abajo.dp)) {
                if (cabecera != null) item(key = "_cabecera") { cabecera() }
                itemsIndexed(lista, key = { _, e -> e.clave }) { i, e ->
                    FilaElemento(
                        e, seleccion, uriSonando, i in resaltados, i == enfocado, prefs.accionClic == 2 && e.cancion != null,
                        onTocar = { onTocar(i) }, menu = { menu(i) }, extra = extraFila?.invoke(i),
                        modifier = Modifier.animateItem(),
                    )
                }
            }
            BarraDesplazamiento(estadoLista.desplazable(), { inicialDe(it - extra) }, prefs.indicePulgar)
        } else {
            val grilla = rememberLazyGridState()
            LazyVerticalGrid(
                GridCells.Fixed(cuadricula), state = grilla, modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = (12 + abajo).dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (cabecera != null) item(key = "_cabecera", span = { GridItemSpan(maxLineSpan) }) { cabecera() }
                itemsIndexed(lista, key = { _, e -> e.clave }) { i, e ->
                    TarjetaElemento(e, seleccion, i in resaltados, onTocar = { onTocar(i) }, menu = { menu(i) })
                }
            }
            BarraDesplazamiento(grilla.desplazable(), { inicialDe(it - extra) }, prefs.indicePulgar)
        }
    }
}

@Composable
fun ArteElemento(e: Elemento, lado: androidx.compose.ui.unit.Dp = 40.dp) {
    val oscuro = LocalOscuro.current
    val forma = LocalFormaArte.current
    when (e.tipo) {
        TipoArte.NUMERO -> NumeroFila(e.numero ?: "-")
        TipoArte.CARPETA -> if (LocalDoll.current) Box(
            Modifier.size(lado).background(ROJO_OSCURO).border(1.dp, BORDE), contentAlignment = Alignment.Center,
        ) { Icon(ICONO_CARPETA, null, tint = ROJO, modifier = Modifier.size(lado * 0.5f)) }
        else IconoCaratula(ICONO_CARPETA, Modifier.size(lado), forma, colorDeNombre(e.titulo, oscuro))
        TipoArte.FAVORITOS -> Box(
            Modifier.size(lado).clip(forma).background(if (LocalDoll.current) ROJO_OSCURO else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)).bordeDoll(BORDE),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.FavoriteBorder, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(lado * 0.5f)) }
        TipoArte.CANCION -> Caratula(e.uriArte, Modifier.size(lado), forma)
    }
}

@Composable
private fun FilaElemento(
    e: Elemento, seleccion: Seleccion, uriSonando: String?, resaltada: Boolean, enfocada: Boolean, clicAbreMenu: Boolean,
    onTocar: () -> Unit, menu: () -> List<OpcionMenu>, extra: (@Composable () -> Unit)?, modifier: Modifier,
) {
    var menuAbierto by remember { mutableStateOf(false) }
    Box(modifier) {
        Fila(
            titulo = e.titulo, subtitulo = e.subtitulo,
            inicio = { ArteElemento(e) },
            onClick = { if (clicAbreMenu && !seleccion.activa) menuAbierto = true else onTocar() },
            onLongClick = { seleccion.alternar(e.clave) },
            elegida = e.clave in seleccion.claves,
            resaltada = resaltada,
            actual = e.cancion != null && e.cancion.uri == uriSonando,
            opciones = menu,
            final = extra,
            modifier = if (enfocada) Modifier.border(2.dp, MaterialTheme.colorScheme.secondary) else Modifier,
        )
        if (menuAbierto) Box(Modifier.align(Alignment.CenterEnd)) { MenuDesplegable(true, { menuAbierto = false }, menu()) }
    }
}

/** Una tarjeta de la cuadrícula: carátula y abajo el nombre (pintada con el color de la carátula si se pide). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TarjetaElemento(
    e: Elemento, seleccion: Seleccion?, resaltada: Boolean, onTocar: () -> Unit, menu: () -> List<OpcionMenu>,
    modifier: Modifier = Modifier,
) {
    val prefs = LocalPrefs.current
    var color by remember(e.uriArte) { mutableStateOf<Color?>(null) }
    var menuAbierto by remember { mutableStateOf(false) }
    val elegida = seleccion != null && e.clave in seleccion.claves
    val c = MaterialTheme.colorScheme
    val fondo = when {
        elegida || resaltada -> c.secondaryContainer
        prefs.tarjetasColor && color != null -> color!!.copy(alpha = 1f)
        else -> c.surfaceContainerHigh
    }
    val oscuroFondo = fondo.luminanciaBaja()
    Column(
        modifier.clip(MaterialTheme.shapes.extraSmall).background(fondo).bordeDoll(BORDE)
            .combinedClickable(
                onClick = { if (seleccion?.activa == true) seleccion.alternar(e.clave) else onTocar() },
                onLongClick = { if (seleccion != null) seleccion.alternar(e.clave) else menuAbierto = true },
            ),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            when (e.tipo) {
                TipoArte.CARPETA, TipoArte.FAVORITOS, TipoArte.NUMERO -> Box(Modifier.fillMaxSize()) { ArteGrande(e) }
                TipoArte.CANCION -> Caratula(
                    e.uriArte, Modifier.fillMaxSize(), androidx.compose.ui.graphics.RectangleShape,
                    alCargar = { a -> color = a?.let { if (prefs.extraccion % 2 == 0) it.vibrante else it.sombrio }?.oscurecer(0.55f) },
                )
            }
            if (elegida) Box(Modifier.fillMaxSize().background(c.secondaryContainer.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Check, null, tint = c.onSecondaryContainer, modifier = Modifier.size(48.dp))
            }
        }
        Box {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    e.titulo, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (prefs.tarjetasColor && color != null && !elegida) (if (oscuroFondo) Color.White else Color.Black) else c.onSurface,
                )
                if (!e.subtitulo.isNullOrEmpty()) Text(
                    e.subtitulo, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (prefs.tarjetasColor && color != null && !elegida) (if (oscuroFondo) Color.White else Color.Black).copy(alpha = 0.75f) else c.onSurfaceVariant,
                )
            }
            if (menuAbierto) MenuDesplegable(true, { menuAbierto = false }, menu())
        }
    }
}

@Composable
private fun ArteGrande(e: Elemento) {
    val oscuro = LocalOscuro.current
    when (e.tipo) {
        TipoArte.CARPETA -> IconoCaratula(ICONO_CARPETA, Modifier.fillMaxSize(), androidx.compose.ui.graphics.RectangleShape, colorDeNombre(e.titulo, oscuro))
        TipoArte.FAVORITOS -> Box(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Favorite, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp)) }
        else -> IconoCaratula(Icons.Filled.MusicNote, Modifier.fillMaxSize(), androidx.compose.ui.graphics.RectangleShape)
    }
}

fun Color.luminanciaBaja() = (0.299f * red + 0.587f * green + 0.114f * blue) < 0.55f
fun Color.oscurecer(f: Float) = Color(red * f, green * f, blue * f, alpha)

/**
 * La barra flotante de la selección (como Phocid): elegir todo, invertir, reproducir, reproducir
 * siguiente, a la fila, a una lista y compartir. Más «eliminar» donde corresponde.
 */
@Composable
fun PildoraSeleccion(
    app: EstadoApp, seleccion: Seleccion, lista: List<Elemento>, modifier: Modifier,
    borrarListas: ((List<String>) -> Unit)? = null,
    quitar: ((List<Int>) -> Unit)? = null,
) {
    fun elegidas() = lista.filter { it.clave in seleccion.claves }.flatMap { it.canciones }
    fun hecho() = seleccion.limpiar()
    BarraFlotante(modifier.marcaIntro(app.marcas, "seleccion")) {
        IconButton(onClick = { seleccion.claves = lista.map { it.clave }.toSet() }) { Icon(Icons.Filled.SelectAll, "Seleccionar todo") }
        IconButton(onClick = { seleccion.claves = lista.map { it.clave }.toSet() - seleccion.claves }) { Icon(Icons.Outlined.Deselect, "Seleccionar inverso") }
        IconButton(onClick = { app.reproducir(elegidas()); hecho() }) { Icon(Icons.Filled.PlayArrow, "Reproducir") }
        IconButton(onClick = { app.reproducirSiguiente(elegidas()); hecho() }) { Icon(Icons.Filled.ChevronRight, "Reproducir siguiente") }
        IconButton(onClick = { app.aLaFila(elegidas()); hecho() }) { Icon(Icons.Filled.Add, "Añadir a la fila") }
        IconButton(onClick = { app.aLista(elegidas()); hecho() }) { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, "Añadir a lista de reproducción") }
        IconButton(onClick = { app.compartir(elegidas()) }) { Icon(Icons.Filled.Share, "Compartir") }
        if (borrarListas != null) IconButton(onClick = { borrarListas(seleccion.claves.toList()); hecho() }) { Icon(Icons.Filled.Delete, "Eliminar") }
        // En la biblioteca (no en una lista de reproducción): borrar del teléfono
        if (borrarListas == null && quitar == null) IconButton(onClick = { app.acciones.borrarDelDisco(elegidas().distinctBy { it.uri }); hecho() }) {
            Icon(Icons.Filled.DeleteForever, "Borrar del disco")
        }
        if (quitar != null) IconButton(onClick = {
            quitar(lista.withIndex().filter { it.value.clave in seleccion.claves }.map { it.index }); hecho()
        }) { Icon(Icons.Filled.Delete, "Eliminar de la lista de reproducción") }
    }
}

/**
 * «[ СИСТЕМА: D011.Mp3 ]», la cabecera de siempre de D011 (arriba del buscador), con el dibujo de
 * Doll de dummblyx a la izquierda (pedido para la 1.7.0). Tocar el dibujo abre los créditos.
 */
@Composable
private fun CabeceraSistema(onCreditos: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Cuadrada y con el borde rojo de las carátulas del visor; alineada con el buscador
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(R.drawable.portada), "Créditos",
            Modifier.size(56.dp).background(Color(0xFF050505)).border(1.dp, ROJO).padding(1.dp).clickable(onClick = onCreditos),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        )
        Column(Modifier.weight(1f).padding(start = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "[ СИСТЕМА: D011.Mp3 ]", color = ROJO, fontFamily = Mono, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                fontSize = 16.sp, maxLines = 1,
            )
            Text("ПРИВЕТ - Absolute Solver Audio Core", color = GRIS, fontFamily = Mono, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** «[ /!\ WARNING: PROTOCOL OVERRIDE ENGAGED ]», la línea de abajo de D011. («/!\» y no «⚠»: el ⚠ sale como emoji.) */
@Composable
fun Advertencia(modifier: Modifier = Modifier) {
    Text(
        "[ /!\\ WARNING: PROTOCOL OVERRIDE ENGAGED ]", color = ROJO, fontFamily = Mono, fontSize = 9.sp,
        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = modifier.fillMaxWidth().background(NEGRO.copy(alpha = 0.6f)).padding(vertical = 2.dp),
    )
}
