package com.nocheconfy.iridia.logica

import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Lo que da textura de película y depende de los vecinos o del sitio del píxel (por eso no cabe en la tabla 3D).
 * Todo determinista con su semilla: la misma foto revelada dos veces sale igual.
 */
data class Efectos(
    /** Grano 0..1 y su tamaño en píxeles de una foto de 12 MP (se escala con la foto). */
    val grano: Float = 0f,
    val tamanoGrano: Float = 1.2f,
    /** Grano de color (0 = solo luz, 1 = cada canal a su aire). */
    val granoColor: Float = 0.15f,
    /** Halación: el halo rojizo alrededor de las luces fuertes, como en la película de cine. 0..1. */
    val halacion: Float = 0f,
    /** Fugas de luz por el borde, 0..1. */
    val fugas: Float = 0f,
    /** Polvo y pelusas, 0..1. */
    val polvo: Float = 0f,
    /** Viñeta: >0 oscurece las esquinas, <0 las aclara. −1..1. */
    val vineta: Float = 0f,
    val semilla: Int = 7,
    /** Aberración cromática: hacia los bordes el rojo se abre y el azul se cierra, como en las lentes baratas. 0..1. */
    val aberracion: Float = 0f,
    /** Sensor CCD de las compactas digitales de los 2000: menos resolución, nitidez «digital» y ruido de color en las sombras. 0..1. */
    val ccd: Float = 0f,
    /** Flash duro de compacta: el centro se quema y enfría, los bordes caen a oscuro. 0..1. */
    val destello: Float = 0f,
    /** Bruma: un brillo suave que se abre desde las luces (lente sucia, filtro de niebla). 0..1. */
    val bruma: Float = 0f,
    /**
     * Cinta de vídeo (VHS): el color corrido a la derecha y borroso de lado, la luz blanda, las líneas de la tele,
     * un temblor de línea a línea y la franja de ruido de abajo cuando el cabezal no acaba de leer. 0..1.
     */
    val cinta: Float = 0f,
    /** Vídeo entrelazado (las cámaras DV): cada línea impar algo movida y más oscura, como un fotograma de vídeo. 0..1. */
    val entrelazado: Float = 0f,
    /** Compresión de antes: cuadritos de 8×8 en las zonas lisas, como los JPEG y los vídeos de poca calidad. 0..1. */
    val bloques: Float = 0f,
    /** Píxeles gordos de las cámaras de móvil de los 2000 (de VGA para abajo). 0..1. */
    val pixelado: Float = 0f,
    /** Resplandor de ensueño: toda la imagen con un velo luminoso (filtro de niebla fina, lente un poco sucia). 0..1. */
    val resplandor: Float = 0f,
    /** Sin nitidez: la blandura de la película escaneada sin «enfocar» (lo contrario del procesador digital). 0..1. */
    val blando: Float = 0f,
) {
    val nada get() = grano == 0f && halacion == 0f && fugas == 0f && polvo == 0f && vineta == 0f && aberracion == 0f && ccd == 0f &&
        destello == 0f && bruma == 0f && cinta == 0f && entrelazado == 0f && bloques == 0f && pixelado == 0f && resplandor == 0f && blando == 0f

    fun por(t: Float) = copy(
        grano = grano * t, halacion = halacion * t, fugas = fugas * t, polvo = polvo * t, vineta = vineta * t,
        aberracion = aberracion * t, ccd = ccd * t, destello = destello * t, bruma = bruma * t,
        cinta = cinta * t, entrelazado = entrelazado * t, bloques = bloques * t, pixelado = pixelado * t, resplandor = resplandor * t, blando = blando * t,
    )

    /** Aplica los efectos (la imagen ya revelada). */
    fun aplicar(img: Imagen): Imagen {
        if (nada) return img.copia()
        val w = img.ancho
        val h = img.alto
        val n = w * h
        val r = FloatArray(n)
        val g = FloatArray(n)
        val b = FloatArray(n)
        for (i in 0 until n) {
            val p = img.pixeles[i]
            r[i] = Color.r(p) / 255f; g[i] = Color.g(p) / 255f; b[i] = Color.b(p) / 255f
        }
        // escala: los tamaños están pensados para una foto de ~4000 px de lado largo
        val escala = max(w, h) / 4000f

        if (blando > 0f) blando(r, g, b, w, h, escala)
        if (destello > 0f) destello(r, g, b, w, h)
        if (halacion > 0f) halacion(r, g, b, w, h, escala)
        if (bruma > 0f) bruma(r, g, b, w, h, escala)
        if (resplandor > 0f) resplandor(r, g, b, w, h, escala)
        if (fugas > 0f) fugas(r, g, b, w, h)
        if (aberracion > 0f) aberracion(r, g, b, w, h)
        if (ccd > 0f) ccd(r, g, b, w, h)
        if (pixelado > 0f) pixelado(r, g, b, w, h)
        if (bloques > 0f) bloques(r, g, b, w, h)
        if (cinta > 0f) cinta(r, g, b, w, h)
        if (entrelazado > 0f) entrelazado(r, g, b, w, h)
        if (vineta != 0f) vineta(r, g, b, w, h)
        if (grano > 0f) grano(r, g, b, w, h, escala)
        if (polvo > 0f) polvo(r, g, b, w, h, escala)

        val out = Imagen(w, h)
        for (i in 0 until n) out.pixeles[i] = Color.deFloat(r[i], g[i], b[i], Color.a(img.pixeles[i]))
        return out
    }

    private fun halacion(r: FloatArray, g: FloatArray, b: FloatArray, w: Int, h: Int, escala: Float) {
        // máscara de las luces fuertes → desenfocada → se suma en rojo anaranjado por encima (modo trama)
        val mascara = FloatArray(w * h) { Mates.suave(0.72f, 0.98f, Color.luma(r[it], g[it], b[it])) }
        val radio = max(1, (40f * escala).toInt())
        val halo = Mates.desenfocar(mascara, w, h, radio)
        for (i in halo.indices) {
            val k = halo[i] * halacion
            r[i] = trama(r[i], 1.0f * k)
            g[i] = trama(g[i], 0.32f * k)
            b[i] = trama(b[i], 0.12f * k)
        }
    }

    private fun destello(r: FloatArray, g: FloatArray, b: FloatArray, w: Int, h: Int) {
        // la luz del flash cae con la distancia: el centro (un poco por encima, donde suele estar la cara) recibe mucha
        val cx = w / 2f
        val cy = h * 0.44f
        val radio = max(w, h) * 0.62f
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            val dx = (x - cx) / radio
            val dy = (y - cy) / radio
            val d2 = dx * dx + dy * dy
            val luz = 1f / (1f + d2 * 4.5f)
            val ganancia = Mates.lerp(1f, 0.42f + 1.15f * luz, destello)
            val l = Color.luma(r[i], g[i], b[i])
            // brillo duro en lo que ya era claro (piel, frentes), frío como el xenón
            val brillo = Mates.suave(0.5f, 0.92f, l * ganancia) * luz * 0.45f * destello
            r[i] = trama(r[i] * ganancia * (1f - 0.03f * destello), brillo * 0.96f)
            g[i] = trama(g[i] * ganancia, brillo)
            b[i] = trama(b[i] * ganancia * (1f + 0.05f * destello * luz), brillo)
        }
    }

    private fun bruma(r: FloatArray, g: FloatArray, b: FloatArray, w: Int, h: Int, escala: Float) {
        // las luces, con su color, desenfocadas mucho y sumadas en trama
        val radio = max(1, (70f * escala).toInt())
        val mr = FloatArray(w * h)
        val mg = FloatArray(w * h)
        val mb = FloatArray(w * h)
        for (i in mr.indices) {
            val m = Mates.suave(0.45f, 0.95f, Color.luma(r[i], g[i], b[i]))
            mr[i] = r[i] * m; mg[i] = g[i] * m; mb[i] = b[i] * m
        }
        val br = Mates.desenfocar(mr, w, h, radio)
        val bg = Mates.desenfocar(mg, w, h, radio)
        val bb = Mates.desenfocar(mb, w, h, radio)
        val k = 0.85f * bruma
        for (i in br.indices) {
            r[i] = trama(r[i], br[i] * k)
            g[i] = trama(g[i], bg[i] * k)
            b[i] = trama(b[i], bb[i] * k)
        }
    }

    private fun aberracion(r: FloatArray, g: FloatArray, b: FloatArray, w: Int, h: Int) {
        // el rojo se ve un poco más grande y el azul un poco más pequeño: franjas de color hacia las esquinas
        val r0 = r.copyOf()
        val b0 = b.copyOf()
        val cx = (w - 1) / 2f
        val cy = (h - 1) / 2f
        val k = 0.0045f * aberracion
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            val dx = x - cx
            val dy = y - cy
            r[i] = muestra(r0, w, h, cx + dx * (1f - k), cy + dy * (1f - k))
            b[i] = muestra(b0, w, h, cx + dx * (1f + k), cy + dy * (1f + k))
        }
    }

    private fun ccd(r: FloatArray, g: FloatArray, b: FloatArray, w: Int, h: Int) {
        val lado = max(w, h)
        // 1. la resolución de entonces: de ~4000 px a ~1300 px de lado largo (en las miniaturas no hace falta)
        val objetivo = Mates.lerp(4000f, 1300f, ccd)
        if (lado > objetivo * 1.05f) {
            val f = lado / objetivo
            val nw = max(1, (w / f).toInt())
            val nh = max(1, (h / f).toInt())
            for (c in listOf(r, g, b)) {
                val baja = reescalar(Mates.desenfocar(c, w, h, max(1, (f / 2f).toInt()), 2), w, h, nw, nh)
                val vuelta = reescalar(baja, nw, nh, w, h)
                vuelta.copyInto(c)
            }
        }
        // 2. la nitidez «digital» del procesador de la cámara: bordes con halo
        val radio = max(1, lado / 1400)
        val cantidad = 0.9f * ccd
        for (c in listOf(r, g, b)) {
            val blando = Mates.desenfocar(c, w, h, radio, 2)
            for (i in c.indices) c[i] += (c[i] - blando[i]) * cantidad
        }
        // 3. ruido de color a manchas en las sombras (el del sensor, no el grano de la película)
        val celda = max(1.5f, lado / 900f)
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            val l = Color.luma(r[i], g[i], b[i]).coerceIn(0f, 1f)
            val sombra = (1f - l) * (1f - l)
            val n1 = valor(x / celda, y / celda, semilla + 5) - 0.5f
            val n2 = valor(x / celda + 9.1f, y / celda, semilla + 6) - 0.5f
            val n3 = valor(x / (celda * 0.6f), y / (celda * 0.6f), semilla + 7) - 0.5f
            val k = ccd * sombra
            r[i] += n1 * 0.16f * k + n3 * 0.05f * k
            g[i] += -(n1 + n2) * 0.05f * k + n3 * 0.05f * k
            b[i] += n2 * 0.2f * k + n3 * 0.05f * k
        }
    }

    private fun blando(r: FloatArray, g: FloatArray, b: FloatArray, w: Int, h: Int, escala: Float) {
        // un desenfoque pequeño mezclado con la foto: los bordes pierden el «filo» digital
        val radio = max(1, (3f * escala).toInt())
        val k = 0.7f * blando
        for (c in listOf(r, g, b)) {
            val d = Mates.desenfocar(c, w, h, radio, 2)
            for (i in c.indices) c[i] = Mates.lerp(c[i], d[i], k)
        }
    }

    private fun resplandor(r: FloatArray, g: FloatArray, b: FloatArray, w: Int, h: Int, escala: Float) {
        // la imagen entera muy desenfocada, sumada en trama: un velo de luz que sale de todo, más de lo claro
        val radio = max(2, (55f * escala).toInt())
        val br = Mates.desenfocar(r, w, h, radio)
        val bg = Mates.desenfocar(g, w, h, radio)
        val bb = Mates.desenfocar(b, w, h, radio)
        for (i in br.indices) {
            val l = Color.luma(br[i], bg[i], bb[i])
            val k = resplandor * (0.25f + 0.4f * Mates.suave(0.3f, 0.9f, l))
            r[i] = trama(r[i], br[i] * k)
            g[i] = trama(g[i], bg[i] * k)
            b[i] = trama(b[i], bb[i] * k)
        }
    }

    private fun pixelado(r: FloatArray, g: FloatArray, b: FloatArray, w: Int, h: Int) {
        // a la resolución de un móvil de entonces y de vuelta, sin suavizar: de 1200 a 160 píxeles «gordos» en el
        // lado largo (igual en la foto entera que en la miniatura)
        val lado = max(w, h)
        val celdas = Mates.lerp(1200f, 160f, pixelado)
        val celda = (lado / celdas).coerceAtLeast(1f)
        if (celda < 1.5f) return
        for (c in listOf(r, g, b)) {
            val o = c.copyOf()
            for (y in 0 until h) {
                val sy = ((kotlin.math.floor(y / celda) + 0.5f) * celda).toInt().coerceIn(0, h - 1)
                for (x in 0 until w) {
                    val sx = ((kotlin.math.floor(x / celda) + 0.5f) * celda).toInt().coerceIn(0, w - 1)
                    c[y * w + x] = o[sy * w + sx]
                }
            }
        }
    }

    private fun bloques(r: FloatArray, g: FloatArray, b: FloatArray, w: Int, h: Int) {
        // por cada cuadrado de 8×8 (escalado a la foto): si es liso, se aplana hacia su media y su color se
        // redondea a pocos niveles, como hacía la compresión con poca calidad; en los bordes casi no se nota
        val t = max(4, max(w, h) / 220)
        val niveles = Mates.lerp(64f, 10f, bloques)
        for (by in 0 until h step t) for (bx in 0 until w step t) {
            val x1 = minOf(w, bx + t); val y1 = minOf(h, by + t)
            var sr = 0f; var sg = 0f; var sb = 0f; var n = 0
            for (y in by until y1) for (x in bx until x1) { val i = y * w + x; sr += r[i]; sg += g[i]; sb += b[i]; n++ }
            val mr = sr / n; val mg = sg / n; val mb = sb / n
            var dif = 0f
            for (y in by until y1) for (x in bx until x1) { val i = y * w + x; dif += kotlin.math.abs(r[i] - mr) + kotlin.math.abs(g[i] - mg) + kotlin.math.abs(b[i] - mb) }
            val liso = 1f - Mates.suave(0.02f, 0.12f, dif / n)
            val k = bloques * (0.35f + 0.6f * liso)
            for (y in by until y1) for (x in bx until x1) {
                val i = y * w + x
                r[i] = Mates.lerp(r[i], kotlin.math.round(Mates.lerp(r[i], mr, liso) * niveles) / niveles, k)
                g[i] = Mates.lerp(g[i], kotlin.math.round(Mates.lerp(g[i], mg, liso) * niveles) / niveles, k)
                b[i] = Mates.lerp(b[i], kotlin.math.round(Mates.lerp(b[i], mb, liso) * niveles) / niveles, k)
            }
        }
    }

    private fun cinta(r: FloatArray, g: FloatArray, b: FloatArray, w: Int, h: Int) {
        // a luz y color (como la cinta: la luz con algo de detalle, el color mucho menos)
        val n = w * h
        val y = FloatArray(n); val u = FloatArray(n); val v = FloatArray(n)
        for (i in 0 until n) {
            val l = Color.luma(r[i], g[i], b[i]); y[i] = l; u[i] = b[i] - l; v[i] = r[i] - l
        }
        // 1. el color, borroso de lado y corrido a la derecha (~1 % del ancho), y un poco más saturado
        val radioColor = max(2, (w * 0.012f * cinta).toInt())
        val corrido = (w * 0.008f * cinta).toInt()
        fun deLado(c: FloatArray, radio: Int): FloatArray {
            val o = FloatArray(n)
            for (yy in 0 until h) {
                var s = 0f; val fila = yy * w
                for (x in -radio..radio) s += c[fila + x.coerceIn(0, w - 1)]
                for (x in 0 until w) {
                    o[fila + x] = s / (2 * radio + 1)
                    s += c[fila + (x + radio + 1).coerceAtMost(w - 1)] - c[fila + (x - radio).coerceAtLeast(0)]
                }
            }
            return o
        }
        val uu = deLado(u, radioColor); val vv = deLado(v, radioColor)
        // 2. la luz, algo blanda de lado (la cinta perdía detalle horizontal)
        val yy = deLado(y, max(1, (w * 0.0016f * cinta).toInt()))
        val franjaIni = 0.9f; val franjaFin = 0.96f
        for (fila in 0 until h) {
            // el temblor de cada línea y, abajo, la franja que se tuerce con ruido
            val enFranja = fila.toFloat() / h in franjaIni..franjaFin
            val temblor = (kotlin.math.sin(fila * 0.37f + semilla) * 0.6f + (Mates.ruido(fila, 3, semilla) - 0.5f) * 0.8f) * cinta * w * 0.0012f
            val tuerce = if (enFranja) (Mates.ruido(fila / 3, 9, semilla) - 0.3f) * w * 0.03f * cinta else 0f
            val oscura = if (fila % 3 == 2) 1f - 0.07f * cinta else 1f
            for (x in 0 until w) {
                val i = fila * w + x
                val sx = (x - temblor - tuerce).toInt().coerceIn(0, w - 1)
                val cx = (sx - corrido).coerceIn(0, w - 1)
                val l = Mates.lerp(y[fila * w + sx], yy[fila * w + sx], 0.6f)
                val cu = uu[fila * w + cx] * (1f + 0.25f * cinta)
                val cv = vv[fila * w + cx] * (1f + 0.25f * cinta)
                var rr = (l + cv) * oscura
                var bb = (l + cu) * oscura
                var gg = ((l - 0.299f * (l + cv) - 0.114f * (l + cu)) / 0.587f) * oscura
                if (enFranja) {
                    // la franja de ruido: puntos blancos sueltos
                    val chispa = Mates.ruido(x / 2, fila, semilla + 13)
                    if (chispa > 0.93f) { rr = trama(rr, 0.7f * cinta); gg = trama(gg, 0.7f * cinta); bb = trama(bb, 0.7f * cinta) }
                }
                r[i] = rr; g[i] = gg; b[i] = bb
            }
        }
        // el negro de la cinta nunca era negro del todo
        for (i in 0 until n) { r[i] = trama(r[i], 0.04f * cinta); g[i] = trama(g[i], 0.04f * cinta); b[i] = trama(b[i], 0.05f * cinta) }
    }

    private fun entrelazado(r: FloatArray, g: FloatArray, b: FloatArray, w: Int, h: Int) {
        // las líneas de un campo y del otro no son del mismo instante: las impares, un pelín corridas y más oscuras
        val paso = max(1, h / 540)
        val corrido = max(1, (w * 0.0025f * entrelazado).toInt())
        for (fila in 0 until h) {
            if ((fila / paso) % 2 == 0) continue
            val k = 1f - 0.12f * entrelazado
            val o = fila * w
            val cr = r.copyOfRange(o, o + w); val cg = g.copyOfRange(o, o + w); val cb = b.copyOfRange(o, o + w)
            for (x in 0 until w) {
                val sx = (x - corrido).coerceIn(0, w - 1)
                r[o + x] = cr[sx] * k; g[o + x] = cg[sx] * k; b[o + x] = cb[sx] * k
            }
        }
    }

    private fun fugas(r: FloatArray, g: FloatArray, b: FloatArray, w: Int, h: Int) {
        // dos o tres manchas cálidas que entran desde un borde, colocadas por la semilla
        val cuantas = 2 + (Mates.ruido(1, 2, semilla) * 2).toInt()
        val manchas = (0 until cuantas).map { k ->
            val borde = (Mates.ruido(k, 11, semilla) * 4).toInt()
            val t = Mates.ruido(k, 23, semilla)
            val (cx, cy) = when (borde) {
                0 -> t to -0.05f
                1 -> 1.05f to t
                2 -> t to 1.05f
                else -> -0.05f to t
            }
            val radio = 0.25f + 0.35f * Mates.ruido(k, 37, semilla)
            val tono = Mates.ruido(k, 41, semilla)
            // de ámbar a rojo magenta
            Triple(Triple(cx, cy, radio), 1f, Triple(1f, 0.45f + 0.35f * (1 - tono), 0.15f + 0.3f * tono))
        }
        val lado = max(w, h).toFloat()
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            for ((pos, _, col) in manchas) {
                val dx = (x / lado) - pos.first * w / lado
                val dy = (y / lado) - pos.second * h / lado
                val d = sqrt(dx * dx + dy * dy) / pos.third
                if (d >= 1f) continue
                val k = (1f - d) * (1f - d) * fugas
                r[i] = trama(r[i], col.first * k)
                g[i] = trama(g[i], col.second * k)
                b[i] = trama(b[i], col.third * k)
            }
        }
    }

    private fun vineta(r: FloatArray, g: FloatArray, b: FloatArray, w: Int, h: Int) {
        val cx = w / 2f
        val cy = h / 2f
        val radio = sqrt(cx * cx + cy * cy)
        for (y in 0 until h) for (x in 0 until w) {
            val d = sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy)) / radio
            val m = Mates.suave(0.45f, 1.05f, d) * vineta
            val i = y * w + x
            if (m >= 0f) {
                val k = 1f - m * 0.6f
                r[i] *= k; g[i] *= k; b[i] *= k
            } else {
                r[i] = trama(r[i], -m * 0.5f); g[i] = trama(g[i], -m * 0.5f); b[i] = trama(b[i], -m * 0.5f)
            }
        }
    }

    private fun grano(r: FloatArray, g: FloatArray, b: FloatArray, w: Int, h: Int, escala: Float) {
        // ruido a celdas del tamaño del grano, suavizado entre celdas; más fuerte en los tonos medios (como la plata)
        val celda = max(1f, tamanoGrano * escala * 1.5f)
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            val fx = x / celda
            val fy = y / celda
            val n = valor(fx, fy, semilla) - 0.5f
            val l = Color.luma(r[i], g[i], b[i])
            val medio = 4f * l * (1f - l) * 0.85f + 0.15f
            val k = n * grano * 0.22f * medio
            if (granoColor > 0f) {
                val cr = (valor(fx + 17.3f, fy, semilla + 1) - 0.5f) * granoColor
                val cb = (valor(fx, fy + 31.7f, semilla + 2) - 0.5f) * granoColor
                r[i] += k + cr * grano * 0.08f * medio
                g[i] += k
                b[i] += k + cb * grano * 0.08f * medio
            } else {
                r[i] += k; g[i] += k; b[i] += k
            }
        }
    }

    private fun polvo(r: FloatArray, g: FloatArray, b: FloatArray, w: Int, h: Int, escala: Float) {
        val motas = (40 * polvo).toInt() + 3
        for (k in 0 until motas) {
            val px = Mates.ruido(k, 101, semilla) * w
            val py = Mates.ruido(k, 103, semilla) * h
            val claro = Mates.ruido(k, 107, semilla) > 0.4f
            val esPelo = Mates.ruido(k, 109, semilla) > 0.82f
            val tam = (1.5f + 4f * Mates.ruido(k, 113, semilla)) * max(0.5f, escala * 2f)
            val fuerza = 0.25f + 0.5f * Mates.ruido(k, 127, semilla)
            if (esPelo) {
                // una pelusa: un trazo curvo fino
                val largo = tam * 14f
                val ang = Mates.ruido(k, 131, semilla) * 6.283f
                val curva = (Mates.ruido(k, 137, semilla) - 0.5f) * 0.08f
                var a = ang
                var x = px
                var y = py
                var paso = 0f
                while (paso < largo) {
                    marcar(r, g, b, w, h, x.toInt(), y.toInt(), claro, fuerza * 0.8f)
                    x += cos(a); y += sin(a); a += curva; paso += 1f
                }
            } else {
                val rad = tam.toInt().coerceAtLeast(1)
                for (dy in -rad..rad) for (dx in -rad..rad) {
                    val d = sqrt((dx * dx + dy * dy).toFloat()) / rad
                    if (d <= 1f) marcar(r, g, b, w, h, (px + dx).toInt(), (py + dy).toInt(), claro, fuerza * (1f - d * d))
                }
            }
        }
    }

    private fun marcar(r: FloatArray, g: FloatArray, b: FloatArray, w: Int, h: Int, x: Int, y: Int, claro: Boolean, k: Float) {
        if (x !in 0 until w || y !in 0 until h) return
        val i = y * w + x
        if (claro) {
            r[i] = trama(r[i], k); g[i] = trama(g[i], k); b[i] = trama(b[i], k)
        } else {
            val m = 1f - k * 0.8f
            r[i] *= m; g[i] *= m; b[i] *= m
        }
    }

    companion object {
        /** Lee una capa en un punto con decimales (bilineal, con el borde repetido). */
        fun muestra(c: FloatArray, w: Int, h: Int, x: Float, y: Float): Float {
            val xx = x.coerceIn(0f, (w - 1).toFloat())
            val yy = y.coerceIn(0f, (h - 1).toFloat())
            val x0 = xx.toInt()
            val y0 = yy.toInt()
            val x1 = minOf(x0 + 1, w - 1)
            val y1 = minOf(y0 + 1, h - 1)
            val tx = xx - x0
            val ty = yy - y0
            return Mates.lerp(Mates.lerp(c[y0 * w + x0], c[y0 * w + x1], tx), Mates.lerp(c[y1 * w + x0], c[y1 * w + x1], tx), ty)
        }

        /** Cambia el tamaño de una capa (bilineal). */
        fun reescalar(c: FloatArray, w: Int, h: Int, nw: Int, nh: Int): FloatArray {
            val out = FloatArray(nw * nh)
            val sx = w.toFloat() / nw
            val sy = h.toFloat() / nh
            for (y in 0 until nh) for (x in 0 until nw) out[y * nw + x] = muestra(c, w, h, (x + 0.5f) * sx - 0.5f, (y + 0.5f) * sy - 0.5f)
            return out
        }

        /** Modo trama (screen): aclara sin pasarse del blanco. */
        fun trama(a: Float, b: Float) = 1f - (1f - a.coerceIn(0f, 1f)) * (1f - b.coerceIn(0f, 1f))

        /** Ruido de valor suave (interpolado entre celdas). */
        fun valor(x: Float, y: Float, semilla: Int): Float {
            val x0 = kotlin.math.floor(x).toInt()
            val y0 = kotlin.math.floor(y).toInt()
            val tx = x - x0
            val ty = y - y0
            val sx = tx * tx * (3 - 2 * tx)
            val sy = ty * ty * (3 - 2 * ty)
            val a = Mates.ruido(x0, y0, semilla)
            val b = Mates.ruido(x0 + 1, y0, semilla)
            val c = Mates.ruido(x0, y0 + 1, semilla)
            val d = Mates.ruido(x0 + 1, y0 + 1, semilla)
            return Mates.lerp(Mates.lerp(a, b, sx), Mates.lerp(c, d, sx), sy)
        }
    }
}
