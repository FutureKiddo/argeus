package com.nocheconfy.iridia.logica

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Las ocho franjas de color del mezclador HSL, por su tono central. */
enum class Banda(val centro: Float, val nombre: String) {
    ROJO(0f, "Rojos"),
    NARANJA(30f, "Naranjas"),
    AMARILLO(60f, "Amarillos"),
    VERDE(120f, "Verdes"),
    AGUAMARINA(180f, "Aguamarinas"),
    AZUL(225f, "Azules"),
    MORADO(270f, "Morados"),
    MAGENTA(315f, "Magentas"),
}

/** Lo que se mueve de una franja: tono (−1..1 ≈ ±30°), saturación y luz (−1..1). */
data class Hsl(val tono: Float = 0f, val saturacion: Float = 0f, val luz: Float = 0f) {
    val nada get() = tono == 0f && saturacion == 0f && luz == 0f
    fun por(t: Float) = Hsl(tono * t, saturacion * t, luz * t)
}

/** Calibración: mueve el tono y la fuerza de los tres primarios y tiñe las sombras (−1..1). */
data class Calibracion(
    val tonoRojo: Float = 0f, val saturacionRojo: Float = 0f,
    val tonoVerde: Float = 0f, val saturacionVerde: Float = 0f,
    val tonoAzul: Float = 0f, val saturacionAzul: Float = 0f,
    val tinteSombras: Float = 0f,
) {
    val nada get() = this == Calibracion()
    fun por(t: Float) = Calibracion(tonoRojo * t, saturacionRojo * t, tonoVerde * t, saturacionVerde * t, tonoAzul * t, saturacionAzul * t, tinteSombras * t)
}

/** Virado partido: un color para las sombras y otro para las luces. */
data class Virado(
    val sombras: Int = 0xFF000000.toInt(), val fuerzaSombras: Float = 0f,
    val luces: Int = 0xFF000000.toInt(), val fuerzaLuces: Float = 0f,
    val balance: Float = 0f,
) {
    val nada get() = fuerzaSombras == 0f && fuerzaLuces == 0f
    fun por(t: Float) = copy(fuerzaSombras = fuerzaSombras * t, fuerzaLuces = fuerzaLuces * t)
}

/**
 * Todos los mandos de luz y color del editor. Cero en todo = la foto tal cual.
 * Rangos: exposición en pasos (−3..3); lo demás −1..1, salvo desvanecido 0..1.
 */
data class Ajustes(
    val exposicion: Float = 0f,
    val contraste: Float = 0f,
    val luces: Float = 0f,
    val sombras: Float = 0f,
    val blancos: Float = 0f,
    val negros: Float = 0f,
    val temperatura: Float = 0f,
    val matiz: Float = 0f,
    val saturacion: Float = 0f,
    val intensidad: Float = 0f,
    val desvanecido: Float = 0f,
    val curvas: Curvas = Curvas(),
    val hsl: Map<Banda, Hsl> = emptyMap(),
    val calibracion: Calibracion = Calibracion(),
    val virado: Virado = Virado(),
    val monocromo: Boolean = false,
    /** Cuánto pesa cada canal al pasar a blanco y negro (como un filtro de color delante del objetivo). */
    val mezclaMono: Triple<Float, Float, Float> = Triple(0.30f, 0.59f, 0.11f),
) {
    /** El mismo ajuste con fuerza t (0 = nada, 1 = entero): la barra de intensidad de un look. */
    fun por(t: Float): Ajustes {
        val k = t.coerceIn(0f, 1.5f)
        return Ajustes(
            exposicion * k, contraste * k, luces * k, sombras * k, blancos * k, negros * k,
            temperatura * k, matiz * k, saturacion * k, intensidad * k, desvanecido * k,
            curvas.hacia(k.coerceAtMost(1f)),
            hsl.mapValues { it.value.por(k) },
            calibracion.por(k),
            virado.por(k),
            monocromo && k >= 0.5f,
            mezclaMono,
        )
    }

    /** Suma dos ajustes (el look y lo que tú tocas encima). Las curvas y el blanco y negro, del segundo si los tiene. */
    operator fun plus(o: Ajustes) = Ajustes(
        exposicion + o.exposicion, contraste + o.contraste, luces + o.luces, sombras + o.sombras,
        blancos + o.blancos, negros + o.negros, temperatura + o.temperatura, matiz + o.matiz,
        saturacion + o.saturacion, intensidad + o.intensidad, (desvanecido + o.desvanecido).coerceIn(0f, 1f),
        if (o.curvas != Curvas()) o.curvas else curvas,
        (hsl.keys + o.hsl.keys).associateWith { b ->
            val a = hsl[b] ?: Hsl()
            val c = o.hsl[b] ?: Hsl()
            Hsl(a.tono + c.tono, a.saturacion + c.saturacion, a.luz + c.luz)
        },
        if (!o.calibracion.nada) o.calibracion else calibracion,
        if (!o.virado.nada) o.virado else virado,
        monocromo || o.monocromo,
        if (o.monocromo) o.mezclaMono else mezclaMono,
    )

    val nada get() = this == Ajustes()
}

/**
 * Revela: aplica los ajustes a cada píxel. Todo lo que no depende de los vecinos se hornea en una tabla 3D (LUT)
 * para que la vista previa vaya a tiempo real; lo que sí depende (grano, halación, viñeta…) está en [Efectos].
 */
object Revelador {

    /** Un color (0..1) por los ajustes. Es la «verdad»: la tabla 3D se rellena llamando a esto. */
    fun color(r0: Float, g0: Float, b0: Float, a: Ajustes, c: Curvas.Compiladas, fuera: FloatArray, hsl: FloatArray = FloatArray(3)) {
        // 1) Balance de blancos y exposición, en luz lineal (como haría la cámara)
        var r = Color.aLineal(r0)
        var g = Color.aLineal(g0)
        var b = Color.aLineal(b0)
        if (a.temperatura != 0f || a.matiz != 0f) {
            val t = a.temperatura * 0.35f
            val m = a.matiz * 0.25f
            r *= 1f + t + m * 0.5f
            g *= 1f - m
            b *= 1f - t + m * 0.5f
        }
        if (a.exposicion != 0f) {
            val k = 2f.pow(a.exposicion)
            r *= k; g *= k; b *= k
        }
        // vuelta a valores percibidos; al subir la exposición, un hombro suave para que las luces no se quemen de golpe
        if (a.exposicion > 0f) {
            r = hombro(r); g = hombro(g); b = hombro(b)
        }
        r = Color.aSrgb(r); g = Color.aSrgb(g); b = Color.aSrgb(b)

        // 2) Tonos: negros/blancos (los extremos), sombras/luces (con máscara de luz), contraste
        if (a.negros != 0f || a.blancos != 0f) {
            val n = -a.negros * 0.12f
            val bl = 1f - a.blancos * 0.12f
            r = rango(r, n, bl); g = rango(g, n, bl); b = rango(b, n, bl)
        }
        if (a.sombras != 0f || a.luces != 0f) {
            val l = Color.luma(r, g, b)
            val ms = (1f - Mates.suave(0f, 0.55f, l))
            val ml = Mates.suave(0.45f, 1f, l)
            val d = a.sombras * 0.25f * ms + a.luces * 0.25f * ml
            r = (r + d * (if (d > 0) 1f - r else r)); g = (g + d * (if (d > 0) 1f - g else g)); b = (b + d * (if (d > 0) 1f - b else b))
        }
        if (a.contraste != 0f) {
            r = contraste(r, a.contraste); g = contraste(g, a.contraste); b = contraste(b, a.contraste)
        }

        // 3) Curvas
        if (!c.nada) {
            r = c.rojo(c.general(r)); g = c.verde(c.general(g)); b = c.azul(c.general(b))
        }

        // 4) Calibración (antes del color fino): gira y empuja los primarios
        if (!a.calibracion.nada) {
            val k = a.calibracion
            val mezcla = arrayOf(
                floatArrayOf(1f + k.saturacionRojo * 0.25f, k.tonoRojo * 0.15f, -k.tonoRojo * 0.15f),
                floatArrayOf(-k.tonoVerde * 0.15f, 1f + k.saturacionVerde * 0.25f, k.tonoVerde * 0.15f),
                floatArrayOf(k.tonoAzul * 0.15f, -k.tonoAzul * 0.15f, 1f + k.saturacionAzul * 0.25f),
            )
            val l0 = Color.luma(r, g, b)
            val nr = r * mezcla[0][0] + g * mezcla[1][0] + b * mezcla[2][0]
            val ng = r * mezcla[0][1] + g * mezcla[1][1] + b * mezcla[2][1]
            val nb = r * mezcla[0][2] + g * mezcla[1][2] + b * mezcla[2][2]
            // la luz no cambia, solo el color
            val l1 = Color.luma(nr, ng, nb).coerceAtLeast(1e-4f)
            r = nr * l0 / l1; g = ng * l0 / l1; b = nb * l0 / l1
            if (k.tinteSombras != 0f) {
                val ms = 1f - Mates.suave(0f, 0.5f, l0)
                g += -k.tinteSombras * 0.06f * ms
                r += k.tinteSombras * 0.03f * ms
                b += k.tinteSombras * 0.03f * ms
            }
        }

        // 5) Mezclador HSL por franjas, saturación e intensidad
        if (a.hsl.isNotEmpty() || a.saturacion != 0f || a.intensidad != 0f) {
            Color.aHsl(r.coerceIn(0f, 1f), g.coerceIn(0f, 1f), b.coerceIn(0f, 1f), hsl)
            var h = hsl[0]
            var s = hsl[1]
            var l = hsl[2]
            if (a.hsl.isNotEmpty() && s > 0.02f) {
                var dt = 0f
                var ds = 0f
                var dl = 0f
                for ((banda, v) in a.hsl) {
                    if (v.nada) continue
                    val peso = pesoBanda(h, banda.centro)
                    if (peso <= 0f) continue
                    dt += v.tono * 30f * peso
                    ds += v.saturacion * peso
                    dl += v.luz * 0.25f * peso * s
                }
                h += dt
                s = (s * (1f + ds)).coerceIn(0f, 1f)
                l = (l + dl).coerceIn(0f, 1f)
            }
            if (a.saturacion != 0f) s = (s * (1f + a.saturacion)).coerceIn(0f, 1f)
            if (a.intensidad != 0f) {
                // intensidad: sube más lo apagado que lo ya vivo, y respeta los tonos de piel
                val piel = 1f - pesoBanda(h, 25f) * 0.5f
                s = (s + a.intensidad * (1f - s) * s * 1.5f * piel).coerceIn(0f, 1f)
            }
            Color.deHsl(h, s, l, hsl)
            r = hsl[0]; g = hsl[1]; b = hsl[2]
        }

        // 6) Virado partido
        if (!a.virado.nada) {
            val v = a.virado
            val l = Color.luma(r, g, b)
            val corte = 0.5f + v.balance * 0.25f
            val ms = (1f - Mates.suave(0f, corte, l)) * v.fuerzaSombras
            val ml = Mates.suave(corte, 1f, l) * v.fuerzaLuces
            r = suave(r, Color.r(v.sombras) / 255f, ms * 0.35f); g = suave(g, Color.g(v.sombras) / 255f, ms * 0.35f); b = suave(b, Color.b(v.sombras) / 255f, ms * 0.35f)
            r = suave(r, Color.r(v.luces) / 255f, ml * 0.35f); g = suave(g, Color.g(v.luces) / 255f, ml * 0.35f); b = suave(b, Color.b(v.luces) / 255f, ml * 0.35f)
        }

        // 7) Blanco y negro
        if (a.monocromo) {
            val (wr, wg, wb) = a.mezclaMono
            val suma = (wr + wg + wb).takeIf { abs(it) > 1e-4f } ?: 1f
            val l = ((r * wr + g * wg + b * wb) / suma).coerceIn(0f, 1f)
            r = l; g = l; b = l
        }

        // 8) Desvanecido: levanta los negros y baja un poco los blancos, como una copia vieja
        if (a.desvanecido > 0f) {
            val f = a.desvanecido
            r = 0.1f * f + r * (1f - 0.16f * f); g = 0.1f * f + g * (1f - 0.16f * f); b = 0.1f * f + b * (1f - 0.16f * f)
        }

        fuera[0] = r.coerceIn(0f, 1f); fuera[1] = g.coerceIn(0f, 1f); fuera[2] = b.coerceIn(0f, 1f)
    }

    /** Revela una imagen entera píxel a píxel (sin tabla; exacto, más lento). */
    fun aplicar(img: Imagen, a: Ajustes): Imagen {
        if (a.nada) return img.copia()
        val c = a.curvas.compiladas()
        val out = Imagen(img.ancho, img.alto)
        val f = FloatArray(3)
        val h = FloatArray(3)
        for (i in img.pixeles.indices) {
            val p = img.pixeles[i]
            color(Color.r(p) / 255f, Color.g(p) / 255f, Color.b(p) / 255f, a, c, f, h)
            out.pixeles[i] = Color.deFloat(f[0], f[1], f[2], Color.a(p))
        }
        return out
    }

    private fun hombro(x: Float): Float = if (x <= 0.8f) x else 0.8f + 0.2f * (1f - exp(-(x - 0.8f) / 0.2f))
    private fun rango(x: Float, negro: Float, blanco: Float) = ((x - negro) / (blanco - negro).coerceAtLeast(0.05f))
    private fun contraste(x: Float, k: Float): Float {
        // curva en S alrededor del gris medio; k < 0 aplana
        // k > 0: pendiente (1 + k) en el centro y los extremos quietos (0 → 0, 1 → 1); k < 0: se aplana hacia el gris
        val c = x.coerceIn(0f, 1f) - 0.5f
        return if (k >= 0f) 0.5f + c * (1f + k) / (1f + 2f * k * abs(c))
        else 0.5f + c * (1f + k * 0.5f)
    }

    private fun suave(a: Float, b: Float, t: Float) = a + (b - a) * t.coerceIn(0f, 1f)

    /** Cuánto pertenece un tono (grados) a una franja: 1 en su centro, 0 a 45° o más. */
    fun pesoBanda(tono: Float, centro: Float): Float {
        var d = abs(((tono - centro) % 360f + 540f) % 360f - 180f)
        d = min(d, 360f - d)
        return max(0f, 1f - d / 45f).let { it * it * (3f - 2f * it) }
    }
}

/**
 * Una tabla 3D de color (LUT): el revelado horneado en una rejilla de n×n×n colores. Se aplica con interpolación
 * trilineal (rápido: la vista previa en directo) y es la misma que se sube a la GPU como textura.
 */
class Lut3D(val n: Int, val datos: FloatArray) {
    init {
        require(datos.size == n * n * n * 3)
    }

    fun aplicar(p: Int, fuera: FloatArray) {
        val r = Color.r(p) / 255f * (n - 1)
        val g = Color.g(p) / 255f * (n - 1)
        val b = Color.b(p) / 255f * (n - 1)
        val r0 = r.toInt().coerceAtMost(n - 2); val g0 = g.toInt().coerceAtMost(n - 2); val b0 = b.toInt().coerceAtMost(n - 2)
        val fr = r - r0; val fg = g - g0; val fb = b - b0
        for (k in 0 until 3) {
            fun v(ir: Int, ig: Int, ib: Int) = datos[((ib * n + ig) * n + ir) * 3 + k]
            val c00 = v(r0, g0, b0) * (1 - fr) + v(r0 + 1, g0, b0) * fr
            val c10 = v(r0, g0 + 1, b0) * (1 - fr) + v(r0 + 1, g0 + 1, b0) * fr
            val c01 = v(r0, g0, b0 + 1) * (1 - fr) + v(r0 + 1, g0, b0 + 1) * fr
            val c11 = v(r0, g0 + 1, b0 + 1) * (1 - fr) + v(r0 + 1, g0 + 1, b0 + 1) * fr
            val c0 = c00 * (1 - fg) + c10 * fg
            val c1 = c01 * (1 - fg) + c11 * fg
            fuera[k] = c0 * (1 - fb) + c1 * fb
        }
    }

    fun aplicar(img: Imagen): Imagen {
        val out = Imagen(img.ancho, img.alto)
        val f = FloatArray(3)
        for (i in img.pixeles.indices) {
            val p = img.pixeles[i]
            aplicar(p, f)
            out.pixeles[i] = Color.deFloat(f[0], f[1], f[2], Color.a(p))
        }
        return out
    }

    /** En formato .cube (Adobe/Resolve): para exportar un look y usarlo en otros programas. */
    fun aCube(titulo: String): String = buildString {
        append("TITLE \"").append(titulo.replace("\"", "")).append("\"\n")
        append("LUT_3D_SIZE ").append(n).append('\n')
        for (i in 0 until n * n * n) {
            append(String.format(java.util.Locale.ROOT, "%.6f %.6f %.6f\n", datos[i * 3], datos[i * 3 + 1], datos[i * 3 + 2]))
        }
    }

    companion object {
        fun desde(a: Ajustes, n: Int = 33): Lut3D {
            val c = a.curvas.compiladas()
            val d = FloatArray(n * n * n * 3)
            val f = FloatArray(3)
            val h = FloatArray(3)
            for (ib in 0 until n) for (ig in 0 until n) for (ir in 0 until n) {
                Revelador.color(ir / (n - 1f), ig / (n - 1f), ib / (n - 1f), a, c, f, h)
                val i = ((ib * n + ig) * n + ir) * 3
                d[i] = f[0]; d[i + 1] = f[1]; d[i + 2] = f[2]
            }
            return Lut3D(n, d)
        }

        /** Lee un .cube (para traer looks de otros programas). Rojo cambia más rápido, como dice el formato. */
        fun deCube(texto: String): Lut3D {
            var n = 0
            val valores = ArrayList<Float>()
            for (linea in texto.lineSequence()) {
                val l = linea.trim()
                if (l.isEmpty() || l.startsWith("#") || l.startsWith("TITLE") || l.startsWith("DOMAIN")) continue
                if (l.startsWith("LUT_3D_SIZE")) {
                    n = l.substringAfter("LUT_3D_SIZE").trim().toInt()
                    continue
                }
                if (l.startsWith("LUT_1D_SIZE")) error("Solo valen tablas 3D")
                val partes = l.split(Regex("\\s+"))
                if (partes.size == 3) partes.forEach { valores += it.toFloat() }
            }
            require(n >= 2) { "Falta LUT_3D_SIZE" }
            require(valores.size == n * n * n * 3) { "La tabla no tiene ${n * n * n} colores" }
            return Lut3D(n, valores.toFloatArray())
        }
    }
}
