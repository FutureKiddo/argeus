package com.nocheconfy.argeus.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import com.nocheconfy.argeus.logica.Plano
import com.nocheconfy.argeus.logica.Proporcion
import com.nocheconfy.argeus.logica.Propuesta
import com.nocheconfy.argeus.logica.Recorte
import com.nocheconfy.argeus.logica.Toma
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lo que ves es lo que sale, en la pantalla de verdad: en automático la foto sale entera (las esquinas solo guían); con
 * una proporción o un plano elegido se guarda la zona clara; en horizontal, la foto va en horizontal. Y el nivel va
 * solo, con el sensor, sin análisis de la cámara (la demo no tiene ninguno).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class EncajeVisorTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var reloj = 1_000L

    private fun tocar(m: SemanticsMatcher) {
        compose.bajarHasta(m)
        compose.onAllNodes(m).onFirst().performClick()
        compose.waitForIdle()
    }
    private fun clic(etiqueta: String) = tocar(pulsar(etiqueta))
    private fun boton(texto: String) = tocar(hasText(texto) and hasClickAction())

    private fun disparar(b: Banco): Toma {
        val antes = b.tomas.size
        clic("Hacer la foto")
        compose.mainClock.advanceTimeBy(12_000)
        compose.waitForIdle()
        assertEquals(antes + 1, b.tomas.size)
        return b.tomas.first()
    }

    /** El sensor de gravedad con el móvil girado [giro] grados a la izquierda y echado [tumbado] hacia atrás. */
    private fun sensor(b: Banco, giro: Float, tumbado: Float = 0f, veces: Int = 12) {
        val a = Math.toRadians(giro.toDouble()); val t = Math.toRadians(tumbado.toDouble())
        compose.runOnIdle {
            repeat(veces) {
                reloj += 20
                b.acc.sensor((9.81 * sin(a) * cos(t)).toFloat(), (9.81 * cos(a) * cos(t)).toFloat(), (9.81 * sin(t)).toFloat(), reloj)
            }
        }
        compose.waitForIdle()
    }

    private fun cerca(a: Recorte, b: Recorte) =
        abs(a.x - b.x) < 0.01f && abs(a.y - b.y) < 0.01f && abs(a.ancho - b.ancho) < 0.01f && abs(a.alto - b.alto) < 0.01f

    @Test fun enAutomaticoLaFotoSaleEntera() {
        val b = compose.montar()
        // el encuadre automático propone acercarse ×1,4: antes la foto se guardaba ya recortada (el «zoom» de la foto)
        compose.runOnIdle {
            b.acc.estado.value = b.acc.estado.value.copy(
                plano = Plano.AUTO, proporcion = Proporcion.P3_4, giro = 4f, nivelado = false,
                propuesta = Propuesta(Recorte(0.12f, 0.1f, 0.68f, 0.68f), zoom = 1.47f, puntuacion = 3f, plano = Plano.MEDIO, giro = -4f),
            )
        }
        compose.waitForIdle()
        compose.foto("encaje/1-automatico-visor")
        val t = disparar(b)
        assertNull("en automático no se recorta", t.revelado.recorte)
        assertEquals("ni se endereza a escondidas", 0f, t.revelado.giro, 0f)
    }

    @Test fun conUnaProporcionSeGuardaLaZonaClara() {
        val b = compose.montar()
        compose.runOnIdle { b.acc.plano(Plano.AUTO); b.acc.proporcion(Proporcion.P1_1) }
        compose.waitForIdle()
        compose.foto("encaje/2-uno-a-uno-visor")
        val t = disparar(b)
        assertTrue("${t.revelado.recorte}", cerca(t.revelado.recorte!!, Recorte(0f, 0.125f, 1f, 0.75f)))
        compose.runOnIdle { b.acc.proporcion(Proporcion.P9_16) }
        compose.waitForIdle()
        compose.foto("encaje/3-nueve-dieciseis-visor")
        val n = disparar(b)
        assertTrue("${n.revelado.recorte}", cerca(n.revelado.recorte!!, Recorte(0.125f, 0f, 0.75f, 1f)))
    }

    @Test fun conElPlanoElegidoSeGuardaSuRecorte() {
        val b = compose.montar()
        compose.runOnIdle { b.acc.proporcion(Proporcion.P3_4); b.acc.plano(Plano.MEDIO) }
        compose.waitForIdle()
        val zona = b.acc.estado.value.propuesta!!.recorte
        compose.foto("encaje/4-plano-medio-visor")
        val t = disparar(b)
        assertEquals(zona, t.revelado.recorte)
    }

    @Test fun laEtiquetaDelPlanoLoCambia() {
        val b = compose.montar()
        compose.runOnIdle { b.acc.plano(Plano.AUTO); b.acc.proporcion(Proporcion.P3_4) }
        compose.waitForIdle()
        compose.onAllNodes(hasText("Auto")).onFirst().assertIsDisplayed()
        // Auto → Cuerpo entero → Medio cuerpo → Primer plano → Auto, y cada vez lo dice
        for ((plano, corto) in listOf(Plano.GENERAL to "Entero", Plano.MEDIO to "Medio", Plano.PRIMER to "Cara", Plano.AUTO to "Auto")) {
            clic("Cambiar el plano")
            assertEquals(plano, b.acc.estado.value.plano)
            compose.onAllNodes(hasText(corto)).onFirst().assertIsDisplayed()
            if (plano == Plano.MEDIO) compose.foto("encaje/7-etiqueta-plano-medio")
        }
        // con uno elegido, la foto se guarda con su recorte; en automático, entera
        clic("Cambiar el plano")
        compose.waitForIdle()
        val zona = b.acc.estado.value.propuesta!!.recorte
        assertEquals(zona, disparar(b).revelado.recorte)
        repeat(3) { clic("Cambiar el plano") }
        assertEquals(Plano.AUTO, b.acc.estado.value.plano)
        assertNull(disparar(b).revelado.recorte)
    }

    @Test fun enHorizontalLaFotoVaEnHorizontal() {
        val b = compose.montar()
        sensor(b, 90f)
        assertEquals(90, b.acc.estado.value.orientacion)
        compose.runOnIdle { b.acc.plano(Plano.AUTO); b.acc.proporcion(Proporcion.P9_16) }
        compose.waitForIdle()
        compose.foto("encaje/5-horizontal-visor")
        val t = disparar(b)
        val r = t.revelado.recorte!!
        // la zona 9:16 de la pantalla (vertical) es, con el móvil en horizontal, una foto 16:9 apaisada
        assertTrue("$r", cerca(r, Recorte(0f, 0.125f, 1f, 0.75f)))
        assertEquals(16f / 9f, (r.ancho * 4000) / (r.alto * 3000), 0.02f)
        assertEquals("el nivel se apunta en la foto", 0f, t.datos.inclinacion!!, 0.3f)
    }

    @Test fun elNivelVaSoloConElSensor() {
        val b = compose.montar()
        sensor(b, 0f)
        compose.onNode(hasText("Nivelado")).assertIsDisplayed()
        compose.foto("nivel/1-recto")
        sensor(b, 8f)
        assertEquals(0, compose.onAllNodes(hasText("Nivelado")).fetchSemanticsNodes().size)
        assertEquals(8f, b.acc.estado.value.giro, 0.3f)
        compose.foto("nivel/2-torcido-8")
        // mirando al suelo: lo dice, en vez de quedarse con un ángulo viejo
        sensor(b, 8f, tumbado = 88f)
        compose.onNode(hasText("Mirando abajo")).assertIsDisplayed()
        assertEquals(false, b.acc.estado.value.nivelValido)
        compose.foto("nivel/3-mirando-abajo")
        // al levantarlo recto, empieza de cero: nada de los 8° de antes
        sensor(b, 0f, veces = 1)
        assertEquals(0f, b.acc.estado.value.giro, 0.3f)
        compose.onNode(hasText("Nivelado")).assertIsDisplayed()
        assertEquals(0, compose.onAllNodes(hasText("Mirando abajo")).fetchSemanticsNodes().size)
        // en horizontal (girado a la derecha), torcido 3°
        sensor(b, -87f)
        assertEquals(270, b.acc.estado.value.orientacion)
        assertEquals(3f, b.acc.estado.value.giro, 0.3f)
        compose.foto("nivel/4-horizontal-3")
        val t = disparar(b)
        assertEquals("lo torcido al disparar, del sensor", 3f, t.datos.inclinacion!!, 0.3f)
    }

    @Test fun enderezarComoEstabaElMovil() {
        val base = Datos.tipico()
        val t0 = base.first { it.estado == Toma.Estado.GUARDADA }
        val torcida = t0.copy(datos = t0.datos.copy(inclinacion = 4f), revelado = t0.revelado.copy(giro = 0f))
        val b = compose.montar(base.map { if (it.id == t0.id) torcida else it })
        compose.runOnIdle { b.nav.ir(Ruta.Revelado(t0.id)) }
        compose.waitForIdle()
        clic("Recorte")
        compose.foto("encaje/6-enderezar")
        boton("Enderezar como estaba el móvil (4,0°)")
        compose.mainClock.advanceTimeBy(800); compose.waitForIdle()
        assertEquals(-4f, b.toma(t0.id).revelado.giro, 0.01f)
    }

    @Test fun calibrarElNivel() {
        val b = compose.montar()
        // este móvil marca 1,5° con el móvil recto
        sensor(b, 1.5f)
        assertEquals(0, compose.onAllNodes(hasText("Nivelado")).fetchSemanticsNodes().size)
        compose.runOnIdle { b.nav.ir(Ruta.Ajustes) }
        compose.waitForIdle()
        boton("Calibrar")
        assertEquals(1.5f, b.prefs.calibracionNivel, 0.1f)
        compose.foto("nivel/5-calibrado")
        compose.runOnIdle { b.nav.volver() }
        compose.waitForIdle()
        sensor(b, 1.5f)
        compose.onNode(hasText("Nivelado")).assertIsDisplayed()
        // torcido de verdad, no deja calibrar
        sensor(b, 9f)
        compose.runOnIdle { b.nav.ir(Ruta.Ajustes) }
        compose.waitForIdle()
        boton("Calibrar")
        assertEquals("no cambia", 1.5f, b.prefs.calibracionNivel, 0.1f)
    }
}
