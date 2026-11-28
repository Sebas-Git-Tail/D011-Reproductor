package com.sebastian.d011

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Archivos y carpetas elegidos con el selector de Android (no hace falta pedir permiso de almacenamiento). */
object Explorador {

    /** Que el permiso de leer siga valiendo después de reiniciar el celular (para recordar la lista). */
    fun conservarPermiso(contexto: Context, uri: Uri) {
        try {
            contexto.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) {
            // «Abrir con» desde otra app da un permiso que no se puede conservar: suena igual
        }
    }

    fun nombre(contexto: Context, uri: Uri): String {
        try {
            contexto.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.let { if (it.isNotBlank()) return it }
            }
        } catch (_: Exception) {
        }
        return Uri.decode(uri.lastPathSegment ?: uri.toString()).substringAfterLast('/')
    }

    /** Los archivos sueltos tal cual (con su nombre), en el orden en que vienen. */
    suspend fun temasDeArchivos(contexto: Context, uris: List<Uri>, conservar: Boolean): List<Tema> =
        withContext(Dispatchers.IO) {
            uris.map { uri ->
                if (conservar) conservarPermiso(contexto, uri)
                Tema(uri.toString(), nombre(contexto, uri))
            }
        }

    /**
     * Todos los audios de una carpeta y sus subcarpetas, como la versión de PC: primero los archivos
     * de cada carpeta y después sus subcarpetas, todo en orden natural.
     */
    suspend fun temasDeCarpeta(contexto: Context, arbol: Uri): List<Tema> = withContext(Dispatchers.IO) {
        conservarPermiso(contexto, arbol)
        val resultado = mutableListOf<Tema>()
        val columnas = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)

        fun recorrer(documento: String, profundidad: Int) {
            if (profundidad > 32) return
            val carpetas = mutableListOf<Pair<String, String>>()
            val archivos = mutableListOf<Tema>()
            val hijos = DocumentsContract.buildChildDocumentsUriUsingTree(arbol, documento)
            try {
                contexto.contentResolver.query(hijos, columnas, null, null, null)?.use { c ->
                    while (c.moveToNext()) {
                        val id = c.getString(0) ?: continue
                        val nombre = c.getString(1) ?: continue
                        if (c.getString(2) == Document.MIME_TYPE_DIR) carpetas += id to nombre
                        else if (Archivos.esAudio(nombre))
                            archivos += Tema(DocumentsContract.buildDocumentUriUsingTree(arbol, id).toString(), nombre)
                    }
                }
            } catch (_: Exception) {
                return
            }
            resultado += archivos.sortedWith { a, b -> Archivos.ordenNatural.compare(a.nombre, b.nombre) }
            for ((id, _) in carpetas.sortedWith { a, b -> Archivos.ordenNatural.compare(a.second, b.second) })
                recorrer(id, profundidad + 1)
        }

        recorrer(DocumentsContract.getTreeDocumentId(arbol), 0)
        resultado
    }

    /** ¿Se puede seguir leyendo? (el archivo puede haberse borrado o el permiso perdido) */
    fun sePuedeLeer(contexto: Context, uri: String): Boolean = try {
        val descriptor = contexto.contentResolver.openFileDescriptor(Uri.parse(uri), "r")
        descriptor?.close()
        descriptor != null
    } catch (e: Exception) {
        false
    }
}
