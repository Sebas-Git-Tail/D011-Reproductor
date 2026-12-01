package com.sebastian.d011

import java.nio.charset.Charset

data class LineaLetra(val ms: Long?, val texto: String)

/** La letra de la canción: sincronizada (LRC, con tiempos) o de corrido. */
class Letra(val lineas: List<LineaLetra>) {
    val sincronizada = lineas.any { it.ms != null }

    /** La línea que corresponde a ese momento (-1 antes de la primera). */
    fun indice(posicion: Long): Int {
        if (!sincronizada) return -1
        var r = -1
        for ((i, l) in lineas.withIndex()) {
            val ms = l.ms ?: continue
            if (ms <= posicion) r = i else break
        }
        return r
    }
}

/**
 * Leer la letra de las etiquetas del archivo (como «Extracción avanzada de metadatos» de Phocid):
 * USLT en los mp3 y LYRICS en los flac, ogg y opus. Si trae tiempos [mm:ss.xx], es LRC.
 */
object Letras {
    private val tiempo = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val etiquetaLrc = Regex("""^\[[a-zA-Z]+:.*]$""")
    val CLAVES_VORBIS = setOf("LYRICS", "UNSYNCEDLYRICS", "UNSYNCED LYRICS", "LYRIC")

    fun desdeTexto(texto: String?): Letra? {
        if (texto.isNullOrBlank()) return null
        val renglones = texto.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val conTiempo = renglones.count { tiempo.containsMatchIn(it) }
        if (conTiempo >= 2) {
            val lineas = mutableListOf<LineaLetra>()
            for (r in renglones) {
                val ms = tiempo.findAll(r).toList()
                if (ms.isEmpty()) continue
                val resto = r.substring(ms.last().range.last + 1).trim()
                for (m in ms) {
                    val (min, seg, frac) = m.destructured
                    val f = when (frac.length) { 0 -> 0L; 1 -> frac.toLong() * 100; 2 -> frac.toLong() * 10; else -> frac.take(3).toLong() }
                    lineas += LineaLetra(min.toLong() * 60_000 + seg.toLong() * 1000 + f, resto)
                }
            }
            return Letra(lineas.sortedBy { it.ms }).takeIf { it.lineas.isNotEmpty() }
        }
        val lineas = renglones.filter { !etiquetaLrc.matches(it.trim()) }.map { LineaLetra(null, it.trim()) }
            .dropWhile { it.texto.isEmpty() }.dropLastWhile { it.texto.isEmpty() }
        return Letra(lineas).takeIf { it.lineas.isNotEmpty() }
    }

    /** El cuadro USLT de ID3: codificación, idioma (3), descripción terminada en cero y el texto. */
    fun desdeUslt(datos: ByteArray): String? {
        if (datos.size < 5) return null
        val codificacion = datos[0].toInt()
        val juego: Charset = when (codificacion) {
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> Charsets.ISO_8859_1
        }
        val ancho = if (codificacion == 1 || codificacion == 2) 2 else 1
        var i = 4
        // Salta la descripción
        while (i + ancho <= datos.size) {
            if ((0 until ancho).all { datos[i + it].toInt() == 0 }) { i += ancho; break }
            i += ancho
        }
        if (i >= datos.size) return null
        var texto = String(datos, i, datos.size - i, juego)
        // En UTF-16 con BOM, la descripción y el texto traen cada uno el suyo
        if (codificacion == 1 && !texto.isEmpty() && texto[0] == '﻿') texto = texto.substring(1)
        return texto.trimEnd('\u0000').ifBlank { null }
    }
}
