@file:androidx.annotation.OptIn(markerClass = [UnstableApi::class])

package com.sebastian.d011

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.concurrent.thread
import kotlin.math.ln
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

        /** La barra de volumen va en escala «de oído»; el reproductor quiere lineal (la cuenta de Qt). */
        fun volumenLineal(valor: Int): Float {
            val v = valor.coerceIn(0, 100) / 100.0
            return if (v >= 0.99) 1f else (-ln(1 - v) / ln(100.0)).toFloat()
        }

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
    private val manejador = Handler(Looper.getMainLooper())

    private val _error = MutableStateFlow<String?>(null)
    /** El error del tema actual («ERR: …» en el visor), o null. */
    val error: StateFlow<String?> = _error

    private val _detenido = MutableStateFlow(true)
    /** Detenido (■) y no en pausa: el visor dice «РЕЖИМ ОЖИДАНИЯ». */
    val detenido: StateFlow<Boolean> = _detenido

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
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                true,                              // pausa si otra app toma el audio (una llamada, etc.)
            )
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
            .build()
        setMediaNotificationProvider(Notificacion(this))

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
    }

    // ------------------------------------------------------------------------ eventos

    private val oyente = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            Visualizador.ponerSonando(isPlaying)
            if (isPlaying) _detenido.value = false
            else guardar()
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
            if (player.shuffleModeEnabled && player.repeatMode == Player.REPEAT_MODE_ALL && !tl.isEmpty &&
                indiceAnterior == tl.getLastWindowIndex(true) && actual == tl.getFirstWindowIndex(true)
            ) mezclar(forzar = true)
            indiceAnterior = actual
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
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            ajustes.repetir = repeatMode
        }

        override fun onPlayerError(e: PlaybackException) = registrarError(textoError(e))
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
        player.volume = volumenLineal(ajustes.volumen)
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

    fun ponerVolumen(valor: Int) {
        player.volume = volumenLineal(valor)
        ajustes.volumen = valor.coerceIn(0, 100)
    }
}
