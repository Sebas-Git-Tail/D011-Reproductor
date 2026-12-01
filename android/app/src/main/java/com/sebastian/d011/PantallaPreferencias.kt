package com.sebastian.d011

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Brightness4
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.FormatPaint
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.HdrAuto
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PeopleAlt
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SpaceDashboard
import androidx.compose.material.icons.filled.SwipeLeft
import androidx.compose.material.icons.filled.SwipeVertical
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private class SeccionPref(val titulo: String, val icono: ImageVector, val resumen: String)

private val SECCIONES = listOf(
    SeccionPref("Interfaz", Icons.Filled.Dashboard, "Tema oscuro, Color del tema, …"),
    SeccionPref("Pantalla de inicio", Icons.Filled.Home, "Pestañas de pantalla de inicio, Pestañas desplazables, …"),
    SeccionPref("Reproduciendo ahora", Icons.Filled.PlayCircleOutline, "Diseño de reproducción actual, …"),
    SeccionPref("Reproducción", Icons.AutoMirrored.Filled.VolumeUp, "Reproducir al conectar auriculares, …"),
    SeccionPref("Indexación", Icons.Filled.Inventory2, "Lista de bloqueos, Volver a escanear, …"),
    SeccionPref("Misceláneo", Icons.Filled.MoreHoriz, "Introducción de Doll, …"),
    SeccionPref("Acerca de", Icons.Filled.Info, "Versión, Actualizaciones, Créditos, …"),
)

@Composable
fun PantallaPreferencias(app: EstadoApp) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        BarraSuperior("Preferencias", { app.atras() })
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            SECCIONES.forEachIndexed { i, s -> ItemPref(s.icono, s.titulo, s.resumen) { app.ir(Destino.Seccion(i)) } }
        }
    }
}

/** Una opción: ícono, título, lo que vale ahora y, si es de sí o no, el interruptor. */
@Composable
private fun ItemPref(
    icono: ImageVector, titulo: String, subtitulo: String? = null, interruptor: Boolean? = null,
    final: (@Composable () -> Unit)? = null, onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(56.dp)) { Icon(icono, null, tint = if (LocalDoll.current) ROJO else MaterialTheme.colorScheme.onSurface) }
        Column(Modifier.weight(1f)) {
            Text(titulo, style = MaterialTheme.typography.bodyLarge)
            if (!subtitulo.isNullOrEmpty()) Text(subtitulo, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (interruptor != null) Switch(interruptor, { onClick() }, Modifier.padding(start = 12.dp))
        final?.invoke()
    }
}

/** Los diálogos de las opciones (elegir una, varias o un número). */
private sealed interface DialogoPref {
    class Una(val titulo: String, val opciones: List<String>, val elegida: Int, val elegir: (Int) -> Unit) : DialogoPref
    class Varias(val titulo: String, val opciones: List<String>, val elegidas: Set<Int>, val elegir: (Set<Int>) -> Unit) : DialogoPref
    class Numero(val titulo: String, val valor: Float, val desde: Float, val hasta: Float, val formato: (Float) -> String, val elegir: (Float) -> Unit) : DialogoPref
    class ColorPropio(val app: EstadoApp) : DialogoPref
    class Texto(val titulo: String, val texto: String) : DialogoPref
}

@Composable
fun SeccionPreferencias(app: EstadoApp, n: Int) {
    val p = app.prefs
    var dialogo by remember { mutableStateOf<DialogoPref?>(null) }
    fun aplicar() = app.s?.aplicarPreferencias()
    val s = SECCIONES[n]
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        BarraSuperior(s.titulo, { app.atras() })
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            when (n) {
                0 -> {
                    val temas = listOf("Seguir el sistema", "Claro", "Oscuro")
                    ItemPref(Icons.Filled.Brightness4, "Tema oscuro", temas[p.temaOscuro]) {
                        dialogo = DialogoPref.Una("Tema oscuro", temas, p.temaOscuro) { p.temaOscuro = it }
                    }
                    val colores = listOf("Material You", "D011 (Doll: negro y rojo)", "Personalizado")
                    ItemPref(Icons.Filled.Palette, "Color del tema", colores[p.colorTema]) {
                        dialogo = DialogoPref.Una("Color del tema", colores, p.colorTema) {
                            p.colorTema = it
                            if (it == 2) dialogo = DialogoPref.ColorPropio(app)
                        }
                    }
                    ItemPref(Icons.Filled.FormatPaint, "Cambiar color del tema según el arte", interruptor = p.colorSegunArte) { p.colorSegunArte = !p.colorSegunArte }
                    ItemPref(Icons.Filled.Contrast, "Fondo blanco/negro puro", interruptor = p.negroPuro) { p.negroPuro = !p.negroPuro }
                    ItemPref(Icons.Filled.Wallpaper, "Doll de fondo", "Solo con el color D011", interruptor = p.dollFondo) { p.dollFondo = !p.dollFondo }
                    ItemPref(Icons.Filled.TextFields, "Letra de terminal", "Monoespaciada, como la versión de PC", interruptor = p.letraTerminal) { p.letraTerminal = !p.letraTerminal }
                    val extraccion = listOf("Preferir vibrantes", "Preferir sombríos", "Solo vibrantes", "Solo sombríos")
                    ItemPref(Icons.Filled.Colorize, "Extracción de colores de arte", extraccion[p.extraccion]) {
                        dialogo = DialogoPref.Una("Extracción de colores de arte", extraccion, p.extraccion) { p.extraccion = it }
                    }
                    val formas = listOf("Cuadrado", "Cuadrado redondeado", "Círculo")
                    ItemPref(Icons.Filled.CropSquare, "Forma del arte", formas[p.formaArte]) {
                        dialogo = DialogoPref.Una("Forma del arte", formas, p.formaArte) { p.formaArte = it }
                    }
                    ItemPref(Icons.Filled.ZoomIn, "Escala de interfaz de usuario", "%.2f×".format(p.escala)) {
                        dialogo = DialogoPref.Numero("Escala de interfaz de usuario", p.escala, 0.5f, 2f, { "%.2f×".format(it) }) { p.escala = it }
                    }
                    ItemPref(Icons.Filled.SwipeLeft, "Umbral de deslizamiento", "%.2f×".format(p.umbral)) {
                        dialogo = DialogoPref.Numero("Umbral de deslizamiento", p.umbral, 0.25f, 1.75f, { "%.2f×".format(it) }) { p.umbral = it }
                    }
                    val botones = listOf("repetir" to "Repetir", "aleatorio" to "Shuffle", "favorito" to "Favorito")
                    val elegidos = p.botonesNotificacion.split(',').filter { it.isNotEmpty() }
                    ItemPref(
                        Icons.Filled.Notifications, "Botones de notificaciones",
                        botones.filter { it.first in elegidos }.joinToString(" y ") { it.second }.ifEmpty { "Ninguno" },
                    ) {
                        dialogo = DialogoPref.Varias(
                            "Botones de notificaciones", botones.map { it.second },
                            botones.indices.filter { botones[it].first in elegidos }.toSet(),
                        ) { set -> p.botonesNotificacion = set.sorted().joinToString(",") { botones[it].first }; aplicar() }
                    }
                    val alta = listOf("Nunca", "Solo en el reproductor", "Siempre")
                    ItemPref(Icons.Filled.HdrAuto, "Cargar arte de alta resolución", alta[p.arteAlta]) {
                        dialogo = DialogoPref.Una("Cargar arte de alta resolución", alta, p.arteAlta) { p.arteAlta = it }
                    }
                    ItemPref(Icons.AutoMirrored.Filled.Label, "Siempre mostrar índice del pulgar al desplazarse", interruptor = p.indicePulgar) { p.indicePulgar = !p.indicePulgar }
                    val separadores = listOf(" & ", ", ", " / ", "; ", " · ")
                    ItemPref(Icons.Filled.PeopleAlt, "Separador de metadatos", "Solo aplica a las pistas en la cola") {
                        dialogo = DialogoPref.Una("Separador de metadatos", separadores.map { "A${it}B" }, separadores.indexOf(p.separador).coerceAtLeast(0)) { p.separador = separadores[it] }
                    }
                }
                1 -> {
                    ItemPref(Icons.Filled.Tab, "Pestañas de pantalla de inicio", p.pestanasVisibles().joinToString(", ") { it.texto }) { app.ir(Destino.PestanasPref) }
                    ItemPref(Icons.Filled.ViewCarousel, "Pestañas desplazables", interruptor = p.pestanasDesplazables) { p.pestanasDesplazables = !p.pestanasDesplazables }
                    val estilos = listOf("Solo texto", "Solo icono", "Texto e icono")
                    ItemPref(Icons.Filled.TextFields, "Estilo de pestañas", estilos[p.estiloPestanas]) {
                        dialogo = DialogoPref.Una("Estilo de pestañas", estilos, p.estiloPestanas) { p.estiloPestanas = it }
                    }
                    val todas by Biblioteca.canciones.collectAsState()
                    ItemPref(
                        Icons.Filled.FolderSpecial, "Raíz de la pestaña de carpeta",
                        if (p.raizCarpetas.isEmpty()) "Automático" else Indice.rutaVisible(p.raizCarpetas, Biblioteca.raices),
                        final = if (p.raizCarpetas.isNotEmpty()) ({ IconButton(onClick = { p.raizCarpetas = "" }) { Icon(Icons.Filled.RestartAlt, "Restablecer") } }) else null,
                    ) {
                        val auto = Indice.raizComun(todas.map { it.carpeta }.toSet())
                        val opciones = (listOf("") + Biblioteca.raices + Indice.arbol(todas, auto).subcarpetas.map { it.ruta }).distinct()
                        dialogo = DialogoPref.Una(
                            "Raíz de la pestaña de carpeta",
                            opciones.map { if (it.isEmpty()) "Automático" else Indice.rutaVisible(it, Biblioteca.raices).let { v -> if (v == "/") it else v } },
                            opciones.indexOf(p.raizCarpetas).coerceAtLeast(0),
                        ) { p.raizCarpetas = opciones[it] }
                    }
                    ItemPref(Icons.Filled.Wallpaper, "Tarjetas de colores basadas en arte", interruptor = p.tarjetasColor) { p.tarjetasColor = !p.tarjetasColor }
                    val clic = listOf("Reproducir todo", "Reproducir", "Abrir menú")
                    ItemPref(Icons.Filled.TouchApp, "Acción al tocar una pista", clic[p.accionClic]) {
                        dialogo = DialogoPref.Una("Acción al tocar una pista", clic, p.accionClic) { p.accionClic = it }
                    }
                }
                2 -> {
                    val disenos = listOf("Por defecto", "Sin fila")
                    ItemPref(Icons.Filled.SpaceDashboard, "Diseño de reproducción actual", disenos[p.disenoReproductor]) {
                        dialogo = DialogoPref.Una("Diseño de reproducción actual", disenos, p.disenoReproductor) { p.disenoReproductor = it }
                    }
                    ItemPref(
                        Icons.Filled.Palette, "Pantalla de reproductor de color basada en arte",
                        "Podría ser sobrescrito por «Interfaz › Cambiar color del tema según el arte»", interruptor = p.reproductorColor,
                    ) { p.reproductorColor = !p.reproductorColor }
                    ItemPref(Icons.Filled.GridView, "Fondo de reproductor colorido", interruptor = p.fondoColorido) { p.fondoColorido = !p.fondoColorido }
                    ItemPref(Icons.Filled.SwipeVertical, "Deslizar para eliminar de la fila", interruptor = p.deslizarQuitar) { p.deslizarQuitar = !p.deslizarQuitar }
                    val letras = listOf("Por defecto", "Dos líneas", "Deshabilitada")
                    ItemPref(Icons.Filled.Lyrics, "Visualización de letras", letras[p.letras]) {
                        dialogo = DialogoPref.Una("Visualización de letras", letras, p.letras) { p.letras = it }
                    }
                    ItemPref(Icons.Filled.ZoomIn, "Escala de la letra", "%.2f×".format(p.escalaLetra)) {
                        dialogo = DialogoPref.Numero("Escala de la letra", p.escalaLetra, 0.5f, 2f, { "%.2f×".format(it) }) { p.escalaLetra = it }
                    }
                    ItemPref(Icons.Filled.SwipeVertical, "Desplazar letra automáticamente", interruptor = p.letraAutomatica) { p.letraAutomatica = !p.letraAutomatica }
                }
                3 -> {
                    ItemPref(Icons.Filled.Headphones, "Reproducir al conectar auriculares", interruptor = p.reproducirAlConectar) { p.reproducirAlConectar = !p.reproducirAlConectar }
                    ItemPref(Icons.Filled.PauseCircle, "Pausar en caso de pérdida de enfoque de audio", interruptor = p.pausarPerdidaFoco) { p.pausarPerdidaFoco = !p.pausarPerdidaFoco; aplicar() }
                    ItemPref(Icons.Filled.Shuffle, "Barajear en repetición", "Con aleatorio y repetir todo, cada vuelta se mezcla de nuevo", interruptor = p.barajarEnRepeticion) { p.barajarEnRepeticion = !p.barajarEnRepeticion }
                    ItemPref(Icons.Filled.BatterySaver, "Descarga de audio", "Reduce el uso de la batería, pero puede causar problemas de reproducción.", interruptor = p.descargaAudio) { p.descargaAudio = !p.descargaAudio; aplicar() }
                    ItemPref(Icons.Filled.Equalizer, "Abrir ecualizador del sistema") { app.acciones.abrirEcualizador() }
                }
                4 -> {
                    val negra by Biblioteca.negra.collectAsState()
                    ItemPref(Icons.Filled.FolderOff, "Lista de bloqueos", Indice.plural(negra.size, "carpeta oculta", "carpetas ocultas")) { app.ir(Destino.Ocultas) }
                    ItemPref(Icons.Filled.Refresh, "Volver a escanear la biblioteca") { Caratulas.olvidar(); app.acciones.volverABuscar() }
                    ItemPref(Icons.AutoMirrored.Filled.Help, "Ayuda de indexación") {
                        dialogo = DialogoPref.Texto(
                            "Ayuda de indexación",
                            "D011 usa la música que Android ya tiene indexada (de cualquier carpeta del celular o de la tarjeta).\n\n" +
                                "Lista de bloqueos: las carpetas ocultas (y sus subcarpetas) no aparecen en la biblioteca. Los archivos no se tocan. " +
                                "Para ocultar una, «Ocultar carpeta…» en el menú de una canción o de una carpeta.\n\n" +
                                "Artistas: «A & B», «A, B», «A feat. B» o «A / B» cuentan como dos artistas.",
                        )
                    }
                }
                5 -> {
                    ItemPref(Icons.Filled.School, "Ver la introducción", "Doll explica la pantalla otra vez") {
                        app.pila.clear(); app.pila.add(Destino.Inicio); app.intro = true
                    }
                    ItemPref(Icons.Filled.SettingsBackupRestore, "Restablecer la vista de las listas", "Orden y cuadrícula de todas las pestañas") {
                        for (pe in Pestana.entries) p.ponerVista("inicio_" + pe.id, opcionesPestana(pe).second)
                        app.aviso("Listo.")
                    }
                }
                6 -> {
                    ItemPref(Icons.Filled.Info, "Versión", BuildConfig.VERSION_NAME) {}
                    ItemPref(Icons.Filled.Update, "Buscar actualizaciones") { app.acciones.buscarActualizacion() }
                    ItemPref(Icons.Filled.PeopleAlt, "Créditos") { app.dialogo = Dialogo.AcercaDe }
                }
            }
        }
    }
    when (val d = dialogo) {
        null -> Unit
        is DialogoPref.Una -> AlertDialog(
        modifier = Modifier.bordeDoll(), titleContentColor = colorTitulo(),
            onDismissRequest = { dialogo = null },
            title = { Text(d.titulo) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    d.opciones.forEachIndexed { i, o ->
                        Row(
                            Modifier.fillMaxWidth().clickable { dialogo = null; d.elegir(i) }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(i == d.elegida, { dialogo = null; d.elegir(i) })
                            Text(o, Modifier.padding(start = 8.dp))
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { dialogo = null }) { Text("Cancelar") } },
        )
        is DialogoPref.Varias -> {
            var elegidas by remember(d) { mutableStateOf(d.elegidas) }
            AlertDialog(
        modifier = Modifier.bordeDoll(), titleContentColor = colorTitulo(),
                onDismissRequest = { dialogo = null },
                title = { Text(d.titulo) },
                text = {
                    Column {
                        d.opciones.forEachIndexed { i, o ->
                            Row(
                                Modifier.fillMaxWidth().clickable { elegidas = if (i in elegidas) elegidas - i else elegidas + i }.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(i in elegidas, { elegidas = if (i in elegidas) elegidas - i else elegidas + i })
                                Text(o, Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { d.elegir(elegidas); dialogo = null }) { Text("OK") } },
                dismissButton = { TextButton(onClick = { dialogo = null }) { Text("Cancelar") } },
            )
        }
        is DialogoPref.Numero -> {
            var v by remember(d) { mutableFloatStateOf(d.valor) }
            AlertDialog(
        modifier = Modifier.bordeDoll(), titleContentColor = colorTitulo(),
                onDismissRequest = { dialogo = null },
                title = { Text(d.titulo) },
                text = {
                    Column {
                        Text(d.formato(v), style = MaterialTheme.typography.headlineSmall)
                        Slider(v, { v = (it * 20).roundToInt() / 20f }, valueRange = d.desde..d.hasta)
                    }
                },
                confirmButton = { TextButton(onClick = { d.elegir(v); dialogo = null }) { Text("OK") } },
                dismissButton = {
                    Row {
                        TextButton(onClick = { d.elegir(1f); dialogo = null }) { Text("Restablecer") }
                        TextButton(onClick = { dialogo = null }) { Text("Cancelar") }
                    }
                },
            )
        }
        is DialogoPref.ColorPropio -> {
            var matiz by remember { mutableFloatStateOf(p.matiz) }
            var croma by remember { mutableFloatStateOf(p.croma) }
            AlertDialog(
        modifier = Modifier.bordeDoll(), titleContentColor = colorTitulo(),
                onDismissRequest = { dialogo = null },
                title = { Text("Color del tema") },
                text = {
                    Column {
                        Box(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                            Box(
                                Modifier.size(48.dp)
                                    .background(androidx.compose.ui.graphics.Color.hsv(matiz % 360, (croma / 100f).coerceIn(0f, 1f), 0.85f), MaterialTheme.shapes.medium),
                            )
                        }
                        Text("Matiz: ${matiz.roundToInt()}°")
                        Slider(matiz, { matiz = it }, valueRange = 0f..359f)
                        Text("Croma: ${croma.roundToInt()}%")
                        Slider(croma, { croma = it }, valueRange = 5f..100f)
                    }
                },
                confirmButton = { TextButton(onClick = { p.matiz = matiz; p.croma = croma; dialogo = null }) { Text("OK") } },
                dismissButton = { TextButton(onClick = { dialogo = null }) { Text("Cancelar") } },
            )
        }
        is DialogoPref.Texto -> AlertDialog(
        modifier = Modifier.bordeDoll(), titleContentColor = colorTitulo(),
            onDismissRequest = { dialogo = null },
            title = { Text(d.titulo) },
            text = { Text(d.texto) },
            confirmButton = { TextButton(onClick = { dialogo = null }) { Text("OK") } },
        )
    }
}

/** La lista de bloqueos: las carpetas ocultas, para volver a mostrarlas. */
@Composable
fun PantallaOcultas(app: EstadoApp) {
    val negra by Biblioteca.negra.collectAsState()
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        BarraSuperior("Lista de bloqueos", { app.atras() })
        if (negra.isEmpty()) {
            Text(
                "No hay carpetas ocultas. Para ocultar una, «Ocultar carpeta…» en el menú de una canción o de una carpeta.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp),
            )
        }
        LazyColumn(Modifier.fillMaxSize()) {
            itemsIndexed(negra.sorted(), key = { _, r -> r }) { _, ruta ->
                Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.FolderOff, null)
                    Text(Indice.rutaVisible(ruta, Biblioteca.raices), Modifier.weight(1f).padding(horizontal = 16.dp))
                    TextButton(onClick = { Biblioteca.mostrar(ruta) }) { Text("Mostrar") }
                }
            }
        }
    }
}

/** Qué pestañas hay en el inicio y en qué orden (arrastrar desde ≡). */
@Composable
fun PantallaPestanas(app: EstadoApp) {
    val p = app.prefs
    val orden = p.pestanasEnOrden()
    val ocultas = p.pestanasOcultas.split(',').filter { it.isNotEmpty() }.toSet()
    val arrastre = remember { Arrastre() }
    val alto = with(LocalDensity.current) { 56.dp.toPx() }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        BarraSuperior("Pestañas de pantalla de inicio", { app.atras() })
        LazyColumn(Modifier.fillMaxSize()) {
            itemsIndexed(orden, key = { _, t -> t.id }) { _, t ->
                Row(
                    Modifier.arrastrada(arrastre, t.id).fillMaxWidth().heightIn(min = 56.dp)
                        .clickable {
                            val nuevas = if (t.id in ocultas) ocultas - t.id else ocultas + t.id
                            if (nuevas.size < Pestana.entries.size) p.pestanasOcultas = nuevas.joinToString(",")
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(t.id !in ocultas, null, Modifier.padding(start = 12.dp))
                    Text(t.texto, Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.bodyLarge)
                    Box(
                        Modifier.size(56.dp).manija(arrastre, t.id, alto, { p.pestanasEnOrden().indexOf(t) }, { Pestana.entries.size }) { de, a ->
                            val l = p.pestanasEnOrden().toMutableList()
                            l.add(a, l.removeAt(de))
                            p.pestanas = l.joinToString(",") { it.id }
                        },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.DragHandle, "Mover") }
                }
            }
        }
        Spacer(Modifier.navigationBarsPadding())
    }
}
