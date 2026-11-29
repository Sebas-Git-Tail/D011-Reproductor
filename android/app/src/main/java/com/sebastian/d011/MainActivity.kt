package com.sebastian.d011

import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity(), Acciones {

    private lateinit var ajustes: Ajustes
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

    private var pedidas = 0
    private val pedirPermiso = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) Biblioteca.iniciar(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        ajustes = Ajustes(this)
        setContent { Aplicacion(ajustes, actualizacion, this) }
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

    override fun volverABuscar() {
        if (!Biblioteca.tienePermiso(this)) pedirPermisoMusica()
        else {
            Biblioteca.volverABuscar(this)
            aviso("Buscando música…")
        }
    }

    override fun buscarActualizacion() {
        lifecycleScope.launch {
            when (val r = Actualizador.buscar(this@MainActivity)) {
                is Actualizador.Resultado.Nueva -> {
                    actualizacion.texto = ""
                    actualizacion.disponible = r.disponible
                }
                Actualizador.Resultado.AlDia -> aviso("Tenés la última versión (${BuildConfig.VERSION_NAME}).")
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
