package com.nocheconfy.argeus

import com.nocheconfy.argeus.logica.Encuadrador
import com.nocheconfy.argeus.logica.Plano
import com.nocheconfy.argeus.logica.Proporcion
import com.nocheconfy.argeus.logica.Propuesta
import com.nocheconfy.argeus.logica.Recorte
import com.nocheconfy.argeus.logica.Sujeto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

/**
 * El encuadre automático con escenas de mentira (cajas como las que da el análisis): en automático es solo una guía,
 * casi sin zoom (como mucho ×1,5), nunca primer plano, no endereza, no corta a nadie y no salta de un sitio a otro.
 */
class EncuadreEscenasTest {

    private fun cara(cx: Float, cy: Float, lado: Float, mirada: Float = 0f) =
        Sujeto(Sujeto.Tipo.CARA, Recorte(cx - lado / 2, cy - lado / 2, lado, lado * 1.25f), mirada = mirada)

    private fun persona(x: Float, y: Float, w: Float, h: Float) = Sujeto(Sujeto.Tipo.PERSONA, Recorte(x, y, w, h))
    private fun objeto(x: Float, y: Float, w: Float, h: Float) = Sujeto(Sujeto.Tipo.OBJETO, Recorte(x, y, w, h))

    private fun auto(s: List<Sujeto>, p: Proporcion = Proporcion.P3_4, giro: Float = 0f) =
        Encuadrador.proponer(s, p, 3000, 4000, Plano.AUTO, zoomMaximo = 8f, giroGrados = giro)

    private fun dentro(r: Recorte, c: Recorte) = r.x <= c.x + 1e-3f && r.y <= c.y + 1e-3f && r.derecha >= c.derecha - 1e-3f && r.abajo >= c.abajo - 1e-3f

    private val escenas: Map<String, List<Sujeto>> = mapOf(
        "nadie" to emptyList(),
        "una cara pequeña" to listOf(cara(0.5f, 0.4f, 0.08f)),
        "una cara grande" to listOf(cara(0.5f, 0.35f, 0.3f)),
        "tres caras" to listOf(cara(0.3f, 0.4f, 0.1f), cara(0.5f, 0.38f, 0.1f), cara(0.7f, 0.41f, 0.1f)),
        "persona entera" to listOf(persona(0.35f, 0.12f, 0.3f, 0.8f), cara(0.5f, 0.18f, 0.08f)),
        "un objeto" to listOf(objeto(0.4f, 0.45f, 0.2f, 0.15f)),
        "cara al borde" to listOf(cara(0.9f, 0.3f, 0.12f, mirada = -0.6f)),
    )

    @Test fun enAutomaticoCasiNoHayZoomNiPrimerPlano() {
        for ((nombre, s) in escenas) for (p in listOf(Proporcion.P3_4, Proporcion.P9_16, Proporcion.P1_1, Proporcion.P4_5)) {
            val r = auto(s, p)
            assertTrue("$nombre ${p.nombre}: zoom ${r.zoom}", r.zoom <= Encuadrador.ZOOM_AUTO + 0.01f)
            assertNotEquals("$nombre ${p.nombre}", Plano.PRIMER, r.plano)
            assertEquals("$nombre ${p.nombre}: no endereza", 0f, r.giro, 0f)
            // la forma justa (en píxeles de la foto)
            val forma = (r.recorte.ancho * 3000) / (r.recorte.alto * 4000)
            assertTrue("$nombre ${p.nombre}: forma $forma", abs(forma / p.relacion - 1f) < 0.01f)
        }
    }

    @Test fun sinNadieEsLaImagenEntera() {
        val r = auto(emptyList())
        assertEquals(1f, r.zoom, 0.001f)
        assertEquals(Recorte(0f, 0f, 1f, 1f), r.recorte)
    }

    @Test fun nadieSeQuedaCortado() {
        for ((nombre, s) in escenas) {
            val r = auto(s)
            for (x in s) assertTrue("$nombre: ${x.tipo} ${x.caja} fuera de ${r.recorte}", dentro(r.recorte, x.caja))
        }
    }

    @Test fun conElMovilTorcidoNoEndereza() {
        // antes: enderezar 8° y, para que no se vieran esquinas vacías, acercar la foto (un zoom escondido)
        for ((nombre, s) in escenas) {
            val recto = auto(s)
            val torcido = auto(s, giro = 8f)
            assertEquals("$nombre", recto.recorte, torcido.recorte)
            assertEquals("$nombre", 0f, torcido.giro, 0f)
        }
    }

    @Test fun elPrimerPlanoSoloSiLoEliges() {
        val c = cara(0.5f, 0.4f, 0.08f)
        val elegido = Encuadrador.proponer(listOf(c), Proporcion.P3_4, 3000, 4000, Plano.PRIMER, zoomMaximo = 8f)
        assertEquals(Plano.PRIMER, elegido.plano)
        assertTrue("zoom ${elegido.zoom}", elegido.zoom > 1.5f)
        for (lado in listOf(0.05f, 0.08f, 0.12f, 0.2f)) assertNotEquals(Plano.PRIMER, auto(listOf(cara(0.5f, 0.4f, lado))).plano)
    }

    @Test fun elZoomDigitalCuestaMuchoEnAutomatico() {
        val s = listOf(cara(0.5f, 0.4f, 0.1f))
        val r = Recorte(0.25f, 0.2f, 0.5f, 0.5f)
        val auto = Encuadrador.puntuar(r, s, Plano.MEDIO, 0.5f, Encuadrador.CASTIGO_AUTO)
        val elegido = Encuadrador.puntuar(r, s, Plano.MEDIO, 0.5f, Encuadrador.CASTIGO_ELEGIDO)
        assertEquals("×2 resta 3 puntos en automático y 0,25 si lo eliges", 2.75f, elegido - auto, 0.01f)
    }

    @Test fun lasEsquinasNoSaltanConElTemblor() {
        val rnd = Random(7)
        var actual: Propuesta? = null
        var cambios = 0
        val p0 = persona(0.3f, 0.15f, 0.3f, 0.75f)
        repeat(40) {
            // el análisis tiembla un 1 % de un fotograma a otro
            val t = Recorte(p0.caja.x + rnd.nextFloat() * 0.02f - 0.01f, p0.caja.y + rnd.nextFloat() * 0.02f - 0.01f, p0.caja.ancho, p0.caja.alto)
            val s = listOf(Sujeto(Sujeto.Tipo.PERSONA, t))
            val nueva = Encuadrador.proponer(s, Proporcion.P3_4, 3000, 4000, Plano.MEDIO, 8f)
            val e = Encuadrador.estabilizar(actual, nueva, s, Plano.MEDIO)
            if (actual != null && e.recorte != actual!!.recorte) cambios++
            actual = e
        }
        assertTrue("cambió $cambios veces de 39", cambios <= 3)
    }

    @Test fun peroSiguenAQuienSeMueveDeVerdad() {
        val antes = listOf(persona(0.15f, 0.15f, 0.25f, 0.75f))
        val despues = listOf(persona(0.6f, 0.15f, 0.25f, 0.75f))
        val a = Encuadrador.proponer(antes, Proporcion.P3_4, 3000, 4000, Plano.MEDIO, 8f)
        val n = Encuadrador.proponer(despues, Proporcion.P3_4, 3000, 4000, Plano.MEDIO, 8f)
        val e = Encuadrador.estabilizar(a, n, despues, Plano.MEDIO)
        assertEquals(n.recorte, e.recorte)
    }
}
