package com.nocheconfy.iridia.logica

/** Las rejillas para componer (como las de las cámaras de cine). */
enum class Rejilla(val nombre: String) {
    TERCIOS("Tercios"), AUREA("Áurea"), CUATRO("4 × 4"), DIAGONALES("Diagonales"), CRUZ("Centro"),
    ;

    /** Las líneas de la rejilla en 0..1 del visor: (x0, y0, x1, y1). */
    fun lineas(): List<FloatArray> = when (this) {
        TERCIOS -> verticales(1 / 3f, 2 / 3f) + horizontales(1 / 3f, 2 / 3f)
        AUREA -> verticales(0.382f, 0.618f) + horizontales(0.382f, 0.618f)
        CUATRO -> verticales(0.25f, 0.5f, 0.75f) + horizontales(0.25f, 0.5f, 0.75f)
        DIAGONALES -> listOf(floatArrayOf(0f, 0f, 1f, 1f), floatArrayOf(1f, 0f, 0f, 1f)) + verticales(1 / 3f, 2 / 3f) + horizontales(1 / 3f, 2 / 3f)
        CRUZ -> listOf(floatArrayOf(0.46f, 0.5f, 0.54f, 0.5f), floatArrayOf(0.5f, 0.47f, 0.5f, 0.53f))
    }

    private fun verticales(vararg x: Float) = x.map { floatArrayOf(it, 0f, it, 1f) }
    private fun horizontales(vararg y: Float) = y.map { floatArrayOf(0f, it, 1f, it) }
}

/**
 * Las ayudas de la pantalla Pro, como en las apps de cine: cebras donde se queman las luces, el enfoque resaltado en
 * los bordes nítidos y el color falso (cada tono de luz en un color, para medir la exposición a ojo).
 */
data class Ayudas(
    val cebras: Boolean = false,
    /** Desde qué luz salen las cebras (0..1; 0,95 = casi blanco). */
    val umbralCebras: Float = 0.95f,
    val picos: Boolean = false,
    val falso: Boolean = false,
) {
    val alguna get() = cebras || picos || falso

    companion object {
        /**
         * El color falso de cada luz (0..1), como en los monitores de cine: morado = negro sin detalle, azul = sombras,
         * verde = el gris medio, rosa = la piel bien expuesta, amarillo = casi quemado, rojo = quemado; el resto en gris.
         */
        fun colorFalso(luz: Float): Int = when {
            luz < 0.02f -> Color.rgb(110, 40, 160)
            luz < 0.10f -> Color.rgb(40, 90, 210)
            luz in 0.38f..0.45f -> Color.rgb(70, 190, 90)
            luz in 0.56f..0.64f -> Color.rgb(240, 150, 170)
            luz > 0.99f -> Color.rgb(230, 40, 40)
            luz > 0.94f -> Color.rgb(245, 220, 60)
            else -> { val g = (luz * 255f).toInt().coerceIn(0, 255); Color.rgb(g, g, g) }
        }
    }
}

/** La tabla de color 3D en una tira de n·n × n píxeles (para la GPU): x = rojo + azul·n, y = verde. */
fun Lut3D.enTira(): IntArray {
    val px = IntArray(n * n * n)
    for (ib in 0 until n) for (ig in 0 until n) for (ir in 0 until n) {
        val k = ((ib * n + ig) * n + ir) * 3
        px[ig * (n * n) + ib * n + ir] = Color.deFloat(datos[k].coerceIn(0f, 1f), datos[k + 1].coerceIn(0f, 1f), datos[k + 2].coerceIn(0f, 1f))
    }
    return px
}
