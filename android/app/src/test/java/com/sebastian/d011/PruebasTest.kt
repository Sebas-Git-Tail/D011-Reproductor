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

class IndiceTest {
    private val raiz = "/storage/emulated/0"
    private val raices = listOf(raiz, "/storage/1A2B-3C4D")
    private val wa = "$raiz/Android/media/com.whatsapp/WhatsApp/Media"

    private fun c(carpeta: String, nombre: String, titulo: String? = null, artista: String? = null, album: String? = null, pista: Int = 0) =
        Cancion("content://x/$carpeta/$nombre", nombre, carpeta, titulo, artista, album, 1000, pista)

    private val canciones = listOf(
        c("$raiz/Music/Rock", "02 b.mp3", "Bé", "Banda", "Disco", 2),
        c("$raiz/Music/Rock", "01 a.mp3", "Canción", "Banda", "Disco", 1),
        c("$raiz/Music/Rock/Vivo", "x.mp3", null, null, null),
        c("$wa/WhatsApp Voice Notes/202647", "PTT-1.opus"),
        c("$wa/WhatsApp Voice Notes/202648", "PTT-2.opus"),
        c("$wa/WhatsApp Audio", "AUD-1.mp3", "Tema", "Otro", "Disco"),
        c("/storage/1A2B-3C4D/Música", "10 z.flac", "Zeta", "Otro", null),
    )

    @Test
    fun listaNegraOcultaSubcarpetasPeroNoParecidas() {
        val negra = setOf("$raiz/Music/Rock")
        assertTrue(Indice.oculta("$raiz/Music/Rock", negra))
        assertTrue(Indice.oculta("$raiz/Music/Rock/Vivo", negra))
        assertFalse(Indice.oculta("$raiz/Music/Rocks", negra))
        assertEquals(4, Indice.visibles(canciones, negra).size)
    }

    @Test
    fun notasDeVozDeWhatsAppArrancanOcultas() {
        assertEquals(setOf("$wa/WhatsApp Voice Notes"), Indice.ocultasAlEmpezar(canciones))
        val visibles = Indice.visibles(canciones, Indice.ocultasAlEmpezar(canciones))
        assertFalse(visibles.any { it.nombre.startsWith("PTT") })
        assertTrue(visibles.any { it.nombre == "AUD-1.mp3" })      // «WhatsApp Audio» no se oculta
    }

    @Test
    fun ancestrosParaElegirQueOcultar() {
        val a = Indice.ancestros("$wa/WhatsApp Voice Notes/202648", raices, maximo = 3)
        assertEquals(listOf("$wa/WhatsApp Voice Notes/202648", "$wa/WhatsApp Voice Notes", wa), a)
        assertEquals(listOf("$raiz/Music"), Indice.ancestros("$raiz/Music", raices))   // nunca la raíz
        assertEquals("Music/Rock", Indice.rutaVisible("$raiz/Music/Rock", raices))
        assertEquals("Música", Indice.rutaVisible("/storage/1A2B-3C4D/Música", raices))
    }

    @Test
    fun buscarSinTildesNiMayusculas() {
        assertEquals(listOf("01 a.mp3"), Indice.buscar(canciones, "cancion BANDA").map { it.nombre })
        assertEquals(listOf("10 z.flac"), Indice.buscar(canciones, "música").map { it.nombre })   // por carpeta
        assertEquals(canciones.size, Indice.buscar(canciones, "  ").size)
    }

    @Test
    fun agrupa() {
        val albumes = Indice.albumes(canciones)
        val disco = albumes.first { it.nombre == "Disco" }
        assertEquals(listOf("01 a.mp3", "02 b.mp3", "AUD-1.mp3"), disco.canciones.map { it.nombre })   // por pista
        assertEquals("(Banda)", disco.detalle)                 // el artista deducido, entre paréntesis
        assertTrue(albumes.any { it.nombre == "Vivo" })        // sin etiqueta: el nombre de la carpeta
        val artistas = Indice.artistas(canciones)
        assertTrue(artistas.any { it.nombre == Indice.SIN_ARTISTA } && artistas.any { it.nombre == "Banda" })
        assertEquals("1 álbum · 2 pistas", artistas.first { it.nombre == "Banda" }.detalle)
        assertEquals(listOf("Canción", "Bé", "Tema", "x", "Zeta").sorted(), Indice.canciones(canciones.take(3) + canciones.drop(5)).map { it.tituloVisible }.sorted())
        assertEquals(1, Indice.buscarGrupos(albumes, "disco").size)
    }

    @Test
    fun separaArtistasYGeneros() {
        assertEquals(listOf("CG5", "JT Music"), Indice.separarArtistas("CG5 & JT Music"))
        assertEquals(listOf("A", "B", "C"), Indice.separarArtistas("A feat. B, C"))
        assertEquals(listOf("Lil Nas X"), Indice.separarArtistas("Lil Nas X"))
        assertEquals(listOf("Rock", "Pop"), Indice.separarGeneros("Rock; Pop"))
        val cs = listOf(
            Cancion("u1", "a.mp3", "/m", "a", "CG5 & JT Music", "X", 1, 0),
            Cancion("u2", "b.mp3", "/m", "b", "CG5", "Y", 1, 0),
        )
        val porNombre = Indice.artistas(cs).associateBy { it.nombre }
        assertEquals(2, porNombre.getValue("CG5").canciones.size)
        assertEquals(1, porNombre.getValue("JT Music").canciones.size)
        assertEquals("2 álbumes · 2 pistas", porNombre.getValue("CG5").detalle)
    }

    @Test
    fun arbolDeCarpetas() {
        val cs = listOf("musica", "musica2/Album", "musica/Disco 2", "musica10").map { c("$raiz/m/$it", "a.mp3") } +
            c("$raiz/Download", "b.mp3")
        assertEquals(raiz, Indice.raizComun(cs.map { it.carpeta }))
        val arbol = Indice.arbol(cs)
        assertEquals(listOf("Download", "m"), arbol.subcarpetas.map { it.nombre })
        val m = arbol.subcarpetas[1]
        assertEquals(listOf("musica", "musica2", "musica10"), m.subcarpetas.map { it.nombre })   // orden natural
        assertEquals(4, m.todas.size)
        assertEquals("3 carpetas · 4 pistas", Indice.detalleCarpeta(m))
        assertEquals("Disco 2", arbol.buscar("$raiz/m/musica/Disco 2")?.nombre)
        // Todo en una sola carpeta: la raíz es la de arriba, así se ve la carpeta
        assertEquals("$raiz/m", Indice.raizComun(listOf("$raiz/m/musica")))
    }

    @Test
    fun ordena() {
        val cs = listOf(c("/m", "b.mp3", "B", "Zeta"), c("/m", "a.mp3", "A", "Alfa"), c("/m", "c.mp3", "C", null))
        assertEquals(listOf("A", "B", "C"), Indice.ordenarCanciones(cs, Orden.TITULO, true).map { it.tituloVisible })
        assertEquals(listOf("C", "B", "A"), Indice.ordenarCanciones(cs, Orden.TITULO, false).map { it.tituloVisible })
        assertEquals(listOf("A", "B", "C"), Indice.ordenarCanciones(cs, Orden.ARTISTA, true).map { it.tituloVisible })   // sin artista al final
        assertEquals("01:02:03", Indice.duracionLarga(3723_000))
        assertEquals("03:45", Indice.duracionLarga(225_000))
    }
}

class LetrasTest {
    @Test
    fun lrcSincronizada() {
        val l = Letras.desdeTexto("[ar:Alguien]\n[00:01.50]Hola\n[00:03.00][00:10.00]Estribillo\n[00:05]Chau")!!
        assertTrue(l.sincronizada)
        assertEquals(listOf("Hola", "Estribillo", "Chau", "Estribillo"), l.lineas.map { it.texto })
        assertEquals(1500L, l.lineas[0].ms)
        assertEquals(-1, l.indice(1000))
        assertEquals(1, l.indice(4000))
        assertEquals(3, l.indice(60_000))
    }

    @Test
    fun deCorrido() {
        val l = Letras.desdeTexto("\nPrimera\r\nSegunda\n\n")!!
        assertFalse(l.sincronizada)
        assertEquals(listOf("Primera", "Segunda"), l.lineas.map { it.texto })
        assertEquals(null, Letras.desdeTexto("   "))
    }

    @Test
    fun usltDeId3() {
        // UTF-8, idioma «spa», descripción vacía, texto
        val datos = byteArrayOf(3, 's'.code.toByte(), 'p'.code.toByte(), 'a'.code.toByte(), 0) + "La letra".toByteArray()
        assertEquals("La letra", Letras.desdeUslt(datos))
        // UTF-16 con BOM
        val u16 = byteArrayOf(1, 'e'.code.toByte(), 'n'.code.toByte(), 'g'.code.toByte(), 0xFF.toByte(), 0xFE.toByte(), 0, 0) +
            "Hi".toByteArray(Charsets.UTF_16LE).let { byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + it }
        assertEquals("Hi", Letras.desdeUslt(u16))
    }
}
