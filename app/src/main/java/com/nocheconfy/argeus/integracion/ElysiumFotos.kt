package com.nocheconfy.argeus.integracion

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.VisibleForTesting
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Las fotos de Argeus al PC, a través de Elysium Móvil (contrato «fotos» v1, contratos/fotos-elysium.md).
 *
 * Solo viaja lo que ya está en la galería (Imágenes/Argeus): Argeus le pasa a Elysium sus URI content://media y
 * Elysium las lee con su propio permiso de fotos y las sube cuando puede. Nada se copia ni se pasan permisos.
 * El envío solo, al guardar, va apagado de serie; en cada foto hay un botón «Mandar al PC».
 *
 * Todo esto solo aparece si Elysium Móvil está instalado y firmado con su clave de publicación ([instalada]): sin él,
 * Argeus no enseña nada de «al PC». Las pantallas lo vuelven a mirar al volver a primer plano (se puede instalar o
 * quitar con Argeus abierta).
 */
object ElysiumFotos {
    const val PAQUETE = "com.nocheconfy.elysium"
    const val FOTOS = "com.nocheconfy.elysium.FOTOS"
    const val ESTADO = "com.nocheconfy.elysium.FOTOS_ESTADO"
    /** La pantalla «Enlaza tu PC» de Elysium Móvil (desde la 3.4.0; si ya está enlazado, abre «Tu PC»). */
    const val ENLAZAR = "com.nocheconfy.elysium.ENLAZAR"
    /**
     * SHA-256 del certificado de publicación de Elysium Móvil (su clave propia; desde la 3.3.0 con rotación V3). Una
     * app que se llame igual con otra firma, o un Elysium de depuración, no cuenta.
     */
    const val FIRMA = "261d66a0f91c42ab4a65899618c1923639783600f53f5fe67ce504714a84a8e8"
    const val VERSION = 1
    const val MAXIMO_FOTOS = 50
    const val MAXIMO_JSON = 64 * 1024
    private const val URI_GALERIA = "content://media/external/images/media"
    /** Donde guarda Argeus (las de antes de la mudanza siguen en Pictures/Iridia/). */
    private const val CARPETA = "Pictures/Argeus/"
    private const val PREFS = "elysium_fotos"
    private val AJUSTES get() = com.nocheconfy.argeus.datos.Nombres.AJUSTES
    const val CLAVE_AUTO = "mandarElysiumAuto"
    private const val CLAVE_OFRECIDO = "mandarElysiumOfrecido"

    /** Cómo va cada foto, según Elysium (y el texto que enseña Argeus). */
    enum class Estado(val clave: String, val texto: String) {
        EN_COLA("en_cola", "Se mandará al PC"),
        SUBIENDO("subiendo", "Mandando al PC…"),
        EN_EL_PC("en_el_pc", "En el PC"),
        SIN_PC("sin_pc", "Enlaza Elysium con tu PC"),
        SIN_PERMISO("sin_permiso", "Elysium necesita permiso para tus fotos"),
        SIN_SITIO("sin_sitio", "Tu PC está lleno"),
        NO_ESTA("no_esta", ""),
        GRANDE("grande", "Demasiado grande para mandarla"),
        RECHAZADA("rechazada", "No se ha podido mandar");

        /** La pantalla de Elysium que lo arregla («enlazar» o «fotos»), si la hay. */
        val pantalla: String? get() = when (this) {
            SIN_PC -> "enlazar"
            SIN_PERMISO -> "fotos"
            else -> null
        }

        companion object {
            fun de(clave: String?): Estado? = entries.firstOrNull { it.clave == clave }
        }
    }

    /** Un archivo de la galería como lo da MediaStore. */
    data class Archivo(val idMedia: Long, val nombre: String, val tomada: Long, val tipo: String, val bytes: Long, val ancho: Int = 0, val alto: Int = 0, val carpeta: String = "")

    /** Lo que Argeus sabe de la toma (lo opcional del contrato); [momento] sirve si la galería no sabe cuándo se hizo. */
    data class Datos(val toma: String = "", val camara: String = "", val pelicula: String = "", val collage: Boolean = false, val momento: Long = 0)

    // ------------------------------------------------------------------ lo que viaja (sin Android: se prueba solo)

    /** La pareja de una foto: el DNG de un JPEG y el JPEG de un DNG (los collages no tienen). */
    fun nombrePareja(nombre: String, collage: Boolean = false): String? {
        if (collage) return null
        val n = nombre.lowercase()
        return when {
            n.endsWith(".jpg") -> nombre.dropLast(4) + ".dng"
            n.endsWith(".jpeg") -> nombre.dropLast(5) + ".dng"
            n.endsWith(".dng") -> nombre.dropLast(4) + ".jpg"
            else -> null
        }
    }

    /**
     * Las filas de «fotos»: la foto primero y su pareja después, con el nombre del archivo como id. Lo opcional que no
     * se sabe no viaja (nada de campos vacíos) y la ubicación nunca.
     */
    fun filas(archivos: List<Archivo>, d: Datos): JSONArray {
        val a = JSONArray()
        for (f in archivos.take(MAXIMO_FOTOS)) {
            val otra = archivos.firstOrNull { it.idMedia != f.idMedia }?.nombre
            val o = JSONObject()
                .put("id", f.nombre.take(64))
                .put("uri", "$URI_GALERIA/${f.idMedia}")
                .put("nombre", f.nombre)
                .put("tomada", if (f.tomada > 0) f.tomada else d.momento.takeIf { it > 0 } ?: System.currentTimeMillis())
                .put("tipo", f.tipo)
                .put("bytes", f.bytes)
            if (f.ancho > 0 && f.alto > 0) o.put("ancho", f.ancho).put("alto", f.alto)
            if (d.camara.isNotBlank()) o.put("camara", d.camara)
            if (d.pelicula.isNotBlank()) o.put("pelicula", d.pelicula)
            if (d.toma.isNotBlank()) o.put("toma", d.toma)
            if (!d.collage && otra != null) o.put("pareja", otra.take(64))
            if (d.collage) o.put("collage", true)
            a.put(o)
        }
        return a
    }

    /** Apunta en [guardados] (id → estado y cuándo) el estado de cada fila; la de la toma sigue a su foto (no al DNG). */
    fun apuntar(guardados: JSONObject, tomas: JSONObject, ids: List<String>, estado: Estado, cuando: Long, toma: String = "", principal: String? = ids.firstOrNull()) {
        for (id in ids) guardados.put(id, JSONObject().put("estado", estado.clave).put("cuando", cuando))
        if (toma.isNotBlank() && principal != null) {
            tomas.put(principal, toma)
            guardados.put("toma:$toma", JSONObject().put("estado", estado.clave).put("cuando", cuando))
        }
    }

    /** Junta lo que contesta Elysium (FOTOS_ESTADO) con lo que ya se sabía. Lo que no se entiende se salta. */
    fun recibir(guardados: JSONObject, tomas: JSONObject, estados: JSONArray): Int {
        var n = 0
        for (i in 0 until estados.length()) {
            val f = estados.optJSONObject(i) ?: continue
            val id = f.optString("id").takeIf { it.isNotBlank() } ?: continue
            val e = Estado.de(f.optString("estado")) ?: continue
            val o = JSONObject().put("estado", e.clave).put("cuando", f.optLong("cuando"))
            guardados.put(id, o)
            tomas.optString(id).takeIf { it.isNotBlank() }?.let { guardados.put("toma:$it", o) }
            n++
        }
        return n
    }

    /** El estado de una toma (por su foto) o de un archivo. */
    fun estadoEn(guardados: JSONObject, id: String): Estado? =
        Estado.de((guardados.optJSONObject("toma:$id") ?: guardados.optJSONObject(id))?.optString("estado"))

    // ------------------------------------------------------------------ Android

    /** La que se compara. Solo las pruebas la cambian, por la de su certificado de mentira. */
    @VisibleForTesting internal var firmaEsperada = FIRMA

    /** ¿Está Elysium Móvil, firmado con su clave? Barato: se puede mirar en cada onResume. */
    fun instalada(ctx: Context): Boolean = firmada(ctx.packageManager, firmaEsperada)

    /**
     * Lo mismo que PackageManager.hasSigningCertificate(…, CERT_INPUT_SHA256): vale el certificado con el que está
     * firmado o uno de su rotación (así sigue valiendo si Elysium rota otra vez de clave).
     */
    internal fun firmada(pm: PackageManager, firma: String): Boolean {
        val info = try {
            pm.getPackageInfo(PAQUETE, PackageManager.GET_SIGNING_CERTIFICATES)
        } catch (_: Exception) {
            return false
        }
        val s = info.signingInfo ?: return false
        val certificados = (if (s.hasMultipleSigners()) s.apkContentsSigners else s.signingCertificateHistory) ?: return false
        return certificados.any { huella(it.toByteArray()).equals(firma, ignoreCase = true) }
    }

    internal fun huella(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** ¿Elysium tiene un PC enlazado? Lo dice en cada FOTOS_ESTADO (pc.enlazado); null si aún no ha dicho nada. */
    fun enlazado(ctx: Context): Boolean? {
        val pc = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("pc", null) ?: return null
        val o = runCatching { JSONObject(pc) }.getOrNull() ?: return null
        return if (o.has("enlazado")) o.optBoolean("enlazado") else null
    }

    fun auto(ctx: Context): Boolean = ctx.getSharedPreferences(AJUSTES, Context.MODE_PRIVATE).getBoolean(CLAVE_AUTO, false)
    fun ponerAuto(ctx: Context, si: Boolean) { ctx.getSharedPreferences(AJUSTES, Context.MODE_PRIVATE).edit().putBoolean(CLAVE_AUTO, si).apply() }

    /** True una sola vez: al guardar la primera foto con Elysium instalado y el envío apagado (para ofrecerlo). */
    fun ofrecerUnaVez(ctx: Context): Boolean {
        val p = ctx.getSharedPreferences(AJUSTES, Context.MODE_PRIVATE)
        if (!instalada(ctx) || p.getBoolean(CLAVE_AUTO, false) || p.getBoolean(CLAVE_OFRECIDO, false)) return false
        p.edit().putBoolean(CLAVE_OFRECIDO, true).apply()
        return true
    }

    /** Le pasa a Elysium una foto guardada (y su DNG, si lo tiene). False si Elysium no está o la foto ya no está. */
    suspend fun mandar(ctx: Context, uri: Uri, motivo: String, d: Datos = Datos()): Boolean = withContext(Dispatchers.IO) {
        if (!instalada(ctx)) return@withContext false
        val archivos = runCatching { leer(ctx, uri, d.collage) }.getOrDefault(emptyList())
        if (archivos.isEmpty()) return@withContext false
        enviar(ctx, filas(archivos, d), motivo, d.toma)
    }

    /** El broadcast FOTOS, con el «quien» de la familia (Elysium mira quién manda por el creador del PendingIntent). */
    fun enviar(ctx: Context, filas: JSONArray, motivo: String, toma: String = ""): Boolean {
        val texto = filas.toString()
        if (filas.length() == 0 || texto.toByteArray().size > MAXIMO_JSON) return false
        val quien = PendingIntent.getBroadcast(ctx, 0, Intent("com.nocheconfy.elysium.QUIEN").setPackage(ctx.packageName), PendingIntent.FLAG_IMMUTABLE)
        val i = Intent(FOTOS).setPackage(PAQUETE)
            .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            .putExtra("version", VERSION)
            .putExtra("quien", quien)
            .putExtra("fotos", texto)
            .putExtra("motivo", motivo)
        val ids = (0 until filas.length()).map { filas.getJSONObject(it).getString("id") }
        guardar(ctx) { g, t -> apuntar(g, t, ids, Estado.EN_COLA, System.currentTimeMillis(), toma) }
        return runCatching { ctx.sendBroadcast(i); true }.getOrDefault(false)
    }

    fun estado(ctx: Context, id: String): Estado? = runCatching { estadoEn(leerGuardados(ctx).first, id) }.getOrNull()

    /** Avisa cada vez que cambia algún estado (contesta Elysium o se manda algo); devuelve cómo dejar de escuchar. */
    fun escuchar(ctx: Context, alCambiar: () -> Unit): () -> Unit {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val l = SharedPreferences.OnSharedPreferenceChangeListener { _, clave -> if (clave == "estados" || clave == "pc") alCambiar() }
        p.registerOnSharedPreferenceChangeListener(l)
        return { p.unregisterOnSharedPreferenceChangeListener(l) }
    }

    /**
     * Abre Elysium en la pantalla que arregla algo («enlazar» o «fotos»). Para enlazar, la acción ENLAZAR de la 3.4.0;
     * con un Elysium más viejo, su pantalla de inicio con el extra elysium.pantalla.
     */
    fun abrir(ctx: Context, pantalla: String): Boolean {
        if (!instalada(ctx)) return false
        val banderas = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        if (pantalla == "enlazar") {
            val enlazar = Intent(ENLAZAR).setPackage(PAQUETE).addFlags(banderas)
            if (enlazar.resolveActivity(ctx.packageManager) != null && runCatching { ctx.startActivity(enlazar); true }.getOrDefault(false)) return true
        }
        val i = ctx.packageManager.getLaunchIntentForPackage(PAQUETE) ?: return false
        i.putExtra("elysium.pantalla", pantalla).addFlags(banderas)
        return runCatching { ctx.startActivity(i); true }.getOrDefault(false)
    }

    internal fun recibirEn(ctx: Context, estados: JSONArray, pc: String?): Int {
        var n = 0
        guardar(ctx) { g, t -> n = recibir(g, t, estados) }
        pc?.let { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("pc", it).apply() }
        return n
    }

    private fun leerGuardados(ctx: Context): Pair<JSONObject, JSONObject> {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val g = runCatching { JSONObject(p.getString("estados", null) ?: "{}") }.getOrDefault(JSONObject())
        val t = runCatching { JSONObject(p.getString("id_toma", null) ?: "{}") }.getOrDefault(JSONObject())
        return g to t
    }

    @Synchronized
    private fun guardar(ctx: Context, cambio: (JSONObject, JSONObject) -> Unit) {
        val (g, t) = leerGuardados(ctx)
        cambio(g, t)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("estados", g.toString()).putString("id_toma", t.toString()).apply()
    }

    private val COLUMNAS = arrayOf(
        MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME, MediaStore.Images.Media.DATE_TAKEN,
        MediaStore.Images.Media.DATE_ADDED, MediaStore.Images.Media.MIME_TYPE, MediaStore.Images.Media.SIZE,
        MediaStore.Images.Media.WIDTH, MediaStore.Images.Media.HEIGHT, MediaStore.Images.Media.RELATIVE_PATH,
    )

    /** La foto y, si la hay, su pareja de su misma carpeta (Imágenes/Argeus, o Imágenes/Iridia si es de antes). */
    private fun leer(ctx: Context, uri: Uri, collage: Boolean): List<Archivo> {
        val cr = ctx.contentResolver
        val foto = cr.query(uri, COLUMNAS, null, null, null)?.use { c -> if (c.moveToFirst()) archivo(c) else null } ?: return emptyList()
        val pareja = nombrePareja(foto.nombre, collage)?.let { n ->
            cr.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, COLUMNAS,
                "${MediaStore.Images.Media.DISPLAY_NAME} = ? AND ${MediaStore.Images.Media.RELATIVE_PATH} = ?", arrayOf(n, foto.carpeta.ifEmpty { CARPETA }), null,
            )?.use { c -> if (c.moveToFirst()) archivo(c) else null }
        }
        return listOfNotNull(foto, pareja?.takeIf { it.idMedia != foto.idMedia })
    }

    private fun archivo(c: android.database.Cursor): Archivo? {
        val nombre = c.getString(c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)) ?: return null
        val tipo = c.getString(c.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)) ?: return null
        val iTomada = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
        val tomada = if (c.isNull(iTomada)) 0L else c.getLong(iTomada)
        return Archivo(
            idMedia = c.getLong(c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)),
            nombre = nombre,
            tomada = if (tomada > 0) tomada else c.getLong(c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)) * 1000L,
            tipo = tipo,
            bytes = c.getLong(c.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)),
            ancho = c.getInt(c.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)),
            alto = c.getInt(c.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)),
            carpeta = c.getString(c.getColumnIndexOrThrow(MediaStore.Images.Media.RELATIVE_PATH)).orEmpty(),
        )
    }
}

/** Lo que contesta Elysium (FOTOS_ESTADO): cómo va cada foto. Solo se cree si el «quien» lo creó Elysium. */
class ReceptorFotosElysium : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ElysiumFotos.ESTADO) return
        val quien = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra("quien", PendingIntent::class.java)
        else @Suppress("DEPRECATION") intent.getParcelableExtra("quien")
        if (quien?.creatorPackage != ElysiumFotos.PAQUETE) return
        val estados = runCatching { JSONArray(intent.getStringExtra("estados") ?: "[]") }.getOrNull() ?: return
        val n = ElysiumFotos.recibirEn(context, estados, intent.getStringExtra("pc"))
        Log.d("Argeus", "Estados de fotos de Elysium: $n")
    }
}
