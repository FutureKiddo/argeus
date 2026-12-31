package com.nocheconfy.argeus.ui.pantallas

import android.app.Activity
import android.content.IntentSender
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nocheconfy.argeus.logica.Carpetas
import com.nocheconfy.argeus.logica.Destino
import com.nocheconfy.argeus.logica.FotoGaleria
import com.nocheconfy.argeus.logica.Monton
import com.nocheconfy.argeus.logica.Pistas
import com.nocheconfy.argeus.logica.Sugerencia
import com.nocheconfy.argeus.logica.Sugerencias
import com.nocheconfy.argeus.ui.Ambiente
import com.nocheconfy.argeus.ui.Galeria
import com.nocheconfy.argeus.ui.Textos
import com.nocheconfy.argeus.ui.piezas.BotonRedondo
import com.nocheconfy.argeus.ui.piezas.Interruptor
import com.nocheconfy.argeus.ui.piezas.Pildora
import com.nocheconfy.argeus.ui.piezas.PildoraOscura
import com.nocheconfy.argeus.ui.piezas.Recuerdo
import com.nocheconfy.argeus.ui.piezas.panel
import com.nocheconfy.argeus.ui.tema.Colores
import com.nocheconfy.argeus.ui.tema.Contador
import com.nocheconfy.argeus.ui.tema.Curvas
import com.nocheconfy.argeus.ui.tema.Haptica
import com.nocheconfy.argeus.ui.tema.Icono
import com.nocheconfy.argeus.ui.tema.Iconos
import com.nocheconfy.argeus.ui.tema.LocalSentidos
import com.nocheconfy.argeus.ui.tema.Muelles
import com.nocheconfy.argeus.ui.tema.Sonido
import com.nocheconfy.argeus.ui.tema.cifras
import com.nocheconfy.argeus.ui.tema.fuerte
import com.nocheconfy.argeus.ui.tema.pulsable
import com.nocheconfy.argeus.ui.tema.texto
import com.nocheconfy.argeus.ui.tema.titulo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ln

/** Hacia dónde se fue una carta (para que «Deshacer» la traiga desde ahí). */
private enum class Lado { DERECHA, IZQUIERDA, ARRIBA }

/** Lo que hace deslizar a la derecha: quedársela donde está, a la carpeta que sugiere Argeus o a una elegida. */
private sealed interface Eleccion {
    data object Dejar : Eleccion
    data object Sugerida : Eleccion
    data class En(val nombre: String) : Eleccion
}

/**
 * «Ordenar fotos»: las fotos de la galería del móvil, una a una como cartas. A la derecha te la quedas (y va a la
 * carpeta elegida abajo), arriba a tu carpeta favorita y a la izquierda a la papelera del móvil. Nada se toca hasta
 * «Aplicar», que lo hace todo junto con un aviso del sistema por tanda. «Deshacer» trae la última de vuelta.
 */
@Composable
fun PantallaOrdenar(amb: Ambiente) {
    val g = amb.galeria
    var acceso by remember { mutableStateOf(g.acceso()) }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { acceso = g.acceso() }
    // al volver de los ajustes del móvil (o de elegir más fotos) se mira otra vez
    val dueno = LocalLifecycleOwner.current
    DisposableEffect(dueno) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) acceso = g.acceso() }
        dueno.lifecycle.addObserver(o)
        onDispose { dueno.lifecycle.removeObserver(o) }
    }
    when (acceso) {
        Galeria.Acceso.TODO, Galeria.Acceso.ALGUNAS -> Ordenando(amb, algunas = acceso == Galeria.Acceso.ALGUNAS) { pedir.launch(g.permisos.toTypedArray()) }
        Galeria.Acceso.NO, Galeria.Acceso.ANTIGUO -> SinPermiso(amb, antiguo = acceso == Galeria.Acceso.ANTIGUO) { pedir.launch(g.permisos.toTypedArray()) }
    }
}

@Composable
private fun SinPermiso(amb: Ambiente, antiguo: Boolean, pedir: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(rellenoPagina())) {
        Cabecera(amb)
        Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(96.dp).clip(CircleShape).background(Colores.Panel2), contentAlignment = Alignment.Center) { Icono(Iconos.ordenar, Colores.Iris, tam = 40.dp) }
            Spacer(Modifier.height(22.dp))
            BasicText("Ordena las fotos de tu móvil", Modifier.semantics { heading() }, style = titulo(30.sp).copy(textAlign = TextAlign.Center))
            Spacer(Modifier.height(10.dp))
            BasicText(
                if (antiguo) "Esto necesita Android 11 o más: el tuyo no deja mandar fotos a la papelera ni moverlas de carpeta desde otra app."
                else "Una a una, como cartas: a la derecha te la quedas (y va a la carpeta que elijas), arriba a tus favoritas y a la izquierda a la papelera del móvil. Nada sale de tu móvil.",
                style = texto(15.sp, Colores.Gris).copy(textAlign = TextAlign.Center),
            )
            Spacer(Modifier.height(26.dp))
            if (!antiguo) Pildora("Dar permiso a tus fotos", icono = Iconos.galeria, sonido = Sonido.Abrir) { pedir() }
        }
    }
}

@Composable
private fun Ordenando(amb: Ambiente, algunas: Boolean, pedirMas: () -> Unit) {
    val g = amb.galeria
    val nav = amb.nav
    val sentidos = LocalSentidos.current
    val vista = LocalView.current
    val scope = rememberCoroutineScope()

    var fotos by remember { mutableStateOf<List<FotoGaleria>?>(null) }
    var yaVistas by remember { mutableStateOf(g.yaVistas()) }
    var album by remember { mutableStateOf<String?>(null) }
    var conVistas by remember { mutableStateOf(false) }
    var monton by remember { mutableStateOf(Monton(emptyList())) }
    val lados = remember { mutableStateMapOf<Long, Lado>() }
    var eleccion by remember { mutableStateOf<Eleccion>(Eleccion.Dejar) }
    var favorita by remember { mutableStateOf(g.favorita) }
    var propias by remember { mutableStateOf(g.propias) }
    val pistas = remember { mutableStateMapOf<Long, Pistas>() }
    var errorGaleria by remember { mutableStateOf(false) }
    var recarga by remember { mutableStateOf(0) }
    var aplicando by remember { mutableStateOf(false) }
    var aplicado by remember { mutableStateOf(Monton.Resumen()) }
    var salir by remember { mutableStateOf(false) }
    var albumes by remember { mutableStateOf(false) }
    var nueva by remember { mutableStateOf(false) }
    var ocupado by remember { mutableStateOf(false) }
    val pos = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val arrastre = remember { floatArrayOf(0f, 0f) }
    var zona by remember { mutableStateOf<Lado?>(null) }
    var tamCarta by remember { mutableStateOf(1000f to 1400f) }

    // el aviso del sistema («¿Permitir que Argeus mueva 12 fotos a la papelera?»): se espera su respuesta
    val espera = remember { arrayOfNulls<CompletableDeferred<Boolean>>(1) }
    val avisoSistema = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        espera[0]?.complete(r.resultCode == Activity.RESULT_OK)
        espera[0] = null
    }
    suspend fun preguntar(s: IntentSender): Boolean {
        val d = CompletableDeferred<Boolean>()
        espera[0] = d
        avisoSistema.launch(IntentSenderRequest.Builder(s).build())
        return d.await()
    }

    fun rehacer() {
        val f = fotos ?: return
        val decididas = monton.hechas.map { it.foto.id }.toSet()
        val n = Monton.de(f, album, yaVistas, conVistas)
        monton = monton.copy(cola = n.cola.filter { it.id !in decididas })
    }
    suspend fun cargarFotos(): Boolean {
        return try {
            fotos = g.fotos()
            errorGaleria = false
            rehacer()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            errorGaleria = true
            false
        }
    }
    LaunchedEffect(algunas, recarga) { cargarFotos() }

    // lo que ves y te quedas tal cual también cuenta como ordenado (la próxima vez no sale), aunque salgas sin aplicar
    val ultimo by rememberUpdatedState(monton)
    DisposableEffect(Unit) { onDispose { g.marcarVistas(ultimo.hechas.filter { !it.cambia }.map { it.foto.id }) } }

    // lo que ML Kit ve en las de arriba del montón (para la carpeta sugerida), en el móvil
    val visibles = monton.cola.take(3)
    LaunchedEffect(visibles.map { it.id }) {
        for (f in visibles) if (f.id !in pistas) g.pistas(f)?.let { pistas[f.id] = it }
    }

    fun sugerencia(f: FotoGaleria): Sugerencia? = Sugerencias.sugerir(f, pistas[f.id])
    fun aDerecha(f: FotoGaleria): Destino = when (val e = eleccion) {
        Eleccion.Dejar -> Destino.Dejar
        Eleccion.Sugerida -> sugerencia(f)?.let { Destino.Carpeta(it.carpeta) } ?: Destino.Dejar
        is Eleccion.En -> Destino.Carpeta(e.nombre)
    }
    fun nombreDe(d: Destino) = when (d) {
        Destino.Dejar -> null
        Destino.Papelera -> null
        is Destino.Carpeta -> d.nombre
    }

    fun fuera(l: Lado): Offset {
        val (w, h) = tamCarta
        return when (l) {
            Lado.DERECHA -> Offset(w * 1.35f, pos.value.y)
            Lado.IZQUIERDA -> Offset(-w * 1.35f, pos.value.y)
            Lado.ARRIBA -> Offset(pos.value.x, -h * 1.25f)
        }
    }

    fun decidir(l: Lado, d: Destino) {
        if (monton.actual == null || ocupado || aplicando) return
        ocupado = true
        scope.launch {
            when (d) {
                Destino.Papelera -> { sentidos.oir(Sonido.Pasar); sentidos.sentir(Haptica.Rechazar, vista) }
                else -> { sentidos.oir(Sonido.Guardar); sentidos.sentir(Haptica.Confirmar, vista) }
            }
            pos.animateTo(fuera(l), tween(240, easing = Curvas.irse))
            monton.actual?.let { lados[it.id] = l }
            monton = monton.decidir(d)
            pos.snapTo(Offset.Zero)
            arrastre[0] = 0f; arrastre[1] = 0f
            zona = null
            ocupado = false
        }
    }

    fun deshacer() {
        val u = monton.ultima ?: return
        if (ocupado || aplicando) return
        ocupado = true
        scope.launch {
            sentidos.oir(Sonido.Toque); sentidos.sentir(Haptica.Toque, vista)
            val l = lados.remove(u.foto.id) ?: Lado.DERECHA
            monton = monton.deshacer()
            pos.snapTo(fuera(l).let { if (l == Lado.ARRIBA) it.copy(x = 0f) else it.copy(y = 0f) })
            pos.animateTo(Offset.Zero, Muelles.espacial())
            ocupado = false
        }
    }

    fun aplicar(luego: () -> Unit = {}) {
        if (aplicando || monton.pendientes == 0) { luego(); return }
        aplicando = true
        scope.launch {
            val antes = monton.hechas
            val h = g.aplicar(monton.lote()) { preguntar(it) }
            val hechas = antes.filter { it.foto.id !in h.sinHacer }
            aplicado += monton.resumen(hechas)
            monton = monton.aplicado(h.sinHacer)
            hechas.forEach { lados.remove(it.foto.id) }
            val ids = hechas.filter { it.destino != Destino.Papelera }.map { it.foto.id }
            g.marcarVistas(ids)
            yaVistas = yaVistas + ids
            // las carpetas (y sus cuentas) han cambiado
            val actualizadas = cargarFotos()
            aplicando = false
            if (h.canceladas > 0 || h.fallidas > 0) sentidos.oir(Sonido.Error) else { sentidos.oir(Sonido.Revelar); sentidos.sentir(Haptica.Confirmar, vista) }
            nav.avisar(
                if (actualizadas) h.texto()
                else "Cambios aplicados, pero no se pudo actualizar la galería. Inténtalo de nuevo.",
            )
            if (h.sinHacer.isEmpty()) luego()
        }
    }

    fun volver() {
        if (monton.pendientes > 0) { salir = true; sentidos.oir(Sonido.Abrir) } else nav.volver()
    }
    BackHandler(enabled = salir || albumes || nueva) { salir = false; albumes = false; nueva = false }
    BackHandler(enabled = !salir && !albumes && !nueva && monton.pendientes > 0) { volver() }

    val carpetas = Carpetas.paraElegir(fotos.orEmpty(), favorita, propias)
    val actual = monton.actual

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(rellenoPagina(abajo = 14.dp))) {
            // ---- arriba: volver, el álbum, deshacer y aplicar
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BotonRedondo(Iconos.atras, "Volver", sonido = Sonido.Cerrar) { volver() }
                Spacer(Modifier.width(10.dp))
                val nombreAlbum = album?.let { Carpetas.nombre(it) } ?: "Todas"
                Row(
                    Modifier
                        .widthIn(max = 170.dp)
                        .height(44.dp)
                        .pulsable(Sonido.Abrir, Haptica.Toque, etiqueta = "Elegir el álbum") { albumes = !albumes; nueva = false }
                        .clip(CircleShape)
                        .background(Colores.Panel2)
                        .padding(start = 16.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(nombreAlbum, Modifier.weight(1f, fill = false), style = fuerte(15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.width(6.dp))
                    Icono(if (albumes) Iconos.arriba else Iconos.abajo, Colores.Gris, tam = 16.dp)
                }
                Spacer(Modifier.weight(1f))
                val puede = monton.ultima != null
                BotonRedondo(Iconos.deshacer, "Deshacer", fondo = if (puede) Colores.Panel2 else Colores.Panel, tinta = if (puede) Colores.Tinta else Colores.Apagado, sonido = null) { deshacer() }
                AnimatedVisibility(monton.pendientes > 0, enter = fadeIn(tween(160)), exit = fadeOut(tween(120))) {
                    Row {
                        Spacer(Modifier.width(8.dp))
                        Pildora(if (aplicando) "Aplicando…" else "Aplicar ${monton.pendientes}", alto = 44.dp, habilitado = !aplicando, sonido = null) { aplicar() }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            // ---- cuántas quedan y de cuándo es la de arriba
            Row(verticalAlignment = Alignment.Bottom) {
                if (fotos != null) {
                    BasicText("Quedan ", style = texto(15.sp, Colores.Gris))
                    BasicText("${monton.quedan}", Modifier.semantics { contentDescription = "Quedan ${monton.quedan}" }, style = cifras(17.sp))
                }
                if (actual != null) {
                    val m = Textos.momento(actual.momento, amb.acc.zona)
                    BasicText(
                        " · " + Textos.dia(m.toLocalDate(), amb.acc.hoy()) + ", " + Textos.hora(m) + " · " + actual.album,
                        Modifier.weight(1f),
                        style = texto(15.sp, Colores.Gris),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (algunas) {
                Spacer(Modifier.height(8.dp))
                BasicText(
                    "Solo ves las fotos que elegiste · Elegir más",
                    Modifier.pulsable(Sonido.Abrir, Haptica.Toque, etiqueta = "Elegir más fotos") { pedirMas() }.padding(vertical = 4.dp),
                    style = fuerte(13.sp, Colores.Iris),
                )
            }
            Spacer(Modifier.height(12.dp))

            // ---- el montón
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    fotos == null && errorGaleria -> Column(
                        Modifier.fillMaxSize().padding(28.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        BasicText("No se pudo abrir la galería", Modifier.semantics { heading() }, style = titulo(26.sp).copy(textAlign = TextAlign.Center))
                        Spacer(Modifier.height(8.dp))
                        BasicText(
                            "Comprueba el permiso a tus fotos e inténtalo de nuevo.",
                            style = texto(15.sp, Colores.Gris).copy(textAlign = TextAlign.Center),
                        )
                        Spacer(Modifier.height(20.dp))
                        Pildora("Intentar de nuevo", icono = Iconos.galeria) { recarga++ }
                    }
                    fotos == null -> BasicText("Mirando tu galería…", Modifier.align(Alignment.Center), style = texto(15.sp, Colores.Gris))
                    actual == null -> Final(
                        hechas = aplicado + monton.resumen(),
                        pendientes = monton.pendientes,
                        nada = monton.total == 0,
                        hayVistas = !conVistas && yaVistas.isNotEmpty(),
                        aplicando = aplicando,
                        alAplicar = { aplicar() },
                        alVerOtraVez = { conVistas = true; rehacer() },
                        alVolver = { nav.volver() },
                    )
                    else -> BoxWithConstraints(Modifier.fillMaxSize()) {
                        val anchoPx = constraints.maxWidth.toFloat()
                        val altoPx = constraints.maxHeight.toFloat()
                        LaunchedEffect(anchoPx, altoPx) { tamCarta = anchoPx to altoPx }
                        val umbralX = anchoPx * 0.28f
                        val umbralY = altoPx * 0.16f
                        fun zonaDe(o: Offset): Lado? = when {
                            -o.y > umbralY && -o.y > abs(o.x) -> Lado.ARRIBA
                            o.x > umbralX -> Lado.DERECHA
                            o.x < -umbralX -> Lado.IZQUIERDA
                            else -> null
                        }
                        Box(
                            Modifier
                                .fillMaxSize()
                                .pointerInput(actual.id) {
                                    val vt = VelocityTracker()
                                    detectDragGestures(
                                        onDragStart = { vt.resetTracking(); arrastre[0] = pos.value.x; arrastre[1] = pos.value.y },
                                        onDragCancel = { scope.launch { pos.animateTo(Offset.Zero, Muelles.espacialRapido()) }; zona = null },
                                        onDragEnd = {
                                            val v = vt.calculateVelocity()
                                            val o = Offset(arrastre[0], arrastre[1])
                                            val f = monton.actual
                                            val l = zonaDe(o) ?: when {
                                                -v.y > 2200f && -v.y > abs(v.x) -> Lado.ARRIBA
                                                v.x > 2200f -> Lado.DERECHA
                                                v.x < -2200f -> Lado.IZQUIERDA
                                                else -> null
                                            }
                                            if (l == null || f == null) { scope.launch { pos.animateTo(Offset.Zero, Muelles.espacialRapido()) }; zona = null }
                                            else decidir(l, when (l) { Lado.DERECHA -> aDerecha(f); Lado.IZQUIERDA -> Destino.Papelera; Lado.ARRIBA -> Destino.Carpeta(favorita) })
                                        },
                                    ) { cambio, d ->
                                        if (ocupado) return@detectDragGestures
                                        cambio.consume()
                                        vt.addPosition(cambio.uptimeMillis, cambio.position)
                                        arrastre[0] += d.x
                                        arrastre[1] += d.y
                                        val o = Offset(arrastre[0], arrastre[1])
                                        scope.launch { pos.snapTo(o) }
                                        val z = zonaDe(o)
                                        if (z != zona) {
                                            zona = z
                                            sentidos.oir(Sonido.Tic)
                                            sentidos.sentir(if (z != null) Haptica.Umbral else Haptica.Tic, vista)
                                        }
                                    }
                                },
                        ) {
                            visibles.asReversed().forEach { f ->
                                key(f.id) {
                                    val i = visibles.indexOf(f)
                                    val p by animateFloatAsState(i.toFloat().coerceAtLeast(0f), Muelles.espacial(), label = "pos")
                                    val arriba = i == 0
                                    val o = if (arriba) pos.value else Offset.Zero
                                    val sug = sugerencia(f)
                                    val derecha = if (arriba) aDerecha(f) else Destino.Dejar
                                    val haciaArriba = -o.y > abs(o.x)
                                    Carta(
                                        amb.galeria, f,
                                        sugerencia = sug.takeIf { arriba },
                                        derecha = if (arriba && !haciaArriba) o.x / umbralX else 0f,
                                        izquierda = if (arriba && !haciaArriba) -o.x / umbralX else 0f,
                                        subir = if (arriba && haciaArriba) -o.y / umbralY else 0f,
                                        textoDerecha = nombreDe(derecha)?.let { "A ${it.uppercase()}" } ?: "ME LA QUEDO",
                                        textoArriba = "A ${favorita.uppercase()}",
                                        alSugerencia = if (arriba && sug != null) ({ decidir(Lado.DERECHA, Destino.Carpeta(sug.carpeta)) }) else null,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(bottom = 26.dp)
                                            .graphicsLayer {
                                                val e = 1f - 0.05f * p
                                                scaleX = e; scaleY = e
                                                transformOrigin = TransformOrigin(0.5f, 1f)
                                                translationY = 14.dp.toPx() * p * 1.4f + if (arriba) (if (o.y > 0) o.y * 0.3f else o.y) else 0f
                                                if (arriba) { translationX = o.x; rotationZ = o.x / anchoPx * 12f }
                                                alpha = if (p > 2.6f) 0f else 1f
                                            }
                                            .let { m ->
                                                if (!arriba) m else m.semantics {
                                                    customActions = listOfNotNull(
                                                        CustomAccessibilityAction(nombreDe(derecha)?.let { "A $it" } ?: "Me la quedo") { decidir(Lado.DERECHA, derecha); true },
                                                        CustomAccessibilityAction("A $favorita") { decidir(Lado.ARRIBA, Destino.Carpeta(favorita)); true },
                                                        CustomAccessibilityAction("A la papelera") { decidir(Lado.IZQUIERDA, Destino.Papelera); true },
                                                        sug?.let { s -> CustomAccessibilityAction("A ${s.carpeta}") { decidir(Lado.DERECHA, Destino.Carpeta(s.carpeta)); true } },
                                                    )
                                                }
                                            },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ---- abajo: adónde va a la derecha, y los tres botones
            if (actual != null) {
                BasicText("A la derecha va a…", Modifier.padding(start = 4.dp, bottom = 8.dp), style = texto(13.sp, Colores.Gris))
                // si la elegida queda fuera (una carpeta nueva, por ejemplo), la fila se desliza hasta ella
                val fila = rememberLazyListState()
                LaunchedEffect(eleccion, carpetas) {
                    val i = when (val e = eleccion) {
                        Eleccion.Dejar -> 0
                        Eleccion.Sugerida -> 1
                        is Eleccion.En -> carpetas.indexOfFirst { it.equals(e.nombre, ignoreCase = true) }.let { if (it < 0) -1 else it + 2 }
                    }
                    val vistos = fila.layoutInfo.visibleItemsInfo
                    val entera = vistos.any { it.index == i && it.offset >= 0 && it.offset + it.size <= fila.layoutInfo.viewportEndOffset }
                    if (i >= 0 && !entera) fila.animateScrollToItem(i)
                }
                LazyRow(state = fila, horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(end = 8.dp)) {
                    item(key = "dejar") { Chip("Donde está", null, eleccion == Eleccion.Dejar) { eleccion = Eleccion.Dejar } }
                    item(key = "sugerida") { Chip("Sugerida", Iconos.chispa, eleccion == Eleccion.Sugerida) { eleccion = Eleccion.Sugerida } }
                    items(carpetas, key = { "c-$it" }) { n ->
                        Chip(
                            n, if (n.equals(favorita, ignoreCase = true)) Iconos.estrella else Iconos.carpeta, eleccion == Eleccion.En(n),
                            alLargo = {
                                favorita = n; g.favorita = n
                                nav.avisar("«$n» es ahora tu carpeta de arriba")
                            },
                        ) { eleccion = Eleccion.En(n) }
                    }
                    item(key = "nueva") { Chip("Nueva", Iconos.mas, false) { nueva = true; albumes = false } }
                }
                Spacer(Modifier.height(12.dp))
                val derecha = aDerecha(actual)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    PildoraOscura("Papelera", Modifier.weight(1f), icono = Iconos.papelera, sonido = null, haptica = null) { decidir(Lado.IZQUIERDA, Destino.Papelera) }
                    BotonRedondo(Iconos.estrella, "A $favorita", tam = 52.dp, tinta = Colores.Iris, sonido = null, haptica = null) { decidir(Lado.ARRIBA, Destino.Carpeta(favorita)) }
                    Pildora(
                        nombreDe(derecha)?.let { "A $it" } ?: "Me la quedo", Modifier.weight(1.3f), icono = Iconos.hecho, alto = 52.dp, sonido = null, haptica = null,
                    ) { decidir(Lado.DERECHA, derecha) }
                }
            }
        }

        // ---- el panel de los álbumes
        Capa(albumes, { albumes = false }) {
            val lista = Carpetas.albumes(fotos.orEmpty())
            Column(
                Modifier
                    .padding(rellenoPagina(arriba = 62.dp, abajo = 0.dp))
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .panel(Colores.Panel2, 24.dp)
                    .padding(vertical = 8.dp),
            ) {
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    item(key = "todas") { FilaAlbum("Todas", fotos.orEmpty().size, album == null) { album = null; albumes = false; rehacer() } }
                    items(lista, key = { it.carpeta }) { a -> FilaAlbum(a.nombre, a.fotos, album.equals(a.carpeta, ignoreCase = true)) { album = a.carpeta; albumes = false; rehacer() } }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        BasicText("Ver también las ya ordenadas", style = fuerte(15.sp))
                        BasicText(Textos.fotos(yaVistas.size), style = texto(13.sp, Colores.Gris))
                    }
                    Interruptor(conVistas, "Ver también las ya ordenadas") { conVistas = it; rehacer() }
                }
            }
        }

        // ---- una carpeta nueva
        Capa(nueva, { nueva = false }, abajo = true) {
            var nombre by remember { mutableStateOf("") }
            val limpio = Carpetas.limpiar(nombre)
            val foco = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
            fun crear() {
                val n = limpio ?: return
                if (propias.none { it.equals(n, ignoreCase = true) }) { propias = propias + n; g.propias = propias }
                eleccion = Eleccion.En(carpetas.firstOrNull { it.equals(n, ignoreCase = true) } ?: n)
                nueva = false
                sentidos.oir(Sonido.Guardar)
            }
            Column(Modifier.imePadding().padding(rellenoPagina(abajo = 16.dp, arriba = 0.dp)).fillMaxWidth().panel(Colores.Panel2, 28.dp).padding(20.dp)) {
                BasicText("Carpeta nueva", Modifier.semantics { heading() }, style = titulo(24.sp))
                Spacer(Modifier.height(4.dp))
                BasicText("Va dentro de Imágenes, como las de Argeus.", style = texto(14.sp, Colores.Gris))
                Spacer(Modifier.height(14.dp))
                Box(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp)).background(Colores.Panel3).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                    if (nombre.isEmpty()) BasicText("Por ejemplo: Viajes", style = texto(16.sp, Colores.Gris2))
                    BasicTextField(
                        nombre, { nombre = it.take(60) },
                        Modifier.fillMaxWidth().focusRequester(foco).semantics { contentDescription = "Nombre de la carpeta" },
                        textStyle = texto(16.sp),
                        singleLine = true,
                        cursorBrush = SolidColor(Colores.Iris),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { crear() }),
                    )
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PildoraOscura("Cancelar", Modifier.weight(1f), sonido = Sonido.Cerrar) { nueva = false }
                    Pildora("Crear", Modifier.weight(1f), icono = Iconos.carpeta, alto = 52.dp, habilitado = limpio != null, sonido = null) { crear() }
                }
            }
        }

        // ---- salir con cambios sin aplicar
        Capa(salir, { salir = false }, abajo = true) {
            Column(Modifier.padding(rellenoPagina(abajo = 16.dp, arriba = 0.dp)).fillMaxWidth().panel(Colores.Panel2, 28.dp).padding(20.dp)) {
                BasicText(if (monton.pendientes == 1) "Tienes 1 cambio sin aplicar" else "Tienes ${monton.pendientes} cambios sin aplicar", Modifier.semantics { heading() }, style = titulo(24.sp))
                Spacer(Modifier.height(6.dp))
                val r = monton.resumen()
                BasicText(
                    listOfNotNull(
                        r.papelera.takeIf { it > 0 }?.let { "$it a la papelera" },
                        r.movidas.takeIf { it > 0 }?.let { "$it a otra carpeta" },
                    ).joinToString(" · "),
                    style = texto(15.sp, Colores.Gris),
                )
                Spacer(Modifier.height(18.dp))
                Pildora(if (aplicando) "Aplicando…" else "Aplicar y salir", Modifier.fillMaxWidth(), icono = Iconos.hecho, habilitado = !aplicando, sonido = null) {
                    aplicar { salir = false; nav.volver() }
                }
                Spacer(Modifier.height(10.dp))
                PildoraOscura("Salir sin aplicar", Modifier.fillMaxWidth(), sonido = Sonido.Cerrar) { salir = false; nav.volver() }
            }
        }
    }
}

/** Una capa encima de todo (con el fondo oscurecido): arriba, bajo la cabecera, o abajo, sobre los botones. */
@Composable
internal fun Capa(visible: Boolean, alCerrar: () -> Unit, abajo: Boolean = false, contenido: @Composable () -> Unit) {
    AnimatedVisibility(visible, enter = fadeIn(tween(160)), exit = fadeOut(tween(140))) {
        Box(Modifier.fillMaxSize().background(Colores.Velo).pulsable(Sonido.Cerrar, null, escala = 1f, etiqueta = "Cerrar") { alCerrar() })
    }
    AnimatedVisibility(
        visible,
        Modifier.fillMaxSize(),
        enter = fadeIn(tween(180)) + slideInVertically(Muelles.espacial()) { if (abajo) it / 3 else -it / 12 },
        exit = fadeOut(tween(140)) + slideOutVertically(tween(160)) { if (abajo) it / 3 else -it / 12 },
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = if (abajo) Alignment.BottomCenter else Alignment.TopCenter) {
            // lo de dentro no cierra la capa al tocarlo
            Box(Modifier.pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }) { contenido() }
        }
    }
}

@Composable
private fun FilaAlbum(nombre: String, n: Int, elegido: Boolean, alElegir: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .pulsable(Sonido.Toque, Haptica.Toque, escala = 0.98f, etiqueta = "Ordenar $nombre", rol = Role.RadioButton) { alElegir() }
            .semantics { selected = elegido }
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icono(if (elegido) Iconos.hecho else Iconos.carpeta, if (elegido) Colores.Iris else Colores.Gris, tam = 20.dp)
        Spacer(Modifier.width(14.dp))
        BasicText(nombre, Modifier.weight(1f), style = fuerte(16.sp, if (elegido) Colores.Iris else Colores.Tinta), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicText("$n", style = cifras(15.sp, Colores.Gris))
    }
}

@Composable
private fun Chip(texto: String, icono: ImageVector?, elegido: Boolean, alLargo: (() -> Unit)? = null, alPulsar: () -> Unit) {
    val fondo = if (elegido) Colores.Iris else Colores.Panel2
    val tinta = if (elegido) Colores.SobreIris else Colores.Tinta
    Row(
        Modifier
            .height(40.dp)
            .pulsable(Sonido.Tic, Haptica.Tic, escala = 0.94f, etiqueta = texto, rol = Role.RadioButton, alPulsarLargo = alLargo) { alPulsar() }
            .semantics { selected = elegido }
            .clip(CircleShape)
            .background(fondo)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icono != null) {
            Icono(icono, if (elegido) tinta else Colores.Iris, tam = 16.dp)
            Spacer(Modifier.width(6.dp))
        }
        BasicText(texto, style = fuerte(14.sp, tinta), maxLines = 1)
    }
}

@Composable
private fun Carta(
    g: Galeria,
    f: FotoGaleria,
    sugerencia: Sugerencia?,
    derecha: Float,
    izquierda: Float,
    subir: Float,
    textoDerecha: String,
    textoArriba: String,
    alSugerencia: (() -> Unit)?,
    modifier: Modifier,
) {
    val forma = RoundedCornerShape(30.dp)
    BoxWithConstraints(modifier.clip(forma).background(Colores.Panel)) {
        // si la foto tiene casi la forma de la carta, la llena; si no (una captura alargada, una panorámica), se ve entera
        val carta = constraints.maxWidth.toFloat() / constraints.maxHeight.coerceAtLeast(1)
        val suya = if (f.ancho > 0 && f.alto > 0) f.ancho.toFloat() / f.alto else carta
        val llena = abs(ln(suya / carta)) < 0.3f
        FotoGaleriaDe(g, f, Modifier.fillMaxSize(), lado = 1080, escala = if (llena) ContentScale.Crop else ContentScale.Fit)
        if (derecha > 0.05f) Sello(textoDerecha, Colores.Iris, Colores.SobreIris, derecha, Modifier.align(Alignment.TopStart).padding(22.dp, 40.dp), -10f)
        if (izquierda > 0.05f) Sello("PAPELERA", Colores.Panel3, Colores.Tinta, izquierda, Modifier.align(Alignment.TopEnd).padding(22.dp, 40.dp), 10f)
        if (subir > 0.05f) Sello(textoArriba, Colores.Iris, Colores.SobreIris, subir, Modifier.align(Alignment.BottomCenter).padding(bottom = 90.dp), 0f)
        if (sugerencia != null && alSugerencia != null) Row(
            Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp)
                .pulsable(null, null, escala = 0.95f, etiqueta = "A ${sugerencia.carpeta}") { alSugerencia() }
                .clip(CircleShape)
                .background(Colores.Velo)
                .padding(start = 12.dp, end = 16.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icono(Iconos.chispa, Colores.Iris, tam = 18.dp)
            Spacer(Modifier.width(8.dp))
            Column {
                BasicText(sugerencia.porque, style = texto(12.sp, Colores.Gris))
                BasicText("A ${sugerencia.carpeta}", style = fuerte(15.sp))
            }
        }
    }
}

@Composable
private fun Sello(t: String, fondo: Color, tinta: Color, cuanto: Float, modifier: Modifier, giro: Float) {
    val c = cuanto.coerceIn(0f, 1f)
    BasicText(
        t,
        modifier
            .graphicsLayer { alpha = c; rotationZ = giro; scaleX = 0.8f + 0.2f * c; scaleY = 0.8f + 0.2f * c }
            .clip(RoundedCornerShape(12.dp))
            .background(fondo)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        style = titulo(24.sp, tinta),
        maxLines = 1,
    )
}

/** Una foto de la galería a [lado] píxeles, con su recuerdo (sale al momento la segunda vez). */
@Composable
fun FotoGaleriaDe(g: Galeria, f: FotoGaleria, modifier: Modifier = Modifier, lado: Int = 480, escala: ContentScale = ContentScale.Crop) {
    val clave = "galeria|${f.uri}|$lado"
    val yaEstaba = remember(clave) { Recuerdo[clave] != null }
    val img by produceState(Recuerdo[clave], clave) {
        if (value == null) value = g.miniatura(f, lado)?.also { Recuerdo.poner(clave, it) }
    }
    val alfa = remember(clave) { Animatable(if (yaEstaba) 1f else 0f) }
    LaunchedEffect(img) { if (img != null && alfa.value < 1f) alfa.animateTo(1f, tween(220)) }
    Box(modifier.background(Colores.Panel2)) {
        img?.let { Image(it, null, Modifier.fillMaxSize().graphicsLayer { alpha = alfa.value }, contentScale = escala) }
    }
}

@Composable
private fun Final(
    hechas: Monton.Resumen,
    pendientes: Int,
    nada: Boolean,
    hayVistas: Boolean,
    aplicando: Boolean,
    alAplicar: () -> Unit,
    alVerOtraVez: () -> Unit,
    alVolver: () -> Unit,
) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(104.dp).clip(CircleShape).background(if (nada) Colores.Panel2 else Colores.Iris), contentAlignment = Alignment.Center) {
            Icono(if (nada) Iconos.galeria else Iconos.hecho, if (nada) Colores.Iris else Colores.SobreIris, tam = 46.dp)
        }
        Spacer(Modifier.height(22.dp))
        BasicText(
            when {
                nada && hayVistas -> "Ya están ordenadas"
                nada -> "No hay fotos aquí"
                pendientes > 0 -> "Ya las has visto todas"
                else -> "Todo ordenado"
            },
            style = titulo(32.sp).copy(textAlign = TextAlign.Center),
        )
        Spacer(Modifier.height(16.dp))
        if (!nada) Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
            Numero(hechas.quedan, "te quedas", Colores.Tinta)
            Numero(hechas.movidas, "a carpetas", Colores.Iris)
            Numero(hechas.papelera, "a la papelera", Colores.Tinta)
        }
        if (nada && hayVistas) BasicText("Las que ya ordenaste no vuelven a salir.", style = texto(15.sp, Colores.Gris))
        Spacer(Modifier.height(26.dp))
        when {
            pendientes > 0 -> {
                Pildora(if (aplicando) "Aplicando…" else "Aplicar los cambios ($pendientes)", icono = Iconos.hecho, habilitado = !aplicando, sonido = null) { alAplicar() }
                Spacer(Modifier.height(10.dp))
                BasicText(
                    "Lo que va a la papelera se puede recuperar durante 30 días desde la galería del móvil.",
                    Modifier.widthIn(max = 320.dp),
                    style = texto(13.sp, Colores.Gris).copy(textAlign = TextAlign.Center),
                )
            }
            nada && hayVistas -> {
                Pildora("Verlas otra vez", icono = Iconos.ordenar) { alVerOtraVez() }
                Spacer(Modifier.height(10.dp))
                PildoraOscura("Volver", sonido = Sonido.Cerrar) { alVolver() }
            }
            else -> Pildora("Volver al carrete", icono = Iconos.galeria, sonido = Sonido.Cerrar) { alVolver() }
        }
    }
}

@Composable
private fun Numero(n: Int, que: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Contador(n, cifras(32.sp, color))
        BasicText(que, style = texto(13.sp, Colores.Gris))
    }
}
