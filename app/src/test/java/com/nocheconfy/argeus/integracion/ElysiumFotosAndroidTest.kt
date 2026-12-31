package com.nocheconfy.argeus.integracion

import android.app.Application
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.Signature
import android.content.pm.SigningInfo
import androidx.test.core.app.ApplicationProvider
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowSigningInfo

/** Certificados de mentira. En las pruebas, el «bueno» hace de clave de publicación de Elysium Móvil. */
val CERT_BUENO = "certificado de publicación de Elysium (de mentira)".toByteArray()
val CERT_DEPURACION = "certificado de depuración (de mentira)".toByteArray()
val CERT_FUTURO = "la clave a la que rote Elysium algún día (de mentira)".toByteArray()

/**
 * Pone un Elysium de mentira en el móvil de la prueba: firmado con [firmas] (y su [historia] de rotación, si la hay),
 * con su pantalla de inicio para poder abrirlo y, si [conEnlazar], la acción ENLAZAR de la 3.4.0.
 */
fun instalarElysium(firmas: List<ByteArray> = listOf(CERT_BUENO), historia: List<ByteArray>? = null, conEnlazar: Boolean = false) {
    ElysiumFotos.firmaEsperada = ElysiumFotos.huella(CERT_BUENO)
    val app = ApplicationProvider.getApplicationContext<Application>()
    val pm = shadowOf(app.packageManager)
    val firma = Shadow.newInstanceOf(SigningInfo::class.java)
    Shadow.extract<ShadowSigningInfo>(firma).apply {
        setSignatures(firmas.map { Signature(it) }.toTypedArray())
        if (historia != null) setPastSigningCertificates(historia.map { Signature(it) }.toTypedArray())
    }
    pm.installPackage(PackageInfo().apply {
        packageName = ElysiumFotos.PAQUETE
        applicationInfo = ApplicationInfo().apply { packageName = ElysiumFotos.PAQUETE }
        signingInfo = firma
    })
    val inicio = ComponentName(ElysiumFotos.PAQUETE, "${ElysiumFotos.PAQUETE}.Principal")
    pm.addActivityIfNotPresent(inicio)
    pm.addIntentFilterForActivity(inicio, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
    if (conEnlazar) {
        val enlazar = ComponentName(ElysiumFotos.PAQUETE, "${ElysiumFotos.PAQUETE}.Enlazar")
        pm.addActivityIfNotPresent(enlazar)
        pm.addIntentFilterForActivity(enlazar, IntentFilter(ElysiumFotos.ENLAZAR).apply { addCategory(Intent.CATEGORY_DEFAULT) })
    }
}

/** Lo que dice Elysium de su PC en FOTOS_ESTADO, sin ninguna foto. */
fun elysiumDiceEnlazado(ctx: Context, enlazado: Boolean) =
    ReceptorFotosElysium().onReceive(ctx, respuestaDeElysium(ctx, JSONArray(), pc = JSONObject().put("enlazado", enlazado).put("nombre", "PC de casa").toString()))

/** Lo que mandaría Elysium por FOTOS_ESTADO (con el «quien» creado por [creador]). */
fun respuestaDeElysium(ctx: Context, estados: JSONArray, creador: String? = ElysiumFotos.PAQUETE, pc: String? = null): Intent {
    val i = Intent(ElysiumFotos.ESTADO).setPackage(ctx.packageName).putExtra("estados", estados.toString())
    if (pc != null) i.putExtra("pc", pc)
    if (creador != null) {
        val quien = PendingIntent.getBroadcast(ctx, 0, Intent("com.nocheconfy.elysium.QUIEN"), PendingIntent.FLAG_IMMUTABLE)
        shadowOf(quien).setCreatorPackage(creador)
        i.putExtra("quien", quien)
    }
    return i
}

fun estadoDe(id: String, estado: String, cuando: Long = 1_000L): JSONArray = JSONArray().put(JSONObject().put("id", id).put("estado", estado).put("cuando", cuando))

/** La parte Android del envío a Elysium: el broadcast que sale, quién puede contestar y la oferta de una vez. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ElysiumFotosAndroidTest {
    private val ctx: Application = ApplicationProvider.getApplicationContext()

    private fun fila(id: String) = JSONObject().put("id", id).put("uri", "content://media/external/images/media/7").put("nombre", id)
        .put("tomada", 1L).put("tipo", "image/jpeg").put("bytes", 10L)

    @Test fun sinElysiumNoSeMandaNada() {
        assertFalse(ElysiumFotos.instalada(ctx))
        assertFalse(ElysiumFotos.ofrecerUnaVez(ctx))
        assertFalse(ElysiumFotos.abrir(ctx, "fotos"))
    }

    @Test fun elBroadcastLlevaLoDelContrato() {
        instalarElysium()
        val filas = JSONArray().put(fila("Argeus_1.jpg")).put(fila("Argeus_1.dng"))
        assertTrue(ElysiumFotos.enviar(ctx, filas, "elegidas", toma = "toma-1"))
        val i = shadowOf(ctx).broadcastIntents.single { it.action == ElysiumFotos.FOTOS }
        assertEquals(ElysiumFotos.PAQUETE, i.`package`)
        assertTrue("llega aunque Elysium esté parado", i.flags and Intent.FLAG_INCLUDE_STOPPED_PACKAGES != 0)
        assertEquals(1, i.getIntExtra("version", 0))
        assertEquals("elegidas", i.getStringExtra("motivo"))
        assertEquals(2, JSONArray(i.getStringExtra("fotos")).length())
        @Suppress("DEPRECATION") val quien = i.getParcelableExtra<PendingIntent>("quien")
        assertEquals("Elysium sabe quién manda por el creador", ctx.packageName, quien?.creatorPackage)
        // se apunta en cola, y la toma sigue a su foto
        assertEquals(ElysiumFotos.Estado.EN_COLA, ElysiumFotos.estado(ctx, "toma-1"))
        assertEquals(ElysiumFotos.Estado.EN_COLA, ElysiumFotos.estado(ctx, "Argeus_1.dng"))
    }

    @Test fun nadaVacioNiDemasiadoGrande() {
        instalarElysium()
        assertFalse(ElysiumFotos.enviar(ctx, JSONArray(), "auto"))
        val enorme = JSONArray().apply { repeat(50) { put(fila("x".repeat(64)).put("relleno", "y".repeat(1400))) } }
        assertTrue(enorme.toString().length > ElysiumFotos.MAXIMO_JSON)
        assertFalse(ElysiumFotos.enviar(ctx, enorme, "auto"))
        assertTrue(shadowOf(ctx).broadcastIntents.none { it.action == ElysiumFotos.FOTOS })
    }

    @Test fun soloSeCreeAElysium() {
        instalarElysium()
        ElysiumFotos.enviar(ctx, JSONArray().put(fila("Argeus_2.jpg")), "elegidas", toma = "toma-2")
        val receptor = ReceptorFotosElysium()
        // otro que se hace pasar por Elysium, sin «quien» o con otra acción: no cambia nada
        receptor.onReceive(ctx, respuestaDeElysium(ctx, estadoDe("Argeus_2.jpg", "en_el_pc"), creador = "com.otra.app"))
        receptor.onReceive(ctx, respuestaDeElysium(ctx, estadoDe("Argeus_2.jpg", "en_el_pc"), creador = null))
        receptor.onReceive(ctx, respuestaDeElysium(ctx, estadoDe("Argeus_2.jpg", "en_el_pc")).setAction("com.otra.ACCION"))
        assertEquals(ElysiumFotos.Estado.EN_COLA, ElysiumFotos.estado(ctx, "toma-2"))
        // Elysium de verdad
        receptor.onReceive(ctx, respuestaDeElysium(ctx, estadoDe("Argeus_2.jpg", "en_el_pc"), pc = "{\"nombre\":\"PC\"}"))
        assertEquals(ElysiumFotos.Estado.EN_EL_PC, ElysiumFotos.estado(ctx, "toma-2"))
        assertEquals(ElysiumFotos.Estado.EN_EL_PC, ElysiumFotos.estado(ctx, "Argeus_2.jpg"))
    }

    @Test fun loQueNoSeEntiendeSeSalta() {
        instalarElysium()
        ElysiumFotos.enviar(ctx, JSONArray().put(fila("Argeus_3.jpg")), "elegidas", toma = "toma-3")
        val raro = JSONArray().put(JSONObject().put("id", "Argeus_3.jpg").put("estado", "volando")).put(JSONObject().put("estado", "en_el_pc"))
        ReceptorFotosElysium().onReceive(ctx, respuestaDeElysium(ctx, raro))
        val roto = respuestaDeElysium(ctx, JSONArray()).putExtra("estados", "esto no es JSON")
        ReceptorFotosElysium().onReceive(ctx, roto)
        assertEquals(ElysiumFotos.Estado.EN_COLA, ElysiumFotos.estado(ctx, "toma-3"))
    }

    @Test fun elReceptorEstaEnElManifiesto() {
        val r = ctx.packageManager.queryBroadcastReceivers(Intent(ElysiumFotos.ESTADO).setPackage(ctx.packageName), 0)
        assertEquals(ReceptorFotosElysium::class.java.name, r.single().activityInfo.name)
        assertTrue("Elysium tiene que poder llamarlo", r.single().activityInfo.exported)
    }

    @Test fun seOfreceUnaSolaVezYSoloConElEnvioApagado() {
        instalarElysium()
        assertTrue(ElysiumFotos.ofrecerUnaVez(ctx))
        assertFalse(ElysiumFotos.ofrecerUnaVez(ctx))
        assertFalse("apagado de serie", ElysiumFotos.auto(ctx))
        ElysiumFotos.ponerAuto(ctx, true)
        assertTrue(ElysiumFotos.auto(ctx))
    }

    @Test fun conElEnvioEncendidoNoSeOfrece() {
        instalarElysium()
        ElysiumFotos.ponerAuto(ctx, true)
        assertFalse(ElysiumFotos.ofrecerUnaVez(ctx))
    }

    @Test fun abreLaPantallaQueLoArregla() {
        instalarElysium()
        assertTrue(ElysiumFotos.abrir(ctx, "enlazar"))
        val i = shadowOf(ctx).nextStartedActivity
        assertNotNull(i)
        assertEquals(ElysiumFotos.PAQUETE, i.component?.packageName)
        assertEquals("enlazar", i.getStringExtra("elysium.pantalla"))
        assertTrue(i.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    // ------------------------------------------------------------------ solo el Elysium de verdad

    @Test fun laFirmaEsLaDePublicacionDeElysium() {
        assertEquals("261d66a0f91c42ab4a65899618c1923639783600f53f5fe67ce504714a84a8e8", ElysiumFotos.FIRMA)
        // SHA-256 de nada: la huella se calcula bien (en minúsculas, 64 cifras)
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", ElysiumFotos.huella(ByteArray(0)))
    }

    @Test fun conOtraFirmaNoCuenta() {
        // una app que se llama igual, o el Elysium de depuración: como si no estuviera
        instalarElysium(firmas = listOf(CERT_DEPURACION), conEnlazar = true)
        assertFalse(ElysiumFotos.instalada(ctx))
        assertFalse(ElysiumFotos.ofrecerUnaVez(ctx))
        assertFalse(ElysiumFotos.abrir(ctx, "enlazar"))
        assertNull(shadowOf(ctx).nextStartedActivity)
    }

    @Test fun sinFirmaNoCuenta() {
        instalarElysium(firmas = emptyList())
        assertFalse(ElysiumFotos.instalada(ctx))
    }

    @Test fun conLaRotacionCuentaLaClaveNueva() {
        // como Elysium Móvil 3.3.0: firmado con la clave nueva, con la de depuración detrás en su rotación
        instalarElysium(firmas = listOf(CERT_BUENO), historia = listOf(CERT_DEPURACION, CERT_BUENO))
        assertTrue(ElysiumFotos.instalada(ctx))
    }

    @Test fun siElysiumVuelveARotarSigueValiendo() {
        instalarElysium(firmas = listOf(CERT_FUTURO), historia = listOf(CERT_BUENO, CERT_FUTURO))
        assertTrue(ElysiumFotos.instalada(ctx))
    }

    @Test fun conVariasFirmasTieneQueEstarLaSuya() {
        instalarElysium(firmas = listOf(CERT_DEPURACION, CERT_FUTURO))
        assertFalse(ElysiumFotos.instalada(ctx))
        instalarElysium(firmas = listOf(CERT_DEPURACION, CERT_BUENO))
        assertTrue(ElysiumFotos.instalada(ctx))
    }

    @Test fun enlazarAbreLaPantallaDeLa340() {
        instalarElysium(conEnlazar = true)
        assertTrue(ElysiumFotos.abrir(ctx, "enlazar"))
        val i = shadowOf(ctx).nextStartedActivity
        assertEquals(ElysiumFotos.ENLAZAR, i.action)
        assertEquals(ElysiumFotos.PAQUETE, i.`package`)
        assertTrue(i.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertNull("no lleva datos", i.extras?.getString("elysium.pantalla"))
    }

    @Test fun lasFotosSiguenPorLaPantallaDeInicio() {
        // «fotos» no tiene acción propia: va por el launch intent con el extra, también en la 3.4.0
        instalarElysium(conEnlazar = true)
        assertTrue(ElysiumFotos.abrir(ctx, "fotos"))
        val i = shadowOf(ctx).nextStartedActivity
        assertEquals("fotos", i.getStringExtra("elysium.pantalla"))
    }

    @Test fun siTieneElPcEnlazadoLoDiceElysium() {
        instalarElysium()
        assertNull("aún no ha dicho nada", ElysiumFotos.enlazado(ctx))
        elysiumDiceEnlazado(ctx, false)
        assertEquals(false, ElysiumFotos.enlazado(ctx))
        elysiumDiceEnlazado(ctx, true)
        assertEquals(true, ElysiumFotos.enlazado(ctx))
        // otro que se hace pasar por Elysium no lo cambia
        ReceptorFotosElysium().onReceive(ctx, respuestaDeElysium(ctx, JSONArray(), creador = "com.otra.app", pc = "{\"enlazado\":false}"))
        assertEquals(true, ElysiumFotos.enlazado(ctx))
    }

    @Test fun avisaAlCambiarYDejaDeAvisar() {
        instalarElysium()
        var veces = 0
        val dejar = ElysiumFotos.escuchar(ctx) { veces++ }
        ElysiumFotos.enviar(ctx, JSONArray().put(fila("Argeus_4.jpg")), "elegidas")
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue(veces >= 1)
        dejar()
        val antes = veces
        ReceptorFotosElysium().onReceive(ctx, respuestaDeElysium(ctx, estadoDe("Argeus_4.jpg", "en_el_pc")))
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals(antes, veces)
        assertNull(ElysiumFotos.estado(ctx, "otra"))
    }
}
