package com.nocheconfy.argeus.camara

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.util.Range
import android.util.Rational
import android.util.Size
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.core.UseCase
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.nocheconfy.argeus.logica.DatosToma
import com.nocheconfy.argeus.logica.Encaje
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.time.LocalDateTime
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt

/** Cómo se guarda cada foto. Solo se ofrecen las que el móvil deja usar a otras apps. */
enum class Calidad(val nombre: String, val corto: String) {
    /** JPEG a la resolución más alta que da el sensor. */
    MAXIMA("Máxima calidad", "JPEG"),
    /** Además del JPEG, el negativo digital (DNG) para revelarlo luego en el ordenador. */
    RAW("RAW + JPEG", "RAW"),
    /** JPEG con mapa de ganancia: más luz en las pantallas HDR. */
    ULTRA_HDR("Ultra HDR", "Ultra HDR"),
}

/** Los modos del fabricante (los mismos que usa su cámara) que el móvil deja usar a otras apps. */
enum class ModoFabricante(val nombre: String, val extension: Int) {
    NINGUNO("Normal", ExtensionMode.NONE),
    NOCHE("Noche", ExtensionMode.NIGHT),
    HDR("HDR", ExtensionMode.HDR),
    RETRATO("Retrato", ExtensionMode.BOKEH),
}

/**
 * La cámara de Argeus sobre CameraX: vista previa, foto a la resolución más alta del sensor y análisis de cada
 * fotograma (para la guía, el encuadre y la luz), los tres montados juntos con un ViewPort de 3:4 para que vean
 * exactamente lo mismo (lo que ves es lo que sale; el zoom de CameraX vale para los tres). Además, los mandos manuales de Camera2 (ISO, velocidad, enfoque),
 * la compensación, el zoom, el flash, enfocar donde tocas, el RAW, el Ultra HDR y los modos del fabricante.
 */
@OptIn(ExperimentalCamera2Interop::class)
class Camara(private val contexto: Context, private val analizador: Analizador) {

    /** Lo que se puede tocar en esta cámara (los rangos los da el móvil). */
    data class Capacidades(
        val zoom: ClosedFloatingPointRange<Float> = 1f..1f,
        val compensacion: IntRange = 0..0,
        val pasoCompensacion: Float = 0f,
        val iso: Range<Int>? = null,
        val tiempoNs: Range<Long>? = null,
        val flash: Boolean = false,
        val focalEquivalente: Int? = null,
        val apertura: Float? = null,
        val manual: Boolean = false,
        /** Se puede enfocar a mano y hasta qué distancia (en dioptrías: 1/metros; 10 = 10 cm). */
        val enfoqueManual: Boolean = false,
        val dioptriasMax: Float = 0f,
        /** Las calidades que deja este móvil (siempre la máxima en JPEG). */
        val calidades: Set<Calidad> = setOf(Calidad.MAXIMA),
        val modos: Set<ModoFabricante> = setOf(ModoFabricante.NINGUNO),
        /** Los megapíxeles con los que sale la foto ahora. */
        val megapixeles: Float? = null,
        /** Con un modo del fabricante, algunos móviles no dejan analizar la imagen a la vez (sin guía ni encuadre). */
        val sinAnalisis: Boolean = false,
    )

    /** El modo de exposición: automático, o manual con ISO y tiempo (ns). */
    sealed class Exposicion {
        data class Auto(val compensacion: Int = 0) : Exposicion()
        data class Manual(val iso: Int, val tiempoNs: Long) : Exposicion()
    }

    private val hilo = Executors.newSingleThreadExecutor { Thread(it, "argeus-analisis") }
    private var camara: Camera? = null
    private var captura: ImageCapture? = null
    private var proveedor: ProcessCameraProvider? = null
    private var extensiones: ExtensionsManager? = null

    private val _capacidades = MutableStateFlow(Capacidades())
    val capacidades: StateFlow<Capacidades> = _capacidades

    var frontal = false
        private set

    /** Lo que se pidió (si el móvil no lo deja, se usa lo que sí: lo dicen [calidadUsada] y [modoUsado]). */
    var calidad = Calidad.MAXIMA
        private set
    var modo = ModoFabricante.NINGUNO
        private set
    var calidadUsada = Calidad.MAXIMA
        private set
    var modoUsado = ModoFabricante.NINGUNO
        private set

    /** Selfis como en un espejo (lo normal): la foto de la cámara de delante sale igual que se ve al hacerla. */
    @Volatile var espejo = true

    /**
     * Cómo sujetas el móvil (0, 90, 180, 270: la rotación de pantalla de Android en grados). La pantalla va siempre en
     * vertical, pero la foto se guarda derecha: en horizontal si lo sujetas en horizontal.
     */
    @Volatile var orientacion = 0
        private set

    fun orientar(grados: Int) {
        orientacion = ((grados % 360) + 360) % 360
        analizador.orientacion = orientacion
        captura?.targetRotation = Encaje.rotacionDe(orientacion, pantalla)
    }

    /**
     * La rotación de la pantalla respecto a la postura de fábrica del aparato (Surface.ROTATION_*): 0 en un móvil; en
     * una tableta que de fábrica va en horizontal, la app (siempre en vertical) va a 90 o 270. Se lee al encender.
     */
    @Volatile private var pantalla = android.view.Surface.ROTATION_0

    private fun leerPantalla(): Int = runCatching {
        contexto.getSystemService(android.hardware.display.DisplayManager::class.java)
            .getDisplay(android.view.Display.DEFAULT_DISPLAY).rotation
    }.getOrDefault(android.view.Surface.ROTATION_0)

    /** Cómo sale la foto ahora (para pasar lo del visor a la foto). */
    fun montaje() = Encaje.Montaje(orientacion, frontal, frontal && espejo)

    // lo que se manda a Camera2 a la vez (si se manda por separado, lo último pisa lo anterior)
    private var exposicionActual: Exposicion = Exposicion.Auto()
    private var dioptrias: Float? = null
    /** Exposición fijada con una pulsación larga (como el «AE/AF lock» de las cámaras): no cambia aunque cambie la luz. */
    private var aeFijada = false

    /** Enciende la cámara ligada al ciclo de vida de la pantalla. */
    suspend fun encender(
        dueno: LifecycleOwner,
        vista: Preview.SurfaceProvider,
        frontal: Boolean = this.frontal,
        calidad: Calidad = this.calidad,
        modo: ModoFabricante = this.modo,
    ) {
        this.frontal = frontal
        this.calidad = calidad
        this.modo = modo
        pantalla = leerPantalla()
        val p = proveedor ?: obtenerProveedor().also { proveedor = it }
        val ext = extensiones ?: runCatching { esperar(ExtensionsManager.getInstanceAsync(contexto, p)) }.getOrNull().also { extensiones = it }
        p.unbindAll()
        val base = if (frontal) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA

        // los modos del fabricante que hay en esta cámara
        val modos = buildSet {
            add(ModoFabricante.NINGUNO)
            if (ext != null) for (m in ModoFabricante.entries) if (m != ModoFabricante.NINGUNO && runCatching { ext.isExtensionAvailable(base, m.extension) }.getOrDefault(false)) add(m)
        }
        val modoReal = if (modo in modos) modo else ModoFabricante.NINGUNO
        val sel = if (modoReal != ModoFabricante.NINGUNO && ext != null) ext.getExtensionEnabledCameraSelector(base, modoReal.extension) else base

        // las calidades que deja (con un modo del fabricante, solo JPEG)
        val formatos = runCatching { ImageCapture.getImageCaptureCapabilities(p.getCameraInfo(sel)).supportedOutputFormats }.getOrDefault(emptySet())
        val calidades = buildSet {
            add(Calidad.MAXIMA)
            if (ImageCapture.OUTPUT_FORMAT_RAW_JPEG in formatos) add(Calidad.RAW)
            if (ImageCapture.OUTPUT_FORMAT_JPEG_ULTRA_HDR in formatos) add(Calidad.ULTRA_HDR)
        }
        val calidadReal = if (calidad in calidades && modoReal == ModoFabricante.NINGUNO) calidad else Calidad.MAXIMA

        val vistaSel = ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build()
        // la foto: lo más grande que dé el sensor, aunque tarde un poco más en hacerse (el «100 %» que dejan a otras apps)
        val fotoSel = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
            .setAllowedResolutionMode(ResolutionSelector.PREFER_HIGHER_RESOLUTION_OVER_CAPTURE_RATE)
            .build()
        val preview = Preview.Builder().setResolutionSelector(vistaSel).build().also { it.surfaceProvider = vista }
        fun crearFoto(c: Calidad) = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setTargetRotation(Encaje.rotacionDe(orientacion, pantalla))
            .setJpegQuality(100)
            .setResolutionSelector(fotoSel)
            .apply {
                when (c) {
                    Calidad.RAW -> setOutputFormat(ImageCapture.OUTPUT_FORMAT_RAW_JPEG)
                    Calidad.ULTRA_HDR -> setOutputFormat(ImageCapture.OUTPUT_FORMAT_JPEG_ULTRA_HDR)
                    Calidad.MAXIMA -> {}
                }
            }
            .build()
        val analisis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                    .build(),
            )
            .build()
        analizador.frontal = frontal
        analizador.orientacion = orientacion
        analisis.setAnalyzer(hilo, analizador)

        // los tres juntos con el mismo campo: el 3:4 en vertical (la pantalla va siempre en vertical; en una tableta
        // que de fábrica va en horizontal, la pantalla va girada y el campo se mide así, como se ve)
        val puerto = ViewPort.Builder(Rational(Encaje.ANCHO, Encaje.ALTO), pantalla)
            .setScaleType(ViewPort.FILL_CENTER)
            .build()
        fun grupo(vararg casos: UseCase) = UseCaseGroup.Builder().setViewPort(puerto).apply { casos.forEach { addUseCase(it) } }.build()

        // si el móvil no deja esa combinación, se va probando lo siguiente: sin la calidad pedida, sin el análisis, sin el modo
        var foto = crearFoto(calidadReal)
        var usada = calidadReal
        var sinAnalisis = false
        var modoFinal = modoReal
        val c = runCatching { p.bindToLifecycle(dueno, sel, grupo(preview, foto, analisis)) }
            .recoverCatching {
                p.unbindAll(); foto = crearFoto(Calidad.MAXIMA); usada = Calidad.MAXIMA
                p.bindToLifecycle(dueno, sel, grupo(preview, foto, analisis))
            }
            .recoverCatching {
                p.unbindAll(); sinAnalisis = true
                p.bindToLifecycle(dueno, sel, grupo(preview, foto))
            }
            .getOrElse {
                p.unbindAll(); sinAnalisis = false
                modoFinal = ModoFabricante.NINGUNO
                p.bindToLifecycle(dueno, base, grupo(preview, foto, analisis))
            }
        modoUsado = modoFinal
        camara = c
        captura = foto
        calidadUsada = usada
        val res = foto.resolutionInfo?.resolution
        _capacidades.value = leerCapacidades(c).copy(
            calidades = if (modoUsado == ModoFabricante.NINGUNO) calidades else setOf(Calidad.MAXIMA),
            modos = modos,
            megapixeles = res?.let { it.width * it.height / 1_000_000f },
            sinAnalisis = sinAnalisis,
        )
        aplicarOpciones()
    }

    fun apagar() {
        proveedor?.unbindAll()
        camara = null
    }

    fun cerrar() {
        apagar()
        analizador.cerrar()
        hilo.shutdown()
    }

    private suspend fun <T> esperar(f: com.google.common.util.concurrent.ListenableFuture<T>): T = suspendCancellableCoroutine { cont ->
        f.addListener({
            try {
                cont.resume(f.get())
            } catch (e: Exception) {
                cont.resumeWithException(e)
            }
        }, ContextCompat.getMainExecutor(contexto))
    }

    private suspend fun obtenerProveedor(): ProcessCameraProvider = suspendCancellableCoroutine { cont ->
        val futuro = ProcessCameraProvider.getInstance(contexto)
        futuro.addListener({
            try {
                cont.resume(futuro.get())
            } catch (e: Exception) {
                cont.resumeWithException(e)
            }
        }, ContextCompat.getMainExecutor(contexto))
    }

    @SuppressLint("RestrictedApi")
    private fun leerCapacidades(c: Camera): Capacidades {
        val info = Camera2CameraInfo.from(c.cameraInfo)
        val zoom = c.cameraInfo.zoomState.value
        val exp = c.cameraInfo.exposureState
        val capacidadesHw = info.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: intArrayOf()
        val manual = CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR in capacidadesHw
        // focal equivalente a 35 mm: focal real × (diagonal de 35 mm / diagonal del sensor)
        val focales = info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
        val sensor = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        val equivalente = if (focales != null && focales.isNotEmpty() && sensor != null) {
            val diag = kotlin.math.hypot(sensor.width.toDouble(), sensor.height.toDouble())
            (focales[0] * 43.27 / diag).roundToInt()
        } else null
        return Capacidades(
            zoom = (zoom?.minZoomRatio ?: 1f)..(zoom?.maxZoomRatio ?: 1f),
            compensacion = exp.exposureCompensationRange.lower..exp.exposureCompensationRange.upper,
            pasoCompensacion = exp.exposureCompensationStep.toFloat(),
            iso = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE),
            tiempoNs = info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE),
            flash = c.cameraInfo.hasFlashUnit(),
            focalEquivalente = equivalente,
            apertura = info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)?.firstOrNull(),
            manual = manual,
            enfoqueManual = (info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f) > 0f,
            dioptriasMax = info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f,
        )
    }

    fun zoom(relacion: Float) {
        camara?.cameraControl?.setZoomRatio(relacion.coerceIn(_capacidades.value.zoom))
    }

    fun exposicion(e: Exposicion) {
        exposicionActual = e
        aplicarOpciones()
    }

    /**
     * Enfoque a mano: [fraccion] 0 = al infinito, 1 = lo más cerca que deja la lente; null = automático.
     * Devuelve la distancia en metros (null si es automático o al infinito).
     */
    fun enfoqueManual(fraccion: Float?): Float? {
        val cap = _capacidades.value
        dioptrias = if (fraccion == null || !cap.enfoqueManual) null else fraccion.coerceIn(0f, 1f) * cap.dioptriasMax
        aplicarOpciones()
        return dioptrias?.takeIf { it > 0f }?.let { 1f / it }
    }

    /** Exposición y enfoque en una sola petición a Camera2 (por separado, la segunda borraría la primera). */
    private fun aplicarOpciones() {
        val c = camara ?: return
        val cap = _capacidades.value
        val o = CaptureRequestOptions.Builder()
        when (val e = exposicionActual) {
            is Exposicion.Auto -> o.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            is Exposicion.Manual -> if (cap.manual) {
                o.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                o.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, cap.iso?.let { e.iso.coerceIn(it.lower, it.upper) } ?: e.iso)
                o.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, cap.tiempoNs?.let { e.tiempoNs.coerceIn(it.lower, it.upper) } ?: e.tiempoNs)
            }
        }
        if (exposicionActual is Exposicion.Auto) o.setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, aeFijada)
        dioptrias?.let {
            o.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
            o.setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, it)
        }
        runCatching { Camera2CameraControl.from(c.cameraControl).setCaptureRequestOptions(o.build()) }
        (exposicionActual as? Exposicion.Auto)?.let { c.cameraControl.setExposureCompensationIndex(it.compensacion.coerceIn(cap.compensacion)) }
    }

    /** Flash: 0 apagado, 1 encendido, 2 automático. */
    fun flash(modo: Int) {
        captura?.flashMode = when (modo) {
            1 -> ImageCapture.FLASH_MODE_ON
            2 -> ImageCapture.FLASH_MODE_AUTO
            else -> ImageCapture.FLASH_MODE_OFF
        }
    }

    /** Enfocar y medir la luz donde tocas (x, y 0..1 del visor). */
    fun enfocar(x: Float, y: Float) {
        val c = camara ?: return
        if (aeFijada) { aeFijada = false; aplicarOpciones() }
        val punto = SurfaceOrientedMeteringPointFactory(1f, 1f).createPoint(x, y)
        c.cameraControl.startFocusAndMetering(
            FocusMeteringAction.Builder(punto, if (dioptrias != null) FocusMeteringAction.FLAG_AE else FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
                .setAutoCancelDuration(4, java.util.concurrent.TimeUnit.SECONDS)
                .build(),
        )
    }

    /**
     * Fijar enfoque y exposición donde mantienes pulsado: mide ahí, y luego se queda quieto (sin volver a automático a
     * los pocos segundos) hasta que tocas otra vez.
     */
    fun fijar(x: Float, y: Float) {
        val c = camara ?: return
        val punto = SurfaceOrientedMeteringPointFactory(1f, 1f).createPoint(x, y)
        aeFijada = false
        aplicarOpciones()
        val accion = FocusMeteringAction.Builder(punto, if (dioptrias != null) FocusMeteringAction.FLAG_AE else FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
            .disableAutoCancel()
            .build()
        val futuro = c.cameraControl.startFocusAndMetering(accion)
        futuro.addListener({ aeFijada = true; aplicarOpciones() }, { it.run() })
    }

    /** Hace una foto al archivo dado (y su DNG al lado si la calidad es RAW) y devuelve los datos de la toma que se saben. */
    suspend fun disparar(archivo: File): DatosToma = suspendCancellableCoroutine { cont ->
        val c = captura ?: return@suspendCancellableCoroutine cont.resumeWithException(IllegalStateException("La cámara no está encendida"))
        val meta = ImageCapture.Metadata().apply { isReversedHorizontal = frontal && espejo }
        val opciones = ImageCapture.OutputFileOptions.Builder(archivo).setMetadata(meta).build()
        val conRaw = calidadUsada == Calidad.RAW
        val dng = File(archivo.parentFile, archivo.nameWithoutExtension + ".dng")
        var faltan = if (conRaw) 2 else 1
        val aviso = object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(resultado: ImageCapture.OutputFileResults) {
                faltan--
                if (faltan == 0 && cont.isActive) cont.resume(
                    datosDe(archivo).copy(
                        raw = dng.takeIf { conRaw && it.exists() }?.absolutePath,
                        modo = modoUsado.takeIf { it != ModoFabricante.NINGUNO }?.nombre,
                        ultraHdr = calidadUsada == Calidad.ULTRA_HDR,
                        megapixeles = _capacidades.value.megapixeles,
                    ),
                )
            }

            override fun onError(e: ImageCaptureException) {
                if (cont.isActive) cont.resumeWithException(e)
            }
        }
        if (conRaw) c.takePicture(ImageCapture.OutputFileOptions.Builder(dng).setMetadata(meta).build(), opciones, hilo, aviso)
        else c.takePicture(opciones, hilo, aviso)
    }

    /** Lee del EXIF lo que la cámara ha escrito (ISO, tiempo, apertura) y le pone la focal equivalente. */
    private fun datosDe(archivo: File): DatosToma {
        val cap = _capacidades.value
        return try {
            val exif = androidx.exifinterface.media.ExifInterface(archivo)
            DatosToma(
                focalEquivalente = exif.getAttributeInt(androidx.exifinterface.media.ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, 0).takeIf { it > 0 } ?: cap.focalEquivalente,
                apertura = exif.getAttributeDouble(androidx.exifinterface.media.ExifInterface.TAG_F_NUMBER, 0.0).toFloat().takeIf { it > 0f } ?: cap.apertura,
                tiempo = exif.getAttributeDouble(androidx.exifinterface.media.ExifInterface.TAG_EXPOSURE_TIME, 0.0).takeIf { it > 0.0 },
                iso = exif.getAttributeInt(androidx.exifinterface.media.ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, 0).takeIf { it > 0 },
                momento = LocalDateTime.now(),
                camara = android.os.Build.MODEL,
            )
        } catch (e: Exception) {
            DatosToma(focalEquivalente = cap.focalEquivalente, apertura = cap.apertura, momento = LocalDateTime.now(), camara = android.os.Build.MODEL)
        }
    }
}
