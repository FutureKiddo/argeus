package com.nocheconfy.argeus.logica

import java.time.LocalDateTime
import java.util.Locale
import kotlin.math.roundToInt

/** Un rectángulo en coordenadas 0..1 de la imagen (x, y = esquina de arriba a la izquierda). */
data class Recorte(val x: Float, val y: Float, val ancho: Float, val alto: Float) {
    val centroX get() = x + ancho / 2f
    val centroY get() = y + alto / 2f
    val derecha get() = x + ancho
    val abajo get() = y + alto
    val area get() = ancho * alto

    fun dentro(px: Float, py: Float) = px in x..derecha && py in y..abajo

    /** Lo que se solapan dos rectángulos (0..1, «intersección entre unión»). */
    fun solape(o: Recorte): Float {
        val ix = (minOf(derecha, o.derecha) - maxOf(x, o.x)).coerceAtLeast(0f)
        val iy = (minOf(abajo, o.abajo) - maxOf(y, o.y)).coerceAtLeast(0f)
        val i = ix * iy
        val u = area + o.area - i
        return if (u <= 0f) 0f else i / u
    }

    /** Cabe entero en la imagen. */
    fun ajustado(): Recorte {
        val w = ancho.coerceIn(0.01f, 1f)
        val h = alto.coerceIn(0.01f, 1f)
        return Recorte(x.coerceIn(0f, 1f - w), y.coerceIn(0f, 1f - h), w, h)
    }

    /** En píxeles de una imagen concreta. */
    fun enPixeles(w: Int, h: Int) = intArrayOf((x * w).roundToInt(), (y * h).roundToInt(), (ancho * w).roundToInt().coerceAtLeast(1), (alto * h).roundToInt().coerceAtLeast(1))

    companion object {
        val TODO = Recorte(0f, 0f, 1f, 1f)
        fun centrado(cx: Float, cy: Float, w: Float, h: Float) = Recorte(cx - w / 2f, cy - h / 2f, w, h)
    }
}

/** Las proporciones de la foto (alto entre ancho, en vertical como se sujeta el móvil). */
enum class Proporcion(val nombre: String, val ancho: Int, val alto: Int) {
    P3_4("3:4", 3, 4),
    P4_5("4:5", 4, 5),
    P1_1("1:1", 1, 1),
    P9_16("9:16", 9, 16),
    P2_3("2:3", 2, 3),
    ;

    val relacion get() = ancho.toFloat() / alto

    /** El recorte más grande con esta proporción dentro de una imagen de w×h píxeles, centrado. */
    fun maximo(w: Int, h: Int): Recorte {
        val imagen = w.toFloat() / h
        return if (imagen > relacion) {
            val a = relacion / imagen
            Recorte((1f - a) / 2f, 0f, a, 1f)
        } else {
            val a = imagen / relacion
            Recorte(0f, (1f - a) / 2f, 1f, a)
        }
    }
}

/** Datos de la toma, para el marco «Ficha» y para guardarlos con la foto. */
data class DatosToma(
    val focalEquivalente: Int? = null,
    val apertura: Float? = null,
    /** Tiempo de exposición en segundos. */
    val tiempo: Double? = null,
    val iso: Int? = null,
    val momento: LocalDateTime? = null,
    val pelicula: String? = null,
    val camara: String? = null,
    /** El negativo digital (DNG) que se guardó a la vez que la foto, si se pidió «RAW + JPEG». */
    val raw: String? = null,
    /** El modo del fabricante con el que se hizo («Noche», «HDR»…), si se usó uno. */
    val modo: String? = null,
    /** La foto lleva el mapa de ganancia de Ultra HDR (se ve con más luz en las pantallas que lo saben mostrar). */
    val ultraHdr: Boolean = false,
    /** Megapíxeles de la foto tal como salió del sensor. */
    val megapixeles: Float? = null,
    /**
     * Lo torcida que sale la foto por cómo estaba el móvil al disparar (grados; + = girada en el sentido de las agujas
     * del reloj), medido por el sensor en ese momento; null si no se sabía (mirando al suelo, sin sensor). El editor lo
     * usa para «Enderezar»; la foto no se endereza sola.
     */
    val inclinacion: Float? = null,
) {
    /** «26 mm · f/1.8 · 1/120 s · ISO 200» (solo lo que se sabe). */
    fun ficha(): String = listOfNotNull(
        focalEquivalente?.let { "$it mm" },
        apertura?.let { "f/" + String.format(Locale.ROOT, if (it < 10f) "%.1f" else "%.0f", it) },
        tiempo?.let { tiempoTexto(it) },
        iso?.let { "ISO $it" },
    ).joinToString(" · ")

    companion object {
        /** 1/120 s, 1/4 s, 0,5 s, 2 s… (como lo escriben las cámaras). */
        fun tiempoTexto(segundos: Double): String = when {
            segundos <= 0.0 -> "—"
            segundos < 0.3 -> "1/" + (1.0 / segundos).roundToInt() + " s"
            segundos < 1.0 -> String.format(Locale.forLanguageTag("es"), "%.1f s", segundos)
            else -> segundos.roundToInt().toString() + " s"
        }
    }
}

/** El marco con el que se exporta la foto. */
sealed class Marco {
    object Ninguno : Marco()

    /** Borde liso alrededor (grosor en % del lado corto). */
    data class Borde(val blanco: Boolean = true, val grosor: Float = 0.04f) : Marco()

    /** Instantánea: borde fino y abajo más grande, para escribir; [papel] = el color del papel (blanco, crema, negro…). */
    data class Instantanea(val texto: String = "", val papel: Int = PAPEL_BLANCO) : Marco()

    /** Tira de abajo con los datos de la toma, la película y la fecha. */
    data class Ficha(val oscura: Boolean = false) : Marco()

    /** La fecha naranja en la esquina, como las cámaras de carrete. */
    object Fecha : Marco()

    /** Bandas negras de cine (2,39:1). */
    object Cine : Marco()

    /** La pantalla de una videocámara de cinta: «▶ PLAY», «SP», la fecha y la hora en blanco. */
    object Cinta : Marco()

    /** Película instantánea despegable: borde oscuro con la orilla irregular de la química, más ancho por arriba. */
    data class Despegable(val semilla: Int = 3) : Marco()

    companion object {
        val PAPEL_BLANCO = Color.rgb(250, 250, 247)
        /** Los papeles de la instantánea, con su nombre. */
        val PAPELES: List<Pair<String, Int>> = listOf(
            "Blanco" to PAPEL_BLANCO,
            "Crema" to Color.rgb(242, 233, 214),
            "Negro" to Color.rgb(24, 24, 26),
            "Rosa" to Color.rgb(246, 205, 214),
            "Cielo" to Color.rgb(196, 222, 240),
            "Menta" to Color.rgb(203, 234, 216),
        )

        /** Si un papel es oscuro (la letra va en claro). */
        fun oscuro(c: Int) = Color.luma(Color.r(c) / 255f, Color.g(c) / 255f, Color.b(c) / 255f) < 0.45f
    }
}

/** Un texto que pinta el marco: dónde (0..1 del lienzo final), tamaño (en % del lado corto) y cómo. */
data class TextoMarco(
    val texto: String,
    val x: Float,
    val y: Float,
    val tamano: Float,
    val color: Int,
    val alinear: Alinear = Alinear.IZQUIERDA,
    val estilo: Estilo = Estilo.NORMAL,
) {
    enum class Alinear { IZQUIERDA, CENTRO, DERECHA }
    enum class Estilo {
        NORMAL, NEGRITA, DIGITOS,
        /** Letra de pantalla de vídeo: monoespaciada, blanca, con sombra oscura. */
        PANTALLA,
    }
}

/**
 * Cómo queda el lienzo final con su marco: tamaño, dónde va la foto, color de fondo y textos. [contorno], si lo hay, es
 * la orilla por dentro (0..1 del lienzo): fuera de ella se pinta el fondo encima de la foto (la orilla de la química).
 */
data class Maqueta(
    val ancho: Int,
    val alto: Int,
    val fondo: Int,
    val foto: IntArray,
    val textos: List<TextoMarco>,
    val contorno: List<Pair<Float, Float>>? = null,
) {
    override fun equals(other: Any?) = other is Maqueta && ancho == other.ancho && alto == other.alto && foto.contentEquals(other.foto) && textos == other.textos
    override fun hashCode() = ancho * 31 + alto
}

object Maquetador {
    private val BLANCO = Color.rgb(250, 250, 247)
    private val NEGRO = Color.rgb(0, 0, 0)
    private val NARANJA = Color.rgb(255, 146, 38)
    private val GRIS = Color.rgb(140, 140, 146)

    /** Coloca una foto de w×h en su marco. Los textos los pinta Android con estos datos. */
    fun maquetar(w: Int, h: Int, marco: Marco, datos: DatosToma = DatosToma()): Maqueta {
        val corto = minOf(w, h)
        return when (marco) {
            Marco.Ninguno -> Maqueta(w, h, NEGRO, intArrayOf(0, 0, w, h), emptyList())
            is Marco.Borde -> {
                val g = (corto * marco.grosor).roundToInt()
                Maqueta(w + 2 * g, h + 2 * g, if (marco.blanco) BLANCO else NEGRO, intArrayOf(g, g, w, h), emptyList())
            }
            is Marco.Instantanea -> {
                val g = (corto * 0.05f).roundToInt()
                val abajo = (corto * 0.22f).roundToInt()
                val W = w + 2 * g
                val H = h + g + abajo
                val tinta = if (Marco.oscuro(marco.papel)) Color.rgb(236, 236, 232) else Color.rgb(40, 40, 44)
                val textos = if (marco.texto.isBlank()) emptyList() else listOf(
                    TextoMarco(marco.texto, 0.5f, (h + g + abajo * 0.55f) / H, 0.05f, tinta, TextoMarco.Alinear.CENTRO),
                )
                Maqueta(W, H, marco.papel, intArrayOf(g, g, w, h), textos)
            }
            is Marco.Ficha -> {
                val g = (corto * 0.035f).roundToInt()
                val tira = (corto * 0.14f).roundToInt()
                val W = w + 2 * g
                val H = h + g + tira
                val fondo = if (marco.oscura) NEGRO else BLANCO
                val tinta = if (marco.oscura) BLANCO else NEGRO
                val linea = (h + g + tira * 0.42f) / H
                val linea2 = (h + g + tira * 0.72f) / H
                val fecha = datos.momento?.let { fechaLarga(it) } ?: ""
                val textos = buildList {
                    add(TextoMarco(datos.pelicula ?: "Argeus", g.toFloat() / W, linea, 0.032f, tinta, estilo = TextoMarco.Estilo.NEGRITA))
                    if (datos.ficha().isNotEmpty()) add(TextoMarco(datos.ficha(), g.toFloat() / W, linea2, 0.024f, GRIS))
                    if (fecha.isNotEmpty()) add(TextoMarco(fecha, 1f - g.toFloat() / W, linea, 0.024f, GRIS, TextoMarco.Alinear.DERECHA))
                    datos.camara?.let { add(TextoMarco(it, 1f - g.toFloat() / W, linea2, 0.024f, GRIS, TextoMarco.Alinear.DERECHA)) }
                }
                Maqueta(W, H, fondo, intArrayOf(g, g, w, h), textos)
            }
            Marco.Fecha -> {
                val texto = datos.momento?.let { fechaCamara(it) } ?: fechaCamara(LocalDateTime.now())
                Maqueta(
                    w, h, NEGRO, intArrayOf(0, 0, w, h),
                    listOf(TextoMarco(texto, 0.93f, 0.93f, 0.045f, NARANJA, TextoMarco.Alinear.DERECHA, TextoMarco.Estilo.DIGITOS)),
                )
            }
            Marco.Cinta -> {
                val m = datos.momento ?: LocalDateTime.now()
                val blanco = Color.rgb(246, 246, 240)
                Maqueta(
                    w, h, NEGRO, intArrayOf(0, 0, w, h),
                    listOf(
                        TextoMarco("▶ PLAY", 0.07f, 0.09f, 0.05f, blanco, TextoMarco.Alinear.IZQUIERDA, TextoMarco.Estilo.PANTALLA),
                        TextoMarco("SP", 0.93f, 0.09f, 0.05f, blanco, TextoMarco.Alinear.DERECHA, TextoMarco.Estilo.PANTALLA),
                        TextoMarco(fechaVideo(m), 0.93f, 0.885f, 0.045f, blanco, TextoMarco.Alinear.DERECHA, TextoMarco.Estilo.PANTALLA),
                        TextoMarco(String.format(Locale.ROOT, "%d:%02d:%02d", m.hour, m.minute, m.second), 0.93f, 0.945f, 0.045f, blanco, TextoMarco.Alinear.DERECHA, TextoMarco.Estilo.PANTALLA),
                    ),
                )
            }
            is Marco.Despegable -> {
                // bordes finos a los lados y abajo, más ancho arriba (donde estaba el sobre de la química)
                val g = (corto * 0.045f).roundToInt()
                val arriba = (corto * 0.1f).roundToInt()
                val W = w + 2 * g
                val H = h + arriba + g
                Maqueta(W, H, Color.rgb(24, 20, 17), intArrayOf(g, arriba, w, h), emptyList(), contornoDespegable(W, H, g, arriba, w, h, marco.semilla))
            }
            Marco.Cine -> {
                // la foto cabe entera en un lienzo 2,39:1 de su mismo ancho, o se recorta por arriba y abajo
                val alto = (w / 2.39f).roundToInt()
                if (alto <= h) Maqueta(w, alto, NEGRO, intArrayOf(0, -(h - alto) / 2, w, h), emptyList())
                else Maqueta(w, alto, NEGRO, intArrayOf(0, (alto - h) / 2, w, h), emptyList())
            }
        }
    }

    /**
     * La orilla irregular de la foto despegable: un polígono un poco metido en la foto, que entra y sale (la química
     * no llega igual a todas partes) y con lenguas más grandes en el borde de arriba. En 0..1 del lienzo.
     */
    fun contornoDespegable(W: Int, H: Int, g: Int, arriba: Int, w: Int, h: Int, semilla: Int): List<Pair<Float, Float>> {
        val corto = minOf(w, h).toFloat()
        val x0 = g.toFloat(); val y0 = arriba.toFloat(); val x1 = (g + w).toFloat(); val y1 = (arriba + h).toFloat()
        val puntos = mutableListOf<Pair<Float, Float>>()
        fun hacia(dentro: Float, lado: Int, k: Int, fuerza: Float): Float {
            // ruido suave por tramos + algún pico; [dentro] = cuánto se mete en la foto (en píxeles)
            val a = Mates.ruido(k, lado * 17 + 1, semilla)
            val b = Mates.ruido(k / 3, lado * 17 + 2, semilla)
            val pico = if (Mates.ruido(k, lado * 17 + 3, semilla) > 0.9f) 1.8f else 0f
            return dentro + corto * fuerza * (0.35f * a + 0.65f * b + pico * 0.5f)
        }
        val pasos = 48
        // arriba (de izquierda a derecha): la química entra más y a lenguas
        for (k in 0..pasos) puntos += (x0 + (x1 - x0) * k / pasos) to (y0 + hacia(0f, 0, k, 0.03f))
        // derecha (de arriba abajo)
        for (k in 1..pasos) puntos += (x1 - hacia(0f, 1, k, 0.008f)) to (y0 + (y1 - y0) * k / pasos)
        // abajo (de derecha a izquierda)
        for (k in 1..pasos) puntos += (x1 - (x1 - x0) * k / pasos) to (y1 - hacia(0f, 2, k, 0.012f))
        // izquierda (de abajo arriba)
        for (k in 1 until pasos) puntos += (x0 + hacia(0f, 3, k, 0.008f)) to (y1 - (y1 - y0) * k / pasos)
        return puntos.map { (x, y) -> x / W to y / H }
    }

    /** «DIC 25 2026», como la fecha de las videocámaras. */
    fun fechaVideo(m: LocalDateTime) = String.format(Locale.ROOT, "%s %d %d", MESES[m.monthValue - 1].uppercase(Locale.ROOT), m.dayOfMonth, m.year)

    /** «’26 12 23» como las cámaras compactas de carrete. */
    fun fechaCamara(m: LocalDateTime) = String.format(Locale.ROOT, "'%02d %02d %02d", m.year % 100, m.monthValue, m.dayOfMonth)

    private val MESES = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")
    fun fechaLarga(m: LocalDateTime) = String.format(Locale.ROOT, "%d %s %d · %02d:%02d", m.dayOfMonth, MESES[m.monthValue - 1], m.year, m.hour, m.minute)
}
