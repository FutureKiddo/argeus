package com.nocheconfy.iridia.integracion

import android.app.Application
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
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

/** Pone un Elysium de mentira en el móvil de la prueba (con su pantalla de inicio, para poder abrirlo). */
fun instalarElysium() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val pm = shadowOf(app.packageManager)
    pm.installPackage(PackageInfo().apply {
        packageName = ElysiumFotos.PAQUETE
        applicationInfo = ApplicationInfo().apply { packageName = ElysiumFotos.PAQUETE }
    })
    val inicio = ComponentName(ElysiumFotos.PAQUETE, "${ElysiumFotos.PAQUETE}.Principal")
    pm.addActivityIfNotPresent(inicio)
    pm.addIntentFilterForActivity(inicio, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
}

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
        val filas = JSONArray().put(fila("Iridia_1.jpg")).put(fila("Iridia_1.dng"))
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
        assertEquals(ElysiumFotos.Estado.EN_COLA, ElysiumFotos.estado(ctx, "Iridia_1.dng"))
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
        ElysiumFotos.enviar(ctx, JSONArray().put(fila("Iridia_2.jpg")), "elegidas", toma = "toma-2")
        val receptor = ReceptorFotosElysium()
        // otro que se hace pasar por Elysium, sin «quien» o con otra acción: no cambia nada
        receptor.onReceive(ctx, respuestaDeElysium(ctx, estadoDe("Iridia_2.jpg", "en_el_pc"), creador = "com.otra.app"))
        receptor.onReceive(ctx, respuestaDeElysium(ctx, estadoDe("Iridia_2.jpg", "en_el_pc"), creador = null))
        receptor.onReceive(ctx, respuestaDeElysium(ctx, estadoDe("Iridia_2.jpg", "en_el_pc")).setAction("com.otra.ACCION"))
        assertEquals(ElysiumFotos.Estado.EN_COLA, ElysiumFotos.estado(ctx, "toma-2"))
        // Elysium de verdad
        receptor.onReceive(ctx, respuestaDeElysium(ctx, estadoDe("Iridia_2.jpg", "en_el_pc"), pc = "{\"nombre\":\"PC\"}"))
        assertEquals(ElysiumFotos.Estado.EN_EL_PC, ElysiumFotos.estado(ctx, "toma-2"))
        assertEquals(ElysiumFotos.Estado.EN_EL_PC, ElysiumFotos.estado(ctx, "Iridia_2.jpg"))
    }

    @Test fun loQueNoSeEntiendeSeSalta() {
        instalarElysium()
        ElysiumFotos.enviar(ctx, JSONArray().put(fila("Iridia_3.jpg")), "elegidas", toma = "toma-3")
        val raro = JSONArray().put(JSONObject().put("id", "Iridia_3.jpg").put("estado", "volando")).put(JSONObject().put("estado", "en_el_pc"))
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

    @Test fun avisaAlCambiarYDejaDeAvisar() {
        instalarElysium()
        var veces = 0
        val dejar = ElysiumFotos.escuchar(ctx) { veces++ }
        ElysiumFotos.enviar(ctx, JSONArray().put(fila("Iridia_4.jpg")), "elegidas")
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue(veces >= 1)
        dejar()
        val antes = veces
        ReceptorFotosElysium().onReceive(ctx, respuestaDeElysium(ctx, estadoDe("Iridia_4.jpg", "en_el_pc")))
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals(antes, veces)
        assertNull(ElysiumFotos.estado(ctx, "otra"))
    }
}
