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
    val artistaAlbum: String? = null,
    val genero: String? = null,
    val anio: Int = 0,
    val agregado: Long = 0,        // segundos (como MediaStore)
    val modificado: Long = 0,
    val tamano: Long = 0,          // bytes
    val mime: String? = null,
) {
    val tema get() = Tema(uri, nombre)
    val tituloVisible get() = titulo ?: nombre.substringBeforeLast('.')
    val ruta get() = "$carpeta/$nombre"
    /** Los artistas por separado («CG5 & JT Music» → CG5, JT Music). */
    val artistas: List<String> get() = Indice.separarArtistas(artista)
    /** Los artistas unidos con « & » (como los muestra Phocid). */
    val artistaVisible: String? get() = artistas.joinToString(" & ").ifEmpty { null }
    val numero: Int get() = if (pista > 0) pista % 1000 else 0
    val disco: Int get() = if (pista >= 1000) pista / 1000 else 0
}

enum class TipoGrupo { ALBUM, ARTISTA, ARTISTA_ALBUM, GENERO, CARPETA, LISTA }

/** Un álbum, un artista, un género o una lista, con sus canciones ya ordenadas. */
data class Grupo(
    val clave: String,
    val nombre: String,
    val detalle: String,
    val canciones: List<Cancion>,
    val tipo: TipoGrupo = TipoGrupo.ALBUM,
    val albumes: Int = 0,
) {
    val duracion: Long get() = canciones.sumOf { it.duracion }
}

/** Una carpeta del árbol de la pestaña «Carpetas»: sus subcarpetas y las canciones que tiene adentro. */
class Carpeta(val ruta: String, val nombre: String, val subcarpetas: List<Carpeta>, val canciones: List<Cancion>) {
    /** Todas, también las de las subcarpetas. */
    val todas: List<Cancion> by lazy { canciones + subcarpetas.flatMap { it.todas } }
    val duracion: Long by lazy { todas.sumOf { it.duracion } }
    val clave get() = "carpeta:$ruta"

    fun buscar(ruta: String): Carpeta? {
        if (ruta == this.ruta) return this
        val hija = subcarpetas.firstOrNull { ruta == it.ruta || ruta.startsWith(it.ruta.trimEnd('/') + "/") } ?: return null
        return hija.buscar(ruta)
    }
}

/** Cómo se ordena una lista (lo que ofrece «Ver configuración»). */
enum class Orden(val texto: String) {
    TITULO("Título"), ARTISTA("Artista"), ALBUM("Álbum"), ARTISTA_ALBUM("Artista del álbum"), ANIO("Año"),
    AGREGADO("Fecha de adición"), MODIFICADO("Fecha de modificación"), ARCHIVO("Nombre del archivo"),
    NUMERO("No. de pista"), NOMBRE("Nombre"), CANT_ALBUMES("Conteo de álbum"), CANT_PISTAS("Conteo de pista"),
    PERSONALIZADO("Personalizado"), DURACION("Duración"),
}

/**
 * La parte de la biblioteca que no depende de Android: agrupar, ordenar, buscar y la lista negra
 * de carpetas. (La versión de PC hace lo mismo en Python.)
 */
object Indice {
    const val SIN_ARTISTA = "<desconocido>"
    const val SIN_ALBUM = "<desconocido>"

    /** Carpetas que arrancan ocultas: las notas de voz de WhatsApp. */
    private val OCULTAS_AL_EMPEZAR = setOf("whatsapp voice notes", "whatsapp business voice notes")

    /** Lo que separa varios artistas en una etiqueta (como Phocid). */
    private val SEPARADORES_ARTISTA = Regex("""\s*(?:&|;|/|＆|,|\s(?:feat\.?|ft\.|featuring|x|vs\.?)\s)\s*""", RegexOption.IGNORE_CASE)
    private val SEPARADORES_GENERO = Regex("""\s*[;/,]\s*""")

    fun separarArtistas(texto: String?): List<String> {
        if (texto.isNullOrBlank()) return emptyList()
        return texto.split(SEPARADORES_ARTISTA).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }

    fun separarGeneros(texto: String?): List<String> {
        if (texto.isNullOrBlank()) return emptyList()
        return texto.split(SEPARADORES_GENERO).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }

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

    // ------------------------------------------------------------------------- textos

    fun plural(n: Int, uno: String, varios: String) = "$n " + if (n == 1) uno else varios
    fun pistas(n: Int) = plural(n, "pista", "pistas")
    fun albumes(n: Int) = plural(n, "álbum", "álbumes")
    fun carpetas(n: Int) = plural(n, "carpeta", "carpetas")

    /** «1:02:03» o «03:45» (como Phocid: con dos cifras). */
    fun duracionLarga(ms: Long): String {
        val t = maxOf(0L, ms) / 1000
        return if (t >= 3600) "%02d:%02d:%02d".format(t / 3600, t / 60 % 60, t % 60) else "%02d:%02d".format(t / 60, t % 60)
    }

    // ------------------------------------------------------------------------- buscar

    private val marcas = Regex("\\p{Mn}+")

    /** Minúsculas y sin tildes («Canción» → «cancion»). */
    fun normalizar(texto: String): String =
        marcas.replace(Normalizer.normalize(texto.lowercase(), Normalizer.Form.NFD), "")

    fun palabras(busqueda: String) = normalizar(busqueda).split(' ').filter { it.isNotBlank() }

    fun coincide(texto: String, palabras: List<String>): Boolean {
        if (palabras.isEmpty()) return true
        val t = normalizar(texto)
        return palabras.all { it in t }
    }

    fun textoDe(c: Cancion) = listOfNotNull(c.titulo, c.artista, c.album, c.nombre, c.carpeta.substringAfterLast('/')).joinToString(" ")

    /** Todas las palabras tienen que estar en el título, el artista, el álbum, el archivo o la carpeta. */
    fun buscar(canciones: List<Cancion>, busqueda: String): List<Cancion> {
        val p = palabras(busqueda)
        if (p.isEmpty()) return canciones
        return canciones.filter { coincide(textoDe(it), p) }
    }

    /** Como Phocid: un grupo aparece si coincide su nombre (o el detalle: el artista de un álbum). */
    fun buscarGrupos(grupos: List<Grupo>, busqueda: String): List<Grupo> {
        val p = palabras(busqueda)
        if (p.isEmpty()) return grupos
        return grupos.filter { g -> coincide(g.nombre + " " + if (g.tipo == TipoGrupo.ALBUM) g.detalle else "", p) }
    }

    // ---------------------------------------------------------------- ordenar y agrupar

    private val natural = Archivos.ordenNatural

    private val porTitulo = Comparator<Cancion> { a, b ->
        natural.compare(a.tituloVisible, b.tituloVisible).takeIf { it != 0 } ?: natural.compare(a.nombre, b.nombre)
    }

    /** Dentro de un álbum: por disco y número de pista, y si no hay, por nombre de archivo. */
    val porPista = Comparator<Cancion> { a, b ->
        val sa = if (a.pista > 0) a.pista else Int.MAX_VALUE
        val sb = if (b.pista > 0) b.pista else Int.MAX_VALUE
        sa.compareTo(sb).takeIf { it != 0 } ?: natural.compare(a.nombre, b.nombre)
    }

    private val porNombreDeArchivo = Comparator<Cancion> { a, b -> natural.compare(a.nombre, b.nombre) }

    private fun texto(t: String?) = t ?: "￿"

    fun comparadorCanciones(orden: Orden): Comparator<Cancion> = when (orden) {
        Orden.ARTISTA -> compareBy<Cancion, String>(natural) { texto(it.artista) }.then(porTitulo)
        Orden.ALBUM -> compareBy<Cancion, String>(natural) { texto(it.album) }.then(porPista)
        Orden.ARTISTA_ALBUM -> compareBy<Cancion, String>(natural) { texto(it.artistaAlbum ?: it.artista) }
            .thenBy(natural) { texto(it.album) }.then(porPista)
        Orden.ANIO -> compareBy<Cancion> { if (it.anio > 0) it.anio else Int.MAX_VALUE }.then(porTitulo)
        Orden.AGREGADO -> compareBy<Cancion> { it.agregado }.then(porTitulo)
        Orden.MODIFICADO -> compareBy<Cancion> { it.modificado }.then(porTitulo)
        Orden.ARCHIVO -> porNombreDeArchivo
        Orden.NUMERO -> porPista
        Orden.DURACION -> compareBy<Cancion> { it.duracion }.then(porTitulo)
        else -> porTitulo
    }

    fun ordenarCanciones(lista: List<Cancion>, orden: Orden, ascendente: Boolean): List<Cancion> {
        if (orden == Orden.PERSONALIZADO) return if (ascendente) lista else lista.reversed()
        val s = lista.sortedWith(comparadorCanciones(orden))
        return if (ascendente) s else s.reversed()
    }

    fun ordenarGrupos(lista: List<Grupo>, orden: Orden, ascendente: Boolean): List<Grupo> {
        if (orden == Orden.PERSONALIZADO) return if (ascendente) lista else lista.reversed()
        val porNombre = compareBy<Grupo, String>(natural) { it.nombre }
        val c = when (orden) {
            Orden.CANT_PISTAS -> compareBy<Grupo> { it.canciones.size }.then(porNombre)
            Orden.CANT_ALBUMES -> compareBy<Grupo> { it.albumes }.then(porNombre)
            Orden.ARTISTA_ALBUM -> compareBy<Grupo, String>(natural) { it.detalle.removeSurrounding("(", ")") }.then(porNombre)
            Orden.ANIO -> compareBy<Grupo> { g -> g.canciones.maxOfOrNull { it.anio }?.takeIf { it > 0 } ?: Int.MAX_VALUE }.then(porNombre)
            Orden.AGREGADO -> compareBy<Grupo> { g -> g.canciones.maxOfOrNull { it.agregado } ?: 0 }.then(porNombre)
            Orden.MODIFICADO -> compareBy<Grupo> { g -> g.canciones.maxOfOrNull { it.modificado } ?: 0 }.then(porNombre)
            else -> porNombre
        }
        val s = lista.sortedWith(c)
        return if (ascendente) s else s.reversed()
    }

    fun canciones(lista: List<Cancion>): List<Cancion> = lista.sortedWith(porTitulo)

    private fun ordenarPorNombre(grupos: Collection<Grupo>) = grupos.sortedWith { a, b -> natural.compare(a.nombre, b.nombre) }

    /** El artista que más se repite (el «artista del álbum» deducido, que Phocid muestra entre paréntesis). */
    private fun artistaDeducido(cs: List<Cancion>): String? =
        cs.flatMap { it.artistas.take(1) }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

    private fun nombreAlbum(c: Cancion) = c.album ?: c.carpeta.substringAfterLast('/').ifEmpty { SIN_ALBUM }

    /** El artista del álbum o, si la etiqueta no lo dice, el deducido entre paréntesis. */
    fun artistaDelAlbum(cs: List<Cancion>): String {
        cs.firstNotNullOfOrNull { it.artistaAlbum }?.let { return it }
        return "(" + (artistaDeducido(cs) ?: SIN_ARTISTA) + ")"
    }

    fun claveAlbum(c: Cancion): String =
        if (c.album != null) "album:" + c.album + "\u0000" + (c.artistaAlbum ?: "") else "album:\u0001" + c.carpeta

    fun albumes(lista: List<Cancion>): List<Grupo> = ordenarPorNombre(
        // Sin etiqueta de álbum, cada carpeta es un álbum aparte
        lista.groupBy(::claveAlbum).map { (clave, cs) ->
            Grupo(clave, nombreAlbum(cs[0]), artistaDelAlbum(cs), cs.sortedWith(porPista), TipoGrupo.ALBUM)
        }
    )

    private fun detalleArtista(cs: List<Cancion>): Pair<Int, String> {
        val n = cs.map(::claveAlbum).distinct().size
        return n to (albumes(n) + " · " + pistas(cs.size))
    }

    private val porAlbumYPista = compareBy<Cancion, String>(natural) { texto(it.album) }.then(porPista)

    fun artistas(lista: List<Cancion>): List<Grupo> {
        val por = LinkedHashMap<String, MutableList<Cancion>>()
        for (c in lista) {
            val nombres = c.artistas.ifEmpty { listOf(SIN_ARTISTA) }
            for (a in nombres) por.getOrPut(a) { mutableListOf() } += c
        }
        return ordenarPorNombre(por.map { (artista, cs) ->
            val (n, detalle) = detalleArtista(cs)
            Grupo("artista:$artista", artista, detalle, cs.sortedWith(porAlbumYPista), TipoGrupo.ARTISTA, n)
        })
    }

    fun artistasDelAlbum(lista: List<Cancion>): List<Grupo> {
        val por = LinkedHashMap<String, MutableList<Cancion>>()
        for ((_, cs) in lista.groupBy(::claveAlbum)) {
            val a = cs.firstNotNullOfOrNull { it.artistaAlbum } ?: artistaDeducido(cs) ?: SIN_ARTISTA
            por.getOrPut(a) { mutableListOf() } += cs
        }
        return ordenarPorNombre(por.map { (artista, cs) ->
            val (n, detalle) = detalleArtista(cs)
            Grupo("artistaalbum:$artista", artista, detalle, cs.sortedWith(porAlbumYPista), TipoGrupo.ARTISTA_ALBUM, n)
        })
    }

    fun generos(lista: List<Cancion>): List<Grupo> {
        val por = LinkedHashMap<String, MutableList<Cancion>>()
        for (c in lista) for (g in separarGeneros(c.genero)) por.getOrPut(g) { mutableListOf() } += c
        return ordenarPorNombre(por.map { (genero, cs) ->
            Grupo("genero:$genero", genero, pistas(cs.size), cs.sortedWith(porTitulo), TipoGrupo.GENERO)
        })
    }

    /** Los álbumes de un artista (para las tarjetas de arriba de su pantalla). */
    fun albumesDe(cs: List<Cancion>): List<Grupo> = albumes(cs)

    /** Busca el grupo de una clave («album:…», «artista:…»…) en la biblioteca. */
    fun grupo(lista: List<Cancion>, clave: String): Grupo? = when {
        clave.startsWith("album:") -> albumes(lista.filter { claveAlbum(it) == clave }).firstOrNull()
        clave.startsWith("artista:") -> artistas(lista).firstOrNull { it.clave == clave }
        clave.startsWith("artistaalbum:") -> artistasDelAlbum(lista).firstOrNull { it.clave == clave }
        clave.startsWith("genero:") -> generos(lista).firstOrNull { it.clave == clave }
        else -> null
    }

    // ----------------------------------------------------------------------- carpetas

    /** La carpeta más honda que contiene a todas (la raíz «automática» de la pestaña Carpetas). */
    fun raizComun(carpetas: Collection<String>): String {
        if (carpetas.isEmpty()) return "/"
        var partes = sinBarra(carpetas.first()).split('/')
        for (c in carpetas) {
            val p = sinBarra(c).split('/')
            var i = 0
            while (i < partes.size && i < p.size && partes[i] == p[i]) i++
            partes = partes.take(i)
        }
        // Si todas están en la misma carpeta, la raíz es la de arriba (así se ve la carpeta)
        val comun = partes.joinToString("/").ifEmpty { "/" }
        return if (carpetas.all { sinBarra(it) == comun } && comun != "/") comun.substringBeforeLast('/', "").ifEmpty { "/" } else comun
    }

    /** El árbol de carpetas desde [raiz] (o la automática), solo con las que tienen música. */
    fun arbol(lista: List<Cancion>, raiz: String? = null): Carpeta {
        val porCarpeta = lista.groupBy { sinBarra(it.carpeta) }
        val r = sinBarra(raiz ?: raizComun(porCarpeta.keys))
        val hijas = HashMap<String, MutableSet<String>>()
        for (c in porCarpeta.keys) {
            if (c != r && !c.startsWith(if (r == "/") "/" else "$r/")) continue
            var actual = c
            while (actual != r) {
                val padre = actual.substringBeforeLast('/', "").ifEmpty { "/" }
                hijas.getOrPut(padre) { mutableSetOf() } += actual
                if (padre.length >= actual.length) break
                actual = padre
            }
        }
        fun armar(ruta: String): Carpeta = Carpeta(
            ruta,
            ruta.substringAfterLast('/').ifEmpty { "/" },
            (hijas[ruta] ?: emptySet()).map(::armar).sortedWith { a, b -> natural.compare(a.nombre, b.nombre) },
            (porCarpeta[ruta] ?: emptyList()).sortedWith(porNombreDeArchivo),
        )
        return armar(r)
    }

    fun detalleCarpeta(c: Carpeta): String {
        val partes = mutableListOf<String>()
        if (c.subcarpetas.isNotEmpty()) partes += carpetas(c.subcarpetas.size)
        partes += pistas(c.todas.size)
        return partes.joinToString(" · ")
    }

    fun ordenarCarpetas(lista: List<Carpeta>, orden: Orden, ascendente: Boolean): List<Carpeta> {
        val porNombre = Comparator<Carpeta> { a, b -> natural.compare(a.nombre, b.nombre) }
        val s = when (orden) {
            Orden.CANT_PISTAS -> lista.sortedWith(compareBy<Carpeta> { it.todas.size }.then(porNombre))
            Orden.MODIFICADO -> lista.sortedWith(compareBy<Carpeta> { c -> c.todas.maxOfOrNull { it.modificado } ?: 0 }.then(porNombre))
            else -> lista.sortedWith(porNombre)
        }
        return if (ascendente) s else s.reversed()
    }
}
