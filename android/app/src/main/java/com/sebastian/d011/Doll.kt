package com.sebastian.d011

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.first

// --- La estética de D011 (Doll / Murder Drones): los mismos colores que la versión de PC (estilo.qss) ---
val NEGRO = Color(0xFF0A0A0A)
val ROJO = Color(0xFFFF0033)
val ROJO_OSCURO = Color(0xFF330008)
val TEXTO = Color(0xFFE0E0E0)
val BORDE = Color(0xFF3A0010)
val BOTON = Color(0xFF1C1C1C)
val FONDO_VISOR = Color(0xFF050002)
val GRIS = Color(0xFF888888)
val TENUE = Color(0xFF666666)
/** Doll de fondo: opacidad con la que se dibuja, y los paneles, apenas transparentes encima. */
const val ALFA_FONDO = 0.22f
val FONDO_PANEL = FONDO_VISOR.copy(alpha = 0.82f)
val VISOR_PANEL = ROJO_OSCURO.copy(alpha = 0.82f)
/**
 * La letra de terminal: Noto Sans Mono va dentro de la app (licencia OFL, en assets/), porque algunos
 * celulares (Motorola, Samsung con letra cambiada) reemplazan también la monoespaciada del sistema.
 */
val Mono = FontFamily(
    androidx.compose.ui.text.font.Font(R.font.noto_mono, FontWeight.Normal),
    androidx.compose.ui.text.font.Font(R.font.noto_mono_negrita, FontWeight.Bold),
)

/** Si la pantalla va con la estética de Doll (Color del tema › D011): bordes rojos, esquinas rectas, ruso. */
val LocalDoll = compositionLocalOf { true }

/** El esquema de Material 3 con los colores de D011 (siempre oscuro, como en la PC). */
fun esquemaD011(): ColorScheme = darkColorScheme(
    primary = ROJO, onPrimary = Color.White,
    primaryContainer = BORDE, onPrimaryContainer = Color.White,
    inversePrimary = ROJO,
    secondary = ROJO, onSecondary = Color.White,
    secondaryContainer = ROJO_OSCURO, onSecondaryContainer = Color.White,
    tertiary = Color(0xFFFF8899), onTertiary = Color.Black,
    tertiaryContainer = BORDE, onTertiaryContainer = Color.White,
    background = NEGRO, onBackground = TEXTO,
    surface = NEGRO, onSurface = TEXTO,
    surfaceVariant = BOTON, onSurfaceVariant = GRIS,
    surfaceTint = ROJO,
    inverseSurface = TEXTO, inverseOnSurface = NEGRO,
    error = ROJO, onError = Color.White, errorContainer = ROJO_OSCURO, onErrorContainer = Color.White,
    outline = BORDE, outlineVariant = BORDE,
    scrim = Color.Black,
    surfaceBright = BOTON, surfaceDim = NEGRO,
    surfaceContainerLowest = FONDO_VISOR, surfaceContainerLow = Color(0xFF0D0D0D),
    surfaceContainer = Color(0xFF111111), surfaceContainerHigh = BOTON, surfaceContainerHighest = Color(0xFF222222),
)

/** Letra de terminal en toda la app (como la PC). */
fun tipografiaMono(base: Typography = Typography()): Typography {
    fun TextStyle.m() = copy(fontFamily = Mono)
    return Typography(
        displayLarge = base.displayLarge.m(), displayMedium = base.displayMedium.m(), displaySmall = base.displaySmall.m(),
        headlineLarge = base.headlineLarge.m(), headlineMedium = base.headlineMedium.m(), headlineSmall = base.headlineSmall.m(),
        titleLarge = base.titleLarge.m().copy(fontWeight = FontWeight.Bold), titleMedium = base.titleMedium.m(), titleSmall = base.titleSmall.m(),
        bodyLarge = base.bodyLarge.m().copy(fontSize = 15.sp), bodyMedium = base.bodyMedium.m().copy(fontSize = 13.sp), bodySmall = base.bodySmall.m(),
        labelLarge = base.labelLarge.m(), labelMedium = base.labelMedium.m(), labelSmall = base.labelSmall.m(),
    )
}

/** Esquinas rectas (los paneles de D011 son cajas con borde). */
val FORMAS_D011 = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(CornerSize(0.dp)),
    small = androidx.compose.foundation.shape.RoundedCornerShape(CornerSize(0.dp)),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(CornerSize(0.dp)),
    large = androidx.compose.foundation.shape.RoundedCornerShape(CornerSize(0.dp)),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(CornerSize(0.dp)),
)

/** El borde rojo de los paneles, menús y diálogos (solo con la estética de Doll). */
@Composable
fun Modifier.bordeDoll(color: Color = ROJO, forma: Shape = androidx.compose.ui.graphics.RectangleShape): Modifier =
    if (LocalDoll.current) this.border(1.dp, color, forma) else this

/**
 * El botón de D011: caja gris con borde rojo oscuro y el texto en ruso en rojo; apretado se pone
 * rojo. Con [icono], el ícono arriba y el texto chico abajo.
 */
@Composable
fun BotonDoll(
    texto: String, modifier: Modifier = Modifier, icono: ImageVector? = null, marcado: Boolean = false,
    chico: Boolean = false, apagado: Boolean = false, onClick: () -> Unit,
) {
    val interaccion = remember { MutableInteractionSource() }
    val apretado by interaccion.collectIsPressedAsState()
    val fondo = when {
        apretado -> ROJO
        marcado -> BORDE
        else -> BOTON
    }
    val color = when {
        apretado || marcado -> Color.White
        apagado -> ROJO.copy(alpha = 0.45f)
        else -> ROJO
    }
    Box(
        modifier
            .background(fondo)
            .border(1.dp, if (apretado || marcado) ROJO else BORDE)
            .clickable(interaccion, null, onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (icono != null) Icon(icono, texto, tint = color, modifier = Modifier.size(26.dp))
            // En pantallas angostas «ИГРАТЬ» no entraba: si el texto no cabe, la letra se achica
            BasicText(
                texto,
                style = TextStyle(color = color, fontFamily = Mono, fontWeight = FontWeight.Bold, lineHeight = 1.23.em, textAlign = TextAlign.Center),
                maxLines = 2, softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = if (chico || icono != null) 11.sp else 13.sp, stepSize = 0.5.sp),
            )
        }
    }
}

/** Barras rojas con el espectro de lo que está sonando: suben de golpe y bajan despacio. */
@Composable
fun Barras(activo: Boolean, modifier: Modifier, color: Color = ROJO, fondo: Color = FONDO_VISOR) {
    val n = Goertzel.BANDAS
    val niveles = remember { FloatArray(n) }
    val picos = remember { FloatArray(n) }
    val muestras = remember { ShortArray(Goertzel.MUESTRAS) }
    var cuadro by remember { mutableIntStateOf(0) }
    val sonando = rememberUpdatedState(activo)

    LaunchedEffect(Unit) {
        var ultimo = 0L
        while (true) {
            if (!sonando.value && niveles.all { it == 0f } && picos.all { it <= 0.02f }) {
                snapshotFlow { sonando.value }.first { it }     // quieto: no gasta batería
            }
            val ahora = withFrameMillis { it }
            if (ahora - ultimo < 33) continue
            ultimo = ahora
            val objetivo = if (sonando.value) Goertzel.niveles(muestras, Visualizador.leer(muestras)) else FloatArray(n)
            var cambio = false
            for (i in 0 until n) {
                val nuevo = if (objetivo[i] > niveles[i]) objetivo[i] else maxOf(objetivo[i], niveles[i] - 0.05f)
                val pico = maxOf(nuevo, picos[i] - 0.015f)
                if (nuevo != niveles[i] || pico != picos[i]) cambio = true
                niveles[i] = nuevo
                picos[i] = pico
            }
            if (cambio) cuadro++
        }
    }

    Canvas(modifier.background(fondo)) {
        cuadro   // se vuelve a dibujar en cada cuadro nuevo
        val separacion = 3.dp.toPx()
        val margen = 6.dp.toPx()
        val ancho = maxOf(2f, (size.width - 2 * margen - separacion * (n - 1)) / n)
        val alto = size.height - 4.dp.toPx()
        val base = size.height - 2.dp.toPx()
        for (i in 0 until n) {
            val x = margen + i * (ancho + separacion)
            val h = niveles[i] * alto
            if (h > 0.5f) drawRect(color.copy(alpha = (110 + 145 * niveles[i]) / 255f), Offset(x, base - h), Size(ancho, h))
            if (picos[i] > 0.02f) drawRect(Color(0xFFFF8899), Offset(x, base - picos[i] * alto), Size(ancho, 2.dp.toPx()))
        }
    }
}

/** Una línea roja chica en mayúsculas, como las cabeceras de los paneles de la PC («>> SYSTEM_LOG…»). */
@Composable
fun CabeceraDoll(texto: String, modifier: Modifier = Modifier) {
    androidx.compose.material3.Text(
        texto, color = ROJO, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 10.sp, maxLines = 1,
        modifier = modifier,
    )
}

/** La barra de D011 para el tiempo: un toque salta a ese punto y se puede arrastrar. */
@Composable
fun BarraDoll(fraccion: Float, onMover: (Float) -> Unit, onSoltar: (Float) -> Unit, modifier: Modifier, grosor: androidx.compose.ui.unit.Dp) {
    val mover by rememberUpdatedState(onMover)
    val soltar by rememberUpdatedState(onSoltar)
    Canvas(
        modifier
            .height(30.dp)
            .pointerInput(Unit) {
                detectTapGestures { o -> soltar((o.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                var f = 0f
                detectHorizontalDragGestures(
                    onDragStart = { o -> f = (o.x / size.width).coerceIn(0f, 1f); mover(f) },
                    onDragEnd = { soltar(f) },
                    onDragCancel = { soltar(f) },
                ) { cambio, _ ->
                    cambio.consume()
                    f = (cambio.position.x / size.width).coerceIn(0f, 1f)
                    mover(f)
                }
            },
    ) {
        val g = grosor.toPx()
        val y = size.height / 2
        drawRect(Color(0xFF222222), Offset(0f, y - g / 2), Size(size.width, g))
        val x = fraccion.coerceIn(0f, 1f) * size.width
        drawRect(ROJO, Offset(0f, y - g / 2), Size(x, g))
        val anchoMango = 10.dp.toPx()
        val altoMango = g + 10.dp.toPx()
        drawRect(ROJO, Offset((x - anchoMango / 2).coerceIn(0f, size.width - anchoMango), y - altoMango / 2), Size(anchoMango, altoMango))
    }
}
