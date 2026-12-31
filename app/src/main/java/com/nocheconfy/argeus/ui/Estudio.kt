package com.nocheconfy.argeus.ui

import android.content.Context
import android.net.Uri
import androidx.camera.core.Preview
import androidx.lifecycle.LifecycleOwner
import com.nocheconfy.argeus.camara.Analizador
import com.nocheconfy.argeus.camara.Camara
import com.nocheconfy.argeus.camara.Referencia
import com.nocheconfy.argeus.datos.Base
import com.nocheconfy.argeus.logica.Ajustes
import com.nocheconfy.argeus.logica.Alineador
import com.nocheconfy.argeus.logica.Buscador
import com.nocheconfy.argeus.logica.Busqueda
import com.nocheconfy.argeus.logica.Consejo
import com.nocheconfy.argeus.logica.Encaje
import com.nocheconfy.argeus.logica.Entrenador
import com.nocheconfy.argeus.logica.Esqueleto
import com.nocheconfy.argeus.logica.Exposicion
import com.nocheconfy.argeus.logica.Guia
import com.nocheconfy.argeus.logica.girado
import com.nocheconfy.argeus.logica.Horizonte
import com.nocheconfy.argeus.logica.MarcoVisto
import com.nocheconfy.argeus.logica.NivelEnVivo
import com.nocheconfy.argeus.logica.Pelicula
import com.nocheconfy.argeus.logica.PlanDisparo
import com.nocheconfy.argeus.logica.Plano
import com.nocheconfy.argeus.logica.Proporcion
import com.nocheconfy.argeus.logica.Propuesta
import com.nocheconfy.argeus.logica.Revelado
import com.nocheconfy.argeus.logica.Toma
import com.nocheconfy.argeus.revelado.Revelar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * El cerebro de la pantalla de cámara: junta la cámara, el análisis, la guía, el encuadre automático, el entrenador,
 * el nivel y el disparo. La interfaz (la que elijas de los diseños) solo lee [estado] y llama a estas funciones.
 */
class Estudio(private val contexto: Context, private val ambito: CoroutineScope) {

    data class Estado(
        val proporcion: Proporcion = Proporcion.P3_4,
        val plano: Plano = Plano.AUTO,
        val pelicula: Pelicula = Pelicula.NATURAL,
        val guia: Guia? = null,
        val lectura: Alineador.Lectura? = null,
        /** Las personas que ve la cámara ahora (para marcar en la guía qué parte mover). */
        val vivos: List<Esqueleto> = emptyList(),
        val propuesta: Propuesta? = null,
        val consejo: Consejo? = null,
        /** El nivel (del sensor, unas 30 veces por segundo): lo torcido respecto al ángulo recto en que lo sujetas. */
        val giro: Float = 0f,
        val nivelado: Boolean = false,
        /** Si el nivel sabe algo: mirando al suelo o al cielo no hay horizonte que medir. */
        val nivelValido: Boolean = false,
        val mirando: Horizonte.Mirando = Horizonte.Mirando.DELANTE,
        /** Cómo sujetas el móvil: 0 en vertical, 90 girado a la izquierda, 180 boca abajo, 270 girado a la derecha. */
        val orientacion: Int = 0,
        val plan: PlanDisparo = PlanDisparo.Ya,
        val cuenta: Int? = null,
        val disparando: Boolean = false,
        val ultima: Toma? = null,
        val sesion: String = UUID.randomUUID().toString(),
        val fotosSesion: Int = 0,
        val error: String? = null,
        /** Cuántas fotos de guía se están preparando ahora (para enseñar «Preparando tu guía…»). */
        val preparandoGuias: Int = 0,
        /** «Buscar foto»: buscando, los encuadres que ha encontrado o cómo vas hacia el elegido. */
        val busqueda: Busqueda? = null,
    )

    val analizador = Analizador()
    val camara = Camara(contexto, analizador)
    val base = Base(contexto)
    private val referencia = Referencia(contexto)
    val horizonte = Horizonte()
    /** El nivel va solo, desde el sensor (no espera al análisis de la cámara). */
    val nivel = NivelEnVivo(horizonte)

    private val _estado = MutableStateFlow(Estado())
    val estado: StateFlow<Estado> = _estado
    private var alineador: Alineador? = null
    /** Cómo estaba girado el mundo para «Buscar foto» ([Encaje.giroMundo]): sus encuadres van en ese marco. */
    private var giroBusqueda = 0
    private var bucle: Job? = null
    private val buscador = Buscador()
    /** El buscador se toca desde el análisis y desde los botones: de uno en uno. */
    private val turnoBuscador = Mutex()
    /** El zoom puesto ahora (lo apunta quien lo cambia), para que los encuadres crezcan con él. */
    @Volatile var zoomActual = 1f
    /** Lo que has tocado de cada cámara de antes (su fecha, su flash, el papel…): lo apunta quien lo cambia. */
    @Volatile var opciones: Map<String, com.nocheconfy.argeus.logica.OpcionesCamara> = emptyMap()
    /** El efecto de la fila «Efecto» que va encima de las cámaras de antes. */
    @Volatile var efecto: com.nocheconfy.argeus.logica.EfectoCamara = com.nocheconfy.argeus.logica.EfectoCamara.NINGUNO

    private var dueno: LifecycleOwner? = null
    private var vista: Preview.SurfaceProvider? = null

    suspend fun encender(dueno: LifecycleOwner, vista: Preview.SurfaceProvider, frontal: Boolean = camara.frontal) {
        this.dueno = dueno
        this.vista = vista
        camara.encender(dueno, vista, frontal)
        bucle?.cancel()
        bucle = ambito.launch { mirar() }
    }

    /**
     * Una muestra del sensor de gravedad (o del acelerómetro filtrado): el nivel se mueve aunque el análisis vaya lento
     * o esté parado, y al girar el móvil a horizontal la foto también se guardará en horizontal.
     */
    fun sensor(gx: Float, gy: Float, gz: Float, ahoraMs: Long = System.currentTimeMillis()) {
        val l = nivel.muestra(gx, gy, gz, ahoraMs) ?: return
        if (l.orientacion != camara.orientacion) camara.orientar(l.orientacion)
        _estado.update { it.copy(giro = l.giro, nivelado = l.nivelado, nivelValido = l.valido, mirando = l.mirando, orientacion = l.orientacion) }
    }

    /** El nivel empieza de cero (al volver a la app: nada de un ángulo de antes). */
    fun reiniciarNivel() {
        nivel.reiniciar()
        _estado.update { it.copy(nivelValido = false, nivelado = false, giro = 0f) }
    }

    /** A cada lectura del analizador: guía, encuadre y consejo (el encuadre, unas 4 veces por segundo). */
    private suspend fun mirar() {
        var ultimoEncuadre = 0L
        var clave: List<Any>? = null
        analizador.lectura.collect { l ->
            l ?: return@collect
            val e = _estado.value
            // la guía de postura, con el mundo derecho (en horizontal, la persona de pie y no tumbada)
            val lectura = alineador?.leer(l.fotograma.girado(Encaje.giroMundo(camara.orientacion, camara.frontal)))
            var propuesta = e.propuesta
            // se encuadra y se aconseja como lo ves, derecho: en horizontal, el aire sobre la cabeza es el de arriba
            // de verdad, y con la de delante, «a la derecha» es tu derecha en el visor (la propuesta vuelve al análisis)
            val marco = MarcoVisto(camara.orientacion, camara.frontal)
            val sujetos = marco.sujetos(l.fotograma.sujetos)
            var propuestaVista = propuesta?.let(marco::aMarco)
            if (l.fotograma.momento - ultimoEncuadre > 250) {
                ultimoEncuadre = l.fotograma.momento
                // con otra proporción, otro plano u otra postura, lo de antes ya no vale para comparar
                val ahora = listOf(e.proporcion, e.plano, marco.orientacion, marco.frontal)
                val anterior = propuestaVista.takeIf { clave == ahora }
                clave = ahora
                propuestaVista = withContext(Dispatchers.Default) {
                    marco.proponer(sujetos, e.proporcion, l.ancho, l.alto, e.plano, camara.capacidades.value.zoom.endInclusive.coerceAtMost(3f), anterior)
                }
                propuesta = marco.deMarco(propuestaVista)
            }
            val giro = if (horizonte.valido) horizonte.giro else 0f
            val consejo = if (lectura != null) null else propuestaVista?.let {
                Entrenador.consejos(sujetos, it, giro, l.luz, camara.capacidades.value.zoom.endInclusive > 1.2f).firstOrNull()
            }
            // (con update: lo que se haya cambiado mientras se calculaba el encuadre, como la proporción, no se pierde;
            // el nivel no se toca aquí: lo pone el sensor)
            _estado.update { it.copy(lectura = lectura, vivos = l.fotograma.cuerpos, propuesta = propuesta, consejo = consejo) }
            if (lectura?.disparar == true && !e.disparando) disparar()
            val vista = l.vista
            if (vista != null && _estado.value.busqueda != null) withContext(Dispatchers.Default) {
                turnoBuscador.withLock {
                    // «Buscar foto» mira el mundo derecho (en horizontal, girado como sujetas el móvil; sin espejo: con
                    // la de delante ya dice los consejos al revés) y lo que encuentra vuelve a las coordenadas del visor.
                    // Si giras el móvil, vuelve a mirar: lo de antes estaba en la otra postura.
                    val g = Encaje.giroMundo(camara.orientacion, camara.frontal)
                    if (g != giroBusqueda) { giroBusqueda = g; buscador.empezar(l.fotograma.momento, zoomActual) }
                    val tumbado = g % 180 != 0
                    buscador.girada = tumbado
                    buscador.proporcion = _estado.value.proporcion
                    buscador.zoomMaximo = camara.capacidades.value.zoom.endInclusive.coerceIn(1f, 5f)
                    val (ancho, alto) = if (tumbado) l.alto to l.ancho else l.ancho to l.alto
                    val cosas = (l.fotograma.sujetos + l.fotograma.objetos).map { it.copy(caja = Encaje.girar(it.caja, g)) }
                    val b = buscador.fotograma(vista.girada(g), cosas, zoomActual, l.fotograma.momento, ancho, alto, camara.frontal)
                    _estado.update { it.copy(busqueda = b?.conRecortes { r -> Encaje.deMundo(r, g) }) }
                }
            }
        }
    }

    // ------------------------------------------------------------------ buscar foto

    /** Empieza a mirar la escena para proponer encuadres (como un fotógrafo antes de disparar). */
    fun buscarFoto() {
        analizador.buscarEscena = true
        ambito.launch {
            turnoBuscador.withLock {
                giroBusqueda = Encaje.giroMundo(camara.orientacion, camara.frontal)
                buscador.empezar(System.currentTimeMillis(), zoomActual)
                _estado.update { it.copy(busqueda = buscador.actual) }
            }
        }
    }

    /** Elige uno de los encuadres propuestos (null = volver a verlos todos). */
    fun elegirFoto(i: Int?) {
        ambito.launch {
            turnoBuscador.withLock {
                buscador.elegir(i)
                _estado.update { it.copy(busqueda = buscador.actual) }
            }
        }
    }

    /** El zoom que acerca el encuadre [i] sin que se salga de la imagen (el resto lo dicen los consejos). */
    suspend fun zoomParaFoto(i: Int): Float = turnoBuscador.withLock { buscador.zoomPara(i, zoomActual) }

    fun cerrarBusqueda() {
        analizador.buscarEscena = false
        ambito.launch {
            turnoBuscador.withLock {
                buscador.cerrar()
                _estado.update { it.copy(busqueda = null) }
            }
        }
    }

    // ------------------------------------------------------------------ mandos

    fun proporcion(p: Proporcion) { _estado.value = _estado.value.copy(proporcion = p) }
    fun plano(p: Plano) { _estado.value = _estado.value.copy(plano = p) }
    fun pelicula(p: Pelicula) { _estado.value = _estado.value.copy(pelicula = p) }
    fun plan(p: PlanDisparo) { _estado.value = _estado.value.copy(plan = p) }

    fun usarGuia(g: Guia?) {
        // con una guía puesta, «Buscar foto» se cierra (son dos formas de encuadrar: una cada vez)
        if (g != null && _estado.value.busqueda != null) cerrarBusqueda()
        alineador = g?.let { Alineador(it) }
        analizador.buscarBordes = g != null && g.cuerpos.isEmpty()
        _estado.value = _estado.value.copy(guia = g, lectura = null)
        g?.let { base.usada(it) }
    }

    /**
     * Fotos compartidas o elegidas de la galería → guías nuevas (se guardan para la próxima vez). Se ponen de una en
     * una y se queda puesta la última que sale bien; si alguna falla, se dice por qué. [alAcabar] = cuántas salieron.
     */
    fun guiaDesde(uris: List<Uri>, alAcabar: (Int) -> Unit = {}) {
        if (uris.isEmpty()) return
        _estado.value = _estado.value.copy(preparandoGuias = _estado.value.preparandoGuias + uris.size)
        ambito.launch {
            var bien = 0
            var ultima: Guia? = null
            var fallo: String? = null
            for (uri in uris) {
                try {
                    ultima = withContext(Dispatchers.IO) { referencia.crearGuia(uri).also { base.guardar(it) } }
                    bien++
                } catch (e: com.nocheconfy.argeus.camara.ErrorGuia) {
                    fallo = e.message
                } catch (e: Exception) {
                    fallo = "No se pudo preparar esa foto de guía"
                } finally {
                    _estado.value = _estado.value.copy(preparandoGuias = (_estado.value.preparandoGuias - 1).coerceAtLeast(0))
                }
            }
            ultima?.let { usarGuia(it) }
            if (fallo != null) _estado.value = _estado.value.copy(
                error = if (uris.size > 1) "${uris.size - bien} de ${uris.size} no se pudieron usar: $fallo" else fallo,
            )
            alAcabar(bien)
        }
    }

    fun guiaDesde(uri: Uri) = guiaDesde(listOf(uri))

    fun silueta(g: Guia): File? = referencia.silueta(g)

    /** Al borrar una guía, sus archivos (la foto recortada y la silueta) también se van. */
    fun borrarArchivosGuia(g: Guia) = referencia.borrar(g)

    /** Cambiar a la cámara de delante o a la de atrás (con lo demás como estaba). */
    fun girar(frontal: Boolean) {
        val d = dueno ?: return
        val v = vista ?: return
        ambito.launch { runCatching { encender(d, v, frontal) } }
    }

    /** Otra calidad (RAW, Ultra HDR) u otro modo del fabricante (Noche, HDR…): la cámara se vuelve a encender así. */
    fun configurar(calidad: com.nocheconfy.argeus.camara.Calidad, modo: com.nocheconfy.argeus.camara.ModoFabricante) {
        val d = dueno ?: return
        val v = vista ?: return
        ambito.launch {
            runCatching {
                camara.encender(d, v, camara.frontal, calidad, modo)
                if (modo != com.nocheconfy.argeus.camara.ModoFabricante.NINGUNO && camara.modoUsado != modo) _estado.value = _estado.value.copy(error = "Tu móvil no deja usar el modo ${modo.nombre} a otras apps")
                else if (calidad != camara.calidadUsada) _estado.value = _estado.value.copy(error = "Con este modo, la foto se guarda en JPEG")
            }
        }
    }

    /** Lo que se suma al revelado de cada foto (el blanco de los mandos). */
    private var extra = Ajustes()

    /** Pulsar el obturador: según el plan (al momento, cuenta atrás, ráfaga o varias). */
    fun disparar(extra: Ajustes = Ajustes()) {
        this.extra = extra
        val e = _estado.value
        if (e.disparando) return
        _estado.value = e.copy(disparando = true)
        ambito.launch {
            val inicio = System.currentTimeMillis()
            try {
                for (momento in e.plan.momentos()) {
                    while (System.currentTimeMillis() - inicio < momento) {
                        _estado.value = _estado.value.copy(cuenta = e.plan.marcador(System.currentTimeMillis() - inicio).cuenta)
                        delay(50)
                    }
                    _estado.value = _estado.value.copy(cuenta = null)
                    unaFoto()
                }
            } catch (ex: Exception) {
                _estado.value = _estado.value.copy(error = "No se pudo hacer la foto")
            } finally {
                _estado.value = _estado.value.copy(disparando = false, cuenta = null)
            }
        }
    }

    private suspend fun unaFoto() {
        val e = _estado.value
        val id = UUID.randomUUID().toString()
        val carpeta = File(contexto.filesDir, "fotos").apply { mkdirs() }
        val archivo = File(carpeta, "$id.jpg")
        // cómo estaba todo justo al disparar: cómo sujetabas el móvil y lo torcido que estaba (del sensor, no del encuadre)
        val montaje = camara.montaje()
        // (en la foto de delante sin espejo, el giro sale al revés que en lo que ves)
        val inclinacion = horizonte.giro.takeIf { horizonte.valido }?.let { if (montaje.frontal && !montaje.espejoFoto) -it else it }
        val datos = camara.disparar(archivo).copy(inclinacion = inclinacion)
        val ahora = System.currentTimeMillis()
        // con un encuadre de «Buscar foto» elegido al que aún no has llegado, la foto se guarda ya recortada a él
        val deBusqueda = turnoBuscador.withLock { buscador.recorteFoto()?.let { Encaje.deMundo(it, giroBusqueda) } }
        val revelado = Revelado(
            pelicula = e.pelicula.id, ajustes = extra,
            // lo que se guarda es lo que se veía claro en el visor: la proporción o el plano que has elegido. El encuadre
            // automático no recorta nunca, y nada se endereza a escondidas (el editor lo ofrece). El original no se toca.
            recorte = Encaje.recorteAlDisparar(deBusqueda, Encaje.zona(e.proporcion, e.plano, e.propuesta, e.pelicula.esCamara), montaje),
            giro = 0f,
            // las cámaras de antes traen su marco (la fecha naranja, la instantánea), lo que les hayas tocado y,
            // encima, el efecto de la fila «Efecto»
            marco = efecto.marco(e.pelicula, opcionesDe(e.pelicula), datos.momento ?: java.time.LocalDateTime.now()),
            efectos = efecto.efectos(e.pelicula, opcionesDe(e.pelicula), com.nocheconfy.argeus.logica.EfectoCamara.semillaDe(ahora)),
        )
        // las medidas de la foto ya derecha (en horizontal, más ancha que alta): el editor recorta sobre ellas
        val (ancho, alto) = withContext(Dispatchers.IO) { medidas(archivo) }
        val toma = Toma(id, archivo.absolutePath, ahora, revelado = revelado, datos = datos, ancho = ancho, alto = alto)
        withContext(Dispatchers.IO) { base.guardar(toma, e.sesion) }
        _estado.value = _estado.value.copy(ultima = toma, fotosSesion = _estado.value.fotosSesion + 1)
    }

    /** Ancho y alto de la foto como se ve (con el giro del EXIF puesto); 0 × 0 si no se pueden leer. */
    private fun medidas(f: File): Pair<Int, Int> = runCatching {
        val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(f.absolutePath, o)
        val giro = androidx.exifinterface.media.ExifInterface(f).rotationDegrees
        if (giro % 180 == 0) o.outWidth to o.outHeight else o.outHeight to o.outWidth
    }.getOrDefault(0 to 0)

    private fun opcionesDe(p: Pelicula) = opciones[p.id] ?: com.nocheconfy.argeus.logica.OpcionesCamara()

    /** Revela una toma y la guarda en la galería. */
    suspend fun exportar(t: Toma): Uri = withContext(Dispatchers.Default) {
        Revelar.exportar(contexto, File(t.archivo), t.revelado, t.datos).also { base.marcarExportada(t.id, it.toString()) }
    }

    fun uriExportada(id: String): String? = base.exportada(id)

    /** Las tomas de esta sesión, para repasarlas deslizando. */
    fun tomasDeLaSesion(): List<Toma> = base.tomas(sesion = _estado.value.sesion)

    fun limpiarError() { _estado.value = _estado.value.copy(error = null) }

    fun cerrar() {
        bucle?.cancel()
        camara.cerrar()
        base.close()
    }

    /** Medida de luz actual (para el exposímetro del diseño que elijas). */
    val luz: Exposicion.Medida? get() = analizador.lectura.value?.luz
}
