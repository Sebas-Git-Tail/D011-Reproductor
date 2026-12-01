package com.sebastian.d011

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * Introducción: la primera vez, Doll señala cada control y explica qué hace (los botones están en
 * ruso y no todos entienden los símbolos; lo pidieron en el Discord el 01/12). Los mismos pasos que
 * PASOS_INTRO en reproductor.py, con «tocar» en vez de «clic» y sin las teclas.
 */
internal class PasoIntro(val claves: List<String>, val texto: String)

internal val PASOS_INTRO = listOf(
    PasoIntro(
        emptyList(),
        "Привет. Soy Doll.\n\nLos botones de este reproductor están en ruso, así que te los voy a " +
            "explicar una sola vez. Presta atención.",
    ),
    PasoIntro(
        listOf("abrir"),
        "[+] ТРЕКИ = pistas.\n\nAquí abres canciones o una carpeta entera, o las agregas a la lista.",
    ),
    PasoIntro(
        listOf("reproducir", "pausa", "stop"),
        "▶ ИГРАТЬ = reproducir\n❚❚ ПАУЗА = pausa\n■ СТОП = detener (vuelve al principio)\n\n" +
            "También desde la notificación y los auriculares.",
    ),
    PasoIntro(listOf("anterior", "siguiente"), "<< ПРЕД = canción anterior\n>> СЛЕД = canción siguiente"),
    PasoIntro(
        listOf("barra"),
        "Esta barra es el tiempo de la canción: tócala o arrástrala para ir a otra parte.",
    ),
    PasoIntro(
        listOf("lista", "aleatorio", "repetir"),
        "≡ СПИСОК = muestra u oculta la lista\n⤨ СЛУЧ = aleatorio\n" +
            "↻ = repetir: ВЫКЛ (no), ВСЕ (toda la lista) u ОДИН (una sola)",
    ),
    PasoIntro(listOf("volumen"), "◁)) es el volumen de la app."),
    PasoIntro(
        listOf("panel"),
        "Aquí está tu música:\nОЧЕРЕДЬ = cola · ТРЕКИ = canciones · АЛЬБОМЫ = álbumes · " +
            "АРТИСТЫ = artistas · ПАПКИ = carpetas\n\nПОИСК = buscar. Tocar reproduce; mantener " +
            "apretado, más opciones.",
    ),
    PasoIntro(
        listOf("menu"),
        "Si te olvidas de algo, esta introducción queda en ⋮, junto con los créditos.\n\n" +
            "Конец. Ahora sí: a escuchar música.",
    ),
)

/** Dónde quedó dibujada cada parte que señala la introducción (en coordenadas de la ventana). */
class MarcasIntro {
    internal val zonas = mutableStateMapOf<String, Rect>()
}

/** Marca esta parte de la pantalla con una clave de PASOS_INTRO; al desaparecer, deja de estar. */
fun Modifier.marcaIntro(marcas: MarcasIntro, clave: String): Modifier = composed {
    DisposableEffect(marcas, clave) { onDispose { marcas.zonas.remove(clave) } }
    onGloballyPositioned { marcas.zonas[clave] = it.boundsInRoot() }
}

@Composable
internal fun Intro(marcas: MarcasIntro, alTerminar: () -> Unit) {
    // Lo que no está a la vista (el panel cerrado, la barra de volumen en el panel agrandado) no se explica
    // (se recalcula: la primera vez que se abre la app, las marcas llegan después del primer cuadro)
    val pasos = PASOS_INTRO.filter { p -> p.claves.isEmpty() || p.claves.any { it in marcas.zonas } }
    var paso by remember { mutableIntStateOf(0) }
    var letras by remember { mutableIntStateOf(0) }
    var origen by remember { mutableStateOf(Offset.Zero) }
    var alto by remember { mutableFloatStateOf(0f) }
    // Si desaparece un paso (p. ej. al girar la pantalla), queda en el último que hay
    val i = paso.coerceAtMost(pasos.size - 1)
    val actual = pasos[i]
    val texto = actual.texto

    // El texto se escribe de a poco, como en una terminal
    LaunchedEffect(texto) {
        letras = 0
        while (letras < texto.length) {
            delay(14)
            letras = minOf(texto.length, letras + 2)
        }
    }

    fun siguiente() {
        when {
            letras < texto.length -> letras = texto.length       // primero termina de escribir
            i < pasos.size - 1 -> paso = i + 1
            else -> alTerminar()
        }
    }
    BackHandler(onBack = alTerminar)
    val alTocar by rememberUpdatedState(::siguiente)

    val zona = actual.claves.mapNotNull { marcas.zonas[it] }
        .reduceOrNull { a, b -> Rect(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom)) }
        ?.translate(-origen)

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { origen = it.positionInRoot(); alto = it.size.height.toFloat() }
            // Todos los toques son de la introducción: tocar en cualquier lado sigue
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    val arriba = waitForUpOrCancellation()
                    if (arriba != null) {
                        arriba.consume()
                        alTocar()
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            drawRect(Color.Black.copy(alpha = 0.80f))
            if (zona != null) {
                val m = 6.dp.toPx()
                // Sin salirse de la pantalla (la barra de tiempo ocupa todo el ancho): si no, el borde no se ve
                val borde = 1.dp.toPx()
                val hueco = zona.inflate(m).intersect(Rect(borde, borde, size.width - borde, size.height - borde))
                drawRect(Color.Transparent, hueco.topLeft, hueco.size, blendMode = BlendMode.Clear)
                drawRect(ROJO, hueco.topLeft, hueco.size, style = Stroke(2.dp.toPx()))
            }
        }
        // La tarjeta, en la mitad de la pantalla donde no está lo que se explica
        val alineacion = when {
            zona == null -> Alignment.Center
            zona.center.y < alto / 2 -> Alignment.BottomCenter
            else -> Alignment.TopCenter
        }
        Tarjeta(
            numero = i + 1, total = pasos.size, texto = texto, letras = letras,
            ultimo = i == pasos.size - 1,
            onSaltar = alTerminar, onAtras = { if (i > 0) paso = i - 1 }, onSiguiente = ::siguiente,
            modifier = Modifier.align(alineacion).padding(horizontal = 14.dp, vertical = 24.dp),
        )
    }
}

@Composable
private fun Tarjeta(
    numero: Int, total: Int, texto: String, letras: Int, ultimo: Boolean,
    onSaltar: () -> Unit, onAtras: () -> Unit, onSiguiente: () -> Unit, modifier: Modifier,
) {
    Column(
        modifier
            .widthIn(max = 460.dp)
            .fillMaxWidth()
            .background(FONDO_VISOR.copy(alpha = 0.95f))
            .border(1.dp, ROJO)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // El frente del ícono tiene el margen de los íconos adaptables: se agranda y se recorta
            Box(Modifier.size(56.dp).border(1.dp, ROJO).background(Color(0xFF050505)).clipToBounds(), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.icono_frente), null, Modifier.requiredSize(84.dp))
            }
            Column(Modifier.padding(start = 10.dp)) {
                Text("DOLL", color = ROJO, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("ПОМОЩЬ · %02d/%02d".format(numero, total), color = GRIS, fontFamily = Mono, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        // El texto entero invisible debajo: así la tarjeta no cambia de alto mientras se escribe
        Box {
            Text(texto, color = Color.Transparent, fontFamily = Mono, fontSize = 14.sp)
            Text(texto.take(letras), color = TEXTO, fontFamily = Mono, fontSize = 14.sp)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            BotonDoll("SALTAR", Modifier.height(38.dp).weight(1f), chico = true, onClick = onSaltar)
            if (numero > 1) BotonDoll("‹ ATRÁS", Modifier.height(38.dp).weight(1f), chico = true, onClick = onAtras)
            else Spacer(Modifier.weight(1f))
            BotonDoll(if (ultimo) "ENTENDIDO" else "SIGUIENTE ›", Modifier.height(38.dp).weight(1.4f), chico = true, onClick = onSiguiente)
        }
    }
}
