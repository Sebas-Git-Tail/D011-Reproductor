package com.sebastian.d011

import android.content.Context
import androidx.core.content.edit
import androidx.media3.common.Player
import org.json.JSONArray

/** Lo que se recuerda entre una vez y otra: la lista, el tema, el punto donde iba, el volumen y los modos. */
class Ajustes(contexto: Context) {
    private val p = contexto.getSharedPreferences("d011", Context.MODE_PRIVATE)

    var volumen: Int
        get() = p.getInt("volumen", 70)
        set(v) = p.edit { putInt("volumen", v) }

    // Desde la 1.3.0 el panel (con la biblioteca) arranca abierto
    var listaVisible: Boolean
        get() = p.getBoolean("lista_visible", true)
        set(v) = p.edit { putBoolean("lista_visible", v) }

    /** Pestaña del panel: 0 cola, 1 canciones, 2 álbumes, 3 artistas, 4 carpetas. */
    var pestana: Int
        get() = p.getInt("pestana", 1)
        set(v) = p.edit { putInt("pestana", v) }

    /** Panel agrandado (el visor queda en una línea). */
    var panelGrande: Boolean
        get() = p.getBoolean("panel_grande", false)
        set(v) = p.edit { putBoolean("panel_grande", v) }

    /** Carpetas ocultas de la biblioteca (rutas completas; también se ocultan sus subcarpetas). */
    var listaNegra: Set<String>
        get() = p.getStringSet("lista_negra", emptySet())!!.toSet()
        set(v) = p.edit { putStringSet("lista_negra", v.toSet()) }

    /** Ya se ocultaron las notas de voz de WhatsApp la primera vez (no se repite si las muestra). */
    var ocultasIniciales: Boolean
        get() = p.getBoolean("ocultas_iniciales", false)
        set(v) = p.edit { putBoolean("ocultas_iniciales", v) }

    /** Ya se vio (o se saltó) la introducción de Doll: no vuelve a salir sola. */
    var introVista: Boolean
        get() = p.getBoolean("intro_vista", false)
        set(v) = p.edit { putBoolean("intro_vista", v) }

    var aleatorio: Boolean
        get() = p.getBoolean("aleatorio", false)
        set(v) = p.edit { putBoolean("aleatorio", v) }

    var repetir: Int
        get() = p.getInt("repetir", Player.REPEAT_MODE_OFF)
        set(v) = p.edit { putInt("repetir", v) }

    val actual: Int get() = p.getInt("actual", 0)
    val posicion: Long get() = p.getLong("posicion", 0)

    fun temas(): List<Tema> = try {
        val a = JSONArray(p.getString("lista", "[]"))
        (0 until a.length()).mapNotNull { i ->
            val par = a.optJSONArray(i) ?: return@mapNotNull null
            val uri = par.optString(0)
            if (uri.isEmpty()) null else Tema(uri, par.optString(1))
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun guardarLista(temas: List<Tema>, actual: Int, posicion: Long) {
        val a = JSONArray()
        for (t in temas) a.put(JSONArray().put(t.uri).put(t.nombre))
        p.edit {
            putString("lista", a.toString())
            putInt("actual", actual)
            putLong("posicion", posicion)
        }
    }

    fun guardarPosicion(actual: Int, posicion: Long) = p.edit {
        putInt("actual", actual)
        putLong("posicion", posicion)
    }
}
