package com.sebastian.d011

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Alto de cada fila de las listas (como Phocid: 72 dp, carátula de 40). */
val ALTO_FILA = 72.dp

/** Lo que va en un menú «Más» (⋮): una opción con ícono, o una línea divisoria. */
sealed interface OpcionMenu {
    class Item(val texto: String, val icono: ImageVector, val accion: () -> Unit) : OpcionMenu
    object Division : OpcionMenu
}

class ConstructorMenu {
    val lista = mutableListOf<OpcionMenu>()
    fun item(texto: String, icono: ImageVector, accion: () -> Unit) { lista += OpcionMenu.Item(texto, icono, accion) }
    fun division() { if (lista.isNotEmpty() && lista.last() !is OpcionMenu.Division) lista += OpcionMenu.Division }
}

fun menu(armar: ConstructorMenu.() -> Unit): List<OpcionMenu> =
    ConstructorMenu().apply(armar).lista.dropLastWhile { it is OpcionMenu.Division }

@Composable
fun MenuDesplegable(abierto: Boolean, onCerrar: () -> Unit, opciones: List<OpcionMenu>) {
    DropdownMenu(expanded = abierto, onDismissRequest = onCerrar, modifier = Modifier.bordeDoll()) {
        for (o in opciones) when (o) {
            is OpcionMenu.Division -> HorizontalDivider(Modifier.padding(vertical = 4.dp), color = if (LocalDoll.current) BORDE else MaterialTheme.colorScheme.outlineVariant)
            is OpcionMenu.Item -> DropdownMenuItem(
                text = { Text(o.texto) },
                leadingIcon = { Icon(o.icono, null, tint = if (LocalDoll.current) ROJO else LocalContentColor.current) },
                onClick = { onCerrar(); o.accion() },
                modifier = Modifier.widthIn(min = 200.dp),
            )
        }
    }
}

/** El botón ⋮ con su menú (las opciones se arman recién al abrirlo). */
@Composable
fun BotonMas(opciones: () -> List<OpcionMenu>, modifier: Modifier = Modifier, tinte: Color? = null) {
    var abierto by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton(onClick = { abierto = true }) {
            Icon(Icons.Filled.MoreVert, "Más", tint = tinte ?: MaterialTheme.colorScheme.onSurface)
        }
        if (abierto) MenuDesplegable(true, { abierto = false }, opciones())
    }
}

/** La barra de arriba de las pantallas que no son el inicio: ←, título y botones. */
@Composable
fun BarraSuperior(titulo: String, onAtras: () -> Unit, acciones: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().height(64.dp).padding(start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onAtras) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") }
        Text(
            titulo, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (LocalDoll.current) ROJO else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(start = 12.dp),
        )
        acciones()
    }
}

/** «7 pistas · 25:53», arriba de las canciones de un álbum, artista, lista o carpeta. */
@Composable
fun EncabezadoLista(texto: String, modifier: Modifier = Modifier) {
    val doll = LocalDoll.current
    Text(
        if (doll) ">> $texto" else texto, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
        color = if (doll) ROJO else MaterialTheme.colorScheme.onSurface,
        modifier = modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp),
    )
}

/**
 * Una fila de lista como las de Phocid: carátula (o número), título, subtítulo y ⋮. Elegida (en
 * la selección múltiple) se pinta y la carátula pasa a ser un ✓.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Fila(
    titulo: String,
    subtitulo: String?,
    inicio: @Composable BoxScope.() -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    elegida: Boolean = false,
    resaltada: Boolean = false,
    actual: Boolean = false,
    opciones: (() -> List<OpcionMenu>)? = null,
    final: (@Composable () -> Unit)? = null,
) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .height(ALTO_FILA)
            .background(if (elegida || resaltada) c.secondaryContainer else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(72.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
            if (elegida) Icon(Icons.Filled.Check, null, tint = c.onSecondaryContainer)
            else inicio()
        }
        Column(Modifier.weight(1f)) {
            val doll = LocalDoll.current
            Text(
                if (actual && doll) "▶ $titulo" else titulo, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (actual) c.primary else if (elegida || resaltada) c.onSecondaryContainer else c.onSurface,
                fontWeight = if (actual && doll) FontWeight.Bold else null,
            )
            if (!subtitulo.isNullOrEmpty()) Text(
                subtitulo, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (elegida || resaltada) c.onSecondaryContainer.copy(alpha = 0.8f) else c.onSurfaceVariant,
            )
        }
        if (final != null) final()
        if (opciones != null) BotonMas(opciones, Modifier.padding(end = 4.dp))
        else Spacer(Modifier.width(16.dp))
    }
}

/** La carátula de 40 dp de las filas. */
@Composable
fun CaratulaFila(uri: String?) {
    Caratula(uri, Modifier.size(40.dp).bordeDoll(BORDE), LocalFormaArte.current)
}

/** El número de pista de las filas de un álbum («-» si no tiene). */
@Composable
fun NumeroFila(texto: String) {
    Text(texto, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** La píldora flotante de abajo (la barra de la selección y la de «Buscar en lista»). */
@Composable
fun BarraFlotante(modifier: Modifier = Modifier, contenido: @Composable RowScope.() -> Unit) {
    val doll = LocalDoll.current
    Surface(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        shape = if (doll) androidx.compose.ui.graphics.RectangleShape else CircleShape,
        color = if (doll) BOTON else MaterialTheme.colorScheme.secondary,
        contentColor = if (doll) ROJO else MaterialTheme.colorScheme.onSecondary,
        border = if (doll) androidx.compose.foundation.BorderStroke(1.dp, ROJO) else null,
        shadowElevation = 6.dp,
    ) {
        Row(
            Modifier.height(56.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(0.dp),
            content = contenido,
        )
    }
}

/** Qué tan abajo está una lista (0..1) y cómo llevarla a un punto, para la barra de desplazamiento. */
interface Desplazable {
    val total: Int
    val primero: Int
    val visibles: Int
    val enMovimiento: Boolean
    suspend fun ir(indice: Int)
}

fun LazyListState.desplazable() = object : Desplazable {
    override val total get() = layoutInfo.totalItemsCount
    override val primero get() = firstVisibleItemIndex
    override val visibles get() = layoutInfo.visibleItemsInfo.size
    override val enMovimiento get() = isScrollInProgress
    override suspend fun ir(indice: Int) = scrollToItem(indice)
}

fun LazyGridState.desplazable() = object : Desplazable {
    override val total get() = layoutInfo.totalItemsCount
    override val primero get() = firstVisibleItemIndex
    override val visibles get() = layoutInfo.visibleItemsInfo.size
    override val enMovimiento get() = isScrollInProgress
    override suspend fun ir(indice: Int) = scrollToItem(indice)
}

/**
 * La barra para ir rápido (el «índice del pulgar» de Phocid): aparece al desplazarse, se puede
 * arrastrar y muestra la inicial de lo que hay en ese lugar.
 */
@Composable
fun BoxScope.BarraDesplazamiento(d: Desplazable, inicial: (Int) -> String?, siempreIndice: Boolean) {
    if (d.total < 30) return
    var alto by remember { mutableFloatStateOf(1f) }
    var arrastrando by remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(false) }
    var fraccionArrastre by remember { mutableFloatStateOf(0f) }
    val alcance = rememberCoroutineScope()
    LaunchedEffect(d) {
        snapshotFlow { d.enMovimiento || arrastrando }.collectLatest { moviendo ->
            if (moviendo) visible = true
            else { delay(1200); visible = false }
        }
    }
    val maxPrimero = maxOf(1, d.total - d.visibles)
    val fraccion = if (arrastrando) fraccionArrastre else (d.primero.toFloat() / maxPrimero).coerceIn(0f, 1f)
    val densidad = LocalDensity.current
    val altoPulgar = with(densidad) { 48.dp.toPx() }
    // Solo el pulgar recibe toques (y solo cuando se ve): así no tapa los ⋮ de las filas
    Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(28.dp).onSizeChanged { alto = it.height.toFloat() }) {
        val y = (fraccion * (alto - altoPulgar)).roundToInt()
        AnimatedVisibility(
            visible || arrastrando, enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.offset { IntOffset(0, y) }.align(Alignment.TopEnd),
        ) {
            Box(
                Modifier.size(width = 28.dp, height = 48.dp)
                    .pointerInput(d) {
                        detectVerticalDragGestures(
                            onDragStart = { arrastrando = true; fraccionArrastre = fraccion },
                            onDragEnd = { arrastrando = false },
                            onDragCancel = { arrastrando = false },
                        ) { cambio, dy ->
                            cambio.consume()
                            fraccionArrastre = (fraccionArrastre + dy / (alto - altoPulgar)).coerceIn(0f, 1f)
                            alcance.launch { d.ir((fraccionArrastre * maxPrimero).roundToInt()) }
                        }
                    },
                contentAlignment = Alignment.CenterEnd,
            ) {
                Box(
                    Modifier.padding(end = 4.dp).size(width = 6.dp, height = 48.dp).clip(RoundedCornerShape(3.dp))
                        .background(if (arrastrando) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)),
                )
            }
        }
        if (arrastrando || (siempreIndice && visible)) {
            val texto = inicial((fraccion * maxPrimero).roundToInt())
            if (!texto.isNullOrEmpty()) {
                Box(
                    Modifier.offset { IntOffset(-with(densidad) { 64.dp.roundToPx() }, y - with(densidad) { 4.dp.roundToPx() }) }
                        .size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(texto, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
        }
    }
}

/** El color del título de los diálogos (rojo con la estética de Doll). */
@Composable
fun colorTitulo() = if (LocalDoll.current) ROJO else MaterialTheme.colorScheme.onSurface

/** La inicial para la barra de desplazamiento («#» para lo que empieza con un número o un símbolo). */
fun inicialDe(texto: String?): String? {
    val t = texto?.trimStart()?.firstOrNull() ?: return null
    return if (t.isLetter()) Indice.normalizar(t.toString()).uppercase() else "#"
}
