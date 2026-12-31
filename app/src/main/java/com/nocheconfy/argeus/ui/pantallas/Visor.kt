package com.nocheconfy.argeus.ui.pantallas

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nocheconfy.argeus.logica.Alineador
import com.nocheconfy.argeus.logica.Pelicula
import com.nocheconfy.argeus.logica.PlanDisparo
import com.nocheconfy.argeus.logica.Proporcion
import com.nocheconfy.argeus.logica.Toma
import com.nocheconfy.argeus.logica.VistaPrevia
import com.nocheconfy.argeus.ui.Ambiente
import com.nocheconfy.argeus.ui.Flash
import com.nocheconfy.argeus.ui.HojaAbierta
import com.nocheconfy.argeus.ui.LocalImagenCamara
import com.nocheconfy.argeus.ui.LocalVivo
import com.nocheconfy.argeus.ui.Vivo
import com.nocheconfy.argeus.ui.Mando
import com.nocheconfy.argeus.ui.Mandos
import com.nocheconfy.argeus.ui.Ruta
import com.nocheconfy.argeus.ui.compartido
import com.nocheconfy.argeus.logica.Busqueda
import com.nocheconfy.argeus.ui.piezas.BotonBuscarFoto
import com.nocheconfy.argeus.ui.piezas.BotonRedondo
import com.nocheconfy.argeus.ui.piezas.MarcosBusqueda
import com.nocheconfy.argeus.ui.piezas.PanelBusqueda
import com.nocheconfy.argeus.ui.piezas.hallazgoEn
import com.nocheconfy.argeus.ui.piezas.textoBusqueda
import com.nocheconfy.argeus.ui.piezas.CarruselPeliculas
import com.nocheconfy.argeus.ui.aparatos.PantallaAparato
import com.nocheconfy.argeus.ui.piezas.CuadroEnfoque
import com.nocheconfy.argeus.ui.piezas.Cuadricula
import com.nocheconfy.argeus.ui.piezas.EsquinasEncuadre
import com.nocheconfy.argeus.ui.piezas.ZonaClara
import com.nocheconfy.argeus.ui.piezas.Etiqueta
import com.nocheconfy.argeus.ui.piezas.FotoDe
import com.nocheconfy.argeus.ui.piezas.FotoGuia
import com.nocheconfy.argeus.ui.piezas.GuiaEncima
import com.nocheconfy.argeus.ui.piezas.Histograma
import com.nocheconfy.argeus.ui.piezas.Interruptor
import com.nocheconfy.argeus.ui.piezas.Nivel
import com.nocheconfy.argeus.ui.piezas.Obturador
import com.nocheconfy.argeus.ui.piezas.Regla
import com.nocheconfy.argeus.ui.piezas.Segmentado
import com.nocheconfy.argeus.camara.Calidad
import com.nocheconfy.argeus.camara.ModoFabricante
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.PaddingValues
import com.nocheconfy.argeus.ui.piezas.consejoDeLuz
import com.nocheconfy.argeus.ui.piezas.panel
import com.nocheconfy.argeus.ui.tema.Colores
import com.nocheconfy.argeus.ui.tema.Contador
import com.nocheconfy.argeus.ui.tema.Haptica
import com.nocheconfy.argeus.ui.tema.Icono
import com.nocheconfy.argeus.ui.tema.Iconos
import com.nocheconfy.argeus.ui.tema.LocalMenosMovimiento
import com.nocheconfy.argeus.ui.tema.LocalSentidos
import com.nocheconfy.argeus.ui.tema.Muelles
import com.nocheconfy.argeus.ui.tema.Sonido
import com.nocheconfy.argeus.ui.tema.cifras
import com.nocheconfy.argeus.ui.tema.fuerte
import com.nocheconfy.argeus.ui.tema.pulsable
import com.nocheconfy.argeus.ui.tema.texto
import com.nocheconfy.argeus.ui.tema.titulo
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/** El nombre corto de cada plan de disparo (para el botón y para la hoja). */
fun nombrePlan(p: PlanDisparo): String = when (p) {
    PlanDisparo.Ya -> "Al momento"
    is PlanDisparo.CuentaAtras -> "${p.segundos} s"
    is PlanDisparo.Rafaga -> "Ráfaga"
    is PlanDisparo.Varias -> "Varias"
}

/**
 * La cámara: el centro de Argeus. Arriba los botones, en medio la imagen (con encuadre, nivel, guía y enfoque),
 * abajo las películas y el obturador. Con «Pro», la imagen se encoge y salen el histograma y la rueda de los mandos.
 * [activa] = no hay ninguna página encima (si la hay, aquí no suena nada).
 */
@Composable
fun PantallaVisor(amb: Ambiente, activa: Boolean) {
    val acc = amb.acc
    val nav = amb.nav
    val e by acc.estado.collectAsState()
    val mandos by acc.mandos.collectAsState()
    val flash by acc.flash.collectAsState()
    val cap by acc.capacidades.collectAsState()
    val enfoque by acc.enfoque.collectAsState()
    val frontal by acc.frontal.collectAsState()
    val zoom by acc.zoom.collectAsState()
    val tomas by acc.tomas.collectAsState()
    val opcionesCamaras by acc.opciones.collectAsState()
    val sentidos = LocalSentidos.current
    val vista = LocalView.current
    val menos = LocalMenosMovimiento.current
    val prefs = amb.prefs()
    val pro = nav.mandos

    // el mensaje corto de arriba («Flash automático», «4:5»…): sale un momento y se va
    var mensaje by remember { mutableStateOf<String?>(null) }
    var vezMensaje by remember { mutableIntStateOf(0) }
    fun decir(t: String) { mensaje = t; vezMensaje++ }
    LaunchedEffect(vezMensaje) { if (mensaje != null) { delay(1300); mensaje = null } }

    // el nombre de la película en grande al cambiarla
    var vezPelicula by remember { mutableIntStateOf(0) }
    fun ponerPelicula(p: Pelicula) { acc.pelicula(p); vezPelicula++ }
    // una cámara de antes es el aparato entero (PantallaAparato); este visor es el de las películas. Se acuerda de la
    // última de cada lado para volver a ella.
    var ultimaPelicula by remember { mutableStateOf(e.pelicula.id.takeIf { !e.pelicula.esCamara }) }
    var ultimaCamara by remember { mutableStateOf(e.pelicula.id.takeIf { e.pelicula.esCamara }) }
    LaunchedEffect(e.pelicula.id) { if (e.pelicula.esCamara) ultimaCamara = e.pelicula.id else ultimaPelicula = e.pelicula.id }
    fun aLasCamaras() {
        val v = acc.vitrina.value.aLaVista()
        nav.mandos = false
        sentidos.oir(Sonido.Look); sentidos.sentir(Haptica.Tic, vista)
        ponerPelicula(v.firstOrNull { it.id == ultimaCamara } ?: v.first())
    }
    fun aLasPeliculas() {
        sentidos.oir(Sonido.Look); sentidos.sentir(Haptica.Tic, vista)
        ponerPelicula(Pelicula.TODAS.firstOrNull { it.id == ultimaPelicula } ?: Pelicula.TODAS.first())
    }
    val lista = Pelicula.TODAS

    // la lupa: al mover el enfoque a mano, la imagen se acerca un momento para ver si está nítido
    var lupa by remember { mutableStateOf(false) }
    LaunchedEffect(mandos.enfoque) { if (pro && mandos.enfoque != null) { lupa = true; delay(1100); lupa = false } }
    val escalaLupa by animateFloatAsState(if (lupa && !menos) 2.2f else 1f, Muelles.espacial(), label = "lupa")

    // las fotos: destello, sonido y la miniatura que salta
    var disparos by remember { mutableIntStateOf(0) }
    val destello = remember { Animatable(0f) }
    var fotosAntes by remember { mutableIntStateOf(e.fotosSesion) }
    LaunchedEffect(e.fotosSesion) {
        if (e.fotosSesion > fotosAntes) {
            disparos++
            if (activa) {
                sentidos.oir(if (e.plan is PlanDisparo.Rafaga && e.disparando) Sonido.Rafaga else Sonido.Obturador)
                sentidos.sentir(Haptica.Confirmar, vista)
            }
            if (!menos) { destello.snapTo(0.85f); destello.animateTo(0f, tween(260)) }
        }
        fotosAntes = e.fotosSesion
    }
    // la cuenta atrás: un tic por número
    LaunchedEffect(e.cuenta) { if (e.cuenta != null && activa) { sentidos.oir(Sonido.Cuenta); sentidos.sentir(Haptica.Tic, vista) } }
    // encajar con la guía
    val estadoGuia = e.lectura?.estado
    var encajabaAntes by remember { mutableStateOf(false) }
    LaunchedEffect(estadoGuia) {
        val encaja = estadoGuia == Alineador.Estado.ALINEADO
        if (encaja && !encajabaAntes && activa) { sentidos.oir(Sonido.Encaja); sentidos.sentir(Haptica.Confirmar, vista) }
        encajabaAntes = encaja
    }

    val matriz = remember(e.pelicula.id, mandos.blanco) { VistaPrevia.matriz(e.pelicula, 1f, mandos.ajustesBlanco) }
    val imagenCamara = LocalImagenCamara.current
    val pendientes = tomas.count { it.estado == Toma.Estado.NUEVA }

    if (e.pelicula.esCamara) {
        PantallaAparato(amb, activa, destello.value, alPeliculas = { aLasPeliculas() }, alElegir = { ponerPelicula(it) })
        return
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Colores.Fondo)) {
        val densidad = LocalDensity.current
        val altoTotal = maxHeight
        val anchoTotal = maxWidth
        val barra = 60.dp
        val abajo by animateDpAsState(if (pro) 366.dp else 222.dp, Muelles.espacial(), label = "abajo")
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // ---------------------------------------------------------------- arriba
            Row(Modifier.fillMaxWidth().height(barra).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                BotonRedondo(
                    when (flash) { Flash.NO -> Iconos.rayoNo; Flash.AUTO -> Iconos.rayoAuto; Flash.SI -> Iconos.rayo },
                    flash.nombre,
                    fondo = if (flash == Flash.SI) Colores.Iris else Colores.Panel2,
                    tinta = if (flash == Flash.SI) Colores.SobreIris else Colores.Tinta,
                ) {
                    val siguiente = Flash.entries[(flash.ordinal + 1) % Flash.entries.size]
                    acc.ponerFlash(siguiente); decir(siguiente.nombre)
                }
                Spacer(Modifier.width(8.dp))
                BotonRedondo(
                    when (e.plan) { PlanDisparo.Ya, is PlanDisparo.CuentaAtras -> Iconos.reloj; is PlanDisparo.Rafaga -> Iconos.rafaga; is PlanDisparo.Varias -> Iconos.varias },
                    "Cómo dispara: ${nombrePlan(e.plan)}",
                    fondo = if (e.plan == PlanDisparo.Ya) Colores.Panel2 else Colores.Iris,
                    tinta = if (e.plan == PlanDisparo.Ya) Colores.Tinta else Colores.SobreIris,
                ) { nav.hoja = HojaAbierta.Plan }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    AnimatedContent(
                        mensaje,
                        transitionSpec = { (fadeIn(tween(160)) + scaleIn(Muelles.espacialRapido(), 0.9f)) togetherWith fadeOut(tween(120)) },
                        label = "mensaje",
                    ) { m -> if (m != null) Etiqueta(m, fondo = Colores.Panel3) }
                }
                BotonRedondo(
                    Iconos.mandos, if (pro) "Cerrar los mandos" else "Mandos (Pro)",
                    fondo = if (pro) Colores.Iris else Colores.Panel2, tinta = if (pro) Colores.SobreIris else Colores.Tinta,
                ) { nav.mandos = !pro }
                Spacer(Modifier.width(8.dp))
                BotonRedondo(Iconos.ajustes, "Ajustes") { nav.ir(Ruta.Ajustes) }
            }

            // ---------------------------------------------------------------- la imagen
            val disponible = altoTotal - barra - abajo - 40.dp
            val alto = minOf(disponible, anchoTotal * 4f / 3f)
            val ancho = alto * 3f / 4f
            // el muelle rebota un poco al bajar a 0: sin el tope, el radio pasaba a negativo y Compose se cerraba
            val esquinasMuelle by animateDpAsState(if (ancho < anchoTotal - 2.dp) 28.dp else 0.dp, Muelles.espacial(), label = "esquinas")
            val esquinas = esquinasMuelle.coerceAtLeast(0.dp)
            Box(Modifier.fillMaxWidth().height(alto), contentAlignment = Alignment.TopCenter) {
                var acumulado by remember { mutableFloatStateOf(0f) }
                // un deslizamiento = una película (aunque sea largo); y si se empezó a pellizcar, solo zoom
                val gesto = remember { BooleanArray(2) } // [0] ya cambió de película, [1] es un pellizco
                val umbral = with(densidad) { 84.dp.toPx() }
                val todas = lista
                val giroCamara = remember { Animatable(0f) }
                LaunchedEffect(frontal) { if (!menos) { giroCamara.snapTo(90f); giroCamara.animateTo(0f, Muelles.espacial()) } }
                Box(
                    Modifier
                        .width(ancho).height(alto)
                        .clip(RoundedCornerShape(esquinas))
                        .background(Colores.Hondo)
                        .semantics { contentDescription = "Lo que ve la cámara" }
                        .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false); acumulado = 0f; gesto[0] = false; gesto[1] = false } }
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { o ->
                                    val x = o.x / size.width; val y = o.y / size.height
                                    // con «Buscar foto» abierto, tocar un encuadre lo elige; fuera de ellos, enfoca
                                    val i = hallazgoEn(acc.estado.value.busqueda, x, y, acc.frontal.value)
                                    if (i != null) acc.elegirFoto(i) else acc.enfocar(x, y)
                                },
                                onDoubleTap = { sentidos.oir(Sonido.Toque); acc.girar() },
                                // mantener pulsado: enfoque y exposición fijos ahí (AE/AF), hasta que tocas otra vez
                                onLongPress = { o ->
                                    if (acc.estado.value.busqueda == null) {
                                        acc.fijar(o.x / size.width, o.y / size.height)
                                        decir("Enfoque y exposición fijos")
                                    }
                                },
                            )
                        }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, z, _ ->
                                if (z != 1f) { gesto[1] = true; acc.ponerZoom(acc.zoom.value * z) }
                                else if (!gesto[0] && !gesto[1]) {
                                    acumulado += pan.x
                                    if (abs(acumulado) > umbral) {
                                        gesto[0] = true
                                        val i = todas.indexOfFirst { it.id == acc.estado.value.pelicula.id }
                                        val j = (i + if (acumulado < 0) 1 else -1).coerceIn(0, todas.size - 1)
                                        acumulado = 0f
                                        if (j != i) { sentidos.oir(Sonido.Look); sentidos.sentir(Haptica.Tic, vista); ponerPelicula(todas[j]) }
                                    }
                                }
                            }
                        },
                ) {
                    Box(Modifier.fillMaxSize().graphicsLayer { rotationY = giroCamara.value; cameraDistance = 12f * density; scaleX = escalaLupa; scaleY = escalaLupa }) {
                        // lo que la cámara pinta en directo: el look entero y, con los mandos abiertos, las ayudas de Pro
                        val op = opcionesCamaras[e.pelicula.id]
                        val vivo = remember(e.pelicula.id, mandos.ajustesBlanco, op, pro, prefs.ayudas) {
                            Vivo(e.pelicula, mandos.ajustesBlanco, op?.efectosDe(e.pelicula) ?: e.pelicula.efectos, if (pro) prefs.ayudas else com.nocheconfy.argeus.logica.Ayudas())
                        }
                        androidx.compose.runtime.CompositionLocalProvider(LocalVivo provides vivo) { imagenCamara(Modifier.fillMaxSize(), matriz) }
                    }
                    if (prefs.cuadricula) Cuadricula(prefs.rejilla)
                    // lo que se guarda: la zona clara (la proporción o el plano elegido); en automático, la imagen entera
                    val zona = com.nocheconfy.argeus.logica.Encaje.zona(e.proporcion, e.plano, e.propuesta, e.pelicula.esCamara)
                    ZonaClara(zona?.let { if (frontal) com.nocheconfy.argeus.logica.Encaje.espejar(it) else it })
                    // en automático, las esquinas son solo una guía (la foto no se recorta a ellas)
                    if (e.guia == null) EsquinasEncuadre(
                        // (solo si propone acercarse algo: si no, las esquinas serían el borde de siempre)
                        e.propuesta?.takeIf { e.busqueda == null && e.plano == com.nocheconfy.argeus.logica.Plano.AUTO && it.zoom > 1.04f }?.recorte?.let { if (frontal) com.nocheconfy.argeus.logica.Encaje.espejar(it) else it },
                        velo = false,
                    )
                    e.busqueda?.let { MarcosBusqueda(it, espejo = frontal) }
                    if (prefs.nivel && e.guia == null) Nivel(e.giro, e.nivelado, valido = e.nivelValido, orientacion = e.orientacion)
                    CuadroEnfoque(enfoque)
                    e.guia?.let { g ->
                        // la foto de la guía, medio transparente: entera (fantasma) o solo la persona (silueta)
                        val espejoGuia = frontal != g.espejo
                        if (g.foto != null && g.modo != com.nocheconfy.argeus.logica.Guia.Modo.ESQUELETO) {
                            val fuerza by animateFloatAsState(g.fuerza, Muelles.efecto(), label = "fuerza")
                            FotoGuia(
                                acc, g,
                                Modifier.fillMaxSize().graphicsLayer { scaleX = if (espejoGuia) -1f else 1f },
                                silueta = g.modo == com.nocheconfy.argeus.logica.Guia.Modo.PERSONA, lado = 960,
                                alfa = if (g.modo == com.nocheconfy.argeus.logica.Guia.Modo.PERSONA) fuerza else fuerza * 0.85f,
                                fondo = Color.Transparent,
                            )
                        }
                        GuiaEncima(g, e.vivos, e.lectura, espejo = frontal, espejoGuia = espejoGuia)
                    }

                    // arriba en la imagen: el consejo del entrenador, o la guía que llevas
                    Column(Modifier.fillMaxWidth().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        val g = e.guia
                        if (g != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Etiqueta("Guía: «${g.nombre ?: "tu foto"}»", fondo = Colores.Velo)
                                Spacer(Modifier.width(6.dp))
                                BotonRedondo(Iconos.cerrar, "Quitar la guía", fondo = Colores.Velo, tam = 34.dp, sonido = Sonido.Cerrar) { acc.usarGuia(null) }
                            }
                        } else {
                            val b = e.busqueda
                            val consejo = if (b != null) textoBusqueda(b) else e.consejo?.texto
                            val iris = b == null || b.encaja
                            AnimatedContent(
                                consejo,
                                transitionSpec = { (slideInVertically(Muelles.espacial()) { -it / 2 } + fadeIn(tween(180))) togetherWith (slideOutVertically(tween(160)) { -it / 2 } + fadeOut(tween(140))) },
                                label = "consejo",
                            ) { c -> if (c != null) Etiqueta(c, fondo = if (iris) Colores.Iris else Colores.Velo, tinta = if (iris) Colores.SobreIris else Colores.Tinta, lineas = 2) }
                        }
                        // lejos de la guía: la instrucción en grande
                        AnimatedVisibility(
                            g != null && (estadoGuia == Alineador.Estado.LEJOS || estadoGuia == Alineador.Estado.SIN_NADIE),
                            enter = fadeIn(tween(220)) + slideInVertically(Muelles.espacial()) { -it / 4 },
                            exit = fadeOut(tween(160)),
                        ) {
                            Column(Modifier.fillMaxWidth().padding(top = 18.dp)) {
                                val sinNadie = estadoGuia == Alineador.Estado.SIN_NADIE
                                BasicText(if (sinNadie) "Ponte delante de la cámara" else "Muévete hacia la línea", style = titulo(38.sp))
                                Spacer(Modifier.height(8.dp))
                                BasicText(e.lectura?.consejo?.takeIf { !sinNadie } ?: "La guía te espera en el centro", style = texto(15.sp, Colores.Tinta2))
                            }
                        }
                    }

                    // a la derecha: girar la cámara y el zoom
                    Column(Modifier.align(Alignment.CenterEnd).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        BotonRedondo(Iconos.girar, if (frontal) "Usar la cámara de atrás" else "Usar la cámara de delante", fondo = Colores.Velo) { acc.girar() }
                        // el gran angular (0,5×) si el móvil lo tiene, y los teles que dejen
                        val angular = cap.zoom.start.takeIf { it < 0.95f }?.let { (kotlin.math.round(it * 10f) / 10f).coerceAtLeast(cap.zoom.start) }
                        val niveles = listOfNotNull(angular) + listOf(1f, 2f, 5f).filter { it <= cap.zoom.endInclusive + 0.01f }
                        if (niveles.size > 1) for (z in niveles) {
                            val sel = abs(zoom - z) < 0.05f || (z == niveles.last() && zoom > z) || (z == 1f && zoom in 0.95f..1.5f && niveles.none { abs(zoom - it) < 0.05f }) ||
                                (z < 1f && zoom < 0.95f && niveles.none { abs(zoom - it) < 0.05f })
                            val fondo by animateColorAsState(if (sel) Colores.Iris else Colores.Velo, Muelles.efecto(), label = "z")
                            Box(
                                Modifier.size(40.dp)
                                    .pulsable(Sonido.Tic, Haptica.Tic, etiqueta = if (z < 1f) "Gran angular" else "Zoom ${z.roundToInt()}×") { acc.ponerZoom(z) }
                                    .clip(CircleShape).background(fondo),
                                contentAlignment = Alignment.Center,
                            ) {
                                val t = if (sel && abs(zoom - z) >= 0.05f) String.format(java.util.Locale.forLanguageTag("es"), "%.1f×", zoom)
                                    else if (z < 1f) String.format(java.util.Locale.forLanguageTag("es"), "%.1f×", z) else "${z.roundToInt()}×"
                                BasicText(t, style = fuerte(12.sp, if (sel) Colores.SobreIris else Colores.Tinta))
                            }
                        }
                    }

                    // abajo en la imagen: el encuadre y el nivel (o la tarjeta de la guía)
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(14.dp)) {
                        val g = e.guia
                        if (g != null) {
                            androidx.compose.animation.AnimatedVisibility(
                                estadoGuia == Alineador.Estado.CERCA || estadoGuia == Alineador.Estado.ALINEADO,
                                enter = fadeIn(tween(200)) + slideInVertically(Muelles.espacial()) { it / 3 },
                                exit = fadeOut(tween(160)) + slideOutVertically(tween(200)) { it / 3 },
                            ) { TarjetaGuia(e.lectura, g.disparoSolo) { si -> acc.usarGuia(g.copy(disparoSolo = si)) } }
                        } else if (e.busqueda != null) {
                            PanelBusqueda(e.busqueda!!, alElegir = { acc.elegirFoto(it) }, alRepetir = { acc.buscarFoto() }, alCerrar = { acc.cerrarBusqueda() })
                        } else {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                if (!cap.sinAnalisis) {
                                    BotonBuscarFoto(corto = pro) { acc.buscarFoto() }
                                    Spacer(Modifier.width(6.dp))
                                }
                                Etiqueta(
                                    e.proporcion.nombre, fondo = Colores.Velo,
                                    modifier = Modifier.pulsable(Sonido.Tic, Haptica.Tic, etiqueta = "Cambiar la proporción") {
                                        val p = Proporcion.entries[(e.proporcion.ordinal + 1) % Proporcion.entries.size]
                                        acc.proporcion(p); decir("Proporción ${p.nombre}")
                                    },
                                )
                                Spacer(Modifier.width(6.dp))
                                // el plano: en automático solo guía; uno elegido se ve como la zona clara y se guarda así
                                Etiqueta(
                                    e.plano.corto, fondo = Colores.Velo,
                                    modifier = Modifier
                                        .pulsable(Sonido.Tic, Haptica.Tic, etiqueta = "Cambiar el plano") {
                                            val p = com.nocheconfy.argeus.logica.Plano.entries[(e.plano.ordinal + 1) % com.nocheconfy.argeus.logica.Plano.entries.size]
                                            acc.plano(p); decir(if (p == com.nocheconfy.argeus.logica.Plano.AUTO) "Plano automático" else p.nombre)
                                        }
                                        .semantics { stateDescription = e.plano.nombre },
                                )
                                Spacer(Modifier.weight(1f))
                                AnimatedVisibility(prefs.nivel && e.nivelValido && e.nivelado, enter = fadeIn(tween(160)) + scaleIn(Muelles.espacialRapido(), 0.8f), exit = fadeOut(tween(160))) {
                                    Etiqueta("Nivelado", fondo = Colores.Velo)
                                }
                                // mirando al suelo o al cielo no hay horizonte: se dice en vez de enseñar un ángulo viejo
                                AnimatedVisibility(prefs.nivel && e.guia == null && !e.nivelValido && e.mirando != com.nocheconfy.argeus.logica.Horizonte.Mirando.DELANTE, enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) {
                                    Etiqueta(if (e.mirando == com.nocheconfy.argeus.logica.Horizonte.Mirando.ABAJO) "Mirando abajo" else "Mirando arriba", fondo = Colores.Velo)
                                }
                            }
                        }
                    }
                    // en Pro: dónde ha enfocado, la exposición tocada, el modo del fabricante y la lupa
                    if (pro) Row(Modifier.align(Alignment.TopStart).padding(start = 14.dp, top = 58.dp, end = 60.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (mandos.enfoque != null) Etiqueta(if (lupa) "Lupa · ${Mandos.distanciaTexto(mandos.enfoque, cap.dioptriasMax)}" else "Enfoque a mano", fondo = if (lupa) Colores.Iris else Colores.Velo, tinta = if (lupa) Colores.SobreIris else Colores.Tinta)
                        else enfoque?.let { Etiqueta(if (it.fijado) "AE/AF fijos" else if (it.cara) "Cara · enfoque fijado" else "Enfoque fijado", fondo = if (it.fijado) Colores.Iris else Colores.Velo, tinta = if (it.fijado) Colores.SobreIris else Colores.Tinta) }
                        if (mandos.ev != 0 && !mandos.manual) Etiqueta("Exposición ${Mandos.evTexto(mandos.ev)}", fondo = Colores.Velo)
                        if (mandos.modo != ModoFabricante.NINGUNO) Etiqueta(mandos.modo.nombre, fondo = Colores.Velo)
                    }
                    if (cap.sinAnalisis) Etiqueta(
                        "En este modo no hay guía ni encuadre", fondo = Colores.Velo,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp),
                    )

                    // el nombre de la película al cambiarla, y la cuenta atrás
                    NombrePelicula(e.pelicula, vezPelicula)
                    AnimatedContent(
                        e.cuenta,
                        Modifier.align(Alignment.Center),
                        transitionSpec = { (scaleIn(Muelles.espacialRapido(), 1.6f) + fadeIn(tween(120))) togetherWith (scaleOut(tween(220), 0.6f) + fadeOut(tween(180))) },
                        label = "cuenta",
                    ) { c -> if (c != null) BasicText("$c", style = titulo(150.sp)) }
                    // el destello de la foto
                    if (destello.value > 0f) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = destello.value)))
                }
            }

            Spacer(Modifier.weight(1f))
            // ---------------------------------------------------------------- abajo
            AnimatedContent(
                pro,
                Modifier.fillMaxWidth().height(abajo),
                transitionSpec = {
                    (fadeIn(tween(220, 80)) + slideInVertically(Muelles.espacial()) { it / 5 }) togetherWith (fadeOut(tween(120)) + slideOutVertically(tween(180)) { it / 6 })
                },
                label = "abajo",
            ) { enPro ->
                if (enPro) Pro(amb, mandos, disparos) { decir(it) }
                else Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
                    // «Cámaras» lleva a la última cámara de antes que usaste, con su aparato entero
                    Segmentado(listOf("Películas", "Cámaras"), 0, Modifier.width(236.dp), alto = 36.dp) { i -> if (i == 1) aLasCamaras() }
                    Spacer(Modifier.height(12.dp))
                    Box(Modifier.fillMaxWidth().height(60.dp), contentAlignment = Alignment.Center) {
                        CarruselPeliculas(Pelicula.TODAS, e.pelicula) { ponerPelicula(it) }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 28.dp).padding(bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Miniatura(amb, e.ultima, pendientes, disparos)
                        Spacer(Modifier.weight(1f))
                        // con una guía, o con un encuadre de «Buscar foto» elegido, el obturador se va llenando y se enciende al encajar
                        val luzObturador = e.lectura?.luz?.takeIf { e.guia != null }
                            ?: e.busqueda?.takeIf { it.fase == Busqueda.Fase.SIGUE }?.estado?.let { if (it.encaja) 1f else it.parecido.coerceAtMost(0.95f) }
                        Obturador(luzObturador, disparos, e.disparando, alPulsar = { disparar(amb) })
                        Spacer(Modifier.weight(1f))
                        BotonGuia(e.guia != null, alQuitar = { acc.usarGuia(null) }) { nav.hoja = HojaAbierta.Guias }
                    }
                }
            }
        }
    }
}

private fun disparar(amb: Ambiente) {
    val e = amb.acc.estado.value
    if (e.disparando) return
    amb.acc.disparar()
}

/** «86 % encaja», la barra y qué mover; al encajar se vuelve Iris. */
@Composable
private fun TarjetaGuia(l: Alineador.Lectura?, disparoSolo: Boolean, alCambiarSolo: (Boolean) -> Unit) {
    val encaja = l?.estado == Alineador.Estado.ALINEADO
    val fondo by animateColorAsState(if (encaja) Colores.Iris else Colores.Panel.copy(alpha = 0.94f), Muelles.efecto(), label = "f")
    val tinta by animateColorAsState(if (encaja) Colores.SobreIris else Colores.Tinta, Muelles.efecto(), label = "t")
    val parecido by animateFloatAsState(l?.parecido ?: 0f, Muelles.efectoLento(), label = "p")
    Column(Modifier.fillMaxWidth().panel(fondo, 24.dp).padding(16.dp).semantics(mergeDescendants = true) {}) {
        Row(verticalAlignment = Alignment.Bottom) {
            Contador(((l?.parecido ?: 0f) * 100).roundToInt(), cifras(34.sp, tinta), formato = { "$it %" })
            Spacer(Modifier.weight(1f))
            BasicText(if (encaja) "encaja" else "encaja", style = texto(13.sp, tinta.copy(alpha = 0.7f)))
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(if (encaja) Colores.SobreIris.copy(alpha = 0.2f) else Colores.Panel3)) {
            Box(Modifier.fillMaxWidth(parecido.coerceIn(0f, 1f)).height(6.dp).clip(CircleShape).background(if (encaja) Colores.SobreIris else Colores.Iris))
        }
        Spacer(Modifier.height(12.dp))
        AnimatedContent(l?.consejo ?: "", transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "c") { c ->
            BasicText(c, style = fuerte(17.sp, tinta))
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText("Disparar solo al encajar", Modifier.weight(1f), style = texto(13.sp, tinta.copy(alpha = 0.8f)))
            Interruptor(disparoSolo, "Disparar solo al encajar", alCambiar = alCambiarSolo)
        }
    }
}

/** El nombre de la película en grande, en el centro, un momento. */
@Composable
private fun NombrePelicula(p: Pelicula, vez: Int) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(vez) { if (vez > 0) { visible = true; delay(900); visible = false } }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AnimatedVisibility(visible, enter = fadeIn(tween(140)) + scaleIn(Muelles.espacialRapido(), 0.86f), exit = fadeOut(tween(260)) + scaleOut(tween(260), 1.06f)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 40.dp)) {
                p.ficha?.let { BasicText(it, style = fuerte(13.sp, Colores.Iris)); Spacer(Modifier.height(4.dp)) }
                BasicText(p.nombre, style = titulo(44.sp).copy(textAlign = TextAlign.Center))
                Spacer(Modifier.height(6.dp))
                BasicText(p.descripcion, style = texto(14.sp, Colores.Tinta2).copy(textAlign = TextAlign.Center))
            }
        }
    }
}

/** La última foto: abre el carrete. Salta cuando llega una foto nueva y lleva cuántas quedan por repasar. */
@Composable
private fun Miniatura(amb: Ambiente, ultima: Toma?, pendientes: Int, disparos: Int) {
    val salto = remember { Animatable(1f) }
    LaunchedEffect(disparos) { if (disparos > 0) { salto.snapTo(0.6f); salto.animateTo(1f, Muelles.rebote()) } }
    Box(Modifier.size(60.dp)) {
        Box(
            Modifier
                .size(56.dp)
                .align(Alignment.BottomStart)
                .graphicsLayer { scaleX = salto.value; scaleY = salto.value }
                .pulsable(Sonido.Abrir, Haptica.Toque, etiqueta = "Abrir el carrete") { amb.nav.ir(Ruta.Carrete) }
                .semantics { contentDescription = "Tus fotos"; stateDescription = if (pendientes > 0) "$pendientes por repasar" else "" }
                .clip(RoundedCornerShape(16.dp))
                .background(Colores.Panel2),
            contentAlignment = Alignment.Center,
        ) {
            if (ultima != null) FotoDe(amb.acc, ultima, Modifier.fillMaxSize().compartido("foto-${ultima.id}", RoundedCornerShape(16.dp)), lado = 160)
            else Icono(Iconos.galeria, Colores.Gris)
        }
        if (pendientes > 0) Box(
            Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-6).dp).size(24.dp).clip(CircleShape).background(Colores.Iris),
            contentAlignment = Alignment.Center,
        ) { BasicText("$pendientes", style = cifras(12.sp, Colores.SobreIris)) }
    }
}

@Composable
private fun BotonGuia(activa: Boolean, alQuitar: () -> Unit, alPulsar: () -> Unit) {
    val fondo by animateColorAsState(if (activa) Colores.Iris else Colores.Panel2, Muelles.efecto(), label = "f")
    val tinta = if (activa) Colores.SobreIris else Colores.Tinta
    Column(
        Modifier
            .size(60.dp)
            .pulsable(Sonido.Abrir, Haptica.Toque, etiqueta = if (activa) "Cambiar de guía" else "Elegir una guía de tu galería", alPulsarLargo = if (activa) alQuitar else null, alPulsar = alPulsar)
            .clip(CircleShape)
            .background(fondo),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icono(Iconos.guia, tinta, tam = 22.dp)
        BasicText("Guía", style = fuerte(10.sp, tinta))
    }
}

/** El modo Pro: el histograma con lo que dice, los cuatro mandos, la rueda y el obturador. */
@Composable
private fun Pro(amb: Ambiente, m: Mandos, disparos: Int, decir: (String) -> Unit) {
    val acc = amb.acc
    val e by acc.estado.collectAsState()
    val cap by acc.capacidades.collectAsState()
    val medida by acc.medida.collectAsState()
    val sentidos = LocalSentidos.current
    val vista = LocalView.current
    val isos = Mandos.ISOS.filter { v -> cap.iso?.let { v in it.lower..it.upper } ?: true }
    val tiempos = Mandos.TIEMPOS.filter { v -> cap.tiempoNs?.let { v in it.lower..it.upper } ?: true }
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalArrangement = Arrangement.Bottom) {
        // arriba, lo que va con el mando elegido: con el blanco, los de siempre (sol, nublado, bombilla…) y el tinte;
        // con los demás, cómo se guarda la foto y los modos del fabricante (solo lo que deja este móvil)
        var reglaTinte by remember { mutableStateOf(false) }
        if (m.elegido == Mando.BLANCO) {
            LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(horizontal = 2.dp)) {
                items(Mandos.PRESETS_BLANCO, key = { "b-" + it.first }) { (nombre, k) ->
                    ChipPro(nombre, !reglaTinte && m.blanco == k, "Blanco: $nombre") { reglaTinte = false; acc.ponerMandos(m.copy(blanco = k)) }
                }
                item("tinte") {
                    ChipPro("Tinte " + Mandos.tinteTexto(m.tinte), reglaTinte, "Tinte del blanco") { reglaTinte = !reglaTinte }
                }
            }
        } else FilaCalidad(amb, m, cap, decir)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().panel(Colores.Panel, 22.dp).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Histograma(medida, Modifier.width(118.dp).height(52.dp))
            Spacer(Modifier.width(14.dp))
            AnimatedContent(consejoDeLuz(medida), transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "luz") { t ->
                BasicText(t, style = texto(14.sp, Colores.Tinta2))
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (mando in Mando.entries) {
                val bloqueado = ((mando == Mando.ISO || mando == Mando.VELOCIDAD) && !cap.manual) || (mando == Mando.ENFOQUE && !cap.enfoqueManual)
                val sel = m.elegido == mando
                val fondo by animateColorAsState(if (sel) Colores.Iris else Colores.Panel, Muelles.efecto(), label = "f")
                val tinta = if (sel) Colores.SobreIris else Colores.Tinta
                val valor = when (mando) {
                    Mando.EV -> Mandos.evTexto(m.ev)
                    Mando.ISO -> if (m.manual) "${m.iso}" else "Auto"
                    Mando.VELOCIDAD -> if (m.manual) Mandos.tiempoTexto(m.tiempoNs) else "Auto"
                    Mando.BLANCO -> "${m.blanco}K"
                    Mando.ENFOQUE -> Mandos.distanciaTexto(m.enfoque, cap.dioptriasMax)
                }
                Column(
                    Modifier
                        .weight(1f)
                        .pulsable(Sonido.Toque, Haptica.Toque, etiqueta = "Tocar ${mando.nombre}") {
                            if (bloqueado) { amb.nav.avisar("Tu cámara no deja tocar ${mando.nombre.lowercase()} a mano"); sentidos.oir(Sonido.Error) }
                            else acc.ponerMandos(m.copy(elegido = mando))
                        }
                        .panel(fondo, 18.dp)
                        .padding(vertical = 9.dp)
                        .graphicsLayer { alpha = if (bloqueado) 0.4f else 1f }
                        .semantics(mergeDescendants = true) { stateDescription = valor },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    BasicText(mando.nombre, style = texto(11.sp, tinta.copy(alpha = 0.75f)), maxLines = 1)
                    BasicText(valor, style = cifras(if (valor.length > 4) 15.sp else 18.sp, tinta), maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        when (m.elegido) {
            Mando.EV -> Regla(13, m.ev + 6, "Exposición", Mandos.evTexto(m.ev)) { i -> acc.ponerMandos(m.copy(ev = i - 6, manual = false)) }
            Mando.ISO -> Regla(isos.size, isos.indexOfFirst { it >= m.iso }.coerceAtLeast(0), "ISO", "${m.iso}", habilitada = cap.manual) { i -> acc.ponerMandos(m.copy(iso = isos[i], manual = true)) }
            Mando.VELOCIDAD -> Regla(tiempos.size, tiempos.indexOfFirst { it >= m.tiempoNs }.coerceAtLeast(0), "Velocidad", Mandos.tiempoTexto(m.tiempoNs), habilitada = cap.manual) { i -> acc.ponerMandos(m.copy(tiempoNs = tiempos[i], manual = true)) }
            Mando.BLANCO -> if (reglaTinte) Regla(21, m.tinte + 10, "Tinte del blanco", Mandos.tinteTexto(m.tinte)) { i -> acc.ponerMandos(m.copy(tinte = i - 10)) }
                else Regla(Mandos.BLANCOS.size, Mandos.BLANCOS.indexOf(m.blanco - m.blanco % 100).coerceAtLeast(0), "Balance de blancos", "${m.blanco} K") { i -> acc.ponerMandos(m.copy(blanco = Mandos.BLANCOS[i])) }
            Mando.ENFOQUE -> Regla(
                Mandos.PASOS_ENFOQUE, ((m.enfoque ?: 0f) * (Mandos.PASOS_ENFOQUE - 1)).roundToInt(), "Enfoque", Mandos.distanciaTexto(m.enfoque, cap.dioptriasMax), habilitada = cap.enfoqueManual,
            ) { i -> acc.ponerMandos(m.copy(enfoque = i / (Mandos.PASOS_ENFOQUE - 1f))) }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(80.dp)) {
                cap.focalEquivalente?.let { BasicText("$it mm", style = fuerte(13.sp, Colores.Tinta2)) }
                cap.apertura?.let { BasicText("f/" + String.format(java.util.Locale.forLanguageTag("es"), "%.1f", it), style = texto(13.sp, Colores.Gris)) }
            }
            Spacer(Modifier.weight(1f))
            Obturador(e.lectura?.luz?.takeIf { e.guia != null }, disparos, e.disparando, tam = 78.dp, alPulsar = { disparar(amb) })
            Spacer(Modifier.weight(1f))
            Box(Modifier.width(80.dp), contentAlignment = Alignment.CenterEnd) {
                val tocados = m.tocados
                val fondo by animateColorAsState(if (tocados) Colores.Panel3 else Colores.Panel, Muelles.efecto(), label = "a")
                BasicText(
                    "Auto",
                    Modifier
                        .pulsable(Sonido.Toque, Haptica.Toque, habilitado = tocados, etiqueta = "Volver a automático") {
                            acc.ponerMandos(m.aAutomatico()); sentidos.sentir(Haptica.Confirmar, vista)
                        }
                        .clip(CircleShape).background(fondo).padding(horizontal = 18.dp, vertical = 12.dp),
                    style = fuerte(14.sp, if (tocados) Colores.Tinta else Colores.Gris2),
                )
            }
        }
    }
}

/** «JPEG · 12,5 MP», «RAW + JPEG», «Ultra HDR» y los modos del fabricante (Noche, HDR, Retrato) que deje el móvil. */
@Composable
private fun FilaCalidad(amb: Ambiente, m: Mandos, cap: com.nocheconfy.argeus.camara.Camara.Capacidades, decir: (String) -> Unit) {
    val acc = amb.acc
    val calidades = Calidad.entries.filter { it in cap.calidades }
    val modos = ModoFabricante.entries.filter { it in cap.modos && it != ModoFabricante.NINGUNO }
    LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(horizontal = 2.dp)) {
        // las ayudas de cine: rejillas, cebras, enfoque resaltado y color falso
        item("ayudas") {
            val p = amb.prefs()
            val cuantas = listOf(p.ayudas.cebras, p.ayudas.picos, p.ayudas.falso).count { it }
            ChipPro(if (cuantas > 0) "Ayudas · $cuantas" else "Ayudas", cuantas > 0, "Ayudas de la imagen") { amb.nav.hoja = HojaAbierta.Ayudas }
        }
        items(calidades, key = { "c-" + it.name }) { c ->
            val nombre = if (c == Calidad.MAXIMA) "JPEG" + (cap.megapixeles?.let { " · " + String.format(java.util.Locale.forLanguageTag("es"), "%.1f MP", it).replace(",0 MP", " MP") } ?: "") else c.nombre
            ChipPro(nombre, m.calidad == c, "Guardar en ${c.nombre}") {
                if (m.calidad != c) {
                    acc.ponerMandos(m.copy(calidad = c, modo = if (c != Calidad.MAXIMA) ModoFabricante.NINGUNO else m.modo))
                    // arriba y corto: un aviso abajo taparía el obturador
                    decir(when (c) { Calidad.RAW -> "Con su RAW (DNG)"; Calidad.ULTRA_HDR -> "Ultra HDR"; Calidad.MAXIMA -> "JPEG a tope" })
                }
            }
        }
        if (modos.isNotEmpty()) items(modos, key = { "m-" + it.name }) { modo ->
            ChipPro(modo.nombre, m.modo == modo, "Modo ${modo.nombre} del fabricante") {
                val nuevo = if (m.modo == modo) ModoFabricante.NINGUNO else modo
                acc.ponerMandos(m.copy(modo = nuevo, calidad = if (nuevo != ModoFabricante.NINGUNO) Calidad.MAXIMA else m.calidad))
                decir(if (nuevo != ModoFabricante.NINGUNO) "Modo ${modo.nombre}" else "Modo normal")
            }
        }
    }
}

@Composable
private fun ChipPro(texto: String, sel: Boolean, etiqueta: String, alPulsar: () -> Unit) {
    val fondo by animateColorAsState(if (sel) Colores.Iris else Colores.Panel, Muelles.efecto(), label = "f")
    val tinta by animateColorAsState(if (sel) Colores.SobreIris else Colores.Tinta2, Muelles.efecto(), label = "t")
    Box(
        Modifier
            .pulsable(Sonido.Toque, Haptica.Toque, etiqueta = etiqueta) { alPulsar() }
            .semantics { stateDescription = if (sel) "Elegido" else "" }
            .clip(CircleShape)
            .background(fondo)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) { BasicText(texto, style = fuerte(13.sp, tinta), maxLines = 1) }
}
