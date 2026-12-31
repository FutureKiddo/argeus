package com.nocheconfy.argeus

import com.nocheconfy.argeus.logica.FiltroGravedad
import com.nocheconfy.argeus.logica.Horizonte
import com.nocheconfy.argeus.logica.NivelEnVivo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * El nivel con secuencias de sensor de mentira (50 muestras por segundo, como SENSOR_DELAY_GAME): recto, torcido,
 * en horizontal, boca abajo, tumbado en la mesa y vuelta, ruido cerca de plano y sin sensor de gravedad.
 */
class NivelTest {
    private val g0 = 9.81f
    private val paso = 20L // ms

    /** La gravedad con el móvil girado [giro] grados a la izquierda y echado [tumbado] grados hacia atrás (90 = en la mesa). */
    private fun gravedad(giro: Float, tumbado: Float = 0f): FloatArray {
        val a = Math.toRadians(giro.toDouble()); val t = Math.toRadians(tumbado.toDouble())
        return floatArrayOf((g0 * sin(a) * cos(t)).toFloat(), (g0 * cos(a) * cos(t)).toFloat(), (g0 * sin(t)).toFloat())
    }

    private fun Horizonte.dar(v: FloatArray, veces: Int = 1) = repeat(veces) { actualizar(v[0], v[1], v[2]) }

    /** Cuántas muestras hasta que el nivel marca [giro] con menos de medio grado de error. */
    private fun Horizonte.muestrasHasta(giro: Float, v: FloatArray, maximo: Int = 200): Int {
        for (i in 1..maximo) { dar(v); if (valido && abs(this.giro - giro) < 0.5f) return i }
        return Int.MAX_VALUE
    }

    @Test fun recto() {
        val h = Horizonte()
        h.dar(gravedad(0f), 10)
        assertTrue(h.valido); assertTrue(h.nivelado)
        assertEquals(0, h.orientacion)
        assertEquals(0f, h.giro, 0.05f)
    }

    @Test fun torcidoTresOchoYVeinteGrados() {
        for (grados in listOf(3f, 8f, 20f, -3f, -8f, -20f)) {
            val h = Horizonte()
            h.dar(gravedad(0f), 25)
            val n = h.muestrasHasta(grados, gravedad(grados))
            assertTrue("$grados°: $n muestras", n * paso <= 300)
            h.dar(gravedad(grados), 25)
            assertEquals("$grados°", grados, h.giro, 0.2f)
            assertFalse(h.nivelado)
            assertEquals(0, h.orientacion)
        }
    }

    @Test fun enHorizontalYBocaAbajo() {
        val casos = mapOf(90f to 90, 94f to 90, -90f to 270, -86f to 270, 180f to 180, 177f to 180)
        for ((a, o) in casos) {
            val h = Horizonte()
            h.dar(gravedad(a), 30)
            assertEquals("$a°", o, h.orientacion)
            val esperado = when (o) { 90 -> a - 90f; 270 -> a + 90f; 180 -> a - 180f; else -> a }
            assertEquals("$a°: desviación", esperado, h.giro, 0.2f)
        }
        // de vertical a horizontal: no cambia a los 45° justos (no parpadea al girar), sí pasados los 55°
        val h = Horizonte()
        h.dar(gravedad(0f), 10)
        h.dar(gravedad(50f), 10)
        assertEquals(0, h.orientacion)
        h.dar(gravedad(60f), 1)
        assertEquals(90, h.orientacion)
        h.dar(gravedad(40f), 10)
        assertEquals("de vuelta, con margen", 90, h.orientacion)
    }

    @Test fun tumbadoEnLaMesaYVueltaSinElAnguloDeAntes() {
        val h = Horizonte()
        h.dar(gravedad(20f), 30)
        assertEquals(20f, h.giro, 0.3f)
        // se echa en la mesa (mirando al suelo con la cámara de atrás)
        for (t in 0..90 step 10) h.dar(gravedad(20f, t.toFloat()))
        h.dar(gravedad(20f, 90f), 25)
        assertFalse(h.valido); assertFalse(h.nivelado)
        assertEquals(Horizonte.Mirando.ABAJO, h.mirando)
        // se levanta recto en 0,2 s: en cuanto hay horizonte, marca lo de ahora (nunca los 20° de antes)
        var vistos = 0
        var desdeValido = -1
        for ((i, t) in (90 downTo 0 step 9).withIndex()) {
            h.dar(gravedad(2f, t.toFloat()))
            if (h.valido) {
                if (desdeValido < 0) desdeValido = i
                assertTrue("con ${90 - t}° levantado marca ${h.giro}", abs(h.giro - 2f) < 3f)
                vistos++
            }
        }
        val resto = h.muestrasHasta(2f, gravedad(2f))
        val total = (11 - desdeValido + resto) * paso
        assertTrue("se recupera en $total ms", total < 500)
        assertTrue(vistos > 0)
        assertEquals(Horizonte.Mirando.DELANTE, h.mirando)
    }

    @Test fun mirandoAlCielo() {
        val h = Horizonte()
        h.dar(gravedad(0f, -85f), 5)
        assertFalse(h.valido)
        assertEquals(Horizonte.Mirando.ARRIBA, h.mirando)
    }

    @Test fun elRuidoCercaDePlanoNoParpadea() {
        // la gravedad en el plano de la pantalla baila entre 3,05 y 3,45 m/s²: entre los dos umbrales, no cambia nunca
        val rnd = Random(3)
        for (empieza in listOf(30f, 85f)) {
            val h = Horizonte()
            h.dar(gravedad(0f, empieza), 5)
            val antes = h.valido
            var cambios = 0
            var era = h.valido
            repeat(300) {
                val enPlano = 3.05f + rnd.nextFloat() * 0.4f
                val z = kotlin.math.sqrt(g0 * g0 - enPlano * enPlano)
                h.actualizar(enPlano * 0.1f, enPlano * 0.995f, z)
                if (h.valido != era) { cambios++; era = h.valido }
            }
            assertEquals("empezando ${if (antes) "válido" else "sin horizonte"}", 0, cambios)
        }
    }

    @Test fun sinSensorDeGravedadConElAcelerometro() {
        // el acelerómetro lleva el temblor de la mano (±0,4 m/s² en cada eje) y un golpe; con el paso bajo, el nivel
        // marca 4°, se está quieto y, tras el golpe, vuelve en menos de 0,8 s (con el sensor de gravedad no hay golpes)
        val rnd = Random(11)
        val f = FiltroGravedad()
        val h = Horizonte()
        val g = gravedad(4f)
        var quieto = 0f
        var ultimoFuera = -1
        val todas = mutableListOf<Float>()
        repeat(200) { i ->
            val golpe = if (i == 90) 5f else 0f
            val v = f.filtrar(g[0] + golpe + rnd.nextFloat() * 0.8f - 0.4f, g[1] + rnd.nextFloat() * 0.8f - 0.4f, g[2] + rnd.nextFloat() * 0.8f - 0.4f)
            h.actualizar(v[0], v[1], v[2])
            if (i in 50 until 90) quieto = maxOf(quieto, abs(h.giro - 4f))
            if (i >= 90 && abs(h.giro - 4f) > 1f) ultimoFuera = i
            if (i >= 50) todas += h.giro
        }
        assertTrue("quieto, se aparta $quieto°", quieto < 1f)
        assertTrue("tras el golpe vuelve en ${(ultimoFuera - 90) * paso} ms", (ultimoFuera - 90) * paso < 800)
        assertTrue("la media ${todas.average()}", abs(todas.average() - 4.0) < 0.4)
        // y al girarlo de verdad, llega: más despacio que con el sensor de gravedad (el paso bajo tarda), en menos de
        // 0,7 s (solo los móviles sin sensor de gravedad, casi ninguno, van por aquí)
        val otra = gravedad(15f)
        var n = 0
        while (n < 100) { val v = f.filtrar(otra[0], otra[1], otra[2]); h.actualizar(v[0], v[1], v[2]); n++; if (abs(h.giro - 15f) < 1f) break }
        assertTrue("$n muestras", n * paso < 700)
    }

    @Test fun enVivoUnasTreintaVecesPorSegundo() {
        // el sensor manda 200 muestras por segundo y el móvil gira despacio: a la pantalla salen unas 30
        val n = NivelEnVivo()
        var salen = 0
        for (i in 0 until 200) {
            val g = gravedad(3f + i * 0.05f)
            if (n.muestra(g[0], g[1], g[2], i * 5L) != null) salen++
        }
        assertTrue("salen $salen", salen in 25..40)
        // pero un cambio de estado (tumbarlo) sale enseguida, sin esperar su turno
        val plano = gravedad(0f, 90f)
        val l = n.muestra(plano[0], plano[1], plano[2], 1001L)
        assertNotNull(l)
        assertFalse(l!!.valido)
    }

    @Test fun calibrar() {
        // un móvil cuyo sensor marca 1,5° con el móvil recto
        val h = Horizonte()
        h.dar(gravedad(1.5f), 30)
        assertFalse(h.nivelado)
        assertEquals(1.5f, h.calibrar()!!, 0.1f)
        h.dar(gravedad(1.5f), 5)
        assertTrue(h.nivelado)
        assertEquals(0f, h.giro, 0.1f)
        h.dar(gravedad(4.5f), 30)
        assertEquals(3f, h.giro, 0.2f)
        // torcido de verdad no se calibra
        val otro = Horizonte()
        otro.dar(gravedad(10f), 30)
        assertNull(otro.calibrar())
    }
}
