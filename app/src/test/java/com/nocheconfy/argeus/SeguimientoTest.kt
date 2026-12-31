package com.nocheconfy.argeus

import com.nocheconfy.argeus.logica.Movimiento
import com.nocheconfy.argeus.logica.Seguimiento
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * El seguimiento de «Buscar foto»: el encuadre elegido tiene que quedarse pegado a la escena al mover el móvil. Una
 * escena dibujada aquí (manchas a varias escalas y rectángulos), una cámara de mentira que la mira como el análisis
 * (480 × 640, y la vista toma uno de cada 4 píxeles: 120 × 160), ruido de sensor y temblor de mano. Se compara con
 * sumar [Movimiento.estimar] fotograma a fotograma, que es lo de antes.
 */
class SeguimientoTest {
    private val w = 120
    private val h = 160
    private val k = 4

    private class Escena(val ancho: Int, val alto: Int, val luz: FloatArray) {
        fun en(x: Float, y: Float): Float {
            val xi = x.toInt().coerceIn(0, ancho - 2); val yi = y.toInt().coerceIn(0, alto - 2)
            val fx = x - xi; val fy = y - yi
            val a = luz[yi * ancho + xi]; val b = luz[yi * ancho + xi + 1]
            val c = luz[(yi + 1) * ancho + xi]; val d = luz[(yi + 1) * ancho + xi + 1]
            return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy
        }
    }

    private fun escena(semilla: Int, ancho: Int = 1000, alto: Int = 720): Escena {
        val r = Random(semilla)
        val luz = FloatArray(ancho * alto)
        for ((celda, peso) in listOf(96 to 0.45f, 32 to 0.3f, 11 to 0.17f, 4 to 0.08f)) {
            val gw = ancho / celda + 2; val gh = alto / celda + 2
            val g = FloatArray(gw * gh) { r.nextFloat() }
            for (y in 0 until alto) for (x in 0 until ancho) {
                val gx = x.toFloat() / celda; val gy = y.toFloat() / celda
                val xi = gx.toInt(); val yi = gy.toInt(); val fx = gx - xi; val fy = gy - yi
                val a = g[yi * gw + xi]; val b = g[yi * gw + xi + 1]; val c = g[(yi + 1) * gw + xi]; val d = g[(yi + 1) * gw + xi + 1]
                luz[y * ancho + x] += peso * ((a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy)
            }
        }
        repeat(25) {
            val x0 = r.nextInt(ancho - 60); val y0 = r.nextInt(alto - 60)
            val rw = 10 + r.nextInt(50); val rh = 10 + r.nextInt(50); val v = r.nextFloat()
            for (y in y0 until y0 + rh) for (x in x0 until x0 + rw) luz[y * ancho + x] = v
        }
        return Escena(ancho, alto, luz)
    }

    /** Lo que ve la vista con la esquina del análisis en (x0, y0): uno de cada 4 píxeles, con ruido. */
    private fun ver(e: Escena, x0: Float, y0: Float, r: Random): FloatArray = FloatArray(w * h) { i ->
        val x = i % w; val y = i / w
        val ruido = (r.nextFloat() + r.nextFloat() + r.nextFloat() - 1.5f) * 0.02f
        (e.en(x0 + k * x + 0.5f, y0 + k * y + 0.5f) + ruido).coerceIn(0f, 1f)
    }

    /** Temblor de mano (píxeles del análisis): un paseo que vuelve al centro. */
    private fun temblor(n: Int, r: Random, sigma: Float = 2f, theta: Float = 0.25f): Pair<FloatArray, FloatArray> {
        val x = FloatArray(n); val y = FloatArray(n)
        val s = sigma * sqrt(2 * theta)
        fun normal() = (r.nextFloat() + r.nextFloat() + r.nextFloat() + r.nextFloat() - 2f) * 1.732f
        for (i in 1 until n) { x[i] = x[i - 1] * (1 - theta) + s * normal(); y[i] = y[i - 1] * (1 - theta) + s * normal() }
        return x to y
    }

    private data class Error(val medio: Float, val maximo: Float)

    /** El error (en % del lado) de un encuadre que empieza en el centro, con la cámara moviéndose ([mx], [my]). */
    private fun seguir(e: Escena, mx: FloatArray, my: FloatArray, semilla: Int, paso: (FloatArray) -> Pair<Float, Float>): Error {
        val x0 = (e.ancho - w * k - (mx.max() + mx.min())) / 2f
        val y0 = (e.alto - h * k - (my.max() + my.min())) / 2f
        val r = Random(semilla)
        var cx = 0.5f; var cy = 0.5f
        var suma = 0f; var peor = 0f
        for (i in mx.indices) {
            val (dx, dy) = paso(ver(e, x0 + mx[i], y0 + my[i], r))
            cx += dx; cy += dy
            val err = max(abs(cx - (0.5f - mx[i] / (w * k))), abs(cy - (0.5f - my[i] / (h * k)))) * 100f
            suma += err; peor = max(peor, err)
        }
        return Error(suma / mx.size, peor)
    }

    private fun antes(): (FloatArray) -> Pair<Float, Float> {
        var previo: FloatArray? = null
        return { v -> val p = previo; previo = v; if (p == null) 0f to 0f else Movimiento.estimar(p, v, w, h) }
    }

    private fun ahora(): (FloatArray) -> Pair<Float, Float> {
        val s = Seguimiento()
        return { v -> s.paso(v, w, h) }
    }

    @Test fun elEncuadreSeQuedaPegadoALaEscena() {
        val n = 90
        val casos = listOf<Pair<String, (Int, FloatArray) -> FloatArray>>(
            "quieto, con temblor" to { _, t -> t },
            "paneo muy lento (medio píxel de la vista cada 4 fotogramas)" to { i, t -> t.also { it[i] += 0.5f * i } },
            "paneo medio" to { i, t -> t.also { it[i] += 4f * i } },
            "paneo rápido y para" to { i, t -> t.also { it[i] += 12f * min(i, 30) } },
        )
        val resumen = StringBuilder()
        var sumaAntes = 0f
        var sumaAhora = 0f
        for (semilla in 1..3) {
            val e = escena(semilla)
            for ((nombre, mover) in casos) {
                val (tx, ty) = temblor(n, Random(100 + semilla))
                val mx = tx.copyOf().also { for (i in 0 until n) mover(i, it) }
                val nuevo = seguir(e, mx, ty, 11 + semilla, ahora())
                val viejo = seguir(e, mx, ty, 11 + semilla, antes())
                sumaAntes += viejo.medio; sumaAhora += nuevo.medio
                resumen.appendLine("$nombre ($semilla): antes ${"%.2f".format(viejo.medio)} % (máx. ${"%.2f".format(viejo.maximo)} %), ahora ${"%.2f".format(nuevo.medio)} % (máx. ${"%.2f".format(nuevo.maximo)} %)")
                assertTrue("$nombre ($semilla): medio ${nuevo.medio} %\n$resumen", nuevo.medio < 0.4f)
                // nunca tan lejos como para decir «encaja» donde no es (el margen de «Buscar foto» es el 4,5 %)
                assertTrue("$nombre ($semilla): máximo ${nuevo.maximo} %\n$resumen", nuevo.maximo < 1f)
            }
        }
        println(resumen)
        // y bastante mejor que lo de antes, que iba perdiendo (lo lento se redondeaba a cero)
        assertTrue("antes ${sumaAntes / 12} %, ahora ${sumaAhora / 12} %\n$resumen", sumaAhora * 5 < sumaAntes)
    }

    @Test fun conUnSaltoDeEscenaNoSeVuelveLoco() {
        // la escena cambia de golpe (alguien pasa por delante, se tapa el objetivo): manda lo de siempre y la clave se
        // renueva; luego sigue bien
        val s = Seguimiento()
        val a = escena(5); val b = escena(6)
        val r = Random(3)
        var cx = 0f
        for (i in 0 until 20) cx += s.paso(ver(a, 200f + i, 40f, r), w, h).first
        val descuadresAntes = s.descuadres
        s.paso(ver(b, 200f, 40f, r), w, h)
        assertTrue("se nota el salto", s.descuadres > descuadresAntes)
        var cy = 0f
        for (i in 1..20) cy += s.paso(ver(b, 200f + 2f * i, 40f, r), w, h).first
        // 40 px del análisis = 10 px de la vista = 8,3 % del ancho, hacia la izquierda
        assertTrue("sigue: $cy", abs(cy - (-40f / (w * k))) < 0.01f)
    }
}
