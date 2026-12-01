package com.sebastian.d011

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Una entrada de una lista: la dirección y la ruta (por si Android le cambia la dirección al reescanear). */
data class EntradaLista(val uri: String, val ruta: String)

data class ListaRep(
    val id: String,
    val nombre: String,
    val entradas: List<EntradaLista>,
    val modificada: Long = System.currentTimeMillis(),
) {
    val esFavoritos get() = id == Listas.FAVORITOS
}

/**
 * Las listas de reproducción (como en Phocid), con «Favoritos» siempre primera. Se guardan en
 * listas.json dentro de la app; se pueden exportar e importar como .m3u8.
 */
object Listas {
    const val FAVORITOS = "favoritos"

    private val _listas = MutableStateFlow<List<ListaRep>>(emptyList())
    val listas: StateFlow<List<ListaRep>> = _listas
    private var archivo: File? = null

    fun iniciar(contexto: Context) {
        if (archivo != null) return
        val f = File(contexto.applicationContext.filesDir, "listas.json")
        archivo = f
        _listas.value = leer(f)
    }

    private fun leer(f: File): List<ListaRep> {
        val lista = mutableListOf<ListaRep>()
        try {
            if (f.exists()) {
                val a = JSONArray(f.readText())
                for (i in 0 until a.length()) {
                    val o = a.getJSONObject(i)
                    val e = o.getJSONArray("entradas")
                    lista += ListaRep(
                        o.getString("id"), o.getString("nombre"),
                        (0 until e.length()).map { j -> e.getJSONObject(j).let { EntradaLista(it.optString("uri"), it.optString("ruta")) } },
                        o.optLong("modificada", 0),
                    )
                }
            }
        } catch (e: Exception) {
            Log.w("D011", "No se pudieron leer las listas", e)
        }
        if (lista.none { it.esFavoritos }) lista.add(0, ListaRep(FAVORITOS, "Favoritos", emptyList()))
        return lista
    }

    private fun guardar(nuevas: List<ListaRep>) {
        _listas.value = nuevas
        val f = archivo ?: return
        val a = JSONArray()
        for (l in nuevas) {
            val e = JSONArray()
            for (x in l.entradas) e.put(JSONObject().put("uri", x.uri).put("ruta", x.ruta))
            a.put(JSONObject().put("id", l.id).put("nombre", l.nombre).put("modificada", l.modificada).put("entradas", e))
        }
        try {
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(a.toString())
            tmp.renameTo(f)
        } catch (e: Exception) {
            Log.w("D011", "No se pudieron guardar las listas", e)
        }
    }

    private fun cambiar(id: String, cambio: (ListaRep) -> ListaRep) =
        guardar(_listas.value.map { if (it.id == id) cambio(it).copy(modificada = System.currentTimeMillis()) else it })

    fun lista(id: String) = _listas.value.firstOrNull { it.id == id }

    fun entrada(c: Cancion) = EntradaLista(c.uri, c.ruta)
    fun entrada(t: Tema) = Biblioteca.buscarTema(t)?.let(::entrada) ?: EntradaLista(t.uri, "")

    /** Las canciones de la lista que siguen en la biblioteca (por dirección o, si cambió, por ruta). */
    fun canciones(l: ListaRep, biblioteca: List<Cancion>): List<Cancion> {
        val porRuta by lazy { biblioteca.associateBy { it.ruta } }
        return l.entradas.mapNotNull { e -> Biblioteca.buscarPorUri(e.uri) ?: porRuta[e.ruta] }
    }

    fun crear(nombre: String, entradas: List<EntradaLista> = emptyList()): String {
        val id = UUID.randomUUID().toString()
        guardar(_listas.value + ListaRep(id, nombre.trim().ifEmpty { "Lista" }, entradas))
        return id
    }

    fun renombrar(id: String, nombre: String) = cambiar(id) { it.copy(nombre = nombre.trim().ifEmpty { it.nombre }) }

    fun borrar(ids: Collection<String>) = guardar(_listas.value.filter { it.id !in ids || it.esFavoritos })

    fun agregar(id: String, entradas: List<EntradaLista>) = cambiar(id) { it.copy(entradas = it.entradas + entradas) }

    fun quitar(id: String, indices: Collection<Int>) =
        cambiar(id) { l -> l.copy(entradas = l.entradas.filterIndexed { i, _ -> i !in indices }) }

    fun reemplazar(id: String, entradas: List<EntradaLista>) = cambiar(id) { it.copy(entradas = entradas) }

    fun esFavorito(uri: String?): Boolean = uri != null && lista(FAVORITOS)?.entradas?.any { it.uri == uri } == true

    fun alternarFavorito(c: Cancion?) {
        c ?: return
        if (esFavorito(c.uri)) cambiar(FAVORITOS) { l -> l.copy(entradas = l.entradas.filter { it.uri != c.uri }) }
        else agregar(FAVORITOS, listOf(entrada(c)))
    }

    /** Las que siguen sin estar en la biblioteca (archivos borrados o en carpetas ocultas). */
    fun quitarInvalidas(id: String, biblioteca: List<Cancion>) {
        val rutas = biblioteca.mapTo(HashSet()) { it.ruta }
        cambiar(id) { l -> l.copy(entradas = l.entradas.filter { Biblioteca.buscarPorUri(it.uri) != null || it.ruta in rutas }) }
    }

    // --------------------------------------------------------------------- .m3u8

    fun m3u(l: ListaRep, biblioteca: List<Cancion>): String = buildString {
        append("#EXTM3U\n")
        for (c in canciones(l, biblioteca)) {
            append("#EXTINF:").append(c.duracion / 1000).append(',')
            append(listOfNotNull(c.artista, c.tituloVisible).joinToString(" - ")).append('\n')
            append(c.ruta).append('\n')
        }
    }

    /** Lee un .m3u/.m3u8 y busca cada línea en la biblioteca (por ruta completa o por el final). */
    fun desdeM3u(texto: String, biblioteca: List<Cancion>): List<EntradaLista> {
        val porRuta = biblioteca.associateBy { it.ruta }
        val porNombre = biblioteca.groupBy { it.nombre.lowercase() }
        return texto.lines().map { it.trim().removePrefix("﻿") }.filter { it.isNotEmpty() && !it.startsWith("#") }
            .mapNotNull { linea ->
                val ruta = Uri.decode(linea.removePrefix("file://")).replace('\\', '/')
                val c = porRuta[ruta]
                    ?: porNombre[ruta.substringAfterLast('/').lowercase()]?.let { cs ->
                        cs.firstOrNull { ruta.endsWith(it.ruta.substringAfter("/0/")) } ?: cs.first()
                    }
                c?.let(::entrada)
            }
    }
}
