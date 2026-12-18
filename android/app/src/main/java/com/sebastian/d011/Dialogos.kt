package com.sebastian.d011

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.text.format.DateFormat
import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Date
import kotlin.math.roundToInt

@Composable
fun Dialogos(app: EstadoApp, est: EstadoVista) {
    val d = app.dialogo ?: return
    val cerrar = { app.dialogo = null }
    when (d) {
        is Dialogo.AgregarALista -> DialogoAgregarALista(app, d.entradas, cerrar)
        is Dialogo.NuevaLista -> DialogoNombre(
            if (d.entradas.isEmpty()) "Nueva lista de reproducción" else "Nueva lista de reproducción con " + Indice.pistas(d.entradas.size),
            "Nombre de la lista de reproducción", "", cerrar,
        ) { nombre ->
            Listas.crear(nombre, d.entradas)
            if (d.entradas.isNotEmpty()) app.aviso(Indice.plural(d.entradas.size, "pista añadida", "pistas añadidas") + " a «$nombre»")
        }
        is Dialogo.Renombrar -> DialogoNombre("Renombrar lista de reproducción", "Nuevo nombre", Listas.lista(d.id)?.nombre ?: "", cerrar) {
            Listas.renombrar(d.id, it)
        }
        is Dialogo.BorrarListas -> {
            val nombres = d.ids.mapNotNull { Listas.lista(it) }.filter { !it.esFavoritos }
            if (nombres.isEmpty()) { cerrar(); return }
            AlertDialog(
        modifier = Modifier.bordeDoll(), titleContentColor = colorTitulo(),
                onDismissRequest = cerrar,
                title = { Text(if (nombres.size == 1) "¿Eliminar lista de reproducción?" else "¿Eliminar ${nombres.size} listas de reproducción?") },
                text = {
                    Text(
                        if (nombres.size == 1) "La lista de reproducción “${nombres[0].nombre}” se eliminará permanentemente"
                        else "${nombres.size} listas de reproducción se eliminarán permanentemente",
                    )
                },
                confirmButton = { TextButton(onClick = { Listas.borrar(nombres.map { it.id }); cerrar() }) { Text("Eliminar") } },
                dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
            )
        }
        is Dialogo.QuitarDeLista -> {
            val l = Listas.lista(d.id)
            if (l == null) { cerrar(); return }
            val n = d.indices.size
            AlertDialog(
        modifier = Modifier.bordeDoll(), titleContentColor = colorTitulo(),
                onDismissRequest = cerrar,
                title = { Text("¿Eliminar " + Indice.pistas(n) + " de la lista de reproducción?") },
                text = { Text(Indice.plural(n, "pista se eliminará", "pistas se eliminarán") + " de la lista de reproducción “${l.nombre}”") },
                confirmButton = { TextButton(onClick = { Listas.quitar(d.id, d.indices); cerrar() }) { Text("Eliminar") } },
                dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
            )
        }
        is Dialogo.Detalles -> DialogoDetalles(d.cancion, cerrar)
        is Dialogo.VerVista -> HojaVista(app, d, cerrar)
        Dialogo.Temporizador -> DialogoTemporizador(est.s, cerrar)
        Dialogo.Velocidad -> DialogoVelocidad(app, est.s, cerrar)
        is Dialogo.Ocultar -> DialogoOcultar(d.carpeta, cerrar)
        is Dialogo.BorrarDelDisco -> {
            val n = d.canciones.size
            AlertDialog(
        modifier = Modifier.bordeDoll(), titleContentColor = colorTitulo(),
                onDismissRequest = cerrar,
                title = { Text(if (n == 1) "¿Borrar del disco?" else "¿Borrar $n canciones del disco?") },
                text = {
                    Text(
                        (if (n == 1) "«${d.canciones[0].tituloVisible}» se borrará del teléfono." else "Se borrarán del teléfono.") +
                            " No se puede deshacer."
                    )
                },
                confirmButton = { TextButton(onClick = { app.acciones.borrarConfirmado(d.canciones); cerrar() }) { Text("Borrar") } },
                dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
            )
        }
        Dialogo.AcercaDe -> AlertDialog(
        modifier = Modifier.bordeDoll(), titleContentColor = colorTitulo(),
            onDismissRequest = cerrar,
            confirmButton = { TextButton(onClick = cerrar) { Text("OK") } },
            title = { Text("D011 ${BuildConfig.VERSION_NAME}") },
            text = {
                // El mismo texto que el «Acerca de» de la PC (CREDITOS en pc/ventana.cpp)
                Text(
                    "Este es un proyecto creado únicamente por diversión; el personaje y las imágenes son " +
                        "propiedad de sus respectivos artistas:\n\n" +
                        "Logo: Glitch Productions\n" +
                        "Imagen de interfaz: dummblyx\n" +
                        "Ícono: pin de destructorrobo\n" +
                        "Diseño de la interfaz de Android: inspirado en Phocid\n" +
                        "Letra: Noto Sans Mono (SIL Open Font License)\n\n" +
                        "*Nota: no tenemos nada que ver con Glitch Productions.",
                )
            },
        )
    }
}

@Composable
private fun DialogoAgregarALista(app: EstadoApp, entradas: List<EntradaLista>, cerrar: () -> Unit) {
    val listas by Listas.listas.collectAsState()
    AlertDialog(
        modifier = Modifier.bordeDoll(), titleContentColor = colorTitulo(),
        onDismissRequest = cerrar,
        title = { Text("Añadir a lista de reproducción") },
        text = {
            LazyColumn(Modifier.heightIn(max = 400.dp)) {
                item {
                    Row(
                        Modifier.fillMaxWidth().clickable { app.dialogo = Dialogo.NuevaLista(entradas) }.padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Add, null)
                        Text("Nueva lista de reproducción", Modifier.padding(start = 16.dp))
                    }
                }
                items(listas, key = { it.id }) { l ->
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            Listas.agregar(l.id, entradas)
                            app.aviso(Indice.plural(entradas.size, "pista añadida", "pistas añadidas") + " a «${l.nombre}»")
                            cerrar()
                        }.padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(if (l.esFavoritos) Icons.Filled.Favorite else Icons.AutoMirrored.Filled.QueueMusic, null)
                        Column(Modifier.padding(start = 16.dp)) {
                            Text(l.nombre)
                            Text(Indice.pistas(l.entradas.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
    )
}

@Composable
private fun DialogoNombre(titulo: String, pista: String, inicial: String, cerrar: () -> Unit, aceptar: (String) -> Unit) {
    var texto by remember { mutableStateOf(inicial) }
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { foco.requestFocus() }
    AlertDialog(
        modifier = Modifier.bordeDoll(), titleContentColor = colorTitulo(),
        onDismissRequest = cerrar,
        title = { Text(titulo) },
        text = {
            OutlinedTextField(
                texto, { texto = it }, label = { Text(pista) }, singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(foco),
            )
        },
        confirmButton = { TextButton(enabled = texto.isNotBlank(), onClick = { aceptar(texto.trim()); cerrar() }) { Text("OK") } },
        dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
    )
}

/** Lo técnico del archivo (formato, frecuencia, tasa de bits), que el índice de Android no tiene. */
private class Tecnico(val formato: String?, val frecuencia: Int?, val bits: Int?, val tasa: Int?)

private fun leerTecnico(contexto: Context, uri: String): Tecnico {
    var formato: String? = null
    var frecuencia: Int? = null
    var tasa: Int? = null
    var bits: Int? = null
    val ex = MediaExtractor()
    try {
        ex.setDataSource(contexto, Uri.parse(uri), null)
        for (i in 0 until ex.trackCount) {
            val f = ex.getTrackFormat(i)
            val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
            if (!mime.startsWith("audio/")) continue
            formato = mime.removePrefix("audio/")
            if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) frecuencia = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            if (f.containsKey(MediaFormat.KEY_BIT_RATE)) tasa = f.getInteger(MediaFormat.KEY_BIT_RATE)
            break
        }
    } catch (_: Exception) {
    } finally {
        ex.release()
    }
    val r = MediaMetadataRetriever()
    try {
        r.setDataSource(contexto, Uri.parse(uri))
        if (tasa == null) tasa = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull()
        if (Build.VERSION.SDK_INT >= 31) {
            bits = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE)?.toIntOrNull()
            if (frecuencia == null) frecuencia = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull()
        }
    } catch (_: Exception) {
    } finally {
        try { r.release() } catch (_: Exception) {}
    }
    return Tecnico(formato, frecuencia, bits, tasa)
}

@Composable
private fun DialogoDetalles(c: Cancion, cerrar: () -> Unit) {
    val contexto = LocalContext.current
    var tecnico by remember { mutableStateOf<Tecnico?>(null) }
    LaunchedEffect(c.uri) { tecnico = withContext(Dispatchers.IO) { leerTecnico(contexto, c.uri) } }
    val desconocido = "<desconocido>"
    fun fecha(seg: Long) = if (seg <= 0) desconocido else
        DateFormat.getDateFormat(contexto).format(Date(seg * 1000)) + ", " + DateFormat.getTimeFormat(contexto).format(Date(seg * 1000))
    val t = tecnico
    val filas = listOf(
        "Título" to c.tituloVisible,
        "Artista" to (c.artistaVisible ?: desconocido),
        "Álbum" to (c.album ?: desconocido),
        "Artista del álbum" to (c.artistaAlbum ?: desconocido),
        "Género" to (c.genero ?: desconocido),
        "Año" to (if (c.anio > 0) c.anio.toString() else desconocido),
        "No. de pista" to (if (c.numero > 0) (if (c.disco > 0) "${c.disco}-${c.numero}" else "${c.numero}") else "-"),
        "Duración" to Indice.duracionLarga(c.duracion),
        "Ruta" to c.ruta,
        "Fecha de adición" to fecha(c.agregado),
        "Fecha de modificación" to fecha(c.modificado),
        "Tamaño" to (if (c.tamano > 0) Formatter.formatFileSize(contexto, c.tamano) else desconocido),
        "Formato" to (t?.formato ?: c.mime?.removePrefix("audio/") ?: desconocido),
        "Frecuencia de muestreo" to (t?.frecuencia?.let { "$it Hz" } ?: "…"),
        "Tasa de bits" to (t?.tasa?.let { "${(it / 1000.0).roundToInt()} kb/s" } ?: "…"),
        "Profundidad de bits" to (t?.bits?.toString() ?: if (t != null) "-" else "…"),
    )
    AlertDialog(
        modifier = Modifier.bordeDoll(), titleContentColor = colorTitulo(),
        onDismissRequest = cerrar,
        title = { Text("Detalles") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                for ((k, v) in filas) Row(Modifier.padding(vertical = 4.dp)) {
                    Text(k, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f).padding(end = 12.dp))
                    Text(v, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                }
            }
        },
        confirmButton = { TextButton(onClick = cerrar) { Text("OK") } },
    )
}

/** «Ver configuración»: tamaño de la cuadrícula, orden y sentido (una hoja que sube de abajo). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HojaVista(app: EstadoApp, d: Dialogo.VerVista, cerrar: () -> Unit) {
    val prefs = app.prefs
    val v = prefs.vista(d.lugar, d.defecto)
    ModalBottomSheet(onDismissRequest = cerrar, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            if (d.conCuadricula) {
                Text("Tamaño de la cuadrícula", style = MaterialTheme.typography.titleSmall)
                Slider(
                    value = v.cuadricula.toFloat(), onValueChange = { prefs.ponerVista(d.lugar, v.copy(cuadricula = it.roundToInt())) },
                    valueRange = 0f..6f, steps = 5, modifier = Modifier.padding(vertical = 8.dp),
                )
                Spacer(Modifier.height(8.dp))
            }
            Text("Ordenar por", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            var abierto by remember { mutableStateOf(false) }
            ExposedDropdownMenuBox(abierto, { abierto = it }) {
                OutlinedTextField(
                    v.orden.texto, {}, readOnly = true, singleLine = true,
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(abierto) },
                    shape = MaterialTheme.shapes.extraLarge,
                    modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                )
                ExposedDropdownMenu(abierto, { abierto = false }) {
                    for (o in d.opciones) DropdownMenuItem(text = { Text(o.texto) }, onClick = { prefs.ponerVista(d.lugar, v.copy(orden = o)); abierto = false })
                }
            }
            Spacer(Modifier.height(16.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(v.ascendente, { prefs.ponerVista(d.lugar, v.copy(ascendente = true)) }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Ascendente") }
                SegmentedButton(!v.ascendente, { prefs.ponerVista(d.lugar, v.copy(ascendente = false)) }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Descendiente") }
            }
        }
    }
}

@Composable
private fun DialogoTemporizador(s: ServicioReproduccion, cerrar: () -> Unit) {
    val fin by s.temporizador.collectAsState()
    var minutos by remember { mutableFloatStateOf(10f) }
    var terminar by remember { mutableStateOf(s.terminarUltimaPista) }
    var ahora by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(fin) {
        while (fin != null) { ahora = SystemClock.elapsedRealtime(); delay(500) }
    }
    val f = fin
    AlertDialog(
        modifier = Modifier.bordeDoll(), titleContentColor = colorTitulo(),
        onDismissRequest = cerrar,
        title = { Text("Temporizador de sueño") },
        text = {
            Column {
                if (f != null) {
                    Text(Indice.duracionLarga(maxOf(0L, f - ahora)), style = MaterialTheme.typography.displaySmall)
                    Text("La reproducción se pausará cuando llegue a cero.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text("%02d:00".format(minutos.roundToInt()), style = MaterialTheme.typography.displaySmall)
                    Slider(minutos, { minutos = it }, valueRange = 1f..120f, modifier = Modifier.padding(vertical = 8.dp))
                    Row(Modifier.fillMaxWidth().clickable { terminar = !terminar }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(terminar, { terminar = it })
                        Text("Terminar última pista")
                    }
                }
            }
        },
        confirmButton = {
            if (f != null) TextButton(onClick = { s.cancelarTemporizador(); cerrar() }) { Text("Cancelar temporizador") }
            else TextButton(onClick = {
                s.programarTemporizador(minutos.roundToInt(), terminar)
                cerrar()
            }) { Text("Establecer") }
        },
        dismissButton = { TextButton(onClick = cerrar) { Text("Cerrar") } },
    )
}

@Composable
private fun DialogoVelocidad(app: EstadoApp, s: ServicioReproduccion, cerrar: () -> Unit) {
    val prefs = app.prefs
    var velocidad by remember { mutableFloatStateOf(prefs.velocidad) }
    var tono by remember { mutableFloatStateOf(prefs.tono) }
    var sincronizar by remember { mutableStateOf(prefs.sincronizarTono) }
    fun aplicar(v: Float, t: Float, sync: Boolean) {
        prefs.velocidad = v; prefs.tono = t; prefs.sincronizarTono = sync
        s.aplicarVelocidad()
    }
    val antes = remember { Triple(prefs.velocidad, prefs.tono, prefs.sincronizarTono) }
    AlertDialog(
        modifier = Modifier.bordeDoll(), titleContentColor = colorTitulo(),
        onDismissRequest = { aplicar(antes.first, antes.second, antes.third); cerrar() },
        title = { Text("Velocidad y tono") },
        text = {
            Column {
                Text("Velocidad", style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("%.2f×".format(velocidad), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                    IconButton(onClick = { velocidad = 1f; aplicar(velocidad, tono, sincronizar) }) { Icon(Icons.Filled.RestartAlt, "Restablecer") }
                }
                Slider(velocidad, { velocidad = (it * 20).roundToInt() / 20f; aplicar(velocidad, tono, sincronizar) }, valueRange = 0.25f..3f)
                Spacer(Modifier.height(8.dp))
                Text("Tono", style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val t = tono.roundToInt()
                    Text(if (t >= 0) "+$t" else "$t", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                    IconButton(onClick = { tono = 0f; aplicar(velocidad, tono, sincronizar) }, enabled = !sincronizar) { Icon(Icons.Filled.RestartAlt, "Restablecer") }
                }
                Slider(tono, { tono = it.roundToInt().toFloat(); aplicar(velocidad, tono, sincronizar) }, valueRange = -12f..12f, steps = 23, enabled = !sincronizar)
                Row(Modifier.fillMaxWidth().clickable { sincronizar = !sincronizar; aplicar(velocidad, tono, sincronizar) }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(sincronizar, { sincronizar = it; aplicar(velocidad, tono, sincronizar) })
                    Text("Sincronizar tono a velocidad")
                }
            }
        },
        confirmButton = { TextButton(onClick = cerrar) { Text("OK") } },
        dismissButton = { TextButton(onClick = { aplicar(antes.first, antes.second, antes.third); cerrar() }) { Text("Cancelar") } },
    )
}

/** Elegir qué nivel ocultar: la carpeta o alguna de las que la contienen (con sus subcarpetas). */
@Composable
fun DialogoOcultar(carpeta: String, onCerrar: () -> Unit) {
    val opciones = remember(carpeta) { Indice.ancestros(carpeta, Biblioteca.raices) }
    var elegida by remember { mutableIntStateOf(0) }
    if (opciones.isEmpty()) {
        LaunchedEffect(Unit) { onCerrar() }
        return
    }
    AlertDialog(
        modifier = Modifier.bordeDoll(), titleContentColor = colorTitulo(),
        onDismissRequest = onCerrar,
        title = { Text("Ocultar carpeta") },
        text = {
            Column {
                Text("Sus canciones (y las de sus subcarpetas) dejan de aparecer en la biblioteca. Los archivos no se tocan.")
                Spacer(Modifier.height(8.dp))
                opciones.forEachIndexed { i, ruta ->
                    Row(
                        Modifier.fillMaxWidth().clickable { elegida = i }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = i == elegida, onClick = { elegida = i })
                        Text(Indice.rutaVisible(ruta, Biblioteca.raices), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { Biblioteca.ocultar(opciones[elegida]); onCerrar() }) { Text("Ocultar") } },
        dismissButton = { TextButton(onClick = onCerrar) { Text("Cancelar") } },
    )
}
