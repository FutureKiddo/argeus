package com.nocheconfy.argeus.logica

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Un encuadre que ha encontrado «Buscar foto», ya pegado a la escena (0..1 de lo que ves). */
data class Hallazgo(val recorte: Recorte, val nota: Int, val regla: Regla, val zoom: Float) {
    val motivo get() = regla.motivo
}

/** Lo que enseña «Buscar foto» en cada momento. */
data class Busqueda(
    val fase: Fase,
    val hallazgos: List<Hallazgo> = emptyList(),
    /** El que has elegido (índice en [hallazgos]). */
    val elegido: Int? = null,
    /** Cómo vas hacia el elegido: si encaja, cuánto se parece y qué hacer. */
    val estado: Objetivo.Estado? = null,
    val tipo: TipoEscena? = null,
    /** La nota de lo que ves tal cual (0..100). */
    val notaAhora: Int? = null,
    /** Lo que lleva mirando (0..1), para la barra mientras busca. */
    val progreso: Float = 0f,
    /** Algo que decir mientras busca («Quieto un momento»). */
    val aviso: String? = null,
) {
    enum class Fase {
        /** Leyendo la escena (un momento, con el móvil quieto). */
        MIRANDO,
        /** Enseña los encuadres: toca uno. */
        ELIGE,
        /** Con uno elegido: cómo llegar a él. */
        SIGUE,
        /** Lo que había se ha salido de la imagen (se puede volver a buscar). */
        PERDIDO,
    }

    val objetivo: Hallazgo? get() = elegido?.let { hallazgos.getOrNull(it) }
    val encaja get() = fase == Fase.SIGUE && estado?.encaja == true

    /** Los mismos encuadres pasados a otras coordenadas (del mundo derecho a las del visor, por ejemplo). */
    fun conRecortes(f: (Recorte) -> Recorte) = copy(hallazgos = hallazgos.map { it.copy(recorte = f(it.recorte)) })
}

/**
 * «Buscar foto», como mira un fotógrafo antes de disparar: durante un momento lee la escena entera (qué se lleva la
 * mirada, el horizonte, las líneas, la simetría, las personas) y propone hasta tres encuadres con su nota y su porqué.
 * Esos encuadres se quedan pegados a la escena al mover el móvil o hacer zoom; al elegir uno, dice cómo llegar y avisa
 * cuando encaja. Todo con la imagen pequeña del análisis ([Vista]), en unos milisegundos por fotograma.
 */
class Buscador(var proporcion: Proporcion = Proporcion.P3_4, var zoomMaximo: Float = 3f) {
    /** Con el móvil en horizontal (la imagen que llega ya va tumbada, derecha): la proporción va girada. */
    var girada = false

    private fun lleno() = if (girada) Encaje.maximoGirado(proporcion, anchoImagen, altoImagen) else proporcion.maximo(anchoImagen, altoImagen)

    var actual: Busqueda? = null
        private set

    private var quietoDesde = 0L
    private val seguimiento = Seguimiento()
    private var zoomAntes = 1f
    private var objetivos: List<Objetivo> = emptyList()
    private var ultimaNota = 0L
    private var anchoImagen = 3
    private var altoImagen = 4

    /** Empieza a mirar (lo que hubiera antes se olvida). */
    fun empezar(momento: Long, zoom: Float = zoomAntes) {
        quietoDesde = momento
        seguimiento.olvidar()
        zoomAntes = zoom
        objetivos = emptyList()
        actual = Busqueda(Busqueda.Fase.MIRANDO)
    }

    fun cerrar() {
        actual = null
        objetivos = emptyList()
        seguimiento.olvidar()
    }

    /** Elige uno de los encuadres (o ninguno, para volver a verlos todos). */
    fun elegir(i: Int?) {
        val a = actual ?: return
        if (a.fase == Busqueda.Fase.MIRANDO) return
        if (i != null && i !in objetivos.indices) return
        actual = a.copy(fase = if (i == null) Busqueda.Fase.ELIGE else Busqueda.Fase.SIGUE, elegido = i, estado = null)
    }

    /**
     * Un fotograma nuevo del análisis. [zoom] = el zoom de la cámara ahora (para que los encuadres crezcan con él);
     * [anchoImagen] × [altoImagen], el tamaño de la imagen de verdad (para la proporción). [espejo] = cámara de delante
     * (izquierda y derecha se dicen al revés).
     */
    fun fotograma(
        v: Vista,
        sujetos: List<Sujeto>,
        zoom: Float,
        momento: Long,
        anchoImagen: Int,
        altoImagen: Int,
        espejo: Boolean = false,
    ): Busqueda? {
        val a = actual ?: return null
        this.anchoImagen = anchoImagen; this.altoImagen = altoImagen
        // cuánto se ha movido la imagen desde el fotograma anterior (con un cambio de zoom no se mide: no es un desplazamiento)
        // (sin ir perdiendo: lo lento se suma y el temblor de la mano no hace derivar el encuadre elegido)
        val zoomCambia = abs(zoom - zoomAntes) > 0.01f
        if (zoomCambia) seguimiento.olvidar()
        val (dx, dy) = seguimiento.paso(v.y, v.ancho, v.alto)
        val zoomPrevio = zoomAntes
        zoomAntes = zoom
        val hayZoom = zoom < zoomMaximo - 0.05f

        when (a.fase) {
            Busqueda.Fase.MIRANDO -> {
                val movido = hypot(dx, dy) > 0.035f || zoomCambia
                if (movido) quietoDesde = momento
                val progreso = ((momento - quietoDesde).toFloat() / DURACION).coerceIn(0f, 1f)
                if (progreso < 1f) {
                    actual = a.copy(progreso = progreso, aviso = if (movido) "Quieto un momento" else null)
                    return actual
                }
                val l = Ojo.leer(v, sujetos)
                // sin zoom de cámara, se recorta la foto (hasta ×1,6 aguanta bien la calidad)
                val margen = (zoomMaximo / zoom).coerceIn(1.6f, 3f)
                val c = Compositor.candidatos(l, proporcion, anchoImagen, altoImagen, zoomMaximo = margen, girada = girada)
                objetivos = c.map { Objetivo(it.recorte, it) }
                ultimaNota = momento
                actual = Busqueda(
                    Busqueda.Fase.ELIGE,
                    hallazgos = c.map { Hallazgo(it.recorte, it.nota, it.regla, it.zoom) },
                    tipo = l.tipo,
                    notaAhora = Compositor.notaActual(l, proporcion, anchoImagen, altoImagen, girada),
                    progreso = 1f,
                )
                return actual
            }
            else -> {
                for (o in objetivos) o.mover(dx, dy, zoomPrevio, zoom)
                // la nota de lo que ves, un par de veces por segundo (no hace falta más)
                val nota = if (momento - ultimaNota > 600) {
                    ultimaNota = momento
                    Compositor.notaActual(Ojo.leer(v, sujetos), proporcion, anchoImagen, altoImagen, girada)
                } else a.notaAhora
                val sel = a.elegido?.let { objetivos.getOrNull(it) }
                val lleno = lleno()
                val estado = sel?.estado(lleno, hayZoom, zoom)?.let { if (espejo) it.copy(consejo = espejar(it.consejo)) else it }
                val perdido = if (sel != null) sel.perdido else objetivos.all { it.perdido }
                actual = a.copy(
                    fase = when {
                        perdido -> Busqueda.Fase.PERDIDO
                        sel != null -> Busqueda.Fase.SIGUE
                        else -> Busqueda.Fase.ELIGE
                    },
                    hallazgos = a.hallazgos.mapIndexed { i, h -> objetivos.getOrNull(i)?.let { h.copy(recorte = it.recorte) } ?: h },
                    estado = estado,
                    notaAhora = nota,
                )
                return actual
            }
        }
    }

    /**
     * El recorte que se guarda con la foto si disparas sin haber llegado del todo al encuadre elegido: el mismo
     * encuadre, metido dentro de la foto. Null si no hay ninguno elegido o si ya encaja (la foto es lo que ves).
     */
    fun recorteFoto(): Recorte? {
        val a = actual ?: return null
        if (a.fase != Busqueda.Fase.SIGUE || a.encaja) return null
        val r = a.objetivo?.recorte ?: return null
        val k = min(1f, min(1f / r.ancho.coerceAtLeast(1e-3f), 1f / r.alto.coerceAtLeast(1e-3f)))
        return Recorte.centrado(r.centroX, r.centroY, r.ancho * k, r.alto * k).ajustado()
    }

    /**
     * El zoom para acercarse al encuadre [i] (desde [zoom]) sin que se salga de la imagen: el zoom agranda desde el
     * centro, así que un encuadre a un lado solo se acerca hasta tocar el borde; lo que falte, lo dicen los consejos
     * (primero centrar, luego más zoom). Nunca pasa del zoom de la cámara.
     */
    fun zoomPara(i: Int, zoom: Float): Float {
        val r = actual?.hallazgos?.getOrNull(i)?.recorte ?: return zoom
        val lleno = lleno()
        val falta = max(lleno.ancho / r.ancho.coerceAtLeast(0.05f), 1f)
        // cuánto puede crecer sin salirse (con un 2 % de margen) por cada lado
        var cabe = falta
        val m = 0.02f
        if (r.x < 0.5f) cabe = min(cabe, (0.5f - m) / (0.5f - r.x).coerceAtLeast(1e-3f))
        if (r.derecha > 0.5f) cabe = min(cabe, (0.5f - m) / (r.derecha - 0.5f).coerceAtLeast(1e-3f))
        if (r.y < 0.5f) cabe = min(cabe, (0.5f - m) / (0.5f - r.y).coerceAtLeast(1e-3f))
        if (r.abajo > 0.5f) cabe = min(cabe, (0.5f - m) / (r.abajo - 0.5f).coerceAtLeast(1e-3f))
        return (zoom * cabe.coerceAtLeast(1f)).coerceIn(1f, zoomMaximo)
    }

    private fun espejar(t: String) = when {
        "derecha" in t -> t.replace("derecha", "izquierda")
        "izquierda" in t -> t.replace("izquierda", "derecha")
        else -> t
    }

    companion object {
        /** Lo que mira antes de proponer (con el móvil quieto). */
        const val DURACION = 900L
    }
}
