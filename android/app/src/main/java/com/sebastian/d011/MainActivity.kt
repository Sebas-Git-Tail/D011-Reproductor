package com.sebastian.d011

import android.app.RecoverableSecurityException
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.IntentCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity(), Acciones {

    companion object {
        const val ACCION_LISTA = "com.sebastian.d011.LISTA"
    }

    private lateinit var prefs: Prefs
    private var app: EstadoApp? = null
    private var listaAExportar: String? = null
    private val actualizacion = EstadoActualizacion()
    private var controlador: ListenableFuture<MediaController>? = null
    private var agregarAlElegir = false

    private val elegirArchivos = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@registerForActivityResult
        val agregar = agregarAlElegir
        lifecycleScope.launch { aplicar(Explorador.temasDeArchivos(this@MainActivity, uris, conservar = true), agregar) }
    }

    private val elegirCarpeta = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { arbol ->
        if (arbol == null) return@registerForActivityResult
        val agregar = agregarAlElegir
        lifecycleScope.launch {
            val temas = Explorador.temasDeCarpeta(this@MainActivity, arbol)
            if (temas.isEmpty()) aviso("No hay canciones en esa carpeta.")
            else aplicar(temas, agregar)
        }
    }

    // Exportar una lista como .m3u8 / importar una
    private val exportar = registerForActivityResult(ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { uri ->
        val id = listaAExportar ?: return@registerForActivityResult
        val l = Listas.lista(id)
        if (uri == null || l == null) return@registerForActivityResult
        try {
            contentResolver.openOutputStream(uri)?.use { it.write(Listas.m3u(l, Biblioteca.canciones.value).toByteArray()) }
            aviso("Se exportó 1 lista de reproducción")
        } catch (e: Exception) {
            aviso("No se pudo exportar: ${e.message}")
        }
    }

    private val importar = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        var n = 0
        for (uri in uris) try {
            val texto = contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: continue
            val nombre = Explorador.nombre(this, uri).substringBeforeLast('.')
            Listas.crear(nombre, Listas.desdeM3u(texto, Biblioteca.canciones.value))
            n++
        } catch (_: Exception) {
        }
        if (uris.isNotEmpty()) aviso(if (n == 1) "Se importó 1 lista de reproducción" else "Se importaron $n listas de reproducción")
    }

    private var pedidas = 0
    private val pedirPermiso = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) Biblioteca.iniciar(this)
    }

    // Borrar del disco: Android pide la confirmación con su propio cuadro (o, en la 10, el permiso por archivo)
    private var porBorrar: List<Cancion> = emptyList()
    private var reintentarBorrado = false
    private val confirmarBorrado = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val cs = porBorrar
        porBorrar = emptyList()
        if (r.resultCode != RESULT_OK) return@registerForActivityResult
        if (reintentarBorrado) borrarConfirmado(cs)   // Android 10: con el permiso dado, se vuelve a intentar
        else borradas(cs)
    }
    private val pedirEscritura = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val cs = porBorrar
        porBorrar = emptyList()
        if (ok) borrarConfirmado(cs) else aviso("Sin permiso para borrar.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        prefs = Prefs.de(this)
        Listas.iniciar(this)
        setContent { Aplicacion(prefs, actualizacion, this) { app = it } }
        if (savedInstanceState == null) procesar(intent)
        // Como Bodrio: al abrir, se fija si hay una versión nueva en el servidor
        lifecycleScope.launch {
            delay(1500)
            (Actualizador.buscar(this@MainActivity) as? Actualizador.Resultado.Nueva)?.let {
                actualizacion.disponible = it.disponible
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Conectarse a la sesión crea el servicio (y lo mantiene mientras la app está a la vista)
        val token = SessionToken(this, ComponentName(this, ServicioReproduccion::class.java))
        controlador = MediaController.Builder(this, token).buildAsync()
        Biblioteca.iniciar(this)      // también al volver de los ajustes, por si dio el permiso ahí
    }

    override fun onStop() {
        controlador?.let { MediaController.releaseFuture(it) }
        controlador = null
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        procesar(intent)
    }

    /** «Abrir con» o «Compartir» desde otra app: reemplaza la lista y suena. */
    private fun procesar(intent: Intent?) {
        // Acceso directo de una lista (Crear acceso directo): la reproduce
        if (intent?.action == ACCION_LISTA) {
            val id = intent.getStringExtra("lista") ?: return
            lifecycleScope.launch {
                val s = ServicioReproduccion.activo.filterNotNull().first()
                val l = Listas.lista(id)
                if (l == null) { aviso("Lista de reproducción no encontrada"); return@launch }
                if (Biblioteca.canciones.value.isEmpty()) Biblioteca.escanear(this@MainActivity)
                val cs = Listas.canciones(l, Biblioteca.canciones.value)
                if (cs.isNotEmpty()) s.cargar(cs.map { it.tema })
            }
            return
        }
        val uris: List<Uri> = when (intent?.action) {
            Intent.ACTION_VIEW -> listOfNotNull(intent.data)
            Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE ->
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) ?: emptyList()
            else -> emptyList()
        }
        if (uris.isEmpty()) return
        lifecycleScope.launch { aplicar(Explorador.temasDeArchivos(this@MainActivity, uris, conservar = true), false) }
    }

    private suspend fun aplicar(temas: List<Tema>, agregar: Boolean) {
        if (temas.isEmpty()) return
        val s = ServicioReproduccion.activo.filterNotNull().first()     // espera a que el servicio esté listo
        if (agregar) s.agregar(temas) else s.cargar(temas)
    }

    private fun aviso(texto: String) = Toast.makeText(this, texto, Toast.LENGTH_LONG).show()

    // ----------------------------------------------------------------------- Acciones

    override fun abrir(archivos: Boolean, agregar: Boolean) {
        agregarAlElegir = agregar
        try {
            if (archivos) elegirArchivos.launch(arrayOf("audio/*", "application/ogg"))
            else elegirCarpeta.launch(null)
        } catch (e: Exception) {
            aviso("No se pudo abrir el selector de archivos.")
        }
    }

    override fun pedirPermisoMusica() {
        // Si ya lo negó dos veces, Android no vuelve a preguntar: se abren los ajustes de la app
        if (pedidas >= 2 && !shouldShowRequestPermissionRationale(Biblioteca.permiso)) {
            aviso("Activá «Música y audio» en Permisos.")
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }
        pedidas++
        pedirPermiso.launch(Biblioteca.permiso)
    }

    override fun borrarDelDisco(canciones: List<Cancion>) {
        if (canciones.isEmpty()) return
        if (Build.VERSION.SDK_INT >= 30) {
            porBorrar = canciones
            reintentarBorrado = false
            val pedido = MediaStore.createDeleteRequest(contentResolver, canciones.map { Uri.parse(it.uri) })
            confirmarBorrado.launch(IntentSenderRequest.Builder(pedido.intentSender).build())
        } else app?.dialogo = Dialogo.BorrarDelDisco(canciones)
    }

    override fun borrarConfirmado(canciones: List<Cancion>) {
        if (Build.VERSION.SDK_INT < 29 &&
            checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            porBorrar = canciones
            pedirEscritura.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        val hechas = mutableListOf<Cancion>()
        for ((i, c) in canciones.withIndex()) {
            try {
                if (contentResolver.delete(Uri.parse(c.uri), null, null) > 0) hechas += c
            } catch (e: SecurityException) {
                // Android 10: una canción que no agregó D011 necesita permiso; se pide y se sigue después
                if (Build.VERSION.SDK_INT >= 29 && e is RecoverableSecurityException) {
                    borradas(hechas)
                    porBorrar = canciones.drop(i)
                    reintentarBorrado = true
                    confirmarBorrado.launch(IntentSenderRequest.Builder(e.userAction.actionIntent.intentSender).build())
                    return
                }
                aviso("Android no dejó borrar «${c.tituloVisible}».")
            }
        }
        borradas(hechas)
    }

    /** Ya no están en el teléfono: salen de la fila (la biblioteca se entera sola por el índice de Android). */
    private fun borradas(canciones: List<Cancion>) {
        if (canciones.isEmpty()) return
        app?.s?.quitarUris(canciones.map { it.uri }.toSet())
        aviso(if (canciones.size == 1) "Se borró «${canciones[0].tituloVisible}»." else "Se borraron ${canciones.size} canciones.")
        Biblioteca.volverABuscar(this)
    }

    override fun volverABuscar() {
        if (!Biblioteca.tienePermiso(this)) pedirPermisoMusica()
        else {
            Biblioteca.volverABuscar(this)
            aviso("Buscando música…")
        }
    }

    override fun exportarLista(id: String) {
        listaAExportar = id
        try {
            exportar.launch((Listas.lista(id)?.nombre ?: "lista") + ".m3u8")
        } catch (e: Exception) {
            aviso("No se pudo abrir el selector de archivos.")
        }
    }

    override fun importarLista() {
        try {
            importar.launch(arrayOf("audio/x-mpegurl", "audio/mpegurl", "application/x-mpegurl", "application/vnd.apple.mpegurl", "text/plain", "*/*"))
        } catch (e: Exception) {
            aviso("No se pudo abrir el selector de archivos.")
        }
    }

    override fun crearAcceso(id: String) {
        val l = Listas.lista(id) ?: return
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(this)) {
            aviso("Tu pantalla de inicio no admite accesos directos.")
            return
        }
        val info = ShortcutInfoCompat.Builder(this, "lista-$id")
            .setShortLabel(l.nombre)
            .setIcon(IconCompat.createWithResource(this, R.mipmap.ic_launcher))
            .setIntent(Intent(this, MainActivity::class.java).setAction(ACCION_LISTA).putExtra("lista", id))
            .build()
        ShortcutManagerCompat.requestPinShortcut(this, info, null)
    }

    override fun abrirEcualizador() {
        val s = ServicioReproduccion.activo.value
        try {
            startActivity(
                Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL)
                    .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, s?.player?.audioSessionId ?: 0)
                    .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                    .putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            )
        } catch (e: Exception) {
            aviso("No se puede abrir el ecualizador del sistema")
        }
    }

    override fun buscarActualizacion() {
        lifecycleScope.launch {
            when (val r = Actualizador.buscar(this@MainActivity)) {
                is Actualizador.Resultado.Nueva -> {
                    actualizacion.texto = ""
                    actualizacion.disponible = r.disponible
                }
                Actualizador.Resultado.AlDia -> aviso("Tienes la última versión (${BuildConfig.VERSION_NAME}).")
                Actualizador.Resultado.SinRespuesta -> aviso("No se pudo conectar con el servidor.")
            }
        }
    }

    override fun actualizar() {
        val d = actualizacion.disponible ?: return
        if (actualizacion.ocupado) return
        actualizacion.ocupado = true
        actualizacion.progreso = 0f
        lifecycleScope.launch {
            try {
                val archivo = Actualizador.descargar(this@MainActivity, d) { recibido, total ->
                    if (total > 0) runOnUiThread {
                        actualizacion.progreso = recibido.toFloat() / total
                        actualizacion.texto = "Descargando la versión ${d.texto}…  " +
                            "${Formatter.formatShortFileSize(this@MainActivity, recibido)} de " +
                            Formatter.formatShortFileSize(this@MainActivity, total)
                    }
                }
                actualizacion.texto = "Se abrió el instalador. Si lo cancelaste, tocá «ACTUALIZAR» de nuevo."
                Actualizador.instalar(this@MainActivity, archivo)
            } catch (e: Exception) {
                actualizacion.texto = "No se pudo actualizar: ${e.message ?: "error de red"}."
            } finally {
                actualizacion.ocupado = false
                actualizacion.progreso = null
            }
        }
    }
}
