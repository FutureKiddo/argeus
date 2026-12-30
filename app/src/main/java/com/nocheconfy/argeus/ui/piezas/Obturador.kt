package com.nocheconfy.argeus.ui.piezas

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nocheconfy.argeus.ui.tema.Colores
import com.nocheconfy.argeus.ui.tema.Haptica
import com.nocheconfy.argeus.ui.tema.LocalBucles
import com.nocheconfy.argeus.ui.tema.LocalMenosMovimiento
import com.nocheconfy.argeus.ui.tema.LocalSentidos
import com.nocheconfy.argeus.ui.tema.Muelles

/**
 * El obturador de Argeus: un disco lila (Colores.Iris) dentro de un aro de colores.
 * - [luz] (0..1): cuánto coincides con la guía. El aro se va llenando alrededor y, al encajar, gira despacio.
 * - [disparos]: cada vez que sube, el aro se abre y se apaga (la foto ya está hecha).
 * - Al pulsar, el disco se hunde; con [ocupado] (cuenta atrás, ráfaga) el disco se hace un cuadrado redondeado: tocar para.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Obturador(
    luz: Float?,
    disparos: Int,
    ocupado: Boolean,
    modifier: Modifier = Modifier,
    tam: Dp = 84.dp,
    habilitado: Boolean = true,
    alPulsarLargo: (() -> Unit)? = null,
    alPulsar: () -> Unit,
) {
    val sentidos = LocalSentidos.current
    val vista = LocalView.current
    val menos = LocalMenosMovimiento.current
    val bucles = LocalBucles.current
    val toque = remember { MutableInteractionSource() }
    val pulsado by toque.collectIsPressedAsState()
    val hundir by animateFloatAsState(if (pulsado) 0.86f else 1f, Muelles.espacialRapido(), label = "hundir")
    val llenado by animateFloatAsState(luz ?: 1f, Muelles.efectoLento(), label = "llenado")
    val cuadrado by animateFloatAsState(if (ocupado) 1f else 0f, Muelles.espacial(), label = "cuadrado")
    val encaja = luz != null && luz >= 0.98f

    // el aro que se abre al disparar
    val onda = remember { Animatable(1f) }
    LaunchedEffect(disparos) {
        if (disparos == 0 || menos) return@LaunchedEffect
        onda.snapTo(0f)
        onda.animateTo(1f, tween(520))
    }
    // el arcoíris gira cuando encaja (y siempre muy despacio si no hay guía: está «vivo»)
    val giroInfinito = if (bucles && encaja) rememberInfiniteTransition(label = "giro").animateFloat(0f, 360f, infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart), label = "g") else null
    val giro = giroInfinito?.value ?: 0f
    val latido = if (bucles && encaja) rememberInfiniteTransition(label = "latido").animateFloat(1f, 1.05f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "l") else null

    Box(
        modifier
            .size(tam)
            .semantics {
                contentDescription = "Hacer la foto"
                stateDescription = when {
                    ocupado -> "Disparando"
                    luz == null -> ""
                    encaja -> "Encaja con la guía"
                    else -> "Aún no encaja"
                }
            }
            .combinedClickable(
                interactionSource = toque,
                indication = null,
                enabled = habilitado,
                role = Role.Button,
                onClickLabel = if (ocupado) "Parar" else "Hacer la foto",
                onLongClick = alPulsarLargo?.let { f -> { sentidos.sentir(Haptica.Largo, vista); f() } },
            ) { alPulsar() },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(tam)) {
            val r = size.minDimension / 2
            val grosor = r * 0.085f
            val anillo = r - grosor / 2 - r * 0.02f
            val arco = Brush.sweepGradient(Colores.Arcoiris, center)
            // el fondo del aro (apagado) y lo que va llenando el arcoíris
            drawCircle(Colores.Panel3, anillo, style = Stroke(grosor))
            rotate(giro - 90f) {
                drawArc(arco, 0f, 360f * llenado.coerceIn(0f, 1f), false, topLeft = Offset(center.x - anillo, center.y - anillo), size = androidx.compose.ui.geometry.Size(anillo * 2, anillo * 2), style = Stroke(grosor, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            }
            // la onda del disparo
            if (onda.value < 1f) {
                val k = onda.value
                drawCircle(arco, anillo * (1f + 0.45f * k), alpha = (1f - k) * 0.9f, style = Stroke(grosor * (1f - k * 0.6f)))
            }
            // el disco: círculo que se vuelve cuadrado redondeado cuando está ocupado
            val e = hundir * (latido?.value ?: 1f)
            val lado = (anillo - grosor * 1.25f) * e * (1f - 0.32f * cuadrado)
            val radio = lado * (1f - 0.68f * cuadrado)
            drawRoundRect(
                Colores.Iris,
                topLeft = Offset(center.x - lado, center.y - lado),
                size = androidx.compose.ui.geometry.Size(lado * 2, lado * 2),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(radio, radio),
                alpha = if (habilitado) 1f else 0.4f,
            )
        }
    }
}

