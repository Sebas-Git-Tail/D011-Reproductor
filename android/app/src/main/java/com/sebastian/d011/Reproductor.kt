package com.sebastian.d011

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player

/** Los colores del reproductor: los de la carátula (como Phocid) o los del tema. */
private class ColoresReproductor(
    val panel: Color, val barra: Color, val contenido: Color, val boton: Color, val iconoBoton: Color, val fondo: Color,
)

@Composable
private fun coloresReproductor(est: EstadoVista): ColoresReproductor {
    val prefs = LocalPrefs.current
    val c = MaterialTheme.colorScheme
    val oscuro = LocalOscuro.current
    val arte = est.arte?.let { if (prefs.extraccion % 2 == 0) it.vibrante else it.sombrio }
    // Con la estética de Doll: el visor rojo oscuro de siempre
    if (LocalDoll.current && (!prefs.reproductorColor || arte == null)) {
        return ColoresReproductor(VISOR_PANEL, FONDO_PANEL, TEXTO, BOTON, ROJO, FONDO_PANEL)
    }
    if (!prefs.reproductorColor || arte == null) {
        return ColoresReproductor(
            c.surfaceContainerHigh, c.surfaceContainer, c.onSurface, c.primary, c.onPrimary,
            if (prefs.fondoColorido) c.surfaceContainerHigh else c.surfaceContainerLow,
        )
    }
    val (tono, _) = tonoDe(arte)
    val panel = if (oscuro) arte else Color.hsv(tono, 0.30f, 0.80f)
    val contenido = if (panel.luminanciaBaja()) Color.White else Color.Black
    return ColoresReproductor(
        panel = panel,
        barra = panel.oscurecer(0.72f),
        contenido = contenido,
        boton = Color.hsv(tono, 0.07f, 0.96f),
        iconoBoton = arte.oscurecer(0.6f),
        fondo = if (prefs.fondoColorido) panel.oscurecer(0.4f) else c.surfaceContainerLow,
    )
}

/** «Artista · Álbum» (o lo que haya). */
private fun subtituloActual(est: EstadoVista) =
    listOfNotNull(est.artistaActual, est.albumActual).joinToString(" · ").ifEmpty { est.temaActual?.nombre ?: "" }

/** La barra de abajo con la que suena: tocarla (o arrastrarla para arriba) abre el reproductor. */
@Composable
fun MiniReproductor(
    app: EstadoApp, est: EstadoVista, onAbrir: () -> Unit, onArrastre: (Float) -> Unit, onSoltar: (Float) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val error by est.s.error.collectAsState()
    val col = coloresReproductor(est)
    val prefs = LocalPrefs.current
    val doll = LocalDoll.current
    Column(
        Modifier.fillMaxWidth().background(if (doll) NEGRO else c.surfaceContainer).then(if (doll) Modifier.background(VISOR_PANEL) else Modifier)
            .draggable(rememberDraggableState(onArrastre), Orientation.Vertical, onDragStopped = { v -> onSoltar(v) })
            .clickable(onClick = onAbrir)
            .marcaIntro(app.marcas, "mini"),
    ) {
        val f = if (est.duracion > 0) (est.posicion.toFloat() / est.duracion).coerceIn(0f, 1f) else 0f
        LinearProgressIndicator(
            progress = { f }, modifier = Modifier.fillMaxWidth().height(3.dp),
            color = if (doll && !prefs.reproductorColor) ROJO
            else if (prefs.reproductorColor && est.arte != null) col.panel.copy(alpha = 1f).let { if (LocalOscuro.current) Color.hsv(tonoDe(it).first, 0.45f, 0.95f) else it } else c.primary,
            trackColor = if (doll) Color(0xFF222222) else c.surfaceContainerHighest, gapSize = if (doll) 0.dp else 3.dp, drawStopIndicator = {},
        )
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().height(80.dp).padding(start = 16.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Caratula(est.temaActual?.uri, Modifier.size(40.dp).bordeDoll(), LocalFormaArte.current)
            Column(Modifier.weight(1f).padding(start = 16.dp, end = 12.dp)) {
                Text(
                    est.tituloActual, style = MaterialTheme.typography.bodyLarge, maxLines = 1,
                    color = if (doll) ROJO else c.onSurface,
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2000),
                )
                Text(
                    if (error != null) "Error: $error" else subtituloActual(est),
                    style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (error != null) c.error else c.onSurfaceVariant,
                )
            }
            if (doll && !prefs.reproductorColor) BotonDoll(
                if (est.sonando) "ПАУЗА" else "ИГРАТЬ", Modifier.size(width = 64.dp, height = 56.dp),
                icono = if (est.sonando) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            ) { est.s.alternar() }
            else Box(
                Modifier.size(56.dp).clip(RoundedCornerShape(16.dp))
                    .background(if (prefs.reproductorColor && est.arte != null) col.panel.oscurecer(0.85f) else c.primaryContainer)
                    .clickable { est.s.alternar() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (est.sonando) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    if (est.sonando) "Pausar" else "Reproducir",
                    tint = if (prefs.reproductorColor && est.arte != null) col.contenido else c.onPrimaryContainer,
                )
            }
        }
    }
}

/**
 * El reproductor (Reproduciendo ahora): la carátula grande, el panel con el color de la carátula,
 * la barra con el favorito y el título, y abajo «A continuación». Se cierra arrastrando para abajo.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Reproductor(
    app: EstadoApp, est: EstadoVista, onCerrar: () -> Unit, onArrastre: (Float) -> Unit, onSoltar: (Float) -> Unit,
) {
    val prefs = app.prefs
    val col = coloresReproductor(est)
    val s = est.s
    val letra by s.letra.collectAsState()
    var verLetra by remember { mutableStateOf(false) }
    var verAtras by remember { mutableStateOf(true) }
    val lista = rememberLazyListState()
    val arrastreAbierto by rememberUpdatedState(onArrastre)
    val soltar by rememberUpdatedState(onSoltar)
    var cerrando by remember { mutableStateOf(0f) }

    // Arrastrar para abajo con la lista arriba de todo cierra el reproductor (como una hoja)
    val anidado = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (cerrando > 0f && available.y < 0f) {
                    val usar = maxOf(available.y, -cerrando)
                    cerrando += usar
                    arrastreAbierto(usar)
                    return Offset(0f, usar)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y > 0f && source == NestedScrollSource.UserInput) {
                    cerrando += available.y
                    arrastreAbierto(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (cerrando > 0f) {
                    cerrando = 0f
                    soltar(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    val doll = LocalDoll.current
    var hayArte by remember(est.temaActual?.uri) { mutableStateOf(true) }
    val arte = @Composable { modifier: Modifier ->
        Box(modifier.clickable(remember { MutableInteractionSource() }, null) {
            if (letra != null && prefs.letras != 2) verLetra = !verLetra else verAtras = !verAtras
        }) {
            Caratula(
                est.temaActual?.uri, Modifier.fillMaxSize(), RectangleShape, if (prefs.arteAlta == 0) Caratulas.CHICA else Caratulas.GRANDE,
                fondoIcono = col.barra, alCargar = { hayArte = it != null },
            )
            // Sin carátula, la de D011 (como el visor de siempre)
            if (doll && !hayArte) androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(R.drawable.portada), null, Modifier.fillMaxSize().background(Color(0xFF050505)),
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
            )
            val l = letra
            if (l != null && prefs.letras == 1) LetraDosLineas(l, est.posicion, Modifier.align(Alignment.BottomCenter))
            AnimatedVisibility(verLetra && l != null && prefs.letras == 0, enter = fadeIn(), exit = fadeOut()) {
                if (l != null) VistaLetra(l, est.posicion, prefs) { s.irAPosicion(it) }
            }
            AnimatedVisibility(verAtras && !verLetra, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.padding(12.dp)) {
                Box(
                    Modifier.size(44.dp).clip(if (doll) RectangleShape else CircleShape)
                        .background(if (doll) FONDO_PANEL else Color.Black.copy(alpha = 0.45f)).bordeDoll().clickable(onClick = onCerrar),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver", tint = if (doll) ROJO else Color.White)
                }
            }
        }
    }

    val panel = @Composable {
        CompositionLocalProvider(LocalContentColor provides col.contenido) {
            Column {
                Controles(est, col, prefs)
                BarraTitulo(app, est, col, letra != null, verLetra) { verLetra = !verLetra }
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(if (doll) NEGRO else col.fondo)) {
        // Doll de fondo, apagada (se adivina detrás de la cola)
        if (doll && prefs.dollFondo) androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(R.drawable.fondo), null, Modifier.fillMaxSize(),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop, alpha = ALFA_FONDO,
        )
        val horizontal = maxWidth > maxHeight
        if (horizontal) {
            Row(Modifier.fillMaxSize()) {
                arte(Modifier.fillMaxHeight().aspectRatio(1f, matchHeightConstraintsFirst = true)
                    .draggable(rememberDraggableState { arrastreAbierto(it) }, Orientation.Vertical, onDragStopped = { soltar(it) }))
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Box(Modifier.background(col.panel).statusBarsPadding()) { panel() }
                    if (prefs.disenoReproductor == 0) Cola(app, est, col, Modifier.weight(1f).navigationBarsPadding())
                }
            }
        } else if (prefs.disenoReproductor == 1) {
            // Sin fila: la carátula y los controles, centrados
            Column(
                Modifier.fillMaxSize().background(col.panel).statusBarsPadding().navigationBarsPadding()
                    .draggable(rememberDraggableState { arrastreAbierto(it) }, Orientation.Vertical, onDragStopped = { soltar(it) }),
            ) {
                arte(Modifier.fillMaxWidth().aspectRatio(1f))
                Spacer(Modifier.weight(1f))
                panel()
            }
        } else {
            LazyColumn(state = lista, modifier = Modifier.fillMaxSize().nestedScroll(anidado), contentPadding = PaddingValues(bottom = 24.dp)) {
                item(key = "_arte") {
                    Column(Modifier.background(col.panel)) {
                        Spacer(Modifier.statusBarsPadding())
                        if (doll) CabeceraDoll(">> SYSTEM_LOG // AUDIO_STREAM_OUTPUT", Modifier.padding(start = 64.dp, top = 4.dp, bottom = 4.dp))
                        arte(Modifier.fillMaxWidth().aspectRatio(1f))
                        if (doll) Barras(est.sonando, Modifier.fillMaxWidth().height(44.dp).border(1.dp, BORDE))
                    }
                }
                stickyHeader(key = "_panel") {
                    Box(Modifier.background(col.panel)) {
                        // Pegado arriba (al desplazar la cola) deja lugar a la barra de estado
                        if (lista.firstVisibleItemIndex >= 1) Spacer(Modifier.statusBarsPadding())
                        Column(if (lista.firstVisibleItemIndex >= 1) Modifier.statusBarsPadding() else Modifier) { panel() }
                    }
                }
                colaItems(app, est, col)
                item(key = "_fin") {
                    Column {
                        if (doll) Advertencia(Modifier.padding(top = 12.dp))
                        Spacer(Modifier.navigationBarsPadding())
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Controles(est: EstadoVista, col: ColoresReproductor, prefs: Prefs) {
    if (LocalDoll.current && !prefs.reproductorColor) { ControlesDoll(est, col, prefs); return }
    val s = est.s
    var arrastre by remember { mutableStateOf<Float?>(null) }
    val pos = arrastre?.let { (it * est.duracion).toLong() } ?: est.posicion
    Column(Modifier.fillMaxWidth().background(col.panel).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(Indice.duracionLarga(pos), style = MaterialTheme.typography.labelLarge, modifier = Modifier.widthIn(min = 44.dp))
            Slider(
                value = if (est.duracion > 0) (pos.toFloat() / est.duracion).coerceIn(0f, 1f) else 0f,
                onValueChange = { arrastre = it },
                onValueChangeFinished = {
                    arrastre?.let { if (est.duracion > 0) s.irAPosicion((it * est.duracion).toLong()) }
                    arrastre = null
                },
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                thumb = { Box(Modifier.size(width = 4.dp, height = 24.dp).clip(RoundedCornerShape(2.dp)).background(col.contenido)) },
                track = { st ->
                    val color = col.contenido
                    Canvas(Modifier.fillMaxWidth().height(24.dp)) {
                        val f = st.value.coerceIn(0f, 1f)
                        val x = f * size.width
                        val hueco = 6.dp.toPx()
                        val gruesa = 4.dp.toPx()
                        val fina = 2.dp.toPx()
                        val y = size.height / 2
                        if (x - hueco > 0f) drawRoundRect(color, Offset(0f, y - gruesa / 2), Size(x - hueco, gruesa), CornerRadius(gruesa / 2))
                        if (x + hueco < size.width) drawRoundRect(color.copy(alpha = 0.45f), Offset(x + hueco, y - fina / 2), Size(size.width - x - hueco, fina), CornerRadius(fina / 2))
                    }
                },
                colors = SliderDefaults.colors(),
            )
            Text(
                if (prefs.tiempoRestante && est.duracion > 0) "-" + Indice.duracionLarga(est.duracion - pos) else Indice.duracionLarga(est.duracion),
                style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.End,
                modifier = Modifier.widthIn(min = 44.dp).clip(RoundedCornerShape(8.dp)).clickable { prefs.tiempoRestante = !prefs.tiempoRestante }.padding(4.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            val (iconoRep, textoRep) = when (est.repetir) {
                Player.REPEAT_MODE_ALL -> Icons.Filled.Repeat to "Modo de repetición: Todo"
                Player.REPEAT_MODE_ONE -> Icons.Filled.RepeatOne to "Modo de repetición: Una"
                else -> Icons.Filled.Repeat to "Modo de repetición: Apagado"
            }
            val apagado = col.contenido.copy(alpha = 0.45f)
            IconButton(onClick = s::cambiarRepetir, modifier = Modifier.size(56.dp)) {
                Icon(iconoRep, textoRep, Modifier.size(28.dp), tint = if (est.repetir == Player.REPEAT_MODE_OFF) apagado else col.contenido)
            }
            IconButton(onClick = { s.anterior() }, modifier = Modifier.size(56.dp)) { Icon(Icons.Filled.SkipPrevious, "Anterior", Modifier.size(32.dp)) }
            Box(
                Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(col.boton).clickable { s.alternar() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (est.sonando) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    if (est.sonando) "Pausar" else "Reproducir", Modifier.size(32.dp), tint = col.iconoBoton,
                )
            }
            IconButton(onClick = { s.siguiente() }, modifier = Modifier.size(56.dp)) { Icon(Icons.Filled.SkipNext, "Siguiente", Modifier.size(32.dp)) }
            IconButton(onClick = s::cambiarAleatorio, modifier = Modifier.size(56.dp)) {
                Icon(
                    Icons.Filled.Shuffle, if (est.aleatorio) "Modo aleatorio: Encendido" else "Modo aleatorio: Apagado",
                    Modifier.size(28.dp), tint = if (est.aleatorio) col.contenido else apagado,
                )
            }
        }
    }
}

/** La barra con ♡, el título que se desplaza solo y ⋮. */
@Composable
private fun BarraTitulo(app: EstadoApp, est: EstadoVista, col: ColoresReproductor, hayLetra: Boolean, verLetra: Boolean, alternarLetra: () -> Unit) {
    val s = est.s
    val listas by Listas.listas.collectAsState()
    val c = est.cancionActual
    val favorito = remember(listas, c) { Listas.esFavorito(c?.uri) }
    val temporizador by s.temporizador.collectAsState()
    Row(
        Modifier.fillMaxWidth().height(80.dp).background(col.barra).padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(72.dp), contentAlignment = Alignment.Center) {
            IconButton(onClick = { if (c != null) Listas.alternarFavorito(c) else app.aviso("Solo las canciones de la biblioteca van a Favoritos.") }) {
                Icon(
                    if (favorito) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    if (favorito) "Eliminar reproducción actual de favoritos" else "Añadir reproducción actual a favoritos",
                )
            }
        }
        Column(Modifier.weight(1f)) {
            val doll = LocalDoll.current
            Text(
                if (doll) "ТРЕК: " + est.tituloActual else est.tituloActual, style = MaterialTheme.typography.titleMedium, fontSize = if (doll) 16.sp else 18.sp, maxLines = 1,
                color = if (doll && !app.prefs.reproductorColor) ROJO else LocalContentColor.current, fontWeight = if (doll) FontWeight.Bold else null,
                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1500),
            )
            Text(
                if (doll) "ИСП.: " + subtituloActual(est) else subtituloActual(est), style = MaterialTheme.typography.bodyMedium, maxLines = 1,
                overflow = TextOverflow.Ellipsis, color = LocalContentColor.current.copy(alpha = 0.8f),
            )
        }
        BotonMas({
            menu {
                item("Limpiar fila", Icons.Filled.Clear) { s.vaciar() }
                item("Guardar cola como lista de reproducción", Icons.Filled.AddBox) {
                    app.dialogo = Dialogo.NuevaLista(est.filas.map { Listas.entrada(it.tema) })
                }
                item(if (temporizador != null) "Temporizador de sueño (activo)" else "Temporizador de sueño", Icons.Filled.Timer) { app.dialogo = Dialogo.Temporizador }
                item("Velocidad y tono", Icons.Filled.Speed) { app.dialogo = Dialogo.Velocidad }
                if (hayLetra && app.prefs.letras == 0) item(if (verLetra) "Cerrar letra" else "Letra", Icons.Filled.Lyrics) { alternarLetra() }
                item("Detener", Icons.Filled.Stop) { s.detener() }
                division()
                item("Eliminar de la fila", Icons.Filled.Remove) { s.quitar(listOf(est.indice)) }
                if (c != null) {
                    item("Reproducir siguiente", Icons.Filled.ChevronRight) { app.reproducirSiguiente(listOf(c)) }
                    item("Añadir a la fila", Icons.Filled.Add) { app.aLaFila(listOf(c)) }
                    item("Añadir a lista de reproducción", Icons.AutoMirrored.Filled.PlaylistAdd) { app.aLista(listOf(c)) }
                }
                item("Compartir", Icons.Filled.Share) { est.temaActual?.let { app.compartirUris(listOf(android.net.Uri.parse(it.uri)), c?.mime) } }
                division()
                if (c != null) {
                    for (a in c.artistas) item("Ver artista “$a”", Icons.Filled.Person) { app.verArtista(a) }
                    if (c.album != null) item("Ver álbum “${c.album}”", Icons.Filled.Album) { app.verAlbum(c) }
                    item("Detalles", Icons.Filled.Info) { app.dialogo = Dialogo.Detalles(c) }
                }
            }
        }, tinte = col.contenido)
    }
}

/** «A continuación · 23 pistas · 01:34:43» y las que siguen (en horizontal, en su propia lista). */
@Composable
private fun Cola(app: EstadoApp, est: EstadoVista, col: ColoresReproductor, modifier: Modifier) {
    LazyColumn(modifier.fillMaxWidth()) { colaItems(app, est, col) }
}

private fun androidx.compose.foundation.lazy.LazyListScope.colaItems(app: EstadoApp, est: EstadoVista, col: ColoresReproductor) {
    val siguientes = est.siguientes
    item(key = "_cabeza_cola") {
        val total = siguientes.sumOf { i -> est.filas.getOrNull(i)?.tema?.let(Biblioteca::buscarTema)?.duracion ?: 0L }
        val doll = LocalDoll.current
        Text(
            (if (doll) "ОЧЕРЕДЬ · ${siguientes.size} треков" else "A continuación · " + Indice.pistas(siguientes.size)) +
                (if (total > 0) " · " + Indice.duracionLarga(total) else ""),
            style = MaterialTheme.typography.labelLarge, fontWeight = if (doll) FontWeight.Bold else FontWeight.SemiBold,
            color = if (doll) ROJO else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth().background(col.fondo).padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 12.dp),
        )
    }
    itemsIndexed(siguientes.map { est.filas[it] }, key = { _, f -> f.clave }) { n, f ->
        FilaCola(app, est, f, n, col)
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun androidx.compose.foundation.lazy.LazyItemScope.FilaCola(app: EstadoApp, est: EstadoVista, f: Fila, n: Int, col: ColoresReproductor) {
    val s = est.s
    val prefs = app.prefs
    val arrastre = LocalArrastreCola.current
    val alto = with(LocalDensity.current) { ALTO_FILA.toPx() }
    fun indice() = est.filas.indexOfFirst { it.clave == f.clave }
    val contexto = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(f.tema.uri) { Etiquetas.asegurar(contexto, f.tema.uri) }
    val c = Biblioteca.buscarTema(f.tema)
    val datos = Etiquetas.leidas[f.tema.uri]
    val titulo = c?.tituloVisible ?: datos?.titulo ?: f.tema.nombre
    // Varios artistas se unen con el «Separador de metadatos» (solo en la cola, como en Phocid)
    val artista = c?.artistas?.takeIf { it.isNotEmpty() }?.joinToString(prefs.separador) ?: datos?.artista
    val subtitulo = listOfNotNull(artista, c?.album).joinToString(" · ").ifEmpty { f.tema.nombre }
    val fila = @Composable {
        Row(
            Modifier.fillMaxWidth().height(ALTO_FILA).background(col.fondo).clickable { s.tocar(indice()) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.width(32.dp).fillMaxHeight()
                    .manija(arrastre, f.clave, alto, ::indice, { est.filas.size }) { de, a -> s.mover(de, a) },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.DragHandle, "Mover", Modifier.size(20.dp), tint = if (LocalDoll.current) Color(0xFF884455) else MaterialTheme.colorScheme.onSurfaceVariant) }
            Box(Modifier.width(40.dp), contentAlignment = Alignment.Center) {
                Text("${n + 1}", style = MaterialTheme.typography.bodyLarge, color = if (LocalDoll.current) ROJO else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(Modifier.weight(1f)) {
                Text(titulo, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                Text(subtitulo, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            BotonMas({
                menu {
                    item("Eliminar de la fila", Icons.Filled.Remove) { s.quitar(listOf(indice())) }
                    item("Reproducir siguiente", Icons.Filled.ChevronRight) {
                        val i = indice()
                        if (i >= 0 && !est.aleatorio) s.mover(i, (if (i > est.indice) est.indice + 1 else est.indice).coerceIn(0, est.filas.size - 1))
                        else if (i >= 0) { s.quitar(listOf(i)); s.reproducirDespues(listOf(f.tema)) }
                    }
                    if (c != null) item("Añadir a lista de reproducción", Icons.AutoMirrored.Filled.PlaylistAdd) { app.aLista(listOf(c)) }
                    item("Compartir", Icons.Filled.Share) { app.compartirUris(listOf(android.net.Uri.parse(f.tema.uri)), c?.mime) }
                    if (c != null) {
                        item("Borrar del disco…", Icons.Filled.DeleteForever) { app.acciones.borrarDelDisco(listOf(c)) }
                        division()
                        for (a in c.artistas) item("Ver artista “$a”", Icons.Filled.Person) { app.verArtista(a) }
                        if (c.album != null) item("Ver álbum “${c.album}”", Icons.Filled.Album) { app.verAlbum(c) }
                        item("Detalles", Icons.Filled.Info) { app.dialogo = Dialogo.Detalles(c) }
                    }
                }
            }, Modifier.padding(end = 4.dp))
        }
    }
    val mod = Modifier.arrastrada(arrastre, f.clave).then(if (arrastre.clave == f.clave) Modifier else Modifier.animateItem())
    if (prefs.deslizarQuitar) {
        val estado = rememberSwipeToDismissBoxState(
            confirmValueChange = { v -> if (v != SwipeToDismissBoxValue.Settled) s.quitar(listOf(indice())); v != SwipeToDismissBoxValue.Settled },
            positionalThreshold = { it * (0.5f * prefs.umbral).coerceIn(0.1f, 0.9f) },
        )
        SwipeToDismissBox(estado, backgroundContent = { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer)) }, modifier = mod) { fila() }
    } else {
        Box(mod) { fila() }
    }
}

val LocalArrastreCola = androidx.compose.runtime.staticCompositionLocalOf { Arrastre() }

// --------------------------------------------------------------------------- letra

@Composable
private fun VistaLetra(l: Letra, posicion: Long, prefs: Prefs, irA: (Long) -> Unit) {
    val actual = l.indice(posicion)
    val lista = rememberLazyListState()
    LaunchedEffect(actual) {
        if (prefs.letraAutomatica && actual >= 0) lista.animateScrollToItem(maxOf(0, actual - 2))
    }
    LazyColumn(
        state = lista,
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)),
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(l.lineas) { i, linea ->
            val esta = i == actual
            Text(
                linea.texto.ifEmpty { "♪" },
                color = if (!l.sincronizada || esta) Color.White else Color.White.copy(alpha = 0.5f),
                fontSize = (if (esta) 22 else 18).sp * prefs.escalaLetra, fontWeight = if (esta) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier.fillMaxWidth().then(
                    if (linea.ms != null) Modifier.clickable { irA(linea.ms) } else Modifier
                ),
            )
        }
    }
}

/** «Dos líneas»: la línea que suena y la que sigue, abajo de la carátula. */
@Composable
private fun LetraDosLineas(l: Letra, posicion: Long, modifier: Modifier) {
    if (!l.sincronizada) return
    val i = l.indice(posicion)
    val prefs = LocalPrefs.current
    Column(modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(l.lineas.getOrNull(i)?.texto ?: "", color = Color.White, fontSize = 18.sp * prefs.escalaLetra, fontWeight = FontWeight.Bold, maxLines = 2)
        Text(l.lineas.getOrNull(i + 1)?.texto ?: "", color = Color.White.copy(alpha = 0.6f), fontSize = 16.sp * prefs.escalaLetra, maxLines = 2)
    }
}

/**
 * Los controles con la estética de Doll: el estado en ruso como el visor de la PC, la barra roja y
 * los botones de siempre (↻, ПРЕД, ИГРАТЬ/ПАУЗА, СЛЕД, СЛУЧ) con su ícono.
 */
@Composable
private fun ControlesDoll(est: EstadoVista, col: ColoresReproductor, prefs: Prefs) {
    val s = est.s
    val error by s.error.collectAsState()
    val detenido by s.detenido.collectAsState()
    var arrastre by remember { mutableStateOf<Float?>(null) }
    val pos = arrastre?.let { (it * est.duracion).toLong() } ?: est.posicion
    Column(Modifier.fillMaxWidth().background(col.panel).border(1.dp, ROJO).padding(horizontal = 12.dp, vertical = 8.dp)) {
        val (estado, color) = when {
            error != null -> "ОШИБКА" to ROJO
            est.sonando -> "ИГРАЕТ" to Color(0xFFFF3333)
            detenido -> "РЕЖИМ ОЖИДАНИЯ" to GRIS
            else -> "ПРИОСТАНОВЛЕНО" to Color(0xFFFFAA00)
        }
        var extras = ""
        if (est.filas.size > 1) extras += " ${est.indice + 1}/${est.filas.size}"
        if (est.aleatorio) extras += " ⤨"
        if (est.repetir != Player.REPEAT_MODE_OFF) extras += " ↻" + if (est.repetir == Player.REPEAT_MODE_ONE) "1" else ""
        Text("Статус: [$estado]$extras", color = color, fontFamily = Mono, fontSize = 13.sp, maxLines = 1)
        Text(
            if (error != null) "ERR: $error" else "SOLVER: ACTIVE_NODE_OK", color = if (error != null) ROJO else TENUE,
            fontFamily = Mono, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(Indice.duracionLarga(pos), color = TEXTO, fontFamily = Mono, fontSize = 13.sp)
            BarraDoll(
                fraccion = if (est.duracion > 0) (pos.toFloat() / est.duracion).coerceIn(0f, 1f) else 0f,
                onMover = { arrastre = it },
                onSoltar = {
                    if (est.duracion > 0) s.irAPosicion((it * est.duracion).toLong())
                    arrastre = null
                },
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp), grosor = 4.dp,
            )
            Text(
                if (prefs.tiempoRestante && est.duracion > 0) "-" + Indice.duracionLarga(est.duracion - pos) else Indice.duracionLarga(est.duracion),
                color = TEXTO, fontFamily = Mono, fontSize = 13.sp,
                modifier = Modifier.clickable { prefs.tiempoRestante = !prefs.tiempoRestante }.padding(4.dp),
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val m = Modifier.weight(1f).height(60.dp)
            val repetir = when (est.repetir) {
                Player.REPEAT_MODE_ALL -> "↻ ВСЕ"
                Player.REPEAT_MODE_ONE -> "↻ ОДИН"
                else -> "↻ ВЫКЛ"
            }
            BotonDoll(
                repetir, m, icono = if (est.repetir == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                marcado = est.repetir != Player.REPEAT_MODE_OFF, onClick = s::cambiarRepetir,
            )
            BotonDoll("ПРЕД", m, icono = Icons.Filled.SkipPrevious) { s.anterior() }
            BotonDoll(
                if (est.sonando) "ПАУЗА" else "ИГРАТЬ", m.weight(1.2f),
                icono = if (est.sonando) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            ) { s.alternar() }
            BotonDoll("СЛЕД", m, icono = Icons.Filled.SkipNext) { s.siguiente() }
            BotonDoll("СЛУЧ", m, icono = Icons.Filled.Shuffle, marcado = est.aleatorio, onClick = s::cambiarAleatorio)
        }
    }
}
