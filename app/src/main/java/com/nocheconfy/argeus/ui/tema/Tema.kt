package com.nocheconfy.argeus.ui.tema

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.nocheconfy.argeus.R

/**
 * La base es Elysium (Dylancius): negro, paneles sin bordes ni sombras, Inter Tight en los títulos.
 * Lo que en Elysium es blanco «mármol» (el botón principal, lo elegido, el progreso) en Argeus es Iris,
 * el lila del icono (el diafragma), y el obturador lleva un aro de colores alrededor.
 */
object Colores {
    val Fondo = Color(0xFF000000)
    val Hondo = Color(0xFF0B0B0C)
    val Panel = Color(0xFF141416)
    val Panel2 = Color(0xFF1C1C1F)
    val Panel3 = Color(0xFF26262A)
    val Apagado = Color(0xFF3A3A3F)
    val Tinta = Color(0xFFF5F5F7)
    val Tinta2 = Color(0xFFD1D1D6)
    val Gris = Color(0xFFA1A1A6)
    val Gris2 = Color(0xFF8E8E93)

    /** El color de Argeus: el iris (lila claro). */
    val Iris = Color(0xFFC3A6FF)
    val IrisMedio = Color(0xFF8D72D8)
    val IrisHondo = Color(0xFF342A52)
    val IrisNoche = Color(0xFF17122A)

    /** La tinta sobre Iris (casi negro, con un punto de lila). */
    val SobreIris = Color(0xFF140C24)
    val Aviso = Color(0xFFFF8A7A)

    /** El arcoíris del obturador (en orden, y se cierra volviendo al primero). */
    val Arcoiris = listOf(
        Color(0xFFFF8FA3), Color(0xFFFFC46B), Color(0xFFF2EE8B), Color(0xFF8EE3A8),
        Color(0xFF7CC8FF), Color(0xFFC3A6FF), Color(0xFFFF8FA3),
    )

    /** El velo que va sobre la imagen de la cámara para que lo de encima se lea. */
    val Velo = Color(0xB3000000)
}

object Letras {
    val titulo = FontFamily(Font(R.font.intertight_800, FontWeight.ExtraBold), Font(R.font.intertight_700, FontWeight.Bold))
    val cuerpo = FontFamily(Font(R.font.inter_400, FontWeight.Normal), Font(R.font.inter_600, FontWeight.SemiBold))
}

private val sinRelleno = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)

/** Títulos: Inter Tight 800, apretados (−0,035 em), como en Elysium. */
fun titulo(tam: TextUnit, color: Color = Colores.Tinta, peso: FontWeight = FontWeight.ExtraBold) = TextStyle(
    color = color, fontFamily = Letras.titulo, fontWeight = peso, fontSize = tam,
    letterSpacing = (-0.035).em, lineHeight = tam * 1.02f, lineHeightStyle = sinRelleno,
)

/** Texto normal: Inter. */
fun texto(tam: TextUnit = 15.sp, color: Color = Colores.Tinta, peso: FontWeight = FontWeight.Normal) = TextStyle(
    color = color, fontFamily = Letras.cuerpo, fontWeight = peso, fontSize = tam, lineHeight = tam * 1.4f,
)

fun fuerte(tam: TextUnit = 15.sp, color: Color = Colores.Tinta) = texto(tam, color, FontWeight.SemiBold)

/** Cifras con el ancho fijo (que al contar no bailen). */
fun cifras(tam: TextUnit, color: Color = Colores.Tinta) = titulo(tam, color).copy(fontFeatureSettings = "tnum")

/** Si el sistema pide menos movimiento (animaciones a 0), todo llega a su sitio sin viajar. */
val LocalMenosMovimiento = staticCompositionLocalOf { false }

/** Las animaciones que no acaban nunca (el arcoíris que gira, el punto que late). Las pruebas las apagan para poder esperar a que todo quede quieto. */
val LocalBucles = staticCompositionLocalOf { true }

@Composable
fun TemaArgeus(menosMovimiento: Boolean, sentidos: Sentidos, bucles: Boolean = true, contenido: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalMenosMovimiento provides menosMovimiento,
        LocalBucles provides (bucles && !menosMovimiento),
        LocalSentidos provides sentidos,
        content = contenido,
    )
}
