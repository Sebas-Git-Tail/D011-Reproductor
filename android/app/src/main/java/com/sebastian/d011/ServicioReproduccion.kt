@file:androidx.annotation.OptIn(markerClass = [UnstableApi::class])

package com.sebastian.d011

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import androidx.media3.extractor.metadata.id3.BinaryFrame
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.concurrent.thread
import kotlin.math.pow
import kotlin.random.Random

/**
 * El reproductor: sigue sonando con la app cerrada, con la notificación, la pantalla bloqueada y los
 * botones de los auriculares (lo que en la PC son las teclas multimedia). La pantalla lo maneja directo
 * (mismo proceso) por [activo]; la MediaSession es para la notificación y los auriculares.
 */
class ServicioReproduccion : MediaSessionService() {

    companion object {
        private val _activo = MutableStateFlow<ServicioReproduccion?>(null)
        val activo: StateFlow<ServicioReproduccion?> = _activo

        const val SALTO_MS = 5000L       // ← / → adelantan o retroceden esto

        // Botones extra de la notificación (Preferencias › Interfaz › Botones de notificaciones)
        private const val CMD_ALEATORIO = "d011.aleatorio"
        private const val CMD_REPETIR = "d011.repetir"
        private const val CMD_FAVORITO = "d011.favorito"

        fun itemDe(tema: Tema): MediaItem = MediaItem.Builder()
            .setMediaId(tema.uri)
            .setUri(tema.uri)
            .setMediaMetadata(MediaMetadata.Builder().setDisplayTitle(tema.nombre).build())
            .build()

        fun temaDe(item: MediaItem) = Tema(item.mediaId, item.mediaMetadata.displayTitle?.toString() ?: "")
    }

    lateinit var player: ExoPlayer
        private set
    private var sesion: MediaSession? = null
    private lateinit var ajustes: Ajustes
    private lateinit var prefs: Prefs
    private val manejador = Handler(Looper.getMainLooper())

    private val _error = MutableStateFlow<String?>(null)
    /** El error del tema actual («ERR: …» en el visor), o null. */
    val error: StateFlow<String?> = _error

    private val _detenido = MutableStateFlow(true)
    /** Detenido (■) y no en pausa: el visor dice «РЕЖИМ ОЖИДАНИЯ». */
    val detenido: StateFlow<Boolean> = _detenido

    private val _letra = MutableStateFlow<Letra?>(null)
    /** La letra del tema actual, si las etiquetas la traen. */
    val letra: StateFlow<Letra?> = _letra

    private val _temporizador = MutableStateFlow<Long?>(null)
    /** Cuándo se pausa (SystemClock.elapsedRealtime), o null si no hay temporizador de sueño. */
    val temporizador: StateFlow<Long?> = _temporizador
    var terminarUltimaPista = true
        private set

    private var erroresSeguidos = 0
    private var saltandoPorError = false
    private var indiceAnterior = C.INDEX_UNSET
    // Vigía: un archivo que queda «sonando» sin avanzar se trata como dañado
    private var ultimaPosicion = -1L
    private var segundosQuieto = 0
    private var tics = 0

    override fun onCreate() {
        super.onCreate()
        ajustes = Ajustes(this)
        prefs = Prefs.de(this)
        Listas.iniciar(this)

        // El audio pasa también por el visualizador antes de sonar
        val renderizadores = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setAudioProcessors(arrayOf(TeeAudioProcessor(Visualizador)))
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .build()
        }
        player = ExoPlayer.Builder(this, renderizadores)
            .setAudioAttributes(atributos, prefs.pausarPerdidaFoco)   // pausa si otra app toma el audio

            .setHandleAudioBecomingNoisy(true)     // pausa al desenchufar los auriculares
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        player.addListener(oyente)

        val abrirApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        sesion = MediaSession.Builder(this, player)
            .setSessionActivity(abrirApp)
            .setCallback(llamadas)
            .setMediaButtonPreferences(botones())
            .build()
        setMediaNotificationProvider(Notificacion(this))

        aplicarPreferencias()
        aplicarVelocidad()
        getSystemService(AudioManager::class.java)?.registerAudioDeviceCallback(dispositivos, manejador)
        restaurar()
        manejador.postDelayed(vigia, 1000)
        _activo.value = this
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = sesion

    override fun onTaskRemoved(rootIntent: Intent?) {
        guardar()
        // Si no está sonando, se cierra todo al sacar la app de las recientes
        if (!player.playWhenReady || player.mediaItemCount == 0 || player.playbackState == Player.STATE_ENDED)
            stopSelf()
    }

    override fun onDestroy() {
        _activo.value = null
        guardar()
        manejador.removeCallbacksAndMessages(null)
        getSystemService(AudioManager::class.java)?.unregisterAudioDeviceCallback(dispositivos)
        Visualizador.ponerSonando(false)
        sesion?.release()
        sesion = null
        player.removeListener(oyente)
        player.release()
        super.onDestroy()
    }

    // ------------------------------------------------------------- notificación y auriculares

    /** La notificación usa el nombre del archivo cuando la canción no trae título. */
    private class Notificacion(contexto: Context) : DefaultMediaNotificationProvider(contexto) {
        init {
            setSmallIcon(R.drawable.ic_notificacion)
        }

        override fun getNotificationContentTitle(metadata: MediaMetadata): CharSequence? =
            metadata.title ?: metadata.displayTitle
    }

    private val llamadas = object : MediaSession.Callback {
        // Lo que llega por la sesión viene sin la dirección: se rearma con el mediaId (que es la dirección)
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> =
            Futures.immediateFuture(mediaItems.map { it.buildUpon().setUri(it.mediaId).build() }.toMutableList())

        // «Play» de los auriculares o del Bluetooth con la app cerrada: la lista de la última vez
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaItemsWithStartPosition> {
            val temas = ajustes.temas()
            val indice = ajustes.actual.coerceIn(0, maxOf(0, temas.size - 1))
            return Futures.immediateFuture(MediaItemsWithStartPosition(temas.map(::itemDe), indice, ajustes.posicion))
        }

        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            val comandos = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(SessionCommand(CMD_ALEATORIO, Bundle.EMPTY))
                .add(SessionCommand(CMD_REPETIR, Bundle.EMPTY))
                .add(SessionCommand(CMD_FAVORITO, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(comandos)
                .setMediaButtonPreferences(botones())
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession, controller: MediaSession.ControllerInfo, customCommand: SessionCommand, args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                CMD_ALEATORIO -> cambiarAleatorio()
                CMD_REPETIR -> cambiarRepetir()
                CMD_FAVORITO -> {
                    player.currentMediaItem?.let { Biblioteca.buscarTema(temaDe(it)) }?.let(Listas::alternarFavorito)
                    actualizarBotones()
                }
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    /** Los botones extra de la notificación, según las preferencias y el estado. */
    private fun botones(): List<CommandButton> {
        if (!::prefs.isInitialized) return emptyList()
        val elegidos = prefs.botonesNotificacion.split(',')
        val lista = mutableListOf<CommandButton>()
        if ("repetir" in elegidos) {
            val (icono, nombre) = when (player.repeatMode) {
                Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL to "Modo de repetición: Todo"
                Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE to "Modo de repetición: Una"
                else -> CommandButton.ICON_REPEAT_OFF to "Modo de repetición: Apagado"
            }
            lista += CommandButton.Builder(icono).setDisplayName(nombre).setSessionCommand(SessionCommand(CMD_REPETIR, Bundle.EMPTY)).build()
        }
        if ("aleatorio" in elegidos) {
            val on = player.shuffleModeEnabled
            lista += CommandButton.Builder(if (on) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF)
                .setDisplayName(if (on) "Modo aleatorio: Encendido" else "Modo aleatorio: Apagado")
                .setSessionCommand(SessionCommand(CMD_ALEATORIO, Bundle.EMPTY)).build()
        }
        if ("favorito" in elegidos) {
            val fav = Listas.esFavorito(player.currentMediaItem?.let { Biblioteca.buscarTema(temaDe(it))?.uri ?: it.mediaId })
            lista += CommandButton.Builder(if (fav) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED)
                .setDisplayName(if (fav) "Eliminar de favoritos" else "Añadir a favoritos")
                .setSessionCommand(SessionCommand(CMD_FAVORITO, Bundle.EMPTY)).build()
        }
        return lista
    }

    fun actualizarBotones() {
        sesion?.setMediaButtonPreferences(botones())
    }

    private val atributos = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()

    /** Lo que cambia en Preferencias › Reproducción y en los botones de la notificación. */
    fun aplicarPreferencias() {
        player.setAudioAttributes(atributos, prefs.pausarPerdidaFoco)
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setAudioOffloadPreferences(
                AudioOffloadPreferences.Builder()
                    .setAudioOffloadMode(
                        if (prefs.descargaAudio) AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
                        else AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
                    )
                    .build()
            )
            .build()
        actualizarBotones()
    }

    /** Velocidad y tono (el tono en semitonos; «sincronizar» = como un disco más rápido). */
    fun aplicarVelocidad() {
        val v = prefs.velocidad.coerceIn(0.25f, 4f)
        val t = if (prefs.sincronizarTono) v else 2.0.pow(prefs.tono / 12.0).toFloat()
        player.playbackParameters = PlaybackParameters(v, t)
    }

    /** Reproducir al conectar auriculares (con cable o Bluetooth). */
    private val dispositivos = object : AudioDeviceCallback() {
        private val tipos = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_USB_HEADSET,
        )
        private var primera = true      // al registrarse avisa de los que ya estaban

        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            if (primera) { primera = false; return }
            if (prefs.reproducirAlConectar && addedDevices.any { it.isSink && it.type in tipos } && hayLista && !player.isPlaying)
                reproducir()
        }
    }

    // ---------------------------------------------------------------- temporizador de sueño

    fun programarTemporizador(minutos: Int, terminarPista: Boolean) {
        manejador.removeCallbacks(finTemporizador)
        terminarUltimaPista = terminarPista
        player.pauseAtEndOfMediaItems = false
        _temporizador.value = SystemClock.elapsedRealtime() + minutos * 60_000L
        manejador.postDelayed(finTemporizador, minutos * 60_000L)
    }

    fun cancelarTemporizador() {
        manejador.removeCallbacks(finTemporizador)
        player.pauseAtEndOfMediaItems = false
        _temporizador.value = null
    }

    private val finTemporizador = Runnable {
        if (terminarUltimaPista && player.isPlaying) {
            // Termina la canción que está sonando y ahí se pausa
            player.pauseAtEndOfMediaItems = true
        } else {
            player.pause()
        }
        _temporizador.value = null
    }

    // ------------------------------------------------------------------------ eventos

    private val oyente = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            Visualizador.ponerSonando(isPlaying)
            if (isPlaying) _detenido.value = false
            else {
                guardar()
                // El temporizador con «Terminar última pista» ya pausó: vuelve a lo normal
                if (player.pauseAtEndOfMediaItems && _temporizador.value == null) player.pauseAtEndOfMediaItems = false
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            _letra.value = letraDe(tracks)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_ENDED -> terminoLaLista()
                Player.STATE_BUFFERING, Player.STATE_READY -> if (player.playerError == null) _error.value = null
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            _error.value = null
            ultimaPosicion = -1
            segundosQuieto = 0
            if (!saltandoPorError && reason != Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) erroresSeguidos = 0
            saltandoPorError = false
            // Con aleatorio y repetir todos, cada vuelta se mezcla de nuevo
            val tl = player.currentTimeline
            val actual = player.currentMediaItemIndex
            if (prefs.barajarEnRepeticion && player.shuffleModeEnabled && player.repeatMode == Player.REPEAT_MODE_ALL && !tl.isEmpty &&
                indiceAnterior == tl.getLastWindowIndex(true) && actual == tl.getFirstWindowIndex(true)
            ) mezclar(forzar = true)
            indiceAnterior = actual
            if (mediaItem == null) _letra.value = null
            actualizarBotones()
            guardar()
        }

        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
                mezclar(forzar = false)
                indiceAnterior = player.currentMediaItemIndex
                guardar()
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            ajustes.aleatorio = shuffleModeEnabled
            mezclar(forzar = false)
            actualizarBotones()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            ajustes.repetir = repeatMode
            actualizarBotones()
        }

        override fun onPlayerError(e: PlaybackException) = registrarError(textoError(e))
    }

    /** USLT de los mp3 y LYRICS de los flac/ogg/opus (lo que trae el archivo que está sonando). */
    private fun letraDe(tracks: Tracks): Letra? {
        for (g in tracks.groups) for (i in 0 until g.length) {
            val m = g.getTrackFormat(i).metadata ?: continue
            for (j in 0 until m.length()) {
                val texto = when (val e = m.get(j)) {
                    is BinaryFrame -> if (e.id == "USLT") Letras.desdeUslt(e.data) else null
                    is VorbisComment -> if (e.key.uppercase() in Letras.CLAVES_VORBIS) e.value else null
                    else -> null
                }
                Letras.desdeTexto(texto)?.let { return it }
            }
        }
        return null
    }

    private fun textoError(e: PlaybackException): String = when (e.errorCode) {
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "no se encontró el archivo"
        PlaybackException.ERROR_CODE_IO_NO_PERMISSION -> "sin permiso para leer el archivo"
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED -> "formato no soportado"
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED -> "el archivo está dañado"
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES -> "no se pudo decodificar"
        else -> e.errorCodeName.removePrefix("ERROR_CODE_").lowercase().replace('_', ' ')
    }

    private fun registrarError(mensaje: String) {
        _error.value = mensaje
        erroresSeguidos++
        // Pasa solo al siguiente, salvo que ya hayan fallado todos seguidos
        val n = player.mediaItemCount
        if (n > 1 && erroresSeguidos < n) {
            val indice = player.currentMediaItemIndex
            manejador.postDelayed({ saltarPorError(indice) }, 1500)
        }
    }

    private fun saltarPorError(indice: Int) {
        if (indice != player.currentMediaItemIndex || _error.value == null) return   // mientras tanto se eligió otro
        saltandoPorError = true
        irA(siguienteIndice(), reproducir = true)
    }

    private val vigia = object : Runnable {
        override fun run() {
            if (player.isPlaying && _error.value == null) {
                val posicion = player.currentPosition
                if (posicion > 0) erroresSeguidos = 0           // este tema sí suena
                if (posicion == ultimaPosicion) segundosQuieto++
                else {
                    ultimaPosicion = posicion
                    segundosQuieto = 0
                }
                if (segundosQuieto >= 3) {
                    segundosQuieto = 0
                    registrarError("el archivo no suena (¿dañado?)")
                }
                if (++tics % 5 == 0) ajustes.guardarPosicion(player.currentMediaItemIndex, posicion)
            } else {
                segundosQuieto = 0
            }
            manejador.postDelayed(this, 1000)
        }
    }

    /** Terminó la lista (sin repetir): queda cargado el primer tema, detenido. */
    private fun terminoLaLista() {
        if (player.mediaItemCount == 0) return
        player.pause()
        player.seekToDefaultPosition(player.currentTimeline.getFirstWindowIndex(player.shuffleModeEnabled))
        _detenido.value = true
    }

    /** Orden aleatorio que empieza por el tema actual (como la versión de PC). */
    private fun mezclar(forzar: Boolean) {
        val n = player.mediaItemCount
        if (!player.shuffleModeEnabled || n < 2) return
        val actual = player.currentMediaItemIndex
        if (!forzar && player.currentTimeline.getFirstWindowIndex(true) == actual) return
        val resto = (0 until n).filter { it != actual }.shuffled()
        player.setShuffleOrder(DefaultShuffleOrder((listOf(actual) + resto).toIntArray(), Random.nextLong()))
    }

    // ------------------------------------------------------------------ lo que se recuerda

    private fun temasActuales() = (0 until player.mediaItemCount).map { temaDe(player.getMediaItemAt(it)) }

    private fun guardar() {
        if (!::player.isInitialized) return
        val n = player.mediaItemCount
        ajustes.guardarLista(temasActuales(), if (n > 0) player.currentMediaItemIndex else 0, if (n > 0) player.currentPosition else 0)
    }

    /** La lista de la última vez (sin reproducir), con los archivos que todavía se pueden leer. */
    private fun restaurar() {
        player.volume = 1f      // desde la 1.6.0 no hay volumen propio: el del celular
        player.repeatMode = ajustes.repetir
        val temas = ajustes.temas()
        val actual = temas.getOrNull(ajustes.actual)
        val posicion = ajustes.posicion
        val aleatorio = ajustes.aleatorio
        if (temas.isEmpty()) {
            player.shuffleModeEnabled = aleatorio
            return
        }
        thread(name = "restaurar") {
            val validos = temas.filter { Explorador.sePuedeLeer(this, it.uri) }
            manejador.post {
                if (_activo.value !== this || player.mediaItemCount > 0) return@post   // ya se cargó otra cosa
                player.shuffleModeEnabled = aleatorio
                if (validos.isEmpty()) return@post
                val indice = validos.indexOfFirst { it.uri == actual?.uri }
                player.setMediaItems(validos.map(::itemDe), maxOf(0, indice), if (indice >= 0) posicion else 0)
                player.prepare()
            }
        }
    }

    // ------------------------------------------------------------- lo que pide la pantalla

    val hayLista get() = player.mediaItemCount > 0

    private fun siguienteIndice(): Int {
        val i = player.nextMediaItemIndex
        return if (i != C.INDEX_UNSET) i else player.currentTimeline.getFirstWindowIndex(player.shuffleModeEnabled)
    }

    private fun anteriorIndice(): Int {
        val i = player.previousMediaItemIndex
        return if (i != C.INDEX_UNSET) i else player.currentTimeline.getLastWindowIndex(player.shuffleModeEnabled)
    }

    private fun irA(indice: Int, reproducir: Boolean) {
        if (indice == C.INDEX_UNSET) return
        player.seekToDefaultPosition(indice)
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        if (reproducir) player.play()
    }

    /** Reemplaza la lista y empieza a sonar. */
    fun cargar(temas: List<Tema>, indice: Int = 0, reproducir: Boolean = true) {
        if (temas.isEmpty()) return
        erroresSeguidos = 0
        player.setMediaItems(temas.map(::itemDe), indice.coerceIn(0, temas.size - 1), 0)
        player.prepare()
        if (reproducir) player.play()
    }

    /** Agrega al final; si no había nada, carga y reproduce. */
    fun agregar(temas: List<Tema>) {
        if (temas.isEmpty()) return
        if (!hayLista) cargar(temas) else player.addMediaItems(temas.map(::itemDe))
    }

    /** Los pone justo después del tema actual (también con aleatorio: suenan a continuación). */
    fun reproducirDespues(temas: List<Tema>) {
        if (temas.isEmpty()) return
        if (!hayLista) {
            cargar(temas)
            return
        }
        val actual = player.currentMediaItemIndex
        val desde = actual + 1
        player.addMediaItems(desde, temas.map(::itemDe))
        if (player.shuffleModeEnabled) {
            // Orden: el actual, los nuevos y después lo que faltaba, en el orden que ya tenía
            val nuevos = (desde until desde + temas.size).toList()
            val tl = player.currentTimeline
            val resto = mutableListOf<Int>()
            var i = tl.getNextWindowIndex(actual, Player.REPEAT_MODE_OFF, true)
            while (i != C.INDEX_UNSET) {
                if (i !in nuevos) resto += i
                i = tl.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, true)
            }
            val faltan = (0 until player.mediaItemCount).filter { it != actual && it !in nuevos && it !in resto }
            val orden = listOf(actual) + nuevos + resto + faltan
            player.setShuffleOrder(DefaultShuffleOrder(orden.toIntArray(), Random.nextLong()))
        }
    }

    /** Reproducir o pausar (Espacio). */
    fun alternar() {
        if (player.isPlaying) player.pause() else reproducir()
    }

    /** false si no hay nada cargado. */
    fun reproducir(): Boolean {
        if (!hayLista) return false
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition()
        player.play()
        return true
    }

    fun pausar(): Boolean {
        if (!hayLista) return false
        if (player.isPlaying) player.pause()
        else if (!_detenido.value) reproducir()
        return true
    }

    fun detener(): Boolean {
        if (!hayLista) return false
        player.pause()
        player.seekTo(0)
        _detenido.value = true
        return true
    }

    fun siguiente(): Boolean {
        if (!hayLista) return false
        erroresSeguidos = 0
        irA(siguienteIndice(), reproducir = true)
        return true
    }

    /** Como en casi todos los reproductores: si ya avanzó un poco, vuelve al principio del tema. */
    fun anterior(): Boolean {
        if (!hayLista) return false
        if (player.currentPosition > 3000 && _error.value == null) {
            player.seekTo(0)
            return true
        }
        erroresSeguidos = 0
        irA(anteriorIndice(), reproducir = true)
        return true
    }

    fun saltar(ms: Long) {
        val duracion = player.duration
        if (player.isCurrentMediaItemSeekable && duracion != C.TIME_UNSET && duracion > 0)
            player.seekTo((player.currentPosition + ms).coerceIn(0, maxOf(0, duracion - 500)))
    }

    fun irAPosicion(ms: Long) {
        if (hayLista) player.seekTo(maxOf(0, ms))
    }

    fun tocar(indice: Int) {
        if (indice !in 0 until player.mediaItemCount) return
        erroresSeguidos = 0
        irA(indice, reproducir = true)
    }

    fun quitar(indices: Collection<Int>) {
        val actual = player.currentMediaItemIndex
        val quitandoActual = actual in indices
        val sonaba = player.isPlaying
        for (i in indices.filter { it in 0 until player.mediaItemCount }.sortedDescending())
            player.removeMediaItem(i)
        if (!hayLista) {
            vaciar()
            return
        }
        if (quitandoActual) {
            // ExoPlayer ya pasó al que seguía; suena solo si estaba sonando
            if (player.playbackState == Player.STATE_ENDED || player.playbackState == Player.STATE_IDLE) player.prepare()
            if (sonaba) player.play() else player.pause()
        }
    }

    /** Saca de la fila las canciones con esas direcciones (al borrarlas del disco). */
    fun quitarUris(uris: Set<String>) {
        val indices = (0 until player.mediaItemCount).filter { i ->
            val t = temaDe(player.getMediaItemAt(i))
            t.uri in uris || Biblioteca.buscarTema(t)?.uri in uris
        }
        if (indices.isNotEmpty()) quitar(indices)
    }

    fun mover(de: Int, a: Int) {
        val n = player.mediaItemCount
        if (de in 0 until n && a in 0 until n && de != a) player.moveMediaItem(de, a)
    }

    fun vaciar() {
        player.stop()
        player.clearMediaItems()
        _error.value = null
        _detenido.value = true
        Visualizador.vaciar()
    }

    fun cambiarAleatorio() {
        player.shuffleModeEnabled = !player.shuffleModeEnabled
    }

    /** no → todos → uno → no */
    fun cambiarRepetir() {
        player.repeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }
}
