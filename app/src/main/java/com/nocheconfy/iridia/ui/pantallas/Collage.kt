package com.nocheconfy.iridia.ui.pantallas

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.nocheconfy.iridia.logica.Collage
import com.nocheconfy.iridia.logica.FormatoCollage
import com.nocheconfy.iridia.logica.Hueco
import com.nocheconfy.iridia.logica.Plantilla
import com.nocheconfy.iridia.logica.TextoMarco
import com.nocheconfy.iridia.logica.Toma
import com.nocheconfy.iridia.ui.Ambiente
import com.nocheconfy.iridia.ui.Textos
import com.nocheconfy.iridia.ui.piezas.BotonRedondo
import com.nocheconfy.iridia.ui.piezas.Deslizador
import com.nocheconfy.iridia.ui.piezas.FotoDe
import com.nocheconfy.iridia.ui.piezas.Pildora
import com.nocheconfy.iridia.ui.piezas.Segmentado
import com.nocheconfy.iridia.ui.piezas.panel
import com.nocheconfy.iridia.ui.tema.Colores
import com.nocheconfy.iridia.ui.tema.Haptica
import com.nocheconfy.iridia.ui.tema.Iconos
import com.nocheconfy.iridia.ui.tema.LocalSentidos
import com.nocheconfy.iridia.ui.tema.Muelles
import com.nocheconfy.iridia.ui.tema.Sonido
import com.nocheconfy.iridia.ui.tema.Letras
import com.nocheconfy.iridia.ui.tema.entrada
import com.nocheconfy.iridia.ui.tema.fuerte
import com.nocheconfy.iridia.ui.tema.pulsable
import com.nocheconfy.iridia.ui.tema.texto
import com.nocheconfy.iridia.ui.tema.titulo
import kotlinx.coroutines.launch
import java.time.format.TextStyle as EstiloFecha
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Hacer un collage con las fotos elegidas en el carrete: la vista previa a tamaño real de proporción, las plantillas
 * (cada una dibujada con sus huecos de verdad), la forma, el espacio, las esquinas y el fondo. Tocar una foto y luego
 * otra las cambia de sitio. «Otra forma» recoloca sin cambiar las fotos.
 */
@Composable
fun PantallaCollage(amb: Ambiente, ids: List<String>) {
    val acc = amb.acc
    val nav = amb.nav
    val sentidos = LocalSentidos.current
    val vista = LocalView.current
    val scope = rememberCoroutineScope()
    val tomas by acc.tomas.collectAsState()
    val nueva = recienAbierta()
    val hoy = acc.hoy()
    val n = ids.size
    var c by remember {
        val mes = hoy.month.getDisplayName(EstiloFecha.FULL_STANDALONE, Locale.forLanguageTag("es")).replaceFirstChar { it.titlecase(Locale.forLanguageTag("es")) }
        mutableStateOf(
            Collage(
                ids,
                plantilla = if (n <= 4) Plantilla.CUADRICULA else Plantilla.CUADRICULA,
                titulo = mes,
                subtitulo = "${hoy.dayOfMonth} ${Textos.mesCorto(hoy.monthValue)} ${hoy.year}",
            ).valida(),
        )
    }
    var elegido by remember { mutableStateOf<Int?>(null) }
    var guardando by remember { mutableStateOf(false) }

    fun poner(nuevo: Collage, sonido: Sonido? = Sonido.Tic) {
        if (nuevo == c) return
        c = nuevo
        elegido = null
        sonido?.let { sentidos.oir(it) }
    }

    val alTocar: (Int) -> Unit = { i ->
        val e = elegido
        when {
            e == null -> { elegido = i; sentidos.oir(Sonido.Toque); sentidos.sentir(Haptica.Toque, vista) }
            e == i -> { elegido = null; sentidos.oir(Sonido.Cerrar) }
            else -> { c = c.cambiar(e, i); elegido = null; sentidos.oir(Sonido.Look); sentidos.sentir(Haptica.Confirmar, vista) }
        }
    }
    val guardar: () -> Unit = {
        guardando = true
        scope.launch {
            val error = acc.guardarCollage(c)
            guardando = false
            if (error == null) {
                sentidos.oir(Sonido.Revelar); sentidos.sentir(Haptica.Confirmar, vista)
                nav.avisar("Collage guardado en tu galería")
            } else {
                sentidos.oir(Sonido.Error); nav.avisar(error)
            }
        }
    }
    val cabecera: @Composable () -> Unit = {
        Cabecera(amb, Modifier.entrada(0, nueva)) {
            BotonRedondo(Iconos.barajar, "Otra forma") { poner(c.copy(variante = c.variante + 1), Sonido.Look); sentidos.sentir(Haptica.Tic, vista) }
        }
        Row(Modifier.entrada(1, nueva), verticalAlignment = Alignment.Bottom) {
            BasicText("Collage", Modifier.weight(1f).semantics { heading() }, style = titulo(34.sp))
            BasicText(Textos.fotos(n), Modifier.padding(bottom = 4.dp), style = fuerte(14.sp, Colores.Iris))
        }
        BasicText(
            if (elegido == null) "Toca una foto y luego otra para cambiarlas de sitio" else "Ahora toca dónde quieres ponerla",
            Modifier.padding(top = 4.dp, bottom = 12.dp).entrada(1, nueva),
            style = texto(14.sp, if (elegido == null) Colores.Gris else Colores.Iris),
        )
    }
    // la vista previa va sobre una «mesa» gris: así se ve la forma del collage aunque su fondo sea negro
    val escenario: @Composable (Modifier) -> Unit = { m ->
        Box(m.entrada(2, nueva).panel(Colores.Panel, 28.dp).padding(16.dp), contentAlignment = Alignment.Center) {
            VistaCollage(amb, c, tomas, elegido, alTocar = alTocar)
        }
    }
    val controles: @Composable () -> Unit = {
        ControlesCollage(c, n, ids, guardando, poner = { nuevo, sonido -> poner(nuevo, sonido) }, deslizar = { c = it }, guardar = guardar)
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val ancha = maxWidth > maxHeight && maxWidth >= 600.dp
        val altoPantalla = maxHeight
        val baja = altoPantalla < 720.dp
        when {
            // tableta o móvil tumbados: el collage a la izquierda, los mandos a la derecha
            ancha -> Row(Modifier.fillMaxSize().padding(rellenoPagina(abajo = 16.dp))) {
                Column(Modifier.weight(1f).fillMaxSize()) {
                    cabecera()
                    escenario(Modifier.weight(1f).fillMaxWidth())
                }
                Spacer(Modifier.width(20.dp))
                Column(Modifier.width(380.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 54.dp).entrada(3, nueva)) { controles() }
            }
            // pantalla baja (móvil pequeño): todo se desliza y el collage conserva un buen tamaño
            baja -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(rellenoPagina(abajo = 16.dp))) {
                cabecera()
                escenario(Modifier.fillMaxWidth().height(altoPantalla * 0.62f))
                Spacer(Modifier.height(14.dp))
                Column(Modifier.entrada(3, nueva)) { controles() }
            }
            else -> Column(Modifier.fillMaxSize().padding(rellenoPagina(abajo = 16.dp))) {
                cabecera()
                escenario(Modifier.weight(1f).fillMaxWidth())
                Spacer(Modifier.height(14.dp))
                Column(Modifier.entrada(3, nueva)) { controles() }
            }
        }
    }
}

/** Plantillas, forma, fondo, espacio, esquinas y guardar. */
@Composable
private fun ControlesCollage(
    c: Collage,
    n: Int,
    ids: List<String>,
    guardando: Boolean,
    poner: (Collage, Sonido?) -> Unit,
    deslizar: (Collage) -> Unit,
    guardar: () -> Unit,
) {
    // las plantillas, cada una dibujada con sus huecos
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(horizontal = 2.dp)) {
        items(Plantilla.entries, key = { it.name }) { p ->
            val vale = p.admite(n)
            val sel = c.plantilla == p
            val fondo by animateColorAsState(if (sel) Colores.Iris else Colores.Panel, Muelles.efecto(), label = "f")
            val tinta = if (sel) Colores.SobreIris else Colores.Tinta
            Row(
                Modifier
                    .pulsable(Sonido.Toque, Haptica.Toque, habilitado = vale, etiqueta = "Plantilla ${p.nombre}") { poner(c.copy(plantilla = p, variante = 0), Sonido.Look) }
                    .semantics { stateDescription = if (sel) "Elegida" else if (!vale) "Hasta ${p.maximo} fotos" else "" }
                    .graphicsLayer { alpha = if (vale) 1f else 0.38f }
                    .clip(CircleShape)
                    .background(fondo)
                    .padding(start = 8.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val muestra = if (vale) c.copy(plantilla = p, variante = 0, formato = FormatoCollage.RETRATO) else c.copy(plantilla = p, fotos = ids.take(p.maximo), variante = 0, formato = FormatoCollage.RETRATO)
                MiniPlantilla(muestra, tinta, 26.dp)
                Spacer(Modifier.width(8.dp))
                BasicText(p.nombre, style = fuerte(14.sp, tinta), maxLines = 1)
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Segmentado(FormatoCollage.entries.map { it.nombre }, c.formato.ordinal, Modifier.weight(1f), alto = 40.dp) { i -> poner(c.copy(formato = FormatoCollage.entries[i]), Sonido.Look) }
        Spacer(Modifier.width(12.dp))
        // el fondo
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((k, f) in Collage.FONDOS.withIndex()) {
                val sel = c.fondo == f
                val anillo by animateFloatAsState(if (sel) 1f else 0f, Muelles.efecto(), label = "a")
                Box(
                    Modifier
                        .size(30.dp)
                        .pulsable(Sonido.Tic, Haptica.Tic, etiqueta = "Fondo ${NOMBRES_FONDO[k]}") { poner(c.copy(fondo = f), Sonido.Tic) }
                        .semantics { stateDescription = if (sel) "Elegido" else "" }
                        .border((2.5f * anillo).dp, Colores.Iris.copy(alpha = anillo), CircleShape)
                        .padding((4f * anillo).dp)
                        .clip(CircleShape)
                        .background(Color(f))
                        .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape),
                )
            }
        }
    }
    Deslizador("Espacio", c.espacio, rango = 0f..Collage.MAX_ESPACIO, texto = { "${(it / Collage.MAX_ESPACIO * 100).roundToInt()} %" }) { v -> deslizar(c.copy(espacio = v)) }
    Deslizador("Esquinas", c.esquinas, rango = 0f..Collage.MAX_ESQUINAS, texto = { "${(it / Collage.MAX_ESQUINAS * 100).roundToInt()} %" }) { v -> deslizar(c.copy(esquinas = v)) }
    Spacer(Modifier.height(10.dp))
    Pildora(
        if (guardando) "Guardando…" else "Guardar en la galería", Modifier.fillMaxWidth(), icono = Iconos.descargar, habilitado = !guardando,
        sonido = null, alPulsar = guardar,
    )
}

private val NOMBRES_FONDO = listOf("negro", "blanco", "hueso", "iris", "grafito")

/**
 * El collage en pantalla: cada foto en su hueco, con muelle (al cambiar de plantilla o de sitio, las fotos viajan a
 * su nuevo hueco en vez de saltar). Las instantáneas llevan su tarjeta blanca y su sombra.
 */
@Composable
fun VistaCollage(amb: Ambiente, c: Collage, tomas: List<Toma>, elegido: Int?, modifier: Modifier = Modifier, alTocar: ((Int) -> Unit)? = null) {
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val rel = c.formato.relacion
        val w: Dp = if (maxWidth / maxHeight > rel) maxHeight * rel else maxWidth
        val h: Dp = w / rel
        val fondo by animateColorAsState(Color(c.fondo), tween(260), label = "fondo")
        val ancho by androidx.compose.animation.core.animateDpAsState(w, Muelles.espacial(), label = "w")
        val alto by androidx.compose.animation.core.animateDpAsState(h, Muelles.espacial(), label = "h")
        Box(
            Modifier
                .size(ancho, alto)
                .semantics { contentDescription = "Vista previa del collage"; stateDescription = "${c.plantilla.nombre}, ${c.formato.nombre}" }
                .clip(RoundedCornerShape(6.dp))
                .background(fondo),
        ) {
            // cada foto se compone siempre en el mismo sitio (por su id, en orden fijo): al cambiarlas de sitio o de
            // plantilla solo cambia su destino y viaja con muelle (reordenar la composición la hacía saltar)
            val porFoto = c.huecos().groupBy { c.fotos.getOrNull(it.foto) }
            for (id in c.fotos.sorted()) {
                porFoto[id]?.forEachIndexed { copia, hu ->
                    key(id, copia) { HuecoCollage(amb, c, hu, tomas.firstOrNull { it.id == id }, ancho, alto, elegido == hu.foto, alTocar) }
                }
            }
            for (t in c.textos()) TextoEnCollage(t, ancho, alto, c.fondoClaro)
        }
    }
}

@Composable
private fun HuecoCollage(amb: Ambiente, c: Collage, hu: Hueco, t: Toma?, w: Dp, h: Dp, elegido: Boolean, alTocar: ((Int) -> Unit)?) {
    val x by animateFloatAsState(hu.x, Muelles.espacial(), label = "x")
    val y by animateFloatAsState(hu.y, Muelles.espacial(), label = "y")
    val aw by animateFloatAsState(hu.ancho, Muelles.espacial(), label = "aw")
    val ah by animateFloatAsState(hu.alto, Muelles.espacial(), label = "ah")
    val giro by animateFloatAsState(hu.giro, Muelles.espacial(), label = "g")
    val escala by animateFloatAsState(if (elegido) 0.94f else 1f, Muelles.rebote(), label = "e")
    val radio = (w * c.esquinas).coerceAtLeast(0.dp)
    val forma = RoundedCornerShape(if (hu.instantanea) 1.dp else radio)
    val densidad = LocalDensity.current
    Box(
        Modifier
            .offset { with(densidad) { IntOffset((w * x).roundToPx(), (h * y).roundToPx()) } }
            .size((w * aw).coerceAtLeast(1.dp), (h * ah).coerceAtLeast(1.dp))
            .graphicsLayer { rotationZ = giro; scaleX = escala; scaleY = escala }
            .then(if (alTocar != null) Modifier.pulsable(null, null, escala = 0.97f, etiqueta = "Foto ${hu.foto + 1} del collage") { alTocar(hu.foto) } else Modifier)
            .semantics { stateDescription = if (elegido) "Elegida para mover" else "" }
            .then(if (hu.instantanea) Modifier.shadow(6.dp, RoundedCornerShape(2.dp)).background(Color(0xFFFAFAF7)) else Modifier)
            .then(if (elegido) Modifier.border(3.dp, Colores.Iris, forma) else Modifier),
    ) {
        val d = hu.dentro()
        val foto = Modifier
            .offset(x = (w * aw) * d.x, y = (h * ah) * d.y)
            .size((w * aw) * d.ancho, (h * ah) * d.alto)
            .clip(forma)
        if (t != null) FotoDe(amb.acc, t, foto, lado = 480) else Box(foto.background(Colores.Panel2))
        if (elegido) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp).clip(CircleShape).background(Colores.Iris), contentAlignment = Alignment.Center) {
            BasicText("${hu.foto + 1}", style = fuerte(11.sp, Colores.SobreIris))
        }
    }
}

/** Un texto del collage colocado por su línea de base, como lo pinta el revelado. */
@Composable
private fun TextoEnCollage(t: com.nocheconfy.iridia.logica.TextoCollage, w: Dp, h: Dp, fondoClaro: Boolean) {
    val densidad = LocalDensity.current
    val tam = with(densidad) { (w * t.tamano).toSp() }
    val estilo = TextStyle(
        fontFamily = if (t.negrita) Letras.titulo else Letras.cuerpo,
        fontWeight = if (t.negrita) FontWeight.ExtraBold else FontWeight.Normal,
        fontSize = tam,
        letterSpacing = if (t.negrita) (-0.03).em else 0.em,
        color = if (fondoClaro) Color(0xFF0A0A0B) else Color(0xFFF5F5F7),
    )
    BasicText(
        t.texto,
        Modifier.layout { medible, restricciones ->
            val p = medible.measure(restricciones.copy(minWidth = 0, minHeight = 0))
            val base = p[FirstBaseline].takeIf { it != androidx.compose.ui.layout.AlignmentLine.Unspecified } ?: p.height
            val xPx = (w * t.x).roundToPx()
            val yPx = (h * t.y).roundToPx()
            val ancla = when (t.alinear) {
                TextoMarco.Alinear.IZQUIERDA -> 0
                TextoMarco.Alinear.CENTRO -> p.width / 2
                TextoMarco.Alinear.DERECHA -> p.width
            }
            layout(0, 0) { p.place(xPx - ancla, yPx - base) }
        },
        style = estilo,
        maxLines = 1,
        softWrap = false,
    )
}

/** La plantilla en miniatura: sus huecos de verdad, en el color del texto. */
@Composable
private fun MiniPlantilla(c: Collage, color: Color, alto: Dp) {
    val rel = c.formato.relacion
    Canvas(Modifier.size(alto * rel, alto)) {
        for (hu in c.huecos()) {
            val tl = Offset(hu.x * size.width, hu.y * size.height)
            val s = Size(hu.ancho * size.width, hu.alto * size.height)
            rotate(hu.giro, Offset(tl.x + s.width / 2, tl.y + s.height / 2)) {
                drawRoundRect(color.copy(alpha = if (hu.instantanea) 0.9f else 0.75f), tl, s, CornerRadius(1.5f, 1.5f))
            }
        }
    }
}
