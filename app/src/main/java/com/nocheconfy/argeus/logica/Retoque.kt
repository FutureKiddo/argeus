package com.nocheconfy.argeus.logica

import kotlin.math.max

/**
 * Borrar cosas pequeñas de una foto (un papel en el suelo, una mancha, un cable): pintas encima con el dedo y la zona
 * se rellena con lo que la rodea. Se hace en el móvil, sin internet: pirámide «empuja-tira» (rellena de lo grueso a lo
 * fino) y unas pasadas de difusión para que no se note el borde, más un poco de grano para que no quede plano.
 * Para cosas grandes no hace milagros: está pensado para lo pequeño.
 */
object Retoque {

    fun borrar(img: Imagen, mascara: BooleanArray, grano: Float = 0.015f, semilla: Int = 3): Imagen {
        require(mascara.size == img.pixeles.size)
        if (mascara.none { it }) return img.copia()
        val w = img.ancho
        val h = img.alto
        val canales = Array(3) { c -> FloatArray(w * h) { i -> ((img.pixeles[i] shr (16 - 8 * c)) and 0xFF) / 255f } }
        val peso = FloatArray(w * h) { if (mascara[it]) 0f else 1f }

        val relleno = Array(3) { c -> empujarTirar(canales[c], peso, w, h) }
        // la zona rellena, suavizada con sus vecinos (difusión solo dentro de la máscara, crecida un poco)
        val zona = crecer(mascara, w, h, 2)
        repeat(30) {
            for (c in 0 until 3) {
                val a = relleno[c]
                for (y in 1 until h - 1) for (x in 1 until w - 1) {
                    val i = y * w + x
                    if (!zona[i]) continue
                    a[i] = (a[i - 1] + a[i + 1] + a[i - w] + a[i + w]) / 4f
                }
            }
        }
        val out = img.copia()
        for (i in 0 until w * h) {
            if (!zona[i]) continue
            val n = (Mates.ruido(i % w, i / w, semilla) - 0.5f) * 2f * grano
            out.pixeles[i] = Color.deFloat(
                if (mascara[i]) relleno[0][i] + n else (relleno[0][i] + canales[0][i]) / 2f + n,
                if (mascara[i]) relleno[1][i] + n else (relleno[1][i] + canales[1][i]) / 2f + n,
                if (mascara[i]) relleno[2][i] + n else (relleno[2][i] + canales[2][i]) / 2f + n,
                Color.a(img.pixeles[i]),
            )
        }
        return out
    }

    /** Rellena los huecos (peso 0) de un canal con lo de alrededor, de lo grueso a lo fino. */
    private fun empujarTirar(valor: FloatArray, peso: FloatArray, w: Int, h: Int): FloatArray {
        if (w <= 1 && h <= 1) return valor.copyOf()
        // empujar: bajar a la mitad promediando con pesos
        val w2 = max(1, (w + 1) / 2)
        val h2 = max(1, (h + 1) / 2)
        val v2 = FloatArray(w2 * h2)
        val p2 = FloatArray(w2 * h2)
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            val j = (y / 2) * w2 + x / 2
            v2[j] += valor[i] * peso[i]
            p2[j] += peso[i]
        }
        for (j in v2.indices) if (p2[j] > 0f) v2[j] /= p2[j]
        val grueso = if (p2.all { it > 0f } || (w2 == 1 && h2 == 1)) v2 else empujarTirar(v2, p2.map { minOf(1f, it) }.toFloatArray(), w2, h2)
        // tirar: subir y rellenar donde falta (bilineal desde lo grueso)
        val out = FloatArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            val gx = ((x - 0.5f) / 2f).coerceIn(0f, (w2 - 1).toFloat())
            val gy = ((y - 0.5f) / 2f).coerceIn(0f, (h2 - 1).toFloat())
            val x0 = gx.toInt(); val y0 = gy.toInt()
            val x1 = minOf(w2 - 1, x0 + 1); val y1 = minOf(h2 - 1, y0 + 1)
            val fx = gx - x0; val fy = gy - y0
            val g = Mates.lerp(Mates.lerp(grueso[y0 * w2 + x0], grueso[y0 * w2 + x1], fx), Mates.lerp(grueso[y1 * w2 + x0], grueso[y1 * w2 + x1], fx), fy)
            val p = peso[i].coerceIn(0f, 1f)
            out[i] = valor[i] * p + g * (1f - p)
        }
        return out
    }

    private fun crecer(m: BooleanArray, w: Int, h: Int, r: Int): BooleanArray {
        var a = m
        repeat(r) {
            val b = a.copyOf()
            for (y in 0 until h) for (x in 0 until w) {
                if (!a[y * w + x]) continue
                if (x > 0) b[y * w + x - 1] = true
                if (x < w - 1) b[y * w + x + 1] = true
                if (y > 0) b[(y - 1) * w + x] = true
                if (y < h - 1) b[(y + 1) * w + x] = true
            }
            a = b
        }
        return a
    }

    /** Un trazo de pincel (puntos en píxeles) a máscara. */
    fun pincel(w: Int, h: Int, puntos: List<Pair<Float, Float>>, radio: Float): BooleanArray {
        val m = BooleanArray(w * h)
        val r2 = radio * radio
        var previo: Pair<Float, Float>? = null
        fun punto(cx: Float, cy: Float) {
            val x0 = max(0, (cx - radio).toInt()); val x1 = minOf(w - 1, (cx + radio).toInt())
            val y0 = max(0, (cy - radio).toInt()); val y1 = minOf(h - 1, (cy + radio).toInt())
            for (y in y0..y1) for (x in x0..x1) if ((x - cx) * (x - cx) + (y - cy) * (y - cy) <= r2) m[y * w + x] = true
        }
        for (p in puntos) {
            val ant = previo
            if (ant == null) punto(p.first, p.second)
            else {
                // rellenar entre puntos para que el trazo no salga a saltos
                val d = kotlin.math.hypot(p.first - ant.first, p.second - ant.second)
                val pasos = max(1, (d / (radio / 2f)).toInt())
                for (k in 0..pasos) punto(Mates.lerp(ant.first, p.first, k / pasos.toFloat()), Mates.lerp(ant.second, p.second, k / pasos.toFloat()))
            }
            previo = p
        }
        return m
    }
}
