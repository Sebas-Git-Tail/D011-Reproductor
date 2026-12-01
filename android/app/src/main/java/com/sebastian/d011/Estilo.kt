package com.sebastian.d011

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

/** El rojo de D011 (el «Por defecto» de Color del tema). */
val ROJO_D011 = Color(0xFFFF0033)

val LocalPrefs = staticCompositionLocalOf<Prefs> { error("Sin preferencias") }
/** La forma de las carátulas (Preferencias › Interfaz › Forma del arte). */
val LocalFormaArte = compositionLocalOf<Shape> { RectangleShape }
val LocalOscuro = compositionLocalOf { true }

fun formaArte(n: Int): Shape = when (n) {
    1 -> RoundedCornerShape(12.dp)
    2 -> CircleShape
    else -> RectangleShape
}

private fun hsl(h: Float, s: Float, l: Float): Color = Color.hsl(((h % 360) + 360) % 360, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))

/** Tono y saturación de un color (para armar un esquema a partir de él). */
fun tonoDe(c: Color): Pair<Float, Float> {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(c.toArgb(), hsv)
    return hsv[0] to hsv[1]
}

/**
 * Un esquema de Material 3 a partir de un tono (como hace Material You con el fondo de pantalla):
 * los mismos niveles de claridad, con poca saturación para las superficies.
 */
fun esquemaDesde(tono: Float, croma: Float, oscuro: Boolean): ColorScheme {
    val s = croma.coerceIn(0f, 1f)
    val sec = s * 0.35f
    val ter = tono + 60f
    val sup = minOf(0.10f, s * 0.12f)
    return if (oscuro) darkColorScheme(
        primary = hsl(tono, s * 0.9f, 0.80f), onPrimary = hsl(tono, s, 0.20f),
        primaryContainer = hsl(tono, s * 0.6f, 0.30f), onPrimaryContainer = hsl(tono, s, 0.90f),
        inversePrimary = hsl(tono, s, 0.40f),
        secondary = hsl(tono, sec, 0.78f), onSecondary = hsl(tono, sec, 0.20f),
        secondaryContainer = hsl(tono, sec, 0.30f), onSecondaryContainer = hsl(tono, sec, 0.90f),
        tertiary = hsl(ter, sec * 1.2f, 0.78f), onTertiary = hsl(ter, sec, 0.20f),
        tertiaryContainer = hsl(ter, sec, 0.30f), onTertiaryContainer = hsl(ter, sec, 0.90f),
        background = hsl(tono, sup, 0.06f), onBackground = hsl(tono, sup, 0.90f),
        surface = hsl(tono, sup, 0.06f), onSurface = hsl(tono, sup, 0.90f),
        surfaceVariant = hsl(tono, sup * 1.5f, 0.28f), onSurfaceVariant = hsl(tono, sup * 1.5f, 0.80f),
        surfaceTint = hsl(tono, s * 0.9f, 0.80f),
        inverseSurface = hsl(tono, sup, 0.90f), inverseOnSurface = hsl(tono, sup, 0.18f),
        outline = hsl(tono, sup, 0.58f), outlineVariant = hsl(tono, sup, 0.30f),
        surfaceBright = hsl(tono, sup, 0.24f), surfaceDim = hsl(tono, sup, 0.06f),
        surfaceContainerLowest = hsl(tono, sup, 0.04f), surfaceContainerLow = hsl(tono, sup, 0.10f),
        surfaceContainer = hsl(tono, sup, 0.12f), surfaceContainerHigh = hsl(tono, sup, 0.17f),
        surfaceContainerHighest = hsl(tono, sup, 0.22f),
    ) else lightColorScheme(
        primary = hsl(tono, s * 0.8f, 0.40f), onPrimary = Color.White,
        primaryContainer = hsl(tono, s, 0.90f), onPrimaryContainer = hsl(tono, s, 0.12f),
        inversePrimary = hsl(tono, s, 0.80f),
        secondary = hsl(tono, sec, 0.40f), onSecondary = Color.White,
        secondaryContainer = hsl(tono, sec * 1.4f, 0.90f), onSecondaryContainer = hsl(tono, sec, 0.12f),
        tertiary = hsl(ter, sec, 0.40f), onTertiary = Color.White,
        tertiaryContainer = hsl(ter, sec, 0.90f), onTertiaryContainer = hsl(ter, sec, 0.12f),
        background = hsl(tono, sup * 2, 0.98f), onBackground = hsl(tono, sup, 0.10f),
        surface = hsl(tono, sup * 2, 0.98f), onSurface = hsl(tono, sup, 0.10f),
        surfaceVariant = hsl(tono, sup * 2, 0.90f), onSurfaceVariant = hsl(tono, sup * 2, 0.30f),
        surfaceTint = hsl(tono, s * 0.8f, 0.40f),
        inverseSurface = hsl(tono, sup, 0.19f), inverseOnSurface = hsl(tono, sup, 0.95f),
        outline = hsl(tono, sup, 0.48f), outlineVariant = hsl(tono, sup, 0.80f),
        surfaceBright = hsl(tono, sup * 2, 0.98f), surfaceDim = hsl(tono, sup * 2, 0.87f),
        surfaceContainerLowest = Color.White, surfaceContainerLow = hsl(tono, sup * 2, 0.96f),
        surfaceContainer = hsl(tono, sup * 2, 0.94f), surfaceContainerHigh = hsl(tono, sup * 2, 0.92f),
        surfaceContainerHighest = hsl(tono, sup * 2, 0.90f),
    )
}

/**
 * El tema de toda la app, como Phocid: Material You (o el rojo de D011, o un color elegido, o el de
 * la carátula que suena), oscuro o claro, con fondo negro puro si se pide, y la escala de interfaz.
 */
@Composable
fun TemaD011(prefs: Prefs, colorArte: Color?, contenido: @Composable () -> Unit) {
    val oscuro = when (prefs.temaOscuro) {
        1 -> false
        2 -> true
        else -> isSystemInDarkTheme()
    }
    val contexto = LocalContext.current
    // La estética de Doll: el esquema de D011, esquinas rectas y bordes rojos
    val doll = prefs.colorTema == 1 && !(prefs.colorSegunArte && colorArte != null)
    var esquema = when {
        doll -> esquemaD011()
        prefs.colorSegunArte && colorArte != null -> tonoDe(colorArte).let { (h, s) -> esquemaDesde(h, maxOf(s, 0.35f), oscuro) }
        prefs.colorTema == 0 && Build.VERSION.SDK_INT >= 31 ->
            if (oscuro) dynamicDarkColorScheme(contexto) else dynamicLightColorScheme(contexto)
        prefs.colorTema == 2 -> esquemaDesde(prefs.matiz, prefs.croma / 100f, oscuro)
        else -> esquemaDesde(tonoDe(ROJO_D011).first, 0.75f, oscuro)
    }
    val oscuroReal = oscuro || doll
    if (prefs.negroPuro && !doll) {
        val fondo = if (oscuro) Color.Black else Color.White
        esquema = esquema.copy(background = fondo, surface = fondo, surfaceDim = fondo, surfaceContainerLowest = fondo)
    }
    // Íconos de la barra de estado y de navegación claros u oscuros según el tema
    val vista = LocalView.current
    if (!vista.isInEditMode) SideEffect {
        val ventana = (vista.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(ventana, vista).apply {
            isAppearanceLightStatusBars = !oscuroReal
            isAppearanceLightNavigationBars = !oscuroReal
        }
    }
    val densidad = LocalDensity.current
    val escala = prefs.escala.coerceIn(0.5f, 2f)
    CompositionLocalProvider(
        LocalPrefs provides prefs,
        LocalFormaArte provides formaArte(prefs.formaArte),
        LocalOscuro provides oscuroReal,
        LocalDoll provides doll,
        LocalDensity provides Density(densidad.density * escala, densidad.fontScale),
    ) {
        MaterialTheme(
            colorScheme = esquema,
            typography = if (prefs.letraTerminal) tipografiaMono() else androidx.compose.material3.Typography(),
            shapes = if (doll) FORMAS_D011 else androidx.compose.material3.Shapes(),
            content = contenido,
        )
    }
}
