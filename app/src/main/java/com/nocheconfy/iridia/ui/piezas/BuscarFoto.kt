package com.nocheconfy.iridia.ui.piezas

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nocheconfy.iridia.logica.Busqueda
import com.nocheconfy.iridia.logica.Recorte
import com.nocheconfy.iridia.ui.tema.Colores
import com.nocheconfy.iridia.ui.tema.Haptica
import com.nocheconfy.iridia.ui.tema.Iconos
import com.nocheconfy.iridia.ui.tema.LocalMenosMovimiento
import com.nocheconfy.iridia.ui.tema.LocalSentidos
import com.nocheconfy.iridia.ui.tema.Sonido
import com.nocheconfy.iridia.ui.tema.cifras
import com.nocheconfy.iridia.ui.tema.fuerte
import com.nocheconfy.iridia.ui.tema.pulsable
import com.nocheconfy.iridia.ui.tema.texto

/** Los colores de los tres encuadres (el mejor, en Iris). */
private val COLORES = listOf(Colores.Iris, Color(0xFF8FE3EE), Color(0xFFFFC58A))

/** Un recorte visto en el visor: con la cámara de delante, la imagen va en espejo. */
private fun Recorte.enVisor(espejo: Boolean) = if (espejo) Recorte(1f - x - ancho, y, ancho, alto) else this

/** El encuadre que hay debajo de un toque (0..1 del visor): el más pequeño que lo contiene. */
fun hallazgoEn(b: Busqueda?, x: Float, y: Float, espejo: Boolean): Int? {
    if (b == null || (b.fase != Busqueda.Fase.ELIGE && b.fase != Busqueda.Fase.SIGUE)) return null
    return b.hallazgos.withIndex()
        .filter { (_, h) -> h.recorte.enVisor(espejo).dentro(x, y) }
        .minByOrNull { (_, h) -> h.recorte.area }?.index
}

/** Lo que se dice arriba del visor mientras se busca. */
fun textoBusqueda(b: Busqueda): String = when (b.fase) {
    Busqueda.Fase.MIRANDO -> b.aviso ?: "Buscando la mejor foto…"
    Busqueda.Fase.ELIGE -> if (b.hallazgos.isEmpty()) "Aquí no veo una foto clara: prueba a moverte" else "Toca el encuadre que te guste"
    Busqueda.Fase.SIGUE -> b.estado?.consejo ?: "Ve hacia el encuadre"
    Busqueda.Fase.PERDIDO -> "El encuadre se ha salido de la imagen"
}

/**
 * Lo que pinta «Buscar foto» encima de la imagen: mientras mira, un barrido de luz que baja; luego, los encuadres
 * propuestos (numerados, con su nota); y con uno elegido, ese encuadre con lo de fuera en sombra, la mira del centro
 * y una línea hasta él. Al encajar, el marco se vuelve Iris y suena.
 */
@Composable
fun MarcosBusqueda(b: Busqueda, espejo: Boolean, modifier: Modifier = Modifier) {
    val menos = LocalMenosMovimiento.current
    val sentidos = LocalSentidos.current
    val vista = LocalView.current
    val barrido by animateFloatAsState(b.progreso, if (menos) tween(0) else tween(240), label = "barrido")
    // los encuadres entran de uno en uno
    val entrada = remember(b.hallazgos.size, b.fase == Busqueda.Fase.MIRANDO) { List(3) { Animatable(if (menos) 1f else 0f) } }
    LaunchedEffect(b.fase == Busqueda.Fase.ELIGE || b.fase == Busqueda.Fase.SIGUE, b.hallazgos.size) {
        if (b.fase == Busqueda.Fase.MIRANDO) return@LaunchedEffect
        entrada.forEachIndexed { i, a ->
            if (menos) a.snapTo(1f) else { kotlinx.coroutines.delay(if (i == 0) 0 else 90); a.animateTo(1f, spring(0.72f, 320f)) }
        }
    }
    // al encajar: el marco en Iris, un sonido y una vibración (una vez por vez que encaja)
    var encajaba by remember { mutableStateOf(false) }
    LaunchedEffect(b.encaja) {
        if (b.encaja && !encajaba) { sentidos.oir(Sonido.Encaja); sentidos.sentir(Haptica.Confirmar, vista) }
        encajaba = b.encaja
    }
    val colorElegido by animateColorAsState(if (b.encaja) Colores.Iris else Color.White, tween(180), label = "elegido")
    val sombra by animateFloatAsState(if (b.fase == Busqueda.Fase.SIGUE) 0.42f else if (b.fase == Busqueda.Fase.MIRANDO) 0.18f else 0.12f, tween(260), label = "sombra")

    BoxWithConstraints(modifier.fillMaxSize().semantics { contentDescription = textoBusqueda(b) }) {
        val densidad = LocalDensity.current
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            fun rect(r: Recorte) = Rect(r.x * w, r.y * h, (r.x + r.ancho) * w, (r.y + r.alto) * h)
            val radio = CornerRadius(14.dp.toPx())
            when (b.fase) {
                Busqueda.Fase.MIRANDO -> {
                    drawRect(Color.Black.copy(alpha = sombra))
                    // el barrido: una línea de luz que baja, con su estela
                    val y = barrido * h
                    val estela = h * 0.22f
                    drawRect(
                        Brush.verticalGradient(listOf(Color.Transparent, Colores.Iris.copy(alpha = 0.28f)), startY = y - estela, endY = y),
                        Offset(0f, (y - estela).coerceAtLeast(0f)), Size(w, (y - (y - estela).coerceAtLeast(0f))),
                    )
                    drawLine(Colores.Iris, Offset(0f, y), Offset(w, y), strokeWidth = 2.dp.toPx())
                    // los puntos fuertes, apenas marcados (lo que está mirando)
                    for (fx in listOf(1f / 3f, 2f / 3f)) for (fy in listOf(1f / 3f, 2f / 3f)) {
                        if (fy * h < y) drawCircle(Color.White.copy(alpha = 0.55f), 3.dp.toPx(), Offset(fx * w, fy * h))
                    }
                }
                Busqueda.Fase.ELIGE -> {
                    drawRect(Color.Black.copy(alpha = sombra))
                    b.hallazgos.forEachIndexed { i, hz ->
                        val a = entrada.getOrNull(i)?.value ?: 1f
                        val r = rect(hz.recorte.enVisor(espejo))
                        val k = 1.06f - 0.06f * a
                        val rr = Rect(r.center.x - r.width * k / 2, r.center.y - r.height * k / 2, r.center.x + r.width * k / 2, r.center.y + r.height * k / 2)
                        drawRoundRect(COLORES[i % COLORES.size].copy(alpha = a), rr.topLeft, rr.size, radio, style = Stroke(if (i == 0) 3.dp.toPx() else 2.dp.toPx()))
                    }
                }
                Busqueda.Fase.SIGUE -> {
                    val hz = b.objetivo
                    if (hz != null) {
                        val r = rect(hz.recorte.enVisor(espejo))
                        // fuera del encuadre, en sombra
                        val hueco = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(r, radio)) }
                        clipPath(hueco, ClipOp.Difference) { drawRect(Color.Black.copy(alpha = sombra)) }
                        drawRoundRect(colorElegido, r.topLeft, r.size, radio, style = Stroke(3.dp.toPx()))
                        // la mira en el centro de lo que ves y la línea hasta el centro del encuadre
                        val centro = Offset(w / 2f, h / 2f)
                        val mira = 14.dp.toPx()
                        if (!b.encaja) drawLine(
                            Color.White.copy(alpha = 0.75f), centro, r.center, strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())), cap = StrokeCap.Round,
                        )
                        drawCircle(Color.White.copy(alpha = 0.9f), mira, centro, style = Stroke(1.5.dp.toPx()))
                        drawCircle(colorElegido, 4.dp.toPx(), r.center)
                    }
                }
                Busqueda.Fase.PERDIDO -> drawRect(Color.Black.copy(alpha = 0.2f))
            }
        }
        // los números con la nota, en la esquina de cada encuadre
        if (b.fase == Busqueda.Fase.ELIGE || b.fase == Busqueda.Fase.SIGUE) {
            b.hallazgos.forEachIndexed { i, hz ->
                if (b.fase == Busqueda.Fase.SIGUE && i != b.elegido) return@forEachIndexed
                val r = hz.recorte.enVisor(espejo)
                val a = entrada.getOrNull(i)?.value ?: 1f
                val x = with(densidad) { (r.x * constraints.maxWidth).toDp() }.coerceIn(4.dp, maxWidth - 64.dp)
                // arriba en el centro va el aviso («Toca el encuadre que te guste», el consejo): la nota baja para no
                // quedar debajo (en BlueStacks tapaba el número de los encuadres que empiezan arriba del todo)
                val bajoElAviso = x + 72.dp > maxWidth / 2 - 140.dp && x + 8.dp < maxWidth / 2 + 140.dp
                val y = with(densidad) { (r.y * constraints.maxHeight).toDp() }.coerceIn(if (bajoElAviso) 56.dp else 4.dp, maxHeight - 30.dp)
                val color = if (b.fase == Busqueda.Fase.SIGUE) (if (b.encaja) Colores.Iris else Color.White) else COLORES[i % COLORES.size]
                Row(
                    Modifier.offset(x + 8.dp, y + 8.dp).clip(CircleShape).background(Colores.Velo.copy(alpha = 0.78f * a)).padding(start = 3.dp, end = 9.dp, top = 3.dp, bottom = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(20.dp).clip(CircleShape).background(color.copy(alpha = a)), contentAlignment = Alignment.Center) {
                        BasicText("${i + 1}", style = fuerte(11.sp, Colores.SobreIris.copy(alpha = a)))
                    }
                    Spacer(Modifier.width(6.dp))
                    BasicText("${hz.nota}", style = cifras(13.sp, Colores.Tinta.copy(alpha = a)))
                }
            }
        }
    }
}

/**
 * La tarjeta de abajo mientras se busca: la barra al mirar; los tres encuadres para elegir (nota y regla); con uno
 * elegido, por qué es bueno y volver a los otros; y si se pierde, buscar otra vez.
 */
@Composable
fun PanelBusqueda(
    b: Busqueda,
    alElegir: (Int?) -> Unit,
    alRepetir: () -> Unit,
    alCerrar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Colores.Velo).padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedContent(
            b.fase,
            Modifier.weight(1f),
            transitionSpec = { fadeIn(tween(200, 60)) togetherWith fadeOut(tween(120)) },
            label = "panel",
        ) { fase ->
            when (fase) {
                Busqueda.Fase.MIRANDO -> Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    BasicText("Leyendo la luz, las líneas y lo que importa", style = texto(13.sp, Colores.Tinta2), maxLines = 1)
                    Spacer(Modifier.height(8.dp))
                    val p by animateFloatAsState(b.progreso, tween(240), label = "p")
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Colores.Panel3)) {
                        Box(Modifier.fillMaxWidth(p.coerceIn(0.02f, 1f)).height(4.dp).clip(CircleShape).background(Colores.Iris))
                    }
                }
                Busqueda.Fase.ELIGE -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (b.hallazgos.isEmpty()) BasicText("Sin encuadres claros aquí", style = fuerte(14.sp), modifier = Modifier.padding(vertical = 14.dp))
                    b.hallazgos.forEachIndexed { i, hz ->
                        Column(
                            Modifier.weight(1f)
                                .pulsable(Sonido.Tic, Haptica.Tic, etiqueta = "Encuadre ${i + 1}: ${hz.regla.nombre}, nota ${hz.nota}") { alElegir(i) }
                                .clip(RoundedCornerShape(16.dp)).background(Colores.Panel2).padding(horizontal = 10.dp, vertical = 7.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(COLORES[i % COLORES.size]))
                                Spacer(Modifier.width(6.dp))
                                BasicText("${hz.nota}", style = cifras(18.sp))
                            }
                            BasicText(hz.regla.nombre, style = texto(12.sp, Colores.Tinta2), maxLines = 1)
                        }
                    }
                }
                Busqueda.Fase.SIGUE -> {
                    val hz = b.objetivo
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                            BasicText(if (hz != null) "${hz.regla.nombre} · ${hz.nota}" else "", style = fuerte(14.sp))
                            BasicText(hz?.motivo ?: "", style = texto(12.sp, Colores.Tinta2), maxLines = 1)
                        }
                        Etiqueta("Otros", fondo = Colores.Panel2, modifier = Modifier.pulsable(Sonido.Tic, Haptica.Tic, etiqueta = "Ver los otros encuadres") { alElegir(null) })
                    }
                }
                Busqueda.Fase.PERDIDO -> Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText("Se ha ido de la imagen", style = fuerte(14.sp), modifier = Modifier.weight(1f))
                    Etiqueta("Buscar otra vez", fondo = Colores.Iris, tinta = Colores.SobreIris, modifier = Modifier.pulsable(Sonido.Tic, Haptica.Tic, etiqueta = "Buscar otra vez") { alRepetir() })
                }
            }
        }
        Spacer(Modifier.width(6.dp))
        if (b.fase == Busqueda.Fase.ELIGE) {
            BotonRedondo(Iconos.girar, "Buscar otra vez", fondo = Colores.Panel2, tam = 36.dp, sonido = Sonido.Tic) { alRepetir() }
            Spacer(Modifier.width(4.dp))
        }
        BotonRedondo(Iconos.cerrar, "Dejar de buscar", fondo = Colores.Panel2, tam = 36.dp, sonido = Sonido.Cerrar) { alCerrar() }
    }
}

/** El botón para empezar: «Buscar foto», con el visor y el destello. */
@Composable
fun BotonBuscarFoto(modifier: Modifier = Modifier, corto: Boolean = false, alPulsar: () -> Unit) {
    Row(
        modifier.pulsable(Sonido.Toque, Haptica.Toque, etiqueta = "Buscar foto: propone encuadres") { alPulsar() }
            .clip(CircleShape).background(Colores.Velo)
            .padding(start = if (corto) 8.dp else 10.dp, end = if (corto) 8.dp else 13.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        com.nocheconfy.iridia.ui.tema.Icono(Iconos.buscarFoto, Colores.Iris, tam = 18.dp)
        // con poco sitio (en Pro, la imagen es pequeña), solo el icono
        if (!corto) {
            Spacer(Modifier.width(6.dp))
            BasicText("Buscar foto", style = fuerte(13.sp))
        }
    }
}
