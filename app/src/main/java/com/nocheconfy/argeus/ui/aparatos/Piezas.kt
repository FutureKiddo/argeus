package com.nocheconfy.argeus.ui.aparatos

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nocheconfy.argeus.ui.tema.Haptica
import com.nocheconfy.argeus.ui.tema.LocalMenosMovimiento
import com.nocheconfy.argeus.ui.tema.LocalSentidos
import com.nocheconfy.argeus.ui.tema.Sonido
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Aclarar u oscurecer un color hacia el blanco o el negro (0..1). */
fun Color.aclarar(t: Float) = lerp(this, Color.White, t)
fun Color.oscurecer(t: Float) = lerp(this, Color.Black, t)

/** Las texturas de los aparatos, hechas aquí con números (no son fotos de nada). */
object Texturas {
    /**
     * Rayas finas de metal cepillado, en claro y oscuro sobre transparente: cada fila con su brillo y una onda lenta a
     * lo largo (un número entero de vueltas, para que se repita sin costura).
     */
    val cepillado: ImageBitmap by lazy {
        val w = 512
        val h = 256
        val r = Random(11)
        val px = IntArray(w * h)
        for (y in 0 until h) {
            val fila = r.nextFloat() - 0.5f
            val vueltas = 1 + r.nextInt(3)
            val fase = r.nextFloat() * 6.283f
            for (x in 0 until w) {
                val lento = sin(x.toFloat() / w * 2f * PI.toFloat() * vueltas + fase) * 0.22f
                val v = fila * 0.75f + lento * 0.5f + (r.nextFloat() - 0.5f) * 0.18f
                val a = (abs(v) * 90f).toInt().coerceIn(0, 46)
                val c = if (v > 0f) 255 else 0
                px[y * w + x] = (a shl 24) or (c shl 16) or (c shl 8) or c
            }
        }
        Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    /** La chapa perforada del fondo de la vitrina: agujeritos en tresbolillo. */
    val chapa: ImageBitmap by lazy {
        val lado = 24
        val px = IntArray(lado * lado)
        fun agujero(cx: Float, cy: Float) {
            for (y in 0 until lado) for (x in 0 until lado) {
                // con la vuelta del borde, para que se repita sin costura
                var dx = abs(x + 0.5f - cx); if (dx > lado / 2f) dx = lado - dx
                var dy = abs(y + 0.5f - cy); if (dy > lado / 2f) dy = lado - dy
                val d = kotlin.math.sqrt(dx * dx + dy * dy)
                if (d < 2.6f) {
                    val a = ((2.6f - d) / 1.2f).coerceIn(0f, 1f)
                    val i = y * lado + x
                    val antes = (px[i] ushr 24) and 0xff
                    px[i] = (maxOf(antes, (a * 200).toInt()) shl 24)
                }
            }
        }
        agujero(6f, 6f)
        agujero(18f, 18f)
        Bitmap.createBitmap(px, lado, lado, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    fun pincel(img: ImageBitmap) = ShaderBrush(ImageShader(img, TileMode.Repeated, TileMode.Repeated))
}

/**
 * Una superficie de metal: el degradado de arriba abajo (luz arriba, sombra abajo), las rayas del cepillado, una franja
 * de brillo en diagonal y el canto (claro arriba, oscuro abajo). [cepillado] = 0 para el metal pulido o el plástico.
 */
fun Modifier.metal(base: Color, forma: Shape, cepillado: Float = 1f, brillo: Float = 1f, canto: Dp = 1.2.dp): Modifier = drawWithCache {
    val contorno = forma.createOutline(size, layoutDirection, this)
    val camino = Path().apply { addOutline(contorno) }
    val fondo = Brush.verticalGradient(
        0f to base.aclarar(0.22f * brillo), 0.18f to base.aclarar(0.08f * brillo), 0.62f to base,
        0.9f to base.oscurecer(0.12f), 1f to base.oscurecer(0.26f),
    )
    val franja = Brush.linearGradient(
        0f to Color.Transparent, 0.38f to Color.Transparent, 0.47f to Color.White.copy(alpha = 0.16f * brillo),
        0.53f to Color.White.copy(alpha = 0.05f * brillo), 0.62f to Color.Transparent, 1f to Color.Transparent,
        start = Offset(0f, 0f), end = Offset(size.width, size.height),
    )
    val rayas = Texturas.pincel(Texturas.cepillado)
    val grueso = canto.toPx()
    onDrawBehind {
        clipPath(camino) {
            drawRect(fondo)
            if (cepillado > 0f) drawRect(rayas, alpha = cepillado.coerceIn(0f, 1f))
            drawRect(franja)
        }
        // el canto: una línea clara por arriba y oscura por abajo, siguiendo la forma
        drawPath(camino, Brush.verticalGradient(0f to Color.White.copy(alpha = 0.55f), 0.5f to Color.White.copy(alpha = 0.05f), 1f to Color.Black.copy(alpha = 0.45f)), style = Stroke(grueso))
    }
}

/** La sombra de un aparato o una tecla sobre lo de debajo (un par de capas oscuras, un poco abajo). */
fun Modifier.sombraDe(forma: Shape, alto: Dp = 3.dp, fuerza: Float = 1f): Modifier = drawWithCache {
    val contorno = forma.createOutline(size, layoutDirection, this)
    val camino = Path().apply { addOutline(contorno) }
    val bajar = alto.toPx()
    onDrawBehind {
        for (k in 3 downTo 1) translate(0f, bajar * k / 3f) { drawPath(camino, Color.Black.copy(alpha = 0.16f * fuerza)) }
    }
}

/**
 * Una tecla de aparato: de metal o de plástico, con su relieve, que se hunde al pulsarla. [etiqueta] es lo que se
 * dice al pulsarla (y lo que buscan las pruebas). [contenido] recibe si está apretada.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Tecla(
    etiqueta: String,
    modifier: Modifier = Modifier,
    color: Color = Metales.Plata,
    forma: Shape = RoundedCornerShape(10.dp),
    cepillado: Float = 0.6f,
    sonido: Sonido? = Sonido.Tic,
    habilitada: Boolean = true,
    estado: String? = null,
    alPulsarLargo: (() -> Unit)? = null,
    alPulsar: () -> Unit,
    contenido: @Composable BoxScope.(apretada: Boolean) -> Unit = {},
) {
    val fuente = remember { MutableInteractionSource() }
    val apretada by fuente.collectIsPressedAsState()
    val sentidos = LocalSentidos.current
    val vista = LocalView.current
    val menos = LocalMenosMovimiento.current
    val hundida = apretada && !menos
    Box(
        modifier
            .sombraDe(forma, if (hundida) 1.dp else 3.dp)
            .metal(if (hundida) color.oscurecer(0.1f) else color, forma, cepillado, brillo = if (hundida) 0.4f else 1f)
            .combinedClickable(
                interactionSource = fuente,
                indication = null,
                enabled = habilitada,
                role = Role.Button,
                onClickLabel = etiqueta,
                onLongClick = alPulsarLargo?.let { f -> { sentidos.sentir(Haptica.Largo, vista); f() } },
            ) {
                sonido?.let(sentidos::oir)
                sentidos.sentir(Haptica.Toque, vista)
                alPulsar()
            }
            .then(if (estado != null) Modifier.semantics { stateDescription = estado } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize().offset(y = if (hundida) 1.dp else 0.dp), contentAlignment = Alignment.Center) { contenido(apretada) }
    }
}

/** Los colores de metal y plástico de los aparatos. */
object Metales {
    val Plata = Color(0xFFC7CBD1)
    val PlataOscura = Color(0xFF8D939C)
    val Cobre = Color(0xFFC9A592)
    val Grafito = Color(0xFF3B3E45)
    val Negro = Color(0xFF1B1C20)
    val Cristal = Color(0xFF07080A)

    /** El azul de las pantallas de los móviles de antes, de arriba abajo, con su brillo partido a la mitad. */
    val BarraAzul = Brush.verticalGradient(
        0f to Color(0xFF8FBBFF), 0.48f to Color(0xFF3F74E6), 0.5f to Color(0xFF2556C9), 1f to Color(0xFF4A86F0),
    )
    val BarraAzulOscura = Brush.verticalGradient(
        0f to Color(0xFF6E9DF0), 0.48f to Color(0xFF2B5BC8), 0.5f to Color(0xFF173FA6), 1f to Color(0xFF2F64D2),
    )
}

/**
 * La cruceta: el aro con sus cuatro flechas (izquierda y derecha cambian de cámara, arriba y abajo el zoom) y la tecla
 * del centro, que hace la foto.
 */
@Composable
fun Cruceta(
    modifier: Modifier = Modifier,
    lado: Dp = 124.dp,
    aro: Color = Metales.Plata,
    centro: Color = Metales.Cobre,
    alIzquierda: () -> Unit,
    alDerecha: () -> Unit,
    alArriba: () -> Unit,
    alAbajo: () -> Unit,
    alDisparar: () -> Unit,
) {
    val formaAro = RoundedCornerShape(lado * 0.3f)
    Box(modifier.size(lado), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().sombraDe(formaAro, 4.dp).metal(aro, formaAro, 0.4f))
        // el canal oscuro entre el aro y el centro
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension
            val dentro = r * 0.62f
            val o = Offset((size.width - dentro) / 2f, (size.height - dentro) / 2f)
            drawRoundRect(Color.Black.copy(alpha = 0.55f), o, Size(dentro, dentro), CornerRadius(dentro * 0.3f))
            // las flechitas grabadas
            val m = r * 0.095f
            val c = Color.Black.copy(alpha = 0.35f)
            fun flecha(cx: Float, cy: Float, dx: Float, dy: Float) {
                val p = Path().apply {
                    moveTo(cx + dx * m, cy + dy * m)
                    lineTo(cx - dx * m * 0.6f - dy * m * 0.8f, cy - dy * m * 0.6f - dx * m * 0.8f)
                    lineTo(cx - dx * m * 0.6f + dy * m * 0.8f, cy - dy * m * 0.6f + dx * m * 0.8f)
                    close()
                }
                drawPath(p, c)
            }
            flecha(size.width * 0.1f, size.height / 2f, -1f, 0f)
            flecha(size.width * 0.9f, size.height / 2f, 1f, 0f)
            flecha(size.width / 2f, size.height * 0.1f, 0f, -1f)
            flecha(size.width / 2f, size.height * 0.9f, 0f, 1f)
        }
        val zona = lado * 0.3f
        Zona("Cámara anterior", Modifier.align(Alignment.CenterStart).size(zona, lado * 0.5f), alIzquierda)
        Zona("Cámara siguiente", Modifier.align(Alignment.CenterEnd).size(zona, lado * 0.5f), alDerecha)
        Zona("Acercar", Modifier.align(Alignment.TopCenter).size(lado * 0.5f, zona), alArriba)
        Zona("Alejar", Modifier.align(Alignment.BottomCenter).size(lado * 0.5f, zona), alAbajo)
        Tecla(
            "Hacer la foto", Modifier.size(lado * 0.48f), color = centro, forma = RoundedCornerShape(lado * 0.13f),
            cepillado = 0.3f, sonido = null, alPulsar = alDisparar,
        )
    }
}

/** Una zona que se pulsa sin dibujo propio (las flechas del aro). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Zona(etiqueta: String, modifier: Modifier, alPulsar: () -> Unit) {
    val sentidos = LocalSentidos.current
    val vista = LocalView.current
    Box(
        modifier.combinedClickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClickLabel = etiqueta,
        ) { sentidos.oir(Sonido.Tic); sentidos.sentir(Haptica.Tic, vista); alPulsar() },
    )
}

/** La pila de la barra de estado, en puntos como la letra. [carga] 0..1. */
@Composable
fun Pila(carga: Float, modifier: Modifier = Modifier, color: Color = Color.White, punto: Dp = 2.dp) {
    Canvas(modifier.size(punto * 15, punto * 8)) {
        val p = punto.toPx()
        fun pt(x: Int, y: Int, w: Int = 1, h: Int = 1) = drawRect(color, Offset(x * p, y * p), Size(w * p, h * p))
        pt(0, 0, 13); pt(0, 7, 13); pt(0, 0, 1, 8); pt(12, 0, 1, 8); pt(13, 2, 2, 4)
        // tres rayas de 2 puntos con su hueco, dentro del marco
        val rayas = (carga.coerceIn(0f, 1f) * 3f + 0.5f).toInt()
        for (k in 0 until rayas) pt(2 + k * 3, 2, 2, 4)
    }
}

/** Las rayas de cobertura de la barra de estado (de mentira: es una cámara). */
@Composable
fun Cobertura(modifier: Modifier = Modifier, color: Color = Color.White, punto: Dp = 2.dp) {
    Canvas(modifier.size(punto * 11, punto * 8)) {
        val p = punto.toPx()
        for (k in 0 until 4) {
            val alto = 2 + k * 2
            drawRect(color, Offset((k * 3) * p, (8 - alto) * p), Size(2 * p, alto * p))
        }
    }
}

/** Un círculo de metal con un dibujo dentro (los botones redondos del canto del aparato). */
@Composable
fun BotonRedondoMetal(etiqueta: String, modifier: Modifier = Modifier, lado: Dp = 46.dp, color: Color = Metales.PlataOscura, alPulsar: () -> Unit, contenido: @Composable BoxScope.() -> Unit) {
    Tecla(etiqueta, modifier.size(lado), color = color, forma = CircleShape, cepillado = 0.2f, alPulsar = alPulsar) {
        Box(Modifier.fillMaxSize().padding(lado * 0.22f), contentAlignment = Alignment.Center) { contenido() }
    }
}
