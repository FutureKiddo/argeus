package com.nocheconfy.argeus.ui.aparatos

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.nocheconfy.argeus.R
import com.nocheconfy.argeus.logica.Pelicula
import com.nocheconfy.argeus.ui.piezas.DibujoCamara
import com.nocheconfy.argeus.ui.piezas.colorCuerpo

/**
 * Cómo es por fuera cada cámara de antes cuando la eliges: el aparato entero que ocupa la pantalla, con su cuerpo, sus
 * teclas y lo que lleva grabado. Los colores siguen a los de sus fotos de la vitrina.
 */
data class Aparato(
    val forma: Forma,
    val cuerpo: Color,
    /** Las teclas de alrededor de la cruceta (y los paneles del deslizante). */
    val teclas: Color,
    /** La tecla del centro (la que hace la foto) y los toques de color. */
    val acento: Color,
    /** 0 = plástico liso, 1 = metal cepillado. */
    val cepillado: Float,
    /** Lo que va grabado en el cuerpo (el nombre del modelo). */
    val rotulo: String,
) {
    enum class Forma {
        /** El móvil de tapa deslizante: la pantalla arriba, la cruceta y, abajo, la parte que asoma con tres teclas. */
        DESLIZANTE,
        /** El móvil de una pieza, con sus teclas alrededor de la cruceta. */
        BARRA,
        /** La espalda de una cámara: su pantalla con marco negro, los símbolos y la fila de cámaras y efectos debajo. */
        COMPACTA,
    }

    /** Si el cuerpo es oscuro (lo grabado va en claro). */
    val oscuro get() = (cuerpo.red * 0.299f + cuerpo.green * 0.587f + cuerpo.blue * 0.114f) < 0.45f
}

fun aparatoDe(p: Pelicula): Aparato {
    val color = colorCuerpo(p)
    val rotulo = p.nombre.uppercase(java.util.Locale.forLanguageTag("es"))
    return when (p.id) {
        "pixel" -> Aparato(Aparato.Forma.DESLIZANTE, Color(0xFFC4C9D0), Color(0xFFC9A592), Color(0xFFC9A592), 1f, rotulo)
        "morfeo" -> Aparato(Aparato.Forma.BARRA, Color(0xFF4E3B7E), Color(0xFF6F6A78), Color(0xFF9C86D6), 0.7f, rotulo)
        else -> {
            val cepillado = when (p.id) {
                "agata", "brisa", "bronce", "icaro", "ceres" -> 1f
                "calipso", "velorosa", "pixel" -> 0.55f
                "nacar" -> 0.25f
                else -> 0.08f
            }
            Aparato(Aparato.Forma.COMPACTA, color, color.oscurecer(0.18f), color.aclarar(0.25f), cepillado, rotulo)
        }
    }
}

/** La foto de cada cámara en la vitrina (las hizo herramientas/camaras3d con Blender). */
@DrawableRes
fun retratoDe(id: String): Int? = when (id) {
    "agata" -> R.drawable.camara_agata
    "coral" -> R.drawable.camara_coral
    "nacar" -> R.drawable.camara_nacar
    "brisa" -> R.drawable.camara_brisa
    "onix" -> R.drawable.camara_onix
    "pixel" -> R.drawable.camara_pixel
    "lucerna" -> R.drawable.camara_lucerna
    "sirena" -> R.drawable.camara_sirena
    "perla" -> R.drawable.camara_perla
    "bronce" -> R.drawable.camara_bronce
    "cinta90" -> R.drawable.camara_cinta90
    "icaro" -> R.drawable.camara_icaro
    "velorosa" -> R.drawable.camara_velorosa
    "morfeo" -> R.drawable.camara_morfeo
    "calipso" -> R.drawable.camara_calipso
    "hermes" -> R.drawable.camara_hermes
    "ceres" -> R.drawable.camara_ceres
    else -> null
}

/** La cámara tal como sale en la vitrina y en la fila «Cámara»; si una no tuviera foto, su dibujo de siempre. */
@Composable
fun RetratoCamara(p: Pelicula, modifier: Modifier = Modifier, apagada: Boolean = false) {
    val r = retratoDe(p.id)
    if (r != null) Image(painterResource(r), null, modifier, contentScale = ContentScale.Fit, alpha = if (apagada) 0.32f else 1f)
    else DibujoCamara(p, modifier)
}
