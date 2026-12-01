package com.sebastian.d011

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.storage.StorageManager
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * La biblioteca: toda la música que Android tiene indexada (cualquier carpeta del celular o de la
 * tarjeta), menos las carpetas de la lista negra. Se vuelve a leer sola cuando cambia algo.
 */
object Biblioteca {
    enum class Estado { SIN_PERMISO, BUSCANDO, LISTA }

    private val _canciones = MutableStateFlow<List<Cancion>>(emptyList())
    /** Todas, también las de carpetas ocultas (la pantalla filtra con [negra]). */
    val canciones: StateFlow<List<Cancion>> = _canciones

    private val _negra = MutableStateFlow<Set<String>>(emptySet())
    val negra: StateFlow<Set<String>> = _negra

    private val _estado = MutableStateFlow(Estado.SIN_PERMISO)
    val estado: StateFlow<Estado> = _estado

    /** Raíces de almacenamiento («/storage/emulated/0», la tarjeta…) para mostrar rutas cortas. */
    var raices: List<String> = emptyList()
        private set

    @Volatile
    private var porUri: Map<String, Cancion> = emptyMap()
    @Volatile
    private var porNombre: Map<String, List<Cancion>> = emptyMap()
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val cerrojo = Mutex()
    private var observador: ContentObserver? = null
    private var pendiente: Job? = null
    private lateinit var ajustes: Ajustes

    val permiso: String
        get() = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE

    fun tienePermiso(contexto: Context) =
        ContextCompat.checkSelfPermission(contexto, permiso) == PackageManager.PERMISSION_GRANTED

    fun buscarPorUri(uri: String): Cancion? = porUri[uri]

    /**
     * La canción de la biblioteca que corresponde a un tema de la cola: por dirección o, si se abrió
     * como archivo suelto (otra dirección), por el nombre del archivo cuando hay uno solo así.
     */
    fun buscarTema(t: Tema): Cancion? = porUri[t.uri] ?: porNombre[t.nombre]?.singleOrNull()

    /** Lo llama la actividad al ponerse a la vista (también vuelve a mirar el permiso). */
    fun iniciar(contexto: Context) {
        val app = contexto.applicationContext
        if (!::ajustes.isInitialized) {
            ajustes = Ajustes(app)
            _negra.value = ajustes.listaNegra
            raices = leerRaices(app)
        }
        if (!tienePermiso(app)) {
            _estado.value = Estado.SIN_PERMISO
            return
        }
        if (observador == null) {
            observador = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) = programar(app)
            }
            app.contentResolver.registerContentObserver(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, observador!!)
        }
        alcance.launch { escanear(app) }
    }

    /** Muchos cambios seguidos (una descarga, una copia) → una sola lectura. */
    private fun programar(contexto: Context) {
        pendiente?.cancel()
        pendiente = alcance.launch {
            delay(2000)
            escanear(contexto)
        }
    }

    private fun leerRaices(contexto: Context): List<String> {
        val lista = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 30) {
            val sm = contexto.getSystemService(StorageManager::class.java)
            sm?.storageVolumes?.forEach { v -> v.directory?.path?.let(lista::add) }
        }
        @Suppress("DEPRECATION")
        lista += Environment.getExternalStorageDirectory().path
        return lista.distinct()
    }

    private fun limpio(texto: String?): String? =
        texto?.trim()?.takeIf { it.isNotEmpty() && it != MediaStore.UNKNOWN_STRING }

    suspend fun escanear(contexto: Context) = cerrojo.withLock {
        if (!tienePermiso(contexto)) {
            _estado.value = Estado.SIN_PERMISO
            return@withLock
        }
        if (_canciones.value.isEmpty()) _estado.value = Estado.BUSCANDO
        val lista = withContext(Dispatchers.IO) { leerIndice(contexto) }
        // La primera vez, las notas de voz de WhatsApp quedan ocultas (se pueden volver a mostrar)
        if (!ajustes.ocultasIniciales && lista.isNotEmpty()) {
            val nuevas = Indice.ocultasAlEmpezar(lista)
            if (nuevas.isNotEmpty()) guardarNegra(_negra.value + nuevas)
            ajustes.ocultasIniciales = true
        }
        porUri = lista.associateBy { it.uri }
        porNombre = lista.groupBy { it.nombre }
        _canciones.value = lista
        _estado.value = Estado.LISTA
    }

    private fun leerIndice(contexto: Context): List<Cancion> {
        val base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val columnas = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.TRACK,
            @Suppress("DEPRECATION") MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.MIME_TYPE,
        )
        // El artista del álbum y el género están en el índice desde Android 11
        if (Build.VERSION.SDK_INT >= 30) {
            columnas += MediaStore.Audio.Media.ALBUM_ARTIST
            columnas += MediaStore.Audio.Media.GENRE
        }
        val lista = mutableListOf<Cancion>()
        try {
            contexto.contentResolver.query(base, columnas.toTypedArray(), null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val ruta = c.getString(7) ?: continue
                    val nombre = c.getString(1) ?: ruta.substringAfterLast('/')
                    if (!Archivos.esAudio(nombre)) continue          // lo que el reproductor no sabe tocar
                    lista += Cancion(
                        uri = ContentUris.withAppendedId(base, c.getLong(0)).toString(),
                        nombre = nombre,
                        carpeta = ruta.substringBeforeLast('/', "/"),
                        titulo = limpio(c.getString(2)),
                        artista = limpio(c.getString(3)),
                        album = limpio(c.getString(4)),
                        duracion = c.getLong(5),
                        pista = c.getInt(6),
                        anio = c.getInt(8),
                        agregado = c.getLong(9),
                        modificado = c.getLong(10),
                        tamano = c.getLong(11),
                        mime = c.getString(12),
                        artistaAlbum = if (c.columnCount > 13) limpio(c.getString(13)) else null,
                        genero = if (c.columnCount > 14) limpio(c.getString(14)) else null,
                    )
                }
            }
        } catch (e: Exception) {
            Log.w("D011", "No se pudo leer el índice de música", e)
        }
        Log.i("D011", "Biblioteca: ${lista.size} canciones")
        return lista
    }

    private fun guardarNegra(nueva: Set<String>) {
        _negra.value = nueva
        ajustes.listaNegra = nueva
    }

    fun ocultar(carpeta: String) = guardarNegra(_negra.value + carpeta.trimEnd('/'))

    fun mostrar(carpeta: String) = guardarNegra(_negra.value - carpeta)

    fun volverABuscar(contexto: Context) {
        alcance.launch { escanear(contexto.applicationContext) }
    }
}
