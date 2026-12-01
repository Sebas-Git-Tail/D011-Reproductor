package com.sebastian.d011

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.Button
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Introducción: la primera vez (y otra vez al cambiar de pantalla, como en la 1.6.0), Doll señala
 * cada parte y explica qué hace (lo pidieron en el Discord el 01/12: «nunca faltan los que no
 * entienden los botones»). En castellano neutro, porque en el Discord hay gente de varios países.
 */
internal class PasoIntro(val claves: List<String>, val texto: String)

internal val PASOS_INTRO = listOf(
    PasoIntro(
        emptyList(),
        "Привет. Soy Doll.\n\nD011 cambió de forma (ahora se maneja como Phocid), pero los botones " +
            "siguen en ruso. Te los explico una sola vez. Presta atención.",
    ),
    PasoIntro(listOf("buscar"), "ПОИСК = buscar. Escribe algo y se filtra la pestaña que estás viendo."),
    PasoIntro(listOf("todo"), "Este botón reproduce todo lo que se ve en la pestaña, en ese orden."),
    PasoIntro(
        listOf("menu"),
        "⋮ = más opciones: abrir archivos o una carpeta, «Ver configuración» (orden y cuadrícula), " +
            "volver a buscar la música y Preferencias.",
    ),
    PasoIntro(
        listOf("pestanas"),
        "ТРЕКИ = canciones · АЛЬБОМЫ = álbumes · АРТИСТЫ = artistas · АРТ. АЛЬБОМА = artistas del " +
            "álbum · ЖАНРЫ = géneros · ПЛЕЙЛИСТЫ = listas de reproducción · ПАПКИ = carpetas.\n\n" +
            "También puedes deslizar de lado para cambiar.",
    ),
    PasoIntro(
        listOf("lista"),
        "Tocar una canción la reproduce junto con las demás de la lista. Su ⋮ tiene más: reproducir " +
            "siguiente, añadir a la cola o a una lista, ver el álbum, ocultar la carpeta…\n\n" +
            "Mantener apretado elige varias.",
    ),
    PasoIntro(
        listOf("mini"),
        "Aquí está lo que suena: tócalo o deslízalo hacia arriba y se abre el reproductor.\n" +
            "ИГРАТЬ / ПАУЗА = reproducir / pausa · ПРЕД / СЛЕД = anterior / siguiente · СЛУЧ = " +
            "aleatorio · ↻ = repetir: ВЫКЛ (no), ВСЕ (toda la lista) u ОДИН (una sola).\n" +
            "Abajo, ОЧЕРЕДЬ = la cola (se ordena arrastrando ≡); ♡ = favoritos.",
    ),
    PasoIntro(
        emptyList(),
        "Si te olvidas de algo, esta introducción queda en Preferencias › Misceláneo, y los créditos en " +
            "Acerca de.\n\nКонец. Ahora sí: a escuchar música.",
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

    val marco = MaterialTheme.colorScheme.primary
    val recto = LocalDoll.current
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
                drawRoundRect(Color.Transparent, hueco.topLeft, hueco.size, CornerRadius(if (recto) 0f else 12.dp.toPx()), blendMode = BlendMode.Clear)
                drawRoundRect(marco, hueco.topLeft, hueco.size, CornerRadius(if (recto) 0f else 12.dp.toPx()), style = Stroke((if (recto) 2 else 3).dp.toPx()))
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
    if (LocalDoll.current) {
        TarjetaDoll(numero, total, texto, letras, ultimo, onSaltar, onAtras, onSiguiente, modifier)
        return
    }
    val c = MaterialTheme.colorScheme
    Column(
        modifier
            .widthIn(max = 460.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(c.surfaceContainerHigh)
            .padding(start = 20.dp, end = 12.dp, top = 20.dp, bottom = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // El frente del ícono tiene el margen de los íconos adaptables: se agranda y se recorta
            Box(Modifier.size(48.dp).clip(CircleShape).background(Color(0xFF050505)), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.icono_frente), null, Modifier.requiredSize(72.dp))
            }
            Column(Modifier.padding(start = 12.dp)) {
                Text("Doll", style = MaterialTheme.typography.titleMedium, color = c.onSurface)
                Text("Paso $numero de $total", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(12.dp))
        // El texto entero invisible debajo: así la tarjeta no cambia de alto mientras se escribe
        Box(Modifier.padding(end = 8.dp)) {
            Text(texto, color = Color.Transparent, style = MaterialTheme.typography.bodyLarge)
            Text(texto.take(letras), color = c.onSurface, style = MaterialTheme.typography.bodyLarge)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onSaltar) { Text("Saltar") }
            Spacer(Modifier.weight(1f))
            if (numero > 1) TextButton(onClick = onAtras) { Text("Atrás") }
            Button(onClick = onSiguiente) { Text(if (ultimo) "Entendido" else "Siguiente") }
        }
    }
}

/** La tarjeta de Doll como en la PC: caja negra con borde rojo, «DOLL · ПОМОЩЬ» y botones Doll. */
@Composable
private fun TarjetaDoll(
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
