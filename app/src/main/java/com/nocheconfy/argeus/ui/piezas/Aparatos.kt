package com.nocheconfy.argeus.ui.piezas

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nocheconfy.argeus.logica.Lut3D
import com.nocheconfy.argeus.logica.Pelicula
import com.nocheconfy.argeus.revelado.Revelar
import com.nocheconfy.argeus.ui.demo.Escenas
import com.nocheconfy.argeus.ui.tema.Colores
import com.nocheconfy.argeus.ui.tema.Haptica
import com.nocheconfy.argeus.ui.tema.Icono
import com.nocheconfy.argeus.ui.tema.Iconos
import com.nocheconfy.argeus.ui.tema.LocalMenosMovimiento
import com.nocheconfy.argeus.ui.tema.Muelles
import com.nocheconfy.argeus.ui.tema.Sonido
import com.nocheconfy.argeus.ui.tema.fuerte
import com.nocheconfy.argeus.ui.tema.pulsable
import com.nocheconfy.argeus.ui.tema.texto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

// ------------------------------------------------------------------------------------------ el color de cada aparato

/** El color de la carcasa de cada cámara de antes (plata, coral, perla…). */
fun colorCuerpo(p: Pelicula): Color = when (p.id) {
    "agata" -> Color(0xFFB9C2CC)
    "coral" -> Color(0xFFFF8A6B)
    "nacar" -> Color(0xFFF3D9E0)
    "brisa" -> Color(0xFFD9C3A0)
    "onix" -> Color(0xFF2B2D33)
    "pixel" -> Color(0xFF9AA6B5)
    "lucerna" -> Color(0xFF34373F)
    "sirena" -> Color(0xFF3FA7A0)
    "perla" -> Color(0xFFF2F0EA)
    "bronce" -> Color(0xFFA9774A)
    "cinta90" -> Color(0xFF45474E)
    "icaro" -> Color(0xFF8E959E)
    "velorosa" -> Color(0xFFE8B7A6)
    "morfeo" -> Color(0xFF7A5CB3)
    "calipso" -> Color(0xFF7FA7D9)
    "hermes" -> Color(0xFF4A403A)
    "ceres" -> Color(0xFFEFE6D2)
    else -> Color(0xFFB0B4BA)
}

private val Cristal = Color(0xFF10131B)
private val Aro = Color(0xFF2A2D36)
private val Brillo = Color.White.copy(alpha = 0.55f)
private val Destello = Color(0xFFF4F2EA)

/**
 * Dibuja el aparato de una cámara de antes (compacta, videocámara, móvil de teclas, instantánea, de usar y tirar,
 * de carrete o despegable) en su color. Vectorial: se ve bien a cualquier tamaño. Dibujo nuestro, sin marcas.
 */
@Composable
fun DibujoCamara(p: Pelicula, modifier: Modifier = Modifier) {
    val cuerpo = colorCuerpo(p)
    val tipo = p.cuerpo ?: Pelicula.Cuerpo.COMPACTA
    Canvas(modifier) { dibujarCuerpo(tipo, cuerpo) }
}

/** El dibujo, en un lienzo de 48 × 40 unidades escalado al tamaño que haya (centrado). */
fun DrawScope.dibujarCuerpo(tipo: Pelicula.Cuerpo, cuerpo: Color) {
    val u = minOf(size.width / 48f, size.height / 40f)
    val ox = (size.width - 48f * u) / 2f
    val oy = (size.height - 40f * u) / 2f
    val oscuro = cuerpo.luminance() < 0.12f
    // los detalles: más claros sobre una carcasa negra, más oscuros sobre una clara
    val detalle = if (oscuro) lerp(cuerpo, Color.White, 0.28f) else lerp(cuerpo, Color.Black, 0.32f)
    val luz = lerp(cuerpo, Color.White, 0.45f)

    fun rr(x: Float, y: Float, w: Float, h: Float, r: Float, c: Color) =
        drawRoundRect(c, Offset(ox + x * u, oy + y * u), Size(w * u, h * u), CornerRadius(r * u, r * u))
    fun circ(cx: Float, cy: Float, r: Float, c: Color) = drawCircle(c, r * u, Offset(ox + cx * u, oy + cy * u))
    fun lente(cx: Float, cy: Float, r: Float, aro: Color = detalle) {
        circ(cx, cy, r, aro)
        circ(cx, cy, r * 0.78f, Aro)
        circ(cx, cy, r * 0.55f, Cristal)
        circ(cx - r * 0.2f, cy - r * 0.22f, r * 0.16f, Brillo)
    }
    // una sombra suave debajo, para que el aparato «pose» en la tarjeta
    drawOval(Color.Black.copy(alpha = 0.28f), Offset(ox + 8f * u, oy + 35.5f * u), Size(32f * u, 3.4f * u))

    when (tipo) {
        Pelicula.Cuerpo.COMPACTA -> {
            rr(30f, 7.6f, 7f, 3.2f, 1.2f, detalle)               // el disparador
            rr(4f, 10f, 40f, 24f, 5f, cuerpo)
            rr(4f, 10f, 40f, 3f, 1.5f, luz.copy(alpha = 0.35f))  // el canto de arriba, con luz
            rr(7f, 13.5f, 9f, 5f, 1f, Destello)                   // el flash
            rr(18.5f, 13.5f, 4.5f, 3.4f, 0.8f, Cristal)           // el visor
            lente(30f, 23f, 8.4f)
            rr(7f, 28.6f, 11f, 1.6f, 0.8f, detalle.copy(alpha = 0.6f))
        }
        Pelicula.Cuerpo.VIDEO -> {
            rr(15f, 7.5f, 2.6f, 6f, 1f, detalle); rr(29f, 7.5f, 2.6f, 6f, 1f, detalle)
            rr(13.5f, 6.8f, 20f, 3.2f, 1.6f, detalle)            // el asa
            rr(10f, 12.5f, 28f, 19f, 4f, cuerpo)
            rr(3f, 15f, 9.5f, 13f, 2.2f, detalle)                // el tubo del objetivo
            rr(1.6f, 16.4f, 2.6f, 10.2f, 1.1f, Cristal)
            circ(2.9f, 19f, 0.7f, Brillo)
            rr(36f, 10.5f, 9f, 6.4f, 2.2f, detalle)              // el visor de atrás
            rr(43.2f, 11.4f, 2f, 4.6f, 1f, Cristal)
            rr(17f, 16.5f, 15f, 10.5f, 1.6f, detalle)            // la pantalla que se abre
            rr(18.4f, 17.9f, 12.2f, 7.7f, 1f, Color(0xFF2E4A66))
            rr(18.4f, 17.9f, 12.2f, 2.4f, 1f, Color.White.copy(alpha = 0.12f))
            circ(35f, 15.2f, 1.2f, Color(0xFFFF5A5A))            // el punto rojo de grabar
            rr(12f, 28.6f, 24f, 1.3f, 0.65f, detalle.copy(alpha = 0.55f))
        }
        Pelicula.Cuerpo.MOVIL -> {
            rr(15.5f, 2.5f, 17f, 34f, 4.2f, cuerpo)
            rr(15.5f, 2.5f, 17f, 3f, 2f, luz.copy(alpha = 0.3f))
            rr(21.5f, 4.4f, 5f, 0.9f, 0.45f, detalle)            // el altavoz
            rr(18f, 6.6f, 12f, 10.6f, 1.6f, Color(0xFF233552))   // la pantalla pequeña
            rr(18f, 6.6f, 12f, 3.4f, 1.6f, Color.White.copy(alpha = 0.13f))
            rr(19.6f, 18.4f, 8.8f, 2.6f, 1.3f, detalle)          // la cruceta
            circ(24f, 19.7f, 0.9f, luz)
            for (f in 0 until 4) for (c in 0 until 3) rr(18.4f + c * 4.1f, 22.6f + f * 3.3f, 3f, 2f, 0.9f, luz.copy(alpha = 0.85f))
        }
        Pelicula.Cuerpo.INSTANTANEA -> {
            rr(6f, 6f, 36f, 30f, 7f, cuerpo)
            rr(6f, 6f, 36f, 4f, 3f, luz.copy(alpha = 0.35f))
            rr(9.5f, 9.5f, 10f, 5f, 1.5f, Destello)               // el flash
            rr(31.5f, 9.8f, 5.4f, 4.2f, 1.1f, Cristal)            // el visor
            lente(24f, 22.5f, 9.2f)
            circ(36.5f, 29.5f, 2f, Color(0xFFE5484D))             // el disparador
            rr(12f, 33f, 24f, 1.5f, 0.75f, detalle)               // la ranura por donde sale la foto
        }
        Pelicula.Cuerpo.DESECHABLE -> {
            rr(8f, 8.6f, 5.5f, 2.8f, 1f, detalle)                 // el disparador
            rr(32f, 8f, 9f, 3.4f, 1f, detalle)                    // la rueda de pasar foto
            for (k in 0 until 5) rr(32.8f + k * 1.7f, 8.4f, 0.7f, 2.6f, 0.3f, Color.Black.copy(alpha = 0.35f))
            rr(4f, 11f, 40f, 22f, 3f, cuerpo)
            drawRect(Color.White.copy(alpha = 0.85f), Offset(ox + 4f * u, oy + 18.5f * u), Size(40f * u, 7.5f * u)) // la faja de cartón
            drawRect(cuerpo.copy(alpha = 0.6f), Offset(ox + 6f * u, oy + 21.4f * u), Size(9f * u, 1.4f * u))
            rr(8f, 13.6f, 4f, 3f, 0.8f, Cristal)                  // el visor
            lente(20f, 22f, 5.2f, Aro)
            rr(29.5f, 13.6f, 11f, 6f, 1f, Destello)                // el flash
            rr(29.5f, 13.6f, 11f, 2f, 1f, Color.White.copy(alpha = 0.6f))
        }
        Pelicula.Cuerpo.CARRETE -> {
            val placa = Color(0xFFD5D8DD)
            rr(7f, 9.4f, 6.5f, 3.2f, 1f, Color(0xFF3A3D45))       // la rueda de rebobinar
            rr(33.5f, 9.8f, 4.5f, 2.8f, 1f, Color(0xFF3A3D45))    // el disparador
            rr(3f, 12f, 42f, 22f, 4f, cuerpo)
            rr(3f, 12f, 42f, 8f, 4f, placa)                        // la placa de arriba, de metal
            drawRect(placa, Offset(ox + 3f * u, oy + 16f * u), Size(42f * u, 3.6f * u))
            rr(33f, 13.8f, 7f, 3.6f, 0.8f, Cristal)                // las ventanas del visor
            rr(6.5f, 13.8f, 4f, 3.2f, 0.8f, Cristal)
            lente(22f, 25.5f, 8.6f, Color(0xFF26282E))
        }
        Pelicula.Cuerpo.DESPEGABLE -> {
            rr(6f, 7f, 36f, 29f, 4f, cuerpo)
            rr(8.5f, 9.2f, 4.4f, 3.2f, 0.8f, Cristal)             // el telémetro
            rr(35f, 9.2f, 4.4f, 3.2f, 0.8f, Cristal)
            // el fuelle: rectángulos que se van metiendo, claro y oscuro
            rr(11f, 11f, 26f, 22f, 3f, Color(0xFF1C1C1E))
            rr(13f, 13f, 22f, 18f, 3f, Color(0xFF2E2E31))
            rr(15f, 15f, 18f, 14f, 2.6f, Color(0xFF1C1C1E))
            rr(16.4f, 16.2f, 15.2f, 11.8f, 2f, Color(0xFFBFC3C9)) // la placa del objetivo
            lente(24f, 22.1f, 5.2f, Color(0xFF26282E))
            rr(19.5f, 33.6f, 3.2f, 3.2f, 0.6f, Destello)           // las lengüetas de tirar
            rr(25.3f, 33.6f, 3.2f, 3.2f, 0.6f, Destello)
        }
    }
}

// ------------------------------------------------------------------------------------------ la muestra de cada película

/** La muestra de cada película: un retrato pequeño revelado con ella (se calcula una vez y se guarda). */
private object Muestras {
    private val hechas = HashMap<String, ImageBitmap>()

    fun de(p: Pelicula): ImageBitmap = synchronized(hechas) { hechas[p.id] } ?: run {
        val base = Escenas.pintar(Escenas.Escena.RETRATO, 60, 80, 3).recorte(6, 10, 48, 48)
        val img = Revelar.aBitmap(Lut3D.desde(p.ajustes, 17).aplicar(base)).asImageBitmap()
        synchronized(hechas) { hechas.getOrPut(p.id) { img } }
    }
}

/** La muestra de una película en un círculo (vacío mientras se calcula). */
@Composable
fun MuestraPelicula(p: Pelicula, modifier: Modifier = Modifier) {
    val img by produceState<ImageBitmap?>(null, p.id) { value = withContext(Dispatchers.Default) { runCatching { Muestras.de(p) }.getOrNull() } }
    Box(modifier.clip(CircleShape).background(Colores.Panel3)) {
        img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

// ------------------------------------------------------------------------------------------ el carrusel de cámaras

/**
 * Las cámaras de antes en fila, cada una con su dibujo, su nombre y su año. La elegida va centrada y con borde Iris;
 * tocarla otra vez (o mantener pulsada cualquiera) abre sus ajustes: la fecha, el flash, el papel…
 */
@Composable
fun CarruselCamaras(
    camaras: List<Pelicula>,
    elegida: Pelicula,
    modifier: Modifier = Modifier,
    tocadas: Set<String> = emptySet(),
    alAjustes: (Pelicula) -> Unit,
    alElegir: (Pelicula) -> Unit,
) {
    val lista = rememberLazyListState()
    val menos = LocalMenosMovimiento.current
    val densidad = LocalDensity.current
    val i = camaras.indexOfFirst { it.id == elegida.id }
    val ancho = 152.dp
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val lado = (maxWidth / 2 - ancho / 2).coerceAtLeast(16.dp)
        LaunchedEffect(i, camaras) {
            snapshotFlow { lista.layoutInfo.viewportSize.width }.first { it > 0 }
            val destino = i.coerceAtLeast(0)
            val visor = lista.layoutInfo.viewportSize.width
            val item = with(densidad) { ancho.roundToPx() }
            val off = item / 2 - visor / 2 + with(densidad) { lado.roundToPx() }
            if (menos) lista.scrollToItem(destino, off) else lista.animateScrollToItem(destino, off)
        }
        LazyRow(
            Modifier.fillMaxWidth(),
            state = lista,
            contentPadding = PaddingValues(horizontal = lado),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(camaras, key = { _, p -> p.id }) { k, p ->
                val sel = k == i
                val fondo by animateColorAsState(if (sel) Colores.IrisHondo else Colores.Panel, Muelles.efecto(), label = "f")
                val borde by animateColorAsState(if (sel) Colores.Iris else Color.Transparent, Muelles.efecto(), label = "b")
                val escala by animateFloatAsState(if (sel) 1f else 0.94f, Muelles.espacial(), label = "e")
                Row(
                    Modifier
                        .width(ancho)
                        .height(58.dp)
                        .graphicsLayer { scaleX = escala; scaleY = escala }
                        .pulsable(
                            Sonido.Look, Haptica.Tic,
                            etiqueta = if (sel) "Ajustes de ${p.nombre}" else "Usar ${p.nombre}",
                            alPulsarLargo = { alAjustes(p) },
                        ) { if (sel) alAjustes(p) else alElegir(p) }
                        .clip(RoundedCornerShape(18.dp))
                        .background(fondo)
                        .border(1.5.dp, borde, RoundedCornerShape(18.dp))
                        .padding(start = 6.dp, end = 10.dp)
                        .semantics(mergeDescendants = true) { stateDescription = if (sel) "Elegida. Toca otra vez para sus ajustes" else "" },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DibujoCamara(p, Modifier.size(50.dp, 42.dp))
                    Spacer(Modifier.width(6.dp))
                    Column(Modifier.weight(1f)) {
                        BasicText(p.nombre, style = fuerte(13.sp, if (sel) Colores.Iris else Colores.Tinta), maxLines = 1)
                        p.ficha?.let { BasicText(it, style = texto(11.sp, Colores.Gris), maxLines = 1) }
                    }
                    // la elegida enseña que tiene ajustes; un punto si ya los has tocado
                    if (sel) Box(contentAlignment = Alignment.TopEnd) {
                        Icono(Iconos.ajustes, Colores.Iris, tam = 16.dp)
                        if (p.id in tocadas) Box(Modifier.size(6.dp).clip(CircleShape).background(Colores.Iris))
                    }
                }
            }
        }
    }
}
