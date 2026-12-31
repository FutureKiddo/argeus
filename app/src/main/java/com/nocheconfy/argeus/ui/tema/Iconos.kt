package com.nocheconfy.argeus.ui.tema

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Iconos de trazo propios (rejilla de 24, trazo 1,8, puntas redondas). Nada de emojis. */
object Iconos {
    private fun icono(nombre: String, vararg trazos: String, grosor: Float = 1.8f): ImageVector =
        ImageVector.Builder(nombre, 24.dp, 24.dp, 24f, 24f).apply {
            trazos.forEach {
                addPath(
                    pathData = addPathNodes(it),
                    stroke = SolidColor(Color.White),
                    strokeLineWidth = grosor,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    // ---- la interfaz
    val mas = icono("mas", "M12 5v14M5 12h14")
    val menos = icono("menos", "M5 12h14")
    val hecho = icono("hecho", "M5 12.5l4.5 4.5L19 7.5", grosor = 2.2f)
    val atras = icono("atras", "M15 5l-7 7 7 7")
    val cerrar = icono("cerrar", "M6 6l12 12M18 6L6 18")
    val ajustes = icono("ajustes", "M4 7h9M17 7h3M15 5v4M4 17h3M11 17h9M9 15v4")
    val papelera = icono("papelera", "M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3")
    val deshacer = icono("deshacer", "M9 14L4 9l5-5M4 9h10a6 6 0 0 1 0 12h-3")
    val rehacer = icono("rehacer", "M15 14l5-5-5-5M20 9H10a6 6 0 0 0 0 12h3")
    val estrella = icono("estrella", "M12 3.5l2.6 5.3 5.9.9-4.3 4.1 1 5.8L12 16.9l-5.2 2.7 1-5.8L3.5 9.7l5.9-.9z")
    val sonido = icono("sonido", "M4 9h4l5-4v14l-5-4H4zM16 9a4 4 0 0 1 0 6M18.5 6.5a7.5 7.5 0 0 1 0 11")
    val vibrar = icono("vibrar", "M9 4h6a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1H9a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1zM4.5 9v6M19.5 9v6M2 11v2M22 11v2")
    val izquierda = icono("izquierda", "M14.5 6l-6 6 6 6")
    val derecha = icono("derecha", "M9.5 6l6 6-6 6")
    val descargar = icono("descargar", "M12 4v11M7 10l5 5 5-5M5 20h14")
    val ojo = icono("ojo", "M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12zM12 9a3 3 0 1 1 0 6 3 3 0 0 1 0-6z")
    /** El ojo tachado: escondida. */
    val ojoNo = icono("ojoNo", "M9.9 5.8A9.6 9.6 0 0 1 12 5.5c6 0 9.5 6.5 9.5 6.5a17 17 0 0 1-2.3 3.1M14.1 14.1A3 3 0 0 1 9.9 9.9M6.6 6.6C4 8.3 2.5 12 2.5 12S6 18.5 12 18.5c1.9 0 3.6-.6 5-1.5M4 4l16 16")
    /** El lápiz: cambiar el nombre. */
    val lapiz = icono("lapiz", "M15.5 4.5l4 4L9 19H5v-4zM13 7l4 4")

    // ---- la cámara
    val rayo = icono("rayo", "M13 3L5 13.5h6L10 21l8-10.5h-6z")
    val rayoNo = icono("rayoNo", "M13 3L9.6 7.5M7.4 10.4L5 13.5h6L10 21l3.6-4.7M15.8 13.3L18 10.5h-6L13 3M4 4l16 16")
    val rayoAuto = icono("rayoAuto", "M11 3L4 12.5h5.5L8.5 20l6-8M16 20l2.2-6 2.2 6M16.7 18h3")
    val girar = icono("girar", "M4 12a8 8 0 0 1 13.6-5.7M20 12a8 8 0 0 1-13.6 5.7M18 3v4h-4M6 21v-4h4")
    val galeria = icono("galeria", "M4 5h16v14H4zM4 16l4.5-4.5 3.5 3.5 2.5-2.5L20 18M15.5 8.5h.01", grosor = 1.8f)
    val rejilla = icono("rejilla", "M4 4h16v16H4zM9.3 4v16M14.7 4v16M4 9.3h16M4 14.7h16")
    val nivel = icono("nivel", "M3 12h5M16 12h5M12 9a3 3 0 1 1 0 6 3 3 0 0 1 0-6z")
    val reloj = icono("reloj", "M12 3a9 9 0 1 1 0 18 9 9 0 0 1 0-18zM12 7.5V12l3 2")
    val rafaga = icono("rafaga", "M7 7h10v10H7zM4 9.5v5M20 9.5v5M10 4h4M10 20h4")
    val varias = icono("varias", "M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z")
    /** «Buscar foto»: el visor con un destello en medio. */
    val buscarFoto = icono("buscarFoto", "M4 8.5V4h4.5M15.5 4H20v4.5M20 15.5V20h-4.5M8.5 20H4v-4.5M12 7.5l1.2 3.3 3.3 1.2-3.3 1.2-1.2 3.3-1.2-3.3-3.3-1.2 3.3-1.2z")
    val enfoque = icono("enfoque", "M4 9V4h5M15 4h5v5M20 15v5h-5M9 20H4v-5M12 10.5v3M10.5 12h3")
    val recortar = icono("recortar", "M6 2v16h16M2 6h16v16")
    val marco = icono("marco", "M3.5 3.5h17v17h-17zM6.5 6.5h11v9h-11z")
    val pelicula = icono("pelicula", "M5 3h14v18H5zM5 7h2M5 11h2M5 15h2M17 7h2M17 11h2M17 15h2M9 8h6v8H9z")
    val luz = icono("luz", "M12 7a5 5 0 1 1 0 10 5 5 0 0 1 0-10zM12 2v2M12 20v2M4.2 4.2l1.4 1.4M18.4 18.4l1.4 1.4M2 12h2M20 12h2M4.2 19.8l1.4-1.4M18.4 5.6l1.4-1.4")
    val color = icono("color", "M12 3.5c3.5 4 6 7.2 6 10.3a6 6 0 0 1-12 0c0-3.1 2.5-6.3 6-10.3z")
    val grano = icono("grano", "M7 7h.01M12 6h.01M17 8h.01M6 12h.01M11 12h.01M16 13h.01M8 17h.01M13 17h.01M18 18h.01", grosor = 2.6f)
    val mandos = icono("mandos", "M6 4v16M12 4v16M18 4v16M4 15h4M10 9h4M16 13h4")
    val compartir = icono("compartir", "M12 15V4M8 8l4-4 4 4M5 12v8h14v-8")
    val persona = icono("persona", "M12 4a3 3 0 1 1 0 6 3 3 0 0 1 0-6zM12 10v6M8 13l4-2 4 2M9.5 21l2.5-5 2.5 5")
    val pareja = icono("pareja", "M8 4.5a2.5 2.5 0 1 1 0 5 2.5 2.5 0 0 1 0-5zM16 4.5a2.5 2.5 0 1 1 0 5 2.5 2.5 0 0 1 0-5zM4 20v-4a4 4 0 0 1 8 0v4M12 20v-4a4 4 0 0 1 8 0v4")
    val grupo = icono("grupo", "M12 4a2.5 2.5 0 1 1 0 5 2.5 2.5 0 0 1 0-5zM5.5 7a2 2 0 1 1 0 4 2 2 0 0 1 0-4zM18.5 7a2 2 0 1 1 0 4 2 2 0 0 1 0-4zM8 20v-4a4 4 0 0 1 8 0v4M2.5 19v-2.5A3 3 0 0 1 6 13.6M21.5 19v-2.5a3 3 0 0 0-3.5-2.9")
    val sentado = icono("sentado", "M10 3.5a2.5 2.5 0 1 1 0 5 2.5 2.5 0 0 1 0-5zM10 9v6h6l2 5M10 12l4 1M5 20h4")
    val selfi = icono("selfi", "M7 2.5h10v19H7zM12 7.5a2 2 0 1 1 0 4 2 2 0 0 1 0-4zM9.5 15.5a3 3 0 0 1 5 0M11 18.5h2")
    val collage = icono("collage", "M4 4h7v9H4zM13 4h7v5h-7zM13 11h7v9h-7zM4 15h7v5H4z")
    val barajar = icono("barajar", "M4 7h3.5c4 0 5 10 9 10H20M4 17h3.5c1.6 0 2.6-1.6 3.5-3.6M13 9.6C13.9 8 14.9 7 16.5 7H20M17.5 4.5 20 7l-2.5 2.5M17.5 14.5 20 17l-2.5 2.5")
    val guia = icono("guia", "M12 3.5a2.5 2.5 0 1 1 0 5 2.5 2.5 0 0 1 0-5zM12 9v6M6 7l6 3 6-5M9 21l3-6 3 6")

    // ---- ordenar fotos
    /** Tres cartas en abanico: «Ordenar fotos». */
    val ordenar = icono("ordenar", "M8 6.5h8a1.5 1.5 0 0 1 1.5 1.5v11a1.5 1.5 0 0 1-1.5 1.5H8A1.5 1.5 0 0 1 6.5 19V8A1.5 1.5 0 0 1 8 6.5zM9 3.5h6M4 9.5v7M20 9.5v7")
    val carpeta = icono("carpeta", "M3.5 7.5V18a1.5 1.5 0 0 0 1.5 1.5h14a1.5 1.5 0 0 0 1.5-1.5V9.5A1.5 1.5 0 0 0 19 8h-7l-2-2.5H5A1.5 1.5 0 0 0 3.5 7z")
    /** Un destello de cuatro puntas: lo que sugiere Argeus. */
    val chispa = icono("chispa", "M12 3.5l1.9 5.4 5.6 2.1-5.6 2.1L12 18.5l-1.9-5.4L4.5 11l5.6-2.1zM18.5 17v4M16.5 19h4")
    val abajo = icono("abajo", "M6 9.5l6 6 6-6")
    val arriba = icono("arriba", "M6 14.5l6-6 6 6")
}

@Composable
fun Icono(v: ImageVector, color: Color, modifier: Modifier = Modifier, tam: Dp = 22.dp, descripcion: String? = null) {
    Image(rememberVectorPainter(v), descripcion, modifier.size(tam), colorFilter = ColorFilter.tint(color))
}
