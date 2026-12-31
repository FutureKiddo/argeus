package com.nocheconfy.argeus.ui.piezas

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector4D
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.nocheconfy.argeus.logica.Alineador
import com.nocheconfy.argeus.logica.Comparar
import com.nocheconfy.argeus.logica.Esqueleto
import com.nocheconfy.argeus.logica.Guia
import com.nocheconfy.argeus.logica.HUESOS
import com.nocheconfy.argeus.logica.Horizonte
import com.nocheconfy.argeus.logica.Recorte
import com.nocheconfy.argeus.ui.Enfoque
import com.nocheconfy.argeus.ui.tema.Colores
import com.nocheconfy.argeus.ui.tema.Haptica
import com.nocheconfy.argeus.ui.tema.LocalMenosMovimiento
import com.nocheconfy.argeus.ui.tema.LocalSentidos
import com.nocheconfy.argeus.ui.tema.Muelles
import com.nocheconfy.argeus.ui.tema.Sonido
import kotlinx.coroutines.delay

/** Los tercios: líneas finas, apenas se ven. */
@Composable
fun Cuadricula(rejilla: com.nocheconfy.argeus.logica.Rejilla = com.nocheconfy.argeus.logica.Rejilla.TERCIOS, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        val c = Color.White.copy(alpha = if (rejilla == com.nocheconfy.argeus.logica.Rejilla.CRUZ) 0.7f else 0.2f)
        for (l in rejilla.lineas()) {
            drawLine(c, Offset(size.width * l[0], size.height * l[1]), Offset(size.width * l[2], size.height * l[3]), (if (rejilla == com.nocheconfy.argeus.logica.Rejilla.CRUZ) 1.5.dp else 1.dp).toPx())
        }
    }
}

private val ConvRecorte = TwoWayConverter<Recorte, AnimationVector4D>(
    { AnimationVector4D(it.x, it.y, it.ancho, it.alto) },
    { Recorte(it.v1, it.v2, it.v3, it.v4) },
)

/**
 * La zona que se guarda: con una proporción o un plano elegido, lo de fuera se oscurece y una línea fina marca el
 * borde. Lo que se ve claro es exactamente lo que sale en la foto (el original se guarda entero). Null = todo.
 */
@Composable
fun ZonaClara(zona: Recorte?, modifier: Modifier = Modifier) {
    val menos = LocalMenosMovimiento.current
    val r = zona ?: Recorte(0f, 0f, 1f, 1f)
    val anim = remember { Animatable(r, ConvRecorte) }
    val alfa by animateFloatAsState(if (zona == null) 0f else 1f, tween(220), label = "alfa")
    LaunchedEffect(r) { if (menos) anim.snapTo(r) else anim.animateTo(r, spring(0.86f, 420f)) }
    Canvas(modifier.fillMaxSize()) {
        if (alfa <= 0f) return@Canvas
        val a = anim.value
        val x0 = a.x * size.width; val y0 = a.y * size.height
        val x1 = (a.x + a.ancho) * size.width; val y1 = (a.y + a.alto) * size.height
        val velo = Color.Black.copy(alpha = 0.62f * alfa)
        drawRect(velo, Offset.Zero, Size(size.width, y0))
        drawRect(velo, Offset(0f, y1), Size(size.width, size.height - y1))
        drawRect(velo, Offset(0f, y0), Size(x0, y1 - y0))
        drawRect(velo, Offset(x1, y0), Size(size.width - x1, y1 - y0))
        drawRect(Color.White.copy(alpha = 0.7f * alfa), Offset(x0, y0), Size(x1 - x0, y1 - y0), style = Stroke(1.dp.toPx()))
    }
}

/**
 * El encuadre que propone Argeus: cuatro esquinas Iris que se mueven con muelle cuando cambia la propuesta. Es solo
 * una guía (la foto no se recorta a ellas); con [velo], fuera del encuadre la imagen se oscurece un poco.
 */
@Composable
fun EsquinasEncuadre(recorte: Recorte?, modifier: Modifier = Modifier, velo: Boolean = true) {
    val menos = LocalMenosMovimiento.current
    val r = recorte ?: Recorte(0f, 0f, 1f, 1f)
    val anim = remember { Animatable(r, ConvRecorte) }
    val alfa by animateFloatAsState(if (recorte == null) 0f else 1f, tween(260), label = "alfa")
    LaunchedEffect(r) { if (menos) anim.snapTo(r) else anim.animateTo(r, spring(0.78f, 260f)) }
    Canvas(modifier.fillMaxSize()) {
        if (alfa <= 0f) return@Canvas
        val a = anim.value
        val x0 = a.x * size.width; val y0 = a.y * size.height
        val x1 = (a.x + a.ancho) * size.width; val y1 = (a.y + a.alto) * size.height
        if (velo) {
            val v = Color.Black.copy(alpha = 0.32f * alfa)
            drawRect(v, Offset.Zero, Size(size.width, y0))
            drawRect(v, Offset(0f, y1), Size(size.width, size.height - y1))
            drawRect(v, Offset(0f, y0), Size(x0, y1 - y0))
            drawRect(v, Offset(x1, y0), Size(size.width - x1, y1 - y0))
        }
        val l = 24.dp.toPx()
        val g = 3.dp.toPx()
        val c = Colores.Iris.copy(alpha = alfa)
        fun esquina(px: Float, py: Float, dx: Float, dy: Float) {
            val p = Path().apply { moveTo(px + dx * l, py); lineTo(px, py); lineTo(px, py + dy * l) }
            drawPath(p, c, style = Stroke(g, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        esquina(x0, y0, 1f, 1f); esquina(x1, y0, -1f, 1f); esquina(x0, y1, 1f, -1f); esquina(x1, y1, -1f, -1f)
    }
}

/**
 * El nivel: una línea partida en el centro que marca el horizonte de verdad (va paralela a lo que ves: si el móvil se
 * tuerce, ella no). Las marcas tenues son el móvil recto en la postura en que lo sujetas (vertical u horizontal). Al
 * quedar recto se vuelve Iris, se junta en una sola línea y vibra una vez (sin sonido: el nivel no debe molestar).
 * Sin [valido] (mirando al suelo o al cielo) no se pinta; al volver, empieza de cero, sin el ángulo de antes.
 */
@Composable
fun Nivel(giro: Float, nivelado: Boolean, modifier: Modifier = Modifier, valido: Boolean = true, orientacion: Int = 0) {
    val sentidos = LocalSentidos.current
    val vista = LocalView.current
    val menos = LocalMenosMovimiento.current
    val limite = Horizonte.GIRO_MAXIMO
    // un solo ángulo para la línea (la postura más lo torcido): al pasar de vertical a horizontal, el móvil casi no se
    // ha movido y la línea tampoco (si se animaran por separado, daría un latigazo)
    val total = remember { Animatable(orientacion + giro.coerceIn(-limite, limite)) }
    var eraValido by remember { mutableStateOf(valido) }
    LaunchedEffect(giro, valido, orientacion) {
        val destino = cercano(total.value, orientacion + giro.coerceIn(-limite, limite))
        val deGolpe = !eraValido || menos
        eraValido = valido
        // un muelle duro: sigue al sensor sin quedarse atrás (el suavizado ya lo hace el nivel)
        if (deGolpe) total.snapTo(destino) else total.animateTo(destino, spring(1f, 1500f))
    }
    // las marcas tenues: el móvil recto en la postura en que lo sujetas
    val base = remember { Animatable(orientacion.toFloat()) }
    LaunchedEffect(orientacion) {
        val destino = cercano(base.value, orientacion.toFloat())
        if (menos) base.snapTo(destino) else base.animateTo(destino, spring(0.9f, 400f))
    }
    val visible by animateFloatAsState(if (valido) 1f else 0f, tween(160), label = "visible")
    val color by animateColorAsState(if (nivelado) Colores.Iris else Color.White.copy(alpha = 0.7f), tween(200), label = "color")
    val hueco by animateFloatAsState(if (nivelado) 0f else 1f, Muelles.espacial(), label = "hueco")
    var antes by remember { mutableStateOf(nivelado) }
    LaunchedEffect(nivelado) { if (nivelado && !antes) sentidos.sentir(Haptica.Umbral, vista); antes = nivelado }
    Canvas(modifier.fillMaxSize()) {
        if (visible <= 0f) return@Canvas
        val largo = size.width * 0.16f
        val h = 14.dp.toPx() * hueco
        val grosor = 2.dp.toPx()
        val c = color.copy(alpha = color.alpha * visible)
        // el horizonte de verdad: en la pantalla gira lo mismo que la imagen (al revés que el móvil)
        rotate(total.value, center) {
            drawLine(c, Offset(center.x - h - largo, center.y), Offset(center.x - h, center.y), grosor, StrokeCap.Round)
            drawLine(c, Offset(center.x + h, center.y), Offset(center.x + h + largo, center.y), grosor, StrokeCap.Round)
        }
        // la referencia fija (el móvil recto), muy tenue
        if (!nivelado) rotate(base.value, center) {
            val r = Color.White.copy(alpha = 0.3f * visible)
            drawLine(r, Offset(center.x - h - largo - 18.dp.toPx(), center.y), Offset(center.x - h - largo - 6.dp.toPx(), center.y), 1.5.dp.toPx())
            drawLine(r, Offset(center.x + h + largo + 6.dp.toPx(), center.y), Offset(center.x + h + largo + 18.dp.toPx(), center.y), 1.5.dp.toPx())
        }
    }
}

/** [a] grados dando la vuelta por el camino más corto desde [desde] (sin saltos de 360° al cruzar el 0). */
private fun cercano(desde: Float, a: Float): Float {
    var x = a
    while (x - desde > 180f) x -= 360f
    while (x - desde < -180f) x += 360f
    return x
}

/** El cuadro de enfoque: aparece grande, se encoge con rebote hasta su sitio y, al rato, se queda tenue. */
@Composable
fun CuadroEnfoque(e: Enfoque?, modifier: Modifier = Modifier) {
    e ?: return
    val sentidos = LocalSentidos.current
    val vista = LocalView.current
    val escala = remember(e.vez) { Animatable(1.6f) }
    val alfa = remember(e.vez) { Animatable(1f) }
    LaunchedEffect(e.vez) {
        sentidos.oir(Sonido.Enfoque); sentidos.sentir(Haptica.Confirmar, vista)
        escala.animateTo(1f, spring(0.55f, 420f))
        // fijado: se queda entero (hasta que tocas otra vez); si no, se apaga un poco
        if (!e.fijado) { delay(1400); alfa.animateTo(0.45f, tween(400)) }
    }
    Canvas(modifier.fillMaxSize()) {
        val lado = (if (e.cara) 84.dp else if (e.fijado) 76.dp else 68.dp).toPx() * escala.value
        val c = Offset(e.x * size.width, e.y * size.height)
        drawRect(Colores.Iris.copy(alpha = alfa.value), Offset(c.x - lado / 2, c.y - lado / 2), Size(lado, lado), style = Stroke(1.6.dp.toPx()))
        // la marca del sol (exposición) al lado
        val s = 4.dp.toPx()
        drawCircle(Colores.Iris.copy(alpha = alfa.value), s, Offset(c.x + lado / 2 + s * 3, c.y))
        // fijado: las esquinas por dentro, más gruesas (se ve que está bloqueado)
        if (e.fijado) {
            val k = lado * 0.22f; val g = 3.dp.toPx(); val x0 = c.x - lado / 2; val y0 = c.y - lado / 2; val x1 = c.x + lado / 2; val y1 = c.y + lado / 2
            val col = Colores.Iris.copy(alpha = alfa.value)
            for ((px, py, dx, dy) in listOf(floatArrayOf(x0, y0, 1f, 1f), floatArrayOf(x1, y0, -1f, 1f), floatArrayOf(x0, y1, 1f, -1f), floatArrayOf(x1, y1, -1f, -1f)).map { it.toList() }) {
                drawLine(col, Offset(px, py), Offset(px + dx * k, py), g)
                drawLine(col, Offset(px, py), Offset(px, py + dy * k), g)
            }
        }
    }
}

/**
 * La guía de pose encima de la imagen: la postura que buscas (Iris, gruesa) y dónde está ahora la persona (blanca,
 * fina). La parte que más falta lleva un círculo a trazos donde tiene que ir.
 */
@Composable
fun GuiaEncima(guia: Guia, vivos: List<Esqueleto>, lectura: Alineador.Lectura?, espejo: Boolean, modifier: Modifier = Modifier, espejoGuia: Boolean = espejo) {
    val alineado = lectura?.estado == Alineador.Estado.ALINEADO
    val color by animateColorAsState(if (alineado) Colores.Iris else Colores.Iris.copy(alpha = 0.85f), tween(200), label = "c")
    val grosor by animateFloatAsState(if (alineado) 6f else 4f, Muelles.espacial(), label = "g")
    val vivoAlfa by animateFloatAsState(if (alineado) 0f else 0.55f, tween(300), label = "v")
    Canvas(modifier.fillMaxSize()) {
        fun x(v: Float) = (if (espejo) 1f - v else v) * size.width
        fun xg(v: Float) = (if (espejoGuia) 1f - v else v) * size.width
        fun y(v: Float) = v * size.height
        for (c in guia.cuerpos) esqueleto(c, color, grosor.dp.toPx(), ::xg, ::y, juntas = true)
        for (v in vivos) esqueleto(v, Color.White.copy(alpha = vivoAlfa), 2.dp.toPx(), ::x, ::y, juntas = false)
        // la parte que más falta: un círculo a trazos donde tiene que ir
        if (!alineado) {
            val objetivo = guia.cuerpos.firstOrNull()
            val vivo = vivos.firstOrNull()
            if (objetivo != null && vivo != null) {
                Comparar.peorParte(vivo, objetivo)?.let { (parte, _) ->
                    objetivo.visible(parte)?.let { p ->
                        drawCircle(Colores.Iris, 13.dp.toPx(), Offset(xg(p.x), y(p.y)), style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))))
                    }
                }
            }
        }
    }
}

private fun DrawScope.esqueleto(c: Esqueleto, color: Color, grosor: Float, x: (Float) -> Float, y: (Float) -> Float, juntas: Boolean) {
    if (color.alpha <= 0.01f) return
    for ((a, b) in HUESOS) {
        val pa = c.visible(a) ?: continue
        val pb = c.visible(b) ?: continue
        drawLine(color, Offset(x(pa.x), y(pa.y)), Offset(x(pb.x), y(pb.y)), grosor, StrokeCap.Round)
    }
    if (juntas) for ((_, p) in c.puntos) if (p.confianza >= 0.5f) drawCircle(color, grosor * 0.9f, Offset(x(p.x), y(p.y)))
    // la cabeza: un círculo a trazos alrededor de la nariz
    c.visible(com.nocheconfy.argeus.logica.Articulacion.NARIZ)?.let { n ->
        val hombros = listOfNotNull(c.visible(com.nocheconfy.argeus.logica.Articulacion.HOMBRO_IZQ), c.visible(com.nocheconfy.argeus.logica.Articulacion.HOMBRO_DER))
        val ancho = if (hombros.size == 2) kotlin.math.abs(x(hombros[0].x) - x(hombros[1].x)) else 40f
        drawCircle(color, ancho * 0.36f, Offset(x(n.x), y(n.y)), style = Stroke(grosor * 0.7f, pathEffect = if (juntas) PathEffect.dashPathEffect(floatArrayOf(10f, 8f)) else null))
    }
}
