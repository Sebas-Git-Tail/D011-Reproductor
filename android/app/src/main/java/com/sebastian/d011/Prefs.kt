package com.sebastian.d011

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.edit
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** Las pestañas de la pantalla de inicio, en el orden de Phocid. */
enum class Pestana(val id: String, val texto: String, val ruso: String) {
    PISTAS("pistas", "Pistas", "ТРЕКИ"), ALBUMES("albumes", "Álbumes", "АЛЬБОМЫ"), ARTISTAS("artistas", "Artistas", "АРТИСТЫ"),
    ARTISTAS_ALBUM("artistasalbum", "Artistas del álbum", "АРТ. АЛЬБОМА"), GENEROS("generos", "Géneros", "ЖАНРЫ"),
    LISTAS("listas", "Listas de reproducción", "ПЛЕЙЛИСТЫ"), CARPETAS("carpetas", "Carpetas", "ПАПКИ");

    companion object {
        fun de(id: String) = entries.firstOrNull { it.id == id }
    }
}

/** Cómo se ve una lista (Ver configuración): cuadrícula (0 = lista), orden y sentido. */
data class Vista(val cuadricula: Int, val orden: Orden, val ascendente: Boolean)

/**
 * Las preferencias (Preferencias de Phocid). Cada una es un estado de Compose: al cambiarla, la
 * pantalla se actualiza sola. Se guardan en las mismas SharedPreferences que [Ajustes].
 */
class Prefs private constructor(contexto: Context) {
    companion object {
        @Volatile private var unica: Prefs? = null
        fun de(contexto: Context): Prefs = unica ?: synchronized(this) {
            unica ?: Prefs(contexto.applicationContext).also { unica = it }
        }
        /** Sube cuando la introducción cambia: vuelve a salir una vez. */
        const val INTRO_REVISION = 2
    }

    private val p: SharedPreferences = contexto.getSharedPreferences("d011", Context.MODE_PRIVATE)

    private abstract inner class Pref<T>(val clave: String) : ReadWriteProperty<Any?, T> {
        abstract fun leer(): T
        abstract fun escribir(e: SharedPreferences.Editor, v: T)
        val estado: MutableState<T> by lazy { mutableStateOf(leer()) }
        override fun getValue(thisRef: Any?, property: KProperty<*>): T = estado.value
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
            estado.value = value
            p.edit { escribir(this, value) }
        }
    }

    private fun bool(clave: String, d: Boolean) = object : Pref<Boolean>(clave) {
        override fun leer() = p.getBoolean(clave, d)
        override fun escribir(e: SharedPreferences.Editor, v: Boolean) { e.putBoolean(clave, v) }
    }

    private fun entero(clave: String, d: Int) = object : Pref<Int>(clave) {
        override fun leer() = p.getInt(clave, d)
        override fun escribir(e: SharedPreferences.Editor, v: Int) { e.putInt(clave, v) }
    }

    private fun real(clave: String, d: Float) = object : Pref<Float>(clave) {
        override fun leer() = p.getFloat(clave, d)
        override fun escribir(e: SharedPreferences.Editor, v: Float) { e.putFloat(clave, v) }
    }

    private fun texto(clave: String, d: String) = object : Pref<String>(clave) {
        override fun leer() = p.getString(clave, d) ?: d
        override fun escribir(e: SharedPreferences.Editor, v: String) { e.putString(clave, v) }
    }

    // ---------------------------------------------------------------------- Interfaz

    /** 0 = seguir el sistema, 1 = claro, 2 = oscuro. */
    var temaOscuro by entero("tema_oscuro", 0)
    /** 0 = Material You, 1 = D011 (la estética de Doll: negro y rojo), 2 = personalizado. */
    var colorTema by entero("color_tema", 1)
    var matiz by real("matiz", 350f)
    var croma by real("croma", 60f)
    var colorSegunArte by bool("color_segun_arte", false)
    var negroPuro by bool("negro_puro", true)
    /** Doll de fondo, apagada detrás de todo (como desde la 1.4.0). */
    var dollFondo by bool("doll_fondo", true)
    /** Letra de terminal (monoespaciada) en toda la app. */
    var letraTerminal by bool("letra_terminal", true)
    /** 0 = preferir vibrantes, 1 = preferir sombríos, 2 = solo vibrantes, 3 = solo sombríos. */
    var extraccion by entero("extraccion", 1)
    /** 0 = cuadrado, 1 = cuadrado redondeado, 2 = círculo. */
    var formaArte by entero("forma_arte", 0)
    var escala by real("escala", 1f)
    var umbral by real("umbral", 1f)
    /** Botones de la notificación, además de los de siempre: «repetir», «aleatorio», «favorito». */
    var botonesNotificacion by texto("botones_notificacion", "repetir,aleatorio")
    /** 0 = nunca, 1 = solo en el reproductor, 2 = siempre. */
    var arteAlta by entero("arte_alta", 1)
    var indicePulgar by bool("indice_pulgar", false)
    var separador by texto("separador", " & ")

    // ------------------------------------------------------------- Pantalla de inicio

    var pestanas by texto("pestanas", Pestana.entries.joinToString(",") { it.id })
    var pestanasOcultas by texto("pestanas_ocultas", "")
    var pestanasDesplazables by bool("pestanas_desplazables", true)
    /** 0 = solo texto, 1 = solo ícono, 2 = texto e ícono. */
    var estiloPestanas by entero("estilo_pestanas", 0)
    var raizCarpetas by texto("raiz_carpetas", "")
    var tarjetasColor by bool("tarjetas_color", false)
    /** Al tocar una canción: 0 = reproducir todo, 1 = reproducir (solo esa), 2 = abrir el menú. */
    var accionClic by entero("accion_clic", 0)
    var pestanaActual by texto("pestana_actual", Pestana.PISTAS.id)

    // ------------------------------------------------------------ Reproduciendo ahora

    /** 0 = por defecto, 1 = sin fila. */
    var disenoReproductor by entero("diseno_reproductor", 0)
    /** Con la estética de Doll el reproductor es el visor rojo; si no, toma el color de la carátula. */
    var reproductorColor by bool("reproductor_color", false)
    var fondoColorido by bool("fondo_colorido", false)
    var deslizarQuitar by bool("deslizar_quitar", false)
    /** 0 = por defecto, 1 = dos líneas, 2 = deshabilitada. */
    var letras by entero("letras", 0)
    var escalaLetra by real("escala_letra", 1f)
    var letraAutomatica by bool("letra_automatica", true)
    var tiempoRestante by bool("tiempo_restante", false)

    // ------------------------------------------------------------------- Reproducción

    var reproducirAlConectar by bool("reproducir_al_conectar", false)
    var pausarPerdidaFoco by bool("pausar_perdida_foco", true)
    var barajarEnRepeticion by bool("barajar_en_repeticion", true)
    var descargaAudio by bool("descarga_audio", false)
    var velocidad by real("velocidad", 1f)
    var tono by real("tono", 0f)                 // semitonos
    var sincronizarTono by bool("sincronizar_tono", false)

    // ---------------------------------------------------------------------- Otras

    var introRevision by entero("intro_revision", if (p.getBoolean("intro_vista", false)) 1 else 0)

    // ---------------------------------------------------------- listas y cuadrículas

    private val vistas = HashMap<String, MutableState<Vista>>()

    fun vista(lugar: String, defecto: Vista): Vista = estadoVista(lugar, defecto).value

    private fun estadoVista(lugar: String, defecto: Vista) = vistas.getOrPut(lugar) {
        mutableStateOf(
            Vista(
                p.getInt("vista_${lugar}_cuadricula", defecto.cuadricula),
                Orden.entries.firstOrNull { it.name == p.getString("vista_${lugar}_orden", null) } ?: defecto.orden,
                p.getBoolean("vista_${lugar}_asc", defecto.ascendente),
            )
        )
    }

    fun ponerVista(lugar: String, v: Vista) {
        estadoVista(lugar, v).value = v
        p.edit {
            putInt("vista_${lugar}_cuadricula", v.cuadricula)
            putString("vista_${lugar}_orden", v.orden.name)
            putBoolean("vista_${lugar}_asc", v.ascendente)
        }
    }

    fun pestanasVisibles(): List<Pestana> {
        val ocultas = pestanasOcultas.split(',').toSet()
        val orden = pestanas.split(',').mapNotNull { Pestana.de(it) }
        val todas = orden + Pestana.entries.filter { it !in orden }
        return todas.filter { it.id !in ocultas }.ifEmpty { listOf(Pestana.PISTAS) }
    }

    fun pestanasEnOrden(): List<Pestana> {
        val orden = pestanas.split(',').mapNotNull { Pestana.de(it) }
        return orden + Pestana.entries.filter { it !in orden }
    }
}
