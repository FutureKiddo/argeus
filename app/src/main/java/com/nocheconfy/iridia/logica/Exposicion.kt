package com.nocheconfy.iridia.logica

import kotlin.math.ln

/** Medir la luz de lo que ve la cámara: histograma, zonas quemadas o empastadas, contraluz y cuánto corregir. */
object Exposicion {
    data class Medida(
        val histograma: IntArray,
        val media: Float,
        val p2: Float,
        val p98: Float,
        /** Parte de la imagen casi blanca (0..1). */
        val quemado: Float,
        /** Parte casi negra (0..1). */
        val empastado: Float,
    ) {
        override fun equals(other: Any?) = other is Medida && histograma.contentEquals(other.histograma)
        override fun hashCode() = histograma.contentHashCode()
    }

    /** De las lumas (0..1) de una imagen pequeña (el plano Y de la cámara reducido, por ejemplo). */
    fun medir(lumas: FloatArray): Medida {
        val h = IntArray(256)
        var suma = 0.0
        for (l in lumas) {
            val i = (l.coerceIn(0f, 1f) * 255f).toInt()
            h[i]++
            suma += l
        }
        val n = lumas.size.coerceAtLeast(1)
        fun percentil(p: Float): Float {
            val objetivo = (n * p).toInt()
            var acc = 0
            for (i in 0 until 256) {
                acc += h[i]
                if (acc > objetivo) return i / 255f
            }
            return 1f
        }
        val quemado = (250..255).sumOf { h[it] }.toFloat() / n
        val empastado = (0..5).sumOf { h[it] }.toFloat() / n
        return Medida(h, (suma / n).toFloat(), percentil(0.02f), percentil(0.98f), quemado, empastado)
    }

    /** La cara está mucho más oscura que el resto: contraluz. */
    fun contraluz(luzCara: Float, m: Medida) = m.media > 0.35f && luzCara < m.media * 0.55f

    /**
     * Cuántos pasos corregir (−2..2) para dejar la imagen (o la cara, si la hay) en un gris medio, sin quemar luces.
     */
    fun correccion(m: Medida, luzCara: Float? = null): Float {
        val referencia = (luzCara ?: m.media).coerceAtLeast(0.01f)
        val objetivo = if (luzCara != null) 0.5f else 0.45f
        var ev = (ln(objetivo / referencia) / ln(2f))
        // si ya se queman luces, no subir; si hay mucho negro puro, no bajar
        if (ev > 0 && m.quemado > 0.05f) ev = ev.coerceAtMost(0f)
        if (ev < 0 && m.empastado > 0.15f) ev = ev.coerceAtLeast(0f)
        // margen muerto para que el mando no se mueva por nada
        if (kotlin.math.abs(ev) < 0.15f) ev = 0f
        return ev.coerceIn(-2f, 2f)
    }
}
