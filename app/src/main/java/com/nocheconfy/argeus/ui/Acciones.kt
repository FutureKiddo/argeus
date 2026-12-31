package com.nocheconfy.argeus.ui

import android.content.Context
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.nocheconfy.argeus.camara.Calidad
import com.nocheconfy.argeus.camara.Camara
import com.nocheconfy.argeus.camara.ModoFabricante
import com.nocheconfy.argeus.logica.Collage
import com.nocheconfy.argeus.logica.Ajustes
import com.nocheconfy.argeus.logica.DatosToma
import com.nocheconfy.argeus.logica.Exposicion
import com.nocheconfy.argeus.logica.Guia
import com.nocheconfy.argeus.logica.OpcionesCamara
import com.nocheconfy.argeus.logica.Papelera
import com.nocheconfy.argeus.logica.Pelicula
import com.nocheconfy.argeus.logica.PlanDisparo
import com.nocheconfy.argeus.logica.Plano
import com.nocheconfy.argeus.logica.Proporcion
import com.nocheconfy.argeus.logica.Revelado
import com.nocheconfy.argeus.logica.Toma
import com.nocheconfy.argeus.integracion.ElysiumFotos
import com.nocheconfy.argeus.revelado.Revelar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs

/** El flash, en el orden en que se va cambiando al tocarlo. */
enum class Flash(val nombre: String, val modo: Int) { NO("Sin flash", 0), AUTO("Flash automático", 2), SI("Flash encendido", 1) }

/** Los mandos manuales (la pantalla «Pro»). */
enum class Mando(val nombre: String) { EV("EV"), ISO("ISO"), VELOCIDAD("Velocidad"), BLANCO("Blanco"), ENFOQUE("Enfoque") }

/**
 * Lo que tienen puesto los mandos. EV va en tercios de paso (−6..6 = −2..+2), la velocidad en nanosegundos y el blanco
 * en kelvin (el blanco no lo cambia la cámara: se apunta en el revelado y se ve en directo con la matriz del visor).
 */
data class Mandos(
    val manual: Boolean = false,
    val ev: Int = 0,
    val iso: Int = 100,
    val tiempoNs: Long = 4_000_000L,
    val blanco: Int = BLANCO_NEUTRO,
    val elegido: Mando = Mando.EV,
    /** Enfoque a mano: 0 = infinito, 1 = lo más cerca; null = automático. */
    val enfoque: Float? = null,
    val calidad: Calidad = Calidad.MAXIMA,
    val modo: ModoFabricante = ModoFabricante.NINGUNO,
    /** El tinte del blanco: −10 (hacia verde) .. +10 (hacia magenta), como en las cámaras de cine. */
    val tinte: Int = 0,
) {
    /** El blanco como ajuste de temperatura y tinte del revelado (5200 K y tinte 0 = neutro). */
    val ajustesBlanco: Ajustes get() = Ajustes(temperatura = ((blanco - BLANCO_NEUTRO) / 3000f).coerceIn(-1f, 1f), matiz = (tinte / 20f).coerceIn(-0.5f, 0.5f))

    val tocados get() = ev != 0 || manual || blanco != BLANCO_NEUTRO || enfoque != null || tinte != 0

    /** Vuelve a automático lo de la exposición y el enfoque (la calidad y el modo se quedan: son de cómo se guarda). */
    fun aAutomatico() = Mandos(elegido = elegido, calidad = calidad, modo = modo)

    companion object {
        const val BLANCO_NEUTRO = 5200
        val ISOS = listOf(50, 64, 80, 100, 125, 160, 200, 250, 320, 400, 500, 640, 800, 1000, 1250, 1600, 2000, 2500, 3200)
        val TIEMPOS = listOf(4000, 2000, 1000, 500, 250, 125, 60, 30, 15, 8, 4, 2).map { 1_000_000_000L / it } + listOf(1_000_000_000L)
        val BLANCOS = (2500..9000 step 100).toList()

        /** Los blancos de siempre, por la luz que hay (como en las cámaras): el nombre y sus kelvin. */
        val PRESETS_BLANCO = listOf(
            "Auto" to BLANCO_NEUTRO, "Sol" to 5500, "Nublado" to 6500, "Sombra" to 7500, "Bombilla" to 3200, "Fluorescente" to 4000,
        )

        fun tinteTexto(t: Int): String = when {
            t == 0 -> "0"
            t > 0 -> "+$t M"
            else -> "−${-t} V"
        }

        fun evTexto(tercios: Int): String {
            if (tercios == 0) return "0"
            val v = tercios / 3f
            val s = String.format(Locale.forLanguageTag("es"), "%.1f", abs(v)).removeSuffix(",0")
            return (if (tercios > 0) "+" else "−") + s
        }

        fun tiempoTexto(ns: Long): String = DatosToma.tiempoTexto(ns / 1e9).removeSuffix(" s")

        /** Pasos de la rueda del enfoque (de infinito a lo más cerca). */
        const val PASOS_ENFOQUE = 41

        /** «∞», «3 m», «45 cm», «12 cm» a partir de la fracción y las dioptrías de la lente. */
        fun distanciaTexto(fraccion: Float?, dioptriasMax: Float): String {
            if (fraccion == null) return "Auto"
            val d = fraccion * dioptriasMax
            if (d < 0.05f) return "∞"
            val m = 1f / d
            return if (m >= 1f) String.format(Locale.forLanguageTag("es"), if (m >= 10f) "%.0f m" else "%.1f m", m).replace(",0 m", " m") else "${(m * 100).toInt()} cm"
        }
    }
}

/** Dónde se ha enfocado (0..1 del visor) y si ha encontrado una cara ahí. */
data class Enfoque(val x: Float, val y: Float, val cara: Boolean, val vez: Int, val fijado: Boolean = false)

/**
 * Todo lo que la interfaz puede pedir. Las pantallas no saben si detrás hay una cámara de verdad ([AccionesReales])
 * o la de demostración ([AccionesDemo], para las capturas y las pruebas).
 */
interface Acciones {
    val estado: StateFlow<com.nocheconfy.argeus.ui.Estudio.Estado>
    val capacidades: StateFlow<Camara.Capacidades>
    val medida: StateFlow<Exposicion.Medida?>
    val frontal: StateFlow<Boolean>
    val flash: StateFlow<Flash>
    val mandos: StateFlow<Mandos>
    val enfoque: StateFlow<Enfoque?>
    val zoom: StateFlow<Float>

    /** Todas las fotos, de la más nueva a la más vieja (las de la papelera también: llevan su estado). */
    val tomas: StateFlow<List<Toma>>
    val guias: StateFlow<List<Guia>>
    fun ahora(): Long
    val zona: java.time.ZoneId get() = java.time.ZoneId.systemDefault()
    fun hoy(): java.time.LocalDate = java.time.Instant.ofEpochMilli(ahora()).atZone(zona).toLocalDate()

    // ---- la cámara
    fun proporcion(p: Proporcion)
    fun plano(p: Plano)
    fun pelicula(p: Pelicula)
    fun plan(p: PlanDisparo)
    fun usarGuia(g: Guia?)
    fun disparar()
    fun ponerZoom(z: Float)
    /**
     * «Calibrar el nivel»: toma la postura de ahora como recta (el móvil apoyado recto). Devuelve la corrección en
     * grados, o null si ahora no está casi recto (o mirando al suelo). La guarda quien la pide (en las preferencias).
     */
    fun calibrarNivel(): Float? = null
    /** Una muestra del sensor de gravedad (m/s², ejes del móvil en vertical): mueve el nivel, sin esperar a la cámara. */
    fun sensor(gx: Float, gy: Float, gz: Float, ahoraMs: Long) {}
    /** El nivel empieza de cero (al volver a la app). */
    fun reiniciarNivel() {}
    /** Pone la corrección del nivel (de las preferencias, al arrancar o al quitarla). */
    fun ponerCalibracionNivel(grados: Float) {}
    fun ponerFlash(f: Flash)
    fun enfocar(x: Float, y: Float)
    /** Mantener pulsado: fija el enfoque y la exposición ahí hasta que se toca otra vez. */
    fun fijar(x: Float, y: Float)
    fun girar()
    fun ponerMandos(m: Mandos)
    fun borrarGuia(id: String)

    /** Lo que has tocado de cada cámara de antes (por su id): su fecha, su flash, el papel… */
    val opciones: StateFlow<Map<String, OpcionesCamara>>
    fun ponerOpciones(id: String, o: OpcionesCamara)

    /** Tu vitrina de cámaras de antes: en qué orden salen, cómo las has llamado y cuáles escondes. */
    val vitrina: StateFlow<com.nocheconfy.argeus.logica.Vitrina>
    fun ponerVitrina(v: com.nocheconfy.argeus.logica.Vitrina)

    /** La fila «Efecto»: lo que va encima de cualquier cámara de antes (la fecha, el borde, la luz…). */
    val efecto: StateFlow<com.nocheconfy.argeus.logica.EfectoCamara>
    fun ponerEfecto(e: com.nocheconfy.argeus.logica.EfectoCamara)

    /** «Buscar foto»: mira la escena y propone hasta tres encuadres. */
    fun buscarFoto()
    /** Elige uno de los encuadres propuestos (se acerca solo con el zoom si puede); null = volver a verlos todos. */
    fun elegirFoto(i: Int?)
    fun cerrarBusqueda()

    /** La foto de una guía (o su silueta recortada) para pintarla en el visor y en la hoja. */
    suspend fun imagenGuia(g: Guia, silueta: Boolean = false, lado: Int = 720): ImageBitmap?

    // ---- las fotos
    fun decidir(id: String, estado: Toma.Estado)
    fun favorita(id: String, si: Boolean)
    fun vaciarPapelera(): Int
    fun revelado(id: String, r: Revelado)
    suspend fun miniatura(t: Toma, r: Revelado = t.revelado, lado: Int = 480): ImageBitmap?
    /** Revela y guarda en la galería; devuelve el error en palabras, o null si ha ido bien. */
    suspend fun exportar(id: String): String?
    /** «Mandar al PC»: la guarda en la galería si hace falta y se la pasa a Elysium; el error en palabras, o null. */
    suspend fun mandarAlPc(id: String): String? = "Esto solo va con la cámara de verdad"
    /** Pinta el collage y lo guarda en la galería; el error en palabras, o null si ha ido bien. */
    suspend fun guardarCollage(c: Collage): String?
    fun limpiarError()
}

/**
 * Hasta cuánto cambia el zoom de golpe, en veces (un pellizco: de 4× a 5× igual que de 1× a 1,25×); más que eso (un
 * botón de lente) se desliza.
 */
private const val SALTO_ZOOM = 1.35f

/** La de verdad: la cámara del móvil ([Estudio]) y la base de datos de fotos. */
class AccionesReales(private val ctx: Context, private val ambito: CoroutineScope) : Acciones {
    val estudio = Estudio(ctx, ambito)
    override val estado get() = estudio.estado
    override val capacidades get() = estudio.camara.capacidades
    override val medida = MutableStateFlow<Exposicion.Medida?>(null)
    override val frontal = MutableStateFlow(false)
    override val flash = MutableStateFlow(Flash.NO)
    override val mandos = MutableStateFlow(Mandos())
    override val enfoque = MutableStateFlow<Enfoque?>(null)
    override val zoom = MutableStateFlow(1f)
    override val tomas = MutableStateFlow<List<Toma>>(emptyList())
    override val guias = MutableStateFlow<List<Guia>>(emptyList())
    private var enfoques = 0
    private val guardadas = ctx.getSharedPreferences(com.nocheconfy.argeus.datos.Nombres.AJUSTES, Context.MODE_PRIVATE)
    override val opciones = MutableStateFlow(OpcionesCamara.deJson(guardadas.getString("opcionesCamaras", null)))
    override val vitrina = MutableStateFlow(com.nocheconfy.argeus.logica.Vitrina.deJson(guardadas.getString("vitrina", null)))
    override val efecto = MutableStateFlow(com.nocheconfy.argeus.logica.EfectoCamara.porNombre(guardadas.getString("efectoCamara", null)))

    init {
        estudio.opciones = opciones.value
        estudio.efecto = efecto.value
        ambito.launch(Dispatchers.IO) {
            estudio.base.vaciarCaducadas()
            recargar()
        }
        // cada foto nueva aparece en el carrete; la luz del analizador llega al histograma
        ambito.launch { var antes = 0; estudio.estado.collect { e -> if (e.fotosSesion != antes) { antes = e.fotosSesion; withContext(Dispatchers.IO) { recargar() } } } }
        ambito.launch { estudio.analizador.lectura.collect { l -> medida.value = l?.luz } }
    }

    private fun recargar() {
        tomas.value = estudio.base.tomas()
        guias.value = estudio.base.guias()
    }

    override fun ahora() = System.currentTimeMillis()
    override fun proporcion(p: Proporcion) = estudio.proporcion(p)
    override fun plano(p: Plano) = estudio.plano(p)
    override fun pelicula(p: Pelicula) = estudio.pelicula(p)
    override fun plan(p: PlanDisparo) = estudio.plan(p)
    override fun usarGuia(g: Guia?) = estudio.usarGuia(g)
    override fun disparar() = estudio.disparar(mandos.value.ajustesBlanco)
    /**
     * El zoom: el pellizco, los botones de lente y el de «Buscar foto» van todos al mismo zoom de CameraX, que vale a la
     * vez para la vista, el análisis y la foto. Un salto grande (un botón: 1× → 2×) se desliza en vez de ir de golpe,
     * como en las cámaras buenas: así el cambio de lente del móvil no se nota como un salto.
     */
    override fun ponerZoom(z: Float) {
        val destino = z.coerceIn(capacidades.value.zoom)
        val desde = zoom.value
        zoomSuave?.cancel()
        val veces = destino.coerceAtLeast(0.01f) / desde.coerceAtLeast(0.01f)
        if (veces in (1f / SALTO_ZOOM)..SALTO_ZOOM) { fijarZoom(destino); return }
        zoomSuave = ambito.launch { deslizarZoom(desde, destino, 10) }
    }

    private fun fijarZoom(z: Float) {
        zoom.value = z
        estudio.zoomActual = z
        estudio.camara.zoom(z)
    }

    /** De [desde] a [hasta] en [pasos] (en escala de veces, que es como se nota el zoom: de 1× a 2× igual que de 2× a 4×). */
    private suspend fun deslizarZoom(desde: Float, hasta: Float, pasos: Int) {
        val a = desde.coerceAtLeast(0.1f)
        for (k in 1..pasos) {
            val t = k / pasos.toFloat()
            val suave = t * t * (3 - 2 * t)
            fijarZoom(a * Math.pow((hasta / a).toDouble(), suave.toDouble()).toFloat())
            kotlinx.coroutines.delay(22)
        }
        fijarZoom(hasta)
    }

    override fun calibrarNivel(): Float? = estudio.horizonte.calibrar()
    override fun sensor(gx: Float, gy: Float, gz: Float, ahoraMs: Long) = estudio.sensor(gx, gy, gz, ahoraMs)
    override fun reiniciarNivel() = estudio.reiniciarNivel()
    override fun ponerCalibracionNivel(grados: Float) { estudio.horizonte.calibracion = grados }

    private var zoomSuave: kotlinx.coroutines.Job? = null

    override fun buscarFoto() = estudio.buscarFoto()

    override fun elegirFoto(i: Int?) {
        estudio.elegirFoto(i)
        if (i == null) return
        // como en las cámaras buenas: el zoom va solo hasta el encuadre (deslizándose, no de golpe)
        zoomSuave?.cancel()
        zoomSuave = ambito.launch {
            val desde = zoom.value
            val hasta = estudio.zoomParaFoto(i)
            if (kotlin.math.abs(hasta - desde) < 0.04f) return@launch
            deslizarZoom(desde, hasta.coerceIn(capacidades.value.zoom), 12)
        }
    }

    override fun cerrarBusqueda() { zoomSuave?.cancel(); estudio.cerrarBusqueda() }
    override fun ponerFlash(f: Flash) { flash.value = f; estudio.camara.flash(f.modo) }
    override fun enfocar(x: Float, y: Float) {
        estudio.camara.enfocar(x, y)
        val cara = estudio.estado.value.propuesta != null && estudio.analizador.lectura.value?.fotograma?.sujetos?.any { it.caja.dentro(x, y) } == true
        enfoque.value = Enfoque(x, y, cara, ++enfoques)
    }

    override fun fijar(x: Float, y: Float) {
        estudio.camara.fijar(x, y)
        enfoque.value = Enfoque(x, y, cara = false, vez = ++enfoques, fijado = true)
    }

    override fun girar() {
        frontal.value = !frontal.value
        estudio.girar(frontal.value)
    }

    override fun ponerMandos(m: Mandos) {
        val antes = mandos.value
        mandos.value = m
        if (m.calidad != antes.calidad || m.modo != antes.modo) estudio.configurar(m.calidad, m.modo)
        estudio.camara.exposicion(if (m.manual) Camara.Exposicion.Manual(m.iso, m.tiempoNs) else Camara.Exposicion.Auto(m.ev))
        if (m.enfoque != antes.enfoque) estudio.camara.enfoqueManual(m.enfoque)
    }

    override fun ponerOpciones(id: String, o: OpcionesCamara) {
        opciones.value = if (o.tocadas) opciones.value + (id to o) else opciones.value - id
        estudio.opciones = opciones.value
        guardadas.edit().putString("opcionesCamaras", OpcionesCamara.aJson(opciones.value)).apply()
    }

    override fun ponerVitrina(v: com.nocheconfy.argeus.logica.Vitrina) {
        vitrina.value = v
        guardadas.edit().apply { if (v.tocada) putString("vitrina", com.nocheconfy.argeus.logica.Vitrina.aJson(v)) else remove("vitrina") }.apply()
    }

    override fun ponerEfecto(e: com.nocheconfy.argeus.logica.EfectoCamara) {
        efecto.value = e
        estudio.efecto = e
        guardadas.edit().putString("efectoCamara", e.name).apply()
    }

    override fun borrarGuia(id: String) {
        guias.value.firstOrNull { it.id == id }?.let { estudio.borrarArchivosGuia(it) }
        if (estado.value.guia?.id == id) estudio.usarGuia(null)
        estudio.base.borrarGuia(id)
        guias.value = estudio.base.guias()
    }

    private fun cambiar(id: String, f: (Toma) -> Toma) {
        val t = tomas.value.firstOrNull { it.id == id } ?: return
        val nueva = f(t)
        tomas.value = tomas.value.map { if (it.id == id) nueva else it }
        ambito.launch(Dispatchers.IO) { estudio.base.actualizar(nueva) }
    }

    override fun decidir(id: String, estado: Toma.Estado) = cambiar(id) {
        when (estado) {
            Toma.Estado.DESCARTADA -> it.copy(estado = estado, descartadaEn = ahora())
            Toma.Estado.GUARDADA -> if (it.estado == Toma.Estado.DESCARTADA) Papelera.recuperar(it) else it.copy(estado = estado)
            Toma.Estado.NUEVA -> it.copy(estado = estado, descartadaEn = null)
        }
    }

    override fun favorita(id: String, si: Boolean) = cambiar(id) { it.copy(favorita = si) }
    override fun revelado(id: String, r: Revelado) = cambiar(id) { it.copy(revelado = r) }

    override fun vaciarPapelera(): Int {
        val fuera = tomas.value.filter { it.estado == Toma.Estado.DESCARTADA }
        tomas.value = tomas.value - fuera.toSet()
        ambito.launch(Dispatchers.IO) { fuera.forEach { estudio.base.borrar(it) } }
        return fuera.size
    }

    override suspend fun miniatura(t: Toma, r: Revelado, lado: Int): ImageBitmap? = withContext(Dispatchers.Default) {
        runCatching { Revelar.miniatura(File(t.archivo), r, lado)?.asImageBitmap() }.getOrNull()
    }

    override suspend fun exportar(id: String): String? {
        val t = tomas.value.firstOrNull { it.id == id } ?: return "Esa foto ya no está"
        val uri = try {
            estudio.exportar(t)
        } catch (e: Exception) {
            return "No se ha podido guardar en la galería"
        }
        // con «Mandar al PC» puesto, la que se guarda va también a Elysium (si no está, no pasa nada)
        if (ElysiumFotos.auto(ctx)) runCatching { ElysiumFotos.mandar(ctx, uri, "auto", datosElysium(t)) }
        return null
    }

    /** Lo que viaja de la toma con la foto: su id, el móvil y la película (si no es la natural). */
    private fun datosElysium(t: Toma) = ElysiumFotos.Datos(
        toma = t.id,
        camara = t.datos.camara.orEmpty(),
        pelicula = Pelicula.porId(t.revelado.pelicula).takeIf { it != Pelicula.NATURAL }?.nombre.orEmpty(),
        momento = t.momento,
    )

    override suspend fun mandarAlPc(id: String): String? {
        // el botón solo sale con Elysium; esto es por si lo quitan con la foto abierta
        if (!ElysiumFotos.instalada(ctx)) return "Elysium ya no está en este móvil"
        val t = tomas.value.firstOrNull { it.id == id } ?: return "Esa foto ya no está"
        // la que ya se guardó en la galería, si sigue ahí; si no (o nunca se guardó), se guarda ahora
        val previa = estudio.uriExportada(id)?.let { runCatching { android.net.Uri.parse(it) }.getOrNull() }
        if (previa != null && ElysiumFotos.mandar(ctx, previa, "elegidas", datosElysium(t))) return null
        val nueva = try {
            estudio.exportar(t)
        } catch (_: Exception) {
            return "No se ha podido guardar la foto para mandarla"
        }
        return if (ElysiumFotos.mandar(ctx, nueva, "elegidas", datosElysium(t))) null else "No se ha podido pasar la foto a Elysium"
    }

    override suspend fun guardarCollage(c: Collage): String? {
        val uri = try {
            withContext(Dispatchers.Default) { com.nocheconfy.argeus.revelado.Collagista.guardar(ctx, c, tomas.value) }
        } catch (e: Exception) {
            return "No se ha podido guardar el collage"
        }
        if (ElysiumFotos.auto(ctx)) runCatching { ElysiumFotos.mandar(ctx, uri, "auto", ElysiumFotos.Datos(collage = true)) }
        return null
    }

    override fun limpiarError() = estudio.limpiarError()

    fun guiaDesde(uris: List<android.net.Uri>) {
        estudio.guiaDesde(uris) { ambito.launch(Dispatchers.IO) { guias.value = estudio.base.guias() } }
    }

    fun guiaDesde(uri: android.net.Uri) = guiaDesde(listOf(uri))

    override suspend fun imagenGuia(g: Guia, silueta: Boolean, lado: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val archivo = if (silueta) estudio.silueta(g) else g.foto?.let { File(it) }
            archivo?.takeIf { it.exists() }?.let { com.nocheconfy.argeus.camara.Lector.leer(it, lado)?.asImageBitmap() }
        }.getOrNull()
    }

    fun cerrar() = estudio.cerrar()
}

/** Agrupa las fotos por día, de hoy hacia atrás («Hoy», «Ayer», «Lunes 21»…). */
fun porDias(tomas: List<Toma>, hoy: java.time.LocalDate, zona: java.time.ZoneId = java.time.ZoneId.systemDefault()): List<Pair<java.time.LocalDate, List<Toma>>> =
    tomas.groupBy { java.time.Instant.ofEpochMilli(it.momento).atZone(zona).toLocalDate() }
        .toSortedMap(compareByDescending { it })
        .map { (d, l) -> d to l.sortedByDescending { it.momento } }

