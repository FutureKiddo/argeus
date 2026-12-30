package com.nocheconfy.argeus.ui.piezas

import kotlinx.coroutines.flow.first

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nocheconfy.argeus.logica.Exposicion
import com.nocheconfy.argeus.logica.Pelicula
import com.nocheconfy.argeus.ui.tema.Colores
import com.nocheconfy.argeus.ui.tema.Haptica
import com.nocheconfy.argeus.ui.tema.LocalMenosMovimiento
import com.nocheconfy.argeus.ui.tema.LocalSentidos
import com.nocheconfy.argeus.ui.tema.Muelles
import com.nocheconfy.argeus.ui.tema.Sonido
import com.nocheconfy.argeus.ui.tema.cifras
import com.nocheconfy.argeus.ui.tema.fuerte
import com.nocheconfy.argeus.ui.tema.pulsable
import com.nocheconfy.argeus.ui.tema.texto
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Las películas en fila: la elegida en Iris y centrada (la fila se desliza sola hasta ella con muelle).
 * Cambiar suena a «prisma» y da un tic en la mano.
 */
@Composable
fun CarruselPeliculas(peliculas: List<Pelicula>, elegida: Pelicula, modifier: Modifier = Modifier, alElegir: (Pelicula) -> Unit) {
    val lista = rememberLazyListState()
    val menos = LocalMenosMovimiento.current
    val densidad = LocalDensity.current
    val i = peliculas.indexOfFirst { it.id == elegida.id }
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth()) {
        // relleno de medio ancho: hasta la primera y la última pueden quedar en el centro
        val lado = (maxWidth / 2 - 60.dp).coerceAtLeast(16.dp)
        LaunchedEffect(i, peliculas) {
            // hay que esperar a que la fila esté medida (si no, el cálculo sale con ancho 0 y la elegida queda cortada)
            androidx.compose.runtime.snapshotFlow { lista.layoutInfo.viewportSize.width }.first { it > 0 }
            val destino = i.coerceAtLeast(0)
            val ancho = lista.layoutInfo.viewportSize.width
            val item = lista.layoutInfo.visibleItemsInfo.firstOrNull { it.index == destino }?.size ?: with(densidad) { 96.dp.roundToPx() }
            val off = item / 2 - ancho / 2 + with(densidad) { lado.roundToPx() }
            if (menos) lista.scrollToItem(destino, off) else lista.animateScrollToItem(destino, off)
        }
        LazyRow(
            Modifier.fillMaxWidth(),
            state = lista,
            contentPadding = PaddingValues(horizontal = lado),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(peliculas, key = { _, p -> p.id }) { k, p ->
                val sel = k == i
                val fondo by androidx.compose.animation.animateColorAsState(if (sel) Colores.Iris else Colores.Panel, Muelles.efecto(), label = "f")
                val tinta by androidx.compose.animation.animateColorAsState(if (sel) Colores.SobreIris else Colores.Tinta2, Muelles.efecto(), label = "t")
                // cada película con su muestra: un retrato pequeño revelado con ella
                Row(
                    Modifier
                        .pulsable(Sonido.Look, Haptica.Tic, etiqueta = "Usar ${p.nombre}") { if (!sel) alElegir(p) }
                        .clip(CircleShape)
                        .background(fondo)
                        .padding(start = 6.dp, end = 15.dp, top = 6.dp, bottom = 6.dp)
                        .semantics(mergeDescendants = true) { stateDescription = if (sel) "Elegida" else "" },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MuestraPelicula(p, Modifier.size(28.dp))
                    Spacer(Modifier.width(8.dp))
                    BasicText(p.nombre, style = fuerte(14.sp, tinta), maxLines = 1)
                }
            }
        }
    }
}

/**
 * La rueda de los mandos: una regla que se arrastra de lado. Cada marca es un paso (suena un tic y vibra);
 * al soltar se queda en la marca más cercana con muelle. Para lectores de pantalla, es una barra con su valor.
 */
@Composable
fun Regla(
    pasos: Int,
    indice: Int,
    descripcion: String,
    valorTexto: String,
    modifier: Modifier = Modifier,
    habilitada: Boolean = true,
    alCambiar: (Int) -> Unit,
) {
    val sentidos = LocalSentidos.current
    val vista = LocalView.current
    val scope = rememberCoroutineScope()
    val paso = with(LocalDensity.current) { 14.dp.toPx() }
    val actual by rememberUpdatedState(indice)
    val cambiar by rememberUpdatedState(alCambiar)
    // posición «continua» mientras se arrastra (en pasos)
    val pos = remember { Animatable(indice.toFloat()) }
    var arrastrando by remember { mutableStateOf(false) }
    LaunchedEffect(indice) { if (!arrastrando) pos.animateTo(indice.toFloat(), spring(0.8f, 500f)) }
    Canvas(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .semantics {
                contentDescription = descripcion
                stateDescription = valorTexto
                progressBarRangeInfo = ProgressBarRangeInfo(indice.toFloat(), 0f..(pasos - 1).toFloat(), pasos - 2)
                setProgress { v -> cambiar(v.roundToInt().coerceIn(0, pasos - 1)); true }
            }
            .draggable(
                rememberDraggableState { d ->
                    scope.launch {
                        val nuevo = (pos.value - d / paso).coerceIn(0f, (pasos - 1).toFloat())
                        pos.snapTo(nuevo)
                        val n = nuevo.roundToInt()
                        if (n != actual) {
                            sentidos.oir(Sonido.Tic); sentidos.sentir(Haptica.Tic, vista)
                            cambiar(n)
                        }
                    }
                },
                Orientation.Horizontal,
                enabled = habilitada,
                onDragStarted = { arrastrando = true },
                onDragStopped = { arrastrando = false; pos.animateTo(actual.toFloat(), spring(0.75f, 420f)) },
            ),
    ) {
        val centro = size.width / 2
        val p = pos.value
        val desde = (p - centro / paso - 1).toInt().coerceAtLeast(0)
        val hasta = (p + centro / paso + 1).toInt().coerceAtMost(pasos - 1)
        for (k in desde..hasta) {
            val x = centro + (k - p) * paso
            val lejos = (abs(x - centro) / centro).coerceIn(0f, 1f)
            val alto = if (k % 3 == 0) size.height * 0.5f else size.height * 0.28f
            drawLine(
                Color.White.copy(alpha = (if (habilitada) 0.75f else 0.3f) * (1f - lejos * 0.8f)),
                Offset(x, size.height / 2 - alto / 2), Offset(x, size.height / 2 + alto / 2), 1.5.dp.toPx(), StrokeCap.Round,
            )
        }
        drawLine(Colores.Iris, Offset(centro, 4.dp.toPx()), Offset(centro, size.height - 4.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
    }
}

/** El histograma de la luz, relleno en Iris; si se queman las luces, el final se pinta en rojo suave. */
@Composable
fun Histograma(m: Exposicion.Medida?, modifier: Modifier = Modifier) {
    val forma = remember(m) {
        m ?: return@remember FloatArray(64)
        val bins = FloatArray(64) { k -> (0 until 4).sumOf { m.histograma[k * 4 + it] }.toFloat() }
        // suave (media de tres) y normalizado al pico (con raíz para que se vea la forma)
        val suave = FloatArray(64) { k -> (bins[(k - 1).coerceAtLeast(0)] + bins[k] * 2 + bins[(k + 1).coerceAtMost(63)]) / 4f }
        val pico = suave.max().coerceAtLeast(1f)
        FloatArray(64) { kotlin.math.sqrt(suave[it] / pico) }
    }
    val crecer = remember { Animatable(0f) }
    LaunchedEffect(Unit) { crecer.animateTo(1f, Muelles.espacialLento()) }
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val path = Path().apply {
            moveTo(0f, h)
            for (k in 0 until 64) lineTo(k / 63f * w, h - forma[k] * h * 0.95f * crecer.value)
            lineTo(w, h); close()
        }
        drawPath(path, Colores.Iris.copy(alpha = 0.9f))
        if ((m?.quemado ?: 0f) > 0.02f) {
            drawRect(Colores.Aviso.copy(alpha = 0.85f), Offset(w * 61 / 64f, 0f), androidx.compose.ui.geometry.Size(w * 3 / 64f, h))
        }
    }
}

/** Qué dice el histograma, en palabras. */
fun consejoDeLuz(m: Exposicion.Medida?): String = when {
    m == null -> "Midiendo la luz…"
    m.quemado > 0.06f -> "Las luces se están quemando: baja la exposición"
    m.quemado > 0.02f -> "Altas luces a punto de quemarse"
    m.empastado > 0.15f -> "Las sombras se están quedando negras"
    m.media < 0.15f -> "Hay poca luz: sube el ISO o busca una lámpara"
    else -> "La luz está bien repartida"
}

/**
 * Un deslizador de revelado: nombre a la izquierda, valor a la derecha y, debajo, la barra con el relleno Iris
 * desde el cero. Tocar dos veces vuelve al cero. Al pasar por el cero da un tic.
 */
@Composable
fun Deslizador(
    nombre: String,
    valor: Float,
    modifier: Modifier = Modifier,
    rango: ClosedFloatingPointRange<Float> = -1f..1f,
    cero: Float = 0f,
    texto: (Float) -> String = { v -> (if (v > 0.005f) "+" else if (v < -0.005f) "−" else "") + (abs(v) * 100).roundToInt() },
    alCambiar: (Float) -> Unit,
) {
    val sentidos = LocalSentidos.current
    val vista = LocalView.current
    val v by rememberUpdatedState(valor)
    val cambiar by rememberUpdatedState(alCambiar)
    var ancho by remember { mutableFloatStateOf(1f) }
    val visto by animateFloatAsState(valor, spring(0.9f, 900f), label = "v")
    fun mover(nuevo: Float) {
        val n = nuevo.coerceIn(rango.start, rango.endInclusive)
        if ((v - cero) * (n - cero) < 0f || (n == cero && v != cero)) sentidos.sentir(Haptica.Tic, vista)
        cambiar(n)
    }
    Column(modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BasicText(nombre, Modifier.weight(1f), style = texto(14.sp, Colores.Tinta2))
            BasicText(texto(valor), style = cifras(15.sp, if (abs(valor - cero) > 0.005f) Colores.Iris else Colores.Gris))
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(32.dp)
                .semantics {
                    contentDescription = nombre
                    stateDescription = texto(valor)
                    progressBarRangeInfo = ProgressBarRangeInfo(valor, rango)
                    setProgress { n -> mover(n); true }
                }
                .pointerInput(rango) {
                    detectTapGestures(onDoubleTap = { sentidos.oir(Sonido.Toque); mover(cero) }, onTap = { o -> mover(rango.start + (o.x / size.width) * (rango.endInclusive - rango.start)) })
                }
                .draggable(
                    rememberDraggableState { d -> mover(v + d / ancho * (rango.endInclusive - rango.start)) },
                    Orientation.Horizontal,
                ),
        ) {
            ancho = size.width
            val y = size.height / 2
            fun x(f: Float) = (f - rango.start) / (rango.endInclusive - rango.start) * size.width
            drawLine(Colores.Panel3, Offset(0f, y), Offset(size.width, y), 4.dp.toPx(), StrokeCap.Round)
            drawLine(Colores.Iris, Offset(x(cero), y), Offset(x(visto), y), 4.dp.toPx(), StrokeCap.Round)
            if (cero > rango.start && cero < rango.endInclusive) drawCircle(Colores.Gris2, 2.5.dp.toPx(), Offset(x(cero), y))
            drawCircle(Colores.Tinta, 11.dp.toPx(), Offset(x(visto), y))
        }
    }
}
