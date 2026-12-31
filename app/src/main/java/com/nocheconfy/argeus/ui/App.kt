package com.nocheconfy.argeus.ui

import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.nocheconfy.argeus.ui.pantallas.PantallaAjustes
import com.nocheconfy.argeus.ui.pantallas.PantallaCarrete
import com.nocheconfy.argeus.ui.pantallas.PantallaCollage
import com.nocheconfy.argeus.ui.pantallas.PantallaFoto
import com.nocheconfy.argeus.ui.pantallas.PantallaOrdenar
import com.nocheconfy.argeus.ui.pantallas.PantallaPapelera
import com.nocheconfy.argeus.ui.pantallas.PantallaRepaso
import com.nocheconfy.argeus.ui.pantallas.PantallaRevelado
import com.nocheconfy.argeus.ui.pantallas.HojaPlan
import com.nocheconfy.argeus.ui.pantallas.HojaGuias
import com.nocheconfy.argeus.ui.pantallas.HojaCamara
import com.nocheconfy.argeus.ui.pantallas.HojaAyudas
import com.nocheconfy.argeus.ui.pantallas.PantallaVisor
import com.nocheconfy.argeus.ui.pantallas.tapaLoDeDebajo
import com.nocheconfy.argeus.ui.piezas.Aviso
import com.nocheconfy.argeus.ui.piezas.AvisoAbajo
import com.nocheconfy.argeus.ui.piezas.Hoja
import com.nocheconfy.argeus.ui.tema.Colores
import com.nocheconfy.argeus.ui.tema.LocalMenosMovimiento
import com.nocheconfy.argeus.ui.tema.LocalSentidos
import com.nocheconfy.argeus.ui.tema.Muelles
import com.nocheconfy.argeus.ui.tema.Sonido
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Las pantallas. La cámara es el centro (sin barra de pestañas): lo demás se abre encima y vuelve con la flecha. */
sealed interface Ruta {
    val nivel: Int
    data object Visor : Ruta { override val nivel = 0 }
    data object Carrete : Ruta { override val nivel = 1 }
    data object Ajustes : Ruta { override val nivel = 1 }
    data object Repaso : Ruta { override val nivel = 2 }
    data object Papelera : Ruta { override val nivel = 2 }
    /** «Ordenar fotos»: las de la galería del móvil, una a una como cartas. */
    data object Ordenar : Ruta { override val nivel = 2 }
    /** Tus cámaras de antes en baldas: ordenarlas, ponerles nombre y esconder las que no uses. */
    data object Vitrina : Ruta { override val nivel = 1 }
    data class Foto(val id: String) : Ruta { override val nivel = 2 }
    data class Revelado(val id: String) : Ruta { override val nivel = 3 }
    data class Collage(val ids: List<String>) : Ruta { override val nivel = 2 }
}

sealed interface HojaAbierta {
    data object Guias : HojaAbierta
    data object Plan : HojaAbierta
    /** Los ajustes de una cámara de antes (su fecha, su flash, el papel…). */
    data class Camara(val id: String) : HojaAbierta
    /** Las ayudas de Pro: rejillas, cebras, enfoque resaltado y color falso. */
    data object Ayudas : HojaAbierta
}

@Stable
class Navegacion(inicio: List<Ruta>) {
    val pila = mutableStateListOf<Ruta>().apply { addAll(inicio.ifEmpty { listOf(Ruta.Visor) }) }
    var hoja by mutableStateOf<HojaAbierta?>(null)
    var aviso by mutableStateOf<Aviso?>(null)
    /** Lo que llega compartido de otra app: una foto para usarla de guía (la cámara real la recoge). */
    var mandos by mutableStateOf(false)

    val actual: Ruta get() = pila.last()
    val enVisor: Boolean get() = pila.size == 1

    fun ir(r: Ruta) { if (pila.last() != r) pila.add(r) }
    fun volver(): Boolean = if (pila.size > 1) { pila.removeAt(pila.lastIndex); true } else false
    fun alVisor() { while (pila.size > 1) pila.removeAt(pila.lastIndex) }
    /** Cambia la página de arriba por otra (de la foto a su revelado, por ejemplo, sin apilar). */
    fun cambiarA(r: Ruta) { if (pila.size > 1) pila[pila.lastIndex] = r else pila.add(r) }
    fun avisar(texto: String, accion: String? = null, alAccion: (() -> Unit)? = null) { aviso = Aviso(texto, accion, alAccion) }
}

/** Las preferencias que se tocan en Ajustes (la cuadrícula, el nivel…). */
data class Preferencias(
    val cuadricula: Boolean = true,
    val nivel: Boolean = true,
    val disparoSolo: Boolean = true,
    val espejo: Boolean = true,
    /** Qué rejilla sale con la cuadrícula puesta (tercios, áurea, 4 × 4…). */
    val rejilla: com.nocheconfy.argeus.logica.Rejilla = com.nocheconfy.argeus.logica.Rejilla.TERCIOS,
    /** Las ayudas de Pro: cebras, enfoque resaltado y color falso (solo se ven con los mandos abiertos). */
    val ayudas: com.nocheconfy.argeus.logica.Ayudas = com.nocheconfy.argeus.logica.Ayudas(),
    /** La corrección del nivel de este móvil (grados), de «Calibrar el nivel»; 0 = sin calibrar. */
    val calibracionNivel: Float = 0f,
)

/** Para que una foto «crezca» de su miniatura a la pantalla entera (transición de forma compartida). */
@OptIn(ExperimentalSharedTransitionApi::class)
class Compartido(val transicion: SharedTransitionScope, val visible: AnimatedVisibilityScope)

val LocalCompartido = compositionLocalOf<Compartido?> { null }

/** La imagen de la cámara (la de verdad, o la escena de la demostración). La pone MainActivity o las pruebas. */
val LocalImagenCamara = staticCompositionLocalOf<@Composable (Modifier, FloatArray) -> Unit> { { _, _ -> } }

@OptIn(ExperimentalSharedTransitionApi::class)
private val Crecer = BoundsTransform { _, _ -> spring(0.86f, 360f, Rect.VisibilityThreshold) }

/** Ancho máximo de una página (tabletas). */
val ANCHO_MAXIMO = 720.dp

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.compartido(clave: String, forma: Shape = RoundedCornerShape(14.dp)): Modifier {
    val c = LocalCompartido.current ?: return this
    if (LocalMenosMovimiento.current) return this
    return with(c.transicion) {
        this@compartido.sharedBounds(
            rememberSharedContentState(clave),
            c.visible,
            boundsTransform = Crecer,
            clipInOverlayDuringTransition = OverlayClip(forma),
        )
    }
}

/** Sin estado observable a propósito: solo lo lee la transición al cambiar de pantalla. */
private class Sentido(var tam: Int) {
    var adelante = true
    fun mirar(nuevo: Int) { if (nuevo != tam) { adelante = nuevo > tam; tam = nuevo } }
}

/** Todo lo que las pantallas necesitan. */
class Ambiente(
    val acc: Acciones,
    val nav: Navegacion,
    val prefs: () -> Preferencias,
    val ponerPrefs: (Preferencias) -> Unit,
    /** Elegir una foto de la galería para usarla de guía (la real abre el selector del sistema). */
    val elegirFotoGuia: () -> Unit,
    /** La galería del móvil, para «Ordenar fotos». */
    val galeria: Galeria = com.nocheconfy.argeus.ui.demo.GaleriaDemo(),
)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AppArgeus(
    acc: Acciones,
    nav: Navegacion = remember { Navegacion(listOf(Ruta.Visor)) },
    prefsIniciales: Preferencias = Preferencias(),
    alCambiarPrefs: (Preferencias) -> Unit = {},
    elegirFotoGuia: () -> Unit = {},
    galeria: Galeria? = null,
) {
    val sentidos = LocalSentidos.current
    val menos = LocalMenosMovimiento.current
    var prefs by remember { mutableStateOf(prefsIniciales) }
    val gal = galeria ?: remember { com.nocheconfy.argeus.ui.demo.GaleriaDemo() }
    val amb = remember(acc, nav, gal) { Ambiente(acc, nav, { prefs }, { prefs = it; alCambiarPrefs(it) }, elegirFotoGuia, gal) }
    val scope = rememberCoroutineScope()
    val densidad = LocalDensity.current

    // el gesto «atrás» predictivo: la página se encoge y deja ver la cámara de debajo
    val atras = remember { Animatable(0f) }
    var borde by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
    var arrastrada by remember { mutableStateOf<Ruta?>(null) }
    val sentido = remember { Sentido(nav.pila.size) }
    sentido.mirar(nav.pila.size)

    PredictiveBackHandler(enabled = nav.pila.size > 1 && nav.hoja == null) { progreso ->
        arrastrada = nav.actual
        try {
            progreso.collect { e ->
                borde = e.swipeEdge
                atras.snapTo(e.progress)
            }
            sentidos.oir(Sonido.Cerrar)
            nav.volver()
            scope.launch { delay(450); atras.snapTo(0f); arrastrada = null }
        } catch (e: CancellationException) {
            scope.launch { atras.animateTo(0f, Muelles.espacial()); arrastrada = null }
            throw e
        }
    }
    BackHandler(enabled = nav.hoja != null) { nav.hoja = null }
    BackHandler(enabled = nav.enVisor && nav.hoja == null && nav.mandos) { nav.mandos = false }

    Box(Modifier.fillMaxSize().background(Colores.Fondo)) {
        // la cámara siempre debajo: las páginas se abren encima
        PantallaVisor(amb, activa = nav.enVisor)

        SharedTransitionLayout(Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = nav.actual,
                transitionSpec = {
                    val foto = (initialState is Ruta.Carrete && targetState is Ruta.Foto) || (initialState is Ruta.Foto && targetState is Ruta.Carrete)
                    val sube = targetState is Ruta.Carrete && initialState is Ruta.Visor
                    val baja = initialState is Ruta.Carrete && targetState is Ruta.Visor
                    when {
                        menos -> fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        foto -> fadeIn(tween(220, 60)) togetherWith fadeOut(tween(200))
                        // el carrete sube desde la miniatura de abajo, como una hoja de contactos
                        sube -> (slideInVertically(Muelles.pantalla) { it / 3 } + fadeIn(tween(220))) togetherWith fadeOut(tween(160))
                        baja -> fadeIn(tween(0)) togetherWith (slideOutVertically(Muelles.pantalla) { it / 3 } + fadeOut(tween(200)))
                        sentido.adelante -> (slideInHorizontally(Muelles.pantalla) { it / 4 } + fadeIn(tween(230, 50)))
                            .togetherWith(slideOutHorizontally(Muelles.pantalla) { -it / 10 } + fadeOut(tween(150)) + scaleOut(tween(300), targetScale = 0.96f))
                        else -> (slideInHorizontally(Muelles.pantalla) { -it / 10 } + fadeIn(tween(230)) + scaleIn(Muelles.espacial(), initialScale = 0.96f))
                            .togetherWith(slideOutHorizontally(Muelles.pantalla) { it / 4 } + fadeOut(tween(170)))
                    }
                },
                contentKey = { it.toString() },
                label = "pantallas",
            ) { ruta ->
                if (ruta == Ruta.Visor) return@AnimatedContent
                val encoger = with(densidad) { 24.dp.toPx() }
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (ruta == arrastrada && atras.value > 0f) {
                                val p = atras.value
                                val e = 1f - 0.1f * p
                                scaleX = e; scaleY = e
                                translationX = (if (borde == BackEventCompat.EDGE_LEFT) 1f else -1f) * encoger * p
                                shape = RoundedCornerShape(32.dp * p)
                                clip = true
                            }
                        }
                        .background(Colores.Fondo)
                        .tapaLoDeDebajo(),
                ) {
                    CompositionLocalProvider(LocalCompartido provides Compartido(this@SharedTransitionLayout, this@AnimatedContent)) {
                        Box(Modifier.fillMaxSize().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = if (ruta is Ruta.Foto || ruta is Ruta.Revelado || ruta is Ruta.Collage) 4000.dp else ANCHO_MAXIMO)) {
                            when (ruta) {
                                Ruta.Visor -> {}
                                Ruta.Carrete -> PantallaCarrete(amb)
                                Ruta.Ajustes -> PantallaAjustes(amb)
                                Ruta.Repaso -> PantallaRepaso(amb)
                                Ruta.Papelera -> PantallaPapelera(amb)
                                Ruta.Ordenar -> PantallaOrdenar(amb)
                                Ruta.Vitrina -> com.nocheconfy.argeus.ui.aparatos.PantallaVitrina(amb)
                                is Ruta.Foto -> PantallaFoto(amb, ruta.id)
                                is Ruta.Revelado -> PantallaRevelado(amb, ruta.id)
                                is Ruta.Collage -> PantallaCollage(amb, ruta.ids)
                            }
                        }
                    }
                }
            }
        }

        val hoja = nav.hoja
        var ultimaHoja by remember { mutableStateOf(hoja) }
        if (hoja != null) ultimaHoja = hoja
        Hoja(hoja != null, alCerrar = { nav.hoja = null }) {
            when (val h = ultimaHoja) {
                HojaAbierta.Guias -> HojaGuias(amb)
                HojaAbierta.Plan -> HojaPlan(amb)
                is HojaAbierta.Camara -> HojaCamara(amb, h.id)
                HojaAbierta.Ayudas -> HojaAyudas(amb)
                null -> {}
            }
        }
        AvisoAbajo(nav.aviso) { nav.aviso = null }
    }

    // un error de la cámara sale como aviso (y se limpia)
    val e by acc.estado.collectAsState()
    LaunchedEffect(e.error) {
        e.error?.let { nav.avisar(it); sentidos.oir(Sonido.Error); acc.limpiarError() }
    }
}
