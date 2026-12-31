package com.nocheconfy.argeus

import com.nocheconfy.argeus.logica.Encaje
import com.nocheconfy.argeus.logica.Plano
import com.nocheconfy.argeus.logica.Propuesta
import com.nocheconfy.argeus.logica.Proporcion
import com.nocheconfy.argeus.logica.Recorte
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lo que ves es lo que sale: la zona clara del visor, pasada a la foto, cae justo donde dice la física (el móvil girado
 * en sus cuatro posturas, la cámara de atrás y la de delante, con y sin espejo), con un margen del 1 %.
 */
class EncajeTest {

    private val posturas = listOf(0, 90, 180, 270)
    private val montajes = posturas.flatMap { o ->
        listOf(Encaje.Montaje(o, false, false), Encaje.Montaje(o, true, true), Encaje.Montaje(o, true, false))
    }

    /**
     * El modelo físico, aparte del código: un punto del visor (vertical, 3×4) es un vector en los ejes del móvil; con
     * el móvil girado [Encaje.Montaje.orientacion] grados a la izquierda, en el mundo ese vector está girado otro tanto.
     * La foto es el mundo derecho (4×3 si va en horizontal). Con la de delante, el visor enseña el espejo del análisis
     * (como una ventana) y la foto sale como el visor o, sin espejo, al revés de lado.
     */
    private fun fisica(xa: Float, ya: Float, m: Encaje.Montaje): Pair<Float, Float> {
        val xv = if (m.frontal) 1f - xa else xa
        val dx = (xv - 0.5f) * 3f
        val dy = (0.5f - ya) * 4f
        val f = Math.toRadians(m.orientacion.toDouble())
        val wx = (dx * cos(f) - dy * sin(f)).toFloat()
        val wy = (dx * sin(f) + dy * cos(f)).toFloat()
        val (ancho, alto) = if (m.orientacion % 180 == 0) 3f to 4f else 4f to 3f
        val u = 0.5f + wx / ancho
        val v = 0.5f - wy / alto
        return (if (m.frontal && !m.espejoFoto) 1f - u else u) to v
    }

    private fun cerca(a: Float, b: Float, margen: Float = 0.01f) = abs(a - b) <= margen

    private fun igual(a: Recorte, b: Recorte, margen: Float = 0.01f) =
        cerca(a.x, b.x, margen) && cerca(a.y, b.y, margen) && cerca(a.ancho, b.ancho, margen) && cerca(a.alto, b.alto, margen)

    /** Lo que dice la física de un recorte: sus cuatro esquinas, y la caja que las rodea. */
    private fun fisica(r: Recorte, m: Encaje.Montaje): Recorte {
        val esquinas = listOf(r.x to r.y, r.derecha to r.y, r.x to r.abajo, r.derecha to r.abajo).map { (x, y) -> fisica(x, y, m) }
        val x0 = esquinas.minOf { it.first }; val x1 = esquinas.maxOf { it.first }
        val y0 = esquinas.minOf { it.second }; val y1 = esquinas.maxOf { it.second }
        return Recorte(x0, y0, x1 - x0, y1 - y0)
    }

    @Test fun enAutomaticoNoSeGuardaNingunRecorte() {
        // aunque el encuadre automático proponga acercarse (×1,4), la foto sale entera: es solo una guía
        val propuesta = Propuesta(Recorte(0.1f, 0.15f, 0.7f, 0.7f), zoom = 1.4f, puntuacion = 3f, plano = Plano.MEDIO)
        for (m in montajes) {
            val zona = Encaje.zona(Proporcion.P3_4, Plano.AUTO, propuesta, esCamara = false)
            assertNull("$m", Encaje.recorteAlDisparar(null, zona, m))
        }
    }

    @Test fun cadaProporcionEsLaZonaCentradaMasGrande() {
        assertEquals(Recorte(0f, 0.125f, 1f, 0.75f), Encaje.zona(Proporcion.P1_1, Plano.AUTO, null, false))
        val nueve = Encaje.zona(Proporcion.P9_16, Plano.AUTO, null, false)!!
        assertTrue("$nueve", igual(nueve, Recorte(0.125f, 0f, 0.75f, 1f), 0.001f))
        for (p in Proporcion.entries) {
            val z = Encaje.zona(p, Plano.AUTO, null, false) ?: continue
            // en píxeles de la foto vertical (3000 × 4000), la proporción justa
            val relacion = (z.ancho * 3000) / (z.alto * 4000)
            assertTrue("${p.nombre}: $relacion", abs(relacion / p.relacion - 1f) < 0.01f)
            assertTrue("centrada", cerca(z.centroX, 0.5f, 0.001f) && cerca(z.centroY, 0.5f, 0.001f))
        }
        assertNull("las cámaras de antes enseñan su pantalla entera", Encaje.zona(Proporcion.P1_1, Plano.AUTO, null, esCamara = true))
    }

    @Test fun conElPlanoElegidoSeGuardaLoQueSeVe() {
        val propuesta = Propuesta(Recorte(0.08f, 0.12f, 0.6f, 0.6f), zoom = 1.6f, puntuacion = 3f, plano = Plano.MEDIO)
        assertEquals(propuesta.recorte, Encaje.zona(Proporcion.P3_4, Plano.MEDIO, propuesta, false))
        assertEquals(propuesta.recorte, Encaje.recorteAlDisparar(null, Encaje.zona(Proporcion.P3_4, Plano.MEDIO, propuesta, false), Encaje.Montaje()))
    }

    @Test fun losPuntosCaenDondeDiceLaFisica() {
        for (m in montajes) for (i in 1..9) for (j in 1..9) {
            val x = i / 10f; val y = j / 10f
            val (u, v) = Encaje.puntoAFoto(x, y, m)
            val (fu, fv) = fisica(x, y, m)
            assertTrue("$m ($x, $y) → ($u, $v), la física dice ($fu, $fv)", cerca(u, fu) && cerca(v, fv))
        }
    }

    @Test fun lasZonasCaenDondeDiceLaFisica() {
        val zonas = Proporcion.entries.mapNotNull { Encaje.zona(it, Plano.AUTO, null, false) } +
            listOf(Recorte(0.1f, 0.2f, 0.5f, 0.6f), Recorte(0.55f, 0.05f, 0.4f, 0.3f))
        for (m in montajes) for (z in zonas) {
            val f = Encaje.aFoto(z, m)
            assertTrue("$m $z → $f, la física dice ${fisica(z, m)}", igual(f, fisica(z, m)))
        }
    }

    @Test fun elCampoDeLaFotoEsElDeLaZonaClara() {
        // misma parte del mundo: el mismo trozo de la imagen y la misma forma (en horizontal, la forma girada: 9:16 → 16:9)
        for (m in montajes) for (p in Proporcion.entries) {
            val z = Encaje.zona(p, Plano.AUTO, null, false) ?: continue
            val f = Encaje.aFoto(z, m)
            assertTrue("$m ${p.nombre}: área", abs(f.area - z.area) < 0.01f)
            val (w, h) = if (Encaje.enHorizontal(m.orientacion)) 4000f to 3000f else 3000f to 4000f
            val forma = (f.ancho * w) / (f.alto * h)
            val esperada = if (Encaje.enHorizontal(m.orientacion)) 1f / p.relacion else p.relacion
            assertTrue("$m ${p.nombre}: $forma, quería $esperada", abs(forma / esperada - 1f) < 0.01f)
        }
        // el caso de las pruebas: 9:16 con el móvil en horizontal es una foto 16:9 apaisada
        val ancha = Encaje.aFoto(Encaje.zona(Proporcion.P9_16, Plano.AUTO, null, false)!!, Encaje.Montaje(90))
        assertTrue(abs((ancha.ancho * 4000) / (ancha.alto * 3000) - 16f / 9f) < 0.02f)
    }

    @Test fun idaYVuelta() {
        val r = Recorte(0.12f, 0.3f, 0.41f, 0.27f)
        for (m in montajes) assertTrue("$m", igual(Encaje.deFoto(Encaje.aFoto(r, m), m), r, 0.0001f))
    }

    @Test fun buscarFotoMandaYTambienSeGira() {
        val deBusqueda = Recorte(0.2f, 0.1f, 0.5f, 0.6f)
        val zona = Recorte(0f, 0.125f, 1f, 0.75f)
        for (m in montajes) assertEquals(Encaje.aFoto(deBusqueda, m), Encaje.recorteAlDisparar(deBusqueda, zona, m))
    }

    @Test fun laFotoGiraAlReves() {
        // girado a la izquierda (lo de arriba a la izquierda) = la foto va 270° respecto al visor; a la derecha, 90°
        assertEquals(0, Encaje.giroFotoDe(0))
        assertEquals(270, Encaje.giroFotoDe(90))
        assertEquals(180, Encaje.giroFotoDe(180))
        assertEquals(90, Encaje.giroFotoDe(270))
        assertEquals(listOf(0, 1, 2, 3), posturas.map { Encaje.rotacionDe(it) })
    }

    @Test fun elAnalisisRecortadoCaeEnSuSitio() {
        // un análisis 16:9 (1280 × 720, girado 90°) con el ViewPort de 3:4: CameraX recorta las puntas del búfer
        val zona = Encaje.zonaDeBufer(160, 0, 1120, 720, 1280, 720, 90)
        assertTrue("$zona", igual(zona, Recorte(0f, 0.125f, 1f, 0.75f), 0.001f))
        // una cara en el centro de la imagen entera sigue en el centro de la zona
        val cara = Encaje.deAnalisis(Recorte(0.45f, 0.45f, 0.1f, 0.1f), zona)
        assertTrue("$cara", cerca(cara.centroX, 0.5f, 0.001f) && cerca(cara.centroY, 0.5f, 0.001f))
        assertTrue(cerca(cara.alto, 0.1f / 0.75f, 0.001f))
        // con el análisis en 4:3 (lo normal) no cambia nada
        val entera = Encaje.zonaDeBufer(0, 0, 640, 480, 640, 480, 90)
        val r = Recorte(0.2f, 0.3f, 0.1f, 0.2f)
        assertEquals(r, Encaje.deAnalisis(r, entera))
    }
}
