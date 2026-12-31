package com.nocheconfy.argeus.logica

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Lo que ve la cámara en pequeño (unos 120×160 en vertical), con su luz y su color: lo único que necesita el análisis
 * de la escena. [y] 0..1; [u] y [v] (el color, como en la cámara) −0,5..0,5. Todo girado como lo ves.
 */
class Vista(val ancho: Int, val alto: Int, val y: FloatArray, val u: FloatArray, val v: FloatArray) {
    init { require(y.size == ancho * alto && u.size == y.size && v.size == y.size) }

    /** La misma imagen girada [grados] (0, 90, 180, 270) en el sentido de las agujas, como [Encaje.girar]. */
    fun girada(grados: Int): Vista {
        val g = ((grados % 360) + 360) % 360
        if (g == 0) return this
        val w = ancho; val h = alto
        val (nw, nh) = if (g == 180) w to h else h to w
        fun girar(c: FloatArray) = FloatArray(c.size) { i ->
            val x = i % nw; val y = i / nw
            when (g) {
                90 -> c[(h - 1 - x) * w + y]
                180 -> c[(h - 1 - y) * w + (w - 1 - x)]
                else -> c[x * w + (w - 1 - y)]
            }
        }
        return Vista(nw, nh, girar(this.y), girar(u), girar(v))
    }

    companion object {
        /** De píxeles ARGB (una foto, la escena de la demo) a luz y color. */
        fun deArgb(px: IntArray, w: Int, h: Int): Vista {
            val y = FloatArray(px.size); val u = FloatArray(px.size); val v = FloatArray(px.size)
            for (i in px.indices) {
                val r = Color.r(px[i]) / 255f; val g = Color.g(px[i]) / 255f; val b = Color.b(px[i]) / 255f
                val l = 0.299f * r + 0.587f * g + 0.114f * b
                y[i] = l; u[i] = (b - l) * 0.564f; v[i] = (r - l) * 0.713f
            }
            return Vista(w, h, y, u, v)
        }

        /** Una imagen cualquiera reducida (media por bloques) a [lado] píxeles de lado largo. */
        fun deImagen(img: Imagen, lado: Int = 160): Vista {
            val k = max(img.ancho, img.alto).toFloat() / lado
            val w = max(1, (img.ancho / k).roundToInt()); val h = max(1, (img.alto / k).roundToInt())
            val px = IntArray(w * h)
            for (yy in 0 until h) for (xx in 0 until w) {
                val x0 = xx * img.ancho / w; val x1 = max(x0 + 1, (xx + 1) * img.ancho / w)
                val y0 = yy * img.alto / h; val y1 = max(y0 + 1, (yy + 1) * img.alto / h)
                var r = 0; var g = 0; var b = 0; var n = 0
                for (j in y0 until min(y1, img.alto)) for (i in x0 until min(x1, img.ancho)) {
                    val c = img.pixeles[j * img.ancho + i]; r += Color.r(c); g += Color.g(c); b += Color.b(c); n++
                }
                px[yy * w + xx] = Color.argb(255, r / n, g / n, b / n)
            }
            return deArgb(px, w, h)
        }
    }
}

/** Una línea recta de la escena (0..1), su ángulo (0 = horizontal, en grados, −90..90) y cuánto se ve (0..1). */
data class Linea(val x0: Float, val y0: Float, val x1: Float, val y1: Float, val angulo: Float, val fuerza: Float) {
    val largo get() = hypot(x1 - x0, y1 - y0)

    /** Distancia de un punto a la recta (infinita). */
    fun distancia(px: Float, py: Float): Float {
        val dx = x1 - x0; val dy = y1 - y0
        val l = hypot(dx, dy).coerceAtLeast(1e-6f)
        return abs((px - x0) * dy - (py - y0) * dx) / l
    }

    /** La altura de la recta en una x (para el horizonte). */
    fun yEn(x: Float): Float = if (abs(x1 - x0) < 1e-6f) (y0 + y1) / 2f else y0 + (y1 - y0) * (x - x0) / (x1 - x0)
}

/** El horizonte (o la línea fuerte casi horizontal que hace de horizonte): su altura en el centro y su giro. */
data class Horizonte2(val y: Float, val angulo: Float, val fuerza: Float)

/** El punto de fuga: donde se juntan las líneas de una calle, un pasillo, unas vías. */
data class Fuga(val x: Float, val y: Float, val fuerza: Float, val lineas: Int, val apoyo: Float = 0f)

/** Una mancha de atención: algo que se lleva la mirada (por color, por luz, por ser una cara o un objeto). */
data class Mancha(val caja: Recorte, val cx: Float, val cy: Float, val peso: Float)

/** Qué tipo de foto parece la escena (cambia qué reglas mandan). */
enum class TipoEscena(val nombre: String) {
    RETRATO("Retrato"), PAISAJE("Paisaje"), ARQUITECTURA("Arquitectura"), PERSPECTIVA("Perspectiva"), DETALLE("Detalle"), GENERAL("Escena"),
}

/** Todo lo que sabe Argeus de la escena en un momento. */
class LecturaEscena(
    val vista: Vista,
    /** La atención (0..1) de cada píxel de la vista. */
    val atencion: FloatArray,
    /** Bordes (0..1) de cada píxel. */
    val bordes: FloatArray,
    val manchas: List<Mancha>,
    val lineas: List<Linea>,
    val horizonte: Horizonte2?,
    val fuga: Fuga?,
    /** El eje de simetría vertical (0..1) y cuánto lo es (0..1), si lo hay. */
    val simetria: Pair<Float, Float>?,
    val sujetos: List<Sujeto>,
    val tipo: TipoEscena,
)

/**
 * El ojo de Argeus: mira la escena entera, no solo a las personas. Saca qué se lleva la mirada (contraste de color y de
 * luz contra el fondo, caras, objetos), las líneas fuertes (el horizonte, las que se juntan en un punto de fuga), la
 * simetría y qué tipo de foto es. Con eso, [Compositor] busca los mejores encuadres. Todo pensado para ~120×160 px
 * y unos milisegundos por fotograma.
 */
object Ojo {

    /** En cuántos trozos del borde tiene que salir un color para ser fondo (de 21). */
    private const val VECES_FONDO = 4

    fun leer(v: Vista, sujetos: List<Sujeto> = emptyList()): LecturaEscena {
        val w = v.ancho; val h = v.alto
        val y = Mates.desenfocar(v.y, w, h, 1, 1)
        val u = Mates.desenfocar(v.u, w, h, 1, 1)
        val c = Mates.desenfocar(v.v, w, h, 1, 1)
        val (mag, ang) = sobel(y, w, h)
        val pico = percentil(mag, 0.98f).coerceAtLeast(0.04f)
        val bordes = FloatArray(mag.size) { (mag[it] / pico).coerceIn(0f, 1f) }
        val lineas = lineas(mag, ang, w, h)
        val atencion = atencion(y, u, c, bordes, w, h, sujetos)
        val manchas = manchas(atencion, w, h)
        val horizonte = horizonte(lineas, y, u, w, h)
        val fuga = fuga(lineas, mag, ang, w, h)
        val gx = FloatArray(mag.size) { (mag[it] * cos(ang[it]) / pico).coerceIn(-1f, 1f) }
        val simetria = simetria(gx, y, w, h)
        val tipo = when {
            sujetos.any { it.tipo != Sujeto.Tipo.OBJETO && it.caja.area > 0.01f } -> TipoEscena.RETRATO
            fuga != null && fuga.fuerza > 0.5f && fuga.apoyo > 0.145f -> TipoEscena.PERSPECTIVA
            simetria != null && simetria.second > 0.62f -> TipoEscena.ARQUITECTURA
            // un horizonte claro y lo que llama la atención es una franja ancha (la costa, las montañas), no una cosa
            horizonte != null && horizonte.fuerza > 0.5f && manchas.firstOrNull().let { it == null || it.peso < 0.45f || it.caja.ancho > 0.55f } -> TipoEscena.PAISAJE
            manchas.firstOrNull()?.let { it.peso > 0.4f && it.caja.area < 0.45f } == true -> TipoEscena.DETALLE
            lineas.count { abs(it.angulo) > 78f && it.largo > 0.3f } >= 3 -> TipoEscena.ARQUITECTURA
            else -> TipoEscena.GENERAL
        }
        return LecturaEscena(v, atencion, bordes, manchas, lineas, horizonte, fuga, simetria, sujetos, tipo)
    }

    // ------------------------------------------------------------------ bordes

    /** Magnitud y ángulo (radianes) del gradiente de Sobel. */
    fun sobel(l: FloatArray, w: Int, h: Int): Pair<FloatArray, FloatArray> {
        val mag = FloatArray(w * h); val ang = FloatArray(w * h)
        for (yy in 1 until h - 1) for (xx in 1 until w - 1) {
            fun p(i: Int, j: Int) = l[j * w + i]
            val gx = (p(xx + 1, yy - 1) + 2 * p(xx + 1, yy) + p(xx + 1, yy + 1)) - (p(xx - 1, yy - 1) + 2 * p(xx - 1, yy) + p(xx - 1, yy + 1))
            val gy = (p(xx - 1, yy + 1) + 2 * p(xx, yy + 1) + p(xx + 1, yy + 1)) - (p(xx - 1, yy - 1) + 2 * p(xx, yy - 1) + p(xx + 1, yy - 1))
            val i = yy * w + xx
            mag[i] = sqrt(gx * gx + gy * gy) / 4f
            ang[i] = atan2(gy, gx)
        }
        return mag to ang
    }

    fun percentil(a: FloatArray, p: Float): Float {
        if (a.isEmpty()) return 0f
        // histograma (rápido y suficiente para 20 000 valores)
        val max = a.max().coerceAtLeast(1e-6f)
        val bins = IntArray(256)
        for (x in a) bins[((x / max) * 255).toInt().coerceIn(0, 255)]++
        val objetivo = (a.size * p).toInt()
        var suma = 0
        for (k in 0 until 256) { suma += bins[k]; if (suma >= objetivo) return (k + 0.5f) / 255f * max }
        return max
    }

    // ------------------------------------------------------------------ atención

    /**
     * Qué se lleva la mirada: (1) lo que se distingue del fondo (los colores del borde de la foto suelen ser fondo:
     * cielo, pared, suelo), (2) el contraste con lo de alrededor, en dos tamaños, (3) un poco el centro y (4) las caras,
     * las personas y los objetos que hayan visto los detectores.
     */
    fun atencion(y: FloatArray, u: FloatArray, v: FloatArray, bordes: FloatArray, w: Int, h: Int, sujetos: List<Sujeto>): FloatArray {
        val n = w * h
        // 1. el fondo: 18 trozos del borde (arriba, izquierda, derecha) y 3 abajo (con menos peso), cada uno con su color
        //    medio. Un color es fondo si sale en al menos [VECES_FONDO] trozos: si solo toca el borde en uno o dos (la
        //    cara de un perro asomando arriba), es lo que fotografías, no la pared.
        data class Muestra(val y: Float, val u: Float, val v: Float, val peso: Float = 1f)
        val muestras = mutableListOf<Muestra>()
        val franja = max(2, min(w, h) / 14)
        fun media(x0: Int, y0: Int, x1: Int, y1: Int, peso: Float = 1f): Muestra {
            var sy = 0f; var su = 0f; var sv = 0f; var k = 0
            for (j in y0 until y1) for (i in x0 until x1) { val p = j * w + i; sy += y[p]; su += u[p]; sv += v[p]; k++ }
            return if (k == 0) Muestra(0.5f, 0f, 0f, peso) else Muestra(sy / k, su / k, sv / k, peso)
        }
        for (s in 0 until 6) {
            muestras += media(s * w / 6, 0, (s + 1) * w / 6, franja)
            muestras += media(0, s * h / 6, franja, (s + 1) * h / 6)
            muestras += media(w - franja, s * h / 6, w, (s + 1) * h / 6)
        }
        // el suelo cuenta como fondo a medias (abajo suele estar lo que pisas, pero también lo que fotografías)
        for (s in 0 until 3) muestras += media(s * w / 3, h - franja, (s + 1) * w / 3, h, 1.6f)
        val distFondo = FloatArray(n)
        val cerca = FloatArray(VECES_FONDO)
        for (i in 0 until n) {
            // la VECES_FONDO-ésima distancia más corta (las más cortas, ordenadas, en «cerca»)
            cerca.fill(Float.MAX_VALUE)
            for (m in muestras) {
                var d = dist(y[i], u[i], v[i], m.y, m.u, m.v) * m.peso
                for (k in cerca.indices) if (d < cerca[k]) { val t = cerca[k]; cerca[k] = d; d = t }
            }
            distFondo[i] = cerca[VECES_FONDO - 1]
        }
        // 2. contraste centro–alrededor en dos tamaños (lo que no se parece a lo que tiene cerca)
        val contraste = FloatArray(n)
        for (radio in intArrayOf(max(2, w / 18), max(4, w / 7))) {
            val by = Mates.desenfocar(y, w, h, radio, 2); val bu = Mates.desenfocar(u, w, h, radio, 2); val bv = Mates.desenfocar(v, w, h, radio, 2)
            for (i in 0 until n) contraste[i] += dist(y[i], u[i], v[i], by[i], bu[i], bv[i])
        }
        // el contraste de un borde suelto no es un objeto: se reparte con un desenfoque
        val contrasteSuave = Mates.desenfocar(contraste, w, h, max(1, w / 30), 2)
        val a = normalizar(distFondo, 0.97f)
        val b = normalizar(contrasteSuave, 0.97f)
        val s = FloatArray(n)
        val sigma = 0.42f
        for (j in 0 until h) for (i in 0 until w) {
            val p = j * w + i
            val dx = (i + 0.5f) / w - 0.5f; val dy = (j + 0.5f) / h - 0.48f
            val centro = 0.7f + 0.3f * exp(-(dx * dx + dy * dy) / (2 * sigma * sigma))
            // un poco de textura ayuda (lo liso del todo rara vez es el sujeto)
            s[p] = (0.55f * a[p] + 0.45f * b[p]) * centro * (0.75f + 0.25f * bordes[p])
        }
        var mapa = normalizar(Mates.desenfocar(s, w, h, max(1, w / 40), 2), 0.985f)
        // 4. lo que ven los detectores pesa mucho (una cara manda)
        if (sujetos.isNotEmpty()) {
            val extra = FloatArray(n)
            for (su in sujetos) {
                val k = when (su.tipo) { Sujeto.Tipo.CARA -> 1.2f; Sujeto.Tipo.PERSONA -> 0.8f; Sujeto.Tipo.OBJETO -> 0.6f }
                val sx = (su.caja.ancho / 2.2f).coerceAtLeast(0.02f); val sy = (su.caja.alto / 2.2f).coerceAtLeast(0.02f)
                val (cx, cy) = su.interes
                for (j in 0 until h) for (i in 0 until w) {
                    val dx = ((i + 0.5f) / w - cx) / sx; val dy = ((j + 0.5f) / h - cy) / sy
                    val g = exp(-(dx * dx + dy * dy) / 2f)
                    if (g > 0.01f) extra[j * w + i] = max(extra[j * w + i], g * k)
                }
            }
            for (i in 0 until n) mapa[i] = mapa[i] * 0.6f + extra[i]
            mapa = normalizar(mapa, 0.995f)
        }
        // más contraste en el mapa: lo importante destaca y el resto baja
        for (i in 0 until n) mapa[i] = mapa[i] * mapa[i]
        return mapa
    }

    private fun dist(y0: Float, u0: Float, v0: Float, y1: Float, u1: Float, v1: Float): Float {
        val dy = y0 - y1; val du = (u0 - u1) * 2.2f; val dv = (v0 - v1) * 2.2f
        return sqrt(dy * dy + du * du + dv * dv)
    }

    private fun normalizar(a: FloatArray, p: Float): FloatArray {
        val alto = percentil(a, p).coerceAtLeast(1e-5f)
        val minimo = percentil(a, 0.05f)
        val rango = (alto - minimo).coerceAtLeast(1e-5f)
        return FloatArray(a.size) { ((a[it] - minimo) / rango).coerceIn(0f, 1f) }
    }

    // ------------------------------------------------------------------ manchas

    /** Las zonas que se llevan la mirada, de más a menos (cada una con su peso: parte de la atención total). */
    fun manchas(s: FloatArray, w: Int, h: Int): List<Mancha> {
        val media = s.average().toFloat()
        val varianza = s.fold(0.0) { acc, x -> acc + (x - media) * (x - media) }.toFloat() / s.size
        val umbral = max(0.22f, media + 1.0f * sqrt(varianza))
        val total = s.sum().coerceAtLeast(1e-5f)
        val marca = IntArray(w * h) { -1 }
        val lista = mutableListOf<Mancha>()
        val cola = IntArray(w * h)
        for (inicio in 0 until w * h) {
            if (marca[inicio] != -1 || s[inicio] < umbral) continue
            var cabeza = 0; var fin = 0
            cola[fin++] = inicio; marca[inicio] = lista.size
            var masa = 0f; var mx = 0f; var my = 0f
            var x0 = w; var y0 = h; var x1 = 0; var y1 = 0; var cuantos = 0
            while (cabeza < fin) {
                val p = cola[cabeza++]
                val px = p % w; val py = p / w
                val m = s[p]
                masa += m; mx += m * (px + 0.5f); my += m * (py + 0.5f); cuantos++
                x0 = min(x0, px); x1 = max(x1, px); y0 = min(y0, py); y1 = max(y1, py)
                for ((dx, dy) in VECINOS) {
                    val qx = px + dx; val qy = py + dy
                    if (qx !in 0 until w || qy !in 0 until h) continue
                    val q = qy * w + qx
                    if (marca[q] == -1 && s[q] >= umbral * 0.8f) { marca[q] = lista.size; cola[fin++] = q }
                }
            }
            // las motas no cuentan
            if (cuantos < w * h / 300 || masa / total < 0.015f) { lista += Mancha(Recorte(0f, 0f, 0f, 0f), 0f, 0f, -1f); continue }
            lista += Mancha(
                Recorte(x0.toFloat() / w, y0.toFloat() / h, (x1 - x0 + 1).toFloat() / w, (y1 - y0 + 1).toFloat() / h),
                mx / masa / w, my / masa / h, masa / total,
            )
        }
        return lista.filter { it.peso > 0f }.sortedByDescending { it.peso }.take(6)
    }

    private val VECINOS = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)

    // ------------------------------------------------------------------ líneas

    /**
     * Rectas fuertes con la transformada de Hough (cada borde vota solo cerca de su orientación, así hay poco ruido),
     * comprobando luego cuánto de la recta se ve de verdad.
     */
    fun lineas(mag: FloatArray, ang: FloatArray, w: Int, h: Int): List<Linea> {
        val umbral = max(0.06f, percentil(mag, 0.86f))
        val diag = hypot(w.toFloat(), h.toFloat())
        val nRho = (2 * diag).toInt() + 1
        val nTheta = 180
        val acc = FloatArray(nTheta * nRho)
        val cosT = FloatArray(nTheta) { cos(it * PI / nTheta).toFloat() }
        val sinT = FloatArray(nTheta) { sin(it * PI / nTheta).toFloat() }
        for (yy in 1 until h - 1) for (xx in 1 until w - 1) {
            val i = yy * w + xx
            val m = mag[i]
            if (m < umbral) continue
            // la normal de la recta es la dirección del gradiente
            var t0 = ((ang[i] + PI) % PI / PI * nTheta).toInt()
            for (dt in -5..5) {
                val t = ((t0 + dt) % nTheta + nTheta) % nTheta
                val rho = xx * cosT[t] + yy * sinT[t]
                acc[t * nRho + (rho + diag).toInt().coerceIn(0, nRho - 1)] += m
            }
        }
        // picos con supresión de vecinos
        val picos = mutableListOf<Pair<Int, Int>>()
        val usados = BooleanArray(acc.size)
        repeat(14) {
            var mejor = -1; var valor = 0f
            for (k in acc.indices) if (!usados[k] && acc[k] > valor) { valor = acc[k]; mejor = k }
            if (mejor < 0 || valor <= 0f) return@repeat
            val t = mejor / nRho; val r = mejor % nRho
            picos += t to r
            for (dt in -7..7) for (dr in -5..5) {
                val tt = ((t + dt) % nTheta + nTheta) % nTheta
                // cerca de 0°/180° la recta «da la vuelta»: el rho cambia de signo
                val rr = if (t + dt < 0 || t + dt >= nTheta) nRho - 1 - (r + dr) else r + dr
                if (rr in 0 until nRho) usados[tt * nRho + rr] = true
            }
        }
        val res = mutableListOf<Linea>()
        for ((t, r) in picos) {
            val rho = r - diag
            val ct = cosT[t]; val st = sinT[t]
            // recorrer la recta y quedarse con el tramo con bordes (huecos de hasta 4 px)
            val px0 = ct * rho; val py0 = st * rho
            val dx = -st; val dy = ct
            var mejorIni = 0f; var mejorFin = -1f; var ini = Float.NaN; var ultimo = Float.NaN; var apoyo = 0
            var mejorApoyo = 0
            var s = -diag
            while (s <= diag) {
                val x = (px0 + dx * s).roundToInt(); val yy = (py0 + dy * s).roundToInt()
                if (x in 1 until w - 1 && yy in 1 until h - 1) {
                    var hay = false
                    loop@ for (oy in -1..1) for (ox in -1..1) {
                        val q = (yy + oy).coerceIn(0, h - 1) * w + (x + ox).coerceIn(0, w - 1)
                        if (mag[q] >= umbral * 0.8f) { hay = true; break@loop }
                    }
                    if (hay) {
                        if (ini.isNaN() || s - ultimo > 4f) { ini = s; apoyo = 0 }
                        ultimo = s; apoyo++
                        if (ultimo - ini > mejorFin - mejorIni) { mejorIni = ini; mejorFin = ultimo; mejorApoyo = apoyo }
                    }
                }
                s += 1f
            }
            val largo = mejorFin - mejorIni
            if (largo < min(w, h) * 0.22f || mejorApoyo < largo * 0.55f) continue
            val ax = (px0 + dx * mejorIni) / w; val ay = (py0 + dy * mejorIni) / h
            val bx = (px0 + dx * mejorFin) / w; val by = (py0 + dy * mejorFin) / h
            // ángulo de la recta en la foto (0 = horizontal), con y hacia abajo
            var a = Math.toDegrees(atan2((by - ay) * h, (bx - ax) * w).toDouble()).toFloat()
            if (a > 90f) a -= 180f
            if (a < -90f) a += 180f
            res += Linea(ax, ay, bx, by, a, (largo / max(w, h)).coerceIn(0f, 1f))
        }
        return res.sortedByDescending { it.fuerza }
    }

    /** El horizonte: una recta casi horizontal que cruza casi toda la foto, con cambio claro de luz o color de un lado a otro. */
    fun horizonte(lineas: List<Linea>, y: FloatArray, u: FloatArray, w: Int, h: Int): Horizonte2? {
        var mejor: Horizonte2? = null
        for (l in lineas) {
            if (abs(l.angulo) > 9f) continue
            val tramo = abs(l.x1 - l.x0)
            if (tramo < 0.55f) continue
            val yc = l.yEn(0.5f)
            if (yc !in 0.08f..0.92f) continue
            // luz y color por encima y por debajo, en franjas de ~8 % del alto
            val franja = max(2, h / 12)
            var arriba = 0f; var abajo = 0f; var azulA = 0f; var azulB = 0f; var na = 0; var nb = 0
            for (xx in 0 until w step 2) {
                val yl = (l.yEn((xx + 0.5f) / w) * h).toInt()
                for (k in 2..franja) {
                    val ya = yl - k; val yb = yl + k
                    if (ya in 0 until h) { arriba += y[ya * w + xx]; azulA += u[ya * w + xx]; na++ }
                    if (yb in 0 until h) { abajo += y[yb * w + xx]; azulB += u[yb * w + xx]; nb++ }
                }
            }
            if (na == 0 || nb == 0) continue
            val salto = abs(arriba / na - abajo / nb) + abs(azulA / na - azulB / nb) * 1.5f
            val f = (tramo * 0.6f + l.fuerza * 0.4f) * (salto / 0.12f).coerceIn(0f, 1.3f)
            if (mejor == null || f > mejor.fuerza) mejor = Horizonte2(yc, l.angulo, f.coerceIn(0f, 1f))
        }
        return mejor?.takeIf { it.fuerza > 0.18f }
    }

    /**
     * El punto de fuga: el sitio hacia el que van varias rectas largas e inclinadas. Para que cuente, las rectas tienen
     * que *ir* hacia él (el punto queda en una punta o más allá, no en medio: dos rectas que se cruzan en X no son una
     * calle) y llegar desde lados distintos (o ser al menos tres con giros bien distintos). Así los bordes curvos de un
     * plato, unos tentáculos o el pelo de un perro no se toman por una perspectiva.
     */
    fun fuga(lineas: List<Linea>, mag: FloatArray? = null, ang: FloatArray? = null, w: Int = 0, h: Int = 0): Fuga? {
        val inclinadas = lineas.filter { abs(it.angulo) in 12f..80f && it.fuerza > 0.22f }
        if (inclinadas.size < 2) return null
        val bordes = if (mag != null && ang != null) BordesFuertes(mag, ang, w, h) else null
        // lo que apunta hacia un punto cualquiera de la foto (las texturas, el ruido): un punto de fuga destaca sobre eso
        val fondo = bordes?.let { b ->
            val valores = mutableListOf<Float>()
            for (j in 0..5) for (i in 0..5) valores += b.convergencia(-0.1f + 1.2f * i / 5f, -0.1f + 1.2f * j / 5f)
            valores.sorted()[valores.size / 2]
        } ?: 0f
        var mejor: Fuga? = null
        for (i in inclinadas.indices) for (j in i + 1 until inclinadas.size) {
            val a = inclinadas[i]; val b = inclinadas[j]
            // que no sean casi paralelas
            if (abs(a.angulo - b.angulo) < 16f) continue
            val p = corte(a, b) ?: continue
            if (p.first !in -0.1f..1.1f || p.second !in -0.1f..1.1f) continue
            var peso = 0f; var cuantas = 0; var izquierda = 0; var derecha = 0
            var giroMin = 180f; var giroMax = -180f; var larga = 0f
            for (l in inclinadas) {
                if (l.distancia(p.first, p.second) > 0.03f) continue
                if (parametro(l, p.first, p.second) in 0.22f..0.78f) continue
                peso += l.fuerza; cuantas++
                larga = max(larga, l.fuerza)
                val mx = (l.x0 + l.x1) / 2f
                if (mx < p.first - 0.04f) izquierda++ else if (mx > p.first + 0.04f) derecha++
                // el giro de la recta vista desde el punto (0..180), para medir cuánto abanico hacen
                val g = Math.toDegrees(atan2(((l.y0 + l.y1) / 2f - p.second).toDouble(), (mx - p.first).toDouble())).toFloat()
                giroMin = min(giroMin, g); giroMax = max(giroMax, g)
            }
            val enfrentadas = izquierda > 0 && derecha > 0
            val abanico = giroMax - giroMin
            val vale = larga > 0.3f && when {
                cuantas >= 3 -> enfrentadas || abanico > 35f
                cuantas == 2 -> enfrentadas && peso > 0.85f
                else -> false
            }
            if (!vale) continue
            var f = (peso / 1.6f).coerceIn(0f, 1f) * (if (enfrentadas) 1f else 0.8f)
            // y en toda la foto, que muchos bordes apunten de verdad hacia el punto (en una calle, casi todos)
            var apoyo = 0f
            if (bordes != null) {
                apoyo = bordes.convergencia(p.first, p.second) - fondo
                if (apoyo < 0.06f) continue
                f *= (apoyo / 0.16f).coerceIn(0.4f, 1f)
            }
            if (mejor == null || f > mejor.fuerza) mejor = Fuga(p.first, p.second, f, cuantas, apoyo)
        }
        return mejor
    }

    /** Los bordes fuertes e inclinados de la foto (del 15 % más marcado), con su dirección, para medir hacia dónde apuntan. */
    class BordesFuertes(mag: FloatArray, ang: FloatArray, private val w: Int, private val h: Int) {
        private val x: FloatArray; private val y: FloatArray; private val c: FloatArray; private val s: FloatArray; private val m: FloatArray

        init {
            val umbral = percentil(mag, 0.85f)
            // solo los bordes inclinados (12°..78°): los horizontales y los verticales «apuntan» a cualquier punto de su
            // misma altura o columna y harían de cualquier punto del horizonte un punto de fuga
            val idx = (0 until w * h).filter {
                val xx = it % w; val yy = it / w
                xx in 1 until w - 1 && yy in 1 until h - 1 && mag[it] >= umbral && mag[it] > 0f &&
                    abs(cos(ang[it])) > 0.21f && abs(sin(ang[it])) > 0.21f
            }
            x = FloatArray(idx.size) { (idx[it] % w).toFloat() }; y = FloatArray(idx.size) { (idx[it] / w).toFloat() }
            c = FloatArray(idx.size) { cos(ang[idx[it]]) }; s = FloatArray(idx.size) { sin(ang[idx[it]]) }
            m = FloatArray(idx.size) { mag[idx[it]] }
        }

        /**
         * Qué parte de los bordes fuertes apunta hacia un punto (0 = lo que saldría por azar, 1 = todos). Un borde
         * apunta al punto si su gradiente es perpendicular a la dirección hacia él (±7°).
         */
        fun convergencia(fx: Float, fy: Float): Float {
            val px = fx * w; val py = fy * h
            val cerca = 0.06f * hypot(w.toFloat(), h.toFloat())
            var si = 0f; var todo = 0f
            for (k in x.indices) {
                val dx = px - x[k]; val dy = py - y[k]
                val d = hypot(dx, dy)
                if (d < cerca) continue
                todo += m[k]
                if (abs(c[k] * dx + s[k] * dy) < TOLERANCIA * d) si += m[k]
            }
            if (todo <= 0f) return 0f
            return ((si / todo - AZAR) / (1f - AZAR)).coerceIn(0f, 1f)
        }

        private companion object {
            const val TOLERANCIA = 0.122f // sin 7°
            val AZAR = (2.0 * Math.asin(TOLERANCIA.toDouble()) / PI).toFloat()
        }
    }

    /** Dónde cae la proyección de un punto sobre el tramo de una recta: 0 en un extremo, 1 en el otro. */
    private fun parametro(l: Linea, px: Float, py: Float): Float {
        val dx = l.x1 - l.x0; val dy = l.y1 - l.y0
        val d = (dx * dx + dy * dy).coerceAtLeast(1e-8f)
        return ((px - l.x0) * dx + (py - l.y0) * dy) / d
    }

    private fun corte(a: Linea, b: Linea): Pair<Float, Float>? {
        val d1x = a.x1 - a.x0; val d1y = a.y1 - a.y0
        val d2x = b.x1 - b.x0; val d2y = b.y1 - b.y0
        val den = d1x * d2y - d1y * d2x
        if (abs(den) < 1e-6f) return null
        val t = ((b.x0 - a.x0) * d2y - (b.y0 - a.y0) * d2x) / den
        return (a.x0 + d1x * t) to (a.y0 + d1y * t)
    }

    // ------------------------------------------------------------------ simetría

    /**
     * El mejor eje vertical de simetría (0..1) y cuánto se parecen las dos mitades (0..1), si se parecen. Se mira el
     * gradiente horizontal con signo ([gx]): en un espejo, un borde que sube a la izquierda baja a la derecha. Las franjas
     * horizontales (mar, cielo, campos) no tienen gradiente horizontal, así que no cuentan como simetría.
     */
    fun simetria(gx: FloatArray, y: FloatArray, w: Int, h: Int): Pair<Float, Float>? {
        var mejor: Pair<Float, Float>? = null
        var c = (w * 0.3f).toInt()
        while (c <= (w * 0.7f).toInt()) {
            val media = min(c, w - 1 - c)
            if (media < w * 0.24f) { c++; continue }
            var num = 0f; var da = 0f; var db = 0f; var sa = 0f; var sb = 0f; var n = 0
            var luz = 0f; var energia = 0f
            for (j in 0 until h step 2) for (d in 1..media) {
                val a = gx[j * w + c - d]; val b = -gx[j * w + c + d]
                sa += a; sb += b; n++
                energia += abs(a) + abs(b)
                luz += abs(y[j * w + c - d] - y[j * w + c + d])
            }
            val ma = sa / n; val mb = sb / n
            for (j in 0 until h step 2) for (d in 1..media) {
                val a = gx[j * w + c - d] - ma; val b = -gx[j * w + c + d] - mb
                num += a * b; da += a * a; db += b * b
            }
            val corr = if (da > 1e-6f && db > 1e-6f) num / sqrt(da * db) else 0f
            val parecidoLuz = 1f - (luz / n / 0.2f).coerceIn(0f, 1f)
            // tiene que haber estructura vertical para hablar de simetría (una pared lisa o el mar no cuentan)
            val estructura = (energia / (2f * n) / 0.06f).coerceIn(0f, 1f)
            val f = (corr.coerceAtLeast(0f) * 0.75f + parecidoLuz * 0.25f) * estructura * (0.85f + 0.3f * media / (w / 2f))
            if (mejor == null || f > mejor.second) mejor = (c + 0.5f) / w to f.coerceIn(0f, 1f)
            c++
        }
        return mejor?.takeIf { it.second > 0.45f }
    }
}

/** Por qué un encuadre es bueno (lo que se dice en la marca del visor). */
enum class Regla(val nombre: String, val motivo: String) {
    TERCIOS("Tercios", "Lo importante en un punto fuerte"),
    SIMETRIA("Simetría", "Simétrico: todo al centro"),
    HORIZONTE_BAJO("Más cielo", "Horizonte abajo: gana el cielo"),
    HORIZONTE_ALTO("Más suelo", "Horizonte arriba: gana el primer plano"),
    PERSPECTIVA("Perspectiva", "Las líneas llevan la mirada al fondo"),
    CERCA("Más cerca", "Solo lo importante, sin nada que distraiga"),
    AIRE("Aire", "Espacio hacia donde mira"),
    MINIMALISTA("Minimalista", "Mucho aire alrededor: limpia y tranquila"),
    RETRATO("Retrato", "La persona bien colocada, nada cortado"),
}

/** Un encuadre propuesto: el recorte (0..1 de lo que ves), el zoom que supone, su nota 0..100 y por qué. */
data class Candidato(val recorte: Recorte, val zoom: Float, val nota: Int, val regla: Regla, val plano: Plano? = null) {
    val motivo get() = regla.motivo
}

/**
 * El compositor: entre cientos de recortes posibles (tamaños y sitios), los que mejor colocan la escena según las
 * reglas de siempre — tercios, simetría, horizonte fuera del centro, puntos de fuga, nada importante cortado, bordes
 * limpios y lo más grande posible — más las de los retratos ([Encuadrador]). Devuelve los mejores, distintos entre sí.
 */
object Compositor {

    /** El recorte más grande con la proporción; [girada] = con el móvil en horizontal (el 9:16 es un 16:9). */
    private fun maximo(proporcion: Proporcion, ancho: Int, alto: Int, girada: Boolean) =
        if (girada) Encaje.maximoGirado(proporcion, ancho, alto) else proporcion.maximo(ancho, alto)

    /** La nota (0..100) de lo que ves ahora mismo, tal cual. */
    fun notaActual(l: LecturaEscena, proporcion: Proporcion, anchoImagen: Int, altoImagen: Int, girada: Boolean = false): Int {
        val m = Mapas(l)
        val base = maximo(proporcion, anchoImagen, altoImagen, girada)
        return nota(puntuar(base, l, m, 1f).first)
    }

    fun candidatos(
        l: LecturaEscena,
        proporcion: Proporcion,
        anchoImagen: Int,
        altoImagen: Int,
        zoomMaximo: Float = 3f,
        cuantos: Int = 3,
        girada: Boolean = false,
    ): List<Candidato> {
        val m = Mapas(l)
        val base = maximo(proporcion, anchoImagen, altoImagen, girada)
        val todos = mutableListOf<Triple<Recorte, Float, Pair<Float, Regla>>>()
        val minimo = max(1f / zoomMaximo, 0.34f)
        var s = 1f
        while (s >= minimo - 1e-4f) {
            val w = base.ancho * s; val h = base.alto * s
            val pasos = if (s > 0.97f) 0 else 12
            for (iy in 0..pasos) for (ix in 0..pasos) {
                val x = if (pasos == 0) base.x else base.x + (base.ancho - w) * ix / pasos
                val y = if (pasos == 0) base.y else base.y + (base.alto - h) * iy / pasos
                val r = Recorte(x, y, w, h)
                todos += Triple(r, s, puntuar(r, l, m, s))
            }
            s -= 0.06f
        }
        todos.sortByDescending { it.third.first }
        val elegidos = mutableListOf<Triple<Recorte, Float, Pair<Float, Regla>>>()
        for (c in todos) {
            if (elegidos.size >= cuantos) break
            val parecido = elegidos.any { e -> e.first.solape(c.first) > 0.5f || (e.third.second == c.third.second && e.first.solape(c.first) > 0.3f) }
            // los demás tienen que valer la pena (no proponer cualquier cosa por llenar)
            if (!parecido && (elegidos.isEmpty() || c.third.first > elegidos[0].third.first - 2.2f)) elegidos += c
        }
        return elegidos.map { (r, esc, p) ->
            val plano = if (p.second == Regla.RETRATO) Encuadrador.proponer(l.sujetos, proporcion, anchoImagen, altoImagen, girada = girada).plano else null
            Candidato(r, 1f / esc, nota(p.first), p.second, plano)
        }
    }

    /** De la puntuación interna a una nota que se entiende: ~50 algo normal, 80+ muy bien. */
    fun nota(p: Float): Int = (100f / (1f + exp(-(p - 2.2f) / 0.9f))).roundToInt().coerceIn(1, 99)

    /** Las sumas acumuladas (para medir cualquier rectángulo en un paso). */
    class Mapas(val l: LecturaEscena) {
        val w = l.vista.ancho
        val h = l.vista.alto
        val s = Integral(l.atencion, w, h)
        val sx = Integral(FloatArray(w * h) { l.atencion[it] * ((it % w) + 0.5f) / w }, w, h)
        val sy = Integral(FloatArray(w * h) { l.atencion[it] * ((it / w) + 0.5f) / h }, w, h)
        val b = Integral(l.bordes, w, h)
        val total = s.suma(0f, 0f, 1f, 1f).coerceAtLeast(1e-5f)
        val bordesMedios = b.suma(0f, 0f, 1f, 1f) / (w * h)
    }

    /** La puntuación de un recorte y la regla que más la sube. */
    fun puntuar(r: Recorte, l: LecturaEscena, m: Mapas, escala: Float): Pair<Float, Regla> {
        val terminos = mutableMapOf<Regla, Float>()
        var p = 0f
        val area = r.area
        val dentro = m.s.suma(r.x, r.y, r.derecha, r.abajo)
        val contenido = dentro / m.total
        val densidad = (dentro / area) / m.total
        // 1) que entre lo importante y quede «lleno» de lo importante
        p += 1.3f * contenido + 0.5f * min(densidad / 2.2f, 1f)

        // 2) no cortar lo importante: la atención en una franja fina junto a cada borde
        val bx = 0.035f * r.ancho; val byy = 0.035f * r.alto
        val bandas = floatArrayOf(
            m.s.media(r.x, r.y, r.x + bx, r.abajo), m.s.media(r.derecha - bx, r.y, r.derecha, r.abajo),
            m.s.media(r.x, r.y, r.derecha, r.y + byy), m.s.media(r.x, r.abajo - byy, r.derecha, r.abajo),
        )
        bandas.sortDescending()
        val mediaDentro = (dentro / area / (m.w * m.h)).coerceAtLeast(1e-4f)
        val corte = (bandas[0] + bandas[1]) / 2f
        p -= 1.6f * max(0f, corte / mediaDentro - 0.75f).coerceAtMost(2f)

        // 3) bordes limpios: sin mucho detalle suelto en el 8 % de fuera (distrae)
        val fx = 0.08f * r.ancho; val fy = 0.08f * r.alto
        val bordeFuera = (m.b.suma(r.x, r.y, r.derecha, r.abajo) - m.b.suma(r.x + fx, r.y + fy, r.derecha - fx, r.abajo - fy)) /
            ((area - (r.ancho - 2 * fx) * (r.alto - 2 * fy)) * m.w * m.h).coerceAtLeast(1e-4f)
        val bordeDentro = m.b.media(r.x, r.y, r.derecha, r.abajo).coerceAtLeast(1e-4f)
        p -= 0.45f * max(0f, bordeFuera / bordeDentro - 1.05f).coerceAtMost(1.5f)

        // 4) dónde cae lo principal: puntos fuertes (tercios), o el centro si la escena es simétrica
        val principal = l.manchas.firstOrNull { r.dentro(it.cx, it.cy) }
        val (cx, cy) = if (principal != null) principal.cx to principal.cy
        else if (dentro > 1e-4f) m.sx.suma(r.x, r.y, r.derecha, r.abajo) / dentro to m.sy.suma(r.x, r.y, r.derecha, r.abajo) / dentro
        else r.centroX to r.centroY
        val u = (cx - r.x) / r.ancho; val v = (cy - r.y) / r.alto
        val tercios = PUNTOS.minOf { (a, b) -> hypot((u - a) * 1.1f, v - b) }
        val terciosT = 1.5f * exp(-(tercios / 0.085f) * (tercios / 0.085f))
        terminos[Regla.TERCIOS] = terciosT
        val sim = l.simetria
        if (sim != null && sim.first in r.x..r.derecha) {
            val eje = (sim.first - r.x) / r.ancho
            // el eje en el centro y el recorte que abarca las dos mitades por igual
            val centrado = exp(-((eje - 0.5f) / 0.035f) * ((eje - 0.5f) / 0.035f))
            terminos[Regla.SIMETRIA] = 2.0f * sim.second * centrado
        }
        // lo principal grande y en el centro también vale (un detalle que llena)
        val pesoPrincipal = principal?.let { it.caja.area / area } ?: 0f
        if (pesoPrincipal > 0.3f) terminos[Regla.CERCA] = 1.1f * exp(-(hypot(u - 0.5f, v - 0.47f) / 0.12f).let { it * it }) * min(pesoPrincipal / 0.4f, 1.2f)
        // minimalista: algo pequeño y bien colocado en mucho aire limpio
        if (principal != null && pesoPrincipal in 0.01f..0.12f && bordeDentro < m.bordesMedios * 1.1f) terminos[Regla.MINIMALISTA] = terciosT * 0.9f

        // 5) el horizonte fuera del centro y recto
        l.horizonte?.let { hz ->
            if (hz.y in r.y..r.abajo) {
                val hy = (hz.y - r.y) / r.alto
                val enTercio = max(campana(hy, 2f / 3f, 0.07f), campana(hy, 1f / 3f, 0.07f))
                val centro = campana(hy, 0.5f, 0.06f)
                val t = hz.fuerza * (1.4f * enTercio - 1.0f * centro - if (hy < 0.12f || hy > 0.88f) 0.5f else 0f)
                if (t > 0f) terminos[if (hy > 0.5f) Regla.HORIZONTE_BAJO else Regla.HORIZONTE_ALTO] = t else p += t
            }
        }

        // 6) el punto de fuga dentro, en el centro o en un tercio
        l.fuga?.let { f ->
            if (r.dentro(f.x, f.y)) {
                val fu = (f.x - r.x) / r.ancho; val fv = (f.y - r.y) / r.alto
                val d = min(hypot(fu - 0.5f, fv - 0.5f), PUNTOS.minOf { (a, b) -> hypot(fu - a, fv - b) })
                // cuánto se cree que es una perspectiva de verdad (los bordes de toda la foto apuntando ahí)
                val creible = ((f.apoyo - 0.08f) / 0.1f).coerceIn(0f, 1f)
                terminos[Regla.PERSPECTIVA] = 1.6f * f.fuerza * creible * exp(-(d / 0.09f) * (d / 0.09f))
            } else p -= 0.3f * f.fuerza * ((f.apoyo - 0.08f) / 0.1f).coerceIn(0f, 1f)
        }

        // 7) personas: las reglas de los retratos (aire sobre la cabeza, no cortar por las articulaciones…)
        val personas = l.sujetos.filter { it.tipo != Sujeto.Tipo.OBJETO }
        if (personas.isNotEmpty()) {
            val planos = listOf(Plano.GENERAL, Plano.MEDIO, Plano.PRIMER)
            val mejorPlano = planos.maxOf { Encuadrador.puntuar(r, l.sujetos, it, escala) }
            terminos[Regla.RETRATO] = (mejorPlano / 3.5f).coerceIn(-2f, 2.2f)
            // mirada: aire hacia donde mira
            personas.firstOrNull { it.tipo == Sujeto.Tipo.CARA && abs(it.mirada) > 0.3f }?.let { c ->
                val pos = (c.caja.centroX - r.x) / r.ancho
                val bien = if (c.mirada > 0) pos < 0.45f else pos > 0.55f
                if (bien) terminos[Regla.AIRE] = 0.8f * abs(c.mirada)
            }
        }

        // 8) mejor cuanto menos zoom (más calidad), un poco
        p += 0.55f * escala

        // la regla que más aporta se lleva el mérito; las demás suman con menos peso
        val orden = terminos.entries.sortedByDescending { it.value }
        val mejor = orden.firstOrNull()
        if (mejor != null) {
            p += mejor.value
            for (k in 1 until orden.size) p += orden[k].value.coerceAtLeast(0f) * 0.35f
        }
        val regla = mejor?.takeIf { it.value > 0.25f }?.key ?: if (escala < 0.8f) Regla.CERCA else Regla.TERCIOS
        return p to regla
    }

    private val PUNTOS = listOf(1f / 3f to 1f / 3f, 2f / 3f to 1f / 3f, 1f / 3f to 2f / 3f, 2f / 3f to 2f / 3f)

    private fun campana(x: Float, c: Float, a: Float): Float { val d = (x - c) / a; return exp(-d * d) }
}

/** Suma de una capa en cualquier rectángulo, en un paso (tabla de sumas acumuladas). */
class Integral(capa: FloatArray, val w: Int, val h: Int) {
    private val t = DoubleArray((w + 1) * (h + 1))

    init {
        for (y in 0 until h) {
            var fila = 0.0
            for (x in 0 until w) {
                fila += capa[y * w + x]
                t[(y + 1) * (w + 1) + x + 1] = t[y * (w + 1) + x + 1] + fila
            }
        }
    }

    /** Suma en el rectángulo de coordenadas 0..1 (con fracciones de píxel por los bordes, aproximado al píxel). */
    fun suma(x0: Float, y0: Float, x1: Float, y1: Float): Float {
        val a = (x0 * w).roundToInt().coerceIn(0, w); val b = (x1 * w).roundToInt().coerceIn(0, w)
        val c = (y0 * h).roundToInt().coerceIn(0, h); val d = (y1 * h).roundToInt().coerceIn(0, h)
        if (b <= a || d <= c) return 0f
        return (t[d * (w + 1) + b] - t[c * (w + 1) + b] - t[d * (w + 1) + a] + t[c * (w + 1) + a]).toFloat()
    }

    fun media(x0: Float, y0: Float, x1: Float, y1: Float): Float {
        val a = (x0 * w).roundToInt().coerceIn(0, w); val b = (x1 * w).roundToInt().coerceIn(0, w)
        val c = (y0 * h).roundToInt().coerceIn(0, h); val d = (y1 * h).roundToInt().coerceIn(0, h)
        val n = max(1, (b - a) * (d - c))
        return suma(x0, y0, x1, y1) / n
    }
}

/**
 * Cuánto se ha movido la imagen entre dos fotogramas (al mover el móvil), para que el encuadre elegido se quede pegado
 * a la escena: busca el desplazamiento que mejor encaja una imagen con la otra, primero en grueso y luego en fino.
 * Las dos se normalizan (media 0, desviación 1) para que un cambio de exposición no despiste.
 */
object Movimiento {
    /** Desplazamiento del contenido (dx, dy en 0..1 de la imagen): lo que estaba en p ahora está en p + d. */
    fun estimar(antes: FloatArray, ahora: FloatArray, w: Int, h: Int): Pair<Float, Float> {
        val (fx, fy) = enPixeles(normalizar(antes), normalizar(ahora), w, h)
        return fx.toFloat() / w to fy.toFloat() / h
    }

    /** Lo mismo con las dos ya normalizadas, en píxeles enteros. */
    internal fun enPixeles(a: FloatArray, b: FloatArray, w: Int, h: Int): Pair<Int, Int> {
        // en grueso: la mitad de tamaño, hasta ±18 % del lado
        val (a2, w2, h2) = mitad(a, w, h)
        val (b2, _, _) = mitad(b, w, h)
        val busca = max(2, (min(w2, h2) * 0.18f).toInt())
        val (gx, gy) = mejor(a2, b2, w2, h2, 0, 0, busca)
        // en fino: tamaño entero, ±2 px alrededor
        return mejor(a, b, w, h, gx * 2, gy * 2, 2)
    }

    private fun mejor(a: FloatArray, b: FloatArray, w: Int, h: Int, cx: Int, cy: Int, r: Int): Pair<Int, Int> {
        val t = tabla(a, b, w, h, cx, cy, r)
        val lado = 2 * r + 1
        var mejor = Float.MAX_VALUE; var bx = cx; var by = cy
        for (j in 0 until lado) for (i in 0 until lado) {
            val dx = cx - r + i; val dy = cy - r + j
            // un poco a favor de no moverse (para que no tiemble con imágenes lisas)
            val coste = t[j * lado + i] + 0.002f * (abs(dx) + abs(dy))
            if (coste < mejor) { mejor = coste; bx = dx; by = dy }
        }
        return bx to by
    }

    /**
     * La diferencia media (en desviaciones) de cada desplazamiento de [cx] − [r] .. [cx] + [r] (y lo mismo en vertical),
     * fila a fila: la casilla (i, j) es el desplazamiento (cx − r + i, cy − r + j). Compara solo el centro, con margen.
     */
    internal fun tabla(a: FloatArray, b: FloatArray, w: Int, h: Int, cx: Int, cy: Int, r: Int): FloatArray {
        val lado = 2 * r + 1
        val t = FloatArray(lado * lado) { Float.MAX_VALUE }
        val mx = (w * 0.2f).toInt() + abs(cx) + r; val my = (h * 0.2f).toInt() + abs(cy) + r
        for (dy in cy - r..cy + r) for (dx in cx - r..cx + r) {
            var s = 0f; var n = 0
            var y = my
            while (y < h - my) {
                var x = mx
                while (x < w - mx) {
                    val yb = y + dy; val xb = x + dx
                    if (yb in 0 until h && xb in 0 until w) { s += abs(a[y * w + x] - b[yb * w + xb]); n++ }
                    x += 1
                }
                y += 1
            }
            if (n > 0) t[(dy - cy + r) * lado + (dx - cx + r)] = s / n
        }
        return t
    }

    internal fun normalizar(c: FloatArray): FloatArray {
        val m = c.average().toFloat()
        val d = sqrt(c.fold(0.0) { s, x -> s + (x - m) * (x - m) }.toFloat() / c.size).coerceAtLeast(1e-3f)
        return FloatArray(c.size) { (c[it] - m) / d }
    }

    private fun mitad(c: FloatArray, w: Int, h: Int): Triple<FloatArray, Int, Int> {
        val nw = w / 2; val nh = h / 2
        return Triple(FloatArray(nw * nh) { i ->
            val x = (i % nw) * 2; val y = (i / nw) * 2
            (c[y * w + x] + c[y * w + x + 1] + c[(y + 1) * w + x] + c[(y + 1) * w + x + 1]) / 4f
        }, nw, nh)
    }
}

/**
 * Cuánto se mueve la imagen, fotograma a fotograma, sin ir perdiendo: lo de [Movimiento.estimar] (búsqueda amplia,
 * en píxeles enteros) dice más o menos dónde mirar, y contra un fotograma clave se afina por debajo del píxel. Así los
 * movimientos lentos (menos de medio píxel por fotograma, que antes se redondeaban a cero cada vez) se van sumando y el
 * encuadre elegido no se queda atrás ni deriva con el temblor de la mano. Si la clave y lo de fotograma a fotograma no
 * cuadran (la escena ha cambiado, un salto), manda lo de siempre y la clave se renueva.
 */
class Seguimiento {
    private var antes: FloatArray? = null
    private var clave: FloatArray? = null
    private var ancho = 0
    private var alto = 0
    /** Lo que se ha movido la imagen (en píxeles) desde la clave hasta el último fotograma. */
    private var desdeX = 0f
    private var desdeY = 0f

    /** Cuántas veces se ha renovado la clave por moverse mucho, y cuántas por no cuadrar (para las pruebas). */
    var renovaciones = 0
        private set
    var descuadres = 0
        private set

    /** Empieza de cero (al empezar a buscar o con un cambio de zoom, que no es un desplazamiento). */
    fun olvidar() {
        antes = null
        clave = null
        desdeX = 0f
        desdeY = 0f
    }

    /** Un fotograma (su luz, [w] × [h]): cuánto se ha movido el contenido desde el anterior (dx, dy en 0..1). */
    fun paso(luz: FloatArray, w: Int, h: Int): Pair<Float, Float> {
        val b = Movimiento.normalizar(luz)
        val a = antes
        val k = clave
        if (a == null || k == null || w != ancho || h != alto || a.size != b.size) {
            antes = b; clave = b; ancho = w; alto = h; desdeX = 0f; desdeY = 0f
            return 0f to 0f
        }
        val (fx, fy) = Movimiento.enPixeles(a, b, w, h)
        val esperadoX = desdeX + fx
        val esperadoY = desdeY + fy
        val cx = kotlin.math.round(esperadoX).toInt()
        val cy = kotlin.math.round(esperadoY).toInt()
        var dx = fx.toFloat()
        var dy = fy.toFloat()
        var bien = abs(cx) <= (w * 0.18f).toInt() && abs(cy) <= (h * 0.18f).toInt()
        if (bien) {
            val r = 2
            val lado = 2 * r + 1
            val t = Movimiento.tabla(k, b, w, h, cx, cy, r)
            var m = 0
            for (i in t.indices) if (t[i] < t[m]) m = i
            val i = m % lado
            val j = m / lado
            val sx = cx - r + i + afinar(t, lado, i, j, 1)
            val sy = cy - r + j + afinar(t, lado, i, j, lado)
            bien = i in 1 until lado - 1 && j in 1 until lado - 1 && t[m] < COSTE_MALO &&
                abs(sx - esperadoX) <= DESACUERDO && abs(sy - esperadoY) <= DESACUERDO
            if (bien) {
                dx = sx - desdeX; dy = sy - desdeY
                desdeX = sx; desdeY = sy
                if (abs(sx) > RENOVAR * w || abs(sy) > RENOVAR * h) {
                    clave = b; desdeX = 0f; desdeY = 0f; renovaciones++
                }
            }
        }
        if (!bien) {
            clave = b; desdeX = 0f; desdeY = 0f; descuadres++
        }
        antes = b
        return dx / w to dy / h
    }

    /** Afina un mínimo entero con sus dos vecinas en un eje ([paso] 1 = horizontal, el lado = vertical): en V, la forma del coste. */
    private fun afinar(t: FloatArray, lado: Int, i: Int, j: Int, paso: Int): Float {
        val p = j * lado + i
        val enBorde = if (paso == 1) i == 0 || i == lado - 1 else j == 0 || j == lado - 1
        if (enBorde) return 0f
        val menos = t[p - paso]; val cero = t[p]; val mas = t[p + paso]
        val den = 2f * (if (menos >= mas) menos - cero else mas - cero)
        if (den <= 1e-9f) return 0f
        return ((menos - mas) / den).coerceIn(-0.5f, 0.5f)
    }

    private companion object {
        /** La clave se renueva pasado este desplazamiento (fracción del lado): queda poco en común. */
        const val RENOVAR = 0.12f
        /** Con esta diferencia media (en desviaciones) ya no se parece. */
        const val COSTE_MALO = 0.6f
        /** Píxeles de diferencia entre la clave y lo de fotograma a fotograma para no fiarse de la clave. */
        const val DESACUERDO = 1.5f
    }
}

/**
 * El encuadre que has elegido de los propuestos, pegado a la escena: se mueve con la imagen al mover el móvil y crece
 * al hacer zoom. Dice qué hacer para llegar («mueve el móvil a la derecha», «haz zoom») y cuándo encaja.
 */
class Objetivo(recorte: Recorte, val candidato: Candidato) {
    var recorte: Recorte = recorte
        private set

    data class Estado(val encaja: Boolean, val parecido: Float, val consejo: String)

    /** La imagen se ha movido [dx], [dy] (0..1) y el zoom ha pasado de [zoomAntes] a [zoomAhora]. */
    fun mover(dx: Float, dy: Float, zoomAntes: Float = 1f, zoomAhora: Float = 1f) {
        val k = if (zoomAntes > 0f) zoomAhora / zoomAntes else 1f
        val r = recorte
        // el zoom agranda todo desde el centro
        val cx = (r.centroX - 0.5f) * k + 0.5f + dx
        val cy = (r.centroY - 0.5f) * k + 0.5f + dy
        recorte = Recorte.centrado(cx, cy, r.ancho * k, r.alto * k)
    }

    /**
     * Cómo vas: encaja cuando el encuadre elegido ocupa lo que ves (centrado y del tamaño, con un margen). El consejo
     * va primero a centrar (si haces zoom con el encuadre a un lado, se te escapa) y luego al tamaño.
     * [hayZoom] = la cámara puede acercar más; [zoom] = el zoom puesto ahora.
     */
    fun estado(lleno: Recorte = Recorte.TODO, hayZoom: Boolean = true, zoom: Float = 1f): Estado {
        val r = recorte
        val dx = r.centroX - lleno.centroX
        val dy = r.centroY - lleno.centroY
        val tam = r.ancho / lleno.ancho
        val errorSitio = hypot(dx, dy) / 0.06f
        val errorTam = abs(kotlin.math.ln(tam.coerceAtLeast(0.05f))) / 0.12f
        val parecido = exp(-(errorSitio * errorSitio + errorTam * errorTam) / 2f)
        val encaja = abs(dx) < SITIO && abs(dy) < SITIO && tam in TAM_MIN..TAM_MAX
        val es = java.util.Locale.forLanguageTag("es")
        val consejo = when {
            encaja -> "¡Así! Dispara"
            // mucho más grande que lo que ves: primero abrir, si no no se ve ni dónde está
            tam > 1.3f -> if (zoom > 1.05f) "Quita un poco de zoom" else "Aléjate un paso"
            abs(dx) >= SITIO && abs(dx) >= abs(dy) -> if (dx > 0) "Mueve el móvil a la derecha" else "Mueve el móvil a la izquierda"
            abs(dy) >= SITIO -> if (dy > 0) "Baja un poco el móvil" else "Sube un poco el móvil"
            tam < TAM_MIN -> if (hayZoom) "Haz zoom ×" + String.format(es, "%.1f", zoom / tam) else "Acércate un paso"
            else -> if (zoom > 1.05f) "Quita un poco de zoom" else "Aléjate un paso"
        }
        return Estado(encaja, parecido, consejo)
    }

    private companion object {
        const val SITIO = 0.045f
        const val TAM_MIN = 0.88f
        const val TAM_MAX = 1.14f
    }

    /** Si se ha salido mucho de lo que ves, se da por perdido (se vuelve a escanear). */
    val perdido get() = recorte.derecha < -0.25f || recorte.x > 1.25f || recorte.abajo < -0.25f || recorte.y > 1.25f
}
