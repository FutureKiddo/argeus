package com.nocheconfy.argeus.ui.demo

import com.nocheconfy.argeus.logica.Color
import com.nocheconfy.argeus.logica.Imagen
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Las «fotos» del modo demostración: escenas pintadas aquí, píxel a píxel (nada de fotos de nadie). Sirven para las
 * capturas, las pruebas y para enseñar la app sin cámara. Por ellas pasa el revelado de verdad, así que los looks,
 * los marcos y el recorte se ven como en una foto real.
 */
object Escenas {
    enum class Escena(val nombre: String) {
        VENTANA("Ventana de noche"), PLAYA("Playa"), CIUDAD("Ciudad de noche"), RETRATO("Retrato"),
        BOSQUE("Bosque"), CAFE("Café"), ATARDECER("Atardecer"), NIEVE("Nieve"),
    }

    private val cache = HashMap<String, Imagen>()

    /** La escena a w×h (por defecto 3:4 en vertical). Las mismas entradas dan la misma imagen. */
    fun pintar(e: Escena, w: Int = 600, h: Int = 800, semilla: Int = 1): Imagen = synchronized(cache) {
        cache.getOrPut("$e-$w-$h-$semilla") { Lienzo(w, h, semilla).apply { pintarEn(e, this) }.imagen() }
    }

    /** «demo:PLAYA:3» → la escena y su semilla (así se guardan en las tomas de demostración). */
    fun deArchivo(archivo: String, w: Int = 600, h: Int = 800): Imagen? {
        val p = archivo.split(':')
        if (p.size < 2 || p[0] != "demo") return null
        val e = Escena.entries.firstOrNull { it.name == p[1] } ?: return null
        return pintar(e, w, h, p.getOrNull(2)?.toIntOrNull() ?: 1)
    }

    fun archivo(e: Escena, semilla: Int = 1) = "demo:${e.name}:$semilla"

    private fun pintarEn(e: Escena, l: Lienzo) = with(l) {
        val az = Random(semilla * 31 + e.ordinal)
        when (e) {
            Escena.VENTANA -> {
                degradado(0f, 1f, 0x2C2C33, 0x19191E)
                rect(0f, 0.74f, 1f, 1f, 0x141418)
                rect(0.06f, 0.12f, 0.36f, 0.44f, 0x3A3A42)
                rect(0.08f, 0.14f, 0.34f, 0.42f, 0xCFC9BC)
                brillo(0.21f, 0.28f, 0.32f, 0xE6DDC8, 0.22f)
                rect(0.205f, 0.14f, 0.215f, 0.42f, 0x3A3A42)
                rect(0.08f, 0.275f, 0.34f, 0.285f, 0x3A3A42)
                circulo(0.78f, 0.24f, 0.085f, 0xE9E3D3)
                brillo(0.78f, 0.24f, 0.25f, 0xE9E3D3, 0.25f)
                persona(0.5f, 0.47f, 0.075f, 0x4A4A55, 0x3C3C46, 0x8A8578)
                ruido(0.035f)
            }
            Escena.PLAYA -> {
                degradado(0f, 0.55f, 0x6FBFEA, 0xD3F0FF)
                brillo(0.72f, 0.2f, 0.3f, 0xFFF4D6, 0.7f)
                circulo(0.72f, 0.2f, 0.06f, 0xFFF8E6)
                degradado(0.55f, 0.72f, 0x2B86B8, 0x45ABCD)
                repeat(40) { val x = az.nextFloat(); val y = 0.56f + az.nextFloat() * 0.15f; rect(x, y, x + 0.03f + az.nextFloat() * 0.05f, y + 0.003f, 0xE8F7FF, 0.55f) }
                degradado(0.72f, 1f, 0xEAD7AE, 0xD8BC88)
                poligono(listOf(0.18f to 0.52f, 0.42f to 0.6f, 0.3f to 0.48f), 0xF26B5B)
                rect(0.297f, 0.5f, 0.303f, 0.86f, 0x6B5B4B)
                persona(0.66f, 0.67f, 0.03f, 0x3B4A5A, 0x2F3C4A, 0xF2D2B5)
                ruido(0.025f)
            }
            Escena.CIUDAD -> {
                degradado(0f, 0.6f, 0x0B1430, 0x2A3260)
                repeat(60) { estrella(az.nextFloat(), az.nextFloat() * 0.3f, 0.002f + az.nextFloat() * 0.002f) }
                val edificios = listOf(0f to 0.32f, 0.1f to 0.2f, 0.22f to 0.4f, 0.38f to 0.26f, 0.5f to 0.18f, 0.66f to 0.34f, 0.8f to 0.24f, 0.9f to 0.3f)
                edificios.forEachIndexed { i, (x, alto) ->
                    val ancho = 0.12f + (i % 3) * 0.02f
                    val y0 = 0.62f - alto
                    rect(x, y0, x + ancho, 0.8f, if (i % 2 == 0) 0x161B2E else 0x1C2238)
                    var y = y0 + 0.02f
                    while (y < 0.76f) {
                        var xx = x + 0.015f
                        while (xx < x + ancho - 0.02f) { if (az.nextFloat() < 0.45f) rect(xx, y, xx + 0.014f, y + 0.012f, if (az.nextBoolean()) 0xFFD27A else 0xFFE9B8, 0.9f); xx += 0.026f }
                        y += 0.028f
                    }
                }
                degradado(0.8f, 1f, 0x10131F, 0x070910)
                listOf(0.15f, 0.55f, 0.88f).forEach { x -> rect(x, 0.56f, x + 0.006f, 0.82f, 0x2A2E3A); brillo(x + 0.003f, 0.56f, 0.09f, 0xFFC46B, 0.75f); reflejo(x, 0.82f, 0xFFC46B) }
                ruido(0.05f)
            }
            Escena.RETRATO -> {
                degradado(0f, 1f, 0x6B4A3A, 0x2A1C18)
                repeat(16) { brillo(az.nextFloat(), az.nextFloat() * 0.6f, 0.05f + az.nextFloat() * 0.07f, if (az.nextBoolean()) 0xFFB566 else 0xFFDDA0, 0.35f + az.nextFloat() * 0.35f) }
                elipse(0.5f, 0.98f, 0.42f, 0.32f, 0x34506E)
                rect(0.455f, 0.52f, 0.545f, 0.68f, 0xC99573)
                elipse(0.5f, 0.42f, 0.135f, 0.17f, 0xD9A887)
                brillo(0.44f, 0.38f, 0.12f, 0xFFE2C8, 0.25f)
                elipse(0.5f, 0.3f, 0.155f, 0.1f, 0x2A1A14)
                elipse(0.375f, 0.42f, 0.035f, 0.12f, 0x2A1A14)
                elipse(0.625f, 0.42f, 0.035f, 0.12f, 0x2A1A14)
                circulo(0.45f, 0.43f, 0.012f, 0x2B1C16); circulo(0.55f, 0.43f, 0.012f, 0x2B1C16)
                elipse(0.5f, 0.505f, 0.035f, 0.012f, 0xA9614F)
                ruido(0.03f)
            }
            Escena.BOSQUE -> {
                degradado(0f, 1f, 0xB9D9A0, 0x2F4A2A)
                repeat(5) { val x = 0.1f + it * 0.2f; poligono(listOf(x to 0f, x + 0.08f to 0f, x + 0.3f to 1f, x + 0.12f to 1f), 0xFFF6D0, 0.1f) }
                repeat(14) { val x = az.nextFloat(); val y = 0.3f + az.nextFloat() * 0.35f; val s = 0.12f + az.nextFloat() * 0.1f; pino(x, y, s, if (it % 2 == 0) 0x2D5A34 else 0x3E6E3F) }
                repeat(4) { val x = 0.1f + az.nextFloat() * 0.8f; rect(x, 0.2f, x + 0.04f, 1f, 0x3B2B20) }
                degradado(0.85f, 1f, 0x2B3F22, 0x1E2C18)
                ruido(0.04f)
            }
            Escena.CAFE -> {
                degradado(0f, 0.55f, 0xE9DCC8, 0xC9B193)
                rect(0.55f, 0.05f, 0.95f, 0.45f, 0xF7F1E6); brillo(0.75f, 0.25f, 0.35f, 0xFFF8EC, 0.5f)
                degradado(0.55f, 1f, 0x8A5A3C, 0x5E3B26)
                elipse(0.5f, 0.86f, 0.3f, 0.05f, 0x3E2618, 0.5f)
                elipse(0.5f, 0.7f, 0.26f, 0.09f, 0xF4F0EA)
                elipse(0.5f, 0.68f, 0.17f, 0.06f, 0xFFFFFF)
                elipse(0.5f, 0.675f, 0.125f, 0.04f, 0x5A3320)
                elipse(0.5f, 0.672f, 0.06f, 0.018f, 0xC79A6A)
                elipse(0.2f, 0.82f, 0.14f, 0.05f, 0xD99B4E)
                elipse(0.2f, 0.81f, 0.1f, 0.03f, 0xE9B670)
                ruido(0.03f)
            }
            Escena.ATARDECER -> {
                degradado(0f, 0.62f, 0x3A2B6B, 0xFF9C5A)
                brillo(0.5f, 0.62f, 0.45f, 0xFFB36B, 0.6f)
                circulo(0.5f, 0.62f, 0.11f, 0xFFE0A0)
                degradado(0.62f, 1f, 0x3B2A52, 0x140F22)
                repeat(30) { val y = 0.64f + it * 0.012f; val a = 0.06f * (30 - it) / 30f + 0.02f; rect(0.5f - a * 2, y, 0.5f + a * 2, y + 0.004f, 0xFFC27A, 0.6f) }
                persona(0.36f, 0.6f, 0.035f, 0x120C1C, 0x120C1C, 0x120C1C)
                persona(0.44f, 0.61f, 0.032f, 0x120C1C, 0x120C1C, 0x120C1C)
                ruido(0.035f)
            }
            Escena.NIEVE -> {
                degradado(0f, 0.6f, 0x9CC6E8, 0xE6F2FB)
                poligono(listOf(0f to 0.62f, 0.3f to 0.22f, 0.55f to 0.62f), 0xDDE8F2)
                poligono(listOf(0.3f to 0.22f, 0.38f to 0.33f, 0.34f to 0.36f, 0.27f to 0.3f), 0xFFFFFF)
                poligono(listOf(0.35f to 0.62f, 0.72f to 0.16f, 1f to 0.62f), 0xC8D8E8)
                poligono(listOf(0.72f to 0.16f, 0.8f to 0.28f, 0.74f to 0.3f, 0.66f to 0.25f), 0xFFFFFF)
                degradado(0.6f, 1f, 0xF4F8FC, 0xDCE6F0)
                repeat(9) { val x = az.nextFloat(); pino(x, 0.62f + az.nextFloat() * 0.2f, 0.12f, 0x2E4A44) }
                ruido(0.02f)
            }
        }
    }

    /** Un lienzo en coma flotante con lo justo para pintar escenas planas y suaves. Coordenadas 0..1. */
    private class Lienzo(val w: Int, val h: Int, val semilla: Int) {
        val r = FloatArray(w * h); val g = FloatArray(w * h); val b = FloatArray(w * h)
        private val px = 1.5f / min(w, h)

        private fun mezclar(i: Int, c: Int, a: Float) {
            if (a <= 0f) return
            val k = a.coerceAtMost(1f)
            r[i] += ((c shr 16 and 0xFF) / 255f - r[i]) * k
            g[i] += ((c shr 8 and 0xFF) / 255f - g[i]) * k
            b[i] += ((c and 0xFF) / 255f - b[i]) * k
        }

        private inline fun zona(x0: Float, y0: Float, x1: Float, y1: Float, f: (Int, Float, Float) -> Unit) {
            val i0 = max(0, (x0 * w).toInt() - 1); val i1 = min(w - 1, (x1 * w).toInt() + 1)
            val j0 = max(0, (y0 * h).toInt() - 1); val j1 = min(h - 1, (y1 * h).toInt() + 1)
            for (j in j0..j1) for (i in i0..i1) f(j * w + i, (i + 0.5f) / w, (j + 0.5f) / h)
        }

        fun degradado(y0: Float, y1: Float, c0: Int, c1: Int) = zona(0f, y0, 1f, y1) { i, _, y ->
            if (y < y0 || y > y1) return@zona
            val t = ((y - y0) / (y1 - y0)).coerceIn(0f, 1f)
            mezclar(i, Color.rgb(lerp(c0 shr 16 and 0xFF, c1 shr 16 and 0xFF, t), lerp(c0 shr 8 and 0xFF, c1 shr 8 and 0xFF, t), lerp(c0 and 0xFF, c1 and 0xFF, t)), 1f)
        }

        fun rect(x0: Float, y0: Float, x1: Float, y1: Float, c: Int, a: Float = 1f) = zona(x0, y0, x1, y1) { i, x, y ->
            val cx = ((x - x0) / px).coerceIn(0f, 1f) * ((x1 - x) / px).coerceIn(0f, 1f)
            val cy = ((y - y0) / px).coerceIn(0f, 1f) * ((y1 - y) / px).coerceIn(0f, 1f)
            mezclar(i, c, a * cx * cy)
        }

        fun elipse(cx: Float, cy: Float, rx: Float, ry: Float, c: Int, a: Float = 1f) {
            val asp = w.toFloat() / h
            zona(cx - rx, cy - ry * asp, cx + rx, cy + ry * asp) { i, x, y ->
                val d = sqrt(((x - cx) / rx).let { it * it } + ((y - cy) / (ry * asp)).let { it * it })
                mezclar(i, c, a * ((1f - d) * rx / px).coerceIn(0f, 1f))
            }
        }

        fun circulo(cx: Float, cy: Float, radio: Float, c: Int, a: Float = 1f) = elipse(cx, cy, radio, radio, c, a)

        fun brillo(cx: Float, cy: Float, radio: Float, c: Int, a: Float) {
            val asp = w.toFloat() / h
            zona(cx - radio, cy - radio * asp, cx + radio, cy + radio * asp) { i, x, y ->
                val d = sqrt(((x - cx) / radio).let { it * it } + ((y - cy) / (radio * asp)).let { it * it })
                if (d < 1f) mezclar(i, c, a * exp(-d * d * 4f) * (1f - d))
            }
        }

        fun poligono(p: List<Pair<Float, Float>>, c: Int, a: Float = 1f) {
            zona(p.minOf { it.first }, p.minOf { it.second }, p.maxOf { it.first }, p.maxOf { it.second }) { i, x, y ->
                var dentro = false
                var k = p.size - 1
                for (n in p.indices) {
                    val (xi, yi) = p[n]; val (xk, yk) = p[k]
                    if ((yi > y) != (yk > y) && x < (xk - xi) * (y - yi) / (yk - yi) + xi) dentro = !dentro
                    k = n
                }
                if (dentro) mezclar(i, c, a)
            }
        }

        fun persona(cx: Float, cabezaY: Float, radio: Float, cabeza: Int, cuerpo: Int, borde: Int) {
            poligono(listOf(cx - radio * 2.6f to 1.02f, cx - radio * 2.1f to cabezaY + radio * 2.3f, cx - radio * 0.9f to cabezaY + radio * 1.6f, cx + radio * 0.9f to cabezaY + radio * 1.6f, cx + radio * 2.1f to cabezaY + radio * 2.3f, cx + radio * 2.6f to 1.02f), cuerpo)
            rect(cx - radio * 0.35f, cabezaY + radio * 0.6f, cx + radio * 0.35f, cabezaY + radio * 1.8f, cabeza)
            circulo(cx, cabezaY, radio, cabeza)
            circulo(cx - radio * 0.18f, cabezaY - radio * 0.15f, radio * 0.75f, borde, 0.12f)
        }

        fun pino(x: Float, y: Float, s: Float, c: Int) {
            rect(x - s * 0.04f, y + s * 0.6f, x + s * 0.04f, y + s * 0.85f, 0x3B2B20)
            for (k in 0..2) poligono(listOf(x to y + k * s * 0.18f, x - s * (0.22f + k * 0.07f) to y + s * (0.35f + k * 0.15f), x + s * (0.22f + k * 0.07f) to y + s * (0.35f + k * 0.15f)), c)
        }

        fun estrella(x: Float, y: Float, rr: Float) = circulo(x, y, rr, 0xFFFFFF, 0.8f)

        fun reflejo(x: Float, y: Float, c: Int) { repeat(8) { rect(x - 0.01f, y + it * 0.02f, x + 0.016f, y + it * 0.02f + 0.006f, c, 0.35f * (8 - it) / 8f) } }

        fun ruido(cant: Float) {
            val az = Random(semilla * 7919)
            for (i in r.indices) {
                val n = (az.nextFloat() - 0.5f) * cant
                r[i] += n; g[i] += n; b[i] += n
            }
        }

        fun imagen(): Imagen = Imagen(w, h, IntArray(w * h) { Color.rgb(b8(r[it]), b8(g[it]), b8(b[it])) })

        private fun b8(v: Float) = (v.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
        private fun lerp(a: Int, b: Int, t: Float) = (a + (b - a) * t).toInt()
    }

}
