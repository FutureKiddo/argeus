package com.nocheconfy.iridia.logica

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Una imagen en memoria: píxeles ARGB de 8 bits fila a fila (como los da Bitmap.getPixels).
 * La lógica de Iridia trabaja con esto para no depender de Android y poder probarse en el PC.
 */
class Imagen(val ancho: Int, val alto: Int, val pixeles: IntArray = IntArray(ancho * alto)) {
    init {
        require(ancho > 0 && alto > 0) { "Imagen vacía" }
        require(pixeles.size == ancho * alto) { "Faltan o sobran píxeles" }
    }

    operator fun get(x: Int, y: Int): Int = pixeles[y * ancho + x]
    operator fun set(x: Int, y: Int, c: Int) {
        pixeles[y * ancho + x] = c
    }

    fun copia() = Imagen(ancho, alto, pixeles.copyOf())

    /** Un trozo (en píxeles). */
    fun recorte(x: Int, y: Int, w: Int, h: Int): Imagen {
        val r = Imagen(w, h)
        for (j in 0 until h) System.arraycopy(pixeles, (y + j) * ancho + x, r.pixeles, j * w, w)
        return r
    }

    /** Más pequeña (vecino más cercano): para análisis rápidos, no para guardar. */
    fun reducida(maxLado: Int): Imagen {
        val k = max(ancho, alto).toFloat() / maxLado
        if (k <= 1f) return copia()
        val w = max(1, (ancho / k).toInt())
        val h = max(1, (alto / k).toInt())
        val r = Imagen(w, h)
        for (y in 0 until h) for (x in 0 until w) r[x, y] = this[min(ancho - 1, (x * k).toInt()), min(alto - 1, (y * k).toInt())]
        return r
    }

    /** La luz de cada píxel (0..1). */
    fun lumas(): FloatArray = FloatArray(pixeles.size) { Color.luma(pixeles[it]) }

    companion object {
        fun llena(ancho: Int, alto: Int, color: Int) = Imagen(ancho, alto, IntArray(ancho * alto) { color })
    }
}

/** Cuentas de color: de 8 bits a 0..1 y vuelta, sRGB ↔ lineal, HSL y luz percibida. */
object Color {
    fun a(c: Int) = (c ushr 24) and 0xFF
    fun r(c: Int) = (c shr 16) and 0xFF
    fun g(c: Int) = (c shr 8) and 0xFF
    fun b(c: Int) = c and 0xFF

    fun argb(a: Int, r: Int, g: Int, b: Int) = (a shl 24) or (r shl 16) or (g shl 8) or b
    fun rgb(r: Int, g: Int, b: Int) = argb(255, r, g, b)

    /** De 0..1 a un byte, redondeando y sin salirse. */
    fun byte(v: Float): Int = (v * 255f + 0.5f).toInt().coerceIn(0, 255)

    fun deFloat(r: Float, g: Float, b: Float, a: Int = 255) = argb(a, byte(r), byte(g), byte(b))

    /** Luz percibida (Rec. 709 sobre los valores tal cual, 0..1). */
    fun luma(c: Int) = (0.2126f * r(c) + 0.7152f * g(c) + 0.0722f * b(c)) / 255f
    fun luma(r: Float, g: Float, b: Float) = 0.2126f * r + 0.7152f * g + 0.0722f * b

    private val aLinealTabla = FloatArray(256) { aLineal(it / 255f) }

    fun aLineal(v: Float): Float = if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
    fun aLineal8(v: Int): Float = aLinealTabla[v]
    fun aSrgb(v: Float): Float {
        val x = v.coerceIn(0f, 1f)
        return if (x <= 0.0031308f) x * 12.92f else 1.055f * x.pow(1f / 2.4f) - 0.055f
    }

    /** RGB (0..1) → HSL: tono 0..360, saturación y luz 0..1. */
    fun aHsl(r: Float, g: Float, b: Float, fuera: FloatArray) {
        val mx = max(r, max(g, b))
        val mn = min(r, min(g, b))
        val l = (mx + mn) / 2f
        if (mx == mn) {
            fuera[0] = 0f; fuera[1] = 0f; fuera[2] = l
            return
        }
        val d = mx - mn
        val s = if (l > 0.5f) d / (2f - mx - mn) else d / (mx + mn)
        var h = when (mx) {
            r -> (g - b) / d + (if (g < b) 6f else 0f)
            g -> (b - r) / d + 2f
            else -> (r - g) / d + 4f
        }
        h *= 60f
        fuera[0] = h; fuera[1] = s; fuera[2] = l
    }

    /** HSL → RGB (0..1). */
    fun deHsl(h: Float, s: Float, l: Float, fuera: FloatArray) {
        if (s <= 0f) {
            fuera[0] = l; fuera[1] = l; fuera[2] = l
            return
        }
        val q = if (l < 0.5f) l * (1f + s) else l + s - l * s
        val p = 2f * l - q
        val hh = ((h % 360f) + 360f) % 360f / 360f
        fuera[0] = tono(p, q, hh + 1f / 3f)
        fuera[1] = tono(p, q, hh)
        fuera[2] = tono(p, q, hh - 1f / 3f)
    }

    private fun tono(p: Float, q: Float, t0: Float): Float {
        var t = t0
        if (t < 0f) t += 1f
        if (t > 1f) t -= 1f
        return when {
            t < 1f / 6f -> p + (q - p) * 6f * t
            t < 1f / 2f -> q
            t < 2f / 3f -> p + (q - p) * (2f / 3f - t) * 6f
            else -> p
        }
    }

    /** Un color de texto «#RRGGBB» (para los colores de los looks y el virado). */
    fun hex(t: String): Int {
        val s = t.removePrefix("#")
        require(s.length == 6) { "Color «$t» mal escrito" }
        return (0xFF shl 24) or s.toInt(16)
    }
}

/** Funciones pequeñas que se usan en todas partes. */
object Mates {
    fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
    fun suave(borde0: Float, borde1: Float, x: Float): Float {
        val t = ((x - borde0) / (borde1 - borde0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** Ruido determinista 0..1 para (x, y, semilla): el grano sale igual cada vez que se revela. */
    fun ruido(x: Int, y: Int, semilla: Int): Float {
        var h = x * 374761393 + y * 668265263 + semilla * 1274126177
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0xFFFFFF) / 16777215f
    }

    /** Desenfoque de caja separable de una capa (tres pasadas ≈ gaussiano). */
    fun desenfocar(capa: FloatArray, ancho: Int, alto: Int, radio: Int, pasadas: Int = 3): FloatArray {
        if (radio <= 0) return capa.copyOf()
        var a = capa.copyOf()
        var b = FloatArray(capa.size)
        repeat(pasadas) {
            cajaH(a, b, ancho, alto, radio)
            cajaV(b, a, ancho, alto, radio)
        }
        return a
    }

    private fun cajaH(de: FloatArray, a: FloatArray, w: Int, h: Int, r: Int) {
        val n = 2 * r + 1
        for (y in 0 until h) {
            val f = y * w
            var suma = 0f
            for (i in -r..r) suma += de[f + i.coerceIn(0, w - 1)]
            for (x in 0 until w) {
                a[f + x] = suma / n
                suma += de[f + (x + r + 1).coerceAtMost(w - 1)] - de[f + (x - r).coerceAtLeast(0)]
            }
        }
    }

    private fun cajaV(de: FloatArray, a: FloatArray, w: Int, h: Int, r: Int) {
        val n = 2 * r + 1
        for (x in 0 until w) {
            var suma = 0f
            for (i in -r..r) suma += de[i.coerceIn(0, h - 1) * w + x]
            for (y in 0 until h) {
                a[y * w + x] = suma / n
                suma += de[(y + r + 1).coerceAtMost(h - 1) * w + x] - de[(y - r).coerceAtLeast(0) * w + x]
            }
        }
    }
}
