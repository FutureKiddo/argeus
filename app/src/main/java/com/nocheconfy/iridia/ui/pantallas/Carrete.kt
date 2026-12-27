package com.nocheconfy.iridia.ui.pantallas

import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nocheconfy.iridia.logica.Papelera
import com.nocheconfy.iridia.logica.Plantilla
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import com.nocheconfy.iridia.ui.tema.LocalSentidos
import com.nocheconfy.iridia.ui.tema.Muelles
import com.nocheconfy.iridia.ui.tema.cifras
import com.nocheconfy.iridia.logica.Toma
import com.nocheconfy.iridia.ui.Ambiente
import com.nocheconfy.iridia.ui.Ruta
import com.nocheconfy.iridia.ui.Textos
import com.nocheconfy.iridia.ui.compartido
import com.nocheconfy.iridia.ui.piezas.BotonRedondo
import com.nocheconfy.iridia.ui.piezas.FotoDe
import com.nocheconfy.iridia.ui.piezas.Pildora
import com.nocheconfy.iridia.ui.piezas.PildoraOscura
import com.nocheconfy.iridia.ui.piezas.panel
import com.nocheconfy.iridia.ui.porDias
import com.nocheconfy.iridia.ui.tema.Colores
import com.nocheconfy.iridia.ui.tema.Haptica
import com.nocheconfy.iridia.ui.tema.Icono
import com.nocheconfy.iridia.ui.tema.Iconos
import com.nocheconfy.iridia.ui.tema.Sonido
import com.nocheconfy.iridia.ui.tema.entrada
import com.nocheconfy.iridia.ui.tema.fuerte
import com.nocheconfy.iridia.ui.tema.pulsable
import com.nocheconfy.iridia.ui.tema.texto
import com.nocheconfy.iridia.ui.tema.titulo

/**
 * El carrete: «Hoy, 14 fotos · 5 por repasar», los botones de repasar y revelar, y las fotos por días.
 * Cada miniatura crece hasta la foto entera al tocarla. Abajo, la papelera (se vacía sola a los 30 días).
 */
@Composable
fun PantallaCarrete(amb: Ambiente) {
    val acc = amb.acc
    val nav = amb.nav
    val tomas by acc.tomas.collectAsState()
    val hoy = acc.hoy()
    val vivas = tomas.filter { it.estado != Toma.Estado.DESCARTADA }
    val papelera = tomas.filter { it.estado == Toma.Estado.DESCARTADA }
    val dias = porDias(vivas, hoy, acc.zona)
    val deHoy = dias.firstOrNull { it.first == hoy }?.second.orEmpty()
    val pendientes = vivas.count { it.estado == Toma.Estado.NUEVA }
    val mejor = (deHoy.ifEmpty { vivas }).let { l -> l.firstOrNull { it.favorita } ?: l.firstOrNull { it.estado == Toma.Estado.GUARDADA } ?: l.firstOrNull() }
    val nueva = recienAbierta()
    var orden = 2
    // elegir fotos para un collage: se tocan en orden (1, 2, 3…) y abajo sale el botón
    var eligiendo by remember { mutableStateOf(false) }
    val elegidas = remember { mutableStateListOf<String>() }
    val sentidos = LocalSentidos.current
    val vista = LocalView.current
    fun dejarDeElegir() { eligiendo = false; elegidas.clear() }
    BackHandler(enabled = eligiendo) { sentidos.oir(Sonido.Cerrar); dejarDeElegir() }
    fun tocarParaCollage(t: Toma) {
        when {
            t.id in elegidas -> { elegidas.remove(t.id); sentidos.oir(Sonido.Tic) }
            elegidas.size >= Plantilla.CUADRICULA.maximo -> { sentidos.oir(Sonido.Error); nav.avisar("Como mucho ${Plantilla.CUADRICULA.maximo} fotos por collage") }
            else -> { elegidas.add(t.id); sentidos.oir(Sonido.Toque); sentidos.sentir(Haptica.Tic, vista) }
        }
    }

    Box(Modifier.fillMaxSize()) {
    LazyVerticalGrid(
        GridCells.Adaptive(112.dp),
        Modifier.fillMaxSize(),
        contentPadding = rellenoPagina(abajo = if (eligiendo) 120.dp else 32.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "cabecera") {
            Cabecera(amb) {
                if (vivas.size >= 2) {
                    BotonRedondo(
                        if (eligiendo) Iconos.cerrar else Iconos.collage, if (eligiendo) "Dejar de elegir" else "Hacer un collage",
                        fondo = if (eligiendo) Colores.Iris else Colores.Panel2, tinta = if (eligiendo) Colores.SobreIris else Colores.Tinta,
                    ) { if (eligiendo) dejarDeElegir() else eligiendo = true }
                    Spacer(Modifier.width(8.dp))
                }
                if (vivas.isNotEmpty()) BotonRedondo(Iconos.estrella, "Revelar la mejor") { mejor?.let { nav.ir(Ruta.Revelado(it.id)) } }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }, key = "titulo") {
            AnimatedContent(
                eligiendo,
                transitionSpec = { (fadeIn(tween(200, 60)) + slideInVertically(Muelles.espacial()) { it / 6 }) togetherWith fadeOut(tween(120)) },
                label = "titulo",
            ) { eligiendoAhora ->
            if (eligiendoAhora) Column(Modifier.padding(bottom = 18.dp)) {
                BasicText("Elige las fotos", Modifier.semantics { heading() }, style = titulo(38.sp))
                Spacer(Modifier.height(4.dp))
                BasicText("De 2 a ${Plantilla.CUADRICULA.maximo}, en el orden en que quieras verlas", style = texto(15.sp, Colores.Gris))
            } else Column(Modifier.padding(bottom = 18.dp).entrada(0, nueva)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    BasicText(
                        if (deHoy.isNotEmpty()) "Hoy, ${Textos.fotos(deHoy.size)}" else if (vivas.isEmpty()) "Tus fotos" else Textos.fotos(vivas.size),
                        Modifier.weight(1f).semantics { heading() },
                        style = titulo(38.sp),
                    )
                    if (pendientes > 0) BasicText("$pendientes por repasar", Modifier.padding(bottom = 4.dp), style = fuerte(14.sp, Colores.Iris))
                }
                if (vivas.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (pendientes > 0) Pildora("Repasar ahora", Modifier.weight(1f), alto = 52.dp) { nav.ir(Ruta.Repaso) }
                        PildoraOscura("Revelar la mejor", Modifier.weight(1f)) { mejor?.let { nav.ir(Ruta.Revelado(it.id)) } }
                    }
                }
            }
            }
        }
        // las fotos del móvil (no solo las de Iridia), una a una como cartas
        if (!eligiendo) item(span = { GridItemSpan(maxLineSpan) }, key = "ordenar") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .entrada(1, nueva)
                    .pulsable(Sonido.Abrir, Haptica.Toque, etiqueta = "Ordenar las fotos del móvil") { nav.ir(Ruta.Ordenar) }
                    .panel(Colores.Panel, 22.dp)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(Colores.Panel2), contentAlignment = Alignment.Center) { Icono(Iconos.ordenar, Colores.Iris, tam = 22.dp) }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    BasicText("Ordenar las fotos del móvil", style = fuerte(15.sp))
                    BasicText("Desliza: te la quedas, a una carpeta o a la papelera", style = texto(13.sp, Colores.Gris))
                }
                Icono(Iconos.derecha, Colores.Gris2, tam = 18.dp)
            }
        }
        if (vivas.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "vacio") {
                Column(Modifier.fillMaxWidth().padding(vertical = 40.dp).entrada(1, nueva), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(88.dp).clip(CircleShape).background(Colores.Panel2), contentAlignment = Alignment.Center) { Icono(Iconos.galeria, Colores.Iris, tam = 36.dp) }
                    Spacer(Modifier.height(18.dp))
                    BasicText("Aún no hay fotos", style = titulo(26.sp))
                    Spacer(Modifier.height(6.dp))
                    BasicText("Las que hagas con Iridia salen aquí, por días.", style = texto(15.sp, Colores.Gris))
                    Spacer(Modifier.height(20.dp))
                    Pildora("Hacer la primera", icono = Iconos.guia) { nav.alVisor() }
                }
            }
        }
        for ((dia, lista) in dias) {
            val base = orden
            orden += lista.size + 1
            item(span = { GridItemSpan(maxLineSpan) }, key = "dia-$dia") {
                Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp).entrada(base, nueva).animateItem(), verticalAlignment = Alignment.Bottom) {
                    BasicText(Textos.dia(dia, hoy), Modifier.weight(1f).semantics { heading() }, style = fuerte(17.sp))
                    BasicText(Textos.fotos(lista.size), style = texto(13.sp, Colores.Gris))
                }
            }
            itemsIndexed(lista, key = { _, t -> t.id }) { i, t ->
                val n = elegidas.indexOf(t.id)
                Celda(
                    amb, t, Modifier.entrada(base + 1 + i, nueva).animateItem(placementSpec = spring(0.8f, 380f, IntOffset.VisibilityThreshold)),
                    eligiendo = eligiendo, numero = if (n >= 0) n + 1 else null, alElegir = { tocarParaCollage(t) },
                )
            }
        }
        if (papelera.isNotEmpty() && !eligiendo) item(span = { GridItemSpan(maxLineSpan) }, key = "papelera") {
            val proxima = papelera.mapNotNull { Papelera.diasQueQuedan(it, acc.ahora()) }.minOrNull()
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 22.dp)
                    .pulsable(Sonido.Abrir, Haptica.Toque, etiqueta = "Abrir la papelera") { nav.ir(Ruta.Papelera) }
                    .panel(Colores.Panel, 22.dp)
                    .padding(horizontal = 18.dp, vertical = 16.dp)
                    .animateItem(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icono(Iconos.papelera, Colores.Gris)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    BasicText("Papelera · ${Textos.fotos(papelera.size)}", style = fuerte(15.sp))
                    BasicText(proxima?.let { "La primera se borra en ${Textos.dias(it)}" } ?: "Se borran solas a los 30 días", style = texto(13.sp, Colores.Gris))
                }
                Icono(Iconos.derecha, Colores.Gris2, tam = 18.dp)
            }
        }
    }
    // la barra de abajo al elegir para el collage
    AnimatedVisibility(
        eligiendo,
        Modifier.align(Alignment.BottomCenter),
        enter = slideInVertically(Muelles.espacial()) { it } + fadeIn(tween(160)),
        exit = slideOutVertically(tween(200)) { it } + fadeOut(tween(160)),
    ) {
        val n = elegidas.size
        Row(
            Modifier.fillMaxWidth().background(Colores.Fondo).padding(rellenoPagina(abajo = 16.dp, arriba = 10.dp)).panel(Colores.Panel, 28.dp).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedContent(n, transitionSpec = { (slideInVertically(Muelles.espacialRapido()) { -it } + fadeIn(tween(120))) togetherWith (slideOutVertically(tween(140)) { it } + fadeOut(tween(100))) }, label = "n") { k ->
                BasicText(if (k == 0) "Ninguna" else Textos.fotos(k), Modifier.padding(horizontal = 12.dp), style = fuerte(15.sp, if (k >= 2) Colores.Tinta else Colores.Gris))
            }
            Spacer(Modifier.weight(1f))
            Pildora("Hacer collage", icono = Iconos.collage, habilitado = n >= 2, alto = 50.dp, sonido = Sonido.Abrir) {
                val ids = elegidas.toList()
                dejarDeElegir()
                nav.ir(Ruta.Collage(ids))
            }
        }
    }
    }
}

@Composable
private fun Celda(amb: Ambiente, t: Toma, modifier: Modifier, eligiendo: Boolean = false, numero: Int? = null, alElegir: () -> Unit = {}) {
    val forma = RoundedCornerShape(14.dp)
    val escala by animateFloatAsState(if (numero != null) 0.9f else 1f, Muelles.rebote(), label = "e")
    Box(
        modifier
            .aspectRatio(3f / 4f)
            .pulsable(
                if (eligiendo) null else Sonido.Toque, if (eligiendo) null else Haptica.Toque, escala = 0.95f,
                etiqueta = if (eligiendo) (if (numero != null) "Quitar del collage" else "Añadir al collage") else "Abrir la foto de las ${Textos.hora(Textos.momento(t.momento, amb.acc.zona))}",
            ) { if (eligiendo) alElegir() else amb.nav.ir(Ruta.Foto(t.id)) }
            .graphicsLayer { scaleX = escala; scaleY = escala }
            .semantics {
                contentDescription = "Foto"
                stateDescription = listOfNotNull(if (t.estado == Toma.Estado.NUEVA) "por repasar" else null, if (t.favorita) "favorita" else null).joinToString(", ")
            }
            .compartido("foto-${t.id}", forma)
            .clip(forma),
    ) {
        FotoDe(amb.acc, t, Modifier.fillMaxSize(), lado = 320)
        if (t.estado == Toma.Estado.NUEVA) Box(
            Modifier.align(Alignment.TopEnd).padding(7.dp).size(14.dp).clip(CircleShape).background(Colores.Fondo.copy(alpha = 0.5f)).padding(3.dp).clip(CircleShape).background(Colores.Iris),
        )
        if (t.favorita) Box(Modifier.align(Alignment.BottomStart).padding(6.dp).size(24.dp).clip(CircleShape).background(Colores.Velo), contentAlignment = Alignment.Center) {
            Icono(Iconos.estrella, Colores.Iris, tam = 14.dp)
        }
        // al elegir para el collage: el anillo y el número de orden
        androidx.compose.animation.AnimatedVisibility(eligiendo, Modifier.fillMaxSize(), enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) {
            Box(Modifier.fillMaxSize().then(if (numero != null) Modifier.border(3.dp, Colores.Iris, forma) else Modifier.background(Colores.Fondo.copy(alpha = 0.18f)))) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(7.dp).size(26.dp).clip(CircleShape)
                        .background(if (numero != null) Colores.Iris else Colores.Velo)
                        .border(1.5.dp, if (numero != null) Colores.Iris else Colores.Tinta.copy(alpha = 0.7f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { if (numero != null) BasicText("$numero", style = cifras(13.sp, Colores.SobreIris)) }
            }
        }
    }
}
