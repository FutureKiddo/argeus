package com.nocheconfy.argeus.ui.aparatos

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * La letra de las pantallas de los aparatos: puntos de 5 × 7, dibujada aquí mismo (es nuestra, no viene de ninguna
 * fuente). Lleva mayúsculas, minúsculas con sus colas, cifras, la eñe, las tildes y la puntuación que usa Argeus.
 *
 * Cada letra ocupa 6 columnas (5 y el hueco) y 11 filas: 2 arriba para las tildes de las mayúsculas, 7 de la letra y
 * 2 abajo para las colas (g, j, p, q, y). Lo que no conoce sale como un cuadradito hueco.
 */
object LetraPixel {
    const val COLUMNAS = 6
    const val FILAS = 11
    private const val ARRIBA = 2

    /** Las 7 filas de cada letra (y, si tiene cola, 2 más). '#' = punto encendido. */
    private val BASE: Map<Char, List<String>> = mapOf(
        'A' to l(".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"),
        'B' to l("####.", "#...#", "#...#", "####.", "#...#", "#...#", "####."),
        'C' to l(".###.", "#...#", "#....", "#....", "#....", "#...#", ".###."),
        'D' to l("####.", "#...#", "#...#", "#...#", "#...#", "#...#", "####."),
        'E' to l("#####", "#....", "#....", "####.", "#....", "#....", "#####"),
        'F' to l("#####", "#....", "#....", "####.", "#....", "#....", "#...."),
        'G' to l(".###.", "#...#", "#....", "#.###", "#...#", "#...#", ".####"),
        'H' to l("#...#", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"),
        'I' to l(".###.", "..#..", "..#..", "..#..", "..#..", "..#..", ".###."),
        'J' to l("..###", "...#.", "...#.", "...#.", "...#.", "#..#.", ".##.."),
        'K' to l("#...#", "#..#.", "#.#..", "##...", "#.#..", "#..#.", "#...#"),
        'L' to l("#....", "#....", "#....", "#....", "#....", "#....", "#####"),
        'M' to l("#...#", "##.##", "#.#.#", "#.#.#", "#...#", "#...#", "#...#"),
        'N' to l("#...#", "#...#", "##..#", "#.#.#", "#..##", "#...#", "#...#"),
        'O' to l(".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."),
        'P' to l("####.", "#...#", "#...#", "####.", "#....", "#....", "#...."),
        'Q' to l(".###.", "#...#", "#...#", "#...#", "#.#.#", "#..#.", ".##.#"),
        'R' to l("####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#"),
        'S' to l(".####", "#....", "#....", ".###.", "....#", "....#", "####."),
        'T' to l("#####", "..#..", "..#..", "..#..", "..#..", "..#..", "..#.."),
        'U' to l("#...#", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."),
        'V' to l("#...#", "#...#", "#...#", "#...#", "#...#", ".#.#.", "..#.."),
        'W' to l("#...#", "#...#", "#...#", "#.#.#", "#.#.#", "#.#.#", ".#.#."),
        'X' to l("#...#", "#...#", ".#.#.", "..#..", ".#.#.", "#...#", "#...#"),
        'Y' to l("#...#", "#...#", ".#.#.", "..#..", "..#..", "..#..", "..#.."),
        'Z' to l("#####", "....#", "...#.", "..#..", ".#...", "#....", "#####"),

        'a' to l(".....", ".....", ".###.", "....#", ".####", "#...#", ".####"),
        'b' to l("#....", "#....", "#.##.", "##..#", "#...#", "#...#", "####."),
        'c' to l(".....", ".....", ".###.", "#....", "#....", "#...#", ".###."),
        'd' to l("....#", "....#", ".##.#", "#..##", "#...#", "#...#", ".####"),
        'e' to l(".....", ".....", ".###.", "#...#", "#####", "#....", ".###."),
        'f' to l("..##.", ".#..#", ".#...", "###..", ".#...", ".#...", ".#..."),
        'g' to l(".....", ".....", ".####", "#...#", "#...#", ".####", "....#", "....#", ".###."),
        'h' to l("#....", "#....", "#.##.", "##..#", "#...#", "#...#", "#...#"),
        'i' to l("..#..", ".....", ".##..", "..#..", "..#..", "..#..", ".###."),
        'j' to l("...#.", ".....", "..##.", "...#.", "...#.", "...#.", "...#.", "#..#.", ".##.."),
        'k' to l("#....", "#....", "#..#.", "#.#..", "##...", "#.#..", "#..#."),
        'l' to l(".##..", "..#..", "..#..", "..#..", "..#..", "..#..", ".###."),
        'm' to l(".....", ".....", "##.#.", "#.#.#", "#.#.#", "#.#.#", "#.#.#"),
        'n' to l(".....", ".....", "#.##.", "##..#", "#...#", "#...#", "#...#"),
        'o' to l(".....", ".....", ".###.", "#...#", "#...#", "#...#", ".###."),
        'p' to l(".....", ".....", "####.", "#...#", "#...#", "#...#", "####.", "#....", "#...."),
        'q' to l(".....", ".....", ".####", "#...#", "#...#", "#...#", ".####", "....#", "....#"),
        'r' to l(".....", ".....", "#.##.", "##..#", "#....", "#....", "#...."),
        's' to l(".....", ".....", ".###.", "#....", ".###.", "....#", "####."),
        't' to l(".#...", ".#...", "###..", ".#...", ".#...", ".#..#", "..##."),
        'u' to l(".....", ".....", "#...#", "#...#", "#...#", "#..##", ".##.#"),
        'v' to l(".....", ".....", "#...#", "#...#", "#...#", ".#.#.", "..#.."),
        'w' to l(".....", ".....", "#...#", "#...#", "#.#.#", "#.#.#", ".#.#."),
        'x' to l(".....", ".....", "#...#", ".#.#.", "..#..", ".#.#.", "#...#"),
        'y' to l(".....", ".....", "#...#", "#...#", "#...#", "#...#", ".####", "....#", ".###."),
        'z' to l(".....", ".....", "#####", "...#.", "..#..", ".#...", "#####"),
        // la i sin punto (para ponerle tilde)
        'ı' to l(".....", ".....", ".##..", "..#..", "..#..", "..#..", ".###."),

        '0' to l(".###.", "#...#", "#..##", "#.#.#", "##..#", "#...#", ".###."),
        '1' to l("..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###."),
        '2' to l(".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#####"),
        '3' to l("#####", "...#.", "..#..", "...#.", "....#", "#...#", ".###."),
        '4' to l("...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#."),
        '5' to l("#####", "#....", "####.", "....#", "....#", "#...#", ".###."),
        '6' to l("..##.", ".#...", "#....", "####.", "#...#", "#...#", ".###."),
        '7' to l("#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#..."),
        '8' to l(".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."),
        '9' to l(".###.", "#...#", "#...#", ".####", "....#", "...#.", ".##.."),

        ' ' to l(".....", ".....", ".....", ".....", ".....", ".....", "....."),
        '.' to l(".....", ".....", ".....", ".....", ".....", ".##..", ".##.."),
        ',' to l(".....", ".....", ".....", ".....", ".##..", "..#..", ".#..."),
        ':' to l(".....", ".##..", ".##..", ".....", ".##..", ".##..", "....."),
        ';' to l(".....", ".##..", ".##..", ".....", ".##..", "..#..", ".#..."),
        '/' to l("....#", "....#", "...#.", "..#..", ".#...", "#....", "#...."),
        '-' to l(".....", ".....", ".....", "#####", ".....", ".....", "....."),
        '_' to l(".....", ".....", ".....", ".....", ".....", ".....", "#####"),
        '·' to l(".....", ".....", ".....", "..#..", ".....", ".....", "....."),
        '%' to l("##..#", "##..#", "...#.", "..#..", ".#...", "#..##", "#..##"),
        '+' to l(".....", "..#..", "..#..", "#####", "..#..", "..#..", "....."),
        '=' to l(".....", ".....", "#####", ".....", "#####", ".....", "....."),
        '×' to l(".....", "#...#", ".#.#.", "..#..", ".#.#.", "#...#", "....."),
        '(' to l("...#.", "..#..", ".#...", ".#...", ".#...", "..#..", "...#."),
        ')' to l(".#...", "..#..", "...#.", "...#.", "...#.", "..#..", ".#..."),
        '?' to l(".###.", "#...#", "....#", "...#.", "..#..", ".....", "..#.."),
        '¿' to l("..#..", ".....", "..#..", ".#...", "#....", "#...#", ".###."),
        '!' to l("..#..", "..#..", "..#..", "..#..", "..#..", ".....", "..#.."),
        '¡' to l("..#..", ".....", "..#..", "..#..", "..#..", "..#..", "..#.."),
        '«' to l(".....", "..#.#", ".#.#.", "#.#..", ".#.#.", "..#.#", "....."),
        '»' to l(".....", "#.#..", ".#.#.", "..#.#", ".#.#.", "#.#..", "....."),
        '<' to l("...#.", "..#..", ".#...", "#....", ".#...", "..#..", "...#."),
        '>' to l(".#...", "..#..", "...#.", "....#", "...#.", "..#..", ".#..."),
        '\'' to l("..#..", "..#..", ".#...", ".....", ".....", ".....", "....."),
        '"' to l(".#.#.", ".#.#.", ".....", ".....", ".....", ".....", "....."),
        '#' to l(".#.#.", ".#.#.", "#####", ".#.#.", "#####", ".#.#.", ".#.#."),
        '*' to l(".....", "#.#.#", ".###.", "#####", ".###.", "#.#.#", "....."),
        '°' to l(".##..", "#..#.", ".##..", ".....", ".....", ".....", "....."),
    )

    /** Las tildes, en dos filas. */
    private val AGUDA = listOf("...#.", "..#..")
    private val VIRGULILLA = listOf(".##.#", "#..#.")
    private val DIERESIS = listOf(".#.#.", ".....")

    private val COMPUESTAS: Map<Char, Pair<Char, List<String>>> = mapOf(
        'á' to ('a' to AGUDA), 'é' to ('e' to AGUDA), 'í' to ('ı' to AGUDA), 'ó' to ('o' to AGUDA), 'ú' to ('u' to AGUDA),
        'ü' to ('u' to DIERESIS), 'ñ' to ('n' to VIRGULILLA),
        'Á' to ('A' to AGUDA), 'É' to ('E' to AGUDA), 'Í' to ('I' to AGUDA), 'Ó' to ('O' to AGUDA), 'Ú' to ('U' to AGUDA),
        'Ü' to ('U' to DIERESIS), 'Ñ' to ('N' to VIRGULILLA),
    )

    private val DESCONOCIDA = l("#####", "#...#", "#...#", "#...#", "#...#", "#...#", "#####")

    private fun l(vararg filas: String) = filas.toList()

    /** Las 11 filas de [c] (de arriba abajo), con 5 columnas cada una. */
    fun filas(c: Char): List<String> {
        val vacia = "....."
        COMPUESTAS[c]?.let { (base, tilde) ->
            val b = BASE.getValue(base)
            return if (base.isUpperCase()) {
                tilde + b.take(7) + listOf(vacia, vacia)
            } else {
                // en minúscula la tilde va en las dos filas de arriba de la letra, que están vacías
                listOf(vacia, vacia) + tilde + b.drop(2).take(5) + listOf(vacia, vacia)
            }
        }
        val b = BASE[c] ?: DESCONOCIDA
        return listOf(vacia, vacia) + b.take(7) + (b.drop(7) + listOf(vacia, vacia)).take(2)
    }

    fun conoce(c: Char) = c in BASE || c in COMPUESTAS

    /** Cuántos puntos de ancho ocupa [texto] (sin el hueco del final). */
    fun ancho(texto: String): Int = if (texto.isEmpty()) 0 else texto.length * COLUMNAS - 1

    /** El lado de cada punto para que [texto] quepa en [hueco]: como mucho [maximo] y, aunque no quepa, no menos de [minimo]. */
    fun puntoPara(texto: String, hueco: Dp, maximo: Dp, minimo: Dp = 0.8.dp): Dp =
        (hueco / ancho(texto).coerceAtLeast(1)).coerceIn(minimo, maximo)

    /** Pinta [texto] con su esquina de arriba a la izquierda en [origen]; [punto] = lado de cada punto en píxeles. */
    fun DrawScope.pintar(texto: String, origen: Offset, punto: Float, color: Color, hueco: Float = 0.14f) {
        val lado = punto * (1f - hueco)
        for ((k, c) in texto.withIndex()) {
            val f = filas(c)
            val x0 = origen.x + k * COLUMNAS * punto
            for (fila in 0 until FILAS) {
                val linea = f[fila]
                for (col in 0 until 5) {
                    if (linea[col] == '#') drawRect(color, Offset(x0 + col * punto, origen.y + fila * punto), Size(lado, lado))
                }
            }
        }
    }

    /** Filas que ocupan de verdad las letras de [texto] (sin las de tildes y colas que no usa): para centrarlo. */
    fun filasUsadas(texto: String): IntRange {
        var arriba = ARRIBA
        var abajo = ARRIBA + 6
        for (c in texto) {
            val f = filas(c)
            for (fila in 0 until FILAS) if ('#' in f[fila]) { arriba = minOf(arriba, fila); abajo = maxOf(abajo, fila) }
        }
        return arriba..abajo
    }
}

/**
 * Un texto en la letra de píxeles. [punto] es el lado de cada punto; [sombra], si la hay, se pinta un punto abajo a la
 * derecha (como las letras de las barras azules). Para las pruebas y los lectores de pantalla lleva su texto.
 */
@Composable
fun TextoPixel(
    texto: String,
    modifier: Modifier = Modifier,
    punto: Dp = 2.dp,
    color: Color = Color.White,
    sombra: Color? = null,
    /** Recorta las filas vacías de arriba y abajo (las de tildes y colas que este texto no usa). */
    ajustado: Boolean = true,
) {
    val filas = remember(texto, ajustado) { if (ajustado) LetraPixel.filasUsadas(texto) else 0 until LetraPixel.FILAS }
    val extra = if (sombra != null) 1 else 0
    val ancho = punto * (LetraPixel.ancho(texto) + extra)
    val alto = punto * (filas.last - filas.first + 1 + extra)
    Canvas(modifier.size(ancho.coerceAtLeast(1.dp), alto).semantics { text = AnnotatedString(texto) }) {
        val p = punto.toPx()
        val origen = Offset(0f, -filas.first * p)
        with(LetraPixel) {
            if (sombra != null) pintar(texto, origen + Offset(p, p), p, sombra)
            pintar(texto, origen, p, color)
        }
    }
}
