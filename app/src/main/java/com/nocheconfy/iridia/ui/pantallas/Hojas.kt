package com.nocheconfy.iridia.ui.pantallas

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.nocheconfy.iridia.logica.Esqueleto
import com.nocheconfy.iridia.logica.Guia
import com.nocheconfy.iridia.logica.HUESOS
import com.nocheconfy.iridia.logica.PlanDisparo
import com.nocheconfy.iridia.ui.Ambiente
import com.nocheconfy.iridia.ui.piezas.Deslizador
import com.nocheconfy.iridia.ui.piezas.Etiqueta
import com.nocheconfy.iridia.ui.piezas.FotoGuia
import com.nocheconfy.iridia.ui.piezas.Interruptor
import com.nocheconfy.iridia.ui.piezas.Pildora
import com.nocheconfy.iridia.ui.piezas.PildoraOscura
import com.nocheconfy.iridia.ui.piezas.Seccion
import com.nocheconfy.iridia.ui.piezas.Segmentado
import com.nocheconfy.iridia.ui.piezas.panel
import com.nocheconfy.iridia.ui.tema.Colores
import com.nocheconfy.iridia.ui.tema.Haptica
import com.nocheconfy.iridia.ui.tema.Icono
import com.nocheconfy.iridia.ui.tema.Iconos
import com.nocheconfy.iridia.ui.tema.Muelles
import com.nocheconfy.iridia.ui.tema.Sonido
import com.nocheconfy.iridia.ui.tema.entrada
import com.nocheconfy.iridia.ui.tema.fuerte
import com.nocheconfy.iridia.ui.tema.pulsable
import com.nocheconfy.iridia.ui.tema.texto
import com.nocheconfy.iridia.ui.tema.titulo

/** Un esqueleto pequeño, para las tarjetas de pose. */
@Composable
fun DibujoPose(cuerpos: List<Esqueleto>, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val g = 2.6.dp.toPx()
        for (c in cuerpos) {
            for ((a, b) in HUESOS) {
                val pa = c.visible(a) ?: continue
                val pb = c.visible(b) ?: continue
                drawLine(color, Offset(pa.x * size.width, pa.y * size.height), Offset(pb.x * size.width, pb.y * size.height), g, StrokeCap.Round)
            }
            c.visible(com.nocheconfy.iridia.logica.Articulacion.NARIZ)?.let { n -> drawCircle(color, size.width * 0.06f, Offset(n.x * size.width, n.y * size.height)) }
        }
    }
}

/**
 * Tus guías: solo fotos de tu galería (tuyas o descargadas de Pinterest, Instagram…), no hay poses de serie. Cada
 * tarjeta enseña la foto y, si tiene persona, su postura; la puesta va en Iris. Debajo, cómo se ve en el visor.
 */
@Composable
fun ColumnScope.HojaGuias(amb: Ambiente) {
    val acc = amb.acc
    val e by acc.estado.collectAsState()
    val propias by acc.guias.collectAsState()
    val alto = LocalConfiguration.current.screenHeightDp.dp * 0.78f
    Column(Modifier.fillMaxWidth().height(alto).padding(horizontal = 20.dp)) {
        BasicText("Tus guías", style = titulo(30.sp))
        Spacer(Modifier.height(6.dp))
        BasicText("Fotos de tu galería que quieras repetir: la pose, el sitio o el encuadre. Al encajar, se dispara sola.", style = texto(14.sp, Colores.Gris))
        Spacer(Modifier.height(14.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (e.preparandoGuias > 0) {
                Preparando(e.preparandoGuias)
                Spacer(Modifier.height(12.dp))
            }
            if (propias.isEmpty() && e.preparandoGuias == 0) {
                Column(Modifier.fillMaxWidth().panel(Colores.Panel2, 24.dp).padding(22.dp).entrada(0), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icono(Iconos.galeria, Colores.Iris, tam = 34.dp)
                    Spacer(Modifier.height(10.dp))
                    BasicText("Aún no tienes guías", style = fuerte(17.sp))
                    Spacer(Modifier.height(4.dp))
                    BasicText("Elige una o varias fotos: puedes descargarlas de Pinterest o Instagram y luego buscarlas aquí.", style = texto(14.sp, Colores.Gris).copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    propias.chunked(3).forEachIndexed { fila, grupo ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            grupo.forEachIndexed { k, g ->
                                TarjetaGuia(amb, g, e.guia?.id == g.id, Modifier.weight(1f).entrada(fila * 3 + k))
                            }
                            repeat(3 - grupo.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                if (propias.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    BasicText("Mantén pulsada una guía para borrarla.", style = texto(12.sp, Colores.Gris2))
                }
            }
            e.guia?.let { g ->
                Seccion("Cómo se ve en la cámara")
                ComoSeVe(amb, g)
            }
            Spacer(Modifier.height(16.dp))
            if (propias.isEmpty()) Pildora("Añadir de tu galería", Modifier.fillMaxWidth(), icono = Iconos.galeria) { amb.elegirFotoGuia() }
            else PildoraOscura("Añadir de tu galería", Modifier.fillMaxWidth(), icono = Iconos.galeria) { amb.elegirFotoGuia() }
            Spacer(Modifier.height(20.dp))
        }
    }
}

/** «Preparando 2 guías…» con tres puntos que laten. */
@Composable
private fun Preparando(cuantas: Int) {
    // el latido es un bucle: en las pruebas (sin bucles) los puntos se quedan quietos
    val fase = if (com.nocheconfy.iridia.ui.tema.LocalBucles.current) {
        val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "prep")
        t.animateFloat(0f, 3f, androidx.compose.animation.core.infiniteRepeatable(tween(1200, easing = androidx.compose.animation.core.LinearEasing)), label = "fase").value
    } else 1.5f
    Row(
        Modifier.fillMaxWidth().panel(Colores.IrisHondo, 20.dp).padding(horizontal = 16.dp, vertical = 14.dp)
            .semantics(mergeDescendants = true) { stateDescription = "Preparando" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (k in 0..2) {
            val brillo = (1f - kotlin.math.abs(fase - k - 0.5f).coerceAtMost(1f)).coerceIn(0.25f, 1f)
            Box(Modifier.size(8.dp).clip(CircleShape).background(Colores.Iris.copy(alpha = brillo)))
            Spacer(Modifier.width(5.dp))
        }
        Spacer(Modifier.width(8.dp))
        BasicText(if (cuantas == 1) "Preparando tu guía…" else "Preparando $cuantas guías…", style = fuerte(15.sp, Colores.Iris))
    }
}

@Composable
private fun TarjetaGuia(amb: Ambiente, g: Guia, puesta: Boolean, modifier: Modifier) {
    val acc = amb.acc
    val borde by animateColorAsState(if (puesta) Colores.Iris else Colores.Panel2, Muelles.efecto(), label = "b")
    Box(
        modifier
            .aspectRatio(3f / 4f)
            .pulsable(
                Sonido.Toque, Haptica.Toque, etiqueta = if (puesta) "Guía puesta" else "Usar esta guía",
                alPulsarLargo = { acc.borrarGuia(g.id); amb.nav.avisar("Guía borrada") },
            ) {
                acc.usarGuia(g.copy(disparoSolo = amb.prefs().disparoSolo)); amb.nav.hoja = null
            }
            .semantics { stateDescription = if (puesta) "Puesta" else "" }
            .clip(RoundedCornerShape(18.dp))
            .background(borde)
            .padding(if (puesta) 3.dp else 0.dp)
            .clip(RoundedCornerShape(15.dp)),
    ) {
        FotoGuia(acc, g, Modifier.fillMaxSize(), lado = 320)
        if (g.cuerpos.isNotEmpty()) DibujoPose(g.cuerpos, Colores.Iris.copy(alpha = 0.9f), Modifier.fillMaxSize())
        Etiqueta(
            if (g.cuerpos.isNotEmpty()) "Pose" else "Sitio",
            Modifier.align(Alignment.BottomStart).padding(6.dp),
            fondo = Colores.Velo,
        )
    }
}

/** El modo (foto entera, silueta o postura), la fuerza, el espejo y si dispara sola. */
@Composable
private fun ComoSeVe(amb: Ambiente, g: Guia) {
    val acc = amb.acc
    val modos = g.modos
    Column(Modifier.fillMaxWidth().panel(Colores.Panel2, 22.dp).padding(14.dp)) {
        if (modos.size > 1) {
            Segmentado(modos.map { it.nombre }, modos.indexOf(g.modo).coerceAtLeast(0), Modifier.fillMaxWidth(), alto = 36.dp) { i ->
                acc.usarGuia(g.copy(modo = modos[i]))
            }
            Spacer(Modifier.height(6.dp))
        }
        Deslizador("Cuánto se ve", g.fuerza, rango = 0.1f..0.9f, cero = 0.45f, texto = { "${(it * 100).roundToInt()} %" }) { f ->
            acc.usarGuia(g.copy(fuerza = f))
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BasicText("En espejo", style = fuerte(15.sp))
                BasicText("Si en la foto mira al otro lado.", style = texto(13.sp, Colores.Gris))
            }
            Interruptor(g.espejo, "Guía en espejo") { acc.usarGuia(g.copy(espejo = it)) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BasicText("Disparar sola al encajar", style = fuerte(15.sp))
                BasicText("Espera un momento quieta y hace la foto.", style = texto(13.sp, Colores.Gris))
            }
            Interruptor(g.disparoSolo, "Disparar sola al encajar") { acc.usarGuia(g.copy(disparoSolo = it)) }
        }
    }
}

/** Cómo dispara: al momento, cuenta atrás, ráfaga o «varias» (fotos separadas para cambiar de pose). */
@Composable
fun ColumnScope.HojaPlan(amb: Ambiente) {
    val acc = amb.acc
    val e by acc.estado.collectAsState()
    val opciones = listOf(
        Triple(PlanDisparo.Ya, "Al momento", "La foto sale al pulsar."),
        Triple(PlanDisparo.CuentaAtras(3), "Cuenta atrás de 3 s", "Para que no se mueva al pulsar."),
        Triple(PlanDisparo.CuentaAtras(10), "Cuenta atrás de 10 s", "Te da tiempo a ponerte en la foto."),
        Triple(PlanDisparo.Rafaga(), "Ráfaga", "Diez fotos muy seguidas: para algo que se mueve."),
        Triple(PlanDisparo.Varias(), "Varias", "Cuatro fotos, una cada 3 segundos: cambia de pose entre una y otra."),
    )
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
        BasicText("Cómo dispara", style = titulo(30.sp))
        Spacer(Modifier.height(16.dp))
        opciones.forEachIndexed { i, (plan, nombre, que) ->
            val sel = e.plan == plan
            val fondo by animateColorAsState(if (sel) Colores.Iris else Colores.Panel2, Muelles.efecto(), label = "f")
            val tinta = if (sel) Colores.SobreIris else Colores.Tinta
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .entrada(i)
                    .pulsable(Sonido.Toque, Haptica.Toque, etiqueta = nombre) { acc.plan(plan); amb.nav.hoja = null }
                    .panel(fondo, 20.dp)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .semantics(mergeDescendants = true) { stateDescription = if (sel) "Elegido" else "" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icono(
                    when (plan) { PlanDisparo.Ya -> Iconos.hecho; is PlanDisparo.CuentaAtras -> Iconos.reloj; is PlanDisparo.Rafaga -> Iconos.rafaga; is PlanDisparo.Varias -> Iconos.varias },
                    tinta,
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    BasicText(nombre, style = fuerte(16.sp, tinta))
                    BasicText(que, style = texto(13.sp, tinta.copy(alpha = 0.72f)))
                }
                if (sel) Box(Modifier.size(10.dp).clip(CircleShape).background(Colores.SobreIris))
            }
        }
    }
}
