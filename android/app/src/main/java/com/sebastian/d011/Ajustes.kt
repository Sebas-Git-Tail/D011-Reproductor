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

    var listaVisible: Boolean
        get() = p.getBoolean("lista_visible", false)
        set(v) = p.edit { putBoolean("lista_visible", v) }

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
