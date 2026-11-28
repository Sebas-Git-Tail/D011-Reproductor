package com.sebastian.d011

/** Una canción de la lista: la dirección (content://…) y el nombre del archivo. */
data class Tema(val uri: String, val nombre: String)

/** Lo que no depende de Android: qué es audio y cómo se ordenan los nombres. */
object Archivos {
    // Lo mismo que la versión de PC salvo wma: Android no lo sabe reproducir.
    val EXTENSIONES = setOf("mp3", "wav", "flac", "ogg", "oga", "opus", "m4a", "aac")

    fun esAudio(nombre: String): Boolean =
        nombre.substringAfterLast('.', "").lowercase() in EXTENSIONES

    private val trozos = Regex("""\d+""")

    /** Parte «tema 10.mp3» en ["tema ", 10, ".mp3"]: texto en las posiciones pares, números en las impares. */
    private fun partes(texto: String): List<String> {
        val lista = mutableListOf<String>()
        var desde = 0
        for (m in trozos.findAll(texto)) {
            lista += texto.substring(desde, m.range.first)
            lista += m.value
            desde = m.range.last + 1
        }
        lista += texto.substring(desde)
        return lista
    }

    private fun compararNumeros(a: String, b: String): Int {
        val x = a.trimStart('0')
        val y = b.trimStart('0')
        return if (x.length != y.length) x.length.compareTo(y.length) else x.compareTo(y)
    }

    /** Orden «natural»: «2 tema» antes que «10 tema», sin distinguir mayúsculas. */
    val ordenNatural = Comparator<String> { a, b ->
        val pa = partes(a)
        val pb = partes(b)
        for (i in 0 until minOf(pa.size, pb.size)) {
            val c = if (i % 2 == 1) compararNumeros(pa[i], pb[i]) else pa[i].lowercase().compareTo(pb[i].lowercase())
            if (c != 0) return@Comparator c
        }
        pa.size.compareTo(pb.size)
    }

    fun formatoTiempo(ms: Long): String {
        val total = maxOf(0L, ms) / 1000
        return "%02d:%02d".format(total / 60, total % 60)
    }
}
