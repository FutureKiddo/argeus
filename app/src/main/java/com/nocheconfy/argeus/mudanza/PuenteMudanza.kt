package com.nocheconfy.argeus.mudanza

import android.content.ComponentName
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.Process
import android.util.Log
import java.io.File
import java.io.FileNotFoundException

/**
 * El puente de la mudanza. Solo va encendido en la última Iridia (com.nocheconfy.iridia, versión 0.4.1-puente,
 * compilada con -Ppuente=true). En Argeus está apagado en el manifiesto.
 *
 * Solo lo puede abrir una app firmada con la misma clave (permiso com.nocheconfy.argeus.permission.MIGRAR, de
 * nivel «signature») y, además, solo Argeus (com.nocheconfy.argeus).
 *
 *  - call("estado")  → cuántos archivos, bytes y fotos hay que llevar, si ya se mudó y su carpeta de datos («raiz»).
 *  - call("mudado")  → Iridia se retira: apaga lo que la despierta (las respuestas de Elysium, «Compartir →
 *                      Usar de guía»), se cierra si estaba abierta y, al volver a abrirla, solo enseña «Ya usas
 *                      Argeus». Así nadie escribe en sus datos mientras viajan.
 *  - openFile("todo.zip") → el paquete (PaqueteMudanza.escribir), por una tubería: no ocupa sitio.
 *  - call("volver")  → si la mudanza falla a medias, todo vuelve a como estaba.
 */
class PuenteMudanza : ContentProvider() {
    companion object {
        const val PAQUETE_NUEVO = "com.nocheconfy.argeus"
        const val PAQUETE_VIEJO = "com.nocheconfy.iridia"
        const val AUTORIDAD = "$PAQUETE_VIEJO.puente"
        const val MUDADO = "mudado"
        const val VERSION = 1
        private const val TAG = "PuenteMudanza"

        /** ¿Esta Iridia (el puente) ya se mudó a Argeus? Lo mira la app al arrancar. */
        fun mudado(context: Context): Boolean =
            context.getSharedPreferences(PaqueteMudanza.PREFS_PUENTE, Context.MODE_PRIVATE).getBoolean(MUDADO, false)

        /** Lo que despierta a la app sin abrirla. Las clases conservan el nombre de Argeus: es el mismo código. */
        val QUE_SE_APAGA = listOf(
            "com.nocheconfy.argeus.integracion.ReceptorFotosElysium",
            "com.nocheconfy.argeus.ui.UsarDeGuia",
        )

        /** Apaga (o vuelve a encender) lo de [QUE_SE_APAGA]. */
        fun apagar(context: Context, apagar: Boolean) {
            val pm = context.packageManager
            val estado = if (apagar) PackageManager.COMPONENT_ENABLED_STATE_DISABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            for (clase in QUE_SE_APAGA) {
                try {
                    pm.setComponentEnabledSetting(ComponentName(context.packageName, clase), estado, PackageManager.DONT_KILL_APP)
                } catch (e: Exception) {
                    Log.w(TAG, "No se pudo cambiar $clase", e) // si alguno no está, se sigue
                }
            }
        }
    }

    /** Para las pruebas: no cerrar el proceso de verdad al mudarse. */
    internal var cerrarAlMudarse = true

    override fun onCreate(): Boolean = true

    private fun raiz(): File = File(context!!.applicationInfo.dataDir)

    /** Solo Argeus (el permiso ya exige la misma firma; esto es por si acaso). */
    private fun comprobarQuienPide() {
        val quien = callingPackage
        if (quien != PAQUETE_NUEVO) throw SecurityException("La mudanza solo es para Argeus ($quien no)")
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        comprobarQuienPide()
        val ctx = context!!
        val prefs = ctx.getSharedPreferences(PaqueteMudanza.PREFS_PUENTE, Context.MODE_PRIVATE)
        return when (method) {
            "estado" -> {
                val archivos = PaqueteMudanza.queSeLleva(raiz())
                Bundle().apply {
                    putInt("archivos", archivos.size)
                    putLong("bytes", archivos.sumOf { it.second.length() })
                    putInt("fotos", archivos.count { PaqueteMudanza.esFoto(it.first) })
                    putBoolean(MUDADO, prefs.getBoolean(MUDADO, false))
                    putInt("version", VERSION)
                    // la base guarda rutas completas: Argeus las cambia por las suyas
                    putString("raiz", raiz().path)
                }
            }
            "mudado" -> {
                prefs.edit().putBoolean(MUDADO, true).putLong("cuando", System.currentTimeMillis()).commit()
                apagar(ctx, true)
                // Si la app estaba abierta (la cámara, la base de datos), se cierra del todo: Argeus espera un poco
                // antes de pedir el paquete, que vuelve a abrir solo este puente.
                if (cerrarAlMudarse) Handler(Looper.getMainLooper()).postDelayed({ Process.killProcess(Process.myPid()) }, 400)
                Bundle().apply { putBoolean("ok", true) }
            }
            "volver" -> {
                prefs.edit().putBoolean(MUDADO, false).commit()
                apagar(ctx, false)
                Bundle().apply { putBoolean("ok", true) }
            }
            else -> throw IllegalArgumentException("No sé hacer «$method»")
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        comprobarQuienPide()
        if (uri.lastPathSegment != "todo.zip" || mode != "r") throw FileNotFoundException(uri.toString())
        val (leer, escribir) = ParcelFileDescriptor.createReliablePipe()
        Thread({
            try {
                ParcelFileDescriptor.AutoCloseOutputStream(escribir).use { salida -> PaqueteMudanza.escribir(raiz(), salida) }
            } catch (e: Exception) {
                Log.e(TAG, "El paquete se cortó", e)
                try {
                    escribir.closeWithError(e.message ?: "error")
                } catch (_: Exception) {
                }
            }
        }, "mudanza-paquete").start()
        return leer
    }

    override fun getType(uri: Uri): String = "application/zip"
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, s: String?, a: Array<out String>?): Int = 0
}
