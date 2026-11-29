package com.sebastian.d011

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext

/** Título y artista de las etiquetas de cada archivo, para la lista. Se leen solo los que se ven. */
object Etiquetas {
    data class Datos(val titulo: String?, val artista: String?)

    val leidas = mutableStateMapOf<String, Datos>()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val hilos = Dispatchers.IO.limitedParallelism(2)

    suspend fun asegurar(contexto: Context, uri: String) {
        if (uri in leidas) return
        // Si está en la biblioteca, Android ya leyó las etiquetas
        Biblioteca.buscarPorUri(uri)?.let {
            leidas[uri] = Datos(it.titulo, it.artista)
            return
        }
        val datos = withContext(hilos) { leer(contexto, uri) }
        leidas[uri] = datos
    }

    private fun leer(contexto: Context, uri: String): Datos {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(contexto, Uri.parse(uri))
            fun campo(clave: Int) = r.extractMetadata(clave)?.trim()?.takeIf { it.isNotEmpty() }
            Datos(
                campo(MediaMetadataRetriever.METADATA_KEY_TITLE),
                campo(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: campo(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST),
            )
        } catch (e: Exception) {
            Datos(null, null)
        } finally {
            try { r.release() } catch (_: Exception) {}
        }
    }

    /** «Artista — Título», solo el título, o el nombre del archivo (como la lista de la versión de PC). */
    fun texto(tema: Tema): String {
        val d = leidas[tema.uri]
        return when {
            d?.titulo != null && d.artista != null -> "${d.artista} — ${d.titulo}"
            d?.titulo != null -> d.titulo
            else -> tema.nombre
        }
    }
}
