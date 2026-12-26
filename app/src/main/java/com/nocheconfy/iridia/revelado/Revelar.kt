package com.nocheconfy.iridia.revelado

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.res.ResourcesCompat
import androidx.exifinterface.media.ExifInterface
import com.nocheconfy.iridia.R
import com.nocheconfy.iridia.camara.Lector
import com.nocheconfy.iridia.logica.DatosToma
import com.nocheconfy.iridia.logica.Horizonte
import com.nocheconfy.iridia.logica.Imagen
import com.nocheconfy.iridia.logica.Lut3D
import com.nocheconfy.iridia.logica.Maquetador
import com.nocheconfy.iridia.logica.Pelicula
import com.nocheconfy.iridia.logica.Revelado
import com.nocheconfy.iridia.logica.TextoMarco
import java.io.File
import kotlin.math.roundToInt

/**
 * El revelado final en el móvil: abre el original, lo endereza y recorta, le aplica el look (tabla 3D + efectos),
 * lo pone en su marco y lo guarda en la galería (Imágenes/Iridia) con sus datos EXIF. El original no se toca.
 */
object Revelar {
    /** Lado largo máximo del revelado (memoria: los efectos usan tres capas en coma flotante). */
    const val LADO = 3072

    fun aImagen(b: Bitmap): Imagen {
        val px = IntArray(b.width * b.height)
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        return Imagen(b.width, b.height, px)
    }

    fun aBitmap(i: Imagen): Bitmap = Bitmap.createBitmap(i.pixeles, i.ancho, i.alto, Bitmap.Config.ARGB_8888)

    /** Una miniatura revelada (para la galería y el editor): rápida. */
    fun miniatura(original: File, r: Revelado, lado: Int = 480): Bitmap? {
        val b = Lector.leer(original, lado) ?: return null
        return aBitmap(r.revelar(aImagen(geometria(b, r))))
    }

    /** Giro y recorte del revelado sobre un bitmap. */
    fun geometria(b: Bitmap, r: Revelado): Bitmap {
        var actual = b
        if (r.giro != 0f) {
            val m = Matrix().apply { postRotate(r.giro) }
            val girado = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
            // lo que se ve sin esquinas vacías: centrado y encogido
            val k = Horizonte.escalaDentroDeGiro(b.width, b.height, r.giro, b.width.toFloat() / b.height)
            val w = (b.width * k).roundToInt()
            val h = (b.height * k).roundToInt()
            actual = Bitmap.createBitmap(girado, (girado.width - w) / 2, (girado.height - h) / 2, w, h)
        }
        r.recorte?.let { rec ->
            val (x, y, w, h) = rec.ajustado().enPixeles(actual.width, actual.height).toList()
            actual = Bitmap.createBitmap(actual, x.coerceIn(0, actual.width - 1), y.coerceIn(0, actual.height - 1), w.coerceAtMost(actual.width - x), h.coerceAtMost(actual.height - y))
        }
        return actual
    }

    /** Revela y guarda en la galería. Lento (segundos): fuera del hilo principal. */
    fun exportar(contexto: Context, original: File, r: Revelado, datos: DatosToma): Uri {
        val b = Lector.leer(original, LADO) ?: error("No se puede abrir la foto")
        val geo = geometria(b, r)
        val lut = Lut3D.desde(r.ajustesFinales(), 33)
        val peli = Pelicula.porId(r.pelicula)
        var revelada = aBitmap(r.efectosFinales().aplicar(lut.aplicar(aImagen(geo))))
        // las cámaras de antes sacaban fotos pequeñas: la foto final tiene sus megapíxeles
        peli.ladoMaximo?.let { lm ->
            val lado = maxOf(revelada.width, revelada.height)
            if (lado > lm) {
                val k = lm.toFloat() / lado
                revelada = Bitmap.createScaledBitmap(revelada, (revelada.width * k).roundToInt(), (revelada.height * k).roundToInt(), true)
            }
        }
        // Ultra HDR: el mapa de ganancia de la cámara se conserva si la foto no cambia de forma (sin marco ni otra resolución)
        if (datos.ultraHdr && android.os.Build.VERSION.SDK_INT >= 34 && r.marco == com.nocheconfy.iridia.logica.Marco.Ninguno && peli.ladoMaximo == null) {
            runCatching { geo.gainmap?.let { revelada.gainmap = it } }
        }
        val conDatos = datos.copy(pelicula = datos.pelicula ?: peli.nombre.takeIf { r.pelicula != Pelicula.NATURAL.id })
        val final = enMarco(contexto, revelada, r, conDatos)

        val nombre = "Iridia_" + System.currentTimeMillis() + ".jpg"
        val valores = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, nombre)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Iridia")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val cr = contexto.contentResolver
        val uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, valores) ?: error("La galería no deja guardar")
        cr.openOutputStream(uri)?.use { final.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        // los datos de la toma (sin la ubicación: no se comparte dónde estabas)
        cr.openFileDescriptor(uri, "rw")?.use { fd ->
            val de = ExifInterface(original)
            val a = ExifInterface(fd.fileDescriptor)
            for (tag in listOf(
                ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_F_NUMBER,
                ExifInterface.TAG_EXPOSURE_TIME, ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, ExifInterface.TAG_FOCAL_LENGTH,
                ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
            )) de.getAttribute(tag)?.let { a.setAttribute(tag, it) }
            a.setAttribute(ExifInterface.TAG_SOFTWARE, "Iridia")
            a.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
            a.saveAttributes()
        }
        cr.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        // el negativo digital, tal cual salió del sensor, al lado (para revelarlo luego en el ordenador)
        datos.raw?.let { File(it) }?.takeIf { it.exists() }?.let { copiarRaw(contexto, it, nombre.removeSuffix(".jpg") + ".dng") }
        return uri
    }

    /** Copia un DNG a Imágenes/Iridia. */
    fun copiarRaw(contexto: Context, dng: File, nombre: String): Uri? {
        val cr = contexto.contentResolver
        val valores = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, nombre)
            put(MediaStore.Images.Media.MIME_TYPE, "image/x-adobe-dng")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Iridia")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, valores) ?: return null
        cr.openOutputStream(uri)?.use { salida -> dng.inputStream().use { it.copyTo(salida) } }
        cr.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        return uri
    }

    /** La foto dentro de su marco, con los textos pintados con nuestras fuentes. */
    fun enMarco(contexto: Context, foto: Bitmap, r: Revelado, datos: DatosToma): Bitmap {
        val m = Maquetador.maquetar(foto.width, foto.height, r.marco, datos)
        if (m.ancho == foto.width && m.alto == foto.height && m.textos.isEmpty() && m.foto[0] == 0 && m.foto[1] == 0) return foto
        val lienzo = Bitmap.createBitmap(m.ancho, m.alto, Bitmap.Config.ARGB_8888)
        val c = Canvas(lienzo)
        c.drawColor(m.fondo)
        c.drawBitmap(foto, null, Rect(m.foto[0], m.foto[1], m.foto[0] + m.foto[2], m.foto[1] + m.foto[3]), Paint(Paint.FILTER_BITMAP_FLAG))
        // la orilla irregular (foto despegable): todo lo que queda fuera del contorno, del color del borde
        m.contorno?.takeIf { it.size > 2 }?.let { puntos ->
            val orilla = android.graphics.Path().apply {
                fillType = android.graphics.Path.FillType.EVEN_ODD
                addRect(0f, 0f, m.ancho.toFloat(), m.alto.toFloat(), android.graphics.Path.Direction.CW)
                moveTo(puntos[0].first * m.ancho, puntos[0].second * m.alto)
                for (p in puntos.drop(1)) lineTo(p.first * m.ancho, p.second * m.alto)
                close()
            }
            c.drawPath(orilla, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = m.fondo })
        }
        val corto = minOf(m.ancho, m.alto)
        val normal = ResourcesCompat.getFont(contexto, R.font.inter_400) ?: Typeface.DEFAULT
        val negrita = ResourcesCompat.getFont(contexto, R.font.intertight_700) ?: Typeface.DEFAULT_BOLD
        for (t in m.textos) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = t.color
                textSize = corto * t.tamano
                typeface = when (t.estilo) {
                    TextoMarco.Estilo.NEGRITA -> negrita
                    TextoMarco.Estilo.DIGITOS, TextoMarco.Estilo.PANTALLA -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                    TextoMarco.Estilo.NORMAL -> normal
                }
                textAlign = when (t.alinear) {
                    TextoMarco.Alinear.IZQUIERDA -> Paint.Align.LEFT
                    TextoMarco.Alinear.CENTRO -> Paint.Align.CENTER
                    TextoMarco.Alinear.DERECHA -> Paint.Align.RIGHT
                }
                if (t.estilo == TextoMarco.Estilo.DIGITOS) setShadowLayer(corto * 0.006f, 0f, 0f, 0x88FF7A00.toInt())
                if (t.estilo == TextoMarco.Estilo.PANTALLA) setShadowLayer(corto * 0.004f, corto * 0.002f, corto * 0.002f, 0xCC000000.toInt())
            }
            c.drawText(t.texto, t.x * m.ancho, t.y * m.alto, p)
        }
        return lienzo
    }
}
