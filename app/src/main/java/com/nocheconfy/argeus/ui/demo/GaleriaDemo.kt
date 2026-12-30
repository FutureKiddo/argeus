package com.nocheconfy.argeus.ui.demo

import android.content.IntentSender
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.nocheconfy.argeus.logica.Carpetas
import com.nocheconfy.argeus.logica.Color
import com.nocheconfy.argeus.logica.FotoGaleria
import com.nocheconfy.argeus.logica.Hecho
import com.nocheconfy.argeus.logica.Imagen
import com.nocheconfy.argeus.logica.Lote
import com.nocheconfy.argeus.logica.Pistas
import com.nocheconfy.argeus.revelado.Revelar
import com.nocheconfy.argeus.ui.Galeria
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.random.Random

/**
 * Una galería de mentira para las capturas y las pruebas: fotos pintadas (las escenas de la demo y unas capturas de
 * pantalla) repartidas por carpetas como en un móvil de verdad. «Aplicar» solo apunta lo que se habría hecho.
 */
class GaleriaDemo(
    private var accesoActual: Galeria.Acceso = Galeria.Acceso.TODO,
    fotos: List<FotoGaleria> = ejemplo(),
    private val trabajo: CoroutineContext = Dispatchers.Default,
) : Galeria {
    var lista: List<FotoGaleria> = fotos
        private set
    val lotes = ArrayList<Lote>()
    private val vistas = LinkedHashSet<Long>()

    override fun acceso() = accesoActual
    override val permisos = listOf("android.permission.READ_MEDIA_IMAGES")
    /** Como si se hubiera dado el permiso en el aviso del sistema. */
    fun darPermiso() { accesoActual = Galeria.Acceso.TODO }

    override suspend fun fotos(): List<FotoGaleria> = lista

    override suspend fun miniatura(f: FotoGaleria, lado: Int): ImageBitmap? = withContext(trabajo) {
        val (w, h) = if (f.ancho >= f.alto) lado to (lado * f.alto / f.ancho.coerceAtLeast(1)) else (lado * f.ancho / f.alto.coerceAtLeast(1)) to lado
        val img = pintar(f, w.coerceAtLeast(30), h.coerceAtLeast(30)) ?: return@withContext null
        Revelar.aBitmap(img).asImageBitmap()
    }

    override suspend fun pistas(f: FotoGaleria): Pistas? = PISTAS[f.uri.split(':').getOrNull(1)] ?: Pistas()

    override fun yaVistas(): Set<Long> = vistas.toSet()
    override fun marcarVistas(ids: Collection<Long>) { vistas += ids }
    override var favorita: String = Carpetas.FAVORITA
    override var propias: List<String> = emptyList()

    override suspend fun aplicar(l: Lote, preguntar: suspend (IntentSender) -> Boolean): Hecho {
        lotes += l
        val fuera = l.papelera.map { it.id }.toSet()
        val adonde = l.mover.flatMap { (c, fs) -> fs.map { it.id to c } }.toMap()
        lista = lista.filter { it.id !in fuera }.map { f -> adonde[f.id]?.let { f.copy(carpeta = Carpetas.ruta(it)) } ?: f }
        return Hecho(borradas = l.papelera.size, movidas = l.movidas)
    }

    companion object {
        private val CAMARA = "DCIM/Camera/"
        private val CAPTURAS = "Pictures/Screenshots/"

        /** Lo que «vería» ML Kit en cada escena. */
        private val PISTAS = mapOf(
            "CAFE" to Pistas(etiquetas = listOf("Food")),
            "RETRATO" to Pistas(caras = 1),
            "BOSQUE" to Pistas(etiquetas = listOf("Plant")),
            "PLAYA" to Pistas(etiquetas = listOf("Place")),
            "ATARDECER" to Pistas(etiquetas = listOf("Place")),
            "NIEVE" to Pistas(etiquetas = listOf("Place")),
            "CIUDAD" to Pistas(),
            "VENTANA" to Pistas(),
            "CAPTURA" to Pistas(),
        )

        /** Unas 18 fotos de una semana: la cámara, capturas, WhatsApp, descargas y dos carpetas tuyas. */
        fun ejemplo(): List<FotoGaleria> {
            var n = 0
            val base = AccionesDemo.ms(AccionesDemo.DIA, 20, 40)
            fun foto(escena: String, carpeta: String, nombre: String, horas: Int, vertical: Boolean = true): FotoGaleria {
                n++
                val captura = escena == "CAPTURA"
                return FotoGaleria(
                    id = 1000L + n,
                    uri = "demo:$escena:${n * 7}",
                    nombre = nombre,
                    carpeta = carpeta,
                    momento = base - horas * 3_600_000L - n * 60_000L,
                    ancho = if (captura) 1080 else if (vertical) 3000 else 4000,
                    alto = if (captura) 2340 else if (vertical) 4000 else 3000,
                    tipo = if (captura) "image/png" else "image/jpeg",
                    bytes = if (captura) 900_000L else 3_400_000L,
                )
            }
            return listOf(
                foto("CAFE", CAMARA, "20261223_204012.jpg", 0),
                foto("RETRATO", CAMARA, "20261223_193301.jpg", 1),
                foto("CAPTURA", CAPTURAS, "Screenshot_20261223_181500.png", 2),
                foto("BOSQUE", CAMARA, "20261223_120512.jpg", 8),
                foto("PLAYA", CAMARA, "20261222_183011.jpg", 26, vertical = false),
                foto("CAPTURA", "Pictures/WhatsApp Images/", "Screenshot_20261222_101010.png", 34),
                foto("CAFE", "Pictures/WhatsApp Images/", "IMG-20261222-WA0012.jpg", 35),
                foto("ATARDECER", CAMARA, "20261221_172233.jpg", 51),
                foto("RETRATO", "Download/", "retrato.jpg", 60),
                foto("CIUDAD", CAMARA, "20261220_221144.jpg", 70),
                foto("VENTANA", CAMARA, "20261220_215900.jpg", 71),
                foto("CAPTURA", CAPTURAS, "Screenshot_20261219_090000.png", 98),
                foto("NIEVE", "Pictures/Viajes/", "20261218_110203.jpg", 120, vertical = false),
                foto("CAFE", "Pictures/Comida/", "20261218_140011.jpg", 122),
                foto("RETRATO", CAMARA, "20261217_190000.jpg", 145),
                foto("BOSQUE", CAMARA, "20261217_100000.jpg", 150),
                foto("PLAYA", CAMARA, "20261216_120000.jpg", 170),
                foto("CIUDAD", CAMARA, "20261216_230000.jpg", 175),
            )
        }

        /** La foto pintada (una escena de la demo o una captura de pantalla de mentira). */
        fun pintar(f: FotoGaleria, w: Int, h: Int): Imagen? {
            val p = f.uri.split(':')
            if (p.size < 3 || p[0] != "demo") return null
            val semilla = p[2].toIntOrNull() ?: 1
            if (p[1] == "CAPTURA") return captura(w, h, semilla)
            return Escenas.deArchivo("demo:${p[1]}:$semilla", w, h)
        }

        /** Una captura de pantalla de mentira: barra de arriba, una cabecera de color y unas filas de chat. */
        fun captura(w: Int, h: Int, semilla: Int): Imagen {
            val az = Random(semilla)
            val img = Imagen.llena(w, h, Color.rgb(242, 242, 246))
            fun caja(x0: Float, y0: Float, x1: Float, y1: Float, c: Int) {
                for (y in (y0 * h).toInt().coerceIn(0, h) until (y1 * h).toInt().coerceIn(0, h))
                    for (x in (x0 * w).toInt().coerceIn(0, w) until (x1 * w).toInt().coerceIn(0, w)) img[x, y] = c
            }
            val tono = listOf(Color.rgb(90, 120, 230), Color.rgb(40, 160, 120), Color.rgb(200, 90, 140))[semilla % 3]
            caja(0f, 0f, 1f, 0.035f, Color.rgb(20, 20, 24))
            caja(0f, 0.035f, 1f, 0.11f, tono)
            var y = 0.15f
            while (y < 0.9f) {
                val mio = az.nextBoolean()
                val largo = 0.35f + az.nextFloat() * 0.4f
                val alto = 0.035f + az.nextFloat() * 0.04f
                if (mio) caja(1f - 0.05f - largo, y, 0.95f, y + alto, Color.rgb(210, 225, 255)) else caja(0.05f, y, 0.05f + largo, y + alto, Color.rgb(255, 255, 255))
                y += alto + 0.025f
            }
            caja(0f, 0.92f, 1f, 1f, Color.rgb(255, 255, 255))
            return img
        }
    }
}
