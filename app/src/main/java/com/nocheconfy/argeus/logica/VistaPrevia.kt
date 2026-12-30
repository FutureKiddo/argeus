package com.nocheconfy.argeus.logica

import kotlin.math.abs

/**
 * El look en directo, en el visor: la cámara no puede pasar cada fotograma por la tabla 3D entera, pero sí por una
 * matriz de color (la que usa Android para teñir una vista). Esta es la mejor matriz que imita la tabla de ese look:
 * mínimos cuadrados sobre una rejilla de 9×9×9 colores. El revelado final sigue usando la tabla de verdad.
 */
object VistaPrevia {

    /** Matriz 4×5 al estilo de android.graphics.ColorMatrix (la columna de suma va en 0..255). */
    fun matriz(a: Ajustes, n: Int = 9): FloatArray {
        val lut = Lut3D.desde(a, n)
        val xtx = Array(4) { DoubleArray(4) }
        val xty = Array(3) { DoubleArray(4) }
        val x = DoubleArray(4)
        for (ib in 0 until n) for (ig in 0 until n) for (ir in 0 until n) {
            x[0] = ir / (n - 1.0); x[1] = ig / (n - 1.0); x[2] = ib / (n - 1.0); x[3] = 1.0
            // los medios tonos pesan más que los extremos (es donde está casi todo en una foto)
            val peso = 1.0 + 2.0 * (1.0 - abs((x[0] + x[1] + x[2]) / 3.0 - 0.5) * 2.0)
            val base = ((ib * n + ig) * n + ir) * 3
            for (i in 0..3) {
                for (j in 0..3) xtx[i][j] += peso * x[i] * x[j]
                for (k in 0..2) xty[k][i] += peso * x[i] * lut.datos[base + k]
            }
        }
        val m = FloatArray(20)
        for (k in 0..2) {
            val c = resolver(xtx, xty[k])
            m[k * 5 + 0] = c[0].toFloat()
            m[k * 5 + 1] = c[1].toFloat()
            m[k * 5 + 2] = c[2].toFloat()
            m[k * 5 + 3] = 0f
            m[k * 5 + 4] = (c[3] * 255.0).toFloat()
        }
        m[18] = 1f
        return m
    }

    /** La matriz de un look con su intensidad y los ajustes que se añadan encima (el blanco de los mandos, por ejemplo). */
    fun matriz(p: Pelicula, intensidad: Float = 1f, extra: Ajustes = Ajustes()): FloatArray = matriz(p.ajustes.por(intensidad) + extra)

    /** Aplica la matriz a un color (para las pruebas y para pintar muestras). */
    fun aplicar(m: FloatArray, c: Int): Int {
        val r = Color.r(c).toFloat(); val g = Color.g(c).toFloat(); val b = Color.b(c).toFloat()
        fun canal(k: Int) = (m[k * 5] * r + m[k * 5 + 1] * g + m[k * 5 + 2] * b + m[k * 5 + 4]).toInt().coerceIn(0, 255)
        return Color.argb(Color.a(c), canal(0), canal(1), canal(2))
    }

    /** Gauss con pivote parcial para un sistema 4×4 (copia: no toca los datos). */
    private fun resolver(a0: Array<DoubleArray>, b0: DoubleArray): DoubleArray {
        val n = b0.size
        val a = Array(n) { a0[it].copyOf() }
        val b = b0.copyOf()
        for (col in 0 until n) {
            var piv = col
            for (f in col + 1 until n) if (abs(a[f][col]) > abs(a[piv][col])) piv = f
            if (piv != col) { val t = a[piv]; a[piv] = a[col]; a[col] = t; val tb = b[piv]; b[piv] = b[col]; b[col] = tb }
            val d = a[col][col].takeIf { abs(it) > 1e-12 } ?: continue
            for (f in col + 1 until n) {
                val k = a[f][col] / d
                for (c in col until n) a[f][c] -= k * a[col][c]
                b[f] -= k * b[col]
            }
        }
        val x = DoubleArray(n)
        for (f in n - 1 downTo 0) {
            var s = b[f]
            for (c in f + 1 until n) s -= a[f][c] * x[c]
            x[f] = if (abs(a[f][f]) > 1e-12) s / a[f][f] else 0.0
        }
        return x
    }
}
