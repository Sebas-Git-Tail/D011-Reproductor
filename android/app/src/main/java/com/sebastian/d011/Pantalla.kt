package com.sebastian.d011

import android.graphics.BitmapFactory
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.media3.common.C
import androidx.media3.common.Player
import kotlinx.coroutines.flow.first

// --- Colores (estética Doll / Murder Drones), los mismos de la versión de PC ---
val NEGRO = Color(0xFF0A0A0A)
val ROJO = Color(0xFFFF0033)
val ROJO_OSCURO = Color(0xFF330008)
val TEXTO = Color(0xFFE0E0E0)
internal val BORDE = Color(0xFF3A0010)
internal val BOTON = Color(0xFF1C1C1C)
internal val FONDO_VISOR = Color(0xFF050002)
// Imagen de fondo (imagenes/fondo.*): opacidad con la que se dibuja, y los fondos de los
// paneles grandes, apenas transparentes para que se adivine detrás sin molestar al leer
internal const val ALFA_FONDO = 0.22f
internal val FONDO_PANEL = FONDO_VISOR.copy(alpha = 0.82f)
internal val VISOR_PANEL = ROJO_OSCURO.copy(alpha = 0.82f)
internal val GRIS = Color(0xFF888888)
internal val Mono = FontFamily.Monospace

private val esquema = darkColorScheme(
    primary = ROJO,
    onPrimary = Color.White,
    background = NEGRO,
    surface = Color(0xFF111111),
    onSurface = TEXTO,
    surfaceContainer = Color(0xFF111111),
    surfaceContainerHigh = Color(0xFF111111),
    onSurfaceVariant = TEXTO,
)

/** Una fila de la lista. La clave no cambia al reordenar (sirve para arrastrar y para elegir varias). */
data class Fila(val tema: Tema, val clave: Long)

/** Lo que muestra la pantalla, copiado del reproductor cada vez que cambia algo. */
class EstadoVista(val s: ServicioReproduccion) {
    var filas by mutableStateOf(emptyList<Fila>())
    var indice by mutableIntStateOf(0)
    var sonando by mutableStateOf(false)
    var duracion by mutableLongStateOf(0L)
    var posicion by mutableLongStateOf(0L)
    var titulo by mutableStateOf<String?>(null)
    var artista by mutableStateOf<String?>(null)
    var portada by mutableStateOf<ImageBitmap?>(null)
    var aleatorio by mutableStateOf(false)
    var repetir by mutableIntStateOf(Player.REPEAT_MODE_OFF)
    private var datosPortada: ByteArray? = null

    val oyente = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) =
            refrescar(events.contains(Player.EVENT_TIMELINE_CHANGED))
    }

    fun refrescar(lista: Boolean = true) {
        val p = s.player
        if (lista) {
            val vistas = HashSet<Long>()
            filas = (0 until p.mediaItemCount).map { i ->
                val item = p.getMediaItemAt(i)
                var clave = System.identityHashCode(item).toLong()
                while (!vistas.add(clave)) clave += 1L shl 32
                Fila(ServicioReproduccion.temaDe(item), clave)
            }
        }
        indice = if (p.mediaItemCount > 0) p.currentMediaItemIndex else 0
        sonando = p.isPlaying
        duracion = p.duration.let { if (it == C.TIME_UNSET || it < 0) 0 else it }
        posicion = p.currentPosition
        val m = p.mediaMetadata
        titulo = m.title?.toString()?.trim()?.ifEmpty { null }
        artista = (m.artist ?: m.albumArtist)?.toString()?.trim()?.ifEmpty { null }
        val datos = m.artworkData
        if (datos !== datosPortada) {
            datosPortada = datos
            portada = datos?.let(::decodificar)
        }
        aleatorio = p.shuffleModeEnabled
        repetir = p.repeatMode
    }

    private fun decodificar(datos: ByteArray): ImageBitmap? = try {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(datos, 0, datos.size, o)
        var muestra = 1
        while (maxOf(o.outWidth, o.outHeight) / muestra > 800) muestra *= 2
        BitmapFactory.decodeByteArray(datos, 0, datos.size, BitmapFactory.Options().apply { inSampleSize = muestra })
            ?.asImageBitmap()
    } catch (e: Exception) {
        null
    }

    val nombreActual get() = filas.getOrNull(indice)?.tema?.nombre ?: ""
}

/** Lo que la pantalla le pide a la actividad (selectores de Android, actualización). */
interface Acciones {
    fun abrir(archivos: Boolean, agregar: Boolean)
    fun pedirPermisoMusica()
    fun volverABuscar()
    fun buscarActualizacion()
    fun actualizar()
}

class EstadoActualizacion {
    var disponible by mutableStateOf<Actualizador.Disponible?>(null)
    var texto by mutableStateOf("")
    var progreso by mutableStateOf<Float?>(null)
    var ocupado by mutableStateOf(false)
}

private data class Aviso(val titulo: String, val texto: String)

@Composable
fun Aplicacion(ajustes: Ajustes, actualizacion: EstadoActualizacion, acciones: Acciones) {
    MaterialTheme(colorScheme = esquema) {
        val servicio by ServicioReproduccion.activo.collectAsState()
        Box(Modifier.fillMaxSize().background(NEGRO)) {
            // Doll de fondo, apagada para que no compita con los textos ni con las carátulas
            Image(
                painterResource(R.drawable.fondo), null, Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop, alpha = ALFA_FONDO,
            )
            Box(Modifier.fillMaxSize().systemBarsPadding()) {
                val s = servicio
                if (s == null) Cabecera(null) else Pantalla(s, ajustes, actualizacion, acciones)
            }
        }
    }
}

@Composable
private fun Pantalla(s: ServicioReproduccion, ajustes: Ajustes, actualizacion: EstadoActualizacion, acciones: Acciones) {
    val est = remember(s) { EstadoVista(s) }
    DisposableEffect(s) {
        est.refrescar()
        s.player.addListener(est.oyente)
        onDispose { s.player.removeListener(est.oyente) }
    }
    // La posición no tiene evento: se lee 4 veces por segundo (solo mientras se dibuja la pantalla)
    LaunchedEffect(est) {
        var ultimo = 0L
        while (true) {
            val ahora = withFrameMillis { it }
            if (ahora - ultimo >= 250) {
                ultimo = ahora
                est.posicion = s.player.currentPosition
                if (est.duracion == 0L) est.refrescar(lista = false)
            }
        }
    }
    val error by s.error.collectAsState()
    val detenido by s.detenido.collectAsState()

    var listaVisible by remember { mutableStateOf(ajustes.listaVisible) }
    var volumen by remember { mutableIntStateOf(ajustes.volumen) }
    var arrastre by remember { mutableStateOf<Float?>(null) }       // mientras se arrastra la barra
    var aviso by remember { mutableStateOf<Aviso?>(null) }
    var seleccion by remember { mutableStateOf(emptySet<Long>()) }
    var acercaDe by remember { mutableStateOf(false) }
    var pestana by remember { mutableIntStateOf(ajustes.pestana) }
    var panelGrande by remember { mutableStateOf(ajustes.panelGrande) }
    var busqueda by remember { mutableStateOf("") }
    var escribiendo by remember { mutableStateOf(false) }          // con el buscador activo no hay atajos
    var verOcultas by remember { mutableStateOf(false) }
    var ocultarDe by remember { mutableStateOf<String?>(null) }      // carpeta del diálogo «Ocultar»
    // La introducción de Doll: sola la primera vez (también al actualizar), después desde ⋮
    val marcas = remember { MarcasIntro() }
    var intro by remember { mutableStateOf(!ajustes.introVista) }

    fun cambiarLista() {
        listaVisible = !listaVisible
        ajustes.listaVisible = listaVisible
        if (!listaVisible) seleccion = emptySet()
    }
    fun ponerVolumen(v: Int) {
        volumen = v.coerceIn(0, 100)
        s.ponerVolumen(volumen)
    }
    fun quitarElegidos() {
        if (seleccion.isEmpty()) return
        val indices = est.filas.withIndex().filter { it.value.clave in seleccion }.map { it.index }
        seleccion = emptySet()
        s.quitar(indices)
    }
    // Los avisos de la versión de PC cuando no hay nada cargado
    fun reproducir() { if (!s.reproducir()) aviso = Aviso("Предупреждение!", "Сначала загрузите трек.") }
    fun pausar() { if (!s.pausar()) aviso = Aviso("внимание", "Очередь пуста.") }
    fun detener() { if (!s.detener()) aviso = Aviso("Ошибка [!]", "Нечего останавливать.") }
    fun siguiente() { if (!s.siguiente()) aviso = Aviso("внимание!", "Репертуар пуст. Загрузите треки.") }
    fun anterior() { if (!s.anterior()) aviso = Aviso("Предупреждение!", "[!] ПЛЕЙЛИСТ ПУСТ.") }

    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { foco.requestFocus() }

    val posicionMostrada = arrastre?.let { (it * est.duracion).toLong() } ?: est.posicion

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .focusRequester(foco)
            .focusable()
            // Las mismas teclas que en la PC (teclado Bluetooth, Chromebook)
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown || escribiendo || intro) return@onPreviewKeyEvent false
                when (e.key) {
                    Key.Spacebar -> s.alternar()
                    Key.DirectionLeft -> if (e.isCtrlPressed) s.anterior() else s.saltar(-ServicioReproduccion.SALTO_MS)
                    Key.DirectionRight -> if (e.isCtrlPressed) s.siguiente() else s.saltar(ServicioReproduccion.SALTO_MS)
                    Key.DirectionUp -> ponerVolumen(volumen + 5)
                    Key.DirectionDown -> ponerVolumen(volumen - 5)
                    Key.L -> cambiarLista()
                    Key.S -> s.cambiarAleatorio()
                    Key.R -> s.cambiarRepetir()
                    Key.O -> if (e.isCtrlPressed) acciones.abrir(archivos = true, agregar = false) else return@onPreviewKeyEvent false
                    Key.Delete, Key.Backspace -> quitarElegidos()
                    else -> return@onPreviewKeyEvent false
                }
                true
            },
    ) {
        val horizontal = maxWidth > maxHeight && maxWidth >= 560.dp
        Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp)) {
            AvisoActualizacion(actualizacion, acciones)
            Cabecera(acciones, onAcercaDe = { acercaDe = true }, onOcultas = { verOcultas = true }, onIntro = { intro = true }, marcas = marcas)
            Spacer(Modifier.height(8.dp))

            val visor = @Composable { compacto: Boolean, modifier: Modifier ->
                Visor(est, error, detenido, posicionMostrada, compacto, modifier)
            }
            val barra = @Composable {
                BarraDoll(
                    fraccion = if (est.duracion > 0) posicionMostrada.toFloat() / est.duracion else 0f,
                    onMover = { arrastre = it },
                    onSoltar = {
                        if (est.duracion > 0) s.irAPosicion((it * est.duracion).toLong())
                        arrastre = null
                    },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).marcaIntro(marcas, "barra"),
                    grosor = 4.dp,
                )
            }
            val botones = @Composable {
                Controles(
                    onAnterior = ::anterior, onReproducir = ::reproducir, onPausar = ::pausar,
                    onDetener = ::detener, onSiguiente = ::siguiente, acciones = acciones, marcas = marcas,
                )
            }
            val controles = @Composable {
                botones()
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BotonDoll("≡ СПИСОК", Modifier.weight(1f).height(38.dp).marcaIntro(marcas, "lista"), marcado = listaVisible, chico = true, onClick = ::cambiarLista)
                    BotonDoll("⤨ СЛУЧ", Modifier.weight(1f).height(38.dp).marcaIntro(marcas, "aleatorio"), marcado = est.aleatorio, chico = true, onClick = s::cambiarAleatorio)
                    val repetir = when (est.repetir) {
                        Player.REPEAT_MODE_ALL -> "↻ ВСЕ"
                        Player.REPEAT_MODE_ONE -> "↻ ОДИН"
                        else -> "↻ ВЫКЛ"
                    }
                    BotonDoll(repetir, Modifier.weight(1f).height(38.dp).marcaIntro(marcas, "repetir"), marcado = est.repetir != Player.REPEAT_MODE_OFF, chico = true, onClick = s::cambiarRepetir)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp).marcaIntro(marcas, "volumen")) {
                    Text("◁))", color = TEXTO, fontFamily = Mono, fontSize = 15.sp)
                    BarraDoll(
                        fraccion = volumen / 100f,
                        onMover = { ponerVolumen((it * 100).toInt()) },
                        onSoltar = { ponerVolumen((it * 100).toInt()) },
                        modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                        grosor = 6.dp,
                    )
                    Text("$volumen", color = ROJO, fontFamily = Mono, fontSize = 14.sp, modifier = Modifier.width(34.dp))
                }
            }
            val lista = @Composable { modifier: Modifier, permitirGrande: Boolean ->
                Panel(
                    est = est, acciones = acciones, pestana = pestana,
                    onPestana = { pestana = it; ajustes.pestana = it; seleccion = emptySet() },
                    grande = panelGrande && permitirGrande,
                    onGrande = if (permitirGrande) ({ panelGrande = !panelGrande; ajustes.panelGrande = panelGrande }) else null,
                    busqueda = busqueda, onBusqueda = { busqueda = it }, onEscribiendo = { escribiendo = it },
                    seleccion = seleccion, onSeleccion = { seleccion = it }, onQuitar = ::quitarElegidos,
                    onOcultar = { ocultarDe = it }, modifier = modifier.marcaIntro(marcas, "panel"),
                )
            }

            if (horizontal) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(Modifier.weight(1f)) {
                        visor(true, Modifier)       // en horizontal no hay alto para la carátula grande
                        barra()
                    }
                    Column(Modifier.weight(1f)) {
                        controles()
                        if (listaVisible) lista(Modifier.weight(1f).padding(top = 6.dp), false)
                        else Spacer(Modifier.weight(1f))
                    }
                }
            } else if (listaVisible && panelGrande) {
                // Panel agrandado: el visor en una línea y solo los botones principales
                MiniVisor(est, error, detenido, posicionMostrada)
                barra()
                botones()
                lista(Modifier.weight(1f).padding(top = 6.dp), true)
            } else {
                visor(listaVisible, if (listaVisible) Modifier else Modifier.weight(1f))
                barra()
                controles()
                if (listaVisible) lista(Modifier.weight(1f).padding(top = 6.dp), true)
            }
            // «/!\» y no «⚠»: el ⚠ sale como emoji amarillo
            Text(
                "[ /!\\ WARNING: PROTOCOL OVERRIDE ENGAGED ]",
                color = ROJO, fontFamily = Mono, fontSize = 10.sp, fontStyle = FontStyle.Italic,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
        }
        if (intro) Intro(marcas) {
            intro = false
            ajustes.introVista = true
            foco.requestFocus()
        }
    }

    aviso?.let { a ->
        AlertDialog(
            onDismissRequest = { aviso = null },
            confirmButton = { TextButton(onClick = { aviso = null }) { Text("OK", color = ROJO, fontFamily = Mono) } },
            title = { Text(a.titulo, color = ROJO, fontFamily = Mono, fontWeight = FontWeight.Bold) },
            text = { Text(a.texto, color = TEXTO, fontFamily = Mono) },
            modifier = Modifier.border(1.dp, ROJO, MaterialTheme.shapes.extraLarge),
        )
    }
    if (verOcultas) DialogoOcultas { verOcultas = false }
    ocultarDe?.let { carpeta -> DialogoOcultar(carpeta) { ocultarDe = null } }
    if (acercaDe) {
        AlertDialog(
            onDismissRequest = { acercaDe = false },
            confirmButton = { TextButton(onClick = { acercaDe = false }) { Text("OK", color = ROJO, fontFamily = Mono) } },
            title = { Text("D011 ${BuildConfig.VERSION_NAME}", color = ROJO, fontFamily = Mono, fontWeight = FontWeight.Bold) },
            text = {
                // El mismo texto que el «Acerca de» de la PC (CREDITOS en reproductor.py)
                Text(
                    "Este es un proyecto creado únicamente por diversión; el personaje y las imágenes son " +
                        "propiedad de sus respectivos artistas:\n\n" +
                        "Logo: Glitch Productions\n" +
                        "Imagen de interfaz: dummblyx\n" +
                        "Ícono: pin de destructorrobo\n\n" +
                        "*Nota: no tenemos nada que ver con Glitch Productions.",
                    color = TEXTO, fontFamily = Mono, fontSize = 13.sp,
                )
            },
            modifier = Modifier.border(1.dp, ROJO, MaterialTheme.shapes.extraLarge),
        )
    }
}

// ------------------------------------------------------------------- partes de la pantalla

@Composable
private fun Cabecera(
    acciones: Acciones?, onAcercaDe: () -> Unit = {}, onOcultas: () -> Unit = {}, onIntro: () -> Unit = {},
    marcas: MarcasIntro? = null,
) {
    Box(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("[ СИСТЕМА: D011.Mp3 ]", color = ROJO, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("ПРИВЕТ - Absolute Solver Audio Core", color = GRIS, fontFamily = Mono, fontSize = 11.sp)
        }
        if (acciones != null) {
            var abierto by remember { mutableStateOf(false) }
            Box(Modifier.align(Alignment.CenterEnd)) {
                Text(
                    "⋮", color = ROJO, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                    modifier = (if (marcas != null) Modifier.marcaIntro(marcas, "menu") else Modifier)
                        .clickable { abierto = true }.padding(horizontal = 8.dp, vertical = 2.dp),
                )
                DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }, modifier = Modifier.border(1.dp, ROJO)) {
                    ItemMenu("Carpetas ocultas…") { abierto = false; onOcultas() }
                    ItemMenu("Volver a buscar música") { abierto = false; acciones.volverABuscar() }
                    HorizontalDivider(color = BORDE)
                    ItemMenu("Buscar actualizaciones") { abierto = false; acciones.buscarActualizacion() }
                    ItemMenu("Ver la introducción") { abierto = false; onIntro() }
                    ItemMenu("Acerca de D011") { abierto = false; onAcercaDe() }
                }
            }
        }
    }
}

@Composable
internal fun ItemMenu(texto: String, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(texto, fontFamily = Mono, color = TEXTO) }, onClick = onClick)
}

@Composable
private fun AvisoActualizacion(a: EstadoActualizacion, acciones: Acciones) {
    val d = a.disponible ?: return
    Column(
        Modifier.fillMaxWidth().padding(bottom = 6.dp).background(ROJO_OSCURO).border(1.dp, ROJO).padding(8.dp),
    ) {
        Text(
            a.texto.ifEmpty { "Hay una versión nueva de D011: ${d.texto} (tenés la ${BuildConfig.VERSION_NAME})." },
            color = TEXTO, fontFamily = Mono, fontSize = 13.sp,
        )
        a.progreso?.let { p ->
            Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(4.dp).background(BOTON)) {
                Box(Modifier.fillMaxWidth(p.coerceIn(0f, 1f)).fillMaxHeight().background(ROJO))
            }
        }
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BotonDoll(if (a.ocupado) "ЗАГРУЗКА…" else "ACTUALIZAR", Modifier.height(36.dp).weight(1f), chico = true) {
                if (!a.ocupado) acciones.actualizar()
            }
            BotonDoll("×", Modifier.height(36.dp).width(48.dp), chico = true) {
                if (!a.ocupado) a.disponible = null
            }
        }
    }
}

/** El visor estilo terminal: estado y tiempo, carátula y barras. */
@Composable
private fun Visor(
    est: EstadoVista, error: String?, detenido: Boolean, posicion: Long, compacto: Boolean, modifier: Modifier,
) {
    Column(modifier.fillMaxWidth().background(VISOR_PANEL).border(1.dp, ROJO).padding(6.dp)) {
        Text(">> SYSTEM_LOG // AUDIO_STREAM_OUTPUT", color = ROJO, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 10.sp)
        Spacer(Modifier.height(4.dp))
        if (compacto) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(Modifier.weight(1f)) {
                    Pantallita(est, error, detenido, posicion)
                    Spacer(Modifier.height(4.dp))
                    Barras(est.sonando, Modifier.fillMaxWidth().height(30.dp))
                }
                Portada(est.portada, Modifier.size(104.dp))
            }
        } else {
            // La carátula ocupa lo que sobra, cuadrada; si casi no hay lugar, no se muestra
            BoxWithConstraints(
                Modifier.weight(1f).fillMaxWidth().clipToBounds().padding(bottom = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                val lado = minOf(maxWidth, maxHeight)
                if (lado >= 48.dp) Portada(est.portada, Modifier.size(lado))
            }
            Pantallita(est, error, detenido, posicion)
            Spacer(Modifier.height(4.dp))
            Barras(est.sonando, Modifier.fillMaxWidth().height(40.dp))
        }
    }
}

@Composable
internal fun Portada(imagen: ImageBitmap?, modifier: Modifier) {
    val m = modifier.background(Color(0xFF050505)).border(1.dp, ROJO).padding(1.dp)
    if (imagen != null) Image(imagen, null, m, contentScale = ContentScale.Fit)
    else Image(painterResource(R.drawable.portada), null, m, contentScale = ContentScale.Fit)
}

/** Las cinco líneas del visor, en ruso como la versión de PC. */
@Composable
internal fun Pantallita(est: EstadoVista, error: String?, detenido: Boolean, posicion: Long) {
    val lineas: List<String>
    val color: Color
    if (est.filas.isEmpty()) {
        lineas = listOf("[!] ОЧЕРЕДЬ ПУСТА.", "[!] НЕТ ТРЕКОВ В ПАМЯТИ...", "[!] ОЖИДАНИЕ АУДИОФАЙЛА...")
        color = Color(0xFF666666)
    } else {
        val estado: String
        val ultima: String
        if (error != null) {
            estado = "ОШИБКА"
            color = ROJO
            ultima = "ERR: $error"
        } else {
            when {
                est.sonando -> { estado = "ИГРАЕТ"; color = Color(0xFFFF3333) }
                detenido -> { estado = "РЕЖИМ ОЖИДАНИЯ"; color = GRIS }
                else -> { estado = "ПРИОСТАНОВЛЕНО"; color = Color(0xFFFFAA00) }
            }
            ultima = "SOLVER: ACTIVE_NODE_OK"
        }
        var extras = ""
        if (est.filas.size > 1) extras += " ${est.indice + 1}/${est.filas.size}"
        if (est.aleatorio) extras += " ⤨"
        if (est.repetir != Player.REPEAT_MODE_OFF) extras += " ↻" + if (est.repetir == Player.REPEAT_MODE_ONE) "1" else ""
        lineas = listOf(
            "ТРЕК: ${est.titulo ?: est.nombreActual}",
            "ИСП.: ${est.artista ?: "—"}",
            "Статус: [$estado]$extras",
            "ВРЕМЯ: [ ${Archivos.formatoTiempo(posicion)} / ${Archivos.formatoTiempo(est.duracion)} ]",
            ultima,
        )
    }
    Column(Modifier.fillMaxWidth().background(FONDO_VISOR).padding(horizontal = 8.dp, vertical = 4.dp)) {
        for (l in lineas)
            Text(l, color = color, fontFamily = Mono, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Barras rojas con el espectro de lo que está sonando: suben de golpe y bajan despacio. */
@Composable
private fun Barras(activo: Boolean, modifier: Modifier) {
    val n = Goertzel.BANDAS
    val niveles = remember { FloatArray(n) }
    val picos = remember { FloatArray(n) }
    val muestras = remember { ShortArray(Goertzel.MUESTRAS) }
    var cuadro by remember { mutableIntStateOf(0) }
    val sonando = rememberUpdatedState(activo)

    LaunchedEffect(Unit) {
        var ultimo = 0L
        while (true) {
            if (!sonando.value && niveles.all { it == 0f } && picos.all { it <= 0.02f }) {
                snapshotFlow { sonando.value }.first { it }     // quieto: no gasta batería
            }
            val ahora = withFrameMillis { it }
            if (ahora - ultimo < 33) continue
            ultimo = ahora
            val objetivo = if (sonando.value) Goertzel.niveles(muestras, Visualizador.leer(muestras)) else FloatArray(n)
            var cambio = false
            for (i in 0 until n) {
                val nuevo = if (objetivo[i] > niveles[i]) objetivo[i] else maxOf(objetivo[i], niveles[i] - 0.05f)
                val pico = maxOf(nuevo, picos[i] - 0.015f)
                if (nuevo != niveles[i] || pico != picos[i]) cambio = true
                niveles[i] = nuevo
                picos[i] = pico
            }
            if (cambio) cuadro++
        }
    }

    Canvas(modifier.background(FONDO_VISOR)) {
        cuadro   // se vuelve a dibujar en cada cuadro nuevo
        val separacion = 3.dp.toPx()
        val margen = 6.dp.toPx()
        val ancho = maxOf(2f, (size.width - 2 * margen - separacion * (n - 1)) / n)
        val alto = size.height - 4.dp.toPx()
        val base = size.height - 2.dp.toPx()
        for (i in 0 until n) {
            val x = margen + i * (ancho + separacion)
            val h = niveles[i] * alto
            if (h > 0.5f) drawRect(ROJO.copy(alpha = (110 + 145 * niveles[i]) / 255f), Offset(x, base - h), Size(ancho, h))
            if (picos[i] > 0.02f) drawRect(Color(0xFFFF8899), Offset(x, base - picos[i] * alto), Size(ancho, 2.dp.toPx()))
        }
    }
}

@Composable
private fun Controles(
    onAnterior: () -> Unit, onReproducir: () -> Unit, onPausar: () -> Unit,
    onDetener: () -> Unit, onSiguiente: () -> Unit, acciones: Acciones, marcas: MarcasIntro,
) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        val m = Modifier.weight(1f).height(54.dp)
        BotonDoll("<<\nПРЕД", m.marcaIntro(marcas, "anterior"), onClick = onAnterior)
        BotonDoll("▶\nИГРАТЬ", m.marcaIntro(marcas, "reproducir"), onClick = onReproducir)
        BotonDoll("❚❚\nПАУЗА", m.marcaIntro(marcas, "pausa"), onClick = onPausar)
        BotonDoll("■\nСТОП", m.marcaIntro(marcas, "stop"), onClick = onDetener)
        BotonDoll(">>\nСЛЕД", m.marcaIntro(marcas, "siguiente"), onClick = onSiguiente)
        var abierto by remember { mutableStateOf(false) }
        Box(m.marcaIntro(marcas, "abrir")) {
            BotonDoll("[+]\nТРЕКИ", Modifier.fillMaxSize()) { abierto = true }
            DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }, modifier = Modifier.border(1.dp, ROJO)) {
                ItemMenu("Abrir archivos…") { abierto = false; acciones.abrir(archivos = true, agregar = false) }
                ItemMenu("Abrir carpeta…") { abierto = false; acciones.abrir(archivos = false, agregar = false) }
                HorizontalDivider(color = BORDE)
                ItemMenu("Agregar archivos a la lista…") { abierto = false; acciones.abrir(archivos = true, agregar = true) }
                ItemMenu("Agregar carpeta a la lista…") { abierto = false; acciones.abrir(archivos = false, agregar = true) }
            }
        }
    }
}

/**
 * La lista de temas: tocar uno lo reproduce, mantener apretado elige varios (para quitarlos) y
 * arrastrar desde «≡» los reordena.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ListaTemas(
    est: EstadoVista, busqueda: String, seleccion: Set<Long>, onSeleccion: (Set<Long>) -> Unit, onQuitar: () -> Unit,
    acciones: Acciones, modifier: Modifier,
) {
    val contexto = LocalContext.current
    val estado = rememberLazyListState()
    var arrastrando by remember { mutableStateOf<Long?>(null) }
    var desplazamiento by remember { mutableFloatStateOf(0f) }
    var altoFila by remember { mutableIntStateOf(1) }
    val seleccionando = seleccion.isNotEmpty()
    val buscando = busqueda.isNotBlank()
    // Con el buscador, solo los temas que coinciden (y sin arrastrar: el orden es el de la cola)
    val filas = if (!buscando) est.filas.withIndex().toList() else {
        val palabras = Indice.normalizar(busqueda).split(' ').filter { it.isNotBlank() }
        est.filas.withIndex().filter { f ->
            val texto = Indice.normalizar(Etiquetas.texto(f.value.tema) + " " + f.value.tema.nombre)
            palabras.all { it in texto }
        }
    }

    // Que el tema que suena quede a la vista
    LaunchedEffect(est.indice, est.filas.size) {
        val visibles = estado.layoutInfo.visibleItemsInfo.map { it.index }
        if (!buscando && est.filas.isNotEmpty() && arrastrando == null && est.indice !in visibles.dropLast(1))
            estado.scrollToItem(maxOf(0, est.indice - 2))
    }

    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().background(ROJO_OSCURO).padding(start = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (seleccionando) {
                Text("${seleccion.size} ✓", color = TEXTO, fontFamily = Mono, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(
                    "QUITAR", color = ROJO, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                    modifier = Modifier.clickable(onClick = onQuitar).padding(horizontal = 10.dp, vertical = 8.dp),
                )
                Text(
                    "×", color = ROJO, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 18.sp,
                    modifier = Modifier.clickable { onSeleccion(emptySet()) }.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            } else {
                Text("СПИСОК: ${est.filas.size}", color = ROJO, fontFamily = Mono, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                var abierto by remember { mutableStateOf(false) }
                Box {
                    Text(
                        "⋮", color = ROJO, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { abierto = true }.padding(horizontal = 12.dp, vertical = 2.dp),
                    )
                    DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }, modifier = Modifier.border(1.dp, ROJO)) {
                        if (est.filas.isNotEmpty()) ItemMenu("Vaciar la lista") { abierto = false; est.s.vaciar() }
                        ItemMenu("Agregar archivos…") { abierto = false; acciones.abrir(archivos = true, agregar = true) }
                        ItemMenu("Agregar carpeta…") { abierto = false; acciones.abrir(archivos = false, agregar = true) }
                    }
                }
            }
        }
        if (est.filas.isEmpty()) {
            Text(
                "Vacía. [+] ТРЕКИ para abrir canciones o una carpeta.",
                color = Color(0xFF666666), fontFamily = Mono, fontSize = 13.sp, modifier = Modifier.padding(10.dp),
            )
        }
        LazyColumn(state = estado, modifier = Modifier.fillMaxWidth().weight(1f)) {
            items(filas, key = { it.value.clave }) { iv ->
                val i = iv.index
                val fila = iv.value
                LaunchedEffect(fila.tema.uri) { Etiquetas.asegurar(contexto, fila.tema.uri) }
                val actual = i == est.indice
                val elegido = fila.clave in seleccion
                val esArrastrado = arrastrando == fila.clave
                Row(
                    (if (esArrastrado) Modifier.zIndex(1f).graphicsLayer { translationY = desplazamiento }
                    else Modifier.animateItem())
                        .fillMaxWidth()
                        .onSizeChanged { altoFila = maxOf(1, it.height) }
                        .background(if (elegido || esArrastrado) ROJO_OSCURO else Color.Transparent)
                        .combinedClickable(
                            onClick = {
                                if (seleccionando) onSeleccion(if (elegido) seleccion - fila.clave else seleccion + fila.clave)
                                else est.s.tocar(i)
                            },
                            onLongClick = { onSeleccion(if (elegido) seleccion - fila.clave else seleccion + fila.clave) },
                        )
                        .padding(start = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        (if (actual) "▶ " else "   ") + Etiquetas.texto(fila.tema),
                        color = if (actual) ROJO else TEXTO,
                        fontWeight = if (actual) FontWeight.Bold else FontWeight.Normal,
                        fontFamily = Mono, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(vertical = 9.dp),
                    )
                    if (!buscando) Text(
                        "≡", color = Color(0xFF884455), fontSize = 18.sp,
                        modifier = Modifier
                            .pointerInput(fila.clave) {
                                detectDragGestures(
                                    onDragStart = { arrastrando = fila.clave; desplazamiento = 0f },
                                    onDragEnd = { arrastrando = null; desplazamiento = 0f },
                                    onDragCancel = { arrastrando = null; desplazamiento = 0f },
                                ) { cambio, d ->
                                    cambio.consume()
                                    desplazamiento += d.y
                                    val donde = est.filas.indexOfFirst { it.clave == fila.clave }
                                    if (donde < 0) return@detectDragGestures
                                    if (desplazamiento > altoFila / 2f && donde < est.filas.size - 1) {
                                        est.s.mover(donde, donde + 1)
                                        desplazamiento -= altoFila
                                    } else if (desplazamiento < -altoFila / 2f && donde > 0) {
                                        est.s.mover(donde, donde - 1)
                                        desplazamiento += altoFila
                                    }
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------------------ controles

@Composable
fun BotonDoll(
    texto: String, modifier: Modifier = Modifier, marcado: Boolean = false, chico: Boolean = false, onClick: () -> Unit,
) {
    val interaccion = remember { MutableInteractionSource() }
    val apretado by interaccion.collectIsPressedAsState()
    val fondo = when {
        apretado -> ROJO
        marcado -> BORDE
        else -> BOTON
    }
    Box(
        modifier
            .background(fondo)
            .border(1.dp, if (apretado || marcado) ROJO else BORDE)
            .clickable(interaccion, null, onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        // En pantallas angostas «ИГРАТЬ» no entraba: si el texto no cabe, la letra se achica
        // hasta que entre (en las pantallas normales queda del mismo tamaño que antes)
        BasicText(
            texto,
            style = TextStyle(
                color = if (apretado || marcado) Color.White else ROJO,
                fontFamily = Mono, fontWeight = FontWeight.Bold,
                lineHeight = 1.23.em, textAlign = TextAlign.Center,
            ),
            maxLines = 2, softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = if (chico) 12.sp else 13.sp, stepSize = 0.5.sp),
        )
    }
}

/** Barra para el tiempo y el volumen: un toque salta a ese punto y se puede arrastrar. */
@Composable
fun BarraDoll(
    fraccion: Float, onMover: (Float) -> Unit, onSoltar: (Float) -> Unit, modifier: Modifier, grosor: Dp,
) {
    val mover by rememberUpdatedState(onMover)
    val soltar by rememberUpdatedState(onSoltar)
    Canvas(
        modifier
            .height(30.dp)
            .pointerInput(Unit) {
                detectTapGestures { o -> soltar((o.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                var f = 0f
                detectHorizontalDragGestures(
                    onDragStart = { o -> f = (o.x / size.width).coerceIn(0f, 1f); mover(f) },
                    onDragEnd = { soltar(f) },
                    onDragCancel = { soltar(f) },
                ) { cambio, _ ->
                    cambio.consume()
                    f = (cambio.position.x / size.width).coerceIn(0f, 1f)
                    mover(f)
                }
            },
    ) {
        val g = grosor.toPx()
        val y = size.height / 2
        drawRect(Color(0xFF222222), Offset(0f, y - g / 2), Size(size.width, g))
        val x = fraccion.coerceIn(0f, 1f) * size.width
        drawRect(ROJO, Offset(0f, y - g / 2), Size(x, g))
        val anchoMango = 10.dp.toPx()
        val altoMango = g + 10.dp.toPx()
        drawRect(ROJO, Offset((x - anchoMango / 2).coerceIn(0f, size.width - anchoMango), y - altoMango / 2), Size(anchoMango, altoMango))
    }
}
