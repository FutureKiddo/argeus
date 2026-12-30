package com.nocheconfy.argeus.mudanza

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.util.Log
import com.nocheconfy.argeus.BuildConfig
import java.io.File
import java.io.IOException
import java.io.InputStream

/**
 * La mudanza vista desde Argeus (com.nocheconfy.argeus). Mira si está Iridia (com.nocheconfy.iridia), se trae sus
 * datos con el puente (PuenteMudanza.kt, en la última Iridia), los comprueba y avisa a Elysium (MUDANZA_HECHA). Luego
 * la app se reinicia para leerlo todo de cero.
 *
 * En el puente (BuildConfig.PUENTE) no se busca a nadie: allí solo cuenta si ya se mudó ([PuenteMudanza.mudado]).
 */
object MudanzaArgeus {
    const val PREFS = PaqueteMudanza.PREFS_MUDANZA
    private const val TAG = "MudanzaArgeus"
    private const val HECHA = "hecha"
    private const val DESCARTADA = "descartada"
    private const val OFRECER = "ofrecerQuitar"
    private const val ESPERA = "mudanza_espera"

    const val ELYSIUM = "com.nocheconfy.elysium"
    const val MUDANZA_HECHA = "com.nocheconfy.elysium.MUDANZA_HECHA"

    /** El extra con el que Elysium abre Argeus durante el cambio: al acabar, vuelve a Elysium sola. */
    const val EXTRA_ELYSIUM = "elysium.mudanza"

    /** Cómo está Iridia en este móvil: no está, está sin el puente (la 0.4.0 o antes) o es el puente. */
    enum class Vieja { NO, SIN_PUENTE, PUENTE }

    /** Lo que enseña Argeus al abrirse: la app, la mudanza o la oferta de quitar Iridia (después de mudarse). */
    enum class Fase { APP, MUDAR, OFRECER }

    /** Lo que se sabe de la última mudanza. */
    data class Hecha(val fotos: Int, val bytes: Long)

    /** Cómo salió la mudanza: con lo que se trajo, o por qué no se pudo (y entonces no ha cambiado nada). */
    sealed interface Resultado {
        data class Bien(val resumen: PaqueteMudanza.Resumen) : Resultado
        data class Mal(val motivo: String) : Resultado
    }

    /** Lo que habla con el puente. De verdad es un ContentProvider de la otra app; en las pruebas, uno de mentira. */
    interface Fuente {
        fun estado(): Bundle?
        fun mudado()
        fun volver()
        fun paquete(): InputStream
    }

    private class FuenteReal(ctx: Context) : Fuente {
        private val cr = ctx.contentResolver
        private val puente = Uri.parse("content://${PuenteMudanza.AUTORIDAD}")
        override fun estado(): Bundle? = cr.call(puente, "estado", null, null)
        override fun mudado() { cr.call(puente, "mudado", null, null) }
        override fun volver() { cr.call(puente, "volver", null, null) }
        override fun paquete(): InputStream =
            cr.openInputStream(Uri.withAppendedPath(puente, "todo.zip")) ?: throw IOException("sin paquete")
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun raiz(ctx: Context) = File(ctx.applicationInfo.dataDir)

    fun vieja(ctx: Context): Vieja {
        val pm = ctx.packageManager
        val instalada = try {
            pm.getPackageInfo(PuenteMudanza.PAQUETE_VIEJO, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
        return when {
            !instalada -> Vieja.NO
            pm.resolveContentProvider(PuenteMudanza.AUTORIDAD, 0) == null -> Vieja.SIN_PUENTE
            else -> Vieja.PUENTE
        }
    }

    fun fase(ctx: Context): Fase {
        if (BuildConfig.PUENTE) return Fase.APP
        val p = prefs(ctx)
        val v = vieja(ctx)
        return when {
            p.getBoolean(HECHA, false) -> if (p.getBoolean(OFRECER, false) && v != Vieja.NO) Fase.OFRECER else Fase.APP
            p.getBoolean(DESCARTADA, false) || v == Vieja.NO -> Fase.APP
            else -> Fase.MUDAR
        }
    }

    /** ¿Tiene Argeus ya fotos o guías suyas? Entonces se pregunta antes de sustituirlas. */
    fun tieneDatos(ctx: Context): Boolean = PaqueteMudanza.tieneDatos(raiz(ctx))

    fun hecha(ctx: Context): Hecha? {
        val p = prefs(ctx)
        return if (p.getBoolean(HECHA, false)) Hecha(p.getInt("fotos", 0), p.getLong("bytes", 0)) else null
    }

    /** «Empezar sin traer nada»: Argeus no vuelve a preguntar. */
    fun descartar(ctx: Context) { prefs(ctx).edit().putBoolean(DESCARTADA, true).apply() }

    /** Ya no se ofrece quitar Iridia (se ha quitado, lo hace Elysium o se ha dicho que no). */
    fun dejarDeOfrecer(ctx: Context) { prefs(ctx).edit().putBoolean(OFRECER, false).apply() }

    /** Para quitar Iridia: el sistema pide confirmarlo. */
    fun quitarVieja(): Intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:${PuenteMudanza.PAQUETE_VIEJO}"))

    /**
     * 1) Pregunta al puente cuánto hay. 2) Le dice que se retire («mudado»): se apaga y se cierra. 3) Pide el paquete
     * y lo deja en una carpeta de espera, comprobado (el zip, el resumen y la base de datos). 4) Lo pone en su sitio.
     * 5) Avisa a Elysium. Si algo falla antes del paso 4, el puente vuelve a como estaba («volver») y aquí no cambia
     * nada. [ofrecer] es falso cuando la mudanza la lleva Elysium, que ya quita Iridia por su cuenta.
     *
     * Va de una en una: si la pantalla se vuelve a crear a medias (al girar el móvil), la segunda espera a la primera y,
     * si esa ya acabó bien, no se repite nada.
     */
    @Synchronized
    fun traer(
        ctx: Context,
        fuente: Fuente = FuenteReal(ctx),
        esperaMs: Long = 1500,
        ofrecer: Boolean = true,
        alAvanzar: (Long, Long) -> Unit = { _, _ -> },
    ): Resultado {
        val raiz = raiz(ctx)
        val espera = File(raiz, ESPERA)
        var retirada = false
        hecha(ctx)?.let { return Resultado.Bien(PaqueteMudanza.Resumen(0, it.bytes, it.fotos)) }
        return try {
            val info = fuente.estado() ?: return Resultado.Mal("Iridia no contesta. Vuelve a probar.")
            val total = info.getLong("bytes")
            val libre = raiz.usableSpace
            if (libre in 1 until total + 50L * 1024 * 1024) {
                return Resultado.Mal("No hay sitio en el móvil: hacen falta ${total / 1_048_576 + 50} MB libres.")
            }
            fuente.mudado()
            retirada = true
            if (esperaMs > 0) Thread.sleep(esperaMs) // a que Iridia se cierre del todo
            var ultimo = -1L // un aviso cada medio mega, como mucho
            val r = fuente.paquete().use {
                PaqueteMudanza.leer(it, espera) { leidos ->
                    if (ultimo < 0 || leidos - ultimo >= 512 * 1024 || leidos >= total) {
                        ultimo = leidos
                        alAvanzar(leidos, total)
                    }
                }
            }
            comprobarBase(espera)
            // las rutas guardadas (las fotos de cada toma, la de cada guía) pasan a la carpeta de Argeus
            val pares = PaqueteMudanza.paresDeRutas(PaqueteMudanza.raicesViejas(info.getString("raiz")), raiz.invariantSeparatorsPath)
            cambiarRutasEnBase(File(espera, "databases/iridia.db"), pares)
            PaqueteMudanza.cambiarRutasEnAjustes(espera, pares)
            PaqueteMudanza.colocar(espera, raiz)
            prefs(ctx).edit()
                .putBoolean(HECHA, true)
                .putBoolean(OFRECER, ofrecer)
                .putInt("fotos", r.fotos)
                .putLong("bytes", r.bytes)
                .putLong("cuando", System.currentTimeMillis())
                .commit()
            avisarAElysium(ctx)
            Resultado.Bien(r)
        } catch (e: Exception) {
            Log.e(TAG, "La mudanza no salió", e)
            espera.deleteRecursively()
            if (retirada) {
                try {
                    fuente.volver()
                } catch (e2: Exception) {
                    Log.e(TAG, "El puente no pudo volver", e2)
                }
            }
            Resultado.Mal(
                when (e) {
                    is SecurityException -> "La Iridia de este móvil no deja pasar los datos (¿está firmada con otra clave?)."
                    is PaqueteMudanza.PaqueteRoto -> "Los datos llegaron incompletos (${e.message}). No se ha cambiado nada: vuelve a probar."
                    else -> "No se han podido traer los datos (${e.message ?: e.javaClass.simpleName}). No se ha cambiado nada."
                },
            )
        }
    }

    /** La base de datos que llega tiene que abrirse y estar sana; si no, no se usa nada. */
    internal fun comprobarBase(espera: File) {
        val base = File(espera, "databases/iridia.db")
        if (!base.isFile) return
        val sana = try {
            SQLiteDatabase.openDatabase(base.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
                db.rawQuery("PRAGMA quick_check", null).use { c -> c.moveToFirst() && c.getString(0) == "ok" }
            }
        } catch (e: Exception) {
            Log.e(TAG, "La base de datos no se abre", e)
            false
        }
        if (!sana) throw PaqueteMudanza.PaqueteRoto("la base de datos llegó dañada")
    }

    /** Cambia [pares] en todas las columnas de texto de la base que llega (sin tocar la de Argeus). */
    internal fun cambiarRutasEnBase(base: File, pares: List<Pair<String, String>>) {
        if (!base.isFile || pares.isEmpty()) return
        SQLiteDatabase.openDatabase(base.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            val tablas = db.rawQuery(
                "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' AND name != 'android_metadata'", null,
            ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
            db.beginTransaction()
            try {
                for (t in tablas) {
                    val columnas = db.rawQuery("PRAGMA table_info(\"$t\")", null).use { c ->
                        buildList {
                            while (c.moveToNext()) {
                                val tipo = c.getString(2).orEmpty().uppercase()
                                if (tipo.isEmpty() || "TEXT" in tipo || "CHAR" in tipo || "CLOB" in tipo) add(c.getString(1))
                            }
                        }
                    }
                    for (col in columnas) for ((antes, ahora) in pares) {
                        db.execSQL("UPDATE \"$t\" SET \"$col\" = replace(\"$col\", ?, ?) WHERE instr(\"$col\", ?) > 0", arrayOf(antes, ahora, antes))
                    }
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    /** MUDANZA_HECHA a Elysium Móvil, con el «quien» de la familia (el mismo PendingIntent que en las fotos). */
    fun avisarAElysium(ctx: Context) {
        val quien = PendingIntent.getBroadcast(ctx, 0, Intent("com.nocheconfy.elysium.QUIEN").setPackage(ctx.packageName), PendingIntent.FLAG_IMMUTABLE)
        val i = Intent(MUDANZA_HECHA).setPackage(ELYSIUM)
            .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            .putExtra("version", 1)
            .putExtra("de", PuenteMudanza.PAQUETE_VIEJO)
            .putExtra("a", PuenteMudanza.PAQUETE_NUEVO)
            .putExtra("quien", quien)
        try {
            ctx.sendBroadcast(i)
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo avisar a Elysium", e)
        }
    }

    /** Reinicia la app (otro proceso la vuelve a abrir): así nada se queda en memoria con lo de antes. */
    fun reiniciar(activity: Activity) {
        val i = Intent(activity, ReinicioActivity::class.java)
            .putExtra(ReinicioActivity.PID, Process.myPid())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        activity.startActivity(i)
        activity.finishAffinity()
        Runtime.getRuntime().exit(0)
    }

    /** Vuelve a Elysium, que sigue con el cambio: se cierra del todo (la próxima vez se abre ya con todo). */
    fun volverAElysium(activity: Activity) {
        activity.finishAffinity()
        Process.killProcess(Process.myPid())
    }
}

/** Va en su propio proceso (":reinicio"): cierra el de la app y la vuelve a abrir. */
class ReinicioActivity : Activity() {
    companion object {
        const val PID = "pid"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pid = intent.getIntExtra(PID, -1)
        if (pid > 0) Process.killProcess(pid)
        startActivity(
            Intent().setClassName(packageName, "com.nocheconfy.argeus.ui.MainActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        finish()
        Runtime.getRuntime().exit(0)
    }
}
