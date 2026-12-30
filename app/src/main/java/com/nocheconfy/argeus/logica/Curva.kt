package com.nocheconfy.argeus.logica

import kotlin.math.sqrt

/** Un punto de una curva de tonos: entra x, sale y (los dos 0..1). */
data class PuntoCurva(val x: Float, val y: Float)

/**
 * Una curva de tonos como las del editor: pasas por los puntos que pones, sin ondas raras (interpolación cúbica
 * monótona de Fritsch-Carlson: si los puntos suben, la curva no baja entre ellos).
 */
class Curva(puntos: List<PuntoCurva>) {
    val puntos: List<PuntoCurva> = normalizar(puntos)
    private val tabla = FloatArray(TAM)

    init {
        val p = this.puntos
        val n = p.size
        val pend = FloatArray(n - 1) { (p[it + 1].y - p[it].y) / (p[it + 1].x - p[it].x) }
        val m = FloatArray(n)
        m[0] = pend[0]
        m[n - 1] = pend[n - 2]
        for (i in 1 until n - 1) m[i] = if (pend[i - 1] * pend[i] <= 0f) 0f else (pend[i - 1] + pend[i]) / 2f
        for (i in 0 until n - 1) {
            if (pend[i] == 0f) {
                m[i] = 0f; m[i + 1] = 0f
                continue
            }
            val a = m[i] / pend[i]
            val b = m[i + 1] / pend[i]
            val s = a * a + b * b
            if (s > 9f) {
                val t = 3f / sqrt(s)
                m[i] = t * a * pend[i]
                m[i + 1] = t * b * pend[i]
            }
        }
        var tramo = 0
        for (k in 0 until TAM) {
            val x = k / (TAM - 1f)
            tabla[k] = when {
                x <= p[0].x -> p[0].y
                x >= p[n - 1].x -> p[n - 1].y
                else -> {
                    while (tramo < n - 2 && x > p[tramo + 1].x) tramo++
                    val h = p[tramo + 1].x - p[tramo].x
                    val t = (x - p[tramo].x) / h
                    val t2 = t * t
                    val t3 = t2 * t
                    (2 * t3 - 3 * t2 + 1) * p[tramo].y + (t3 - 2 * t2 + t) * h * m[tramo] +
                        (-2 * t3 + 3 * t2) * p[tramo + 1].y + (t3 - t2) * h * m[tramo + 1]
                }
            }.coerceIn(0f, 1f)
        }
    }

    /** El valor de la curva en x (0..1), interpolando la tabla. */
    operator fun invoke(x: Float): Float {
        val f = x.coerceIn(0f, 1f) * (TAM - 1)
        val i = f.toInt().coerceAtMost(TAM - 2)
        val t = f - i
        return tabla[i] + (tabla[i + 1] - tabla[i]) * t
    }

    val esRecta: Boolean get() = puntos.all { kotlin.math.abs(it.x - it.y) < 1e-4f }

    /** A medio camino hacia la recta (para la intensidad de un look). */
    fun hacia(recta: Float): Curva = Curva(puntos.map { PuntoCurva(it.x, Mates.lerp(it.x, it.y, recta)) })

    companion object {
        private const val TAM = 1024
        val RECTA = Curva(listOf(PuntoCurva(0f, 0f), PuntoCurva(1f, 1f)))

        private fun normalizar(puntos: List<PuntoCurva>): List<PuntoCurva> {
            val orden = puntos.map { PuntoCurva(it.x.coerceIn(0f, 1f), it.y.coerceIn(0f, 1f)) }
                .sortedBy { it.x }
                .distinctBy { (it.x * 10000).toInt() }
            return when (orden.size) {
                0 -> listOf(PuntoCurva(0f, 0f), PuntoCurva(1f, 1f))
                // un punto solo: con las esquinas (las suyas mandan si caen en el mismo sitio)
                1 -> (orden + listOf(PuntoCurva(0f, 0f), PuntoCurva(1f, 1f))).sortedBy { it.x }.distinctBy { (it.x * 10000).toInt() }
                else -> orden
            }
        }

        /** Curva en «S» para contraste suave: fuerza 0..1. */
        fun ese(fuerza: Float) = Curva(
            listOf(
                PuntoCurva(0f, 0f),
                PuntoCurva(0.25f, 0.25f - 0.07f * fuerza),
                PuntoCurva(0.75f, 0.75f + 0.07f * fuerza),
                PuntoCurva(1f, 1f),
            ),
        )
    }
}

/** Las curvas del editor: la general y una por canal. */
data class Curvas(
    val general: List<PuntoCurva> = RECTA,
    val rojo: List<PuntoCurva> = RECTA,
    val verde: List<PuntoCurva> = RECTA,
    val azul: List<PuntoCurva> = RECTA,
) {
    fun compiladas() = Compiladas(Curva(general), Curva(rojo), Curva(verde), Curva(azul))

    class Compiladas(val general: Curva, val rojo: Curva, val verde: Curva, val azul: Curva) {
        val nada = general.esRecta && rojo.esRecta && verde.esRecta && azul.esRecta
    }

    fun hacia(t: Float): Curvas {
        fun mezcla(p: List<PuntoCurva>) = p.map { PuntoCurva(it.x, Mates.lerp(it.x, it.y, t)) }
        return Curvas(mezcla(general), mezcla(rojo), mezcla(verde), mezcla(azul))
    }

    companion object {
        val RECTA = listOf(PuntoCurva(0f, 0f), PuntoCurva(1f, 1f))
    }
}
