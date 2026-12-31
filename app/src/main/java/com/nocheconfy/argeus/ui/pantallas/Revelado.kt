package com.nocheconfy.argeus.ui.pantallas

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.nocheconfy.argeus.integracion.ElysiumFotos
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nocheconfy.argeus.logica.Efectos
import com.nocheconfy.argeus.logica.Historial
import com.nocheconfy.argeus.logica.Marco
import com.nocheconfy.argeus.logica.Pelicula
import com.nocheconfy.argeus.logica.Proporcion
import com.nocheconfy.argeus.logica.Revelado
import com.nocheconfy.argeus.logica.Toma
import com.nocheconfy.argeus.revelado.Revelar
import com.nocheconfy.argeus.ui.Ambiente
import com.nocheconfy.argeus.ui.piezas.BotonRedondo
import com.nocheconfy.argeus.ui.piezas.Deslizador
import com.nocheconfy.argeus.ui.piezas.Etiqueta
import com.nocheconfy.argeus.ui.piezas.PildoraOscura
import com.nocheconfy.argeus.ui.piezas.FotoDe
import com.nocheconfy.argeus.ui.piezas.FotoQueSeQueda
import com.nocheconfy.argeus.ui.piezas.Pildora
import com.nocheconfy.argeus.ui.tema.Colores
import com.nocheconfy.argeus.ui.tema.Haptica
import com.nocheconfy.argeus.ui.tema.Icono
import com.nocheconfy.argeus.ui.tema.Iconos
import com.nocheconfy.argeus.ui.tema.LocalSentidos
import com.nocheconfy.argeus.ui.tema.Muelles
import com.nocheconfy.argeus.ui.tema.Sonido
import com.nocheconfy.argeus.ui.tema.fuerte
import com.nocheconfy.argeus.ui.tema.pulsable
import com.nocheconfy.argeus.ui.tema.texto
import com.nocheconfy.argeus.ui.tema.titulo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Las herramientas del revelado, en el orden de la fila. */
enum class Herramienta(val nombre: String) { PELICULA("Película"), LUZ("Luz"), COLOR("Color"), EFECTOS("Efectos"), MARCO("Marco"), RECORTE("Recorte") }

/** Los marcos que se pueden elegir (con su nombre). */
val MARCOS: List<Pair<String, Marco>> = listOf(
    "Ninguno" to Marco.Ninguno,
    "Borde blanco" to Marco.Borde(true),
    "Borde negro" to Marco.Borde(false),
    "Instantánea" to Marco.Instantanea(),
    "Ficha" to Marco.Ficha(),
    "Ficha oscura" to Marco.Ficha(oscura = true),
    "Fecha" to Marco.Fecha,
    "Vídeo" to Marco.Cinta,
    "Despegable" to Marco.Despegable(),
    "Instantánea crema" to Marco.Instantanea(papel = Marco.PAPELES[1].second),
    "Instantánea negra" to Marco.Instantanea(papel = Marco.PAPELES[2].second),
    "Cine" to Marco.Cine,
)

/**
 * El revelado de una foto: arriba la foto (mantén pulsado para ver el original), abajo las herramientas.
 * Cada cambio se ve al momento y se guarda solo; deshacer y rehacer van por pasos. «Guardar» la revela entera y la
 * deja en la galería (Imágenes/Argeus); el original no se toca nunca.
 */
@Composable
fun PantallaRevelado(amb: Ambiente, id: String) {
    val acc = amb.acc
    val nav = amb.nav
    val sentidos = LocalSentidos.current
    val vista = LocalView.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val tomas by acc.tomas.collectAsState()
    val t = tomas.firstOrNull { it.id == id }
    if (t == null) { LaunchedEffect(Unit) { nav.volver() }; return }
    val historial = remember(id) { Historial(t.revelado) }
    var r by remember(id) { mutableStateOf(t.revelado) }
    var version by remember { mutableIntStateOf(0) }
    var herramienta by remember { mutableStateOf(Herramienta.PELICULA) }
    var original by remember { mutableStateOf(false) }
    var guardando by remember { mutableStateOf(false) }

    // lo que se ve, un poco después de tocar (que arrastrar un deslizador no pida cien revelados)
    var vistoR by remember(id) { mutableStateOf(r) }
    LaunchedEffect(r) { delay(60); vistoR = r }
    // el paso para deshacer y el guardado, cuando paras de tocar
    LaunchedEffect(r) {
        delay(450)
        historial.poner(r); version++
        acc.revelado(id, r)
    }
    fun cambiar(n: Revelado) { r = n }
    fun deshacer() { if (historial.puedeDeshacer) { r = historial.deshacer(); vistoR = r; version++; acc.revelado(id, r) } }
    fun rehacer() { if (historial.puedeRehacer) { r = historial.rehacer(); vistoR = r; version++; acc.revelado(id, r) } }

    Column(Modifier.fillMaxSize().background(Colores.Fondo).statusBarsPadding().navigationBarsPadding()) {
        // ---------------------------------------------------------------- arriba
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BotonRedondo(Iconos.atras, "Volver", sonido = Sonido.Cerrar) { nav.volver() }
            Spacer(Modifier.width(8.dp))
            val puedeAtras = version >= 0 && historial.puedeDeshacer
            val puedeAdelante = version >= 0 && historial.puedeRehacer
            BotonRedondo(Iconos.deshacer, "Deshacer", fondo = Colores.Panel2, tinta = if (puedeAtras) Colores.Tinta else Colores.Apagado, sonido = if (puedeAtras) Sonido.Toque else null) { deshacer() }
            Spacer(Modifier.width(8.dp))
            BotonRedondo(Iconos.rehacer, "Rehacer", fondo = Colores.Panel2, tinta = if (puedeAdelante) Colores.Tinta else Colores.Apagado, sonido = if (puedeAdelante) Sonido.Toque else null) { rehacer() }
            Spacer(Modifier.weight(1f))
            Pildora(if (guardando) "Guardando…" else "Guardar", alto = 44.dp, icono = Iconos.descargar, habilitado = !guardando, sonido = null) {
                guardando = true
                scope.launch {
                    acc.revelado(id, r)
                    val error = acc.exportar(id)
                    guardando = false
                    if (error == null) {
                        sentidos.oir(Sonido.Revelar); sentidos.sentir(Haptica.Confirmar, vista)
                        // con Elysium instalado y el envío apagado, se ofrece una sola vez (y esta va también)
                        if (ElysiumFotos.ofrecerUnaVez(ctx)) nav.avisar("Guardada en tu galería · también puede ir a tu PC", "Activar") {
                            ElysiumFotos.ponerAuto(ctx, true)
                            scope.launch { acc.mandarAlPc(id)?.let { nav.avisar(it) } }
                        }
                        else nav.avisar("Guardada en tu galería (Imágenes/Argeus)")
                    }
                    else { sentidos.oir(Sonido.Error); nav.avisar(error) }
                }
            }
        }

        // ---------------------------------------------------------------- la foto
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .semantics { contentDescription = "La foto revelada"; stateDescription = if (original) "Viendo el original" else "Con el revelado" }
                .pointerInput(Unit) {
                    // mantener pulsado: el original
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        val largo = scope.launch { delay(220); original = true; sentidos.sentir(Haptica.Toque, vista) }
                        waitForUpOrCancellation()
                        largo.cancel()
                        original = false
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            val sinRevelar = remember(vistoR.recorte, vistoR.giro) { Revelado(recorte = vistoR.recorte, giro = vistoR.giro) }
            var ultima by remember { mutableStateOf<ImageBitmap?>(null) }
            if (original) FotoDe(acc, t, Modifier.fillMaxSize(), sinRevelar, lado = 900, escala = ContentScale.Fit)
            else if (vistoR.marco == Marco.Ninguno) FotoQueSeQueda(acc, t, vistoR, 900, Modifier.fillMaxSize()) { ultima = it }
            else {
                // con marco: la foto revelada, metida en su marco (como saldrá en la galería)
                FotoQueSeQueda(acc, t, vistoR, 900, Modifier.size(1.dp)) { ultima = it }
                val enMarco by produceState<ImageBitmap?>(null, ultima, vistoR.marco) {
                    val base = ultima ?: return@produceState
                    value = withContext(Dispatchers.Default) { Revelar.enMarco(ctx, base.asAndroidBitmap(), vistoR, t.datos.copy(pelicula = Pelicula.porId(vistoR.pelicula).nombre)).asImageBitmap() }
                }
                enMarco?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            }
            androidx.compose.animation.AnimatedVisibility(original, Modifier.align(Alignment.TopCenter).padding(top = 10.dp), enter = fadeIn(tween(120)), exit = fadeOut(tween(160))) {
                Etiqueta("Original", fondo = Colores.Velo)
            }
        }

        // ---------------------------------------------------------------- herramientas
        Spacer(Modifier.height(10.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(Herramienta.entries) { h ->
                val sel = h == herramienta
                val fondo by animateColorAsState(if (sel) Colores.Iris else Colores.Panel, Muelles.efecto(), label = "f")
                val tinta = if (sel) Colores.SobreIris else Colores.Tinta2
                Row(
                    Modifier
                        .pulsable(Sonido.Toque, Haptica.Tic, etiqueta = h.nombre) { herramienta = h }
                        .clip(CircleShape).background(fondo)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .semantics(mergeDescendants = true) { stateDescription = if (sel) "Abierta" else "" },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icono(
                        when (h) {
                            Herramienta.PELICULA -> Iconos.pelicula; Herramienta.LUZ -> Iconos.luz; Herramienta.COLOR -> Iconos.color
                            Herramienta.EFECTOS -> Iconos.grano; Herramienta.MARCO -> Iconos.marco; Herramienta.RECORTE -> Iconos.recortar
                        },
                        tinta, tam = 18.dp,
                    )
                    Spacer(Modifier.width(6.dp))
                    BasicText(h.nombre, style = fuerte(14.sp, tinta))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        AnimatedContent(
            herramienta,
            Modifier.fillMaxWidth().height(236.dp),
            transitionSpec = {
                val d = if (targetState.ordinal > initialState.ordinal) 1 else -1
                (slideInHorizontally(Muelles.espacial()) { d * it / 6 } + fadeIn(tween(180, 40))) togetherWith (slideOutHorizontally(tween(160)) { -d * it / 8 } + fadeOut(tween(120)))
            },
            label = "herramienta",
        ) { h ->
            when (h) {
                Herramienta.PELICULA -> PanelPelicula(amb, t, r) { cambiar(it) }
                Herramienta.LUZ -> PanelDeslizadores(
                    listOf(
                        Triple("Exposición", r.ajustes.exposicion, -3f..3f) to { v: Float -> r.copy(ajustes = r.ajustes.copy(exposicion = v)) },
                        Triple("Contraste", r.ajustes.contraste, -1f..1f) to { v: Float -> r.copy(ajustes = r.ajustes.copy(contraste = v)) },
                        Triple("Luces", r.ajustes.luces, -1f..1f) to { v: Float -> r.copy(ajustes = r.ajustes.copy(luces = v)) },
                        Triple("Sombras", r.ajustes.sombras, -1f..1f) to { v: Float -> r.copy(ajustes = r.ajustes.copy(sombras = v)) },
                        Triple("Blancos", r.ajustes.blancos, -1f..1f) to { v: Float -> r.copy(ajustes = r.ajustes.copy(blancos = v)) },
                        Triple("Negros", r.ajustes.negros, -1f..1f) to { v: Float -> r.copy(ajustes = r.ajustes.copy(negros = v)) },
                    ),
                ) { cambiar(it) }
                Herramienta.COLOR -> PanelDeslizadores(
                    listOf(
                        Triple("Temperatura", r.ajustes.temperatura, -1f..1f) to { v: Float -> r.copy(ajustes = r.ajustes.copy(temperatura = v)) },
                        Triple("Matiz", r.ajustes.matiz, -1f..1f) to { v: Float -> r.copy(ajustes = r.ajustes.copy(matiz = v)) },
                        Triple("Saturación", r.ajustes.saturacion, -1f..1f) to { v: Float -> r.copy(ajustes = r.ajustes.copy(saturacion = v)) },
                        Triple("Intensidad", r.ajustes.intensidad, -1f..1f) to { v: Float -> r.copy(ajustes = r.ajustes.copy(intensidad = v)) },
                        Triple("Desvanecido", r.ajustes.desvanecido, 0f..1f) to { v: Float -> r.copy(ajustes = r.ajustes.copy(desvanecido = v)) },
                    ),
                ) { cambiar(it) }
                Herramienta.EFECTOS -> {
                    val e = r.efectosFinales()
                    fun con(f: (Efectos) -> Efectos) = r.copy(efectos = f(e))
                    PanelDeslizadores(
                        listOf(
                            Triple("Grano", e.grano, 0f..1f) to { v: Float -> con { it.copy(grano = v) } },
                            Triple("Halación", e.halacion, 0f..1f) to { v: Float -> con { it.copy(halacion = v) } },
                            Triple("Viñeta", e.vineta, -1f..1f) to { v: Float -> con { it.copy(vineta = v) } },
                            Triple("Fugas de luz", e.fugas, 0f..1f) to { v: Float -> con { it.copy(fugas = v) } },
                            Triple("Polvo", e.polvo, 0f..1f) to { v: Float -> con { it.copy(polvo = v) } },
                            Triple("Sensor CCD", e.ccd, 0f..1f) to { v: Float -> con { it.copy(ccd = v) } },
                            Triple("Flash duro", e.destello, 0f..1f) to { v: Float -> con { it.copy(destello = v) } },
                            Triple("Aberración", e.aberracion, 0f..1f) to { v: Float -> con { it.copy(aberracion = v) } },
                            Triple("Bruma", e.bruma, 0f..1f) to { v: Float -> con { it.copy(bruma = v) } },
                        ),
                    ) { cambiar(it) }
                }
                Herramienta.MARCO -> PanelMarco(r) { cambiar(it) }
                Herramienta.RECORTE -> PanelRecorte(t, r) { cambiar(it) }
            }
        }
    }
}

/** Las películas con ESTA foto revelada en cada una, y la intensidad. */
@Composable
private fun PanelPelicula(amb: Ambiente, t: Toma, r: Revelado, alCambiar: (Revelado) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(Pelicula.TODAS + Pelicula.CAMARAS, key = { _, p -> p.id }) { _, p ->
                val sel = p.id == r.pelicula
                val borde by animateColorAsState(if (sel) Colores.Iris else Colores.Fondo, Muelles.efecto(), label = "b")
                Column(
                    Modifier
                        .width(84.dp)
                        .pulsable(Sonido.Look, Haptica.Tic, etiqueta = "Revelar con ${p.nombre}") {
                            if (!sel) {
                                // una cámara trae su marco; al dejarla, se va su marco (si no lo habías cambiado tú)
                                val antes = Pelicula.porId(r.pelicula)
                                val marco = p.marco ?: if (antes.marco != null && antes.marco == r.marco) com.nocheconfy.argeus.logica.Marco.Ninguno else r.marco
                                alCambiar(r.copy(pelicula = p.id, efectos = null, intensidad = 1f, marco = marco))
                            }
                        }
                        .semantics(mergeDescendants = true) { stateDescription = if (sel) "Elegida" else "" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(84.dp, 112.dp).clip(RoundedCornerShape(16.dp)).background(borde).padding(3.dp).clip(RoundedCornerShape(13.dp))) {
                        FotoDe(amb.acc, t, Modifier.fillMaxSize(), Revelado(pelicula = p.id, recorte = r.recorte, giro = r.giro), lado = 200)
                    }
                    Spacer(Modifier.height(6.dp))
                    BasicText(p.nombre, style = fuerte(12.sp, if (sel) Colores.Iris else Colores.Tinta2), maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        val peli = Pelicula.porId(r.pelicula)
        Column(Modifier.padding(horizontal = 20.dp)) {
            AnimatedContent(peli.descripcion, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "d") { d ->
                BasicText(d, style = texto(13.sp, Colores.Gris), maxLines = 2)
            }
            if (peli != Pelicula.NATURAL) Deslizador("Intensidad", r.intensidad, rango = 0f..1.5f, cero = 1f, texto = { "${(it * 100).roundToInt()} %" }) { v -> alCambiar(r.copy(intensidad = v)) }
        }
    }
}

@Composable
private fun PanelDeslizadores(mandos: List<Pair<Triple<String, Float, ClosedFloatingPointRange<Float>>, (Float) -> Revelado>>, alCambiar: (Revelado) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        for ((d, f) in mandos) {
            val (nombre, valor, rango) = d
            val texto: (Float) -> String = if (nombre == "Exposición") { v -> (if (v > 0.005f) "+" else if (v < -0.005f) "−" else "") + String.format(Locale.forLanguageTag("es"), "%.1f", abs(v)) } else { v -> (if (v > 0.005f) "+" else if (v < -0.005f) "−" else "") + (abs(v) * 100).roundToInt() }
            Deslizador(nombre, valor, rango = rango, texto = texto) { v -> alCambiar(f(v)) }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun PanelMarco(r: Revelado, alCambiar: (Revelado) -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        BasicText("El marco sale en la foto guardada; el original no cambia.", style = texto(13.sp, Colores.Gris))
        Spacer(Modifier.height(12.dp))
        MARCOS.chunked(2).forEach { fila ->
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                fila.forEach { (nombre, m) ->
                    val sel = r.marco == m
                    val fondo by animateColorAsState(if (sel) Colores.Iris else Colores.Panel, Muelles.efecto(), label = "f")
                    BasicText(
                        nombre,
                        Modifier
                            .weight(1f)
                            .pulsable(Sonido.Toque, Haptica.Tic, etiqueta = "Marco: $nombre") { alCambiar(r.copy(marco = m)) }
                            .clip(RoundedCornerShape(16.dp)).background(fondo)
                            .padding(horizontal = 14.dp, vertical = 11.dp)
                            .semantics { stateDescription = if (sel) "Puesto" else "" },
                        style = fuerte(14.sp, if (sel) Colores.SobreIris else Colores.Tinta),
                    )
                }
            }
        }
    }
}

@Composable
private fun PanelRecorte(t: Toma, r: Revelado, alCambiar: (Revelado) -> Unit) {
    val w = if (t.ancho > 0) t.ancho else 3000
    val h = if (t.alto > 0) t.alto else 4000
    val opciones: List<Pair<String, Proporcion?>> = listOf("Original" to null) + Proporcion.entries.map { it.nombre to it }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(opciones) { (nombre, p) ->
                val rec = p?.maximo(w, h)
                val sel = r.recorte == rec
                val fondo by animateColorAsState(if (sel) Colores.Iris else Colores.Panel, Muelles.efecto(), label = "f")
                BasicText(
                    nombre,
                    Modifier
                        .pulsable(Sonido.Toque, Haptica.Tic, etiqueta = "Recortar a $nombre") { alCambiar(r.copy(recorte = rec)) }
                        .clip(CircleShape).background(fondo)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .semantics { stateDescription = if (sel) "Elegido" else "" },
                    style = fuerte(14.sp, if (sel) Colores.SobreIris else Colores.Tinta),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Deslizador(
            "Enderezar", r.giro, rango = -15f..15f,
            texto = { v -> (if (v > 0.05f) "+" else if (v < -0.05f) "−" else "") + String.format(Locale.forLanguageTag("es"), "%.1f°", abs(v)) },
        ) { v -> alCambiar(r.copy(giro = (v * 2).roundToInt() / 2f)) }
        Spacer(Modifier.height(6.dp))
        BasicText("Toca dos veces la barra para dejarla recta.", style = texto(12.sp, Colores.Gris2))
        // lo torcido que estaba el móvil al disparar (lo midió el nivel en ese momento): enderezar con un toque
        val torcida = t.datos.inclinacion?.takeIf { abs(it) >= 0.3f && abs(it) <= 15f }
        if (torcida != null) {
            val giro = (-torcida * 2).roundToInt() / 2f
            Spacer(Modifier.height(12.dp))
            PildoraOscura(
                "Enderezar como estaba el móvil (" + String.format(Locale.forLanguageTag("es"), "%.1f°", abs(torcida)) + ")",
                Modifier.fillMaxWidth(), icono = Iconos.nivel, alto = 44.dp, habilitado = r.giro != giro,
            ) { alCambiar(r.copy(giro = giro)) }
        }
    }
}

