package com.nocheconfy.iridia.ui.pantallas

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nocheconfy.iridia.logica.Toma
import com.nocheconfy.iridia.ui.Ambiente
import com.nocheconfy.iridia.ui.Ruta
import com.nocheconfy.iridia.ui.Textos
import com.nocheconfy.iridia.ui.piezas.BotonRedondo
import com.nocheconfy.iridia.ui.piezas.FotoDe
import com.nocheconfy.iridia.ui.piezas.Pildora
import com.nocheconfy.iridia.ui.piezas.PildoraOscura
import com.nocheconfy.iridia.ui.tema.Colores
import com.nocheconfy.iridia.ui.tema.Contador
import com.nocheconfy.iridia.ui.tema.Curvas
import com.nocheconfy.iridia.ui.tema.Haptica
import com.nocheconfy.iridia.ui.tema.Icono
import com.nocheconfy.iridia.ui.tema.Iconos
import com.nocheconfy.iridia.ui.tema.LocalSentidos
import com.nocheconfy.iridia.ui.tema.Muelles
import com.nocheconfy.iridia.ui.tema.Sonido
import com.nocheconfy.iridia.ui.tema.cifras
import com.nocheconfy.iridia.ui.tema.fuerte
import com.nocheconfy.iridia.ui.tema.pulsable
import com.nocheconfy.iridia.ui.tema.texto
import com.nocheconfy.iridia.ui.tema.titulo
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Repasar las fotos nuevas una a una: a la derecha (o «Me quedo») se guarda; a la izquierda (o «Fuera») va a la
 * papelera, de donde se borra sola a los 30 días. «Deshacer» la trae de vuelta volando desde donde se fue.
 */
@Composable
fun PantallaRepaso(amb: Ambiente) {
    val acc = amb.acc
    val nav = amb.nav
    val tomas by acc.tomas.collectAsState()
    val sentidos = LocalSentidos.current
    val vista = LocalView.current
    val scope = rememberCoroutineScope()
    val cola = remember {
        mutableStateListOf<String>().apply { addAll(acc.tomas.value.filter { it.estado == Toma.Estado.NUEVA }.sortedBy { it.momento }.map { it.id }) }
    }
    val total = remember { cola.size }
    val hechas = remember { mutableStateListOf<Pair<String, Toma.Estado>>() }
    var guardadas by remember { mutableIntStateOf(0) }
    var fuera by remember { mutableIntStateOf(0) }
    val dx = remember { Animatable(0f) }
    var ancho by remember { mutableStateOf(1000f) }
    var ocupado by remember { mutableStateOf(false) }

    // si una foto deja de estar «por repasar» desde fuera, sale del montón
    LaunchedEffect(tomas) { cola.removeAll { id -> tomas.none { it.id == id && it.estado == Toma.Estado.NUEVA } } }

    fun decidir(lado: Int, estado: Toma.Estado) {
        val id = cola.firstOrNull() ?: return
        if (ocupado) return
        ocupado = true
        scope.launch {
            sentidos.oir(if (estado == Toma.Estado.GUARDADA) Sonido.Guardar else Sonido.Pasar)
            sentidos.sentir(if (estado == Toma.Estado.GUARDADA) Haptica.Confirmar else Haptica.Rechazar, vista)
            dx.animateTo(lado * ancho * 1.3f, tween(240, easing = Curvas.irse))
            cola.remove(id)
            hechas.add(id to estado)
            if (estado == Toma.Estado.GUARDADA) guardadas++ else fuera++
            acc.decidir(id, estado)
            dx.snapTo(0f)
            ocupado = false
        }
    }

    fun deshacer() {
        val (id, estado) = hechas.removeLastOrNull() ?: return
        if (ocupado) return
        ocupado = true
        scope.launch {
            sentidos.oir(Sonido.Toque); sentidos.sentir(Haptica.Toque, vista)
            acc.decidir(id, Toma.Estado.NUEVA)
            if (estado == Toma.Estado.GUARDADA) guardadas-- else fuera--
            cola.add(0, id)
            dx.snapTo((if (estado == Toma.Estado.GUARDADA) 1 else -1) * ancho * 1.3f)
            dx.animateTo(0f, Muelles.espacial())
            ocupado = false
        }
    }

    Column(Modifier.fillMaxSize().padding(rellenoPagina(abajo = 16.dp))) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BotonRedondo(Iconos.atras, "Volver", sonido = Sonido.Cerrar) { nav.volver() }
            Spacer(Modifier.weight(1f))
            Rayas(total, total - cola.size)
            Spacer(Modifier.weight(1f))
            BotonRedondo(Iconos.deshacer, "Deshacer", fondo = if (hechas.isEmpty()) Colores.Panel else Colores.Panel2, tinta = if (hechas.isEmpty()) Colores.Apagado else Colores.Tinta, sonido = null) { deshacer() }
        }
        Spacer(Modifier.height(16.dp))
        BasicText(
            if (cola.isEmpty()) " " else "${total - cola.size + 1} de $total · ${cola.firstOrNull()?.let { id -> tomas.firstOrNull { it.id == id } }?.let { Textos.cuando(it, acc.hoy(), acc.zona) } ?: ""}",
            style = texto(15.sp, Colores.Gris),
        )
        Spacer(Modifier.height(12.dp))
        AnimatedContent(
            targetState = cola.isEmpty(),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = { (fadeIn(tween(300, 150)) + scaleIn(Muelles.espacial(), initialScale = 0.92f)) togetherWith fadeOut(tween(150)) },
            label = "montón",
        ) { vacia ->
            if (vacia) Final(amb, guardadas, fuera)
            else BoxWithConstraints(Modifier.fillMaxSize()) {
                val anchoPx = with(LocalDensity.current) { maxWidth.toPx() }
                LaunchedEffect(anchoPx) { ancho = anchoPx }
                val umbral = anchoPx * 0.28f
                var cruzado by remember { mutableStateOf(false) }
                cola.take(3).asReversed().forEach { id ->
                    key(id) {
                        val pos = cola.indexOf(id)
                        val t = tomas.firstOrNull { it.id == id }
                        val p by animateFloatAsState(pos.toFloat().coerceAtLeast(0f), Muelles.espacial(), label = "pos")
                        if (t != null && pos >= 0) {
                            val arriba = pos == 0
                            val salto = with(LocalDensity.current) { 14.dp.toPx() }
                            CartaFoto(
                                amb, t, if (arriba) dx.value / umbral else 0f,
                                Modifier
                                    .fillMaxSize()
                                    .padding(bottom = 28.dp)
                                    .graphicsLayer {
                                        val e = 1f - 0.05f * p
                                        scaleX = e; scaleY = e
                                        translationY = salto * p * 1.4f + if (arriba) -abs(dx.value) * 0.04f else 0f
                                        transformOrigin = TransformOrigin(0.5f, 1f)
                                        if (arriba) { translationX = dx.value; rotationZ = dx.value / anchoPx * 12f }
                                        alpha = if (p > 2.6f) 0f else 1f
                                    }
                                    .let { m ->
                                        if (!arriba) m else m
                                            .semantics {
                                                customActions = listOf(
                                                    CustomAccessibilityAction("Me quedo") { decidir(1, Toma.Estado.GUARDADA); true },
                                                    CustomAccessibilityAction("A la papelera") { decidir(-1, Toma.Estado.DESCARTADA); true },
                                                )
                                            }
                                            .draggable(
                                                rememberDraggableState { d ->
                                                    if (ocupado) return@rememberDraggableState
                                                    scope.launch { dx.snapTo(dx.value + d) }
                                                    val ahora = abs(dx.value + d) > umbral
                                                    if (ahora != cruzado) {
                                                        cruzado = ahora
                                                        sentidos.oir(Sonido.Tic)
                                                        sentidos.sentir(if (ahora) Haptica.Umbral else Haptica.Tic, vista)
                                                    }
                                                },
                                                Orientation.Horizontal,
                                                onDragStarted = { cruzado = false },
                                                onDragStopped = { v ->
                                                    when {
                                                        dx.value > umbral || v > 2200f -> decidir(1, Toma.Estado.GUARDADA)
                                                        dx.value < -umbral || v < -2200f -> decidir(-1, Toma.Estado.DESCARTADA)
                                                        else -> dx.animateTo(0f, Muelles.espacialRapido())
                                                    }
                                                },
                                            )
                                    },
                            )
                        }
                    }
                }
            }
        }
        if (cola.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PildoraOscura("Fuera", Modifier.weight(1f), icono = Iconos.papelera, sonido = null, haptica = null) { decidir(-1, Toma.Estado.DESCARTADA) }
                Pildora("Me quedo", Modifier.weight(1.3f), icono = Iconos.hecho, alto = 52.dp, sonido = null, haptica = null) { decidir(1, Toma.Estado.GUARDADA) }
            }
            Spacer(Modifier.height(8.dp))
            BasicText(
                if (cola.size == 1) "Quedarme con esta" else "Quedarme con las ${cola.size}",
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .pulsable(Sonido.Guardar, Haptica.Confirmar, etiqueta = "Quedarme con todas las que quedan") {
                        val resto = cola.toList()
                        resto.forEach { id -> acc.decidir(id, Toma.Estado.GUARDADA); hechas.add(id to Toma.Estado.GUARDADA) }
                        guardadas += resto.size
                        cola.clear()
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                style = fuerte(14.sp, Colores.Gris),
            )
        }
    }
}

@Composable
private fun CartaFoto(amb: Ambiente, t: Toma, arrastre: Float, modifier: Modifier) {
    val forma = RoundedCornerShape(30.dp)
    Box(modifier.clip(forma).background(Colores.Panel)) {
        FotoDe(amb.acc, t, Modifier.fillMaxSize(), lado = 960)
        if (arrastre > 0.05f) Sellito("ME QUEDO", Colores.Iris, Colores.SobreIris, arrastre, Modifier.align(Alignment.TopStart).padding(22.dp, 40.dp), -10f)
        if (arrastre < -0.05f) Sellito("FUERA", Colores.Panel3, Colores.Tinta, -arrastre, Modifier.align(Alignment.TopEnd).padding(22.dp, 40.dp), 10f)
        if (t.favorita) Box(Modifier.align(Alignment.BottomStart).padding(16.dp).size(36.dp).clip(CircleShape).background(Colores.Velo), contentAlignment = Alignment.Center) {
            Icono(Iconos.estrella, Colores.Iris, tam = 18.dp)
        }
    }
}

@Composable
private fun Sellito(t: String, fondo: Color, tinta: Color, cuanto: Float, modifier: Modifier, giro: Float) {
    val c = cuanto.coerceIn(0f, 1f)
    BasicText(
        t,
        modifier
            .graphicsLayer { alpha = c; rotationZ = giro; scaleX = 0.8f + 0.2f * c; scaleY = 0.8f + 0.2f * c }
            .clip(RoundedCornerShape(12.dp))
            .background(fondo)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        style = titulo(24.sp, tinta),
    )
}

/** Las rayitas de arriba: una por foto; se llenan de Iris según las repasas. */
@Composable
private fun Rayas(total: Int, hechas: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(total.coerceAtMost(14)) { i ->
            val lleno by animateFloatAsState(if (i < hechas) 1f else 0f, Muelles.espacial(), label = "raya")
            Box(Modifier.width(if (total > 10) 10.dp else 16.dp).height(5.dp).clip(CircleShape).background(Colores.Panel3)) {
                Box(Modifier.fillMaxWidth(lleno).height(5.dp).clip(CircleShape).background(Colores.Iris))
            }
        }
    }
}

@Composable
private fun Final(amb: Ambiente, guardadas: Int, fuera: Int) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(108.dp).clip(CircleShape).background(Colores.Iris), contentAlignment = Alignment.Center) {
            Icono(Iconos.hecho, Colores.SobreIris, tam = 48.dp)
        }
        Spacer(Modifier.height(24.dp))
        BasicText(if (guardadas + fuera == 0) "Nada por repasar" else "Repaso hecho", style = titulo(36.sp))
        Spacer(Modifier.height(18.dp))
        if (guardadas + fuera > 0) Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Contador(guardadas, cifras(34.sp, Colores.Iris))
                BasicText("te quedas", style = texto(13.sp, Colores.Gris))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Contador(fuera, cifras(34.sp))
                BasicText("a la papelera", style = texto(13.sp, Colores.Gris))
            }
        }
        Spacer(Modifier.height(28.dp))
        Pildora("Volver al carrete", icono = Iconos.galeria) { amb.nav.volver() }
        Spacer(Modifier.height(10.dp))
        val mejor = amb.acc.tomas.value.firstOrNull { it.favorita && it.estado == Toma.Estado.GUARDADA } ?: amb.acc.tomas.value.firstOrNull { it.estado == Toma.Estado.GUARDADA }
        if (mejor != null) PildoraOscura("Revelar la mejor", icono = Iconos.pelicula) { amb.nav.cambiarA(Ruta.Revelado(mejor.id)) }
    }
}
