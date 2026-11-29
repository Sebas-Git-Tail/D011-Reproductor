package com.sebastian.d011

import java.text.Normalizer

/** Una canción de la biblioteca (lo que da el índice de Android). */
data class Cancion(
    val uri: String,
    val nombre: String,            // nombre del archivo
    val carpeta: String,           // ruta completa de la carpeta, sin «/» al final
    val titulo: String?,
    val artista: String?,
    val album: String?,
    val duracion: Long,            // ms
    val pista: Int,                // disco*1000 + pista, como lo guarda Android (0 = sin número)
) {
    val tema get() = Tema(uri, nombre)
    val tituloVisible get() = titulo ?: nombre.substringBeforeLast('.')
}

/** Un álbum, un artista o una carpeta, con sus canciones ya ordenadas. */
data class Grupo(val clave: String, val nombre: String, val detalle: String, val canciones: List<Cancion>)

/**
 * La parte de la biblioteca que no depende de Android: agrupar, ordenar, buscar y la lista negra
 * de carpetas. (La versión de PC hace lo mismo en Python.)
 */
object Indice {
    const val SIN_ARTISTA = "(sin artista)"
    const val SIN_ALBUM = "(sin álbum)"

    /** Carpetas que arrancan ocultas: las notas de voz de WhatsApp. */
    private val OCULTAS_AL_EMPEZAR = setOf("whatsapp voice notes", "whatsapp business voice notes")

    private fun sinBarra(ruta: String) = ruta.trimEnd('/').ifEmpty { "/" }

    /** ¿La carpeta está en la lista negra (ella o alguna de las que la contienen)? */
    fun oculta(carpeta: String, negra: Collection<String>): Boolean {
        val c = sinBarra(carpeta)
        return negra.any { n ->
            val o = sinBarra(n)
            c == o || c.startsWith(if (o == "/") "/" else "$o/")
        }
    }

    fun visibles(canciones: List<Cancion>, negra: Collection<String>): List<Cancion> =
        if (negra.isEmpty()) canciones else canciones.filter { !oculta(it.carpeta, negra) }

    /** La raíz de almacenamiento que contiene la carpeta («/storage/emulated/0»), o null. */
    fun raizDe(carpeta: String, raices: Collection<String>): String? =
        raices.map(::sinBarra).filter { carpeta == it || carpeta.startsWith("$it/") }.maxByOrNull { it.length }

    /** La carpeta sin la raíz de almacenamiento delante («Music/Rock»), para mostrar. */
    fun rutaVisible(carpeta: String, raices: Collection<String>): String {
        val raiz = raizDe(carpeta, raices) ?: return carpeta
        return carpeta.removePrefix(raiz).trimStart('/').ifEmpty { "/" }
    }

    /**
     * Para el diálogo «Ocultar carpeta»: la carpeta y las que la contienen, de la más honda a la más
     * alta (sin llegar a la raíz del almacenamiento, que ocultaría todo). Como mucho [maximo].
     */
    fun ancestros(carpeta: String, raices: Collection<String>, maximo: Int = 5): List<String> {
        val raiz = raizDe(carpeta, raices)
        val lista = mutableListOf<String>()
        var c = sinBarra(carpeta)
        while (lista.size < maximo && c.length > 1 && c != raiz) {
            lista += c
            c = c.substringBeforeLast('/', "").ifEmpty { "/" }
        }
        return lista
    }

    /** Las carpetas de notas de voz de WhatsApp que hay, para ocultarlas la primera vez. */
    fun ocultasAlEmpezar(canciones: List<Cancion>): Set<String> {
        val resultado = sortedSetOf<String>()
        for (c in canciones.map { it.carpeta }.toSet()) {
            val partes = c.split('/')
            val i = partes.indexOfFirst { it.lowercase() in OCULTAS_AL_EMPEZAR }
            if (i > 0) resultado += partes.subList(0, i + 1).joinToString("/")
        }
        return resultado
    }

    // ------------------------------------------------------------------------- buscar

    private val marcas = Regex("\\p{Mn}+")

    /** Minúsculas y sin tildes («Canción» → «cancion»). */
    fun normalizar(texto: String): String =
        marcas.replace(Normalizer.normalize(texto.lowercase(), Normalizer.Form.NFD), "")

    private fun palabras(busqueda: String) = normalizar(busqueda).split(' ').filter { it.isNotBlank() }

    /** Todas las palabras tienen que estar en el título, el artista, el álbum, el archivo o la carpeta. */
    fun buscar(canciones: List<Cancion>, busqueda: String): List<Cancion> {
        val p = palabras(busqueda)
        if (p.isEmpty()) return canciones
        return canciones.filter { c ->
            val texto = normalizar(
                listOfNotNull(c.titulo, c.artista, c.album, c.nombre, c.carpeta.substringAfterLast('/')).joinToString(" ")
            )
            p.all { it in texto }
        }
    }

    fun buscarGrupos(grupos: List<Grupo>, busqueda: String): List<Grupo> {
        val p = palabras(busqueda)
        if (p.isEmpty()) return grupos
        // El grupo aparece si coincide su nombre o alguna de sus canciones
        return grupos.filter { g ->
            val texto = normalizar(g.nombre + " " + g.detalle)
            p.all { it in texto } || buscar(g.canciones, busqueda).isNotEmpty()
        }
    }

    // ---------------------------------------------------------------- ordenar y agrupar

    private val porTitulo = Comparator<Cancion> { a, b ->
        Archivos.ordenNatural.compare(a.tituloVisible, b.tituloVisible).takeIf { it != 0 }
            ?: Archivos.ordenNatural.compare(a.nombre, b.nombre)
    }

    /** Dentro de un álbum: por disco y número de pista, y si no hay, por nombre de archivo. */
    private val porPista = Comparator<Cancion> { a, b ->
        val sa = if (a.pista > 0) a.pista else Int.MAX_VALUE
        val sb = if (b.pista > 0) b.pista else Int.MAX_VALUE
        sa.compareTo(sb).takeIf { it != 0 } ?: Archivos.ordenNatural.compare(a.nombre, b.nombre)
    }

    private val porNombreDeArchivo = Comparator<Cancion> { a, b -> Archivos.ordenNatural.compare(a.nombre, b.nombre) }

    fun canciones(lista: List<Cancion>): List<Cancion> = lista.sortedWith(porTitulo)

    private fun ordenarGrupos(grupos: Collection<Grupo>) =
        grupos.sortedWith { a, b -> Archivos.ordenNatural.compare(a.nombre, b.nombre) }

    fun albumes(lista: List<Cancion>): List<Grupo> = ordenarGrupos(
        // Sin etiqueta de álbum, cada carpeta es un álbum aparte
        lista.groupBy { if (it.album != null) "a:" + it.album else "c:" + it.carpeta }
            .map { (clave, cs) ->
                val artistas = cs.mapNotNull { it.artista }.distinct()
                val detalle = when (artistas.size) {
                    0 -> SIN_ARTISTA
                    1 -> artistas[0]
                    else -> "varios"
                }
                val nombre = cs[0].album ?: cs[0].carpeta.substringAfterLast('/').ifEmpty { SIN_ALBUM }
                Grupo("album:$clave", nombre, detalle, cs.sortedWith(porPista))
            }
    )

    fun artistas(lista: List<Cancion>): List<Grupo> = ordenarGrupos(
        lista.groupBy { it.artista ?: SIN_ARTISTA }.map { (artista, cs) ->
            val albumes = cs.mapNotNull { it.album }.distinct().size
            val ordenadas = cs.sortedWith(compareBy<Cancion, String>(Archivos.ordenNatural) { it.album ?: "￿" }.then(porPista))
            Grupo("artista:$artista", artista, if (albumes == 1) "1 álbum" else "$albumes álbumes", ordenadas)
        }
    )

    fun carpetas(lista: List<Cancion>, raices: Collection<String>): List<Grupo> =
        lista.groupBy { it.carpeta }.map { (carpeta, cs) ->
            val visible = rutaVisible(carpeta, raices)
            Grupo(
                "carpeta:$carpeta",
                carpeta.substringAfterLast('/').ifEmpty { visible },
                visible.substringBeforeLast('/', "").ifEmpty { "/" },
                cs.sortedWith(porNombreDeArchivo),
            )
        }.sortedWith { a, b ->
            // Parte por parte de la ruta, así cada carpeta queda seguida de sus subcarpetas
            val pa = (a.detalle + "/" + a.nombre).split('/')
            val pb = (b.detalle + "/" + b.nombre).split('/')
            (0 until minOf(pa.size, pb.size)).asSequence().map { Archivos.ordenNatural.compare(pa[it], pb[it]) }
                .firstOrNull { it != 0 } ?: pa.size.compareTo(pb.size)
        }
}
