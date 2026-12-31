package com.nocheconfy.argeus.ui

import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import com.nocheconfy.argeus.integracion.CERT_DEPURACION
import com.nocheconfy.argeus.integracion.ElysiumFotos
import com.nocheconfy.argeus.integracion.ReceptorFotosElysium
import com.nocheconfy.argeus.integracion.elysiumDiceEnlazado
import com.nocheconfy.argeus.integracion.estadoDe
import com.nocheconfy.argeus.integracion.instalarElysium
import com.nocheconfy.argeus.integracion.respuestaDeElysium
import com.nocheconfy.argeus.logica.Toma
import com.nocheconfy.argeus.ui.tema.Sonido
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * «Mandar al PC» con Elysium: solo aparece si Elysium Móvil está instalado (y con su firma), se vuelve a mirar al volver
 * a Argeus, el envío solo va apagado, cada foto dice cómo va y, sin PC enlazado, lleva a enlazarlo.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class MandarAlPcTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val ctx get() = compose.activity

    private fun tocar(m: SemanticsMatcher) {
        compose.bajarHasta(m)
        compose.onAllNodes(m).onFirst().performClick()
        compose.waitForIdle()
    }
    private fun boton(texto: String) = tocar(hasText(texto) and hasClickAction())
    private fun esperar(ms: Long) { compose.mainClock.advanceTimeBy(ms); compose.waitForIdle() }
    private fun hay(texto: String) = compose.onAllNodes(hasText(texto)).fetchSemanticsNodes().isNotEmpty()
    private fun guardada() = Datos.tipico().first { it.estado == Toma.Estado.GUARDADA }
    private fun foto(t: Toma) = compose.montar(inicio = listOf(Ruta.Visor, Ruta.Carrete, Ruta.Foto(t.id)))

    // ------------------------------------------------------------------ sin Elysium no se habla del PC

    @Test fun sinElysiumNadaDelPc() {
        val t = guardada()
        val b = foto(t)
        compose.onAllNodes(hasText("Mandar al PC")).assertCountEquals(0)
        compose.runOnIdle { b.nav.ir(Ruta.Ajustes) }
        compose.waitForIdle()
        compose.bajarHasta(hasText("Argeus 0.6.0 · nada sale de tu móvil si no lo pides"))
        compose.onAllNodes(hasText("Argeus 0.6.0 · nada sale de tu móvil si no lo pides")).assertCountEquals(1)
        compose.onAllNodes(hasText("Mandar al PC")).assertCountEquals(0)
        compose.onAllNodes(pulsar("Mandar al PC las fotos que guardes")).assertCountEquals(0)
    }

    @Test fun conOtraFirmaTampoco() {
        // una app que se llama como Elysium, o un Elysium de depuración
        instalarElysium(firmas = listOf(CERT_DEPURACION))
        val t = guardada()
        val b = foto(t)
        compose.onAllNodes(hasText("Mandar al PC")).assertCountEquals(0)
        compose.runOnIdle { b.nav.ir(Ruta.Ajustes) }
        compose.waitForIdle()
        compose.onAllNodes(pulsar("Mandar al PC las fotos que guardes")).assertCountEquals(0)
        compose.onAllNodes(pulsar("Enlaza tu PC")).assertCountEquals(0)
    }

    @Test fun seVuelveAMirarAlVolverAArgeus() {
        val t = guardada()
        foto(t)
        compose.onAllNodes(hasText("Mandar al PC")).assertCountEquals(0)
        // se instala Elysium con Argeus abierta: se ve al volver a ella
        instalarElysium()
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
        assertTrue(hay("Mandar al PC"))
        // y si lo quitan, se va al volver
        shadowOf(ctx.packageManager).deletePackage(ElysiumFotos.PAQUETE)
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
        compose.onAllNodes(hasText("Mandar al PC")).assertCountEquals(0)
    }

    @Test fun sinElysiumGuardarEsComoSiempre() {
        val t = guardada()
        val b = compose.montar(inicio = listOf(Ruta.Visor, Ruta.Carrete, Ruta.Foto(t.id), Ruta.Revelado(t.id)))
        boton("Guardar")
        esperar(1200)
        assertTrue(t.id in b.acc.exportadas)
        assertEquals("Guardada en tu galería (Imágenes/Argeus)", b.nav.aviso?.texto)
        assertNull(b.nav.aviso?.accion)
    }

    // ------------------------------------------------------------------ Ajustes

    @Test fun elEnvioSoloVaApagadoYSeEnciende() {
        instalarElysium()
        compose.montar(inicio = listOf(Ruta.Visor, Ruta.Ajustes))
        val interruptor = pulsar("Mandar al PC las fotos que guardes")
        compose.bajarHasta(interruptor)
        compose.onAllNodes(interruptor and estado("Desactivado")).assertCountEquals(1)
        assertFalse(ElysiumFotos.auto(ctx))
        tocar(interruptor)
        assertTrue(ElysiumFotos.auto(ctx))
        compose.onAllNodes(interruptor and estado("Activado")).assertCountEquals(1)
        compose.foto("pc/ajustes-mandar-al-pc")
        tocar(interruptor)
        assertFalse(ElysiumFotos.auto(ctx))
    }

    // ------------------------------------------------------------------ el botón de cada foto

    @Test fun mandarUnaFoto() {
        instalarElysium()
        val t = guardada()
        val b = foto(t)
        compose.foto("pc/foto-mandar")
        boton("Mandar al PC")
        esperar(400)
        assertEquals(listOf(t.id), b.acc.alPc)
        assertEquals("Pasada a Elysium: irá a tu PC", b.nav.aviso?.texto)
        assertTrue("dice que va en cola", hay("Se mandará al PC"))
        compose.foto("pc/foto-en-cola")
    }

    @Test fun cadaFotoDiceComoVa() {
        instalarElysium()
        val t = guardada()
        // como si ya se hubiera mandado antes (lo que hace AccionesReales al pasarla): el JPEG y su DNG
        val filas = JSONArray()
            .put(JSONObject().put("id", "Argeus_9.jpg").put("uri", "content://media/external/images/media/9").put("nombre", "Argeus_9.jpg").put("tomada", 1L).put("tipo", "image/jpeg").put("bytes", 10L).put("toma", t.id))
            .put(JSONObject().put("id", "Argeus_9.dng").put("uri", "content://media/external/images/media/10").put("nombre", "Argeus_9.dng").put("tomada", 1L).put("tipo", "image/x-adobe-dng").put("bytes", 20L).put("toma", t.id))
        assertTrue(ElysiumFotos.enviar(ctx, filas, "elegidas", toma = t.id))
        val b = foto(t)
        assertTrue(hay("Se mandará al PC"))
        val receptor = ReceptorFotosElysium()

        // Elysium contesta: subiendo, y luego en el PC (el DNG va por su lado y no cambia lo que dice la foto)
        compose.runOnIdle { receptor.onReceive(ctx, respuestaDeElysium(ctx, estadoDe("Argeus_9.jpg", "subiendo"))) }
        compose.waitForIdle()
        assertTrue(hay("Mandando al PC…"))
        compose.runOnIdle { receptor.onReceive(ctx, respuestaDeElysium(ctx, estadoDe("Argeus_9.dng", "rechazada"))) }
        compose.waitForIdle()
        assertTrue(hay("Mandando al PC…"))
        compose.runOnIdle { receptor.onReceive(ctx, respuestaDeElysium(ctx, estadoDe("Argeus_9.jpg", "en_el_pc"))) }
        compose.waitForIdle()
        compose.onAllNodes(hasText("En el PC") and hasClickAction()).assertCountEquals(1)
        compose.onAllNodes(hasText("Mandar al PC")).assertCountEquals(0)
        assertTrue(hay("Si la borras del PC, tócalo para mandarla otra vez"))
        compose.foto("pc/foto-en-el-pc")
        // si se borró del PC, el mismo botón la repone (Elysium mira si sigue allí)
        boton("En el PC")
        esperar(400)
        assertEquals(listOf(t.id), b.acc.alPc)
        assertEquals("Elysium mirará si sigue en tu PC y, si no, la repone", b.nav.aviso?.texto)
    }

    @Test fun sinPcLlevaAEnlazar() {
        instalarElysium()
        val t = guardada()
        val filas = JSONArray().put(JSONObject().put("id", "Argeus_5.jpg").put("uri", "content://media/external/images/media/5").put("nombre", "Argeus_5.jpg").put("tomada", 1L).put("tipo", "image/jpeg").put("bytes", 10L))
        ElysiumFotos.enviar(ctx, filas, "elegidas", toma = t.id)
        val b = foto(t)
        compose.runOnIdle { ReceptorFotosElysium().onReceive(ctx, respuestaDeElysium(ctx, estadoDe("Argeus_5.jpg", "sin_pc"))) }
        compose.waitForIdle()
        assertTrue(hay("Enlaza Elysium con tu PC"))
        compose.foto("pc/foto-sin-pc")
        // con un Elysium de antes de la 3.4.0 (sin ENLAZAR): su pantalla de inicio, con el extra
        boton("Enlaza tu PC")
        val abierta = shadowOf(compose.activity).nextStartedActivity
        assertEquals(ElysiumFotos.PAQUETE, abierta?.component?.packageName)
        assertEquals("enlazar", abierta?.getStringExtra("elysium.pantalla"))
        assertTrue("no se vuelve a mandar: primero hay que enlazar", b.acc.alPc.isEmpty())
    }

    @Test fun sinPcEnlazadoLaFotoLlevaAEnlazar() {
        // Elysium 3.4.0 dice que no tiene PC: el botón ya no manda, lleva a «Enlaza tu PC»
        instalarElysium(conEnlazar = true)
        elysiumDiceEnlazado(ctx, false)
        val t = guardada()
        val b = foto(t)
        compose.onAllNodes(hasText("Mandar al PC")).assertCountEquals(0)
        assertTrue(hay("Enlaza Elysium con tu PC"))
        compose.foto("pc/foto-sin-enlazar")
        boton("Enlaza tu PC")
        val abierta = shadowOf(compose.activity).nextStartedActivity
        assertEquals(ElysiumFotos.ENLAZAR, abierta?.action)
        assertEquals(ElysiumFotos.PAQUETE, abierta?.`package`)
        assertTrue(b.acc.alPc.isEmpty())
        // ya enlazado, vuelve a ser «Mandar al PC»
        compose.runOnIdle { elysiumDiceEnlazado(ctx, true) }
        compose.waitForIdle()
        assertTrue(hay("Mandar al PC"))
    }

    @Test fun sinPcEnlazadoAjustesLlevaAEnlazar() {
        instalarElysium(conEnlazar = true)
        elysiumDiceEnlazado(ctx, false)
        compose.montar(inicio = listOf(Ruta.Visor, Ruta.Ajustes))
        compose.bajarHasta(pulsar("Enlaza tu PC"))
        compose.onAllNodes(pulsar("Mandar al PC las fotos que guardes")).assertCountEquals(0)
        assertTrue(hay("Enlaza Elysium con tu PC y tus fotos podrán ir solas."))
        compose.foto("pc/ajustes-sin-enlazar")
        tocar(pulsar("Enlaza tu PC"))
        assertEquals(ElysiumFotos.ENLAZAR, shadowOf(compose.activity).nextStartedActivity?.action)
    }

    // ------------------------------------------------------------------ al guardar, se ofrece una vez

    @Test fun alGuardarSeOfreceUnaVez() {
        instalarElysium()
        val t = guardada()
        val b = compose.montar(inicio = listOf(Ruta.Visor, Ruta.Carrete, Ruta.Foto(t.id), Ruta.Revelado(t.id)))
        boton("Guardar")
        esperar(1200)
        assertTrue(Sonido.Revelar in b.sentidos.oidos)
        assertEquals("Guardada en tu galería · también puede ir a tu PC", b.nav.aviso?.texto)
        assertEquals("Activar", b.nav.aviso?.accion)
        compose.foto("pc/revelado-oferta")
        compose.runOnIdle { b.nav.aviso?.alAccion?.invoke() }
        esperar(400)
        assertTrue(ElysiumFotos.auto(ctx))
        assertEquals("y esta también va", listOf(t.id), b.acc.alPc)
        // la siguiente ya no pregunta
        boton("Guardar")
        esperar(1200)
        assertEquals("Guardada en tu galería (Imágenes/Argeus)", b.nav.aviso?.texto)
    }

    @Test fun siNoLoActivaNoSeVuelveAOfrecer() {
        instalarElysium()
        val t = guardada()
        val b = compose.montar(inicio = listOf(Ruta.Visor, Ruta.Carrete, Ruta.Foto(t.id), Ruta.Revelado(t.id)))
        boton("Guardar")
        esperar(1200)
        assertEquals("Activar", b.nav.aviso?.accion)
        boton("Guardar")
        esperar(1200)
        assertEquals("Guardada en tu galería (Imágenes/Argeus)", b.nav.aviso?.texto)
        assertFalse(ElysiumFotos.auto(ctx))
        assertTrue(b.acc.alPc.isEmpty())
    }
}
