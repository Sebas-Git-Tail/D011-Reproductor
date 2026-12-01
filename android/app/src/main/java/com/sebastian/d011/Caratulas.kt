package com.sebastian.d011

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** Una carátula leída y su color (para pintar el reproductor y las tarjetas). */
class Arte(val imagen: ImageBitmap, val vibrante: Color, val sombrio: Color)

/**
 * Las carátulas de la biblioteca: las miniaturas que ya tiene Android (o la imagen de adentro del
 * archivo), guardadas en memoria. Se leen solo las que se ven.
 */
object Caratulas {
    const val CHICA = 160          // listas
    const val GRANDE = 1024        // reproductor y cabecera del álbum

    private val memoria = object : LruCache<String, Arte>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Arte) = value.imagen.width * value.imagen.height * 4
    }
    private val sinArte = HashSet<String>()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val hilos = Dispatchers.IO.limitedParallelism(3)

    fun enMemoria(uri: String, lado: Int): Arte? = memoria.get("$lado|$uri") ?: if (lado == CHICA) memoria.get("$GRANDE|$uri") else null

    suspend fun cargar(contexto: Context, uri: String, lado: Int): Arte? {
        val clave = "$lado|$uri"
        enMemoria(uri, lado)?.let { return it }
        synchronized(sinArte) { if (clave in sinArte) return null }
        val arte = withContext(hilos) { leer(contexto, uri, lado) }
        if (arte != null) memoria.put(clave, arte) else synchronized(sinArte) { sinArte += clave }
        return arte
    }

    /** Al reescanear puede haber carátulas nuevas. */
    fun olvidar() {
        memoria.evictAll()
        synchronized(sinArte) { sinArte.clear() }
    }

    private fun leer(contexto: Context, uri: String, lado: Int): Arte? {
        val bitmap = try {
            val u = Uri.parse(uri)
            // Las de la biblioteca: la miniatura de Android (rápida); los archivos sueltos, la de adentro
            if (Build.VERSION.SDK_INT >= 29 && u.authority == "media")
                contexto.contentResolver.loadThumbnail(u, Size(lado, lado), null)
            else incrustada(contexto, u, lado)
        } catch (e: Exception) {
            try { incrustada(contexto, Uri.parse(uri), lado) } catch (_: Exception) { null }
        } ?: return null
        val (v, s) = colores(bitmap)
        return Arte(bitmap.asImageBitmap(), v, s)
    }

    private fun incrustada(contexto: Context, uri: Uri, lado: Int): Bitmap? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(contexto, uri)
            val datos = r.embeddedPicture ?: return null
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(datos, 0, datos.size, o)
            var muestra = 1
            while (maxOf(o.outWidth, o.outHeight) / (muestra * 2) >= lado) muestra *= 2
            BitmapFactory.decodeByteArray(datos, 0, datos.size, BitmapFactory.Options().apply { inSampleSize = muestra })
        } catch (e: Exception) {
            null
        } finally {
            try { r.release() } catch (_: Exception) {}
        }
    }

    /**
     * El color de la carátula, como hace Phocid con Palette: el tono que más pesa entre los píxeles
     * con color. Da dos versiones: vibrante y sombría (apagada, la que Phocid usa por defecto).
     */
    fun colores(b: Bitmap): Pair<Color, Color> {
        val chico = Bitmap.createScaledBitmap(b, 32, 32, true)
        val peso = FloatArray(24)
        val sumaS = FloatArray(24)
        val sumaV = FloatArray(24)
        val sumaX = FloatArray(24)
        val sumaY = FloatArray(24)
        val hsv = FloatArray(3)
        var total = 0f
        var sumaGrisV = 0f
        for (y in 0 until 32) for (x in 0 until 32) {
            val p = chico.getPixel(x, y)
            android.graphics.Color.colorToHSV(p, hsv)
            sumaGrisV += hsv[2]
            total++
            if (hsv[1] < 0.15f || hsv[2] < 0.12f) continue
            val w = hsv[1] * (1f - abs(hsv[2] - 0.65f))
            val i = ((hsv[0] / 15f).toInt()).coerceIn(0, 23)
            peso[i] += w
            sumaS[i] += hsv[1] * w
            sumaV[i] += hsv[2] * w
            val rad = Math.toRadians(hsv[0].toDouble())
            sumaX[i] += (kotlin.math.cos(rad) * w).toFloat()
            sumaY[i] += (kotlin.math.sin(rad) * w).toFloat()
        }
        if (chico !== b) chico.recycle()
        // Se suman los vecinos para que un tono partido entre dos casillas no pierda
        var mejor = -1
        var mejorPeso = 0f
        for (i in 0 until 24) {
            val w = peso[i] + 0.5f * (peso[(i + 23) % 24] + peso[(i + 1) % 24])
            if (w > mejorPeso) { mejorPeso = w; mejor = i }
        }
        if (mejor < 0 || mejorPeso < total * 0.01f) {
            // Sin color (blanco y negro): un gris
            val v = (sumaGrisV / maxOf(1f, total)).coerceIn(0.25f, 0.6f)
            val g = Color.hsv(0f, 0f, v)
            return g to g
        }
        val tono = ((Math.toDegrees(kotlin.math.atan2(sumaY[mejor], sumaX[mejor]).toDouble()) + 360) % 360).toFloat()
        val s = (sumaS[mejor] / peso[mejor]).coerceIn(0f, 1f)
        return Color.hsv(tono, s.coerceIn(0.55f, 0.85f), 0.78f) to Color.hsv(tono, (s * 0.55f).coerceIn(0.22f, 0.42f), 0.58f)
    }
}

/** Cuadrado, redondeado o círculo (Preferencias › Interfaz › Forma del arte). */
@Composable
fun Caratula(
    uri: String?, modifier: Modifier, forma: Shape, lado: Int = Caratulas.CHICA,
    icono: ImageVector = Icons.Outlined.MusicNote, fondoIcono: Color? = null,
    alCargar: (Arte?) -> Unit = {},
) {
    val contexto = LocalContext.current
    var arte by remember(uri, lado) { mutableStateOf(uri?.let { Caratulas.enMemoria(it, lado) }) }
    LaunchedEffect(uri, lado) {
        if (uri == null) { alCargar(null); return@LaunchedEffect }
        if (arte == null) arte = Caratulas.cargar(contexto, uri, lado)
        alCargar(arte)
    }
    val a = arte
    if (a != null) {
        Image(a.imagen, null, modifier.clip(forma), contentScale = ContentScale.Crop)
    } else {
        IconoCaratula(icono, modifier, forma, fondoIcono)
    }
}

/** Lo que se ve cuando no hay carátula: una nota (o una carpeta) sobre un fondo apagado. */
@Composable
fun IconoCaratula(icono: ImageVector, modifier: Modifier, forma: Shape, fondo: Color? = null) {
    val c = MaterialTheme.colorScheme
    Box(modifier.clip(forma).background(fondo ?: c.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        Icon(
            icono, null, tint = if (fondo != null) Color.White.copy(alpha = 0.55f) else c.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.fillMaxSize(0.45f),
        )
    }
}

/** Las carpetas de Phocid: un ícono sobre un color sacado del nombre (siempre el mismo para cada una). */
fun colorDeNombre(nombre: String, oscuro: Boolean): Color {
    val tono = ((nombre.hashCode() and 0x7fffffff) % 360).toFloat()
    return if (oscuro) Color.hsv(tono, 0.22f, 0.36f) else Color.hsv(tono, 0.22f, 0.78f)
}

val ICONO_CARPETA = Icons.Outlined.Folder
