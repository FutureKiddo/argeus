package com.nocheconfy.argeus.ui.aparatos

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nocheconfy.argeus.logica.Ayudas
import com.nocheconfy.argeus.logica.EfectoCamara
import com.nocheconfy.argeus.logica.Maquetador
import com.nocheconfy.argeus.logica.Marco
import com.nocheconfy.argeus.logica.OpcionesCamara
import com.nocheconfy.argeus.logica.Pelicula
import com.nocheconfy.argeus.logica.PlanDisparo
import com.nocheconfy.argeus.logica.VistaPrevia
import com.nocheconfy.argeus.ui.Ambiente
import com.nocheconfy.argeus.ui.Flash
import com.nocheconfy.argeus.ui.HojaAbierta
import com.nocheconfy.argeus.ui.LocalImagenCamara
import com.nocheconfy.argeus.ui.LocalVivo
import com.nocheconfy.argeus.ui.Ruta
import com.nocheconfy.argeus.ui.Vivo
import com.nocheconfy.argeus.ui.piezas.CuadroEnfoque
import com.nocheconfy.argeus.ui.tema.Haptica
import com.nocheconfy.argeus.ui.tema.Icono
import com.nocheconfy.argeus.ui.tema.Iconos
import com.nocheconfy.argeus.ui.tema.LocalMenosMovimiento
import com.nocheconfy.argeus.ui.tema.LocalSentidos
import com.nocheconfy.argeus.ui.tema.Muelles
import com.nocheconfy.argeus.ui.tema.Sonido
import com.nocheconfy.argeus.ui.tema.pulsable
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import kotlin.math.abs

/** Lo que enseña la tira de abajo de la pantalla del móvil (y el panel de la compacta): cámaras o efectos. */
private enum class Tira { CAMARA, EFECTO }

/** El plan de disparo siguiente al pulsar la tecla del temporizador: al momento, 3 s, 10 s. */
internal fun siguienteTemporizador(p: PlanDisparo): PlanDisparo = when {
    p == PlanDisparo.Ya -> PlanDisparo.CuentaAtras(3)
    p is PlanDisparo.CuentaAtras && p.segundos < 10 -> PlanDisparo.CuentaAtras(10)
    else -> PlanDisparo.Ya
}

/** El nombre corto de una cámara para las tiras (la primera palabra de cómo la llamas). */
internal fun nombreCorto(nombre: String): String = nombre.substringBefore(' ').let { if (it.length <= 12) it else it.take(11) + "." }

/**
 * Una cámara de antes en pantalla completa: el aparato entero (su cuerpo, sus teclas y su pantalla), no un filtro
 * sobre el visor de siempre. La imagen de la cámara va dentro de la pantalla del aparato; las teclas hacen lo de la
 * cámara de verdad (disparar, el flash, el temporizador, girar, la galería) y la fila de cámaras sigue tu vitrina.
 * [alPeliculas] vuelve al visor de siempre, con las películas.
 */
@Composable
fun PantallaAparato(amb: Ambiente, activa: Boolean, destello: Float, alPeliculas: () -> Unit, alElegir: (Pelicula) -> Unit) {
    val e by amb.acc.estado.collectAsState()
    val ap = remember(e.pelicula.id) { aparatoDe(e.pelicula) }
    BackHandler(enabled = activa && amb.nav.hoja == null) { alPeliculas() }
    when (ap.forma) {
        Aparato.Forma.DESLIZANTE, Aparato.Forma.BARRA -> Movil(amb, ap, destello, alPeliculas, alElegir)
        Aparato.Forma.COMPACTA -> Compacta(amb, ap, destello, alPeliculas, alElegir)
    }
}

// ============================================================================================= lo que hacen las teclas

/** Las acciones de las teclas, iguales en todos los aparatos. */
private class Teclas(private val amb: Ambiente, private val alElegir: (Pelicula) -> Unit) {
    val acc get() = amb.acc

    fun disparar() { if (!acc.estado.value.disparando) acc.disparar() }
    fun flash() { val f = acc.flash.value; acc.ponerFlash(Flash.entries[(f.ordinal + 1) % Flash.entries.size]) }
    fun temporizador() { acc.plan(siguienteTemporizador(acc.estado.value.plan)) }
    fun girar() = acc.girar()
    fun galeria() = amb.nav.ir(Ruta.Carrete)
    fun vitrina() = amb.nav.ir(Ruta.Vitrina)
    fun ajustes(p: Pelicula) { amb.nav.hoja = HojaAbierta.Camara(p.id) }
    fun vecina(paso: Int) { acc.vitrina.value.vecina(acc.estado.value.pelicula.id, paso)?.let(alElegir) }
    fun zoom(por: Float) {
        val r = acc.capacidades.value.zoom
        acc.ponerZoom((acc.zoom.value * por).coerceIn(r.start, r.endInclusive))
    }
}

// ============================================================================================= el visor dentro del aparato

/**
 * La imagen de la cámara dentro de la pantalla del aparato, con sus gestos de siempre: tocar enfoca, dos toques giran,
 * mantener fija el enfoque y la exposición, pellizcar acerca y deslizar pasa a la cámara de al lado de tu vitrina.
 * Encima, la fecha (si la foto la va a llevar), el recuadro del enfoque, la cuenta atrás y el destello.
 */
@Composable
private fun VisorAparato(amb: Ambiente, teclas: Teclas, destello: Float, modifier: Modifier = Modifier, encima: @Composable BoxScope.() -> Unit = {}) {
    val acc = amb.acc
    val e by acc.estado.collectAsState()
    val mandos by acc.mandos.collectAsState()
    val opciones by acc.opciones.collectAsState()
    val efecto by acc.efecto.collectAsState()
    val enfoque by acc.enfoque.collectAsState()
    val frontal by acc.frontal.collectAsState()
    val sentidos = LocalSentidos.current
    val vista = LocalView.current
    val menos = LocalMenosMovimiento.current
    val densidad = LocalDensity.current
    val imagenCamara = LocalImagenCamara.current
    val p = e.pelicula
    val op = opciones[p.id] ?: OpcionesCamara()
    val matriz = remember(p.id, mandos.blanco) { VistaPrevia.matriz(p, 1f, mandos.ajustesBlanco) }
    val vivo = remember(p.id, mandos.ajustesBlanco, op, efecto) { Vivo(p, mandos.ajustesBlanco, efecto.efectosVivo(p, op), Ayudas()) }
    val giro = remember { Animatable(0f) }
    LaunchedEffect(frontal) { if (!menos) { giro.snapTo(90f); giro.animateTo(0f, Muelles.espacial()) } }
    var acumulado by remember { mutableFloatStateOf(0f) }
    val gesto = remember { BooleanArray(2) } // [0] ya cambió de cámara, [1] es un pellizco
    val umbral = with(densidad) { 72.dp.toPx() }
    Box(
        modifier
            .clip(RoundedCornerShape(2.dp))
            .background(Color.Black)
            .semantics { contentDescription = "Lo que ve la cámara" }
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false); acumulado = 0f; gesto[0] = false; gesto[1] = false } }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { o -> acc.enfocar(o.x / size.width, o.y / size.height) },
                    onDoubleTap = { sentidos.oir(Sonido.Toque); acc.girar() },
                    onLongPress = { o -> acc.fijar(o.x / size.width, o.y / size.height) },
                )
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, z, _ ->
                    if (z != 1f) { gesto[1] = true; acc.ponerZoom(acc.zoom.value * z) }
                    else if (!gesto[0] && !gesto[1]) {
                        acumulado += pan.x
                        if (abs(acumulado) > umbral) {
                            gesto[0] = true
                            val paso = if (acumulado < 0) 1 else -1
                            acumulado = 0f
                            val antes = acc.estado.value.pelicula.id
                            teclas.vecina(paso)
                            if (acc.estado.value.pelicula.id != antes) sentidos.sentir(Haptica.Tic, vista)
                        }
                    }
                }
            },
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { rotationY = giro.value; cameraDistance = 12f * density }) {
            CompositionLocalProvider(LocalVivo provides vivo) { imagenCamara(Modifier.fillMaxSize(), matriz) }
        }
        CuadroEnfoque(enfoque)
        // la fecha, tal como saldrá en la foto
        val marco = remember(p.id, op, efecto) { efecto.marco(p, op, LocalDateTime.now()) }
        val ahora = remember(e.fotosSesion) { LocalDateTime.now() }
        when (marco) {
            Marco.Fecha -> TextoPixel(
                Maquetador.fechaCamara(ahora), Modifier.align(Alignment.BottomEnd).padding(12.dp),
                punto = 2.5.dp, color = Color(0xFFFF9226), sombra = Color(0x66000000),
            )
            Marco.Cinta -> {
                TextoPixel("PLAY", Modifier.align(Alignment.TopStart).padding(12.dp), punto = 2.dp, sombra = Color(0x99000000))
                TextoPixel("SP", Modifier.align(Alignment.TopEnd).padding(12.dp), punto = 2.dp, sombra = Color(0x99000000))
                TextoPixel(Maquetador.fechaVideo(ahora), Modifier.align(Alignment.BottomEnd).padding(12.dp), punto = 2.dp, sombra = Color(0x99000000))
            }
            else -> {}
        }
        encima()
        NombreAlCambiar(amb)
        e.cuenta?.let { c ->
            TextoPixel("$c", Modifier.align(Alignment.Center), punto = 14.dp, color = Color.White, sombra = Color(0x88000000))
        }
        if (destello > 0f) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = destello)))
    }
}

/** El nombre de la cámara (como la llamas tú) en grande un momento al cambiarla. */
@Composable
private fun BoxScope.NombreAlCambiar(amb: Ambiente) {
    val e by amb.acc.estado.collectAsState()
    val vitrina by amb.acc.vitrina.collectAsState()
    var visible by remember { mutableStateOf(false) }
    var primera by remember { mutableStateOf(true) }
    LaunchedEffect(e.pelicula.id) {
        if (primera) { primera = false; return@LaunchedEffect }
        visible = true; delay(900); visible = false
    }
    AnimatedVisibility(visible, Modifier.align(Alignment.Center), enter = fadeIn(tween(120)), exit = fadeOut(tween(260))) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val n = vitrina.nombre(e.pelicula)
            TextoPixel(n, punto = LetraPixel.puntoPara(n, 260.dp, 4.dp, minimo = 2.dp), sombra = Color(0x99000000))
            e.pelicula.ficha?.let {
                Spacer(Modifier.height(8.dp))
                TextoPixel(it, punto = 2.dp, color = Color(0xFFFFD27A), sombra = Color(0x99000000))
            }
        }
    }
}

// ============================================================================================= el móvil

/** El móvil: deslizante (con la parte de abajo que asoma) o de barra. La pantalla lleva la barra azul y la tira. */
@Composable
private fun Movil(amb: Ambiente, ap: Aparato, destello: Float, alPeliculas: () -> Unit, alElegir: (Pelicula) -> Unit) {
    val acc = amb.acc
    val teclas = remember(amb) { Teclas(amb, alElegir) }
    val e by acc.estado.collectAsState()
    val flash by acc.flash.collectAsState()
    var tira by rememberSaveable { mutableStateOf(Tira.CAMARA) }
    val deslizante = ap.forma == Aparato.Forma.DESLIZANTE
    val tinta = if (ap.oscuro) Color(0xFFE9E6F2) else Color(0xFF4A4E57)
    val formaTapa = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp, bottomStart = 26.dp, bottomEnd = 26.dp)
    val bajo = 84.dp
    Box(Modifier.fillMaxSize().background(Color(0xFF070708)).statusBarsPadding().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp)) {
        if (deslizante) {
            // la parte de las teclas, detrás: asoma por debajo de la tapa
            val formaBajo = RoundedCornerShape(bottomStart = 26.dp, bottomEnd = 26.dp, topStart = 8.dp, topEnd = 8.dp)
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth(0.95f).height(bajo + 30.dp).sombraDe(formaBajo, 4.dp).metal(ap.cuerpo.oscurecer(0.08f), formaBajo, ap.cepillado)) {
                Row(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(bajo).padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TeclaTexto("Cámaras", Modifier.weight(1f).fillMaxHeight(), ap) { tira = Tira.CAMARA }
                    TeclaTexto("Vitrina", Modifier.weight(1f).fillMaxHeight(), ap) { teclas.vitrina() }
                    TeclaTexto("Galería", Modifier.weight(1f).fillMaxHeight(), ap) { teclas.galeria() }
                }
            }
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(bottom = if (deslizante) bajo else 0.dp)
                .sombraDe(formaTapa, 6.dp)
                .metal(ap.cuerpo, formaTapa, ap.cepillado)
                .padding(horizontal = 16.dp),
        ) {
            // arriba: volver a las películas, el nombre grabado, el auricular y el objetivo de delante (gira la cámara)
            Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                BotonRedondoMetal("Volver a las películas", lado = 44.dp, color = ap.cuerpo.oscurecer(0.25f), alPulsar = alPeliculas) {
                    Icono(Iconos.pelicula, Color(0xFF2A2C31), tam = 20.dp)
                }
                Spacer(Modifier.width(12.dp))
                TextoPixel(ap.rotulo, punto = 1.6.dp, color = tinta.copy(alpha = 0.85f), sombra = Color.White.copy(alpha = if (ap.oscuro) 0f else 0.5f))
                Spacer(Modifier.weight(1f))
                // el auricular
                Box(Modifier.width(54.dp).height(8.dp).clip(CircleShape).background(Color(0xFF1C1D21)).border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape))
                Spacer(Modifier.width(16.dp))
                Box(
                    Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF101114)).border(2.dp, ap.cuerpo.oscurecer(0.3f), RoundedCornerShape(12.dp))
                        .pulsable(Sonido.Toque, Haptica.Toque, etiqueta = "Girar la cámara") { teclas.girar() },
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.size(16.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFF26324A))) }
            }
            // la pantalla con su marco negro
            Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(12.dp)).background(Metales.Cristal).padding(7.dp)) {
                Column(Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)).background(Color.Black)) {
                    BarraEstado(amb, flash, e.plan)
                    VisorAparato(amb, teclas, destello, Modifier.fillMaxWidth().weight(1f))
                    TiraPantalla(amb, tira, alCambiarTira = { tira = it }, teclas = teclas, alElegir = alElegir)
                }
            }
            Spacer(Modifier.height(12.dp))
            // las teclas: a la izquierda el temporizador y el flash, la cruceta en medio, a la derecha el efecto y girar
            Row(Modifier.fillMaxWidth().height(132.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TeclaIcono(
                        "Temporizador", ap, estado = when (val pl = e.plan) { is PlanDisparo.CuentaAtras -> "${pl.segundos} s"; else -> "Apagado" },
                        alPulsar = teclas::temporizador,
                    ) {
                        Icono(Iconos.reloj, Color(0xFF2A2C31), tam = 20.dp)
                        Spacer(Modifier.width(6.dp))
                        TextoPixel(when (val pl = e.plan) { is PlanDisparo.CuentaAtras -> "${pl.segundos}s"; else -> "OFF" }, punto = 1.5.dp, color = Color(0xFF2A2C31))
                    }
                    TeclaIcono("Flash", ap, estado = flash.nombre, alPulsar = teclas::flash) {
                        Icono(when (flash) { Flash.NO -> Iconos.rayoNo; Flash.AUTO -> Iconos.rayoAuto; Flash.SI -> Iconos.rayo }, if (flash == Flash.SI) Color(0xFFB8860B) else Color(0xFF2A2C31), tam = 20.dp)
                    }
                }
                Spacer(Modifier.width(10.dp))
                Cruceta(
                    lado = 124.dp, aro = ap.cuerpo.aclarar(0.1f), centro = ap.acento,
                    alIzquierda = { teclas.vecina(-1) }, alDerecha = { teclas.vecina(1) },
                    alArriba = { teclas.zoom(1.25f) }, alAbajo = { teclas.zoom(0.8f) },
                    alDisparar = teclas::disparar,
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TeclaIcono("Efectos", ap, estado = if (tira == Tira.EFECTO) "Abiertos" else null, alPulsar = { tira = if (tira == Tira.EFECTO) Tira.CAMARA else Tira.EFECTO }) {
                        Icono(Iconos.chispa, if (tira == Tira.EFECTO) Color(0xFF2E8B57) else Color(0xFF2A2C31), tam = 20.dp)
                    }
                    TeclaIcono("Girar la cámara", ap, alPulsar = teclas::girar) {
                        Icono(Iconos.girar, Color(0xFF2A2C31), tam = 20.dp)
                    }
                }
            }
            if (!deslizante) {
                // el de barra lleva las tres teclas en el mismo cuerpo
                Row(Modifier.fillMaxWidth().height(58.dp).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TeclaTexto("Cámaras", Modifier.weight(1f).fillMaxHeight(), ap) { tira = Tira.CAMARA }
                    TeclaTexto("Vitrina", Modifier.weight(1f).fillMaxHeight(), ap) { teclas.vitrina() }
                    TeclaTexto("Galería", Modifier.weight(1f).fillMaxHeight(), ap) { teclas.galeria() }
                }
            }
            Spacer(Modifier.height(if (deslizante) 16.dp else 12.dp))
        }
    }
}

/** Una tecla con un dibujo (y quizá un texto) dentro, de las de los lados de la cruceta. */
@Composable
private fun TeclaIcono(etiqueta: String, ap: Aparato, estado: String? = null, alPulsar: () -> Unit, contenido: @Composable () -> Unit) {
    Tecla(
        etiqueta, Modifier.fillMaxWidth().height(52.dp), color = ap.teclas, forma = RoundedCornerShape(14.dp),
        cepillado = ap.cepillado * 0.6f, estado = estado, alPulsar = alPulsar,
    ) { Row(verticalAlignment = Alignment.CenterVertically) { contenido() } }
}

/** Una tecla con su nombre en letra de píxeles (las de la parte que asoma: «Cámaras», «Vitrina», «Galería»). */
@Composable
private fun TeclaTexto(texto: String, modifier: Modifier, ap: Aparato, alPulsar: () -> Unit) {
    Tecla(texto, modifier, color = ap.cuerpo.aclarar(0.12f), forma = RoundedCornerShape(12.dp), cepillado = ap.cepillado * 0.5f, alPulsar = alPulsar) {
        TextoPixel(texto, punto = 1.6.dp, color = Color(0xFF2A2C31))
    }
}

/** La barra azul de arriba de la pantalla: la pila, la cobertura, el temporizador, el efecto y el flash. */
@Composable
private fun BarraEstado(amb: Ambiente, flash: Flash, plan: PlanDisparo) {
    val efecto by amb.acc.efecto.collectAsState()
    Row(
        Modifier.fillMaxWidth().height(30.dp).background(Metales.BarraAzul).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Pila(0.75f, punto = 1.6.dp)
        Spacer(Modifier.width(10.dp))
        Cobertura(punto = 1.6.dp)
        Spacer(Modifier.weight(1f))
        if (efecto != EfectoCamara.NINGUNO) {
            TextoPixel(efecto.nombre.uppercase(), punto = 1.5.dp, sombra = Color(0x66000000))
            Spacer(Modifier.width(10.dp))
        }
        if (plan is PlanDisparo.CuentaAtras) {
            TextoPixel("${plan.segundos}s", punto = 1.5.dp, sombra = Color(0x66000000))
            Spacer(Modifier.width(10.dp))
        }
        Icono(when (flash) { Flash.NO -> Iconos.rayoNo; Flash.AUTO -> Iconos.rayoAuto; Flash.SI -> Iconos.rayo }, Color.White, tam = 18.dp, descripcion = flash.nombre)
    }
}

/**
 * La tira de abajo de la pantalla del móvil: a la izquierda la casilla que cambia entre «Cámara» y «Efecto»; a la
 * derecha las cámaras de tu vitrina (con su foto) o los efectos. La elegida va resaltada; tocar la elegida abre sus ajustes.
 */
@Composable
private fun TiraPantalla(amb: Ambiente, tira: Tira, alCambiarTira: (Tira) -> Unit, teclas: Teclas, alElegir: (Pelicula) -> Unit) {
    val acc = amb.acc
    val e by acc.estado.collectAsState()
    val vitrina by acc.vitrina.collectAsState()
    val efecto by acc.efecto.collectAsState()
    Row(Modifier.fillMaxWidth().height(70.dp).background(Metales.BarraAzulOscura), verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier.width(76.dp).fillMaxHeight()
                .pulsable(Sonido.Look, Haptica.Tic, etiqueta = if (tira == Tira.CAMARA) "Ver los efectos" else "Ver las cámaras") {
                    alCambiarTira(if (tira == Tira.CAMARA) Tira.EFECTO else Tira.CAMARA)
                },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            Icono(if (tira == Tira.CAMARA) Iconos.galeria else Iconos.chispa, Color.White, tam = 22.dp)
            Spacer(Modifier.height(6.dp))
            TextoPixel(if (tira == Tira.CAMARA) "Cámara" else "Efecto", punto = 1.5.dp, sombra = Color(0x66000000))
        }
        // la raya que separa la casilla
        Box(Modifier.width(1.dp).fillMaxHeight().padding(vertical = 10.dp).background(Color.White.copy(alpha = 0.35f)))
        val estado = rememberLazyListState()
        if (tira == Tira.CAMARA) {
            val lista = vitrina.aLaVista()
            LaunchedEffect(e.pelicula.id, lista.size) {
                val i = lista.indexOfFirst { it.id == e.pelicula.id }
                if (i >= 0) estado.animateScrollToItem((i - 1).coerceAtLeast(0))
            }
            LazyRow(Modifier.fillMaxSize(), estado, PaddingValues(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                items(lista, key = { it.id }) { p ->
                    val sel = p.id == e.pelicula.id
                    val nombre = vitrina.nombre(p)
                    CasillaTira(
                        sel, if (sel) "Ajustes de $nombre" else "Usar $nombre",
                        alPulsarLargo = { teclas.ajustes(p) },
                        alPulsar = { if (sel) teclas.ajustes(p) else alElegir(p) },
                    ) {
                        RetratoCamara(p, Modifier.size(46.dp, 34.dp))
                        Spacer(Modifier.height(3.dp))
                        val corto = nombreCorto(nombre)
                        TextoPixel(corto, punto = LetraPixel.puntoPara(corto, 60.dp, 1.3.dp), sombra = Color(0x66000000), ajustado = false)
                    }
                }
            }
        } else {
            LazyRow(Modifier.fillMaxSize(), estado, PaddingValues(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                items(EfectoCamara.entries, key = { it.name }) { ef ->
                    val sel = ef == efecto
                    CasillaTira(sel, "Efecto: ${ef.nombre}", alPulsar = { acc.ponerEfecto(ef) }) {
                        Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) { DibujoEfecto(ef, Color.White, 26.dp) }
                        Spacer(Modifier.height(3.dp))
                        TextoPixel(ef.nombre, punto = 1.3.dp, sombra = Color(0x66000000), ajustado = false)
                    }
                }
            }
        }
    }
}

/** Una casilla de la tira azul; la elegida, con su fondo claro brillante. */
@Composable
private fun CasillaTira(sel: Boolean, etiqueta: String, alPulsarLargo: (() -> Unit)? = null, alPulsar: () -> Unit, contenido: @Composable () -> Unit) {
    Column(
        Modifier
            .width(66.dp).fillMaxHeight().padding(vertical = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (sel) Color.White.copy(alpha = 0.32f) else Color.Transparent)
            .border(if (sel) 1.dp else 0.dp, Color.White.copy(alpha = if (sel) 0.7f else 0f), RoundedCornerShape(8.dp))
            .pulsable(Sonido.Look, Haptica.Tic, etiqueta = etiqueta, alPulsarLargo = alPulsarLargo, alPulsar = alPulsar)
            .semantics { if (sel) stateDescription = "Elegida" },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) { contenido() }
}

/** El dibujito de cada efecto (vector, como los demás iconos de Argeus). */
@Composable
internal fun DibujoEfecto(ef: EfectoCamara, color: Color, tam: Dp) {
    when (ef) {
        EfectoCamara.NINGUNO -> Canvas(Modifier.size(tam)) {
            val r = size.minDimension / 2f * 0.8f
            val c = Offset(size.width / 2f, size.height / 2f)
            drawCircle(color, r, c, style = Stroke(size.minDimension * 0.08f))
            drawLine(color, c + Offset(-r * 0.7f, r * 0.7f), c + Offset(r * 0.7f, -r * 0.7f), size.minDimension * 0.08f)
        }
        EfectoCamara.FECHA -> TextoPixel("30", punto = tam / 9f, color = Color(0xFFFF9226))
        EfectoCamara.MARCO -> Icono(Iconos.marco, color, tam = tam)
        EfectoCamara.LUZ -> Icono(Iconos.luz, color, tam = tam)
        EfectoCamara.SUENO -> Icono(Iconos.chispa, color, tam = tam)
        EfectoCamara.POLVO -> Icono(Iconos.grano, color, tam = tam)
    }
}

// ============================================================================================= la compacta

/**
 * La espalda de una cámara compacta: arriba su nombre grabado y el disparador; en medio la pantalla con su marco
 * negro, los símbolos de arriba y la fila de mandos de abajo (flash, temporizador, girar, MENÚ, DISP.); y debajo el
 * panel con la fila «Cámara» (las fotos de tu vitrina) y la fila «Efecto».
 */
@Composable
private fun Compacta(amb: Ambiente, ap: Aparato, destello: Float, alPeliculas: () -> Unit, alElegir: (Pelicula) -> Unit) {
    val acc = amb.acc
    val teclas = remember(amb) { Teclas(amb, alElegir) }
    val e by acc.estado.collectAsState()
    val flash by acc.flash.collectAsState()
    var info by rememberSaveable { mutableStateOf(true) }
    val tinta = if (ap.oscuro) Color(0xFFE6E6EA) else Color(0xFF2E3036)
    Column(
        Modifier.fillMaxSize().metal(ap.cuerpo.oscurecer(0.12f), androidx.compose.ui.graphics.RectangleShape, ap.cepillado * 0.7f, brillo = 0.6f)
            .statusBarsPadding().navigationBarsPadding(),
    ) {
        // arriba: volver a las películas, el nombre grabado y el disparador
        Row(Modifier.fillMaxWidth().height(70.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            BotonRedondoMetal("Volver a las películas", lado = 44.dp, color = ap.cuerpo.oscurecer(0.3f), alPulsar = alPeliculas) {
                Icono(Iconos.pelicula, if (ap.oscuro) Color(0xFFE6E6EA) else Color(0xFF26282D), tam = 20.dp)
            }
            Spacer(Modifier.width(14.dp))
            TextoPixel(ap.rotulo, punto = 1.6.dp, color = tinta.copy(alpha = 0.8f))
            Spacer(Modifier.weight(1f))
            Tecla("Hacer la foto", Modifier.size(width = 74.dp, height = 46.dp), color = Metales.Plata, forma = RoundedCornerShape(23.dp), cepillado = 0.3f, sonido = null, alPulsar = teclas::disparar) {
                Box(Modifier.size(30.dp, 18.dp).clip(RoundedCornerShape(9.dp)).background(ap.acento.copy(alpha = 0.9f)))
            }
        }
        // la pantalla con su marco negro
        Box(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 18.dp).sombraDe(RoundedCornerShape(16.dp), 3.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF050506)).padding(10.dp)) {
            Column(Modifier.fillMaxSize()) {
                VisorAparato(amb, teclas, destello, Modifier.fillMaxWidth().weight(1f)) {
                    if (info) SimbolosLcd(amb, flash, e.plan)
                }
                Row(Modifier.fillMaxWidth().height(54.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    MandoLcd("Flash", flash.nombre, teclas::flash) {
                        Icono(when (flash) { Flash.NO -> Iconos.rayoNo; Flash.AUTO -> Iconos.rayoAuto; Flash.SI -> Iconos.rayo }, Color.White, tam = 24.dp)
                    }
                    MandoLcd("Temporizador", when (val pl = e.plan) { is PlanDisparo.CuentaAtras -> "${pl.segundos} s"; else -> "Apagado" }, teclas::temporizador) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icono(Iconos.reloj, Color.White, tam = 22.dp)
                            TextoPixel(when (val pl = e.plan) { is PlanDisparo.CuentaAtras -> "${pl.segundos}"; else -> "OFF" }, punto = 1.4.dp)
                        }
                    }
                    MandoLcd("Girar la cámara", null, teclas::girar) { Icono(Iconos.girar, Color.White, tam = 24.dp) }
                    MandoLcd("Ajustes de ${acc.vitrina.value.nombre(e.pelicula)}", null, { teclas.ajustes(e.pelicula) }) { CajaPixel("MENU") }
                    MandoLcd("Ver la información", if (info) "Encendida" else "Apagada", { info = !info }) { CajaPixel("DISP.") }
                }
            }
        }
        PanelCamaras(amb, ap, teclas, alElegir)
    }
}

/** Los símbolos de arriba de la pantalla de la compacta: la proporción, el efecto y el flash. */
@Composable
private fun BoxScope.SimbolosLcd(amb: Ambiente, flash: Flash, plan: PlanDisparo) {
    val e by amb.acc.estado.collectAsState()
    val efecto by amb.acc.efecto.collectAsState()
    Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icono(when (flash) { Flash.NO -> Iconos.rayoNo; Flash.AUTO -> Iconos.rayoAuto; Flash.SI -> Iconos.rayo }, Color.White, tam = 20.dp)
        Spacer(Modifier.weight(1f))
        CajaPixel(e.proporcion.nombre)
        Spacer(Modifier.weight(1f))
        if (plan is PlanDisparo.CuentaAtras) { TextoPixel("${plan.segundos}s", punto = 1.6.dp, sombra = Color(0x88000000)); Spacer(Modifier.width(8.dp)) }
        if (efecto != EfectoCamara.NINGUNO) DibujoEfecto(efecto, Color(0xFFFFD27A), 20.dp)
    }
}

/** Un texto de pantalla dentro de su cajita (MENU, DISP., 3:4). */
@Composable
private fun CajaPixel(texto: String) {
    Box(Modifier.border(1.5.dp, Color.White, RoundedCornerShape(3.dp)).padding(horizontal = 4.dp, vertical = 3.dp)) {
        TextoPixel(texto, punto = 1.6.dp)
    }
}

/** Un mando de la fila de abajo de la pantalla de la compacta. */
@Composable
private fun MandoLcd(etiqueta: String, estado: String?, alPulsar: () -> Unit, contenido: @Composable () -> Unit) {
    Box(
        Modifier.size(54.dp, 46.dp)
            .pulsable(Sonido.Tic, Haptica.Tic, etiqueta = etiqueta) { alPulsar() }
            .then(if (estado != null) Modifier.semantics { stateDescription = estado } else Modifier),
        contentAlignment = Alignment.Center,
    ) { contenido() }
}

/**
 * El panel de debajo de la compacta: «Cámara» con las fotos de las cámaras de tu vitrina (la elegida, con el nombre en
 * naranja; tocarla otra vez abre sus ajustes), la llave de sus ajustes y la vitrina; y «Efecto», la fila de efectos.
 */
@Composable
private fun PanelCamaras(amb: Ambiente, ap: Aparato, teclas: Teclas, alElegir: (Pelicula) -> Unit) {
    val acc = amb.acc
    val e by acc.estado.collectAsState()
    val vitrina by acc.vitrina.collectAsState()
    val efecto by acc.efecto.collectAsState()
    val naranja = Color(0xFFFFA43A)
    Column(
        Modifier.fillMaxWidth().padding(top = 12.dp)
            .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
            .background(Color(0xFF242428))
            .padding(top = 8.dp, bottom = 10.dp),
    ) {
        // el asa de la hoja
        Box(Modifier.align(Alignment.CenterHorizontally).width(48.dp).height(4.dp).clip(CircleShape).background(Color(0xFF55555C)))
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Chapa("Cámara")
            Spacer(Modifier.weight(1f))
            BotonRedondoMetal("Ajustes de ${vitrina.nombre(e.pelicula)}", lado = 38.dp, color = Metales.Grafito, alPulsar = { teclas.ajustes(e.pelicula) }) {
                Icono(Iconos.ajustes, Color(0xFFE8E8EC), tam = 18.dp)
            }
            Spacer(Modifier.width(10.dp))
            BotonRedondoMetal("Vitrina", lado = 38.dp, color = Metales.Grafito, alPulsar = teclas::vitrina) {
                Icono(Iconos.rejilla, Color(0xFFE8E8EC), tam = 18.dp)
            }
        }
        val estado = rememberLazyListState()
        val lista = vitrina.aLaVista()
        LaunchedEffect(e.pelicula.id, lista.size) {
            val i = lista.indexOfFirst { it.id == e.pelicula.id }
            if (i >= 0) estado.animateScrollToItem((i - 1).coerceAtLeast(0))
        }
        LazyRow(Modifier.fillMaxWidth().height(92.dp), estado, PaddingValues(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            items(lista, key = { it.id }) { p ->
                val sel = p.id == e.pelicula.id
                val nombre = vitrina.nombre(p)
                Column(
                    Modifier.width(86.dp).fillMaxHeight()
                        .pulsable(Sonido.Look, Haptica.Tic, etiqueta = if (sel) "Ajustes de $nombre" else "Usar $nombre", alPulsarLargo = { teclas.ajustes(p) }) {
                            if (sel) teclas.ajustes(p) else alElegir(p)
                        }
                        .semantics { if (sel) stateDescription = "Elegida" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    RetratoCamara(p, Modifier.size(84.dp, 63.dp))
                    Spacer(Modifier.height(4.dp))
                    val corto = nombreCorto(nombre)
                    TextoPixel(corto, punto = LetraPixel.puntoPara(corto, 82.dp, 1.5.dp), color = if (sel) naranja else Color(0xFFE6E6EA), ajustado = false)
                }
            }
        }
        // la raya entre las dos filas
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Chapa("Efecto")
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f).height(1.dp).background(Color(0xFF3C3C42)))
        }
        LazyRow(Modifier.fillMaxWidth().height(84.dp), contentPadding = PaddingValues(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(EfectoCamara.entries, key = { it.name }) { ef ->
                val sel = ef == efecto
                Column(
                    Modifier.width(68.dp)
                        .pulsable(Sonido.Look, Haptica.Tic, etiqueta = "Efecto: ${ef.nombre}") { acc.ponerEfecto(ef) }
                        .semantics { stateDescription = if (sel) "Elegido" else "" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(54.dp).sombraDe(CircleShape, 2.dp).metal(Metales.Grafito, CircleShape, 0.2f)
                            .border(if (sel) 2.dp else 0.dp, if (sel) naranja else Color.Transparent, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { DibujoEfecto(ef, if (sel) naranja else Color(0xFFE6E6EA), 26.dp) }
                    Spacer(Modifier.height(5.dp))
                    TextoPixel(ef.nombre, punto = 1.5.dp, color = if (sel) naranja else Color(0xFFE6E6EA), ajustado = false)
                }
            }
        }
    }
}

/** La chapita gris con el nombre de una fila («Cámara», «Efecto»). */
@Composable
private fun Chapa(texto: String) {
    Box(Modifier.clip(CircleShape).background(Color(0xFF3A3D3A)).border(1.dp, Color(0xFF55595A), CircleShape).padding(horizontal = 12.dp, vertical = 6.dp)) {
        TextoPixel(texto, punto = 1.5.dp, color = Color(0xFFCFD3CC))
    }
}
