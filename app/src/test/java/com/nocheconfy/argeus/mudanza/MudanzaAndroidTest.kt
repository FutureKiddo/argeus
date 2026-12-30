package com.nocheconfy.argeus.mudanza

import android.app.Application
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.content.pm.ProviderInfo
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowContentProvider
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream

/**
 * La mudanza de Iridia a Argeus en Android: el puente (lo que da y a quién), lo que hace Argeus con lo que llega
 * (los nombres nuevos, la base comprobada, el aviso a Elysium) y que, si algo falla, no cambia nada.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MudanzaAndroidTest {
    @get:Rule val tmp = TemporaryFolder()

    /** La carpeta de datos de Iridia en un móvil (la que sale en sus rutas guardadas). */
    private val RAIZ_IRIDIA = "/data/user/0/com.nocheconfy.iridia"

    private val ctx: Application = ApplicationProvider.getApplicationContext()
    private val datos get() = File(ctx.applicationInfo.dataDir)

    private fun poner(raiz: File, ruta: String, contenido: String) =
        File(raiz, ruta).apply { parentFile!!.mkdirs(); writeText(contenido) }

    /** Iridia en el móvil: la 0.4.0 (sin puente) o la 0.4.1-puente. */
    private fun instalarIridia(puente: Boolean) {
        val pm = shadowOf(ctx.packageManager)
        val app = ApplicationInfo().apply { packageName = PuenteMudanza.PAQUETE_VIEJO }
        val prov = ProviderInfo().apply {
            authority = PuenteMudanza.AUTORIDAD
            packageName = PuenteMudanza.PAQUETE_VIEJO
            name = PuenteMudanza::class.java.name
            applicationInfo = app
            enabled = true
            exported = true
        }
        pm.installPackage(PackageInfo().apply {
            packageName = PuenteMudanza.PAQUETE_VIEJO
            applicationInfo = app
            longVersionCode = if (puente) 6 else 5
            if (puente) providers = arrayOf(prov)
        })
        if (puente && ctx.packageManager.resolveContentProvider(PuenteMudanza.AUTORIDAD, 0) == null) pm.addOrUpdateProvider(prov)
    }

    /** Los datos de una Iridia de verdad: dos fotos, una guía, la base con una toma y sus ajustes. */
    private fun datosDeIridia(): File {
        val r = tmp.newFolder("iridia")
        poner(r, "files/fotos/t1.jpg", "la foto de la toma 1")
        poner(r, "files/fotos/t1_mini.webp", "miniatura")
        poner(r, "files/guias/g1.png", "una guía")
        File(r, "databases").mkdirs()
        SQLiteDatabase.openOrCreateDatabase(File(r, "databases/iridia.db"), null).use { db ->
            // como Base.kt: rutas completas en tomas.archivo y en el JSON de cada guía
            db.execSQL("CREATE TABLE tomas(id TEXT PRIMARY KEY, archivo TEXT NOT NULL, pelicula TEXT, momento INTEGER NOT NULL)")
            db.execSQL("INSERT INTO tomas VALUES('t1', '$RAIZ_IRIDIA/files/fotos/t1.jpg', 'nacar', 5)")
            db.execSQL("CREATE TABLE guias(id TEXT PRIMARY KEY, json TEXT NOT NULL)")
            db.execSQL("INSERT INTO guias VALUES('g1', ?)", arrayOf(JSONObject().put("foto", "$RAIZ_IRIDIA/files/guias/g1.png").toString()))
        }
        poner(r, "databases/androidx.work.workdb", "lo de WorkManager")
        poner(r, "shared_prefs/iridia.xml", "<map><string name=\"pelicula\">nacar</string></map>")
        poner(r, "shared_prefs/iridia-ordenar.xml", "<map><string name=\"favorita\">Viajes</string></map>")
        poner(r, "shared_prefs/elysium_fotos.xml", "<map><boolean name=\"auto\" value=\"true\" /></map>")
        poner(r, "shared_prefs/argeus_puente.xml", "<map><boolean name=\"mudado\" value=\"true\" /></map>")
        return r
    }

    /** El puente de mentira: da el paquete de [origen] (o [bytes], si se le dan) y cuenta lo que le piden. */
    private class Puente(val origen: File, var bytes: ByteArray? = null) : MudanzaArgeus.Fuente {
        var mudados = 0
        var vueltas = 0
        var paquetes = 0
        var estado: () -> Bundle? = {
            Bundle().apply {
                putLong("bytes", PaqueteMudanza.queSeLleva(origen).sumOf { it.second.length() })
                putInt("version", 1)
                putString("raiz", "/data/user/0/com.nocheconfy.iridia")
            }
        }
        val total get() = PaqueteMudanza.queSeLleva(origen).sumOf { it.second.length() }
        override fun estado(): Bundle? = estado.invoke()
        override fun mudado() { mudados++ }
        override fun volver() { vueltas++ }
        override fun paquete(): InputStream {
            paquetes++
            return ByteArrayInputStream(bytes ?: ByteArrayOutputStream().also { PaqueteMudanza.escribir(origen, it) }.toByteArray())
        }
    }

    private fun avisos() = shadowOf(ctx).broadcastIntents.filter { it.action == MudanzaArgeus.MUDANZA_HECHA }

    private fun nadaHaCambiado() {
        assertFalse(File(datos, "files/fotos").exists())
        assertFalse(File(datos, "files/guias").exists())
        assertFalse(File(datos, "databases/argeus.db").exists())
        assertFalse(File(datos, "shared_prefs/argeus.xml").exists())
        assertFalse("no queda la carpeta de espera", File(datos, "mudanza_espera").exists())
        assertNull(MudanzaArgeus.hecha(ctx))
        assertTrue("sin aviso a Elysium", avisos().isEmpty())
    }

    // ------------------------------------------------------------------ cuándo hay mudanza

    @Test fun sinIridiaNoHayMudanza() {
        assertEquals(MudanzaArgeus.Vieja.NO, MudanzaArgeus.vieja(ctx))
        assertEquals(MudanzaArgeus.Fase.APP, MudanzaArgeus.fase(ctx))
    }

    @Test fun conLaIridiaDeAntesSePideActualizarla() {
        instalarIridia(puente = false)
        assertEquals(MudanzaArgeus.Vieja.SIN_PUENTE, MudanzaArgeus.vieja(ctx))
        assertEquals("la pantalla de la mudanza (que pide actualizar Iridia)", MudanzaArgeus.Fase.MUDAR, MudanzaArgeus.fase(ctx))
    }

    @Test fun conElPuenteSeMuda() {
        instalarIridia(puente = true)
        assertEquals(MudanzaArgeus.Vieja.PUENTE, MudanzaArgeus.vieja(ctx))
        assertEquals(MudanzaArgeus.Fase.MUDAR, MudanzaArgeus.fase(ctx))
    }

    @Test fun empezarSinTraerNadaNoVuelveAPreguntar() {
        instalarIridia(puente = true)
        MudanzaArgeus.descartar(ctx)
        assertEquals(MudanzaArgeus.Fase.APP, MudanzaArgeus.fase(ctx))
    }

    @Test fun quitarIridiaEsElDialogoDelSistema() {
        val i = MudanzaArgeus.quitarVieja()
        assertEquals(Intent.ACTION_DELETE, i.action)
        assertEquals(Uri.parse("package:com.nocheconfy.iridia"), i.data)
    }

    // ------------------------------------------------------------------ traer

    @Test fun traeTodoConLosNombresDeArgeus() {
        instalarIridia(puente = true)
        val origen = datosDeIridia()
        val puente = Puente(origen)
        val avances = mutableListOf<Pair<Long, Long>>()
        val r = MudanzaArgeus.traer(ctx, puente, esperaMs = 0) { b, t -> avances += b to t }

        assertTrue(r.toString(), r is MudanzaArgeus.Resultado.Bien)
        assertEquals(1, (r as MudanzaArgeus.Resultado.Bien).resumen.fotos)
        assertEquals("se retira el puente una vez y no se le pide volver", 1 to 0, puente.mudados to puente.vueltas)
        assertEquals(puente.total to puente.total, avances.last())

        assertEquals("la foto de la toma 1", File(datos, "files/fotos/t1.jpg").readText())
        assertEquals("miniatura", File(datos, "files/fotos/t1_mini.webp").readText())
        assertEquals("una guía", File(datos, "files/guias/g1.png").readText())
        assertFalse(File(datos, "databases/iridia.db").exists())
        SQLiteDatabase.openDatabase(File(datos, "databases/argeus.db").path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT pelicula, archivo, momento FROM tomas WHERE id = 't1'", null).use { c ->
                assertTrue(c.moveToFirst()); assertEquals("nacar", c.getString(0))
                assertEquals("la foto apunta a la carpeta de Argeus", File(datos, "files/fotos/t1.jpg").canonicalPath, File(c.getString(1)).canonicalPath)
                assertTrue(File(c.getString(1)).isFile)
                assertEquals(5, c.getInt(2))
            }
            db.rawQuery("SELECT json FROM guias WHERE id = 'g1'", null).use { c ->
                assertTrue(c.moveToFirst())
                val foto = JSONObject(c.getString(0)).getString("foto")
                assertEquals("la guía también", File(datos, "files/guias/g1.png").canonicalPath, File(foto).canonicalPath)
                assertTrue(File(foto).isFile)
            }
        }
        assertTrue(File(datos, "shared_prefs/argeus.xml").readText().contains("nacar"))
        assertTrue(File(datos, "shared_prefs/argeus-ordenar.xml").readText().contains("Viajes"))
        assertTrue(File(datos, "shared_prefs/elysium_fotos.xml").readText().contains("auto"))
        assertFalse(File(datos, "shared_prefs/iridia.xml").exists())
        assertFalse("los ajustes del puente no viajan", File(datos, "shared_prefs/argeus_puente.xml").exists())
        assertFalse("lo de WorkManager no viaja", File(datos, "databases/androidx.work.workdb").exists())
        assertFalse(File(datos, "mudanza_espera").exists())

        assertEquals(MudanzaArgeus.Hecha(fotos = 1, bytes = puente.total), MudanzaArgeus.hecha(ctx))
        assertTrue(MudanzaArgeus.tieneDatos(ctx))
    }

    @Test fun avisaAElysiumConLosDosPaquetes() {
        instalarIridia(puente = true)
        MudanzaArgeus.traer(ctx, Puente(datosDeIridia()), esperaMs = 0)
        val i = avisos().single()
        assertEquals("com.nocheconfy.elysium.MUDANZA_HECHA", i.action)
        assertEquals("com.nocheconfy.elysium", i.`package`)
        assertTrue(i.flags and Intent.FLAG_INCLUDE_STOPPED_PACKAGES != 0)
        assertEquals("com.nocheconfy.iridia", i.getStringExtra("de"))
        assertEquals("com.nocheconfy.argeus", i.getStringExtra("a"))
        assertEquals(1, i.getIntExtra("version", 0))
        @Suppress("DEPRECATION") val quien = i.getParcelableExtra<PendingIntent>("quien")
        assertEquals("Elysium sabe quién avisa por el creador", ctx.packageName, quien?.creatorPackage)
    }

    @Test fun despuesSeOfreceQuitarIridia() {
        instalarIridia(puente = true)
        MudanzaArgeus.traer(ctx, Puente(datosDeIridia()), esperaMs = 0)
        assertEquals(MudanzaArgeus.Fase.OFRECER, MudanzaArgeus.fase(ctx))
        MudanzaArgeus.dejarDeOfrecer(ctx)
        assertEquals(MudanzaArgeus.Fase.APP, MudanzaArgeus.fase(ctx))
    }

    @Test fun siIridiaYaNoEstaNoSeOfreceNada() {
        instalarIridia(puente = true)
        MudanzaArgeus.traer(ctx, Puente(datosDeIridia()), esperaMs = 0)
        shadowOf(ctx.packageManager).deletePackage(PuenteMudanza.PAQUETE_VIEJO)
        assertEquals(MudanzaArgeus.Fase.APP, MudanzaArgeus.fase(ctx))
    }

    @Test fun conElysiumNoSeOfreceQuitarla() {
        instalarIridia(puente = true)
        val r = MudanzaArgeus.traer(ctx, Puente(datosDeIridia()), esperaMs = 0, ofrecer = false)
        assertTrue(r is MudanzaArgeus.Resultado.Bien)
        assertEquals(1, avisos().size)
        assertEquals("Elysium quita Iridia por su cuenta", MudanzaArgeus.Fase.APP, MudanzaArgeus.fase(ctx))
    }

    @Test fun unaSegundaVezNoRepiteNada() {
        instalarIridia(puente = true)
        val primero = Puente(datosDeIridia())
        MudanzaArgeus.traer(ctx, primero, esperaMs = 0)
        val segundo = Puente(primero.origen).apply { estado = { error("no se le tiene que preguntar") } }
        val r = MudanzaArgeus.traer(ctx, segundo, esperaMs = 0)
        assertTrue(r is MudanzaArgeus.Resultado.Bien)
        assertEquals(0 to 0, segundo.mudados to segundo.paquetes)
        assertEquals(1, avisos().size)
    }

    // ------------------------------------------------------------------ cuando falla, nada cambia

    @Test fun unPaqueteCortadoNoCambiaNadaYElPuenteVuelve() {
        instalarIridia(puente = true)
        val origen = datosDeIridia()
        val entero = ByteArrayOutputStream().also { PaqueteMudanza.escribir(origen, it) }.toByteArray()
        val puente = Puente(origen, bytes = entero.copyOf(entero.size / 2))
        val r = MudanzaArgeus.traer(ctx, puente, esperaMs = 0)

        assertTrue(r.toString(), r is MudanzaArgeus.Resultado.Mal)
        assertTrue((r as MudanzaArgeus.Resultado.Mal).motivo, r.motivo.contains("No se ha cambiado nada"))
        assertEquals("se retiró y se le pidió volver", 1 to 1, puente.mudados to puente.vueltas)
        nadaHaCambiado()
        assertEquals("se puede volver a probar", MudanzaArgeus.Fase.MUDAR, MudanzaArgeus.fase(ctx))
    }

    @Test fun unaBaseDanadaNoSeUsa() {
        instalarIridia(puente = true)
        val origen = datosDeIridia()
        poner(origen, "databases/iridia.db", "esto no es una base de datos ".repeat(200))
        val puente = Puente(origen)
        val r = MudanzaArgeus.traer(ctx, puente, esperaMs = 0)

        assertTrue(r.toString(), r is MudanzaArgeus.Resultado.Mal)
        assertTrue((r as MudanzaArgeus.Resultado.Mal).motivo, r.motivo.contains("la base de datos llegó dañada"))
        assertEquals(1, puente.vueltas)
        nadaHaCambiado()
    }

    @Test fun siIridiaNoContestaNoSeTocaNada() {
        instalarIridia(puente = true)
        val puente = Puente(datosDeIridia()).apply { estado = { null } }
        val r = MudanzaArgeus.traer(ctx, puente, esperaMs = 0)
        assertEquals(MudanzaArgeus.Resultado.Mal("Iridia no contesta. Vuelve a probar."), r)
        assertEquals("ni se retira ni vuelve", 0 to 0, puente.mudados to puente.vueltas)
        nadaHaCambiado()
    }

    @Test fun conOtraFirmaLoDice() {
        instalarIridia(puente = true)
        val puente = Puente(datosDeIridia()).apply { estado = { throw SecurityException("Permission Denial") } }
        val r = MudanzaArgeus.traer(ctx, puente, esperaMs = 0)
        assertTrue(r.toString(), (r as MudanzaArgeus.Resultado.Mal).motivo.contains("firmada con otra clave"))
        assertEquals(0 to 0, puente.mudados to puente.vueltas)
        nadaHaCambiado()
    }

    // ------------------------------------------------------------------ el puente

    private fun puente(quien: String? = PuenteMudanza.PAQUETE_NUEVO): PuenteMudanza {
        val p = Robolectric.setupContentProvider(PuenteMudanza::class.java, PuenteMudanza.AUTORIDAD)
        p.cerrarAlMudarse = false
        Shadow.extract<ShadowContentProvider>(p).setCallingPackage(quien)
        return p
    }

    private fun estadoDe(componente: String) = ctx.packageManager.getComponentEnabledSetting(ComponentName(ctx.packageName, componente))

    @Test fun elPuenteDiceCuantoHay() {
        poner(datos, "files/fotos/t1.jpg", "123")
        poner(datos, "files/guias/g1.png", "45")
        poner(datos, "databases/androidx.work.workdb", "no cuenta")
        val e = puente().call("estado", null, null)
        val lista = PaqueteMudanza.queSeLleva(datos)
        assertTrue(lista.map { it.first }.containsAll(listOf("files/fotos/t1.jpg", "files/guias/g1.png")))
        assertEquals(lista.size, e.getInt("archivos"))
        assertEquals(lista.sumOf { it.second.length() }, e.getLong("bytes"))
        assertEquals(1, e.getInt("fotos"))
        assertFalse(e.getBoolean("mudado"))
        assertEquals(1, e.getInt("version"))
        assertEquals("su carpeta, para cambiar las rutas guardadas", datos.path, e.getString("raiz"))
    }

    @Test fun alMudarseSeApagaYAlVolverSeEnciende() {
        val p = puente()
        assertTrue(p.call("mudado", null, null).getBoolean("ok"))
        assertTrue(PuenteMudanza.mudado(ctx))
        assertTrue(p.call("estado", null, null).getBoolean("mudado"))
        for (c in PuenteMudanza.QUE_SE_APAGA) assertEquals(c, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, estadoDe(c))

        assertTrue(p.call("volver", null, null).getBoolean("ok"))
        assertFalse(PuenteMudanza.mudado(ctx))
        for (c in PuenteMudanza.QUE_SE_APAGA) assertEquals(c, PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, estadoDe(c))
    }

    @Test fun loQueSeApagaExiste() {
        // el receptor de Elysium y el «Usar de guía» del menú Compartir, con sus nombres de verdad
        assertNotNull(ctx.packageManager.getReceiverInfo(ComponentName(ctx.packageName, PuenteMudanza.QUE_SE_APAGA[0]), 0))
        assertNotNull(ctx.packageManager.getActivityInfo(ComponentName(ctx.packageName, PuenteMudanza.QUE_SE_APAGA[1]), 0))
    }

    @Test fun elPuenteSoloEsParaArgeus() {
        for (quien in listOf("com.otra.app", "com.nocheconfy.elysium", null)) {
            val p = puente(quien)
            assertThrows(SecurityException::class.java) { p.call("estado", null, null) }
            assertThrows(SecurityException::class.java) { p.call("mudado", null, null) }
            assertThrows(SecurityException::class.java) { p.openFile(Uri.parse("content://${PuenteMudanza.AUTORIDAD}/todo.zip"), "r") }
        }
        assertFalse(PuenteMudanza.mudado(ctx))
    }

    @Test fun elPuenteSoloDaElPaqueteYSoloParaLeer() {
        val p = puente()
        assertThrows(FileNotFoundException::class.java) { p.openFile(Uri.parse("content://${PuenteMudanza.AUTORIDAD}/otro.zip"), "r") }
        assertThrows(FileNotFoundException::class.java) { p.openFile(Uri.parse("content://${PuenteMudanza.AUTORIDAD}/todo.zip"), "w") }
        assertThrows(IllegalArgumentException::class.java) { p.call("borrar", null, null) }
    }

    // ------------------------------------------------------------------ el manifiesto

    @Test fun enArgeusElPuenteVaApagadoYConPermisoDeFirma() {
        val info = ctx.packageManager.getProviderInfo(
            ComponentName(ctx, PuenteMudanza::class.java),
            PackageManager.MATCH_DISABLED_COMPONENTS,
        )
        assertEquals("${ctx.packageName}.puente", info.authority)
        assertFalse("solo se enciende en el puente (-Ppuente=true)", info.enabled)
        assertTrue(info.exported)
        assertEquals("com.nocheconfy.argeus.permission.MIGRAR", info.readPermission)
        val permiso = ctx.packageManager.getPermissionInfo("com.nocheconfy.argeus.permission.MIGRAR", 0)
        assertEquals(PermissionInfo.PROTECTION_SIGNATURE, permiso.protectionLevel and PermissionInfo.PROTECTION_MASK_BASE)
    }

    @Test fun compartirVaPorElAliasQueSePuedeApagar() {
        val i = Intent(Intent.ACTION_SEND).setType("image/jpeg").setPackage(ctx.packageName)
        val quienes = ctx.packageManager.queryIntentActivities(i, 0).map { it.activityInfo.name }
        assertEquals(listOf("com.nocheconfy.argeus.ui.UsarDeGuia"), quienes)
    }
}
