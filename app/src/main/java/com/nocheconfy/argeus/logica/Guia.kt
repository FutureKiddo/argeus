package com.nocheconfy.argeus.logica

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * La guía: una foto de referencia de tu galería (tuya o descargada: Pinterest, Instagram…) que se ve en el visor
 * medio transparente, para repetir el sitio, la postura y el encuadre. Cuando coincides, el obturador se enciende y,
 * si quieres, dispara solo. No hay poses de serie: las guías son siempre fotos que añades tú.
 */
data class Guia(
    val id: String,
    /** La foto (ruta del archivo en la app, ya recortada a la forma del visor). */
    val foto: String? = null,
    /** Cómo se llama (el nombre del archivo de la galería, o null = «Tu foto»). */
    val nombre: String? = null,
    val modo: Modo = Modo.PERSONA,
    /** Fuerza del dibujo en el visor 0..1 (la barra). */
    val fuerza: Float = 0.45f,
    /** Los cuerpos de la referencia (sacados de la foto al elegirla). */
    val cuerpos: List<Esqueleto> = emptyList(),
    /** Mapa de bordes de la referencia (64×48) para cuando no hay personas (paisajes, objetos). */
    val bordes: FloatArray? = null,
    val espejo: Boolean = false,
    val disparoSolo: Boolean = true,
) {
    enum class Modo(val nombre: String) { COMPLETA("Foto entera"), PERSONA("Solo la persona"), ESQUELETO("Postura") }

    override fun equals(other: Any?) = other is Guia && id == other.id && modo == other.modo && fuerza == other.fuerza && espejo == other.espejo && disparoSolo == other.disparoSolo
    override fun hashCode() = id.hashCode()

    /** Lo que la guía puede enseñar en el visor: la silueta solo si hay persona, la postura solo si hay esqueleto. */
    val modos: List<Modo> get() = buildList {
        if (foto != null) add(Modo.COMPLETA)
        if (cuerpos.isNotEmpty() && foto != null) add(Modo.PERSONA)
        if (cuerpos.isNotEmpty()) add(Modo.ESQUELETO)
    }

    companion object {
        /** La forma del visor (ancho / alto, en vertical): las guías se recortan así para que todo coincida. */
        const val RELACION_VISOR = 3f / 4f
    }
}

/** Un recorte en píxeles de una foto. */
data class RecortePx(val x: Int, val y: Int, val ancho: Int, val alto: Int)

/**
 * Recortar una foto de guía a la forma del visor: lo más grande posible y, si hay una persona, con ella dentro
 * (en las fotos altas de Pinterest se quita de arriba y de abajo; en las apaisadas, de los lados).
 */
object RecorteGuia {
    fun calcular(w: Int, h: Int, relacion: Float, cx: Float? = null, cy: Float? = null): RecortePx {
        val actual = w.toFloat() / h
        return if (actual > relacion) {
            val cw = (h * relacion).roundToInt().coerceIn(1, w)
            val x = ((cx ?: 0.5f) * w - cw / 2f).roundToInt().coerceIn(0, w - cw)
            RecortePx(x, 0, cw, h)
        } else {
            val ch = (w / relacion).roundToInt().coerceIn(1, h)
            val y = ((cy ?: 0.5f) * h - ch / 2f).roundToInt().coerceIn(0, h - ch)
            RecortePx(0, y, w, ch)
        }
    }

    /** Los puntos de un cuerpo de la foto entera, pasados al recorte (lo que queda fuera pierde la confianza). */
    fun mover(e: Esqueleto, r: RecortePx, w: Int, h: Int): Esqueleto = Esqueleto(
        e.puntos.mapValues { (_, p) ->
            val x = (p.x * w - r.x) / r.ancho
            val y = (p.y * h - r.y) / r.alto
            val dentro = x in 0f..1f && y in 0f..1f
            p.copy(x = x, y = y, confianza = if (dentro) p.confianza else minOf(p.confianza, 0.2f))
        },
    )
}

/** Lo que ve la cámara en un fotograma, ya pasado por los detectores (todo 0..1, girado como lo ves). */
data class Fotograma(
    val momento: Long,
    val cuerpos: List<Esqueleto> = emptyList(),
    val sujetos: List<Sujeto> = emptyList(),
    val bordes: FloatArray? = null,
    /** Las cosas que ha visto el detector de objetos (animales, platos, plantas…), solo mientras «Buscar foto» mira. */
    val objetos: List<Sujeto> = emptyList(),
) {
    override fun equals(other: Any?) = other is Fotograma && momento == other.momento
    override fun hashCode() = momento.hashCode()
}

/**
 * El fotograma con el mundo derecho: las personas y las cosas giradas [grados] (lo que da [Encaje.giroMundo]), para
 * comparar con una guía hecha de pie aunque sujetes el móvil en horizontal. Los bordes se quedan como están (son un
 * mapa en vertical, como el visor).
 */
fun Fotograma.girado(grados: Int): Fotograma = if (((grados % 360) + 360) % 360 == 0) this else copy(
    cuerpos = cuerpos.map { it.girado(grados) },
    sujetos = sujetos.map { it.copy(caja = Encaje.girar(it.caja, grados)) },
)

/**
 * Sigue cómo de bien coincides con la guía fotograma a fotograma: lejos → cerca → alineado (con margen para no
 * parpadear), la luz del obturador (0..1, se enciende poco a poco), el consejo de qué mover y cuándo disparar solo.
 */
class Alineador(
    private val guia: Guia,
    private val entrar: Float = 0.78f,
    private val salir: Float = 0.68f,
    private val sostenerMs: Long = 600,
    private val esperaMs: Long = 2500,
) {
    enum class Estado { SIN_NADIE, LEJOS, CERCA, ALINEADO }

    data class Lectura(val estado: Estado, val parecido: Float, val luz: Float, val consejo: String?, val disparar: Boolean)

    private var estado = Estado.SIN_NADIE
    private var alineadoDesde = -1L
    private var ultimoDisparo = Long.MIN_VALUE / 2
    private var luz = 0f

    fun leer(f: Fotograma): Lectura {
        val (parecido, consejo) = parecido(f)
        estado = when {
            parecido < 0f -> Estado.SIN_NADIE
            estado == Estado.ALINEADO && parecido >= salir -> Estado.ALINEADO
            parecido >= entrar -> Estado.ALINEADO
            parecido >= 0.45f -> Estado.CERCA
            else -> Estado.LEJOS
        }
        // la luz del obturador sube y baja suave (no a saltos)
        val objetivo = if (parecido < 0f) 0f else ((parecido - 0.4f) / (entrar - 0.4f)).coerceIn(0f, 1f)
        luz += (objetivo - luz) * 0.35f
        var disparar = false
        if (estado == Estado.ALINEADO) {
            if (alineadoDesde < 0) alineadoDesde = f.momento
            if (guia.disparoSolo && f.momento - alineadoDesde >= sostenerMs && f.momento - ultimoDisparo >= esperaMs) {
                disparar = true
                ultimoDisparo = f.momento
            }
        } else {
            alineadoDesde = -1
        }
        return Lectura(estado, parecido.coerceAtLeast(0f), luz, if (estado == Estado.ALINEADO) "¡Así!" else consejo, disparar)
    }

    /** Parecido 0..1 (o −1 si no hay con qué comparar) y el consejo. */
    private fun parecido(f: Fotograma): Pair<Float, String?> {
        if (guia.cuerpos.isNotEmpty()) {
            if (f.cuerpos.isEmpty()) return -1f to "Ponte delante de la cámara"
            // cada cuerpo de la guía con el más cercano de los vivos
            var total = 0f
            var consejo: String? = null
            for (objetivo in guia.cuerpos) {
                val oa = objetivo.ancla() ?: continue
                val vivo = f.cuerpos.minByOrNull { c -> c.ancla()?.let { abs(it.first - oa.first) + abs(it.second - oa.second) } ?: 9f } ?: continue
                val sitio = Comparar.sitio(vivo, objetivo)
                val postura = Comparar.postura(vivo, objetivo, guia.espejo)
                val p = if (sitio == null) postura * 0.5f else sitio.parecido * 0.45f + postura * 0.55f
                total += p
                if (consejo == null) consejo = consejoSitio(sitio) ?: consejoPostura(vivo, objetivo)
            }
            return total / guia.cuerpos.size to consejo
        }
        val ref = guia.bordes ?: return -1f to null
        val vivo = f.bordes ?: return -1f to null
        return Bordes.parecido(ref, vivo) to "Encaja las líneas con las de la foto"
    }

    private fun consejoSitio(s: Comparar.Sitio?): String? {
        s ?: return null
        return when {
            s.escala > 1.18f -> "Acércate"
            s.escala < 0.85f -> "Aléjate un poco"
            abs(s.dx) > 0.06f -> if (s.dx > 0) "Muévete a tu izquierda" else "Muévete a tu derecha"
            abs(s.dy) > 0.06f -> if (s.dy > 0) "Baja un poco el móvil" else "Sube un poco el móvil"
            else -> null
        }
    }

    private fun consejoPostura(vivo: Esqueleto, objetivo: Esqueleto): String? {
        val (parte, d) = Comparar.peorParte(vivo, objetivo) ?: return null
        val (dx, dy) = d
        // en la foto, la izquierda de la persona sale a la derecha
        val nombre = when (parte) {
            Articulacion.MUNECA_IZQ, Articulacion.CODO_IZQ -> "la mano izquierda"
            Articulacion.MUNECA_DER, Articulacion.CODO_DER -> "la mano derecha"
            Articulacion.TOBILLO_IZQ, Articulacion.RODILLA_IZQ -> "el pie izquierdo"
            Articulacion.TOBILLO_DER, Articulacion.RODILLA_DER -> "el pie derecho"
            else -> "la cabeza"
        }
        return when {
            abs(dy) >= abs(dx) -> if (dy < 0) "Sube $nombre" else "Baja $nombre"
            parte == Articulacion.NARIZ -> "Gira un poco la cabeza"
            // la izquierda de la persona está hacia +x en la foto: hacia fuera es +x a su izquierda y −x a su derecha
            (dx > 0) == parte.name.endsWith("_IZQ") -> "Abre $nombre hacia fuera"
            else -> "Acerca $nombre al cuerpo"
        }
    }
}

/**
 * Mapas de bordes pequeños (para guías sin personas): sacarlos de las lumas de una imagen y compararlos sin que
 * importe la luz (correlación normalizada).
 */
object Bordes {
    const val ANCHO = 64
    const val ALTO = 48

    /** Bordes (magnitud del gradiente) de unas lumas de w×h, reducidas a 64×48. */
    fun de(lumas: FloatArray, w: Int, h: Int): FloatArray {
        val p = FloatArray(ANCHO * ALTO)
        // media por bloques
        for (y in 0 until ALTO) for (x in 0 until ANCHO) {
            val x0 = x * w / ANCHO; val x1 = maxOf(x0 + 1, (x + 1) * w / ANCHO)
            val y0 = y * h / ALTO; val y1 = maxOf(y0 + 1, (y + 1) * h / ALTO)
            var s = 0f
            var n = 0
            for (yy in y0 until minOf(y1, h)) for (xx in x0 until minOf(x1, w)) {
                s += lumas[yy * w + xx]; n++
            }
            p[y * ANCHO + x] = if (n == 0) 0f else s / n
        }
        val b = FloatArray(ANCHO * ALTO)
        for (y in 1 until ALTO - 1) for (x in 1 until ANCHO - 1) {
            fun v(i: Int, j: Int) = p[j * ANCHO + i]
            val gx = (v(x + 1, y - 1) + 2 * v(x + 1, y) + v(x + 1, y + 1)) - (v(x - 1, y - 1) + 2 * v(x - 1, y) + v(x - 1, y + 1))
            val gy = (v(x - 1, y + 1) + 2 * v(x, y + 1) + v(x + 1, y + 1)) - (v(x - 1, y - 1) + 2 * v(x, y - 1) + v(x + 1, y - 1))
            b[y * ANCHO + x] = sqrt(gx * gx + gy * gy)
        }
        return Mates.desenfocar(b, ANCHO, ALTO, 1, 1)
    }

    /** Parecido 0..1 entre dos mapas de bordes. */
    fun parecido(a: FloatArray, b: FloatArray): Float {
        require(a.size == b.size)
        val ma = a.average().toFloat()
        val mb = b.average().toFloat()
        var num = 0f
        var da = 0f
        var db = 0f
        for (i in a.indices) {
            val x = a[i] - ma
            val y = b[i] - mb
            num += x * y; da += x * x; db += y * y
        }
        if (da <= 1e-9f || db <= 1e-9f) return 0f
        return (num / sqrt(da * db)).coerceIn(0f, 1f)
    }
}
