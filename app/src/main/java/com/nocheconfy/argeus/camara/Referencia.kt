package com.nocheconfy.argeus.camara

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.accurate.AccuratePoseDetectorOptions
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import com.nocheconfy.argeus.logica.Bordes
import com.nocheconfy.argeus.logica.Esqueleto
import com.nocheconfy.argeus.logica.Guia
import com.nocheconfy.argeus.logica.PuntoCuerpo
import com.nocheconfy.argeus.logica.RecorteGuia
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.roundToInt

/** Por qué no se ha podido usar una foto de guía, en palabras para la persona. */
class ErrorGuia(mensaje: String, causa: Throwable? = null) : Exception(mensaje, causa)

/**
 * Convierte una foto de tu galería (tuya, o descargada de Pinterest, Instagram…) en una guía: la abre sea del formato
 * que sea, la recorta a la forma del visor (3:4, centrada en la persona si la hay), saca la postura, recorta su
 * silueta (para el modo «solo la persona») y su mapa de bordes (para escenas sin nadie). Todo en el móvil.
 */
class Referencia(private val contexto: Context) {

    private val carpeta get() = File(contexto.filesDir, "guias").apply { mkdirs() }

    /** Lento (cientos de ms): llamar fuera del hilo principal. Lanza [ErrorGuia] con el motivo si no se puede. */
    fun crearGuia(uri: Uri): Guia {
        val entera = try {
            Lector.leer(contexto, uri, 1600)
        } catch (e: SecurityException) {
            throw ErrorGuia("Argeus no tiene permiso para abrir esa foto. Elígela otra vez desde la galería.", e)
        } ?: throw ErrorGuia("Esa imagen no se puede abrir. Si es de Pinterest, guárdala con «Descargar imagen» y elígela desde la galería.")
        if (minOf(entera.width, entera.height) < 160) throw ErrorGuia("La foto es demasiado pequeña para usarla de guía.")

        // 1. la postura en la foto entera (para saber dónde está la persona antes de recortar)
        val cuerpoEntero = postura(entera)

        // 2. el recorte a la forma del visor, con la persona dentro
        val caja = cuerpoEntero?.caja()
        val r = RecorteGuia.calcular(entera.width, entera.height, Guia.RELACION_VISOR, caja?.centroX, caja?.centroY)
        val foto = Bitmap.createBitmap(entera, r.x, r.y, r.ancho, r.alto)
        val cuerpo = cuerpoEntero?.let { c -> RecorteGuia.mover(c, r, entera.width, entera.height) }?.takeIf { it.puntos.values.count { p -> p.confianza > 0.5f } >= 5 }

        val id = UUID.randomUUID().toString()
        val archivo = File(carpeta, "$id.jpg")
        try {
            FileOutputStream(archivo).use { foto.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        } catch (e: Exception) {
            throw ErrorGuia("No queda sitio para guardar la guía.", e)
        }

        // 3. la silueta: lo que no es persona se vuelve transparente (se guarda como PNG al lado)
        if (cuerpo != null) runCatching { guardarSilueta(foto, File(carpeta, "$id-silueta.png")) }

        // 4. bordes, para cuando no hay persona (paisajes, objetos, sitios)
        val pequena = Bitmap.createScaledBitmap(foto, 160, (160f * foto.height / foto.width).roundToInt().coerceAtLeast(1), true)
        val pix = IntArray(pequena.width * pequena.height)
        pequena.getPixels(pix, 0, pequena.width, 0, 0, pequena.width, pequena.height)
        val lumas = FloatArray(pix.size) { com.nocheconfy.argeus.logica.Color.luma(pix[it]) }
        val bordes = Bordes.de(lumas, pequena.width, pequena.height)

        return Guia(
            id = id,
            foto = archivo.absolutePath,
            modo = if (cuerpo != null) Guia.Modo.PERSONA else Guia.Modo.COMPLETA,
            cuerpos = listOfNotNull(cuerpo),
            bordes = bordes,
        )
    }

    private fun postura(foto: Bitmap): Esqueleto? {
        val detector = PoseDetection.getClient(AccuratePoseDetectorOptions.Builder().setDetectorMode(AccuratePoseDetectorOptions.SINGLE_IMAGE_MODE).build())
        return try {
            val pose = Tasks.await(detector.process(InputImage.fromBitmap(foto, 0)))
            val puntos = Analizador.MAPA.mapNotNull { (tipo, art) ->
                val l = pose.getPoseLandmark(tipo) ?: return@mapNotNull null
                art to PuntoCuerpo(l.position.x / foto.width, l.position.y / foto.height, l.inFrameLikelihood)
            }.toMap()
            if (puntos.values.count { it.confianza > 0.5f } >= 5) Esqueleto(puntos) else null
        } catch (e: Exception) {
            // sin postura la guía sigue valiendo (con la foto entera y los bordes)
            null
        } finally {
            detector.close()
        }
    }

    private fun guardarSilueta(foto: Bitmap, destino: File) {
        val seg = Segmentation.getClient(SelfieSegmenterOptions.Builder().setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE).build())
        try {
            val mascara = Tasks.await(seg.process(InputImage.fromBitmap(foto, 0)))
            val buf = mascara.buffer.order(ByteOrder.nativeOrder())
            val mw = mascara.width
            val mh = mascara.height
            val silueta = foto.copy(Bitmap.Config.ARGB_8888, true)
            val px = IntArray(silueta.width * silueta.height)
            silueta.getPixels(px, 0, silueta.width, 0, 0, silueta.width, silueta.height)
            for (y in 0 until silueta.height) for (x in 0 until silueta.width) {
                val mx = x * mw / silueta.width
                val my = y * mh / silueta.height
                val conf = buf.getFloat((my * mw + mx) * 4).takeIf { !it.isNaN() } ?: 0f
                val a = (conf * 255).toInt().coerceIn(0, 255)
                val i = y * silueta.width + x
                px[i] = (a shl 24) or (px[i] and 0xFFFFFF)
            }
            silueta.setPixels(px, 0, silueta.width, 0, 0, silueta.width, silueta.height)
            FileOutputStream(destino).use { silueta.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            seg.close()
        }
    }

    /** La silueta de una guía (si se pudo sacar). */
    fun silueta(g: Guia): File? = File(carpeta, "${g.id}-silueta.png").takeIf { it.exists() }

    fun borrar(g: Guia) {
        File(carpeta, "${g.id}.jpg").delete()
        File(carpeta, "${g.id}-silueta.png").delete()
    }
}

/**
 * Abrir fotos derechas y del tamaño justo (sin cargar 50 MP en memoria). Con ImageDecoder (Android 9+) se abre todo lo
 * que abre la galería: JPEG, PNG, WebP, HEIC, AVIF y el primer fotograma de los GIF; el giro del EXIF ya viene puesto.
 * Si algo falla, se prueba a la antigua (BitmapFactory + EXIF). Las transparencias se aplanan sobre negro.
 */
object Lector {
    fun leer(contexto: Context, uri: Uri, ladoMax: Int): Bitmap? {
        val nuevo = try {
            decodificar(ImageDecoder.createSource(contexto.contentResolver, uri), ladoMax)
        } catch (e: SecurityException) {
            throw e
        } catch (e: Exception) {
            null
        }
        return (nuevo ?: antiguo(contexto, uri, ladoMax))?.let(::aplanar)
    }

    fun leer(archivo: File, ladoMax: Int): Bitmap? {
        val nuevo = runCatching { decodificar(ImageDecoder.createSource(archivo), ladoMax) }.getOrNull()
        return (nuevo ?: antiguo(archivo, ladoMax))?.let { if (archivo.name.endsWith(".png")) it else aplanar(it) }
    }

    private fun decodificar(fuente: ImageDecoder.Source, ladoMax: Int): Bitmap =
        ImageDecoder.decodeBitmap(fuente) { dec, info, _ ->
            val w = info.size.width
            val h = info.size.height
            val k = minOf(1f, ladoMax.toFloat() / maxOf(w, h).coerceAtLeast(1))
            if (k < 1f) dec.setTargetSize((w * k).roundToInt().coerceAtLeast(1), (h * k).roundToInt().coerceAtLeast(1))
            // en memoria normal (no de la GPU): ML Kit y los píxeles tienen que poder leerse
            dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }.let { if (it.config != Bitmap.Config.ARGB_8888) it.copy(Bitmap.Config.ARGB_8888, false) else it }

    /** BitmapFactory: primero solo las medidas (eso devuelve null aposta), luego la foto reducida y girada. */
    private fun antiguo(contexto: Context, uri: Uri, ladoMax: Int): Bitmap? {
        val cr = contexto.contentResolver
        val medidas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, medidas) } ?: return null
        if (medidas.outWidth <= 0 || medidas.outHeight <= 0) return null
        val bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = muestra(medidas, ladoMax) }) } ?: return null
        val (giro, espejo) = runCatching { cr.openInputStream(uri)?.use { orientacionExif(ExifInterface(it)) } }.getOrNull() ?: (0 to false)
        return derecha(bmp, giro, espejo, ladoMax)
    }

    private fun antiguo(archivo: File, ladoMax: Int): Bitmap? {
        val medidas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(archivo.absolutePath, medidas)
        if (medidas.outWidth <= 0 || medidas.outHeight <= 0) return null
        val bmp = BitmapFactory.decodeFile(archivo.absolutePath, BitmapFactory.Options().apply { inSampleSize = muestra(medidas, ladoMax) }) ?: return null
        val (giro, espejo) = runCatching { orientacionExif(ExifInterface(archivo)) }.getOrDefault(0 to false)
        return derecha(bmp, giro, espejo, ladoMax)
    }

    private fun muestra(o: BitmapFactory.Options, ladoMax: Int): Int {
        var m = 1
        while (maxOf(o.outWidth, o.outHeight) / (m * 2) >= ladoMax) m *= 2
        return m
    }

    /** El giro y si va espejada (las orientaciones EXIF 2, 4, 5 y 7: primero se espeja y luego se gira). */
    private fun orientacionExif(e: ExifInterface): Pair<Int, Boolean> = e.rotationDegrees to e.isFlipped

    private fun derecha(bmp: Bitmap, giro: Int, espejo: Boolean, ladoMax: Int): Bitmap {
        val escala = minOf(1f, ladoMax.toFloat() / maxOf(bmp.width, bmp.height))
        if (giro == 0 && !espejo && escala >= 1f) return bmp
        val m = Matrix().apply {
            postScale(escala, escala)
            if (espejo) postScale(-1f, 1f)
            postRotate(giro.toFloat())
        }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    /** Un PNG o WebP con transparencias, sobre negro (en JPEG el transparente saldría raro). */
    private fun aplanar(b: Bitmap): Bitmap {
        if (!b.hasAlpha()) return b
        val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        Canvas(out).apply { drawColor(android.graphics.Color.BLACK); drawBitmap(b, 0f, 0f, null) }
        return out
    }
}
