package com.nocheconfy.argeus.galeria

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import com.nocheconfy.argeus.logica.Carpetas
import com.nocheconfy.argeus.logica.FotoGaleria
import com.nocheconfy.argeus.logica.Hecho
import com.nocheconfy.argeus.logica.Lote
import com.nocheconfy.argeus.logica.Pistas
import com.nocheconfy.argeus.ui.Galeria
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * La galería de verdad (MediaStore). Mandar a la papelera y mover se hace con las peticiones del sistema
 * (Android 11 o más): una por tanda, así sale un solo aviso para muchas fotos. Lo que ve ML Kit se mira en el móvil.
 */
class GaleriaReal(private val ctx: Context) : Galeria {
    private val cr = ctx.contentResolver
    private val prefs = ctx.getSharedPreferences(com.nocheconfy.argeus.datos.Nombres.ORDENAR, Context.MODE_PRIVATE)

    private val caras by lazy {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setMinFaceSize(0.08f)
                .build(),
        )
    }
    private val cosas by lazy {
        ObjectDetection.getClient(
            ObjectDetectorOptions.Builder()
                .setDetectorMode(ObjectDetectorOptions.SINGLE_IMAGE_MODE)
                .enableMultipleObjects()
                .enableClassification()
                .build(),
        )
    }
    private var conDetectores = false

    override fun acceso(): Galeria.Acceso {
        if (Build.VERSION.SDK_INT < 30) return Galeria.Acceso.ANTIGUO
        fun tiene(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
        return when {
            Build.VERSION.SDK_INT >= 33 && tiene(Manifest.permission.READ_MEDIA_IMAGES) -> Galeria.Acceso.TODO
            Build.VERSION.SDK_INT >= 34 && tiene(SOLO_ELEGIDAS) -> Galeria.Acceso.ALGUNAS
            Build.VERSION.SDK_INT < 33 && tiene(Manifest.permission.READ_EXTERNAL_STORAGE) -> Galeria.Acceso.TODO
            else -> Galeria.Acceso.NO
        }
    }

    override val permisos: List<String> = when {
        Build.VERSION.SDK_INT >= 34 -> listOf(Manifest.permission.READ_MEDIA_IMAGES, SOLO_ELEGIDAS)
        Build.VERSION.SDK_INT >= 33 -> listOf(Manifest.permission.READ_MEDIA_IMAGES)
        else -> listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    override suspend fun fotos(): List<FotoGaleria> = withContext(Dispatchers.IO) {
        val columnas = arrayOf(
            MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME, MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.DATE_TAKEN, MediaStore.Images.Media.DATE_ADDED, MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT, MediaStore.Images.Media.MIME_TYPE, MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.ORIENTATION,
        )
        val lista = ArrayList<FotoGaleria>()
        // la consulta normal ya deja fuera las de la papelera y las que se están guardando
        val cursor = cr.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            columnas,
            null,
            null,
            "${MediaStore.Images.Media.DATE_ADDED} DESC",
        ) ?: error("MediaStore no devolvió la galería.")
        cursor.use { c ->
            val iId = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val iNombre = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val iRuta = c.getColumnIndexOrThrow(MediaStore.Images.Media.RELATIVE_PATH)
            val iTomada = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
            val iLlegada = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val iAncho = c.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
            val iAlto = c.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
            val iTipo = c.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
            val iBytes = c.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
            val iGiro = c.getColumnIndexOrThrow(MediaStore.Images.Media.ORIENTATION)
            while (c.moveToNext()) {
                val id = c.getLong(iId)
                val tomada = if (c.isNull(iTomada)) 0L else c.getLong(iTomada)
                val girada = (if (c.isNull(iGiro)) 0 else c.getInt(iGiro)) % 180 != 0
                val w = c.getInt(iAncho)
                val h = c.getInt(iAlto)
                lista += FotoGaleria(
                    id = id,
                    uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id).toString(),
                    nombre = c.getString(iNombre) ?: "",
                    carpeta = c.getString(iRuta) ?: "",
                    momento = if (tomada > 0) tomada else c.getLong(iLlegada) * 1000L,
                    ancho = if (girada) h else w,
                    alto = if (girada) w else h,
                    tipo = c.getString(iTipo) ?: "image/*",
                    bytes = c.getLong(iBytes),
                )
            }
        }
        lista
    }

    override suspend fun miniatura(f: FotoGaleria, lado: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching { cr.loadThumbnail(Uri.parse(f.uri), Size(lado, lado), null).asImageBitmap() }.getOrNull()
    }

    override suspend fun pistas(f: FotoGaleria): Pistas? = withContext(Dispatchers.Default) {
        val bmp = runCatching { cr.loadThumbnail(Uri.parse(f.uri), Size(640, 640), null) }.getOrNull() ?: return@withContext null
        val entrada = InputImage.fromBitmap(bmp, 0)
        conDetectores = true
        val nCaras = runCatching { Tasks.await(caras.process(entrada), 4, TimeUnit.SECONDS).size }.getOrNull() ?: 0
        val area = (bmp.width * bmp.height).coerceAtLeast(1).toFloat()
        // solo lo que se ve bien (no una mota en una esquina) y con una clase clara
        val etiquetas = runCatching { Tasks.await(cosas.process(entrada), 4, TimeUnit.SECONDS) }.getOrNull().orEmpty()
            .filter { it.boundingBox.width() * it.boundingBox.height() / area > 0.04f }
            .flatMap { o -> o.labels.filter { it.confidence >= 0.5f }.map { it.text } }
        Pistas(nCaras, etiquetas.distinct())
    }

    override fun yaVistas(): Set<Long> =
        prefs.getString("vistas", null)?.split(',')?.mapNotNull { it.toLongOrNull() }?.toSet().orEmpty()

    override fun marcarVistas(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        // las más recientes al final; como mucho 20 000 (unas decenas de KB)
        val todas = (prefs.getString("vistas", null)?.split(',')?.mapNotNull { it.toLongOrNull() }.orEmpty() + ids).distinct().takeLast(20_000)
        prefs.edit().putString("vistas", todas.joinToString(",")).apply()
    }

    override var favorita: String
        get() = prefs.getString("favorita", null) ?: Carpetas.FAVORITA
        set(v) { prefs.edit().putString("favorita", v).apply() }

    override var propias: List<String>
        get() = prefs.getString("propias", null)?.split('\n')?.filter { it.isNotBlank() }.orEmpty()
        set(v) { prefs.edit().putString("propias", v.joinToString("\n")).apply() }

    override suspend fun aplicar(l: Lote, preguntar: suspend (IntentSender) -> Boolean): Hecho {
        if (Build.VERSION.SDK_INT < 30) return Hecho(fallidas = l.cuantas)
        var hecho = Hecho()
        // primero la papelera: la galería del móvil las guarda 30 días
        for (tanda in l.tandasPapelera()) {
            val peticion = runCatching { MediaStore.createTrashRequest(cr, tanda.map { Uri.parse(it.uri) }, true) }.getOrNull()
            hecho += when {
                peticion == null -> Hecho(fallidas = tanda.size)
                preguntar(peticion.intentSender) -> Hecho(borradas = tanda.size)
                else -> Hecho(canceladas = tanda.size, sinHacer = tanda.map { it.id }.toSet())
            }
        }
        // luego lo que cambia de carpeta: permiso para tocarlas y se les cambia la ruta (el archivo se mueve solo)
        for (tanda in l.tandasMover()) {
            val peticion = runCatching { MediaStore.createWriteRequest(cr, tanda.map { Uri.parse(it.second.uri) }) }.getOrNull()
            if (peticion == null) { hecho += Hecho(fallidas = tanda.size); continue }
            if (!preguntar(peticion.intentSender)) { hecho += Hecho(canceladas = tanda.size, sinHacer = tanda.map { it.second.id }.toSet()); continue }
            hecho += withContext(Dispatchers.IO) {
                var bien = 0
                var mal = 0
                for ((carpeta, f) in tanda) {
                    val ok = runCatching {
                        cr.update(Uri.parse(f.uri), ContentValues().apply { put(MediaStore.Images.Media.RELATIVE_PATH, Carpetas.ruta(carpeta)) }, null, null) > 0
                    }.getOrDefault(false)
                    if (ok) bien++ else mal++
                }
                Hecho(movidas = bien, fallidas = mal)
            }
        }
        return hecho
    }

    fun cerrar() {
        if (!conDetectores) return
        runCatching { caras.close() }
        runCatching { cosas.close() }
    }

    private companion object {
        /** Android 14: «acceso limitado» (solo las fotos que eliges). */
        const val SOLO_ELEGIDAS = "android.permission.READ_MEDIA_VISUAL_USER_SELECTED"
    }
}
