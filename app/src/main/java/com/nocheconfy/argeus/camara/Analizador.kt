package com.nocheconfy.argeus.camara

import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import com.nocheconfy.argeus.logica.Articulacion
import com.nocheconfy.argeus.logica.Bordes
import com.nocheconfy.argeus.logica.Encaje
import com.nocheconfy.argeus.logica.Encaje.casiEntera
import com.nocheconfy.argeus.logica.Esqueleto
import com.nocheconfy.argeus.logica.Exposicion
import com.nocheconfy.argeus.logica.Fotograma
import com.nocheconfy.argeus.logica.Objetos
import com.nocheconfy.argeus.logica.PuntoCuerpo
import com.nocheconfy.argeus.logica.Recorte
import com.nocheconfy.argeus.logica.Sujeto
import com.nocheconfy.argeus.logica.Vista
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.TimeUnit

/**
 * Mira cada fotograma de la cámara (en su propio hilo, quedándose solo con el último): la luz (histograma), los
 * bordes (para guías sin personas), las caras y la postura de las personas. Todo en el móvil con ML Kit.
 * Las coordenadas salen 0..1 en la imagen derecha (girada como la ves), sin espejo; el visor espeja si es la frontal.
 * Con el móvil en horizontal, ML Kit recibe la imagen con el mundo derecho (si no, vería a la gente tumbada) y lo que
 * encuentra vuelve a esas mismas coordenadas. La luz, los bordes y la vista de «Buscar foto» van siempre en vertical,
 * como el visor.
 */
class Analizador : ImageAnalysis.Analyzer {

    /** [vista] = la imagen pequeña con su color (solo mientras «Buscar foto» la pide). */
    data class Lectura(val fotograma: Fotograma, val luz: Exposicion.Medida, val ancho: Int, val alto: Int, val vista: Vista? = null)

    private val _lectura = MutableStateFlow<Lectura?>(null)
    val lectura: StateFlow<Lectura?> = _lectura

    @Volatile var frontal = false
    /** Cómo sujetas el móvil (0, 90, 180, 270: Surface.ROTATION_* en grados), para que ML Kit vea el mundo derecho. */
    @Volatile var orientacion = 0
    /** Qué detectores trabajan (apagar lo que no se usa ahorra batería). */
    @Volatile var buscarPersonas = true
    @Volatile var buscarCaras = true
    @Volatile var buscarBordes = false
    /** «Buscar foto»: además de la luz, el color de cada fotograma (para leer la escena entera). */
    @Volatile var buscarEscena = false

    private val posturas = PoseDetection.getClient(PoseDetectorOptions.Builder().setDetectorMode(PoseDetectorOptions.STREAM_MODE).build())
    private val caras = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(0.08f)
            .build(),
    )
    /** Las cosas que no son personas (un perro, un plato, una planta): solo con «Buscar foto», unas 4 veces por segundo. */
    private val cosas = ObjectDetection.getClient(
        ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
            .enableMultipleObjects()
            .build(),
    )
    private var ultimoMl = 0L
    private var ultimasCosas = 0L

    @ExperimentalGetImage
    override fun analyze(imagen: ImageProxy) {
        try {
            val giro = imagen.imageInfo.rotationDegrees
            // lo que hay que girar además para que ML Kit vea el mundo derecho (0 con el móvil en vertical)
            val mundo = Encaje.giroMundo(orientacion, frontal)
            val giroMl = (giro + mundo) % 360
            val anchoMl = if (giroMl % 180 == 0) imagen.width else imagen.height
            val altoMl = if (giroMl % 180 == 0) imagen.height else imagen.width
            fun deMundo(r: Recorte) = if (mundo == 0) r else Encaje.deMundo(r, mundo)
            fun deMundo(e: Esqueleto) = if (mundo == 0) e else Esqueleto(e.puntos.mapValues { (_, p) ->
                val (x, y) = Encaje.puntoDeMundo(p.x, p.y, mundo)
                PuntoCuerpo(x, y, p.confianza)
            })
            val vista = if (buscarEscena) vistaDerecha(imagen, giro) else null
            val (lumas, lw, lh) = if (vista != null) Triple(vista.y, vista.ancho, vista.alto) else lumasDerechas(imagen, giro)
            val medida = Exposicion.medir(lumas)
            val bordes = if (buscarBordes) Bordes.de(lumas, lw, lh) else null
            val ahora = System.currentTimeMillis()
            val anchoDerecho = if (giro % 180 == 0) imagen.width else imagen.height
            val altoDerecho = if (giro % 180 == 0) imagen.height else imagen.width
            // la parte que comparten la vista y la foto (el ViewPort de 3:4); con el análisis en 4:3, la imagen entera
            val corte = imagen.cropRect
            val zona = Encaje.zonaDeBufer(corte.left, corte.top, corte.right, corte.bottom, imagen.width, imagen.height, giro)
            val entera = zona.casiEntera()
            fun enZona(r: Recorte) = if (entera) r else Encaje.deAnalisis(r, zona)
            fun enZona(e: Esqueleto) = if (entera) e else Esqueleto(e.puntos.mapValues { (_, p) ->
                PuntoCuerpo((p.x - zona.x) / zona.ancho, (p.y - zona.y) / zona.alto, p.confianza)
            })
            var cuerpos = _lectura.value?.fotograma?.cuerpos ?: emptyList()
            var sujetos = _lectura.value?.fotograma?.sujetos ?: emptyList()
            var objetos = if (buscarEscena) _lectura.value?.fotograma?.objetos ?: emptyList() else emptyList()
            // los detectores, como mucho 12 veces por segundo
            val media = imagen.image
            if (media != null && ahora - ultimoMl >= 80 && (buscarPersonas || buscarCaras)) {
                ultimoMl = ahora
                val entrada = InputImage.fromMediaImage(media, giroMl)
                cuerpos = if (buscarPersonas) detectarCuerpos(entrada, anchoMl, altoMl).map { enZona(deMundo(it)) } else emptyList()
                val listaCaras = if (buscarCaras) detectarCaras(entrada, anchoMl, altoMl, { deMundo(it) }, lumas, lw, lh).map { it.copy(caja = enZona(it.caja)) } else emptyList()
                sujetos = listaCaras + cuerpos.mapNotNull { c -> c.caja()?.let { Sujeto(Sujeto.Tipo.PERSONA, it) } }
            }
            if (media != null && buscarEscena && ahora - ultimasCosas >= 250) {
                ultimasCosas = ahora
                objetos = Objetos.limpiar(detectarCosas(InputImage.fromMediaImage(media, giroMl), anchoMl, altoMl).map { it.copy(caja = enZona(deMundo(it.caja))) }, sujetos)
            }
            val (anchoZona, altoZona) = if (entera) anchoDerecho to altoDerecho else (anchoDerecho * zona.ancho).toInt() to (altoDerecho * zona.alto).toInt()
            _lectura.value = Lectura(Fotograma(ahora, cuerpos, sujetos, bordes, objetos), medida, anchoZona, altoZona, vista)
        } catch (e: Exception) {
            android.util.Log.w("Argeus", "Análisis: ${e.message}")
        } finally {
            imagen.close()
        }
    }

    private fun detectarCuerpos(entrada: InputImage, w: Int, h: Int): List<Esqueleto> {
        val pose = Tasks.await(posturas.process(entrada), 600, TimeUnit.MILLISECONDS)
        if (pose.allPoseLandmarks.isEmpty()) return emptyList()
        val puntos = MAPA.mapNotNull { (tipo, art) ->
            val l = pose.getPoseLandmark(tipo) ?: return@mapNotNull null
            art to PuntoCuerpo(l.position.x / w, l.position.y / h, l.inFrameLikelihood)
        }.toMap()
        // ML Kit sigue a una persona; si casi nada se ve con seguridad, no hay nadie
        return if (puntos.values.count { it.confianza > 0.5f } >= 5) listOf(Esqueleto(puntos)) else emptyList()
    }

    /** Las caras, ya en las coordenadas del análisis ([deMundo]); la luz se mide ahí, donde están las [lumas]. */
    private fun detectarCaras(entrada: InputImage, w: Int, h: Int, deMundo: (Recorte) -> Recorte, lumas: FloatArray, lw: Int, lh: Int): List<Sujeto> {
        val lista = Tasks.await(caras.process(entrada), 600, TimeUnit.MILLISECONDS)
        return lista.map { f ->
            val b = f.boundingBox
            val caja = deMundo(Recorte(b.left.toFloat() / w, b.top.toFloat() / h, b.width().toFloat() / w, b.height().toFloat() / h))
            val ojos = listOfNotNull(f.leftEyeOpenProbability, f.rightEyeOpenProbability).minOrNull()
            Sujeto(
                Sujeto.Tipo.CARA, caja,
                // el ángulo Y de ML Kit: positivo = mira a su izquierda (a la derecha de la foto, en el mundo derecho y sin
                // espejo: así lo usa el encuadre, que trabaja en ese marco)
                mirada = (f.headEulerAngleY / 40f).coerceIn(-1f, 1f),
                ojosAbiertos = ojos,
                luz = luzMedia(lumas, lw, lh, caja),
                id = f.trackingId ?: -1,
            )
        }
    }

    private fun detectarCosas(entrada: InputImage, w: Int, h: Int): List<Sujeto> {
        val lista = Tasks.await(cosas.process(entrada), 600, TimeUnit.MILLISECONDS)
        return lista.map { o ->
            val b = o.boundingBox
            Sujeto(Sujeto.Tipo.OBJETO, Recorte(b.left.toFloat() / w, b.top.toFloat() / h, b.width().toFloat() / w, b.height().toFloat() / h), id = o.trackingId ?: -1)
        }
    }

    private fun luzMedia(lumas: FloatArray, w: Int, h: Int, r: Recorte): Float {
        val x0 = (r.x * w).toInt().coerceIn(0, w - 1); val x1 = (r.derecha * w).toInt().coerceIn(x0 + 1, w)
        val y0 = (r.y * h).toInt().coerceIn(0, h - 1); val y1 = (r.abajo * h).toInt().coerceIn(y0 + 1, h)
        var s = 0f
        var n = 0
        for (y in y0 until y1) for (x in x0 until x1) {
            s += lumas[y * w + x]; n++
        }
        return if (n == 0) 0f else s / n
    }

    /** El plano de luz (Y) reducido a ~160 px y girado como se ve. */
    private fun lumasDerechas(img: ImageProxy, giro: Int): Triple<FloatArray, Int, Int> {
        val plano = img.planes[0]
        val buf = plano.buffer
        val fila = plano.rowStride
        val paso = plano.pixelStride
        val k = maxOf(1, maxOf(img.width, img.height) / 160)
        val w = img.width / k
        val h = img.height / k
        val crudo = FloatArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            crudo[y * w + x] = (buf.get(y * k * fila + x * k * paso).toInt() and 0xFF) / 255f
        }
        return girar(crudo, w, h, giro)
    }

    /**
     * La luz y el color (YUV 4:2:0: el color va a la mitad de resolución) reducidos a ~160 px y girados como se ven:
     * lo que necesita [com.nocheconfy.argeus.logica.Ojo] para leer la escena.
     */
    private fun vistaDerecha(img: ImageProxy, giro: Int): Vista {
        val py = img.planes[0]; val pu = img.planes[1]; val pv = img.planes[2]
        val by = py.buffer; val bu = pu.buffer; val bv = pv.buffer
        val k = maxOf(1, maxOf(img.width, img.height) / 160)
        val w = img.width / k
        val h = img.height / k
        val y = FloatArray(w * h); val u = FloatArray(w * h); val v = FloatArray(w * h)
        for (j in 0 until h) for (i in 0 until w) {
            val p = j * w + i
            y[p] = (by.get(j * k * py.rowStride + i * k * py.pixelStride).toInt() and 0xFF) / 255f
            val cx = i * k / 2; val cy = j * k / 2
            u[p] = ((bu.get(cy * pu.rowStride + cx * pu.pixelStride).toInt() and 0xFF) - 128) / 255f
            v[p] = ((bv.get(cy * pv.rowStride + cx * pv.pixelStride).toInt() and 0xFF) - 128) / 255f
        }
        val (gy, gw, gh) = girar(y, w, h, giro)
        return Vista(gw, gh, gy, girar(u, w, h, giro).first, girar(v, w, h, giro).first)
    }

    private fun girar(crudo: FloatArray, w: Int, h: Int, giro: Int): Triple<FloatArray, Int, Int> = when (giro) {
        90 -> Triple(FloatArray(w * h) { i -> val x = i % h; val y = i / h; crudo[(h - 1 - x) * w + y] }, h, w)
        180 -> Triple(FloatArray(w * h) { i -> crudo[w * h - 1 - i] }, w, h)
        270 -> Triple(FloatArray(w * h) { i -> val x = i % h; val y = i / h; crudo[x * w + (w - 1 - y)] }, h, w)
        else -> Triple(crudo, w, h)
    }

    fun cerrar() {
        posturas.close()
        caras.close()
        cosas.close()
    }

    companion object {
        /** De los 33 puntos de ML Kit a los 17 de Argeus. */
        val MAPA = listOf(
            PoseLandmark.NOSE to Articulacion.NARIZ,
            PoseLandmark.LEFT_EYE to Articulacion.OJO_IZQ, PoseLandmark.RIGHT_EYE to Articulacion.OJO_DER,
            PoseLandmark.LEFT_EAR to Articulacion.OREJA_IZQ, PoseLandmark.RIGHT_EAR to Articulacion.OREJA_DER,
            PoseLandmark.LEFT_SHOULDER to Articulacion.HOMBRO_IZQ, PoseLandmark.RIGHT_SHOULDER to Articulacion.HOMBRO_DER,
            PoseLandmark.LEFT_ELBOW to Articulacion.CODO_IZQ, PoseLandmark.RIGHT_ELBOW to Articulacion.CODO_DER,
            PoseLandmark.LEFT_WRIST to Articulacion.MUNECA_IZQ, PoseLandmark.RIGHT_WRIST to Articulacion.MUNECA_DER,
            PoseLandmark.LEFT_HIP to Articulacion.CADERA_IZQ, PoseLandmark.RIGHT_HIP to Articulacion.CADERA_DER,
            PoseLandmark.LEFT_KNEE to Articulacion.RODILLA_IZQ, PoseLandmark.RIGHT_KNEE to Articulacion.RODILLA_DER,
            PoseLandmark.LEFT_ANKLE to Articulacion.TOBILLO_IZQ, PoseLandmark.RIGHT_ANKLE to Articulacion.TOBILLO_DER,
        )
    }
}
