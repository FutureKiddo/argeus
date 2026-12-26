package com.nocheconfy.iridia.revelado

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.res.ResourcesCompat
import com.nocheconfy.iridia.R
import com.nocheconfy.iridia.logica.Collage
import com.nocheconfy.iridia.logica.Hueco
import com.nocheconfy.iridia.logica.TextoMarco
import com.nocheconfy.iridia.logica.Toma
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pinta un collage a tamaño de redes (2160 px de ancho) con las fotos ya reveladas (cada una con su look) y lo guarda
 * en la galería, en Imágenes/Iridia. Las fotos se recortan desde el centro para llenar su hueco.
 */
object Collagista {

    /** El collage como imagen. [fotos] va en el orden de [Collage.fotos] (null = esa no se pudo abrir: hueco vacío). */
    fun pintar(contexto: Context?, c: Collage, fotos: List<Bitmap?>, ancho: Int = com.nocheconfy.iridia.logica.FormatoCollage.ANCHO): Bitmap {
        val alto = (ancho / c.formato.relacion).roundToInt()
        val lienzo = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888)
        val cv = Canvas(lienzo)
        cv.drawColor(c.fondo)
        val radio = c.esquinas * ancho
        val pintura = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val vacio = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (c.fondoClaro) 0x14000000 else 0x22FFFFFF }
        for (h in c.huecos()) {
            val r = RectF(h.x * ancho, h.y * alto, h.derecha * ancho, h.abajo * alto)
            cv.save()
            if (h.giro != 0f) cv.rotate(h.giro, r.centerX(), r.centerY())
            val foto: RectF
            if (h.instantanea) {
                // la tarjeta blanca con su sombra suave, como apoyada en la mesa
                val sombra = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFAFAF7.toInt(); setShadowLayer(ancho * 0.012f, 0f, ancho * 0.006f, 0x55000000) }
                cv.drawRoundRect(r, ancho * 0.004f, ancho * 0.004f, sombra)
                val d = h.dentro()
                foto = RectF(r.left + d.x * r.width(), r.top + d.y * r.height(), r.left + d.derecha * r.width(), r.top + d.abajo * r.height())
            } else foto = r
            val b = fotos.getOrNull(h.foto)
            val forma = Path().apply { addRoundRect(foto, if (h.instantanea) 0f else radio, if (h.instantanea) 0f else radio, Path.Direction.CW) }
            if (b == null) cv.drawPath(forma, vacio)
            else {
                cv.save()
                cv.clipPath(forma)
                cv.drawBitmap(b, recorteCentrado(b.width, b.height, foto.width(), foto.height()), foto, pintura)
                cv.restore()
            }
            cv.restore()
        }
        val textos = c.textos()
        if (textos.isNotEmpty()) {
            val negrita = contexto?.let { ResourcesCompat.getFont(it, R.font.intertight_800) } ?: Typeface.DEFAULT_BOLD
            val normal = contexto?.let { ResourcesCompat.getFont(it, R.font.inter_400) } ?: Typeface.DEFAULT
            val tinta = if (c.fondoClaro) 0xFF0A0A0B.toInt() else 0xFFF5F5F7.toInt()
            for (t in textos) {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = tinta
                    textSize = t.tamano * ancho
                    typeface = if (t.negrita) negrita else normal
                    letterSpacing = if (t.negrita) -0.03f else 0f
                    textAlign = when (t.alinear) {
                        TextoMarco.Alinear.IZQUIERDA -> Paint.Align.LEFT
                        TextoMarco.Alinear.CENTRO -> Paint.Align.CENTER
                        TextoMarco.Alinear.DERECHA -> Paint.Align.RIGHT
                    }
                }
                cv.drawText(t.texto, t.x * ancho, t.y * alto, p)
            }
        }
        return lienzo
    }

    /** La parte central de una foto de bw×bh que llena un hueco de w×h sin deformarla. */
    fun recorteCentrado(bw: Int, bh: Int, w: Float, h: Float): Rect {
        val foto = bw.toFloat() / bh
        val hueco = w / h
        return if (foto > hueco) {
            val nw = (bh * hueco).roundToInt()
            Rect((bw - nw) / 2, 0, (bw - nw) / 2 + nw, bh)
        } else {
            val nh = (bw / hueco).roundToInt()
            Rect(0, (bh - nh) / 2, bw, (bh - nh) / 2 + nh)
        }
    }

    /** Revela cada foto al tamaño que necesita su hueco, pinta el collage y lo guarda en la galería. Lento: fuera del hilo principal. */
    fun guardar(contexto: Context, c: Collage, tomas: List<Toma>): Uri {
        val (ancho, alto) = c.formato.pixeles()
        val necesario = c.huecos().groupBy { it.foto }.mapValues { (_, hs) -> hs.maxOf { h -> max(h.ancho * ancho, h.alto * alto) } }
        val fotos = c.fotos.mapIndexed { i, id ->
            val t = tomas.firstOrNull { it.id == id } ?: return@mapIndexed null
            val lado = ((necesario[i] ?: 1000f) * 1.15f).roundToInt().coerceIn(320, 2600)
            runCatching { Revelar.miniatura(File(t.archivo), t.revelado, lado) }.getOrNull()
        }
        val imagen = pintar(contexto, c, fotos, ancho)
        val valores = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "Iridia_collage_" + System.currentTimeMillis() + ".jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Iridia")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val cr = contexto.contentResolver
        val uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, valores) ?: error("La galería no deja guardar")
        cr.openOutputStream(uri)?.use { imagen.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        cr.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        return uri
    }

    /** Para que las pruebas sepan cuántas veces sale cada foto (el fotomatón pone dos tiras iguales). */
    fun usos(c: Collage): Map<Int, Int> = c.huecos().groupingBy(Hueco::foto).eachCount()
}
