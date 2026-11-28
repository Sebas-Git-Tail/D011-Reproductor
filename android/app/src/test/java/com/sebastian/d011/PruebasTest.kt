package com.sebastian.d011

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

class ArchivosTest {
    @Test
    fun ordenNaturalPoneEl2AntesQueEl10() {
        val nombres = listOf("10 tema.mp3", "2 tema.mp3", "Tema B.mp3", "tema a.mp3", "1 tema.mp3", "02 otro.mp3")
        assertEquals(
            listOf("1 tema.mp3", "02 otro.mp3", "2 tema.mp3", "10 tema.mp3", "tema a.mp3", "Tema B.mp3"),
            nombres.sortedWith(Archivos.ordenNatural),
        )
    }

    @Test
    fun ordenNaturalConNumerosLargos() {
        val a = "pista 99999999999999999999.mp3"
        val b = "pista 100000000000000000000.mp3"
        assertTrue(Archivos.ordenNatural.compare(a, b) < 0)
        assertEquals(0, Archivos.ordenNatural.compare("Hola.mp3", "hola.MP3".replace("MP3", "mp3")))
    }

    @Test
    fun reconoceLosAudios() {
        for (n in listOf("a.mp3", "b.FLAC", "c.ogg", "d.opus", "e.m4a", "f.aac", "g.wav")) assertTrue(n, Archivos.esAudio(n))
        for (n in listOf("a.wma", "portada.jpg", "sin extension", "mp3", "lista.m3u")) assertFalse(n, Archivos.esAudio(n))
    }

    @Test
    fun formatoTiempo() {
        assertEquals("00:00", Archivos.formatoTiempo(-5))
        assertEquals("01:05", Archivos.formatoTiempo(65_999))
        assertEquals("75:00", Archivos.formatoTiempo(4_500_000))
    }
}

class GoertzelTest {
    private fun tono(hz: Double, frecuencia: Int, amplitud: Double = 0.8) =
        ShortArray(Goertzel.MUESTRAS) { (amplitud * 32767 * sin(2 * PI * hz * it / frecuencia)).roundToInt().toShort() }

    @Test
    fun silencioDaCero() {
        val n = Goertzel.niveles(ShortArray(Goertzel.MUESTRAS), 22050)
        assertTrue(n.all { it == 0f })
    }

    @Test
    fun unTonoLevantaSuBandaMasQueLasLejanas() {
        val frecuencias = Goertzel.frecuencias(22050)
        val banda = 12
        val n = Goertzel.niveles(tono(frecuencias[banda], 22050), 22050)
        assertTrue("banda del tono ${n[banda]}", n[banda] > 0.85f)
        assertTrue("banda lejana ${n[2]}", n[2] < n[banda] - 0.3f)
        assertTrue("banda lejana ${n[19]}", n[19] < n[banda] - 0.3f)
    }

    @Test
    fun anda44100YNoPasaDeNyquist() {
        val f = Goertzel.frecuencias(8000)
        assertTrue(f.last() < 4000)
        val n = Goertzel.niveles(tono(1000.0, 44100), 44100)
        assertTrue(n.all { it in 0f..1f })
    }
}

class ActualizadorTest {
    @Test
    fun versiones() {
        assertEquals(listOf(1, 2, 0), Actualizador.versionDeTexto("v1.2.0"))
        assertEquals(listOf(4, 9, 0, 1), Actualizador.versionDeTexto("4.9.0-1"))
        assertNull(Actualizador.versionDeTexto("1.2.0beta"))
        assertTrue(Actualizador.comparar(listOf(1, 10, 0), listOf(1, 9, 9)) > 0)
        assertEquals(0, Actualizador.comparar(listOf(1, 2), listOf(1, 2, 0)))
    }

    @Test
    fun eligeElApkMasNuevo() {
        val json = """[
            {"nombre": "D011-1.2.0.apk", "carpeta": false},
            {"nombre": "D011-1.10.0.apk", "carpeta": false},
            {"nombre": "D011-9.9.9.apk", "carpeta": true},
            {"nombre": "D011-2.0.0.apk.part", "carpeta": false},
            {"nombre": "D011-portable-3.0.0.zip", "carpeta": false},
            {"nombre": "../D011-5.0.0.apk", "carpeta": false}
        ]"""
        val d = Actualizador.elegir(json, "https://ejemplo.test/D011/")!!
        assertEquals("D011-1.10.0.apk", d.nombre)
        assertEquals("1.10.0", d.texto)
        assertEquals("https://ejemplo.test/D011/D011-1.10.0.apk", d.url)
        assertNull(Actualizador.elegir("[]", "x/"))
        assertNull(Actualizador.elegir("<html>", "x/"))
    }

    @Test
    fun raicesSinRepetirYSoloHttps() {
        val config = """{"web_publica": "https://bodrio.seb-dev.fyi",
            "bodrio": ["https://bodrio.seb-dev.fyi/Web/Videos/Bodrio/", "https://otro.ejemplo.test/Web/", "http://inseguro.test/"]}"""
        assertEquals(
            listOf("https://bodrio.seb-dev.fyi/", "https://otro.ejemplo.test/"),
            Actualizador.raices(config),
        )
        assertEquals(listOf("https://bodrio.seb-dev.fyi/"), Actualizador.raices(null))
        assertEquals(listOf("https://bodrio.seb-dev.fyi/"), Actualizador.raices("no es json"))
    }
}
