package com.sebastian.d011

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.core.content.FileProvider
import androidx.media3.common.C
import androidx.media3.common.Player
import kotlinx.coroutines.launch
import java.io.File

/** Una fila de la cola. La clave no cambia al reordenar (sirve para arrastrar). */
data class Fila(val tema: Tema, val clave: Long)

/** Lo que muestra la pantalla del reproductor, copiado del reproductor cada vez que cambia algo. */
class EstadoVista(val s: ServicioReproduccion) {
    var filas by mutableStateOf(emptyList<Fila>())
    var indice by mutableIntStateOf(0)
    /** Los índices de la cola en el orden en que van a sonar después del actual (con aleatorio, mezclados). */
    var siguientes by mutableStateOf(emptyList<Int>())
    var sonando by mutableStateOf(false)
    var duracion by mutableLongStateOf(0L)
    var posicion by mutableLongStateOf(0L)
    var titulo by mutableStateOf<String?>(null)
    var artista by mutableStateOf<String?>(null)
    var album by mutableStateOf<String?>(null)
    var aleatorio by mutableStateOf(false)
    var repetir by mutableIntStateOf(Player.REPEAT_MODE_OFF)
    /** Sube cada vez que cambia la biblioteca (para que se vuelvan a leer los datos de la que suena). */
    var versionBiblioteca by mutableIntStateOf(0)
    /** La carátula de la que suena (grande) y su color. */
    var arte by mutableStateOf<Arte?>(null)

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
        val tl = p.currentTimeline
        siguientes = if (tl.isEmpty) emptyList() else buildList {
            var i = tl.getNextWindowIndex(indice, Player.REPEAT_MODE_OFF, p.shuffleModeEnabled)
            while (i != C.INDEX_UNSET && size < tl.windowCount) {
                add(i)
                i = tl.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, p.shuffleModeEnabled)
            }
        }
        sonando = p.isPlaying
        duracion = p.duration.let { if (it == C.TIME_UNSET || it < 0) 0 else it }
        posicion = p.currentPosition
        val m = p.mediaMetadata
        titulo = m.title?.toString()?.trim()?.ifEmpty { null }
        artista = m.artist?.toString()?.trim()?.ifEmpty { null }
        album = m.albumTitle?.toString()?.trim()?.ifEmpty { null }
        aleatorio = p.shuffleModeEnabled
        repetir = p.repeatMode
    }

    val temaActual get() = filas.getOrNull(indice)?.tema
    val cancionActual get() = versionBiblioteca.let { temaActual?.let(Biblioteca::buscarTema) }
    val tituloActual get() = cancionActual?.titulo ?: titulo ?: temaActual?.nombre?.substringBeforeLast('.') ?: ""
    val artistaActual get() = cancionActual?.artistaVisible ?: artista
    val albumActual get() = cancionActual?.album ?: album
}

/** Lo que la pantalla le pide a la actividad (selectores de Android, actualización, accesos directos). */
interface Acciones {
    fun abrir(archivos: Boolean, agregar: Boolean)
    fun pedirPermisoMusica()
    fun volverABuscar()
    fun buscarActualizacion()
    fun actualizar()
    fun exportarLista(id: String)
    fun importarLista()
    fun crearAcceso(id: String)
    fun abrirEcualizador()
    /** Borrar del disco (pide confirmación: la de Android desde la 11, la de D011 antes). */
    fun borrarDelDisco(canciones: List<Cancion>)
    /** Android 10 o anterior: ya se confirmó en el diálogo de D011. */
    fun borrarConfirmado(canciones: List<Cancion>)
}

class EstadoActualizacion {
    var disponible by mutableStateOf<Actualizador.Disponible?>(null)
    var texto by mutableStateOf("")
    var progreso by mutableStateOf<Float?>(null)
    var ocupado by mutableStateOf(false)
}

/** Las pantallas (como en Phocid, una encima de otra; «atrás» vuelve a la anterior). */
sealed interface Destino {
    data object Inicio : Destino
    /** Un álbum, artista, artista del álbum o género (la clave de [Indice.grupo]). */
    data class Coleccion(val clave: String) : Destino
    data class Lista(val id: String) : Destino
    data class CarpetaD(val ruta: String) : Destino
    data class EditarLista(val id: String) : Destino
    data object Preferencias : Destino
    data class Seccion(val n: Int) : Destino
    data object Ocultas : Destino
    data object PestanasPref : Destino
}

sealed interface Dialogo {
    class AgregarALista(val entradas: List<EntradaLista>) : Dialogo
    class NuevaLista(val entradas: List<EntradaLista>) : Dialogo
    class Renombrar(val id: String) : Dialogo
    class BorrarListas(val ids: List<String>) : Dialogo
    class QuitarDeLista(val id: String, val indices: List<Int>) : Dialogo
    class Detalles(val cancion: Cancion) : Dialogo
    class VerVista(val lugar: String, val opciones: List<Orden>, val defecto: Vista, val conCuadricula: Boolean) : Dialogo
    data object Temporizador : Dialogo
    data object Velocidad : Dialogo
    class Ocultar(val carpeta: String) : Dialogo
    class BorrarDelDisco(val canciones: List<Cancion>) : Dialogo
    data object AcercaDe : Dialogo
}

/** El estado de toda la pantalla y lo que se puede hacer con las canciones (los menús de Phocid). */
class EstadoApp(val contexto: Context, val prefs: Prefs, val acciones: Acciones) {
    var s: ServicioReproduccion? = null
    val pila = mutableStateListOf<Destino>(Destino.Inicio)
    var reproductorAbierto by mutableStateOf(false)
    var dialogo by mutableStateOf<Dialogo?>(null)
    var intro by mutableStateOf(prefs.introRevision < Prefs.INTRO_REVISION)
    val marcas = MarcasIntro()

    val destino get() = pila.last()

    fun ir(d: Destino) {
        reproductorAbierto = false
        if (pila.last() != d) pila.add(d)
    }

    fun atras(): Boolean {
        if (pila.size <= 1) return false
        pila.removeAt(pila.lastIndex)
        return true
    }

    fun aviso(texto: String) = Toast.makeText(contexto, texto, Toast.LENGTH_SHORT).show()

    // ------------------------------------------------------------- con canciones

    fun reproducir(cs: List<Cancion>, i: Int = 0) {
        if (cs.isEmpty()) return
        s?.cargar(cs.map { it.tema }, i.coerceIn(0, cs.size - 1))
    }

    /** Tocar una canción de una lista (Preferencias › Pantalla de inicio › acción del clic). */
    fun tocar(cs: List<Cancion>, i: Int) = when (prefs.accionClic) {
        1 -> reproducir(listOf(cs[i]))
        else -> reproducir(cs, i)
    }

    fun reproducirSiguiente(cs: List<Cancion>) {
        if (cs.isEmpty()) return
        s?.reproducirDespues(cs.map { it.tema })
        aviso(Indice.plural(cs.size, "pista añadida", "pistas añadidas") + " a la fila")
    }

    fun aLaFila(cs: List<Cancion>) {
        if (cs.isEmpty()) return
        s?.agregar(cs.map { it.tema })
        aviso(Indice.plural(cs.size, "pista añadida", "pistas añadidas") + " a la fila")
    }

    fun aLista(cs: List<Cancion>) {
        if (cs.isNotEmpty()) dialogo = Dialogo.AgregarALista(cs.map(Listas::entrada))
    }

    fun compartir(cs: List<Cancion>) = compartirUris(cs.map { Uri.parse(it.uri) }, cs.firstOrNull()?.mime)

    fun compartirUris(uris: List<Uri>, mime: String? = null) {
        if (uris.isEmpty()) return
        val intent = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        intent.setType(if (uris.size == 1) mime ?: "audio/*" else "audio/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            contexto.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            aviso("No hay con qué compartir.")
        }
    }

    /** Compartir una lista como .m3u8 (el archivo de texto, no las canciones). */
    fun compartirTexto(nombre: String, texto: String) {
        try {
            val dir = File(contexto.cacheDir, "actualizacion").apply { mkdirs() }
            val f = File(dir, nombre.replace(Regex("""[\\/:*?"<>|]"""), "_") + ".m3u8")
            f.writeText(texto)
            val uri = FileProvider.getUriForFile(contexto, contexto.packageName + ".archivos", f)
            compartirUris(listOf(uri), "audio/x-mpegurl")
        } catch (e: Exception) {
            aviso("No se pudo compartir.")
        }
    }

    fun verArtista(nombre: String) = ir(Destino.Coleccion("artista:$nombre"))
    fun verAlbum(c: Cancion) = ir(Destino.Coleccion(Indice.claveAlbum(c)))

    /** El menú de una canción (como el de Phocid, más «Ocultar carpeta…» de D011). */
    fun menuCancion(cs: List<Cancion>, i: Int, extra: ConstructorMenu.() -> Unit = {}): List<OpcionMenu> {
        val c = cs[i]
        return menu {
            if (cs.size > 1) item("Reproducir todo", Icons.AutoMirrored.Filled.PlaylistPlay) { reproducir(cs, i) }
            item("Reproducir", Icons.Filled.PlayArrow) { reproducir(listOf(c)) }
            item("Reproducir siguiente", Icons.Filled.ChevronRight) { reproducirSiguiente(listOf(c)) }
            item("Añadir a la fila", Icons.Filled.Add) { aLaFila(listOf(c)) }
            item("Añadir a lista de reproducción", Icons.AutoMirrored.Filled.PlaylistAdd) { aLista(listOf(c)) }
            item("Compartir", Icons.Filled.Share) { compartir(listOf(c)) }
            extra()
            division()
            for (a in c.artistas) item("Ver artista “$a”", Icons.Filled.Person) { verArtista(a) }
            if (c.album != null) item("Ver álbum “${c.album}”", Icons.Filled.Album) { verAlbum(c) }
            item("Detalles", Icons.Filled.Info) { dialogo = Dialogo.Detalles(c) }
            item("Ocultar carpeta…", Icons.Filled.FolderOff) { dialogo = Dialogo.Ocultar(c.carpeta) }
            item("Borrar del disco…", Icons.Filled.DeleteForever) { acciones.borrarDelDisco(listOf(c)) }
        }
    }

    /** El menú de un grupo (álbum, artista, género, carpeta o lista). */
    fun menuGrupo(cs: List<Cancion>, extra: ConstructorMenu.() -> Unit = {}): List<OpcionMenu> = menu {
        item("Reproducir", Icons.Filled.PlayArrow) { reproducir(cs) }
        item("Reproducir siguiente", Icons.Filled.ChevronRight) { reproducirSiguiente(cs) }
        item("Añadir a la fila", Icons.Filled.Add) { aLaFila(cs) }
        item("Añadir a lista de reproducción", Icons.AutoMirrored.Filled.PlaylistAdd) { aLista(cs) }
        item("Compartir", Icons.Filled.Share) { compartir(cs) }
        extra()
    }

    /** Lo de abajo de todos los menús ⋮ de arriba: Ver configuración, reescanear y Preferencias. */
    fun ConstructorMenu.general(vista: Dialogo.VerVista?) {
        division()
        if (vista != null) item("Ver configuración", Icons.AutoMirrored.Filled.ViewList) { dialogo = vista }
        item("Volver a escanear la biblioteca", Icons.Filled.Refresh) { Caratulas.olvidar(); acciones.volverABuscar() }
        item("Preferencias", Icons.Filled.Settings) { ir(Destino.Preferencias) }
    }

    fun terminarIntro() {
        intro = false
        prefs.introRevision = Prefs.INTRO_REVISION
    }
}

@Composable
fun Aplicacion(prefs: Prefs, actualizacion: EstadoActualizacion, acciones: Acciones, alCrear: (EstadoApp) -> Unit) {
    val contexto = LocalContext.current
    val app = remember { EstadoApp(contexto, prefs, acciones).also(alCrear) }
    val servicio by ServicioReproduccion.activo.collectAsState()
    val s = servicio
    app.s = s
    val est = remember(s) { s?.let(::EstadoVista) }
    TemaD011(prefs, est?.arte?.let { if (prefs.extraccion % 2 == 0) it.vibrante else it.sombrio }) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            // Doll de fondo, apagada para que no compita con los textos ni con las carátulas
            if (LocalDoll.current && prefs.dollFondo) androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(R.drawable.fondo), null, Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop, alpha = ALFA_FONDO,
            )
            if (s == null || est == null) return@Surface
            Pantalla(app, s, est, actualizacion)
        }
    }
}

@Composable
private fun Pantalla(app: EstadoApp, s: ServicioReproduccion, est: EstadoVista, actualizacion: EstadoActualizacion) {
    val contexto = LocalContext.current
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
    // La carátula grande de la que suena (para el reproductor y los colores)
    val uriActual = est.temaActual?.uri
    LaunchedEffect(uriActual) {
        est.arte = uriActual?.let { Caratulas.cargar(contexto, it, Caratulas.GRANDE) }
    }
    val listas by Listas.listas.collectAsState()
    LaunchedEffect(listas) { s.actualizarBotones() }
    val biblioteca by Biblioteca.canciones.collectAsState()
    LaunchedEffect(biblioteca) { est.versionBiblioteca++ }

    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { foco.requestFocus() }
    val alcance = rememberCoroutineScope()
    val abierto = remember { Animatable(if (app.reproductorAbierto) 1f else 0f) }
    LaunchedEffect(app.reproductorAbierto) {
        abierto.animateTo(if (app.reproductorAbierto) 1f else 0f, tween(320))
    }
    val hayCola = est.filas.isNotEmpty()

    BackHandler(app.reproductorAbierto || app.pila.size > 1) {
        if (app.reproductorAbierto) app.reproductorAbierto = false else app.atras()
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .focusRequester(foco)
            .focusable()
            // Las mismas teclas que en la PC (teclado Bluetooth, Chromebook)
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown || app.intro || app.dialogo != null) return@onPreviewKeyEvent false
                when (e.key) {
                    Key.Spacebar -> s.alternar()
                    Key.DirectionLeft -> if (e.isCtrlPressed) s.anterior() else s.saltar(-ServicioReproduccion.SALTO_MS)
                    Key.DirectionRight -> if (e.isCtrlPressed) s.siguiente() else s.saltar(ServicioReproduccion.SALTO_MS)
                    Key.S -> if (e.isCtrlPressed) return@onPreviewKeyEvent false else s.cambiarAleatorio()
                    Key.R -> s.cambiarRepetir()
                    Key.O -> if (e.isCtrlPressed) app.acciones.abrir(archivos = true, agregar = false) else return@onPreviewKeyEvent false
                    else -> return@onPreviewKeyEvent false
                }
                true
            },
    ) {
        val altoTotal = with(LocalDensity.current) { maxHeight.toPx() }
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(
                    targetState = app.pila.toList(),
                    transitionSpec = {
                        val adelante = targetState.size >= initialState.size
                        if (adelante) (slideInHorizontally { it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 8 } + fadeOut())
                        else (slideInHorizontally { -it / 8 } + fadeIn()) togetherWith (slideOutHorizontally { it / 4 } + fadeOut())
                    },
                    contentKey = { it.size.toString() + it.last().toString() },
                    label = "pantallas",
                ) { pila ->
                    when (val d = pila.last()) {
                        Destino.Inicio -> Inicio(app, est, actualizacion)
                        is Destino.Coleccion -> PantallaColeccion(app, est, d.clave)
                        is Destino.Lista -> PantallaLista(app, est, d.id)
                        is Destino.CarpetaD -> PantallaCarpeta(app, est, d.ruta)
                        is Destino.EditarLista -> PantallaEditarLista(app, d.id)
                        Destino.Preferencias -> PantallaPreferencias(app)
                        is Destino.Seccion -> SeccionPreferencias(app, d.n)
                        Destino.Ocultas -> PantallaOcultas(app)
                        Destino.PestanasPref -> PantallaPestanas(app)
                    }
                }
            }
            val enPreferencias = app.destino is Destino.Preferencias || app.destino is Destino.Seccion ||
                app.destino is Destino.Ocultas || app.destino is Destino.PestanasPref || app.destino is Destino.EditarLista
            if (hayCola && !enPreferencias) {
                MiniReproductor(
                    app, est,
                    onAbrir = { app.reproductorAbierto = true },
                    onArrastre = { dy -> alcance.launch { abierto.snapTo((abierto.value - dy / altoTotal).coerceIn(0f, 1f)) } },
                    onSoltar = { v -> app.reproductorAbierto = abierto.value > 0.3f || v < -800f; alcance.launch { abierto.animateTo(if (app.reproductorAbierto) 1f else 0f) } },
                )
            }
        }

        if (abierto.value > 0f && hayCola) {
            Box(
                Modifier.fillMaxSize().graphicsLayer { translationY = (1f - abierto.value) * altoTotal }
                    .background(MaterialTheme.colorScheme.background),
            ) {
                Reproductor(
                    app, est,
                    onCerrar = { app.reproductorAbierto = false },
                    onArrastre = { dy -> alcance.launch { abierto.snapTo((abierto.value - dy / altoTotal).coerceIn(0f, 1f)) } },
                    onSoltar = { v -> app.reproductorAbierto = !(abierto.value < 0.7f || v > 800f); alcance.launch { abierto.animateTo(if (app.reproductorAbierto) 1f else 0f) } },
                )
            }
        }
        if (!hayCola && app.reproductorAbierto) app.reproductorAbierto = false

        Dialogos(app, est)
        if (app.intro && !app.reproductorAbierto && app.destino == Destino.Inicio) Intro(app.marcas) { app.terminarIntro(); foco.requestFocus() }
    }
}
