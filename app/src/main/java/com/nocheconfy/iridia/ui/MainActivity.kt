package com.nocheconfy.iridia.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nocheconfy.iridia.ui.demo.AccionesDemo
import com.nocheconfy.iridia.ui.demo.ImagenDemo
import com.nocheconfy.iridia.ui.piezas.Pildora
import com.nocheconfy.iridia.ui.tema.Colores
import com.nocheconfy.iridia.ui.tema.Iconos
import com.nocheconfy.iridia.ui.tema.Icono
import com.nocheconfy.iridia.ui.tema.SentidosReales
import com.nocheconfy.iridia.ui.tema.TemaIridia
import com.nocheconfy.iridia.ui.tema.menosMovimiento
import com.nocheconfy.iridia.ui.tema.texto
import com.nocheconfy.iridia.ui.tema.titulo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * La entrada de Iridia. Con el extra «demo» arranca con datos de ejemplo y una escena pintada en lugar de la cámara
 * (para capturas y vídeos sin fotos de nadie): `adb shell am start -n com.nocheconfy.iridia/.ui.MainActivity --ez demo true`.
 */
class MainActivity : ComponentActivity(), SensorEventListener {
    private var reales: AccionesReales? = null
    private var sensores: SensorManager? = null
    /** Fotos compartidas que llegan antes de que la cámara esté lista: se usan en cuanto lo está. */
    private var compartidas: List<Uri> = emptyList()

    override fun onCreate(guardado: Bundle?) {
        super.onCreate(guardado)
        enableEdgeToEdge()
        sensores = getSystemService(SENSOR_SERVICE) as SensorManager
        // la cámara de prueba (para emuladores sin cámara): las fotos de Android/data/com.nocheconfy.iridia/files/prueba
        val prueba = if (intent?.getBooleanExtra("prueba", false) == true) camaraDePrueba(this) else null
        val demo = intent?.getBooleanExtra("demo", false) == true || prueba != null
        val prefsGuardadas = leerPrefs(this)
        val sentidos = SentidosReales(this)
        compartidas = urisCompartidas(intent)

        setContent {
            val ambito = rememberCoroutineScope()
            val ctx = LocalContext.current
            val nav = remember { Navegacion(listOf(Ruta.Visor)) }
            val acc: Acciones = remember {
                if (demo) AccionesDemo(ambito, prueba = prueba, buscarCaras = if (prueba != null) { img -> carasDe(img) } else null)
                else AccionesReales(applicationContext, ambito).also { reales = it; it.estudio.camara.espejo = prefsGuardadas.espejo }
            }
            // «Ordenar fotos»: la galería de verdad también con la cámara de prueba (para probarlo en el emulador)
            val galeria: Galeria = remember { if (demo && prueba == null) com.nocheconfy.iridia.ui.demo.GaleriaDemo() else com.nocheconfy.iridia.galeria.GaleriaReal(applicationContext) }
            DisposableEffect(Unit) { onDispose { reales?.cerrar(); reales = null; (galeria as? com.nocheconfy.iridia.galeria.GaleriaReal)?.cerrar() } }
            LaunchedEffect(Unit) {
                if (compartidas.isNotEmpty()) { reales?.guiaDesde(compartidas); compartidas = emptyList() }
            }
            // de la galería se pueden elegir varias a la vez (hasta 12): todas quedan guardadas como guías
            val selector = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(12)) { uris ->
                if (uris.isNotEmpty()) reales?.guiaDesde(uris) ?: (acc as? AccionesDemo)?.guiaDeUnaFoto()
            }
            val imagen: @Composable (Modifier, FloatArray) -> Unit =
                if (demo) { m, matriz -> ImagenDemo(m, matriz, demo = acc as? AccionesDemo) }
                else { m, matriz -> reales?.let { ImagenReal(it, nav, m, matriz) } }
            TemaIridia(menosMovimiento(ctx), sentidos) {
                CompositionLocalProvider(LocalImagenCamara provides imagen) {
                    AppIridia(
                        acc, nav,
                        prefsIniciales = prefsGuardadas,
                        alCambiarPrefs = { p -> guardarPrefs(this, p); reales?.estudio?.camara?.espejo = p.espejo },
                        elegirFotoGuia = { selector.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        galeria = galeria,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val nuevas = urisCompartidas(intent)
        if (nuevas.isNotEmpty()) reales?.guiaDesde(nuevas) ?: run { compartidas = nuevas }
    }

    /** Fotos compartidas desde otra app (galería, WhatsApp…), una o varias: se usan de guía. */
    private fun urisCompartidas(i: Intent?): List<Uri> = when (i?.action) {
        Intent.ACTION_SEND -> listOfNotNull(
            if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else @Suppress("DEPRECATION") i.getParcelableExtra(Intent.EXTRA_STREAM),
        )
        Intent.ACTION_SEND_MULTIPLE -> (
            if (Build.VERSION.SDK_INT >= 33) i.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else @Suppress("DEPRECATION") i.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
        )?.take(12).orEmpty()
        else -> emptyList()
    }

    override fun onResume() {
        super.onResume()
        sensores?.getDefaultSensor(Sensor.TYPE_GRAVITY)?.let { sensores?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }

    override fun onPause() {
        super.onPause()
        sensores?.unregisterListener(this)
    }

    override fun onSensorChanged(e: SensorEvent) {
        reales?.estudio?.horizonte?.actualizar(e.values[0], e.values[1], e.values[2])
    }

    override fun onAccuracyChanged(s: Sensor?, precision: Int) = Unit
}

// ---------------------------------------------------------------------------------------- la cámara de prueba

/** Las fotos de la carpeta de prueba (JPEG, PNG o WebP), a 1200 px como mucho; null si no hay ninguna. */
private fun camaraDePrueba(ctx: Context): com.nocheconfy.iridia.ui.demo.CamaraPrueba? {
    val carpeta = ctx.getExternalFilesDir("prueba") ?: return null
    val fotos = carpeta.listFiles { f -> f.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp") }?.sortedBy { it.name }.orEmpty()
    if (fotos.isEmpty()) return null
    return com.nocheconfy.iridia.ui.demo.CamaraPrueba(
        cargar = { i -> com.nocheconfy.iridia.camara.Lector.leer(fotos[i], 1200)?.let { com.nocheconfy.iridia.revelado.Revelar.aImagen(it) } },
        cuantas = fotos.size,
        nombres = fotos.map { it.name },
    )
}

/**
 * Las caras y las cosas (un perro, un plato…) de una foto de prueba, con los mismos detectores que la cámara
 * (en 0..1 de la foto).
 */
private suspend fun carasDe(img: com.nocheconfy.iridia.logica.Imagen): List<com.nocheconfy.iridia.logica.Sujeto> = withContext(Dispatchers.Default) {
    val bmp = com.nocheconfy.iridia.revelado.Revelar.aBitmap(img)
    val entrada = com.google.mlkit.vision.common.InputImage.fromBitmap(bmp, 0)
    fun caja(b: android.graphics.Rect) =
        com.nocheconfy.iridia.logica.Recorte(b.left / img.ancho.toFloat(), b.top / img.alto.toFloat(), b.width() / img.ancho.toFloat(), b.height() / img.alto.toFloat())
    val detector = com.google.mlkit.vision.face.FaceDetection.getClient(
        com.google.mlkit.vision.face.FaceDetectorOptions.Builder()
            .setPerformanceMode(com.google.mlkit.vision.face.FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setMinFaceSize(0.06f)
            .build(),
    )
    val cosas = com.google.mlkit.vision.objects.ObjectDetection.getClient(
        com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions.Builder()
            .setDetectorMode(com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions.SINGLE_IMAGE_MODE)
            .enableMultipleObjects()
            .build(),
    )
    // la persona entera (la cámara de verdad la ve con la postura): sin ella, «Buscar foto» no sabe dónde no cortar
    val posturas = com.google.mlkit.vision.pose.PoseDetection.getClient(
        com.google.mlkit.vision.pose.defaults.PoseDetectorOptions.Builder()
            .setDetectorMode(com.google.mlkit.vision.pose.defaults.PoseDetectorOptions.SINGLE_IMAGE_MODE)
            .build(),
    )
    try {
        val espera = java.util.concurrent.TimeUnit.SECONDS
        val caras = runCatching { com.google.android.gms.tasks.Tasks.await(detector.process(entrada), 4, espera) }.getOrNull().orEmpty()
            .map { com.nocheconfy.iridia.logica.Sujeto(com.nocheconfy.iridia.logica.Sujeto.Tipo.CARA, caja(it.boundingBox)) }
        val persona = runCatching { com.google.android.gms.tasks.Tasks.await(posturas.process(entrada), 4, espera) }.getOrNull()?.let { pose ->
            val puntos = com.nocheconfy.iridia.camara.Analizador.MAPA.mapNotNull { (t, art) ->
                val l = pose.getPoseLandmark(t) ?: return@mapNotNull null
                art to com.nocheconfy.iridia.logica.PuntoCuerpo(l.position.x / img.ancho, l.position.y / img.alto, l.inFrameLikelihood)
            }.toMap()
            if (puntos.values.count { it.confianza > 0.5f } >= 5) com.nocheconfy.iridia.logica.Esqueleto(puntos).caja() else null
        }?.let { listOf(com.nocheconfy.iridia.logica.Sujeto(com.nocheconfy.iridia.logica.Sujeto.Tipo.PERSONA, it)) }.orEmpty()
        val objetos = runCatching { com.google.android.gms.tasks.Tasks.await(cosas.process(entrada), 4, espera) }.getOrNull().orEmpty()
            .map { com.nocheconfy.iridia.logica.Sujeto(com.nocheconfy.iridia.logica.Sujeto.Tipo.OBJETO, caja(it.boundingBox)) }
        android.util.Log.i("Iridia", "Prueba: ${caras.size} caras, ${persona.size} personas, ${objetos.size} cosas ${objetos.map { it.caja }}")
        caras + persona + objetos
    } finally {
        detector.close()
        cosas.close()
        posturas.close()
    }
}

// ---------------------------------------------------------------------------------------- preferencias

private fun leerPrefs(ctx: Context): Preferencias {
    val p = ctx.getSharedPreferences("iridia", Context.MODE_PRIVATE)
    val d = Preferencias()
    return Preferencias(
        cuadricula = p.getBoolean("cuadricula", d.cuadricula),
        nivel = p.getBoolean("nivel", d.nivel),
        disparoSolo = p.getBoolean("disparoSolo", d.disparoSolo),
        espejo = p.getBoolean("espejo", d.espejo),
        rejilla = runCatching { com.nocheconfy.iridia.logica.Rejilla.valueOf(p.getString("rejilla", null) ?: d.rejilla.name) }.getOrDefault(d.rejilla),
        ayudas = com.nocheconfy.iridia.logica.Ayudas(
            cebras = p.getBoolean("cebras", false),
            umbralCebras = p.getFloat("umbralCebras", 0.95f),
            picos = p.getBoolean("picos", false),
            falso = p.getBoolean("falso", false),
        ),
    )
}

private fun guardarPrefs(ctx: Context, v: Preferencias) {
    ctx.getSharedPreferences("iridia", Context.MODE_PRIVATE).edit()
        .putBoolean("cuadricula", v.cuadricula)
        .putBoolean("nivel", v.nivel)
        .putBoolean("disparoSolo", v.disparoSolo)
        .putBoolean("espejo", v.espejo)
        .putString("rejilla", v.rejilla.name)
        .putBoolean("cebras", v.ayudas.cebras)
        .putFloat("umbralCebras", v.ayudas.umbralCebras)
        .putBoolean("picos", v.ayudas.picos)
        .putBoolean("falso", v.ayudas.falso)
        .apply()
}

// ---------------------------------------------------------------------------------------- la cámara de verdad

/**
 * La imagen de la cámara con el look de la película aplicado en vivo: PreviewView en modo compatible (TextureView)
 * y una pintura con la matriz de color en su capa. Se apaga cuando una página la tapa (para que la guía no dispare
 * a escondidas ni gaste batería) y se enciende al volver.
 */
@Composable
private fun ImagenReal(acc: AccionesReales, nav: Navegacion, modifier: Modifier, matriz: FloatArray) {
    val ctx = LocalContext.current
    val dueno = LocalLifecycleOwner.current
    val pintura = remember { Paint() }
    val vista = remember {
        PreviewView(ctx).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
            // la TextureView se crea cuando llega la primera imagen: se le pone la pintura al nacer
            setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
                override fun onChildViewAdded(padre: View?, hijo: View?) { (hijo as? TextureView)?.setLayerPaint(pintura) }
                override fun onChildViewRemoved(padre: View?, hijo: View?) = Unit
            })
        }
    }
    var permitido by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var negado by remember { mutableStateOf(false) }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { si -> permitido = si; negado = !si }
    LaunchedEffect(Unit) { if (!permitido) pedir.launch(Manifest.permission.CAMERA) }

    val enVisor = nav.enVisor
    LaunchedEffect(permitido, enVisor) {
        if (!permitido) return@LaunchedEffect
        if (enVisor) runCatching { acc.estudio.encender(dueno, vista.surfaceProvider, acc.frontal.value) }
        else {
            // un momento de margen: si solo se asoma una página y se vuelve, la cámara no llega a apagarse
            delay(800)
            acc.estudio.camara.apagar()
        }
    }
    // el look en directo: con la GPU (Android 13 o más) el look entero y sus efectos; si no, la matriz de color
    val vivo = LocalVivo.current
    val look = remember { if (Build.VERSION.SDK_INT >= 33) runCatching { LookVivo() }.getOrNull() else null }
    var gpuFalla by remember { mutableStateOf(false) }
    val conGpu = look != null && !gpuFalla
    LaunchedEffect(matriz.contentHashCode(), conGpu) {
        pintura.colorFilter = if (conGpu) null else ColorMatrixColorFilter(matriz)
        for (i in 0 until vista.childCount) (vista.getChildAt(i) as? TextureView)?.setLayerPaint(pintura)
        if (!conGpu && Build.VERSION.SDK_INT >= 31) vista.setRenderEffect(null)
    }
    if (conGpu && Build.VERSION.SDK_INT >= 33) LaunchedEffect(vivo, enVisor) {
        if (!enVisor) return@LaunchedEffect
        val inicio = System.nanoTime()
        try {
            while (vista.width == 0 || vista.height == 0) delay(50)
            // la tabla de color se calcula fuera del hilo de la pantalla
            withContext(Dispatchers.Default) { look!!.preparar(vivo, vista.width, vista.height) }
            while (true) {
                look!!.preparar(vivo, vista.width, vista.height)
                vista.setRenderEffect(look.efecto((System.nanoTime() - inicio) / 1e9f))
                // el grano, el ruido y la cinta se mueven: unas 24 veces por segundo
                if (!vivo.animado) break
                delay(42)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            vista.setRenderEffect(null)
            gpuFalla = true
        }
    }
    DisposableEffect(Unit) { onDispose { vista.setOnHierarchyChangeListener(null); if (Build.VERSION.SDK_INT >= 31) vista.setRenderEffect(null) } }

    Box(modifier) {
        AndroidView({ vista }, Modifier.fillMaxSize())
        if (!permitido) {
            Column(
                Modifier.fillMaxSize().background(Colores.Hondo).padding(28.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icono(Iconos.enfoque, Colores.Iris, tam = 40.dp)
                Spacer(Modifier.height(16.dp))
                BasicText("Iridia necesita la cámara", style = titulo(24.sp).copy(textAlign = TextAlign.Center))
                Spacer(Modifier.height(6.dp))
                BasicText(
                    if (negado) "Puedes darle permiso aquí o en los ajustes del móvil." else "Solo para hacer fotos: nada sale de tu móvil.",
                    style = texto(15.sp, Colores.Gris).copy(textAlign = TextAlign.Center),
                )
                Spacer(Modifier.height(20.dp))
                Pildora("Dar permiso", icono = Iconos.hecho) { pedir.launch(Manifest.permission.CAMERA) }
            }
        }
    }
}
