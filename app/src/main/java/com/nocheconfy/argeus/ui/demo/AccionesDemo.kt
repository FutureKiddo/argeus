package com.nocheconfy.argeus.ui.demo

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.nocheconfy.argeus.camara.Camara
import com.nocheconfy.argeus.logica.Alineador
import com.nocheconfy.argeus.logica.Articulacion
import com.nocheconfy.argeus.logica.Buscador
import com.nocheconfy.argeus.logica.Busqueda
import com.nocheconfy.argeus.logica.Consejo
import com.nocheconfy.argeus.logica.DatosToma
import com.nocheconfy.argeus.logica.Esqueleto
import com.nocheconfy.argeus.logica.Exposicion
import com.nocheconfy.argeus.logica.Guia
import com.nocheconfy.argeus.logica.Papelera
import com.nocheconfy.argeus.logica.Pelicula
import com.nocheconfy.argeus.logica.PlanDisparo
import com.nocheconfy.argeus.logica.Plano
import com.nocheconfy.argeus.logica.Proporcion
import com.nocheconfy.argeus.logica.Propuesta
import com.nocheconfy.argeus.logica.Recorte
import com.nocheconfy.argeus.logica.Revelado
import com.nocheconfy.argeus.logica.Sujeto
import com.nocheconfy.argeus.logica.Toma
import com.nocheconfy.argeus.logica.Vista
import com.nocheconfy.argeus.revelado.Revelar
import com.nocheconfy.argeus.ui.Acciones
import com.nocheconfy.argeus.ui.Enfoque
import com.nocheconfy.argeus.ui.Estudio
import com.nocheconfy.argeus.ui.Flash
import com.nocheconfy.argeus.ui.Mandos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * La cámara de mentira: la escena «Ventana de noche» en el visor, un carrete con fotos de días distintos y una guía
 * que se va encajando sola. Todo en memoria. Las esperas (cuenta atrás, ráfaga, la guía) van con delay() en el
 * ámbito que le pasen, así que en las pruebas las mueve el reloj de Compose.
 */
class AccionesDemo(
    private val ambito: CoroutineScope,
    tomasIniciales: List<Toma> = carrete(),
    private val hoy: LocalDate = DIA,
    private val hora: LocalTime = HORA,
    /** Si la guía se va encajando sola (en las pruebas se pone a mano con [leer]). */
    private val guionGuia: Boolean = true,
    estadoInicial: Estudio.Estado = estadoTipico(tomasIniciales),
    /** Dónde se revelan las miniaturas: en el móvil, fuera del hilo principal; en las pruebas, en el mismo (así se esperan solas). */
    private val trabajo: kotlin.coroutines.CoroutineContext = kotlinx.coroutines.Dispatchers.Default,
    /** La cámara de prueba (fotos de una carpeta en vez de la escena pintada), para probar en emuladores sin cámara. */
    val prueba: CamaraPrueba? = null,
    /**
     * Quien encuentra las caras y las cosas de una foto de prueba (en el móvil, los mismos detectores que la cámara),
     * en 0..1 de la foto.
     */
    private val buscarCaras: (suspend (com.nocheconfy.argeus.logica.Imagen) -> List<Sujeto>)? = null,
) : Acciones {

    companion object {
        val DIA: LocalDate = LocalDate.of(2026, 12, 23)
        val HORA: LocalTime = LocalTime.of(19, 40)
        val ZONA: ZoneId = ZoneId.of("Europe/Madrid")
        val ESCENA_VISOR = Escenas.Escena.VENTANA

        fun ms(d: LocalDate, h: Int, m: Int, s: Int = 0) = LocalDateTime.of(d, LocalTime.of(h, m, s)).atZone(ZONA).toInstant().toEpochMilli()

        private val datos = DatosToma(focalEquivalente = 26, apertura = 1.8f, tiempo = 1.0 / 250, iso = 100, camara = "Demo")

        /** Hoy, 14 fotos (5 por repasar); ayer, 6; el sábado, 8; y 3 en la papelera. */
        fun carrete(hoy: LocalDate = DIA): List<Toma> {
            val escenas = Escenas.Escena.entries
            val pelis = listOf("atica200", "egeo400", "natural", "nyx1600", "atica200", "natural")
            val lista = mutableListOf<Toma>()
            var n = 0
            fun una(dia: LocalDate, h: Int, m: Int, estado: Toma.Estado, escena: Escenas.Escena, favorita: Boolean = false, descartada: Long? = null) {
                n++
                val peli = pelis[n % pelis.size].takeIf { Pelicula.porId(it).id == it } ?: "natural"
                lista += Toma(
                    id = "demo-$n", archivo = Escenas.archivo(escena, n), momento = ms(dia, h, m),
                    estado = estado, descartadaEn = descartada, favorita = favorita,
                    revelado = Revelado(pelicula = peli), datos = datos.copy(momento = LocalDateTime.of(dia, LocalTime.of(h, m)), pelicula = Pelicula.porId(peli).nombre),
                    ancho = 3000, alto = 4000,
                )
            }
            // hoy: la sesión de la ventana y la del café
            listOf(Escenas.Escena.CAFE, Escenas.Escena.CAFE, Escenas.Escena.RETRATO, Escenas.Escena.RETRATO, Escenas.Escena.RETRATO, Escenas.Escena.CIUDAD, Escenas.Escena.CIUDAD, Escenas.Escena.ATARDECER, Escenas.Escena.ATARDECER).forEachIndexed { i, e ->
                una(hoy, 11 + i / 2, (i * 7) % 60, Toma.Estado.GUARDADA, e, favorita = i == 4)
            }
            repeat(5) { una(hoy, 19, 30 + it, Toma.Estado.NUEVA, if (it % 2 == 0) Escenas.Escena.VENTANA else Escenas.Escena.RETRATO) }
            // ayer y el sábado
            repeat(6) { una(hoy.minusDays(1), 17, 10 + it * 3, Toma.Estado.GUARDADA, escenas[(it + 1) % escenas.size], favorita = it == 2) }
            repeat(8) { una(hoy.minusDays(4), 12, it * 5, Toma.Estado.GUARDADA, if (it < 4) Escenas.Escena.NIEVE else Escenas.Escena.BOSQUE) }
            // la papelera: hace 2, 12 y 27 días
            listOf(2L, 12L, 27L).forEachIndexed { i, d ->
                una(hoy.minusDays(d), 10, i, Toma.Estado.DESCARTADA, escenas[(i + 3) % escenas.size], descartada = ms(hoy.minusDays(d), 10, 30))
            }
            return lista.sortedByDescending { it.momento }
        }

        fun estadoTipico(tomas: List<Toma>) = Estudio.Estado(
            proporcion = Proporcion.P4_5,
            pelicula = Pelicula.porId("atica200"),
            propuesta = Propuesta(Recorte(0.08f, 0.12f, 0.84f, 0.74f), zoom = 1f, puntuacion = 0.8f, plano = Plano.MEDIO),
            consejo = Consejo("Da un paso a tu izquierda", Consejo.Tipo.MUEVE, 6),
            giro = 0.4f,
            nivelado = true,
            nivelValido = true,
            ultima = tomas.firstOrNull { it.estado != Toma.Estado.DESCARTADA },
            sesion = "demo-hoy",
            fotosSesion = 14,
        )

        /** Una lectura de la guía «a mano» (para las pruebas). */
        fun lectura(parecido: Float, consejo: String? = "Sube la mano derecha un poco más"): Alineador.Lectura {
            val estado = when {
                parecido >= 0.78f -> Alineador.Estado.ALINEADO
                parecido >= 0.45f -> Alineador.Estado.CERCA
                parecido >= 0f -> Alineador.Estado.LEJOS
                else -> Alineador.Estado.SIN_NADIE
            }
            return Alineador.Lectura(estado, parecido, ((parecido - 0.4f) / 0.38f).coerceIn(0f, 1f), if (estado == Alineador.Estado.ALINEADO) "¡Así!" else consejo, false)
        }
    }

    override val estado = MutableStateFlow(estadoInicial)
    override val capacidades = MutableStateFlow(
        Camara.Capacidades(
            zoom = if (prueba != null) 1f..3f else 1f..5f, compensacion = -6..6, pasoCompensacion = 1f / 3, iso = android.util.Range(50, 3200), tiempoNs = android.util.Range(250_000L, 1_000_000_000L),
            flash = true, focalEquivalente = 26, apertura = 1.8f, manual = true, enfoqueManual = true, dioptriasMax = 10f,
            calidades = com.nocheconfy.argeus.camara.Calidad.entries.toSet(), modos = com.nocheconfy.argeus.camara.ModoFabricante.entries.toSet(), megapixeles = 12.5f,
        ),
    )
    override val medida = MutableStateFlow<Exposicion.Medida?>(Exposicion.medir(Escenas.pintar(ESCENA_VISOR, 90, 120).lumas()))
    override val frontal = MutableStateFlow(false)
    override val flash = MutableStateFlow(Flash.NO)
    override val mandos = MutableStateFlow(Mandos())
    override val enfoque = MutableStateFlow<Enfoque?>(null)
    override val zoom = MutableStateFlow(1f)
    override val opciones = MutableStateFlow<Map<String, com.nocheconfy.argeus.logica.OpcionesCamara>>(emptyMap())
    override val vitrina = MutableStateFlow(com.nocheconfy.argeus.logica.Vitrina())
    override val efecto = MutableStateFlow(com.nocheconfy.argeus.logica.EfectoCamara.NINGUNO)
    override fun ponerVitrina(v: com.nocheconfy.argeus.logica.Vitrina) { vitrina.value = v }
    override fun ponerEfecto(e: com.nocheconfy.argeus.logica.EfectoCamara) { efecto.value = e }
    override val tomas = MutableStateFlow(tomasIniciales)
    override val guias = MutableStateFlow(
        listOf(
            Guia(id = "guia-propia-1", foto = Escenas.archivo(Escenas.Escena.RETRATO, 77), modo = Guia.Modo.PERSONA, cuerpos = Poses.porId("pelo")!!.cuerpos),
            Guia(id = "guia-propia-2", foto = Escenas.archivo(Escenas.Escena.ATARDECER, 31), modo = Guia.Modo.COMPLETA),
            Guia(id = "guia-propia-3", foto = Escenas.archivo(Escenas.Escena.CIUDAD, 12), modo = Guia.Modo.PERSONA, cuerpos = Poses.porId("pared")!!.cuerpos),
        ),
    )
    val exportadas = mutableListOf<String>()
    /** Las que se han pasado a Elysium con «Mandar al PC» (en la demo no sale nada del móvil). */
    val alPc = mutableListOf<String>()
    val collages = mutableListOf<com.nocheconfy.argeus.logica.Collage>()
    private var enfoques = 0
    private var guion: Job? = null
    private var disparo: Job? = null
    private var nuevas = 0

    override fun ahora() = LocalDateTime.of(hoy, hora).atZone(ZONA).toInstant().toEpochMilli()
    override val zona: ZoneId get() = ZONA

    private fun cambiar(f: (Estudio.Estado) -> Estudio.Estado) { estado.value = f(estado.value) }

    override fun proporcion(p: Proporcion) = cambiar { it.copy(proporcion = p, propuesta = it.propuesta?.copy(recorte = p.maximo(3, 4).let { r -> Recorte(r.x + r.ancho * 0.04f, r.y + r.alto * 0.04f, r.ancho * 0.92f, r.alto * 0.92f) })) }
    override fun plano(p: Plano) = cambiar { it.copy(plano = p) }
    override fun pelicula(p: Pelicula) = cambiar { it.copy(pelicula = p) }
    override fun plan(p: PlanDisparo) = cambiar { it.copy(plan = p) }

    override fun usarGuia(g: Guia?) {
        guion?.cancel()
        if (g != null) cerrarBusqueda()
        cambiar { it.copy(guia = g, lectura = null, vivos = emptyList()) }
        if (g == null || !guionGuia) return
        // la persona de mentira se va colocando: de lejos a «encaja» en unos segundos
        guion = ambito.launch {
            val pasos = listOf(0.32f, 0.48f, 0.61f, 0.72f, 0.79f, 0.86f, 0.86f, 0.86f, 0.93f, 0.95f)
            for ((i, p) in pasos.withIndex()) {
                leer(p, if (p < 0.6f) "Muévete a tu izquierda" else "Sube la mano derecha un poco más")
                delay(if (i < 5) 450 else 700)
            }
            if (estado.value.guia?.disparoSolo == true) disparar()
        }
    }

    /** Pone la guía en un punto concreto (parecido 0..1) con su persona «viva» desplazada en proporción. */
    fun leer(parecido: Float, consejo: String? = "Sube la mano derecha un poco más") {
        val g = estado.value.guia ?: return
        val falta = (1f - parecido).coerceIn(0f, 1f)
        val vivos = g.cuerpos.map { c ->
            Esqueleto(c.puntos.mapValues { (a, p) ->
                val mano = if (a == Articulacion.MUNECA_DER || a == Articulacion.CODO_DER) 0.12f * falta else 0f
                p.copy(x = p.x + 0.18f * falta, y = p.y + mano)
            })
        }
        cambiar { it.copy(lectura = lectura(parecido, consejo), vivos = vivos) }
    }

    override fun disparar() {
        val e = estado.value
        if (e.disparando) return
        cambiar { it.copy(disparando = true) }
        disparo = ambito.launch {
            var t = 0L
            try {
                for (momento in e.plan.momentos()) {
                    while (t < momento) {
                        cambiar { it.copy(cuenta = e.plan.marcador(t).cuenta) }
                        delay(50); t += 50
                    }
                    cambiar { it.copy(cuenta = null) }
                    unaFoto()
                }
            } finally {
                cambiar { it.copy(disparando = false, cuenta = null) }
            }
        }
    }

    private fun unaFoto() {
        val e = estado.value
        nuevas++
        val id = "nueva-$nuevas"
        val momento = ahora() + nuevas * 1000L
        val op = opciones.value[e.pelicula.id] ?: com.nocheconfy.argeus.logica.OpcionesCamara()
        val ef = efecto.value
        // lo mismo que la cámara de verdad: se guarda la zona clara del visor (nunca el encuadre automático)
        val montaje = com.nocheconfy.argeus.logica.Encaje.Montaje(e.orientacion, frontal.value, frontal.value)
        val recorte = com.nocheconfy.argeus.logica.Encaje.recorteAlDisparar(
            buscador.recorteFoto(), com.nocheconfy.argeus.logica.Encaje.zona(e.proporcion, e.plano, e.propuesta, e.pelicula.esCamara), montaje,
        )
        val r = Revelado(
            pelicula = e.pelicula.id, ajustes = mandos.value.ajustesBlanco, recorte = recorte,
            marco = ef.marco(e.pelicula, op, LocalDateTime.of(hoy, hora)), efectos = ef.efectos(e.pelicula, op, com.nocheconfy.argeus.logica.EfectoCamara.semillaDe(momento)),
        )
        val t = Toma(id, Escenas.archivo(ESCENA_VISOR, 500 + nuevas), momento, revelado = r, datos = DatosToma(focalEquivalente = 26, apertura = 1.8f, tiempo = 1.0 / 120, iso = 200, momento = LocalDateTime.of(hoy, hora), camara = "Demo", inclinacion = e.giro.takeIf { e.nivelValido }), ancho = if (com.nocheconfy.argeus.logica.Encaje.enHorizontal(e.orientacion)) 4000 else 3000, alto = if (com.nocheconfy.argeus.logica.Encaje.enHorizontal(e.orientacion)) 3000 else 4000)
        tomas.value = listOf(t) + tomas.value
        cambiar { it.copy(ultima = t, fotosSesion = it.fotosSesion + 1) }
    }

    /** El nivel de la demo: quieto y casi recto, hasta que le llegan muestras de un sensor (el del emulador o las pruebas). */
    private val nivel = com.nocheconfy.argeus.logica.NivelEnVivo()
    private var conSensor = false

    override fun sensor(gx: Float, gy: Float, gz: Float, ahoraMs: Long) {
        conSensor = true
        val l = nivel.muestra(gx, gy, gz, ahoraMs) ?: return
        cambiar { it.copy(giro = l.giro, nivelado = l.nivelado, nivelValido = l.valido, mirando = l.mirando, orientacion = l.orientacion) }
    }

    override fun calibrarNivel(): Float? {
        if (conSensor) return nivel.horizonte.calibrar()?.also { cambiar { e -> e.copy(giro = 0f, nivelado = true) } }
        val e = estado.value
        if (!e.nivelValido || kotlin.math.abs(e.giro) > 5f) return null
        cambiar { it.copy(giro = 0f, nivelado = true) }
        return e.giro
    }

    override fun ponerCalibracionNivel(grados: Float) { nivel.horizonte.calibracion = grados }

    override fun reiniciarNivel() {
        // sin sensor (las capturas de la demo), el nivel quieto de siempre
        if (!conSensor) return
        nivel.reiniciar()
        cambiar { it.copy(nivelValido = false, nivelado = false, giro = 0f) }
    }

    override fun ponerZoom(z: Float) {
        zoom.value = z.coerceIn(capacidades.value.zoom)
        val p = prueba ?: return
        mirada.value = mirada.value?.let { p.conZoom(it, zoom.value) }
    }
    override fun ponerFlash(f: Flash) { flash.value = f }
    override fun enfocar(x: Float, y: Float) {
        // en la escena la cara está en el centro, un poco por encima
        val cara = x in 0.38f..0.62f && y in 0.34f..0.58f
        enfoque.value = Enfoque(x, y, cara, ++enfoques)
    }

    override fun fijar(x: Float, y: Float) { enfoque.value = Enfoque(x, y, cara = false, vez = ++enfoques, fijado = true) }

    override fun girar() {
        // con la cámara de prueba, girar = pasar a la siguiente foto de la carpeta
        val p = prueba ?: run { frontal.value = !frontal.value; return }
        cerrarBusqueda()
        val siguiente = ((mirada.value?.foto ?: -1) + 1) % p.cuantas.coerceAtLeast(1)
        mirada.value = p.inicio(siguiente)
        zoom.value = 1f
    }
    override fun ponerMandos(m: Mandos) { mandos.value = m }
    override fun ponerOpciones(id: String, o: com.nocheconfy.argeus.logica.OpcionesCamara) {
        opciones.value = if (o.tocadas) opciones.value + (id to o) else opciones.value - id
    }

    override fun borrarGuia(id: String) {
        guias.value = guias.value.filterNot { it.id == id }
        if (estado.value.guia?.id == id) usarGuia(null)
    }

    // ---- «Buscar foto», de verdad, sobre la escena de la ventana (quieta; la persona, como la verían los detectores)

    private val buscador = Buscador()
    private var busco: Job? = null
    private var reloj = 0L
    private val sujetosVisor = listOf(
        Sujeto(Sujeto.Tipo.CARA, Recorte(0.425f, 0.414f, 0.15f, 0.113f)),
        Sujeto(Sujeto.Tipo.PERSONA, Recorte(0.305f, 0.414f, 0.39f, 0.586f)),
    )
    private val vistaVisor by lazy { Vista.deImagen(Escenas.pintar(ESCENA_VISOR, 600, 800, 7), 160) }

    /** Hacia dónde mira la cámara de prueba (null sin ella). */
    val mirada = MutableStateFlow(prueba?.inicio(0))
    private val carasDe = HashMap<Int, List<Sujeto>>()
    private val pulso = kotlin.random.Random(11)

    private fun mirarUnaVez(): Busqueda? {
        reloj += 120
        val p = prueba
        val m = mirada.value
        if (p != null && m != null) {
            val v = p.vista(m) ?: return buscador.actual
            // lo que vieron los detectores en la foto entera, pasado a lo que se ve ahora (las cosas, como en la cámara:
            // sin las que son una persona y sin las que llenan la vista)
            val vistos = carasDe[m.foto].orEmpty().flatMap { s -> p.enMirada(m, listOf(s.caja)).map { s.copy(caja = it) } }
            val (cosas, personas) = vistos.partition { it.tipo == Sujeto.Tipo.OBJETO }
            val sujetos = personas + com.nocheconfy.argeus.logica.Objetos.limpiar(cosas, personas)
            return synchronized(buscador) { buscador.fotograma(v, sujetos, p.zoomDe(m), reloj, 3000, 4000) }
        }
        return synchronized(buscador) { buscador.fotograma(vistaVisor, sujetosVisor, zoom.value, reloj, 3000, 4000) }
    }

    /** Lo último del buscador. El bucle de mirar y tus toques van por hilos distintos: sin el candado, un fotograma a
     *  medias pisaba el encuadre que acababas de elegir (en BlueStacks se perdían 2 de cada 14 toques). */
    private fun ultimo(): Busqueda? = synchronized(buscador) { buscador.actual }

    /** Con la cámara de prueba: la mano de mentira sigue el consejo (un pasito por fotograma) hasta que encaja. */
    private fun moverLaMano(b: Busqueda?) {
        val p = prueba ?: return
        val m = mirada.value ?: return
        val e = b?.estado ?: return
        if (b.fase != Busqueda.Fase.SIGUE || e.encaja) return
        val n = p.paso(m, e.consejo, pulso)
        mirada.value = n
        zoom.value = p.zoomDe(n).coerceIn(capacidades.value.zoom)
    }

    private suspend fun prepararCaras() {
        val p = prueba ?: return
        val i = mirada.value?.foto ?: return
        if (i in carasDe) return
        val img = kotlinx.coroutines.withContext(trabajo) { p.foto(i) } ?: return
        carasDe[i] = runCatching { buscarCaras?.invoke(img) }.getOrNull().orEmpty()
    }

    override fun buscarFoto() {
        busco?.cancel()
        val inicio = synchronized(buscador) {
            buscador.proporcion = estado.value.proporcion
            buscador.zoomMaximo = capacidades.value.zoom.endInclusive
            buscador.empezar(reloj, zoom.value)
            buscador.actual
        }
        cambiar { it.copy(busqueda = inicio) }
        busco = ambito.launch {
            prepararCaras()
            // con la cámara de prueba se sigue mirando (y la mano se mueve) hasta cerrar; si no, hasta tener encuadres
            while (if (prueba != null) ultimo() != null else ultimo()?.fase == Busqueda.Fase.MIRANDO) {
                delay(120)
                kotlinx.coroutines.withContext(trabajo) { mirarUnaVez() }
                // lo de ahora, no lo que salió del fotograma: si has elegido mientras tanto, manda tu elección
                val b = ultimo()
                cambiar { it.copy(busqueda = b) }
                moverLaMano(b)
            }
        }
    }

    /** «Buscar foto» ya terminado (para las pruebas y las capturas): con [elegido], ese encuadre puesto. */
    fun buscarAlInstante(elegido: Int? = null) {
        busco?.cancel()
        buscador.proporcion = estado.value.proporcion
        buscador.zoomMaximo = capacidades.value.zoom.endInclusive
        buscador.empezar(reloj, zoom.value)
        while (buscador.actual?.fase == Busqueda.Fase.MIRANDO) mirarUnaVez()
        if (elegido != null) { buscador.elegir(elegido); mirarUnaVez() }
        cambiar { it.copy(busqueda = buscador.actual) }
    }

    override fun elegirFoto(i: Int?) {
        val b = synchronized(buscador) { buscador.elegir(i); buscador.actual }
        cambiar { it.copy(busqueda = b) }
        // la cámara de prueba ya está mirando sin parar: el bucle de buscar sigue con el elegido
        if (prueba != null && busco?.isActive == true) return
        busco?.cancel()
        busco = ambito.launch { val b = kotlinx.coroutines.withContext(trabajo) { mirarUnaVez() }; cambiar { it.copy(busqueda = b) } }
    }

    override fun cerrarBusqueda() {
        busco?.cancel()
        synchronized(buscador) { buscador.cerrar() }
        if (estado.value.busqueda != null) cambiar { it.copy(busqueda = null) }
    }

    /** La foto de la guía de ejemplo (la escena pintada); la silueta, la misma escena (no hay persona de verdad). */
    override suspend fun imagenGuia(g: Guia, silueta: Boolean, lado: Int): ImageBitmap? = kotlinx.coroutines.withContext(trabajo) {
        val foto = g.foto ?: return@withContext null
        val img = Escenas.deArchivo(foto, (lado * 3 / 4).coerceAtLeast(30), lado.coerceAtLeast(40)) ?: return@withContext null
        Revelar.aBitmap(img).asImageBitmap()
    }

    /** Como si se eligiera una foto de la galería para usarla de guía. */
    fun guiaDeUnaFoto() {
        val g = Guia(id = "guia-propia-${guias.value.size + 1}", foto = Escenas.archivo(Escenas.Escena.PLAYA, 88), modo = Guia.Modo.PERSONA, cuerpos = Poses.porId("caminando")!!.cuerpos)
        guias.value = listOf(g) + guias.value
        usarGuia(g)
    }

    private fun cambiarToma(id: String, f: (Toma) -> Toma) { tomas.value = tomas.value.map { if (it.id == id) f(it) else it } }

    override fun decidir(id: String, estado: Toma.Estado) = cambiarToma(id) {
        when (estado) {
            Toma.Estado.DESCARTADA -> it.copy(estado = estado, descartadaEn = ahora())
            Toma.Estado.GUARDADA -> if (it.estado == Toma.Estado.DESCARTADA) Papelera.recuperar(it) else it.copy(estado = estado)
            Toma.Estado.NUEVA -> it.copy(estado = estado, descartadaEn = null)
        }
    }

    override fun favorita(id: String, si: Boolean) = cambiarToma(id) { it.copy(favorita = si) }
    override fun revelado(id: String, r: Revelado) = cambiarToma(id) { it.copy(revelado = r) }

    override fun vaciarPapelera(): Int {
        val fuera = tomas.value.count { it.estado == Toma.Estado.DESCARTADA }
        tomas.value = tomas.value.filterNot { it.estado == Toma.Estado.DESCARTADA }
        return fuera
    }

    override suspend fun miniatura(t: Toma, r: Revelado, lado: Int): ImageBitmap? = kotlinx.coroutines.withContext(trabajo) {
        val ancho = (lado * 3) / 4
        val img = Escenas.deArchivo(t.archivo, ancho.coerceAtLeast(30), lado.coerceAtLeast(40)) ?: return@withContext null
        val geo = Revelar.geometria(Revelar.aBitmap(img), r)
        Revelar.aBitmap(r.revelar(Revelar.aImagen(geo))).asImageBitmap()
    }

    override fun limpiarError() = cambiar { it.copy(error = null) }

    override suspend fun mandarAlPc(id: String): String? {
        delay(300)
        alPc += id
        return null
    }

    override suspend fun exportar(id: String): String? {
        delay(900)
        exportadas += id
        return null
    }

    override suspend fun guardarCollage(c: com.nocheconfy.argeus.logica.Collage): String? {
        delay(900)
        collages += c
        return null
    }
}
