package com.nocheconfy.argeus.logica

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

/** Las plantillas de collage, con cuántas fotos admite cada una. */
enum class Plantilla(val nombre: String, val minimo: Int, val maximo: Int) {
    CUADRICULA("Cuadrícula", 2, 9),
    FOTOMATON("Fotomatón", 2, 4),
    REVISTA("Revista", 2, 5),
    POLAROIDS("Instantáneas", 2, 6),
    ;

    fun admite(n: Int) = n in minimo..maximo
}

/** La forma del collage entero (en vertical, como se mira el móvil). */
enum class FormatoCollage(val nombre: String, val ancho: Int, val alto: Int) {
    CUADRADO("1:1", 1, 1),
    RETRATO("4:5", 4, 5),
    HISTORIA("9:16", 9, 16),
    ;

    /** Ancho entre alto. */
    val relacion get() = ancho.toFloat() / alto

    /** Los píxeles del collage guardado: 2160 de ancho (lo que piden las redes para verse nítido). */
    fun pixeles(): Pair<Int, Int> = ANCHO to (ANCHO.toFloat() * alto / ancho).roundToInt()

    companion object { const val ANCHO = 2160 }
}

/**
 * Un hueco del collage: el rectángulo (0..1 del lienzo), qué foto va (su número en la lista), el giro en grados y si es
 * una instantánea (tarjeta blanca con la foto dentro y más borde abajo).
 */
data class Hueco(val foto: Int, val x: Float, val y: Float, val ancho: Float, val alto: Float, val giro: Float = 0f, val instantanea: Boolean = false) {
    val derecha get() = x + ancho
    val abajo get() = y + alto

    /** Dónde va la foto dentro del hueco (en una instantánea, dentro del borde blanco). 0..1 del hueco. */
    fun dentro(): Recorte = if (!instantanea) Recorte.TODO else Recorte(0.06f, 0.05f / TARJETA_ALTO, 0.88f, 0.88f * ALTO_FOTO / TARJETA_ALTO)

    companion object {
        /** En una instantánea la foto es un poco más alta que ancha. */
        const val ALTO_FOTO = 1.08f
        /** El alto de la tarjeta en anchos de tarjeta: borde de arriba, la foto y el borde grande de abajo. */
        const val TARJETA_ALTO = 0.88f * ALTO_FOTO + 0.05f + 0.2f
    }
}

/** Un texto del collage: la cabecera de la revista, la fecha del fotomatón. Posición 0..1, tamaño en % del ancho. */
data class TextoCollage(val texto: String, val x: Float, val y: Float, val tamano: Float, val alinear: TextoMarco.Alinear = TextoMarco.Alinear.IZQUIERDA, val negrita: Boolean = false)

/**
 * Un collage: las fotos (sus ids, en el orden de los huecos), la plantilla, la forma y cómo se ve (espacio, esquinas,
 * fondo). [variante] cambia la colocación sin cambiar las fotos («Otra forma»).
 */
data class Collage(
    val fotos: List<String>,
    val plantilla: Plantilla = Plantilla.CUADRICULA,
    val formato: FormatoCollage = FormatoCollage.RETRATO,
    /** Espacio entre las fotos y con el borde, en % del ancho (0..0.06). */
    val espacio: Float = 0.02f,
    /** Radio de las esquinas de cada foto, en % del ancho (0..0.08). */
    val esquinas: Float = 0.012f,
    val fondo: Int = Color.rgb(0, 0, 0),
    val variante: Int = 0,
    /** La cabecera de la revista (el mes) y la línea de la fecha. */
    val titulo: String = "",
    val subtitulo: String = "",
) {
    fun huecos(): List<Hueco> = Maquetista.huecos(this)
    fun textos(): List<TextoCollage> = Maquetista.textos(this)

    /** Cambia dos fotos de sitio. */
    fun cambiar(i: Int, j: Int): Collage {
        if (i == j || i !in fotos.indices || j !in fotos.indices) return this
        val l = fotos.toMutableList()
        val t = l[i]; l[i] = l[j]; l[j] = t
        return copy(fotos = l)
    }

    /** Una plantilla que admita estas fotos (si la elegida no puede, la cuadrícula, que admite de 2 a 9). */
    fun valida(): Collage = if (plantilla.admite(fotos.size)) this else copy(plantilla = Plantilla.CUADRICULA)

    /** El texto del fondo para lo que el fondo sea claro u oscuro. */
    val fondoClaro get() = Color.luma(fondo) > 0.55f

    companion object {
        const val MAX_ESPACIO = 0.06f
        const val MAX_ESQUINAS = 0.08f
        val FONDOS = listOf(Color.rgb(0, 0, 0), Color.rgb(250, 250, 247), Color.rgb(236, 228, 214), Color.rgb(195, 166, 255), Color.rgb(38, 38, 42))
    }
}

/** Reparte las fotos en los huecos según la plantilla. Todo en fracciones del lienzo (0..1). */
object Maquetista {

    fun huecos(c: Collage): List<Hueco> {
        val n = c.fotos.size.coerceIn(1, 9)
        val e = c.espacio.coerceIn(0f, Collage.MAX_ESPACIO)
        val rel = c.formato.relacion
        return when (c.plantilla) {
            Plantilla.CUADRICULA -> cuadricula(n, e, rel, c.variante)
            Plantilla.FOTOMATON -> fotomaton(n.coerceAtMost(4), e, rel, c.formato)
            Plantilla.REVISTA -> revista(n.coerceAtMost(5), e, rel, c.variante)
            Plantilla.POLAROIDS -> polaroids(n.coerceAtMost(6), rel, c.variante)
        }
    }

    fun textos(c: Collage): List<TextoCollage> {
        val rel = c.formato.relacion
        return when (c.plantilla) {
            Plantilla.REVISTA -> {
                val e = c.espacio.coerceIn(0.02f, Collage.MAX_ESPACIO)
                buildList {
                    if (c.titulo.isNotBlank()) add(TextoCollage(c.titulo, e, (e + CABECERA * 0.78f) * rel, 0.15f, negrita = true))
                    if (c.subtitulo.isNotBlank()) add(TextoCollage(c.subtitulo, 1f - e, (e + CABECERA * 0.78f) * rel, 0.032f, TextoMarco.Alinear.DERECHA))
                }
            }
            Plantilla.FOTOMATON -> {
                if (c.subtitulo.isBlank()) emptyList()
                else tiras(c.formato).map { (x, ancho) -> TextoCollage(c.subtitulo, x + ancho / 2f, 1f - PIE * 0.42f * rel, 0.032f * if (tiras(c.formato).size == 1) 1.4f else 1f, TextoMarco.Alinear.CENTRO, negrita = true) }
            }
            else -> emptyList()
        }
    }

    // ---------------------------------------------------------------- cuadrícula

    /**
     * Filas de fotos con el mismo ancho dentro de cada fila. Se elige el número de filas con el que las celdas se
     * parecen más a una foto vertical (3:4). La variante prueba la segunda mejor y da la vuelta al orden de las filas.
     */
    private fun cuadricula(n: Int, e: Float, rel: Float, variante: Int): List<Hueco> {
        val altoW = 1f / rel // el alto del lienzo en unidades de ancho
        val candidatos = (1..n).map { filas ->
            val cuantas = repartir(n, filas)
            val coste = cuantas.sumOf { k ->
                val w = (1f - (k + 1) * e) / k
                val h = (altoW - (filas + 1) * e) / filas
                abs(ln((w / h) / 0.75f)).toDouble()
            } / filas
            cuantas to coste
        }.sortedBy { it.second }
        val (cuantas0, _) = candidatos[(variante % 2).coerceAtMost(candidatos.size - 1)]
        val cuantas = if ((variante / 2) % 2 == 1) cuantas0.reversed() else cuantas0
        val filas = cuantas.size
        val h = (altoW - (filas + 1) * e) / filas
        var i = 0
        return buildList {
            cuantas.forEachIndexed { fila, k ->
                val w = (1f - (k + 1) * e) / k
                for (j in 0 until k) {
                    add(Hueco(i++, e + j * (w + e), (e + fila * (h + e)) * rel, w, h * rel))
                }
            }
        }
    }

    /** n en [filas] filas lo más igual posible (las que tienen menos, arriba: la foto grande primero). */
    private fun repartir(n: Int, filas: Int): List<Int> {
        val base = n / filas
        val resto = n % filas
        return List(filas) { f -> base + if (f >= filas - resto) 1 else 0 }
    }

    // ---------------------------------------------------------------- fotomatón

    /** Parte de abajo de cada tira, para la fecha (en unidades de ancho). */
    private const val PIE = 0.1f

    /** Las tiras (x, ancho): dos copias iguales una al lado de la otra, o una sola en el formato historia. */
    private fun tiras(f: FormatoCollage): List<Pair<Float, Float>> =
        if (f == FormatoCollage.HISTORIA) listOf(0.2f to 0.6f) else listOf(0.06f to 0.41f, 0.53f to 0.41f)

    private fun fotomaton(n: Int, e: Float, rel: Float, f: FormatoCollage): List<Hueco> {
        val altoW = 1f / rel
        val g = e.coerceAtLeast(0.012f)
        val arriba = 0.06f
        val h = (altoW - arriba - PIE - (n - 1) * g) / n
        return buildList {
            for ((x, ancho) in tiras(f)) for (i in 0 until n) add(Hueco(i, x, (arriba + i * (h + g)) * rel, ancho, h * rel))
        }
    }

    // ---------------------------------------------------------------- revista

    /** La cabecera de la revista (el título grande), en unidades de ancho. */
    private const val CABECERA = 0.2f

    private fun revista(n: Int, e0: Float, rel: Float, variante: Int): List<Hueco> {
        val e = e0.coerceAtLeast(0.02f)
        val altoW = 1f / rel
        val top = e + CABECERA
        val resto = n - 1
        val disponible = altoW - top - e
        return buildList {
            if (variante % 2 == 0 || resto == 0) {
                // la grande arriba, el resto en una fila debajo
                val altoFila = if (resto == 0) 0f else (disponible - e) * 0.34f
                val altoGrande = if (resto == 0) disponible else disponible - e - altoFila
                add(Hueco(0, e, top * rel, 1f - 2 * e, altoGrande * rel))
                if (resto > 0) {
                    val w = (1f - (resto + 1) * e) / resto
                    for (j in 0 until resto) add(Hueco(j + 1, e + j * (w + e), (top + altoGrande + e) * rel, w, altoFila * rel))
                }
            } else {
                // la grande a la izquierda, el resto en columna a la derecha
                val anchoGrande = (1f - 3 * e) * 0.62f
                val anchoCol = 1f - 3 * e - anchoGrande
                add(Hueco(0, e, top * rel, anchoGrande, disponible * rel))
                val h = (disponible - (resto - 1) * e) / resto
                for (j in 0 until resto) add(Hueco(j + 1, 2 * e + anchoGrande, (top + j * (h + e)) * rel, anchoCol, h * rel))
            }
        }
    }

    // ---------------------------------------------------------------- instantáneas

    /** Tarjetas de instantánea un poco giradas y movidas, como dejadas encima de una mesa. La variante las baraja. */
    private fun polaroids(n: Int, rel: Float, variante: Int): List<Hueco> {
        val altoW = 1f / rel
        val proporcion0 = 1f / Hueco.TARJETA_ALTO
        // en los lienzos altos con pocas fotos, en zigzag (una a la izquierda, la siguiente a la derecha y más abajo):
        // las tarjetas salen más grandes y el hueco queda en las esquinas en vez de una franja negra en medio
        if (rel < 0.9f && n in 2..4) {
            val anchoZig = anchoZigzag(n, altoW)
            val anchoRejilla = anchoRejilla(n, rel, proporcion0)
            if (anchoZig >= anchoRejilla * 0.9f) return zigzag(n, altoW, rel, anchoZig, variante)
        }
        return rejillaInstantaneas(n, rel, variante)
    }

    /** Margen de las instantáneas con el borde, y cuánto pueden pisarse de lado las dos columnas del zigzag. */
    private const val MARGEN_INST = 0.03f
    private const val PISAR_INST = 0.1f

    private fun anchoZigzag(n: Int, altoW: Float): Float {
        val k = Hueco.TARJETA_ALTO
        val libre = altoW - 2 * MARGEN_INST
        // las del mismo lado no se tocan: 2·paso ≥ alto + 0.03, con paso = (libre − alto) / (n − 1)
        val porAlto = if (n <= 2) Float.MAX_VALUE else (2 * libre - 0.03f * (n - 1)) / (k * (n + 1))
        // y la última cabe abajo
        val porCaber = libre / k
        val porLado = (1f - 2 * MARGEN_INST + PISAR_INST) / 2f
        return minOf(porAlto, porCaber, porLado)
    }

    private fun anchoRejilla(n: Int, rel: Float, proporcion: Float): Float {
        val (cols, filas) = rejilla(n, rel)
        return minOf(1f / cols * 1.1f, (1f / rel) / filas * 0.94f * proporcion, 0.62f)
    }

    private fun zigzag(n: Int, altoW: Float, rel: Float, ancho: Float, variante: Int): List<Hueco> {
        val alto = ancho * Hueco.TARJETA_ALTO
        val paso = (altoW - 2 * MARGEN_INST - alto) / (n - 1)
        val semilla = 31 + variante * 7
        val empiezaDerecha = variante % 2 == 1
        return List(n) { i ->
            val derecha = (i % 2 == 1) != empiezaDerecha
            val x0 = if (derecha) 1f - MARGEN_INST - ancho else MARGEN_INST
            val dx = (Mates.ruido(i, 1, semilla) - 0.5f) * 0.03f
            val dy = (Mates.ruido(i, 2, semilla) - 0.5f) * 0.02f
            val giro = (Mates.ruido(i, 3, semilla) - 0.5f) * 12f + if (derecha) 1.5f else -1.5f
            val x = (x0 + dx).coerceIn(0.01f, 0.99f - ancho)
            val y = (MARGEN_INST + i * paso + dy).coerceIn(0.01f, altoW - 0.01f - alto)
            Hueco(i, x, y * rel, ancho, alto * rel, giro.coerceIn(-7f, 7f), instantanea = true)
        }
    }

    private fun rejilla(n: Int, rel: Float): Pair<Int, Int> = when (n) {
        1 -> 1 to 1
        2 -> if (rel >= 0.9f) 2 to 1 else 1 to 2
        3 -> if (rel >= 0.9f) 2 to 2 else 1 to 3
        4 -> 2 to 2
        else -> if (rel >= 0.9f) 3 to 2 else 2 to 3
    }

    private fun rejillaInstantaneas(n: Int, rel: Float, variante: Int): List<Hueco> {
        val altoW = 1f / rel
        val (cols, filas) = rejilla(n, rel)
        val celdaW = 1f / cols
        val celdaH = altoW / filas
        // la tarjeta: lo más grande que quepa en la celda con su proporción (foto 1:1.08 + bordes)
        val proporcion = 1f / Hueco.TARJETA_ALTO // ancho / alto de la tarjeta
        // pueden pisarse un poco de lado (como fotos dejadas en una mesa): así llenan también los lienzos altos
        val ancho = minOf(celdaW * 1.1f, celdaH * 0.94f * proporcion, 0.62f)
        val alto = ancho / proporcion
        val semilla = 31 + variante * 7
        val celdas = (0 until cols * filas).toList()
        // con menos fotos que celdas (3 en 2×2), la del medio de la fila de abajo
        return List(n) { i ->
            val k = celdas[i]
            val c = k % cols
            val f = k / cols
            val ultimaFila = f == filas - 1 && n % cols != 0 && i >= n - n % cols
            val cx = if (ultimaFila) (1f - (n % cols - 1) * celdaW) / 2f + (i - (n - n % cols)) * celdaW else (c + 0.5f) * celdaW
            val cy = (f + 0.5f) * celdaH
            val dx = (Mates.ruido(i, 1, semilla) - 0.5f) * celdaW * 0.12f
            val dy = (Mates.ruido(i, 2, semilla) - 0.5f) * celdaH * 0.1f
            val giro = (Mates.ruido(i, 3, semilla) - 0.5f) * 14f
            val x = (cx + dx - ancho / 2f).coerceIn(0.01f, 0.99f - ancho)
            val y = (cy + dy - alto / 2f).coerceIn(0.01f, altoW - 0.01f - alto)
            Hueco(i, x, y * rel, ancho, alto * rel, giro, instantanea = true)
        }
    }
}
