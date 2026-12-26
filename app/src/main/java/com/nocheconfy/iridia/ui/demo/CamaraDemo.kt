package com.nocheconfy.iridia.ui.demo

import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.nocheconfy.iridia.revelado.Revelar
import com.nocheconfy.iridia.ui.LocalVivo
import com.nocheconfy.iridia.ui.LookVivo
import com.nocheconfy.iridia.ui.tema.LocalBucles
import kotlin.math.roundToInt

/**
 * La «cámara» de la demostración: una escena pintada por nosotros con el look de la película encima
 * (la misma matriz que se pone a la cámara de verdad). Se mueve muy despacio, como un pulso en la mano.
 * Con la cámara de prueba ([AccionesDemo.prueba]), enseña la parte de la foto hacia la que «mira».
 * En los móviles con Android 13 o más, el look va entero en la GPU, como en la cámara de verdad.
 */
@Composable
fun ImagenDemo(modifier: Modifier, matriz: FloatArray, escena: Escenas.Escena = AccionesDemo.ESCENA_VISOR, demo: AccionesDemo? = null) {
    val filtro = remember(matriz.contentHashCode()) { ColorFilter.colorMatrix(ColorMatrix(matriz)) }
    val bucles = LocalBucles.current
    val vivo = LocalVivo.current
    // la GPU, si la hay (en las pruebas con Robolectric no se usa: allí no se pinta)
    val look = remember { if (Build.VERSION.SDK_INT >= 33 && Build.FINGERPRINT != "robolectric") runCatching { LookVivo() }.getOrNull() else null }
    var falla by remember { mutableStateOf(false) }
    val conGpu = look != null && !falla
    var tiempo by remember { mutableFloatStateOf(0f) }
    if (conGpu && bucles && vivo.animado) LaunchedEffect(vivo) {
        val t0 = System.nanoTime()
        while (true) { withFrameNanos { }; tiempo = (System.nanoTime() - t0) / 1e9f; kotlinx.coroutines.delay(30) }
    }
    val gpu = Modifier.graphicsLayer {
        if (conGpu && Build.VERSION.SDK_INT >= 33) {
            try {
                look!!.preparar(vivo, size.width.roundToInt(), size.height.roundToInt())
                renderEffect = look.efecto(tiempo).asComposeRenderEffect()
            } catch (e: Throwable) {
                renderEffect = null
                falla = true
            }
        }
    }

    val p = demo?.prueba
    if (p != null) {
        val mirada by demo!!.mirada.collectAsState()
        val m = mirada ?: return
        val img = remember(m.foto) { p.foto(m.foto)?.let { Revelar.aBitmap(it).asImageBitmap() } } ?: return
        val r = p.recorte(m)
        Canvas(modifier.clipToBounds().then(gpu).fillMaxSize()) {
            drawImage(
                img,
                srcOffset = IntOffset((r.x * img.width).roundToInt().coerceIn(0, img.width - 1), (r.y * img.height).roundToInt().coerceIn(0, img.height - 1)),
                srcSize = IntSize((r.ancho * img.width).roundToInt().coerceIn(1, img.width), (r.alto * img.height).roundToInt().coerceIn(1, img.height)),
                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                colorFilter = if (conGpu) null else filtro,
            )
        }
        return
    }

    val img = remember(escena) { Revelar.aBitmap(Escenas.pintar(escena, 600, 800, 7)).asImageBitmap() }
    val pulso = if (bucles) {
        val t = rememberInfiniteTransition(label = "pulso")
        t.animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Reverse), label = "deriva").value
    } else 0.5f
    Image(
        img,
        null,
        modifier
            .clipToBounds()
            .graphicsLayer {
                val e = 1.06f
                scaleX = e; scaleY = e
                translationX = (pulso - 0.5f) * size.width * 0.03f
                translationY = (0.5f - pulso) * size.height * 0.015f
            }
            .then(gpu)
            .fillMaxSize(),
        contentScale = ContentScale.Crop,
        colorFilter = if (conGpu) null else filtro,
    )
}
