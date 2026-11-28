@file:androidx.annotation.OptIn(markerClass = [UnstableApi::class])

package com.sebastian.d011

import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Espectro para las barras rojas: un filtro de Goertzel por banda sobre los últimos 512 valores
 * (como la versión de PC), de 60 Hz a 10 kHz en escala logarítmica.
 */
object Goertzel {
    const val BANDAS = 20
    const val MUESTRAS = 512

    private val ventana = DoubleArray(MUESTRAS) { 0.5 - 0.5 * cos(2 * PI * it / (MUESTRAS - 1)) }
    private val referencia = (MUESTRAS / 4.0 * 32768).pow(2)   // senoidal a todo volumen con ventana de Hann

    fun frecuencias(frecuenciaMuestreo: Int): DoubleArray {
        val tope = minOf(10000.0, frecuenciaMuestreo / 2.0 * 0.9)
        return DoubleArray(BANDAS) { 60 * (tope / 60).pow(it / (BANDAS - 1.0)) }
    }

    /** Nivel de cada banda entre 0 (-60 dB o menos) y 1 (0 dB). */
    fun niveles(muestras: ShortArray, frecuenciaMuestreo: Int): FloatArray {
        val x = DoubleArray(MUESTRAS) { muestras[it] * ventana[it] }
        val f = frecuencias(frecuenciaMuestreo)
        return FloatArray(BANDAS) { banda ->
            val c = 2 * cos(2 * PI * f[banda] / frecuenciaMuestreo)
            var s1 = 0.0
            var s2 = 0.0
            for (valor in x) {
                val s = valor + c * s1 - s2
                s2 = s1
                s1 = s
            }
            val potencia = s1 * s1 + s2 * s2 - c * s1 * s2
            val decibeles = 10 * log10(potencia / referencia + 1e-12)
            ((decibeles + 60) / 60).coerceIn(0.0, 1.0).toFloat()
        }
    }
}

/**
 * Recibe el audio que va a sonar (desde el TeeAudioProcessor del reproductor, en el hilo de audio),
 * lo pasa a mono a unos 22 kHz y lo guarda en un anillo de un segundo.
 *
 * El audio llega antes de sonar (Android lo junta en un búfer de varios cientos de milisegundos), así
 * que la ventana que se dibuja se atrasa lo que se escribió de más respecto de lo que ya sonó.
 */
object Visualizador : TeeAudioProcessor.AudioBufferSink {
    private const val CAPACIDAD = 22050
    private val anillo = ShortArray(CAPACIDAD)
    private var escritura = 0
    private var frecuencia = 22050          // la de lo que queda en el anillo
    private var canales = 2
    private var pcm16 = true
    private var paso = 1
    private var suma = 0L
    private var cuenta = 0
    private var escritosDesdeFlush = 0L

    // Cuánto sonó desde el último flush (se cuenta solo mientras suena)
    private var sonadoMs = 0L
    private var desde = -1L

    @Synchronized
    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        pcm16 = encoding == C.ENCODING_PCM_16BIT
        canales = maxOf(1, channelCount)
        paso = maxOf(1, (sampleRateHz / 22050.0).roundToInt())
        frecuencia = maxOf(1, sampleRateHz / paso)
        suma = 0
        cuenta = 0
        escritosDesdeFlush = 0
        sonadoMs = 0
        if (desde >= 0) desde = SystemClock.elapsedRealtime()
    }

    @Synchronized
    override fun handleBuffer(buffer: ByteBuffer) {
        if (!pcm16) return
        val b = buffer.duplicate().order(ByteOrder.nativeOrder())
        val porCuadro = 2 * canales
        while (b.remaining() >= porCuadro) {
            var s = 0
            repeat(canales) { s += b.short }
            suma += s / canales
            if (++cuenta == paso) {
                anillo[escritura] = (suma / paso).toInt().toShort()
                escritura = (escritura + 1) % CAPACIDAD
                escritosDesdeFlush++
                suma = 0
                cuenta = 0
            }
        }
    }

    /** Lo llama el servicio cuando empieza o deja de sonar. */
    @Synchronized
    fun ponerSonando(sonando: Boolean) {
        val ahora = SystemClock.elapsedRealtime()
        if (sonando && desde < 0) desde = ahora
        if (!sonando && desde >= 0) {
            sonadoMs += ahora - desde
            desde = -1
        }
    }

    /** Copia en [destino] los 512 valores que están sonando ahora y devuelve su frecuencia. */
    @Synchronized
    fun leer(destino: ShortArray): Int {
        val sonado = sonadoMs + if (desde >= 0) SystemClock.elapsedRealtime() - desde else 0
        val escritoMs = escritosDesdeFlush * 1000 / frecuencia
        val atraso = ((escritoMs - sonado).coerceIn(0, 900) * frecuencia / 1000).toInt()
        val fin = escritura - atraso
        for (i in 0 until Goertzel.MUESTRAS) {
            val j = Math.floorMod(fin - Goertzel.MUESTRAS + i, CAPACIDAD)
            destino[i] = anillo[j]
        }
        return frecuencia
    }

    @Synchronized
    fun vaciar() {
        anillo.fill(0)
    }
}
