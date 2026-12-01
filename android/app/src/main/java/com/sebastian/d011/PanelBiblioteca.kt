package com.sebastian.d011

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val TENUE = Color(0xFF666666)
private val PESTANAS = listOf("ОЧЕРЕДЬ", "ТРЕКИ", "АЛЬБОМЫ", "АРТИСТЫ", "ПАПКИ")

/** El panel de abajo: la cola y la biblioteca en pestañas, con buscador. */
@Composable
internal fun Panel(
    est: EstadoVista, acciones: Acciones, pestana: Int, onPestana: (Int) -> Unit,
    grande: Boolean, onGrande: (() -> Unit)?,
    busqueda: String, onBusqueda: (String) -> Unit, onEscribiendo: (Boolean) -> Unit,
    seleccion: Set<Long>, onSeleccion: (Set<Long>) -> Unit, onQuitar: () -> Unit,
    onOcultar: (String) -> Unit, modifier: Modifier,
) {
    Column(modifier.fillMaxWidth().background(FONDO_PANEL).border(1.dp, BORDE)) {
        // Pestañas
        Row(Modifier.fillMaxWidth().background(Color(0xFF120004)), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                PESTANAS.forEachIndexed { i, nombre ->
                    val elegida = i == pestana
                    Column(
                        Modifier.clickable { onPestana(i) }.padding(horizontal = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            nombre, color = if (elegida) ROJO else GRIS, fontFamily = Mono, fontSize = 12.sp,
                            fontWeight = if (elegida) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.padding(top = 9.dp, bottom = 6.dp),
                        )
                        Box(Modifier.height(2.dp).width(if (elegida) 40.dp else 0.dp).background(ROJO))
                    }
                }
            }
            if (onGrande != null) {
                Text(
                    if (grande) "⤡" else "⤢", color = ROJO, fontSize = 18.sp,
                    modifier = Modifier.clickable(onClick = onGrande).padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        Buscador(busqueda, onBusqueda, onEscribiendo)
        when (pestana) {
            0 -> ListaTemas(est, busqueda, seleccion, onSeleccion, onQuitar, acciones, Modifier.weight(1f))
            else -> PestanaBiblioteca(pestana, est, busqueda, acciones, onOcultar, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Buscador(texto: String, onTexto: (String) -> Unit, onEscribiendo: (Boolean) -> Unit) {
    val foco = LocalFocusManager.current
    Row(
        Modifier.fillMaxWidth().background(Color(0xFF0A0003)).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("> ", color = ROJO, fontFamily = Mono, fontSize = 13.sp)
        Box(Modifier.weight(1f)) {
            if (texto.isEmpty()) Text("ПОИСК: título, artista, álbum…", color = TENUE, fontFamily = Mono, fontSize = 13.sp, maxLines = 1)
            BasicTextField(
                value = texto, onValueChange = onTexto, singleLine = true,
                textStyle = TextStyle(color = TEXTO, fontFamily = Mono, fontSize = 13.sp),
                cursorBrush = SolidColor(ROJO),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { foco.clearFocus() }),
                modifier = Modifier.fillMaxWidth().onFocusChanged { onEscribiendo(it.isFocused) },
            )
        }
        if (texto.isNotEmpty()) {
            Text(
                "×", color = ROJO, fontFamily = Mono, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onTexto(""); foco.clearFocus() }.padding(horizontal = 6.dp),
            )
        }
    }
}

/** Canciones, álbumes, artistas o carpetas de la biblioteca. */
@Composable
private fun PestanaBiblioteca(
    tipo: Int, est: EstadoVista, busqueda: String, acciones: Acciones, onOcultar: (String) -> Unit, modifier: Modifier,
) {
    val estado by Biblioteca.estado.collectAsState()
    val todas by Biblioteca.canciones.collectAsState()
    val negra by Biblioteca.negra.collectAsState()
    val s = est.s

    when (estado) {
        Biblioteca.Estado.SIN_PERMISO -> {
            Column(modifier.fillMaxWidth().padding(12.dp)) {
                Text(
                    "[!] SIN ACCESO A LA MÚSICA.\nPara armar la biblioteca, D011 necesita el permiso de «Música y audio» " +
                        "(solo lee; no borra ni cambia nada).",
                    color = TEXTO, fontFamily = Mono, fontSize = 13.sp,
                )
                Spacer(Modifier.height(10.dp))
                BotonDoll("PERMITIR", Modifier.fillMaxWidth().height(40.dp), chico = true) { acciones.pedirPermisoMusica() }
            }
            return
        }
        Biblioteca.Estado.BUSCANDO -> {
            Text(
                "[…] ИНДЕКСАЦИЯ: buscando música…", color = TENUE, fontFamily = Mono, fontSize = 13.sp,
                modifier = modifier.padding(12.dp),
            )
            return
        }
        Biblioteca.Estado.LISTA -> Unit
    }

    val visibles = remember(todas, negra) { Indice.visibles(todas, negra) }
    val actual = est.filas.getOrNull(est.indice)?.tema?.uri
    var abierto by rememberSaveable(tipo) { mutableStateOf<String?>(null) }

    if (tipo == 1) {
        val lista = remember(visibles, busqueda) { Indice.buscar(Indice.canciones(visibles), busqueda) }
        ListaCanciones(lista, actual, s, onOcultar, conArtista = true, modifier = modifier,
            vacia = if (todas.isEmpty()) "No se encontró música en el celular." else "Nada coincide.")
        return
    }

    val grupos = remember(visibles, tipo) {
        when (tipo) {
            2 -> Indice.albumes(visibles)
            3 -> Indice.artistas(visibles)
            else -> Indice.carpetas(visibles, Biblioteca.raices)
        }
    }
    val grupo = grupos.firstOrNull { it.clave == abierto }
    if (grupo != null) {
        BackHandler { abierto = null }
        Column(modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().background(ROJO_OSCURO),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "‹ " + grupo.nombre, color = ROJO, fontFamily = Mono, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).clickable { abierto = null }.padding(horizontal = 8.dp, vertical = 9.dp),
                )
                Text(
                    "▶ TODO", color = ROJO, fontFamily = Mono, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { s.cargar(grupo.canciones.map { it.tema }) }.padding(horizontal = 8.dp, vertical = 9.dp),
                )
                Text(
                    "+ COLA", color = ROJO, fontFamily = Mono, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { s.agregar(grupo.canciones.map { it.tema }) }.padding(horizontal = 8.dp, vertical = 9.dp),
                )
            }
            val lista = remember(grupo, busqueda) { Indice.buscar(grupo.canciones, busqueda) }
            ListaCanciones(lista, actual, s, onOcultar, conArtista = tipo != 3, modifier = Modifier.weight(1f), vacia = "Nada coincide.")
        }
    } else {
        val lista = remember(grupos, busqueda) { Indice.buscarGrupos(grupos, busqueda) }
        ListaGrupos(lista, tipo == 4, s, onAbrir = { abierto = it.clave }, onOcultar = onOcultar, modifier = modifier,
            vacia = if (todas.isEmpty()) "No se encontró música en el celular." else "Nada coincide.")
    }
}

/** Tocar una canción reproduce la lista que se ve desde ahí; mantenerla apretada abre el menú. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ListaCanciones(
    canciones: List<Cancion>, actual: String?, s: ServicioReproduccion, onOcultar: (String) -> Unit,
    conArtista: Boolean, modifier: Modifier, vacia: String,
) {
    if (canciones.isEmpty()) {
        Text(vacia, color = TENUE, fontFamily = Mono, fontSize = 13.sp, modifier = modifier.padding(12.dp))
        return
    }
    val estado = rememberLazyListState()
    LazyColumn(state = estado, modifier = modifier.fillMaxWidth()) {
        itemsIndexed(canciones, key = { _, c -> c.uri }) { i, c ->
            var menu by remember { mutableStateOf(false) }
            val suena = c.uri == actual
            Box {
                Row(
                    Modifier.fillMaxWidth()
                        .combinedClickable(onClick = { s.cargar(canciones.map { it.tema }, i) }, onLongClick = { menu = true })
                        .padding(start = 8.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            (if (suena) "▶ " else "") + c.tituloVisible,
                            color = if (suena) ROJO else TEXTO, fontWeight = if (suena) FontWeight.Bold else FontWeight.Normal,
                            fontFamily = Mono, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        val segunda = if (conArtista) listOfNotNull(c.artista ?: Indice.SIN_ARTISTA, c.album).joinToString(" · ")
                        else c.album ?: c.nombre
                        Text(segunda, color = GRIS, fontFamily = Mono, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (c.duracion > 0) Text(Archivos.formatoTiempo(c.duracion), color = TENUE, fontFamily = Mono, fontSize = 11.sp)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.border(1.dp, ROJO)) {
                    ItemMenu("Reproducir después") { menu = false; s.reproducirDespues(listOf(c.tema)) }
                    ItemMenu("Agregar a la cola") { menu = false; s.agregar(listOf(c.tema)) }
                    ItemMenu("Ocultar carpeta…") { menu = false; onOcultar(c.carpeta) }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ListaGrupos(
    grupos: List<Grupo>, sonCarpetas: Boolean, s: ServicioReproduccion, onAbrir: (Grupo) -> Unit,
    onOcultar: (String) -> Unit, modifier: Modifier, vacia: String,
) {
    if (grupos.isEmpty()) {
        Text(vacia, color = TENUE, fontFamily = Mono, fontSize = 13.sp, modifier = modifier.padding(12.dp))
        return
    }
    LazyColumn(modifier = modifier.fillMaxWidth()) {
        itemsIndexed(grupos, key = { _, g -> g.clave }) { _, g ->
            var menu by remember { mutableStateOf(false) }
            Box {
                Row(
                    Modifier.fillMaxWidth()
                        .combinedClickable(onClick = { onAbrir(g) }, onLongClick = { menu = true })
                        .padding(start = 8.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(g.nombre, color = TEXTO, fontFamily = Mono, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(g.detalle, color = GRIS, fontFamily = Mono, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text("${g.canciones.size}", color = ROJO, fontFamily = Mono, fontSize = 12.sp)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.border(1.dp, ROJO)) {
                    ItemMenu("Reproducir") { menu = false; s.cargar(g.canciones.map { it.tema }) }
                    ItemMenu("Reproducir después") { menu = false; s.reproducirDespues(g.canciones.map { it.tema }) }
                    ItemMenu("Agregar a la cola") { menu = false; s.agregar(g.canciones.map { it.tema }) }
                    if (sonCarpetas) ItemMenu("Ocultar carpeta…") { menu = false; onOcultar(g.canciones[0].carpeta) }
                }
            }
        }
    }
}

/** Elegir qué nivel ocultar: la carpeta o alguna de las que la contienen (con sus subcarpetas). */
@Composable
internal fun DialogoOcultar(carpeta: String, onCerrar: () -> Unit) {
    val opciones = remember(carpeta) { Indice.ancestros(carpeta, Biblioteca.raices) }
    var elegida by remember { mutableIntStateOf(0) }
    if (opciones.isEmpty()) {
        onCerrar()
        return
    }
    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text("Ocultar carpeta", color = ROJO, fontFamily = Mono, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    "Sus canciones (y las de sus subcarpetas) dejan de aparecer en la biblioteca. Los archivos no se tocan.",
                    color = TEXTO, fontFamily = Mono, fontSize = 12.sp,
                )
                Spacer(Modifier.height(8.dp))
                opciones.forEachIndexed { i, ruta ->
                    Row(
                        Modifier.fillMaxWidth().clickable { elegida = i }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = i == elegida, onClick = { elegida = i },
                            colors = RadioButtonDefaults.colors(selectedColor = ROJO, unselectedColor = GRIS),
                            modifier = Modifier.size(36.dp),
                        )
                        Text(Indice.rutaVisible(ruta, Biblioteca.raices), color = TEXTO, fontFamily = Mono, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { Biblioteca.ocultar(opciones[elegida]); onCerrar() }) {
                Text("OCULTAR", color = ROJO, fontFamily = Mono, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onCerrar) { Text("Cancelar", color = GRIS, fontFamily = Mono) } },
        modifier = Modifier.border(1.dp, ROJO, MaterialTheme.shapes.extraLarge),
    )
}

/** La lista negra, para volver a mostrar carpetas. */
@Composable
internal fun DialogoOcultas(onCerrar: () -> Unit) {
    val negra by Biblioteca.negra.collectAsState()
    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text("Carpetas ocultas", color = ROJO, fontFamily = Mono, fontWeight = FontWeight.Bold) },
        text = {
            if (negra.isEmpty()) {
                Text(
                    "No hay carpetas ocultas. Para ocultar una, mantené apretada una canción o una carpeta de la biblioteca.",
                    color = TEXTO, fontFamily = Mono, fontSize = 12.sp,
                )
            } else {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    itemsIndexed(negra.sorted(), key = { _, r -> r }) { _, ruta ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                Indice.rutaVisible(ruta, Biblioteca.raices), color = TEXTO, fontFamily = Mono, fontSize = 12.sp,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "MOSTRAR", color = ROJO, fontFamily = Mono, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable { Biblioteca.mostrar(ruta) }.padding(start = 10.dp, top = 6.dp, bottom = 6.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onCerrar) { Text("OK", color = ROJO, fontFamily = Mono) } },
        modifier = Modifier.border(1.dp, ROJO, MaterialTheme.shapes.extraLarge),
    )
}

/** El visor en una línea (con el panel agrandado). */
@Composable
internal fun MiniVisor(est: EstadoVista, error: String?, detenido: Boolean, posicion: Long) {
    Row(
        Modifier.fillMaxWidth().background(VISOR_PANEL).border(1.dp, ROJO).padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Portada(est.portada, Modifier.size(46.dp))
        Column(Modifier.weight(1f)) {
            val vacia = est.filas.isEmpty()
            Text(
                if (vacia) "[!] ОЧЕРЕДЬ ПУСТА." else "ТРЕК: ${est.titulo ?: est.nombreActual}",
                color = if (vacia) TENUE else ROJO, fontFamily = Mono, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (!vacia) {
                val estado = when {
                    error != null -> "ОШИБКА"
                    est.sonando -> "ИГРАЕТ"
                    detenido -> "ОЖИДАНИЕ"
                    else -> "ПАУЗА"
                }
                Text(
                    "[$estado] ${Archivos.formatoTiempo(posicion)} / ${Archivos.formatoTiempo(est.duracion)}  ${est.artista ?: ""}",
                    color = GRIS, fontFamily = Mono, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
