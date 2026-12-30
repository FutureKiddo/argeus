package com.nocheconfy.argeus.ui.pantallas

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nocheconfy.argeus.logica.Papelera
import com.nocheconfy.argeus.logica.Toma
import com.nocheconfy.argeus.ui.Ambiente
import com.nocheconfy.argeus.ui.Textos
import com.nocheconfy.argeus.ui.piezas.FotoDe
import com.nocheconfy.argeus.ui.piezas.Pildora
import com.nocheconfy.argeus.ui.piezas.PildoraOscura
import com.nocheconfy.argeus.ui.piezas.panel
import com.nocheconfy.argeus.ui.tema.Colores
import com.nocheconfy.argeus.ui.tema.Haptica
import com.nocheconfy.argeus.ui.tema.Icono
import com.nocheconfy.argeus.ui.tema.Iconos
import com.nocheconfy.argeus.ui.tema.LocalMenosMovimiento
import com.nocheconfy.argeus.ui.tema.LocalSentidos
import com.nocheconfy.argeus.ui.tema.Muelles
import com.nocheconfy.argeus.ui.tema.Sonido
import com.nocheconfy.argeus.ui.tema.entrada
import com.nocheconfy.argeus.ui.tema.fuerte
import com.nocheconfy.argeus.ui.tema.pulsable
import com.nocheconfy.argeus.ui.tema.texto
import com.nocheconfy.argeus.ui.tema.titulo

/** Las fotos de la papelera salen apagadas (casi sin color): se ve que no cuentan, pero se reconocen. */
private val Apagada = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.25f) })

/**
 * La papelera: lo que se descartó al repasar, con los días que le quedan a cada foto.
 * Se tocan las que se quieren salvar (se marcan con el anillo de Iris) y «Recuperar» las devuelve al carrete.
 * «Vaciar» pide confirmación antes de borrar para siempre.
 */
@Composable
fun PantallaPapelera(amb: Ambiente) {
    val acc = amb.acc
    val nav = amb.nav
    val sentidos = LocalSentidos.current
    val vista = LocalView.current
    val tomas by acc.tomas.collectAsState()
    val ahora = acc.ahora()
    val fuera = tomas.filter { it.estado == Toma.Estado.DESCARTADA }.sortedByDescending { it.descartadaEn ?: it.momento }
    val elegidas = remember { mutableStateListOf<String>() }
    // las que ya no están (recuperadas o borradas) dejan de estar elegidas
    elegidas.retainAll(fuera.map { it.id }.toSet())
    var confirmar by remember { mutableStateOf(false) }
    if (fuera.isEmpty()) confirmar = false
    val nueva = recienAbierta()

    fun recuperar(ids: List<String>) {
        ids.forEach { acc.decidir(it, Toma.Estado.GUARDADA) }
        elegidas.clear()
        sentidos.las2(Sonido.Guardar, Haptica.Confirmar, vista)
        nav.avisar(if (ids.size == 1) "Foto recuperada" else "${ids.size} fotos recuperadas", "Deshacer") {
            ids.forEach { acc.decidir(it, Toma.Estado.DESCARTADA) }
        }
    }

    Box(Modifier.fillMaxSize()) {
        val relleno = rellenoPagina(abajo = if (elegidas.isNotEmpty()) 120.dp else 32.dp)
        LazyVerticalGrid(
            GridCells.Adaptive(112.dp),
            Modifier.fillMaxSize(),
            contentPadding = relleno,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "cabecera") {
                Cabecera(amb) {
                    if (fuera.isNotEmpty()) PildoraOscura("Vaciar", alto = 44.dp, tinta = Colores.Aviso, icono = Iconos.papelera) { confirmar = !confirmar }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }, key = "titulo") {
                Column(Modifier.padding(bottom = 14.dp).entrada(0, nueva)) {
                    BasicText("Papelera", Modifier.semantics { heading() }, style = titulo(38.sp))
                    Spacer(Modifier.height(4.dp))
                    BasicText(
                        if (fuera.isEmpty()) "Se borra sola a los ${Papelera.DIAS} días" else "${Textos.fotos(fuera.size)} · se borran solas a los ${Papelera.DIAS} días",
                        style = texto(15.sp, Colores.Gris),
                    )
                }
            }
            // la confirmación de vaciar se abre aquí mismo, sin ventana encima
            item(span = { GridItemSpan(maxLineSpan) }, key = "confirmar") {
                AnimatedVisibility(
                    confirmar,
                    enter = expandVertically(Muelles.espacial()) + fadeIn(tween(160)),
                    exit = shrinkVertically(Muelles.efecto()) + fadeOut(tween(120)),
                ) {
                    Column(Modifier.padding(bottom = 14.dp).fillMaxWidth().panel(Colores.Panel2, 24.dp).padding(18.dp)) {
                        BasicText("¿Borrar ${Textos.fotos(fuera.size)} para siempre?", style = fuerte(17.sp))
                        Spacer(Modifier.height(4.dp))
                        BasicText("No se pueden recuperar después.", style = texto(14.sp, Colores.Gris))
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PildoraOscura("Cancelar", Modifier.weight(1f), alto = 48.dp, sonido = Sonido.Cerrar) { confirmar = false }
                            Pildora("Borrar", Modifier.weight(1f), fondo = Colores.Aviso, tinta = Colores.Fondo, alto = 48.dp, sonido = Sonido.Pasar, haptica = Haptica.Rechazar) {
                                val n = acc.vaciarPapelera()
                                confirmar = false
                                nav.avisar(if (n == 1) "1 foto borrada" else "$n fotos borradas")
                            }
                        }
                    }
                }
            }
            if (fuera.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "vacia") {
                    Column(Modifier.fillMaxWidth().padding(vertical = 48.dp).entrada(1, nueva), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(88.dp).clip(CircleShape).background(Colores.Panel2), contentAlignment = Alignment.Center) {
                            Icono(Iconos.papelera, Colores.Iris, tam = 34.dp)
                        }
                        Spacer(Modifier.height(18.dp))
                        BasicText("La papelera está vacía", style = titulo(24.sp))
                        Spacer(Modifier.height(6.dp))
                        BasicText("Lo que descartes al repasar queda aquí ${Papelera.DIAS} días.", style = texto(15.sp, Colores.Gris))
                        Spacer(Modifier.height(20.dp))
                        PildoraOscura("Volver", sonido = Sonido.Cerrar) { nav.volver() }
                    }
                }
            }
            itemsIndexed(fuera, key = { _, t -> t.id }) { i, t ->
                val quedan = Papelera.diasQueQuedan(t, ahora) ?: Papelera.DIAS
                CeldaPapelera(
                    amb, t, quedan, t.id in elegidas,
                    Modifier
                        .entrada(2 + i, nueva)
                        .animateItem(
                            fadeInSpec = tween(180),
                            placementSpec = spring(0.8f, 380f, IntOffset.VisibilityThreshold),
                            fadeOutSpec = tween(160),
                        ),
                ) { if (t.id in elegidas) elegidas.remove(t.id) else elegidas.add(t.id) }
            }
        }

        // abajo, cuando hay alguna elegida: «Todas» y «Recuperar N»
        AnimatedVisibility(
            elegidas.isNotEmpty(),
            Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(Muelles.espacial()) { it } + fadeIn(tween(140)),
            exit = slideOutVertically(Muelles.efecto()) { it } + fadeOut(tween(120)),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Colores.Fondo.copy(alpha = 0.92f))
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val todas = elegidas.size == fuera.size
                PildoraOscura(if (todas) "Ninguna" else "Todas", Modifier.weight(1f), sonido = Sonido.Tic, haptica = Haptica.Tic) {
                    if (todas) elegidas.clear() else { elegidas.clear(); elegidas.addAll(fuera.map { it.id }) }
                }
                Pildora("Recuperar ${elegidas.size}", Modifier.weight(1.4f), icono = Iconos.deshacer, alto = 52.dp, sonido = null, haptica = null) {
                    recuperar(elegidas.toList())
                }
            }
        }
    }
}

@Composable
private fun CeldaPapelera(amb: Ambiente, t: Toma, quedan: Int, elegida: Boolean, modifier: Modifier, alTocar: () -> Unit) {
    val menos = LocalMenosMovimiento.current
    val forma = RoundedCornerShape(14.dp)
    // al elegirla se encoge un poco dentro de su hueco, con un anillo de Iris (como una hoja de contactos marcada)
    val e by animateFloatAsState(if (elegida && !menos) 0.9f else 1f, Muelles.espacialRapido(), label = "elegida")
    val anillo by animateFloatAsState(if (elegida) 1f else 0f, Muelles.efecto(), label = "anillo")
    Box(
        modifier
            .aspectRatio(3f / 4f)
            .pulsable(Sonido.Tic, Haptica.Tic, escala = 0.95f, etiqueta = if (elegida) "Quitar de las elegidas" else "Elegir esta foto", alPulsar = alTocar)
            .semantics {
                contentDescription = "Foto descartada"
                selected = elegida
                stateDescription = "Quedan ${Textos.dias(quedan)}"
            },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { scaleX = e; scaleY = e }
                .clip(forma)
                .border(3.dp * anillo, Colores.Iris.copy(alpha = anillo), forma),
        ) {
            FotoDe(amb.acc, t, Modifier.fillMaxSize(), lado = 320, filtro = if (elegida) null else Apagada)
            // los días que le quedan: en rojo suave cuando ya son pocos
            BasicText(
                Textos.dias(quedan),
                Modifier.align(Alignment.BottomStart).padding(6.dp).clip(CircleShape).background(Colores.Velo).padding(horizontal = 9.dp, vertical = 4.dp),
                style = fuerte(12.sp, if (quedan <= 3) Colores.Aviso else Colores.Tinta),
            )
        }
        AnimatedVisibility(
            elegida,
            Modifier.align(Alignment.TopEnd).padding(7.dp),
            enter = scaleIn(Muelles.espacialRapido(), initialScale = 0.4f) + fadeIn(tween(100)),
            exit = scaleOut(Muelles.efecto(), targetScale = 0.4f) + fadeOut(tween(100)),
        ) {
            Box(Modifier.size(24.dp).clip(CircleShape).background(Colores.Iris), contentAlignment = Alignment.Center) {
                Icono(Iconos.hecho, Colores.SobreIris, tam = 15.dp)
            }
        }
    }
}
