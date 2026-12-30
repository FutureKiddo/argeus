package com.nocheconfy.argeus.ui.piezas

import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import com.nocheconfy.argeus.logica.Revelado
import com.nocheconfy.argeus.logica.Toma
import com.nocheconfy.argeus.ui.Acciones
import com.nocheconfy.argeus.ui.tema.Colores

/** Las fotos ya reveladas (miniaturas y vistas grandes): así al volver a una pantalla salen al momento. */
object Recuerdo {
    private val lru = object : LruCache<String, ImageBitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = runCatching { value.asAndroidBitmap().byteCount }.getOrDefault(1)
    }

    fun clave(t: Toma, r: Revelado, lado: Int) = "${t.id}|${t.archivo}|${r.hashCode()}|$lado"
    operator fun get(c: String): ImageBitmap? = lru.get(c)
    fun poner(c: String, b: ImageBitmap) { lru.put(c, b) }
    fun olvidar() = lru.evictAll()
}

/**
 * Una foto revelada a [lado] píxeles (el lado largo). Mientras se revela se ve el panel; al llegar aparece con un
 * fundido corto (si ya estaba revelada, sale al momento, sin fundido).
 */
@Composable
fun FotoDe(
    acc: Acciones,
    t: Toma,
    modifier: Modifier = Modifier,
    r: Revelado = t.revelado,
    lado: Int = 480,
    escala: ContentScale = ContentScale.Crop,
    filtro: ColorFilter? = null,
    descripcion: String? = null,
) {
    val clave = Recuerdo.clave(t, r, lado)
    val yaEstaba = remember(clave) { Recuerdo[clave] != null }
    val img by produceState(Recuerdo[clave], clave) {
        if (value == null) value = acc.miniatura(t, r, lado)?.also { Recuerdo.poner(clave, it) }
    }
    val alfa = remember(clave) { Animatable(if (yaEstaba) 1f else 0f) }
    LaunchedEffect(img) { if (img != null && alfa.value < 1f) alfa.animateTo(1f, tween(220)) }
    Box(modifier.background(Colores.Panel2)) {
        img?.let { Image(it, descripcion, Modifier.fillMaxSize().graphicsLayer { alpha = alfa.value }, contentScale = escala, colorFilter = filtro) }
    }
}

/**
 * Como [FotoDe] pero sin parpadeo entre revelados: mientras se revela el nuevo, se queda el anterior
 * (para el editor, donde cada ajuste pide otro revelado).
 */
@Composable
fun FotoQueSeQueda(
    acc: Acciones,
    t: Toma,
    r: Revelado,
    lado: Int,
    modifier: Modifier = Modifier,
    escala: ContentScale = ContentScale.Fit,
    alCambiar: (ImageBitmap) -> Unit = {},
) {
    val clave = Recuerdo.clave(t, r, lado)
    val ultima = remember(t.id) { arrayOfNulls<ImageBitmap>(1) }
    val actual by produceState(Recuerdo[clave] ?: ultima[0], clave) {
        val nueva = Recuerdo[clave] ?: acc.miniatura(t, r, lado)?.also { Recuerdo.poner(clave, it) }
        if (nueva != null) { value = nueva; ultima[0] = nueva; alCambiar(nueva) }
    }
    Box(modifier) {
        actual?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = escala) }
    }
}

/**
 * La foto de una guía (o su silueta) a [lado] píxeles, con su recuerdo: sale al momento la segunda vez.
 * Mientras llega se ve el panel.
 */
@Composable
fun FotoGuia(
    acc: Acciones,
    g: com.nocheconfy.argeus.logica.Guia,
    modifier: Modifier = Modifier,
    silueta: Boolean = false,
    lado: Int = 360,
    escala: ContentScale = ContentScale.Crop,
    alfa: Float = 1f,
    fondo: androidx.compose.ui.graphics.Color = Colores.Panel2,
) {
    val clave = "guia|${g.id}|${g.foto}|$silueta|$lado"
    val img by produceState(Recuerdo[clave], clave) {
        if (value == null) value = acc.imagenGuia(g, silueta, lado)?.also { Recuerdo.poner(clave, it) }
    }
    Box(modifier.background(fondo)) {
        img?.let { Image(it, null, Modifier.fillMaxSize().graphicsLayer { alpha = alfa }, contentScale = escala) }
    }
}
