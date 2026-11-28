package com.sebastian.d011

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Actualización desde el servidor de la casa, igual que Bodrio Supremo y Carina (comun-qt/apps):
 * la carpeta /D011/ del servidor se lista con «?formato=json» y se toma el D011-<versión>.apk más nuevo.
 * Primero la dirección pública y después las otras que diga servidor.json (Tailscale).
 */
object Actualizador {
    const val CARPETA = "D011/"
    private const val PUBLICA = "https://bodrio.seb-dev.fyi/"
    private const val CONFIG = PUBLICA + "recursos/servidor.json"
    val PATRON = Regex("""^D011-(\d+\.\d+\.\d+)\.apk$""")

    data class Disponible(val nombre: String, val url: String, val version: List<Int>) {
        val texto get() = version.joinToString(".")
    }

    // ------------------------------------------------------------ partes puras (con pruebas)

    fun versionDeTexto(texto: String): List<Int>? {
        val t = texto.trim().removePrefix("v").removePrefix("V").replace('-', '.')
        if (!Regex("""^\d+(\.\d+)*$""").matches(t)) return null
        return t.split('.').map { it.toInt() }
    }

    fun comparar(a: List<Int>, b: List<Int>): Int {
        for (i in 0 until maxOf(a.size, b.size)) {
            val c = a.getOrElse(i) { 0 }.compareTo(b.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }

    /** El APK más nuevo de la lista que devuelve el servidor ([{"nombre":…,"carpeta":false}, …]). */
    fun elegir(json: String, carpeta: String): Disponible? {
        val lista = try { JSONArray(json) } catch (e: Exception) { return null }
        var mejor: Disponible? = null
        for (i in 0 until lista.length()) {
            val o = lista.optJSONObject(i) ?: continue
            if (o.optBoolean("carpeta")) continue
            val nombre = o.optString("nombre")
            if (nombre.isEmpty() || '/' in nombre || '\\' in nombre) continue
            val m = PATRON.matchEntire(nombre) ?: continue
            val v = versionDeTexto(m.groupValues[1]) ?: continue
            if (mejor == null || comparar(v, mejor.version) > 0)
                mejor = Disponible(nombre, carpeta + URLEncoder.encode(nombre, "UTF-8").replace("+", "%20"), v)
        }
        return mejor
    }

    /** Raíces del servidor ("https://host/") sin repetir: la pública primero y después las de Bodrio. */
    fun raices(config: String?): List<String> {
        val lista = mutableListOf<String>()
        fun agregar(url: String?) {
            if (url.isNullOrBlank()) return
            val u = try { URL(url) } catch (e: Exception) { return }
            if (u.protocol != "https" || u.host.isNullOrEmpty()) return
            val raiz = "https://" + u.host + (if (u.port > 0) ":" + u.port else "") + "/"
            if (raiz !in lista) lista += raiz
        }
        agregar(PUBLICA)
        if (config != null) {
            try {
                val o = JSONObject(config)
                agregar(o.optString("web_publica"))
                val bodrio = o.optJSONArray("bodrio")
                if (bodrio != null) for (i in 0 until bodrio.length()) agregar(bodrio.optString(i))
            } catch (_: Exception) {
            }
        }
        return lista
    }

    // ------------------------------------------------------------------------- red

    private fun abrir(url: String): HttpURLConnection {
        val conexion = URL(url).openConnection() as HttpURLConnection
        conexion.connectTimeout = 8000
        conexion.readTimeout = 15000
        conexion.instanceFollowRedirects = true      // HttpURLConnection no sigue de https a http
        conexion.setRequestProperty("User-Agent", "D011/" + BuildConfig.VERSION_NAME)
        return conexion
    }

    private fun pedir(url: String): String? = try {
        val c = abrir(url)
        try {
            if (c.responseCode == 200) c.inputStream.bufferedReader().readText() else null
        } finally {
            c.disconnect()
        }
    } catch (e: Exception) {
        null
    }

    /** servidor.json (se guarda la última copia, por si la dirección pública no contesta). */
    private fun config(contexto: Context): String? {
        val copia = File(contexto.filesDir, "servidor.json")
        val nuevo = pedir(CONFIG)
        if (nuevo != null && runCatching { JSONObject(nuevo) }.isSuccess) {
            copia.writeText(nuevo)
            return nuevo
        }
        return if (copia.isFile) copia.readText() else null
    }

    sealed interface Resultado {
        data class Nueva(val disponible: Disponible) : Resultado
        data object AlDia : Resultado
        data object SinRespuesta : Resultado
    }

    /** ¿Hay en el servidor una versión más nueva que la instalada? */
    suspend fun buscar(contexto: Context): Resultado = withContext(Dispatchers.IO) {
        val instalada = versionDeTexto(BuildConfig.VERSION_NAME) ?: return@withContext Resultado.AlDia
        for (raiz in raices(config(contexto))) {
            val carpeta = raiz + CARPETA
            val json = pedir("$carpeta?formato=json") ?: continue    // otra dirección del mismo servidor
            val d = elegir(json, carpeta) ?: return@withContext Resultado.AlDia
            return@withContext if (comparar(d.version, instalada) > 0) Resultado.Nueva(d) else Resultado.AlDia
        }
        Resultado.SinRespuesta
    }

    /** Baja el APK a la caché, comprueba que sea D011 en esa versión y lo devuelve. */
    suspend fun descargar(contexto: Context, d: Disponible, progreso: (Long, Long) -> Unit): File =
        withContext(Dispatchers.IO) {
            val carpeta = File(contexto.cacheDir, "actualizacion")
            carpeta.mkdirs()
            carpeta.listFiles()?.forEach { it.delete() }       // los APK de otras veces
            val archivo = File(carpeta, d.nombre)
            val c = abrir(d.url)
            try {
                if (c.responseCode != 200) throw Exception("el servidor contestó ${c.responseCode}")
                val total = c.contentLengthLong
                var recibido = 0L
                c.inputStream.use { entrada ->
                    archivo.outputStream().use { salida ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = entrada.read(buf)
                            if (n < 0) break
                            salida.write(buf, 0, n)
                            recibido += n
                            progreso(recibido, total)
                        }
                    }
                }
                if (total > 0 && recibido != total) throw Exception("la descarga quedó cortada")
            } finally {
                c.disconnect()
            }
            val info = contexto.packageManager.getPackageArchiveInfo(archivo.path, 0)
            if (info?.packageName != contexto.packageName || info.versionName != d.texto) {
                archivo.delete()
                throw Exception("el archivo bajado no es D011 ${d.texto}")
            }
            archivo
        }

    /** Abre el instalador de Android con el APK (si se cancela, se puede volver a tocar «Actualizar»). */
    fun instalar(contexto: Context, archivo: File) {
        val uri: Uri = FileProvider.getUriForFile(contexto, contexto.packageName + ".archivos", archivo)
        val intento = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        contexto.startActivity(intento)
    }
}
