package com.nocheconfy.argeus.datos

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.nocheconfy.argeus.logica.DatosToma
import com.nocheconfy.argeus.logica.Guia
import com.nocheconfy.argeus.logica.Json
import com.nocheconfy.argeus.logica.Papelera
import com.nocheconfy.argeus.logica.Revelado
import com.nocheconfy.argeus.logica.Toma
import org.json.JSONObject
import java.io.File
import java.time.LocalDateTime

/**
 * Lo que Argeus guarda en el móvil (SQLite, sin librerías): las fotos de cada sesión con su revelado, las guías y
 * tus looks. Las fotos en sí son archivos en files/fotos (el original nunca se toca; revelar crea una copia en la
 * galería).
 */
class Base(contexto: Context) : SQLiteOpenHelper(contexto, Nombres.BASE, null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE tomas (
                id TEXT PRIMARY KEY, sesion TEXT NOT NULL, archivo TEXT NOT NULL, momento INTEGER NOT NULL,
                estado TEXT NOT NULL, descartada INTEGER, favorita INTEGER NOT NULL DEFAULT 0,
                revelado TEXT NOT NULL, datos TEXT NOT NULL, ancho INTEGER NOT NULL DEFAULT 0, alto INTEGER NOT NULL DEFAULT 0,
                exportada TEXT)""",
        )
        db.execSQL("CREATE INDEX tomas_sesion ON tomas(sesion)")
        db.execSQL("CREATE TABLE guias (id TEXT PRIMARY KEY, json TEXT NOT NULL, creada INTEGER NOT NULL, usada INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE looks (id TEXT PRIMARY KEY, json TEXT NOT NULL, orden INTEGER NOT NULL DEFAULT 0)")
    }

    override fun onUpgrade(db: SQLiteDatabase, antes: Int, ahora: Int) {
        // versión 1: nada que migrar todavía
    }

    // ------------------------------------------------------------------ tomas

    fun guardar(t: Toma, sesion: String) {
        writableDatabase.insertWithOnConflict("tomas", null, ContentValues().apply {
            put("id", t.id); put("sesion", sesion); put("archivo", t.archivo); put("momento", t.momento)
            put("estado", t.estado.name); put("descartada", t.descartadaEn); put("favorita", if (t.favorita) 1 else 0)
            put("revelado", Json.revelado(t.revelado).toString()); put("datos", datos(t.datos).toString())
            put("ancho", t.ancho); put("alto", t.alto)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /** Cambia lo que se puede cambiar de una toma (estado, favorita, revelado) sin tocar su sesión. */
    fun actualizar(t: Toma) {
        writableDatabase.update("tomas", ContentValues().apply {
            put("estado", t.estado.name); put("descartada", t.descartadaEn); put("favorita", if (t.favorita) 1 else 0)
            put("revelado", Json.revelado(t.revelado).toString())
        }, "id = ?", arrayOf(t.id))
    }

    /** Borra una toma de verdad (archivo incluido): vaciar la papelera. */
    fun borrar(t: Toma) {
        File(t.archivo).delete()
        t.datos.raw?.let { File(it).delete() }
        writableDatabase.delete("tomas", "id = ?", arrayOf(t.id))
    }

    /** La sesión de cada toma (para agrupar el carrete por ratos de fotos). */
    fun sesiones(): Map<String, String> = readableDatabase.rawQuery("SELECT id, sesion FROM tomas", null).use { c ->
        buildMap { while (c.moveToNext()) put(c.getString(0), c.getString(1)) }
    }

    fun marcarExportada(id: String, uri: String) {
        writableDatabase.update("tomas", ContentValues().apply { put("exportada", uri) }, "id = ?", arrayOf(id))
    }

    fun exportada(id: String): String? = readableDatabase.query("tomas", arrayOf("exportada"), "id = ?", arrayOf(id), null, null, null).use { c ->
        if (c.moveToFirst() && !c.isNull(0)) c.getString(0) else null
    }

    fun tomas(sesion: String? = null, estado: Toma.Estado? = null): List<Toma> {
        val donde = listOfNotNull(sesion?.let { "sesion = ?" }, estado?.let { "estado = ?" }).joinToString(" AND ").ifEmpty { null }
        val args = listOfNotNull(sesion, estado?.name).toTypedArray().ifEmpty { null }
        return readableDatabase.query("tomas", null, donde, args, null, null, "momento DESC").use { c ->
            buildList {
                while (c.moveToNext()) add(
                    Toma(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        archivo = c.getString(c.getColumnIndexOrThrow("archivo")),
                        momento = c.getLong(c.getColumnIndexOrThrow("momento")),
                        estado = Toma.Estado.valueOf(c.getString(c.getColumnIndexOrThrow("estado"))),
                        descartadaEn = c.getColumnIndexOrThrow("descartada").let { if (c.isNull(it)) null else c.getLong(it) },
                        favorita = c.getInt(c.getColumnIndexOrThrow("favorita")) == 1,
                        revelado = Json.revelado(JSONObject(c.getString(c.getColumnIndexOrThrow("revelado")))),
                        datos = datos(JSONObject(c.getString(c.getColumnIndexOrThrow("datos")))),
                        ancho = c.getInt(c.getColumnIndexOrThrow("ancho")),
                        alto = c.getInt(c.getColumnIndexOrThrow("alto")),
                    ),
                )
            }
        }
    }

    /** Borra de verdad las que llevan 30 días en la papelera (archivo incluido). Devuelve cuántas. */
    fun vaciarCaducadas(ahora: Long = System.currentTimeMillis()): Int {
        val viejas = Papelera.caducadas(tomas(estado = Toma.Estado.DESCARTADA), ahora)
        for (t in viejas) {
            File(t.archivo).delete()
            t.datos.raw?.let { File(it).delete() }
            writableDatabase.delete("tomas", "id = ?", arrayOf(t.id))
        }
        return viejas.size
    }

    // ------------------------------------------------------------------ guías y looks

    fun guardar(g: Guia) {
        writableDatabase.insertWithOnConflict("guias", null, ContentValues().apply {
            put("id", g.id); put("json", Json.guia(g).toString()); put("creada", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun usada(g: Guia) {
        writableDatabase.execSQL("UPDATE guias SET usada = ? WHERE id = ?", arrayOf<Any>(System.currentTimeMillis(), g.id))
    }

    fun guias(): List<Guia> = readableDatabase.rawQuery("SELECT json FROM guias ORDER BY MAX(usada, creada) DESC", null).use { c ->
        buildList { while (c.moveToNext()) add(Json.guia(JSONObject(c.getString(0)))) }
    }

    fun borrarGuia(id: String) {
        writableDatabase.delete("guias", "id = ?", arrayOf(id))
    }

    fun guardar(l: Json.LookPropio, orden: Int = 0) {
        writableDatabase.insertWithOnConflict("looks", null, ContentValues().apply {
            put("id", l.id); put("json", Json.look(l).toString()); put("orden", orden)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun looks(): List<Json.LookPropio> = readableDatabase.rawQuery("SELECT json FROM looks ORDER BY orden", null).use { c ->
        buildList { while (c.moveToNext()) add(Json.look(JSONObject(c.getString(0)))) }
    }

    companion object {
        fun datos(d: DatosToma): JSONObject = JSONObject().apply {
            d.focalEquivalente?.let { put("focal", it) }
            d.apertura?.let { put("apertura", it.toDouble()) }
            d.tiempo?.let { put("tiempo", it) }
            d.iso?.let { put("iso", it) }
            d.momento?.let { put("momento", it.toString()) }
            d.pelicula?.let { put("pelicula", it) }
            d.camara?.let { put("camara", it) }
            d.raw?.let { put("raw", it) }
            d.modo?.let { put("modo", it) }
            if (d.ultraHdr) put("ultraHdr", true)
            d.megapixeles?.let { put("mp", it.toDouble()) }
            d.inclinacion?.let { put("inclinacion", it.toDouble()) }
        }

        fun datos(o: JSONObject) = DatosToma(
            focalEquivalente = o.optInt("focal", 0).takeIf { it > 0 },
            apertura = o.optDouble("apertura", 0.0).toFloat().takeIf { it > 0f },
            tiempo = o.optDouble("tiempo", 0.0).takeIf { it > 0.0 },
            iso = o.optInt("iso", 0).takeIf { it > 0 },
            momento = o.optString("momento", "").ifEmpty { null }?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() },
            pelicula = o.optString("pelicula", "").ifEmpty { null },
            camara = o.optString("camara", "").ifEmpty { null },
            raw = o.optString("raw", "").ifEmpty { null },
            modo = o.optString("modo", "").ifEmpty { null },
            ultraHdr = o.optBoolean("ultraHdr", false),
            megapixeles = o.optDouble("mp", 0.0).toFloat().takeIf { it > 0f },
            inclinacion = if (o.has("inclinacion")) o.optDouble("inclinacion", 0.0).toFloat() else null,
        )
    }
}
