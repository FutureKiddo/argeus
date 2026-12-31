package com.nocheconfy.argeus.ui.aparatos

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.nocheconfy.argeus.logica.Pelicula
import com.nocheconfy.argeus.logica.Vitrina
import com.nocheconfy.argeus.ui.Ambiente
import com.nocheconfy.argeus.ui.pantallas.Cabecera
import com.nocheconfy.argeus.ui.pantallas.Capa
import com.nocheconfy.argeus.ui.pantallas.rellenoPagina
import com.nocheconfy.argeus.ui.piezas.Pildora
import com.nocheconfy.argeus.ui.piezas.PildoraOscura
import com.nocheconfy.argeus.ui.piezas.panel
import com.nocheconfy.argeus.ui.tema.Colores
import com.nocheconfy.argeus.ui.tema.Haptica
import com.nocheconfy.argeus.ui.tema.Icono
import com.nocheconfy.argeus.ui.tema.Iconos
import com.nocheconfy.argeus.ui.tema.LocalMenosMovimiento
import com.nocheconfy.argeus.ui.tema.LocalSentidos
import com.nocheconfy.argeus.ui.tema.Sonido
import com.nocheconfy.argeus.ui.tema.pulsable
import com.nocheconfy.argeus.ui.tema.texto
import com.nocheconfy.argeus.ui.tema.titulo
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Cuántas cámaras caben en cada balda. */
private const val POR_BALDA = 4

/** El naranja de la elegida (el mismo que en la fila «Cámara» del aparato). */
private val Naranja = Color(0xFFFFA43A)

/**
 * La vitrina: todas tus cámaras de antes en baldas de cuatro, detrás de un cristal. Tocar una la usa y vuelve a la
 * cámara. Mantenerla pulsada y arrastrarla la cambia de sitio. Tocar su nombre le pone otro. Con «Esconder», tocar una
 * la quita de la fila (y del deslizar del visor) sin borrarla de aquí. Con TalkBack, cada cámara tiene también las
 * acciones «Mover antes», «Mover después», «Cambiar el nombre» y «Esconder».
 */
@Composable
fun PantallaVitrina(amb: Ambiente) {
    val acc = amb.acc
    val nav = amb.nav
    val vitrina by acc.vitrina.collectAsState()
    val e by acc.estado.collectAsState()
    val sentidos = LocalSentidos.current
    val vista = LocalView.current
    val menos = LocalMenosMovimiento.current
    val densidad = LocalDensity.current
    val ambito = rememberCoroutineScope()
    val porId = remember { Pelicula.CAMARAS.associateBy { it.id } }

    var esconder by remember { mutableStateOf(false) }
    var renombrando by remember { mutableStateOf<String?>(null) }
    // el orden que se ve: el de la vitrina, salvo mientras arrastras una (entonces se va moviendo con el dedo)
    var orden by remember { mutableStateOf(vitrina.ordenadas().map { it.id }) }
    var arrastrada by remember { mutableStateOf<String?>(null) }
    var dedo by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(vitrina) { if (arrastrada == null) orden = vitrina.ordenadas().map { it.id } }

    fun guardar(v: Vitrina) { if (v != acc.vitrina.value) acc.ponerVitrina(v) }
    fun moverA(id: String, a: Int) {
        val v = acc.vitrina.value
        guardar(v.mover(id, a))
        sentidos.oir(Sonido.Tic)
    }
    fun alternarEscondida(p: Pelicula) {
        val v = acc.vitrina.value
        val si = !v.escondida(p)
        val nueva = v.esconder(p.id, si)
        if (nueva == v) {
            sentidos.oir(Sonido.Error); sentidos.sentir(Haptica.Rechazar, vista)
            nav.avisar("Deja al menos una cámara en la fila")
            return
        }
        guardar(nueva)
        sentidos.oir(Sonido.Tic); sentidos.sentir(Haptica.Tic, vista)
    }
    fun usar(p: Pelicula) {
        if (p.id != acc.estado.value.pelicula.id) acc.pelicula(p)
        sentidos.oir(Sonido.Look)
        nav.volver()
    }

    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll, enabled = arrastrada == null).padding(rellenoPagina())) {
            Cabecera(amb) {
                if (esconder) Pildora("Hecho", icono = Iconos.hecho, alto = 44.dp, sonido = Sonido.Cerrar) { esconder = false }
                else PildoraOscura("Esconder", icono = Iconos.ojoNo, alto = 44.dp) { esconder = true }
            }
            Placa(vitrina, esconder)
            Armario {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val celda = maxWidth / POR_BALDA
                    val foto = (celda - 8.dp) * 0.75f
                    val balda = 7.dp
                    val nombre = 22.dp
                    val fila = foto + balda + nombre + 14.dp
                    val celdaPx = with(densidad) { celda.toPx() }
                    val filaPx = with(densidad) { fila.toPx() }
                    val fotoPx = with(densidad) { foto.toPx() }
                    val baldaPx = with(densidad) { balda.toPx() }
                    val filas = (orden.size + POR_BALDA - 1) / POR_BALDA
                    fun sitio(i: Int) = Offset((i % POR_BALDA) * celdaPx, (i / POR_BALDA) * filaPx)

                    // dónde está cada cámara: va con un muelle a su sitio cuando otra le quita el suyo
                    val sitios = remember { HashMap<String, Animatable<Offset, AnimationVector2D>>() }
                    orden.forEachIndexed { i, id -> sitios.getOrPut(id) { Animatable(sitio(i), Offset.VectorConverter) } }
                    LaunchedEffect(orden, celdaPx, filaPx, arrastrada) {
                        orden.forEachIndexed { i, id ->
                            if (id == arrastrada) return@forEachIndexed
                            val a = sitios.getValue(id)
                            launch { if (menos) a.snapTo(sitio(i)) else a.animateTo(sitio(i), spring(0.82f, 420f)) }
                        }
                    }

                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(fila * filas)
                            // el arrastre va en el mueble, que no se mueve: si fuera en la cámara, que sigue al dedo, cada
                            // paso se comería la mitad del siguiente (el dedo no se mueve respecto a ella)
                            .pointerInput(celdaPx, filaPx) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { o ->
                                        val col = (o.x / celdaPx).toInt()
                                        val r = (o.y / filaPx).toInt()
                                        val id = orden.getOrNull(r * POR_BALDA + col).takeIf { col in 0 until POR_BALDA }
                                        if (id != null) {
                                            dedo = sitios.getValue(id).value
                                            arrastrada = id
                                            sentidos.sentir(Haptica.Largo, vista)
                                        }
                                    },
                                    onDrag = { cambio, d ->
                                        val id = arrastrada ?: return@detectDragGesturesAfterLongPress
                                        cambio.consume()
                                        dedo += d
                                        val a = sitios.getValue(id)
                                        val donde = dedo
                                        ambito.launch { a.snapTo(donde) }
                                        // el hueco que queda debajo del centro de la cámara
                                        val cx = dedo.x + celdaPx / 2f
                                        val cy = dedo.y + fotoPx / 2f
                                        val col = (cx / celdaPx).toInt().coerceIn(0, POR_BALDA - 1)
                                        val r = (cy / filaPx).toInt().coerceAtLeast(0)
                                        val j = (r * POR_BALDA + col).coerceIn(0, orden.lastIndex)
                                        val ahora = orden.indexOf(id)
                                        if (ahora >= 0 && j != ahora) {
                                            orden = orden.toMutableList().apply { removeAt(ahora); add(j, id) }
                                            sentidos.sentir(Haptica.Tic, vista)
                                        }
                                    },
                                    onDragEnd = {
                                        val id = arrastrada
                                        arrastrada = null
                                        val a = id?.let { orden.indexOf(it) } ?: -1
                                        if (id != null && a >= 0) moverA(id, a)
                                    },
                                    onDragCancel = {
                                        arrastrada = null
                                        orden = acc.vitrina.value.ordenadas().map { it.id }
                                    },
                                )
                            }
                            .drawBehind {
                                for (r in 0 until filas) {
                                    val arriba = r * filaPx
                                    // la luz de la balda, que baja del techo de cada hueco
                                    drawRect(
                                        Brush.verticalGradient(listOf(Color(0x14FFF4E0), Color.Transparent), arriba, arriba + fotoPx),
                                        Offset(0f, arriba), Size(size.width, fotoPx),
                                    )
                                    // el cristal de la balda: el canto claro arriba y la sombra que deja debajo
                                    val y = arriba + fotoPx + 2.dp.toPx()
                                    drawRect(
                                        Brush.verticalGradient(listOf(Color(0x66E6EEF5), Color(0x22B8C6D2), Color(0x10FFFFFF)), y, y + baldaPx),
                                        Offset(0f, y), Size(size.width, baldaPx),
                                    )
                                    drawRect(Color(0x99FFFFFF), Offset(0f, y), Size(size.width, 1.dp.toPx()))
                                    drawRect(
                                        Brush.verticalGradient(listOf(Color(0x8C000000), Color.Transparent), y + baldaPx, y + baldaPx + 10.dp.toPx()),
                                        Offset(0f, y + baldaPx), Size(size.width, 10.dp.toPx()),
                                    )
                                }
                            },
                    ) {
                        orden.forEachIndexed { i, id ->
                            val p = porId[id] ?: return@forEachIndexed
                            key(id) {
                                val suya = arrastrada == id
                                val pos = if (suya) dedo else sitios.getValue(id).value
                                val alzada by animateFloatAsState(if (suya && !menos) 1.12f else 1f, spring(0.6f, 600f), label = "alzada")
                                Celda(
                                    p = p,
                                    nombre = vitrina.nombre(p),
                                    elegida = p.id == e.pelicula.id,
                                    escondida = vitrina.escondida(p),
                                    esconder = esconder,
                                    ancho = celda, foto = foto, alto = fila, balda = balda,
                                    modifier = Modifier
                                        .offset { IntOffset(pos.x.roundToInt(), pos.y.roundToInt()) }
                                        .zIndex(if (suya) 1f else 0f)
                                        .graphicsLayer { scaleX = alzada; scaleY = alzada; shadowElevation = if (suya) 18f * density else 0f },
                                    acciones = listOfNotNull(
                                        CustomAccessibilityAction("Mover antes") { if (i > 0) { moverA(id, i - 1); true } else false }.takeIf { i > 0 },
                                        CustomAccessibilityAction("Mover después") { moverA(id, i + 1); true }.takeIf { i < orden.lastIndex },
                                        CustomAccessibilityAction("Cambiar el nombre") { renombrando = id; true },
                                        CustomAccessibilityAction(if (vitrina.escondida(p)) "Sacar a la fila" else "Esconder") { alternarEscondida(p); true },
                                    ),
                                    // soltar una pulsación larga (con arrastre o sin él) no la elige: la celda ve el «arriba» antes que el mueble
                                    alPulsar = { if (arrastrada == null) { if (esconder) alternarEscondida(p) else usar(p) } },
                                    alNombre = { renombrando = id },
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Pista(esconder)
            if (vitrina.tocada && !esconder) {
                Spacer(Modifier.height(16.dp))
                PildoraOscura("Dejarla como venía", Modifier.fillMaxWidth(), icono = Iconos.deshacer) {
                    val antes = acc.vitrina.value
                    guardar(Vitrina())
                    nav.avisar("Vitrina como venía", "Deshacer") { guardar(antes) }
                }
            }
        }

        Capa(renombrando != null, { renombrando = null }, abajo = true) {
            val p = renombrando?.let { porId[it] }
            if (p != null) PanelNombre(
                p, vitrina.nombres[p.id],
                alCancelar = { renombrando = null },
                alGuardar = { n ->
                    guardar(acc.vitrina.value.renombrar(p.id, n))
                    renombrando = null
                    sentidos.oir(Sonido.Guardar)
                },
            )
        }
    }
}

/** La placa de metal de arriba de la vitrina, con su pantallita: «Tus cámaras» y cuántas salen en la fila. */
@Composable
private fun Placa(v: Vitrina, esconder: Boolean) {
    val forma = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
    val todas = Pelicula.CAMARAS.size
    val vistas = v.aLaVista().size
    Box(
        Modifier
            .fillMaxWidth()
            .height(74.dp)
            .sombraDe(forma, 4.dp)
            .metal(Metales.Plata, forma, cepillado = 1f)
            .semantics(mergeDescendants = true) {
                heading()
                contentDescription = "Tus cámaras: $vistas de $todas en la fila"
            },
        contentAlignment = Alignment.Center,
    ) {
        // los cuatro tornillos de las esquinas
        for (a in listOf(Alignment.TopStart, Alignment.TopEnd, Alignment.BottomStart, Alignment.BottomEnd)) {
            Box(Modifier.align(a).padding(horizontal = 14.dp, vertical = 10.dp).size(7.dp).clip(CircleShape).metal(Metales.PlataOscura, CircleShape, 0f, canto = 0.8.dp))
        }
        Column(
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF0B0D10), Color(0xFF181B20))))
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TextoPixel(if (esconder) "Esconder cámaras" else "Tus cámaras", punto = 2.5.dp, color = if (esconder) Naranja else Color(0xFFE9F1FF))
            Spacer(Modifier.height(5.dp))
            TextoPixel("$vistas de $todas en la fila", punto = 1.5.dp, color = Color(0xFF8E99A8))
        }
    }
}

/** El mueble: fondo de chapa perforada, oscuro, con el canto de metal. */
@Composable
private fun Armario(contenido: @Composable () -> Unit) {
    val forma = RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp, topStart = 4.dp, topEnd = 4.dp)
    val chapa = remember { Texturas.pincel(Texturas.chapa) }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .clip(forma)
            .background(Brush.verticalGradient(listOf(Color(0xFF23262C), Color(0xFF15171B))))
            .drawBehind { drawRect(chapa, alpha = 0.55f) }
            .border(1.dp, Brush.verticalGradient(listOf(Color(0x40FFFFFF), Color(0x14FFFFFF), Color(0x66000000))), forma)
            .padding(start = 8.dp, end = 8.dp, top = 16.dp, bottom = 6.dp),
    ) { contenido() }
}

/** Una cámara en su balda: su foto encima del cristal y su nombre debajo, en letra de pantallita. */
@Composable
private fun Celda(
    p: Pelicula,
    nombre: String,
    elegida: Boolean,
    escondida: Boolean,
    esconder: Boolean,
    ancho: androidx.compose.ui.unit.Dp,
    foto: androidx.compose.ui.unit.Dp,
    alto: androidx.compose.ui.unit.Dp,
    balda: androidx.compose.ui.unit.Dp,
    modifier: Modifier,
    acciones: List<CustomAccessibilityAction>,
    alPulsar: () -> Unit,
    alNombre: () -> Unit,
) {
    Column(modifier.width(ancho).height(alto), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .width(ancho)
                .height(foto + 2.dp)
                .pulsable(
                    Sonido.Toque, Haptica.Toque, escala = 0.94f,
                    etiqueta = when {
                        esconder && escondida -> "Sacar $nombre a la fila"
                        esconder -> "Esconder $nombre"
                        else -> "Elegir $nombre"
                    },
                ) { alPulsar() }
                .semantics {
                    contentDescription = nombre
                    val estado = listOfNotNull("En uso".takeIf { elegida }, "Escondida".takeIf { escondida }).joinToString(", ")
                    if (estado.isNotEmpty()) stateDescription = estado
                    customActions = acciones
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            RetratoCamara(p, Modifier.width(ancho - 8.dp).height(foto), apagada = escondida)
            if (escondida) Box(
                Modifier.align(Alignment.TopEnd).padding(end = 2.dp).size(22.dp).clip(CircleShape).background(Color(0xCC0B0C0F)),
                contentAlignment = Alignment.Center,
            ) { Icono(Iconos.ojoNo, Color(0xFFB9C0CA), tam = 14.dp) }
            else if (esconder) Box(
                Modifier.align(Alignment.TopEnd).padding(end = 2.dp).size(22.dp).clip(CircleShape).background(Color(0xCC0B0C0F)),
                contentAlignment = Alignment.Center,
            ) { Icono(Iconos.ojo, Color(0xFFE9F1FF), tam = 14.dp) }
        }
        Spacer(Modifier.height(balda + 3.dp))
        // el nombre: su propia pulsación, para cambiarlo
        // con aire entre un nombre y el de al lado
        val punto = LetraPixel.puntoPara(nombre, ancho - 16.dp, 1.35.dp)
        Box(
            Modifier
                .width(ancho)
                .height(20.dp)
                .pulsable(Sonido.Tic, Haptica.Tic, escala = 0.92f, etiqueta = "Cambiar el nombre de $nombre") { alNombre() },
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (elegida) {
                    Box(Modifier.size(4.dp).clip(CircleShape).background(Naranja))
                    Spacer(Modifier.width(3.dp))
                }
                // sin recortar filas: con tilde o sin ella, todos los nombres de la balda en la misma línea
                TextoPixel(
                    nombre, punto = punto, ajustado = false,
                    color = when { elegida -> Naranja; escondida -> Color(0xFF5F6670); else -> Color(0xFFC9D2DE) },
                )
            }
        }
    }
}

/** La ayuda de abajo: cómo se ordena, se renombra y se esconde. */
@Composable
private fun Pista(esconder: Boolean) {
    Row(Modifier.fillMaxWidth().panel(Colores.Panel, 18.dp).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icono(if (esconder) Iconos.ojoNo else Iconos.ordenar, Colores.Gris, tam = 20.dp)
        Spacer(Modifier.width(12.dp))
        BasicText(
            if (esconder) "Toca las cámaras que no uses: se van de la fila y del visor, pero siguen aquí para cuando las quieras."
            else "Toca una cámara para usarla. Mantenla pulsada y arrástrala para cambiarla de sitio. Toca su nombre para ponerle otro.",
            style = texto(14.sp, Colores.Gris),
        )
    }
}

/** El panel de abajo para ponerle tu nombre a una cámara, con cómo se verá en su pantallita. */
@Composable
private fun PanelNombre(p: Pelicula, tuyo: String?, alCancelar: () -> Unit, alGuardar: (String) -> Unit) {
    var nombre by remember(p.id) { mutableStateOf(tuyo ?: "") }
    val limpio = Vitrina.limpiar(nombre)
    val letras = limpio.codePointCount(0, limpio.length)
    val foco = remember { FocusRequester() }
    LaunchedEffect(p.id) { runCatching { foco.requestFocus() } }
    Column(
        Modifier
            .imePadding()
            .padding(rellenoPagina(abajo = 16.dp, arriba = 0.dp))
            .fillMaxWidth()
            .panel(Colores.Panel2, 28.dp)
            .padding(20.dp),
    ) {
        BasicText("Ponle nombre", Modifier.semantics { heading() }, style = titulo(24.sp))
        Spacer(Modifier.height(4.dp))
        BasicText("Así sale en la fila y en la pantalla de la cámara. De fábrica se llama «${p.nombre}».", style = texto(14.sp, Colores.Gris))
        Spacer(Modifier.height(14.dp))
        // cómo queda, en su letra
        Box(
            Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF0B0D10), Color(0xFF181B20)))),
            contentAlignment = Alignment.Center,
        ) { TextoPixel(limpio.ifEmpty { p.nombre }, punto = 2.dp, color = Naranja, sombra = Color(0x99000000)) }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp)).background(Colores.Panel3).padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (nombre.isEmpty()) BasicText(p.nombre, style = texto(16.sp, Colores.Gris2))
            BasicTextField(
                nombre, { nombre = it.take(40) },
                Modifier.fillMaxWidth().padding(end = 44.dp).focusRequester(foco).semantics { contentDescription = "Nombre de la cámara" },
                textStyle = texto(16.sp),
                singleLine = true,
                cursorBrush = SolidColor(Colores.Iris),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { alGuardar(nombre) }),
            )
            BasicText(
                "$letras/${Vitrina.MAX_NOMBRE}",
                Modifier.align(Alignment.CenterEnd),
                style = texto(13.sp, if (letras >= Vitrina.MAX_NOMBRE) Naranja else Colores.Gris2),
            )
        }
        if (tuyo != null) {
            Spacer(Modifier.height(10.dp))
            PildoraOscura("Volver a «${p.nombre}»", Modifier.fillMaxWidth(), icono = Iconos.deshacer) { alGuardar("") }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PildoraOscura("Cancelar", Modifier.weight(1f), sonido = Sonido.Cerrar) { alCancelar() }
            Pildora("Guardar", Modifier.weight(1f), icono = Iconos.hecho, alto = 52.dp, sonido = null) { alGuardar(nombre) }
        }
    }
}
