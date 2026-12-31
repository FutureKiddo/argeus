package com.nocheconfy.argeus.ui.pantallas

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nocheconfy.argeus.logica.Pelicula
import com.nocheconfy.argeus.logica.Toma
import com.nocheconfy.argeus.integracion.ElysiumFotos
import com.nocheconfy.argeus.ui.Ambiente
import com.nocheconfy.argeus.ui.Ruta
import com.nocheconfy.argeus.ui.rememberElysium
import com.nocheconfy.argeus.ui.Textos
import com.nocheconfy.argeus.ui.compartido
import com.nocheconfy.argeus.ui.piezas.BotonRedondo
import com.nocheconfy.argeus.ui.piezas.FotoDe
import com.nocheconfy.argeus.ui.piezas.Pildora
import com.nocheconfy.argeus.ui.piezas.PildoraOscura
import com.nocheconfy.argeus.ui.tema.Colores
import com.nocheconfy.argeus.ui.tema.Haptica
import com.nocheconfy.argeus.ui.tema.Iconos
import com.nocheconfy.argeus.ui.tema.LocalSentidos
import com.nocheconfy.argeus.ui.tema.Muelles
import com.nocheconfy.argeus.ui.tema.Sonido
import com.nocheconfy.argeus.ui.tema.fuerte
import com.nocheconfy.argeus.ui.tema.texto
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Una foto en grande: se pasa de lado a la siguiente, se amplía con dos dedos o tocando dos veces y se cierra
 * arrastrándola hacia abajo (el fondo se va aclarando y deja ver el carrete).
 */
@Composable
fun PantallaFoto(amb: Ambiente, id: String) {
    val acc = amb.acc
    val nav = amb.nav
    val sentidos = LocalSentidos.current
    val context = LocalContext.current
    val elysium = rememberElysium()
    val tomas by acc.tomas.collectAsState()
    val vivas = remember(tomas) { tomas.filter { it.estado != Toma.Estado.DESCARTADA } }
    if (vivas.isEmpty()) { LaunchedEffect(Unit) { nav.volver() }; return }
    val inicio = remember { vivas.indexOfFirst { it.id == id }.coerceAtLeast(0) }
    val paginas = rememberPagerState(inicio) { vivas.size }
    val actual = vivas.getOrNull(paginas.currentPage.coerceIn(0, vivas.size - 1))
    val bajar = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val densidad = LocalDensity.current
    var interfaz by remember { mutableStateOf(true) }
    val cerrarEn = with(densidad) { 140.dp.toPx() }
    val fondo = (1f - abs(bajar.value) / (cerrarEn * 2.2f)).coerceIn(0f, 1f)

    Box(Modifier.fillMaxSize().background(Colores.Fondo.copy(alpha = fondo))) {
        HorizontalPager(
            paginas,
            Modifier.fillMaxSize(),
            key = { vivas[it].id },
            pageSpacing = 16.dp,
        ) { p ->
            val t = vivas[p]
            val zoom = remember { Animatable(1f) }
            val mover = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(t.id) {
                        detectTapGestures(
                            onTap = { interfaz = !interfaz },
                            onDoubleTap = { o ->
                                scope.launch {
                                    if (zoom.value > 1.05f) { launch { zoom.animateTo(1f, Muelles.espacial()) }; mover.animateTo(Offset.Zero, Muelles.espacial()) }
                                    else {
                                        val c = Offset(size.width / 2f, size.height / 2f)
                                        launch { zoom.animateTo(2.4f, Muelles.espacial()) }
                                        mover.animateTo((c - o) * 1.4f, Muelles.espacial())
                                    }
                                }
                            },
                        )
                    }
                    .pointerInput(t.id) {
                        detectTransformGestures(panZoomLock = true) { _, pan, z, _ ->
                            if (z != 1f || zoom.value > 1.01f) scope.launch {
                                zoom.snapTo((zoom.value * z).coerceIn(1f, 5f))
                                mover.snapTo(if (zoom.value <= 1.01f) Offset.Zero else mover.value + pan)
                            }
                        }
                    }
                    .pointerInput(t.id) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                scope.launch {
                                    if (abs(bajar.value) > cerrarEn) { sentidos.oir(Sonido.Cerrar); nav.volver() }
                                    else bajar.animateTo(0f, Muelles.espacial())
                                }
                            },
                        ) { cambio, d ->
                            if (zoom.value <= 1.01f) { cambio.consume(); scope.launch { bajar.snapTo(bajar.value + d) } }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                val forma = RoundedCornerShape((abs(bajar.value) / 12f).coerceAtMost(28f).dp)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            val s = zoom.value * (1f - (abs(bajar.value) / (cerrarEn * 6f)).coerceAtMost(0.3f))
                            scaleX = s; scaleY = s
                            translationX = mover.value.x
                            translationY = mover.value.y + if (p == paginas.currentPage) bajar.value else 0f
                        }
                        .compartido("foto-${t.id}", forma),
                ) {
                    // primero la miniatura (ya revelada en el carrete) y encima la grande cuando esté
                    val proporcion = if (t.alto > 0 && t.ancho > 0) t.ancho.toFloat() / t.alto else 0.75f
                    Box(Modifier.fillMaxWidth().aspectoDe(proporcion)) {
                        FotoDe(acc, t, Modifier.fillMaxSize(), lado = 320, escala = ContentScale.Fit)
                        FotoDe(acc, t, Modifier.fillMaxSize(), lado = 1440, escala = ContentScale.Fit, descripcion = "Foto de ${Textos.cuando(t, acc.hoy(), acc.zona)}")
                    }
                }
            }
        }

        // arriba: volver, cuándo y la estrella
        AnimatedVisibility(interfaz && actual != null, Modifier.align(Alignment.TopCenter), enter = fadeIn(tween(180)), exit = fadeOut(tween(160))) {
            val t = actual ?: return@AnimatedVisibility
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                BotonRedondo(Iconos.atras, "Volver", fondo = Colores.Velo, sonido = Sonido.Cerrar) { nav.volver() }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    BasicText(Textos.cuando(t, acc.hoy(), acc.zona), style = fuerte(15.sp))
                    BasicText("${paginas.currentPage + 1} de ${vivas.size}", style = texto(12.sp, Colores.Gris))
                }
                BotonRedondo(
                    Iconos.estrella, if (t.favorita) "Quitar de favoritas" else "Marcar como favorita",
                    fondo = if (t.favorita) Colores.Iris else Colores.Velo, tinta = if (t.favorita) Colores.SobreIris else Colores.Tinta,
                    sonido = if (t.favorita) Sonido.Toque else Sonido.Guardar, haptica = Haptica.Confirmar,
                ) { acc.favorita(t.id, !t.favorita) }
            }
        }
        // abajo: los datos de la toma, revelar y papelera
        AnimatedVisibility(interfaz && actual != null, Modifier.align(Alignment.BottomCenter), enter = fadeIn(tween(180)), exit = fadeOut(tween(160))) {
            val t = actual ?: return@AnimatedVisibility
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val peli = Pelicula.porId(t.revelado.pelicula)
                val ficha = listOf(peli.nombre.takeIf { peli != Pelicula.NATURAL }, t.datos.ficha().ifEmpty { null }).filterNotNull().joinToString(" · ")
                if (ficha.isNotEmpty()) BasicText(ficha, style = texto(13.sp, Colores.Tinta2).copy(textAlign = TextAlign.Center))
                // «Mandar al PC» (solo con Elysium Móvil, y su firma): cómo va lo dice Elysium, que contesta a
                // ReceptorFotosElysium. Si Elysium dice que no tiene PC enlazado, el botón lleva a enlazarlo.
                if (elysium.instalado) {
                    var estadoPc by remember(t.id) { mutableStateOf(ElysiumFotos.estado(context, t.id)) }
                    var enviando by remember(t.id) { mutableStateOf(false) }
                    DisposableEffect(t.id) {
                        val dejar = ElysiumFotos.escuchar(context) { estadoPc = ElysiumFotos.estado(context, t.id) }
                        onDispose { dejar() }
                    }
                    val e = estadoPc
                    val arreglo = e?.pantalla ?: "enlazar".takeIf { elysium.faltaEnlazar && e != ElysiumFotos.Estado.EN_EL_PC }
                    Spacer(Modifier.height(10.dp))
                    PildoraOscura(
                        when {
                            enviando -> "Preparando la foto…"
                            e == ElysiumFotos.Estado.EN_EL_PC -> "En el PC"
                            arreglo == "enlazar" -> "Enlaza tu PC"
                            arreglo != null -> "Abrir Elysium"
                            else -> "Mandar al PC"
                        },
                        Modifier.fillMaxWidth(),
                        icono = if (e == ElysiumFotos.Estado.EN_EL_PC) Iconos.hecho else Iconos.compartir,
                        // «En el PC» se puede volver a pulsar: si se borró del PC, Elysium la repone (si sigue allí, no manda nada)
                        habilitado = !enviando,
                    ) {
                        if (arreglo != null) {
                            if (!ElysiumFotos.abrir(context, arreglo)) nav.avisar("No se ha podido abrir Elysium")
                            return@PildoraOscura
                        }
                        val yaEstaba = e == ElysiumFotos.Estado.EN_EL_PC
                        enviando = true
                        scope.launch {
                            val error = acc.mandarAlPc(t.id)
                            enviando = false
                            if (error != null) { sentidos.oir(Sonido.Error); nav.avisar(error) }
                            else {
                                estadoPc = ElysiumFotos.estado(context, t.id) ?: ElysiumFotos.Estado.EN_COLA
                                nav.avisar(if (yaEstaba) "Elysium mirará si sigue en tu PC y, si no, la repone" else "Pasada a Elysium: irá a tu PC")
                            }
                        }
                    }
                    val linea = when {
                        e == ElysiumFotos.Estado.EN_EL_PC -> "Si la borras del PC, tócalo para mandarla otra vez"
                        arreglo == "enlazar" -> ElysiumFotos.Estado.SIN_PC.texto
                        else -> e?.texto?.takeIf { it.isNotEmpty() }
                    }
                    if (linea != null) {
                        Spacer(Modifier.height(6.dp))
                        BasicText(linea, style = texto(13.sp, Colores.Gris).copy(textAlign = TextAlign.Center))
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PildoraOscura("Papelera", Modifier.weight(1f), icono = Iconos.papelera, sonido = Sonido.Pasar, haptica = Haptica.Rechazar) {
                        val antes = t.estado
                        acc.decidir(t.id, Toma.Estado.DESCARTADA)
                        nav.avisar("Movida a la papelera", "Deshacer") { acc.decidir(t.id, if (antes == Toma.Estado.NUEVA) Toma.Estado.NUEVA else Toma.Estado.GUARDADA) }
                        if (vivas.size <= 1) nav.volver()
                    }
                    Pildora("Revelar", Modifier.weight(1.4f), icono = Iconos.pelicula, alto = 52.dp) { nav.ir(Ruta.Revelado(t.id)) }
                }
            }
        }
    }
}

/** Alto según la proporción de la foto (ancho / alto). */
private fun Modifier.aspectoDe(proporcion: Float) = this.aspectRatio(proporcion.coerceIn(0.3f, 3f))
