package com.nocheconfy.argeus.logica

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Algo que la cámara ha visto en la escena (coordenadas 0..1 de la imagen, ya girada como la ves). */
data class Sujeto(
    val tipo: Tipo,
    val caja: Recorte,
    /** Hacia dónde mira (−1 izquierda .. 1 derecha), si es una cara. */
    val mirada: Float = 0f,
    /** Probabilidad de ojos abiertos (0..1) si se sabe. */
    val ojosAbiertos: Float? = null,
    /** Luz media dentro de la caja (0..1), si se ha medido. */
    val luz: Float? = null,
    val id: Int = -1,
) {
    enum class Tipo { CARA, PERSONA, OBJETO }

    /** El punto que más importa: los ojos en una cara, la cabeza en una persona, el centro en lo demás. */
    val interes: Pair<Float, Float>
        get() = when (tipo) {
            Tipo.CARA -> caja.centroX to caja.y + caja.alto * 0.42f
            Tipo.PERSONA -> caja.centroX to caja.y + caja.alto * 0.1f
            Tipo.OBJETO -> caja.centroX to caja.centroY
        }
}

/**
 * Plano: cuánto de la persona entra. AUTO prueba los generales y se queda con el mejor (solo guía); uno elegido se ve
 * como la zona clara y se guarda así. [corto] es lo que pone la etiqueta del visor.
 */
enum class Plano(val nombre: String, val corto: String) {
    AUTO("Automático", "Auto"), GENERAL("Cuerpo entero", "Entero"), MEDIO("Medio cuerpo", "Medio"), PRIMER("Primer plano", "Cara"),
}

/** El encuadre que propone Argeus: el recorte, el zoom que supone, cómo de bueno es y, si hace falta, el giro. */
data class Propuesta(val recorte: Recorte, val zoom: Float, val puntuacion: Float, val plano: Plano, val giro: Float = 0f)

/**
 * Encuadre automático: busca entre muchos recortes posibles (tamaños y sitios) el que mejor coloca a lo importante
 * según las reglas de siempre: tercios, aire sobre la cabeza, sitio hacia donde se mira, nadie cortado por una
 * articulación y lo más grande posible (menos zoom = más calidad).
 *
 * En automático es solo una guía (las esquinas y los consejos; la foto no se recorta): castiga mucho el zoom digital,
 * no pasa de [ZOOM_AUTO] y no prueba el primer plano (ese, solo si lo eliges). Tampoco endereza: el nivel lo dice y,
 * si quieres, se endereza después en el editor.
 */
object Encuadrador {
    /** Hasta dónde se acerca el automático (zoom digital sobre la imagen entera). */
    const val ZOOM_AUTO = 1.5f
    /** Lo que resta cada «×1» de zoom digital: mucho en automático, poco si has elegido el plano. */
    const val CASTIGO_AUTO = 3f
    const val CASTIGO_ELEGIDO = 0.25f
    /** Cuánto mejor tiene que ser un encuadre nuevo para cambiar las esquinas (si no, se quedan quietas). */
    const val HISTERESIS = 0.6f

    fun proponer(
        sujetos: List<Sujeto>,
        proporcion: Proporcion,
        anchoImagen: Int,
        altoImagen: Int,
        plano: Plano = Plano.AUTO,
        zoomMaximo: Float = 3f,
        giroGrados: Float = 0f,
        /** Con el móvil en horizontal (la imagen ya tumbada): la proporción va girada (el 9:16 es un 16:9). */
        girada: Boolean = false,
    ): Propuesta {
        // no se endereza a escondidas (giroGrados queda para quien lo quiera enseñar): la foto sale como la ves
        val giro = 0f
        val escalaGiro = 1f
        val maximo = if (girada) Encaje.maximoGirado(proporcion, anchoImagen, altoImagen) else proporcion.maximo(anchoImagen, altoImagen)
        val base = maximo.let {
            Recorte.centrado(0.5f, 0.5f, it.ancho * escalaGiro, it.alto * escalaGiro)
        }
        if (sujetos.isEmpty()) return Propuesta(base, 1f / escalaGiro, 0f, Plano.AUTO, giro)

        val planos = if (plano == Plano.AUTO) listOf(Plano.GENERAL, Plano.MEDIO) else listOf(plano)
        val castigo = if (plano == Plano.AUTO) CASTIGO_AUTO else CASTIGO_ELEGIDO
        var mejor: Propuesta? = null
        val minimo = 1f / (if (plano == Plano.AUTO) min(zoomMaximo, ZOOM_AUTO) else zoomMaximo).coerceAtLeast(1f)
        var s = 1f
        while (s >= minimo - 1e-4f) {
            val w = base.ancho * s
            val h = base.alto * s
            val pasos = 16
            for (iy in 0..pasos) for (ix in 0..pasos) {
                val x = base.x + (base.ancho - w) * ix / pasos
                val y = base.y + (base.alto - h) * iy / pasos
                val r = Recorte(x, y, w, h)
                for (p in planos) {
                    val punt = puntuar(r, sujetos, p, s, castigo)
                    if (mejor == null || punt > mejor.puntuacion) mejor = Propuesta(r, 1f / (s * escalaGiro), punt, p, giro)
                }
            }
            s -= 0.04f
        }
        return mejor!!
    }

    /**
     * Si el encuadre nuevo no es claramente mejor que el de antes (puntuado otra vez con lo que se ve ahora), se queda
     * el de antes: así las esquinas no saltan de un sitio a otro por un temblor de las caras.
     */
    fun estabilizar(anterior: Propuesta?, nueva: Propuesta, sujetos: List<Sujeto>, plano: Plano): Propuesta {
        if (anterior == null || sujetos.isEmpty() || anterior.plano != nueva.plano && plano != Plano.AUTO) return nueva
        if (nueva.recorte.solape(anterior.recorte) > 0.97f) return anterior
        val castigo = if (plano == Plano.AUTO) CASTIGO_AUTO else CASTIGO_ELEGIDO
        val ahora = puntuar(anterior.recorte, sujetos, anterior.plano, 1f / anterior.zoom.coerceAtLeast(1f), castigo)
        return if (nueva.puntuacion > ahora + HISTERESIS) nueva else anterior.copy(puntuacion = ahora)
    }

    /** Cómo de bueno es un recorte (más = mejor). Público para las pruebas y para la «luz del obturador». */
    fun puntuar(r: Recorte, sujetos: List<Sujeto>, plano: Plano, escala: Float, castigoZoom: Float = CASTIGO_ELEGIDO): Float {
        val principal = sujetos.maxBy { peso(it) }
        var p = 0f

        // 1) tercios: el punto de interés cerca de una línea de tercios (o del centro en horizontal si está solo)
        val (ix, iy) = principal.interes
        val u = (ix - r.x) / r.ancho
        val v = (iy - r.y) / r.alto
        val objetivosX = when {
            principal.mirada > 0.25f -> listOf(1f / 3f)
            principal.mirada < -0.25f -> listOf(2f / 3f)
            sujetos.size == 1 -> listOf(1f / 3f, 0.5f, 2f / 3f)
            else -> listOf(1f / 3f, 2f / 3f)
        }
        val objetivosY = if (principal.tipo == Sujeto.Tipo.OBJETO) listOf(1f / 3f, 0.5f, 2f / 3f) else listOf(1f / 3f, 0.28f)
        val dx = objetivosX.minOf { abs(u - it) }
        val dy = objetivosY.minOf { abs(v - it) }
        p += 2f * (1f - min(1f, dx * 4f)) + 1.5f * (1f - min(1f, dy * 4f))

        // 2) todos los sujetos con su plano; nadie cortado donde no toca
        for (s in sujetos) {
            val k = if (s === principal) 1f else 0.5f
            p += k * cortes(r, s, plano)
        }

        // 3) varias personas: el grupo equilibrado alrededor del centro
        if (sujetos.size > 1) {
            val cx = sujetos.map { it.caja.centroX }.average().toFloat()
            p -= abs((cx - r.x) / r.ancho - 0.5f) * 2f
        }

        // 4) el zoom digital pierde calidad (y en automático, además, no es lo que ves): cuanto más, peor
        p -= castigoZoom * (1f / escala.coerceAtLeast(0.05f) - 1f)
        return p
    }

    private fun peso(s: Sujeto) = s.caja.area * when (s.tipo) {
        Sujeto.Tipo.CARA -> 3f
        Sujeto.Tipo.PERSONA -> 2f
        Sujeto.Tipo.OBJETO -> 1f
    }

    /** Premio o castigo según cómo queda cortado y de grande un sujeto en el recorte para ese plano. */
    private fun cortes(r: Recorte, s: Sujeto, plano: Plano): Float {
        val c = s.caja
        val fueraIzq = max(0f, r.x - c.x) / c.ancho
        val fueraDer = max(0f, c.derecha - r.derecha) / c.ancho
        val fueraArr = max(0f, r.y - c.y) / c.alto
        val fueraAba = max(0f, c.abajo - r.abajo) / c.alto
        var p = 0f
        // los lados y la cabeza no se cortan nunca
        p -= (fueraIzq + fueraDer) * 6f + fueraArr * 10f
        // aire sobre la cabeza: entre el 5 % y el 15 % del alto
        val aire = (c.y - r.y) / r.alto
        p -= when {
            aire < 0.02f -> 2f
            aire < 0.05f -> 0.8f
            aire > 0.3f -> (aire - 0.3f) * 4f
            else -> 0f
        }
        // pegado al borde (tangente): queda raro
        val margenX = min((c.x - r.x) / r.ancho, (r.derecha - c.derecha) / r.ancho)
        if (margenX in 0f..0.015f) p -= 0.6f
        val altoRel = c.alto / r.alto
        when (s.tipo) {
            Sujeto.Tipo.CARA -> {
                p -= fueraAba * 10f
                if (plano == Plano.PRIMER) p += campana(altoRel, 0.3f, 0.12f) * 2.5f
                else p += campana(altoRel, 0.1f, 0.08f)
            }
            Sujeto.Tipo.PERSONA -> when (plano) {
                Plano.GENERAL -> {
                    p -= fueraAba * 6f
                    p += campana(altoRel, 0.72f, 0.15f) * 2.5f
                }
                Plano.MEDIO -> {
                    // cortar por la cintura (45–65 % de la persona), nunca por rodillas o tobillos
                    val corte = (r.abajo - c.y) / c.alto
                    p += campana(corte, 0.55f, 0.1f) * 2.5f
                    if (corte in 0.68f..0.95f) p -= 1.5f
                }
                else -> {
                    // primer plano con la persona: hombros dentro, corte a ~25 % de su alto
                    val corte = (r.abajo - c.y) / c.alto
                    p += campana(corte, 0.27f, 0.07f) * 2.5f
                }
            }
            Sujeto.Tipo.OBJETO -> {
                p -= fueraAba * 6f
                p += campana(c.area / r.area, 0.25f, 0.2f)
            }
        }
        return p
    }

    private fun campana(x: Float, centro: Float, ancho: Float): Float {
        val d = (x - centro) / ancho
        return kotlin.math.exp(-d * d)
    }
}

/** Un consejo del entrenador de encuadre, con su prioridad (menos = más importante). */
data class Consejo(val texto: String, val tipo: Tipo, val prioridad: Int) {
    enum class Tipo { ACERCATE, ALEJATE, ZOOM, MUEVE, ENDEREZA, LUZ, OJOS, LISTO }
}

/**
 * El entrenador: mira la escena (lo que ve la cámara ahora) y te dice qué cambiar para llegar a la propuesta.
 * Un consejo cada vez, el más importante, en palabras normales.
 */
object Entrenador {
    fun consejos(
        sujetos: List<Sujeto>,
        propuesta: Propuesta,
        giroGrados: Float,
        exposicion: Exposicion.Medida?,
        hayZoom: Boolean,
    ): List<Consejo> {
        val lista = mutableListOf<Consejo>()
        if (abs(giroGrados) in 2f..15f) lista += Consejo("Endereza el móvil", Consejo.Tipo.ENDEREZA, 1)
        exposicion?.let { e ->
            val cara = sujetos.firstOrNull { it.tipo == Sujeto.Tipo.CARA && it.luz != null }
            when {
                cara != null && Exposicion.contraluz(cara.luz!!, e) -> lista += Consejo("Tienes mucha luz detrás: gírate hacia la luz", Consejo.Tipo.LUZ, 2)
                e.media < 0.12f -> lista += Consejo("Hay poca luz: busca una ventana o una lámpara", Consejo.Tipo.LUZ, 3)
                e.quemado > 0.08f -> lista += Consejo("Hay zonas quemadas: baja la exposición", Consejo.Tipo.LUZ, 4)
            }
        }
        if (sujetos.any { it.ojosAbiertos != null && it.ojosAbiertos < 0.2f }) lista += Consejo("Alguien tiene los ojos cerrados", Consejo.Tipo.OJOS, 2)

        if (sujetos.isNotEmpty()) {
            // alguien cortado en el borde de lo que ves ahora: un paso atrás
            val cortado = sujetos.any { it.tipo != Sujeto.Tipo.OBJETO && (it.caja.x < 0.005f || it.caja.derecha > 0.995f || it.caja.y < 0.005f) }
            if (cortado) lista += Consejo("Da un paso atrás", Consejo.Tipo.ALEJATE, 3)
            val r = propuesta.recorte
            if (propuesta.zoom >= 1.3f) {
                lista += if (hayZoom) Consejo("Haz un poco de zoom (×" + String.format(java.util.Locale.forLanguageTag("es"), "%.1f", propuesta.zoom) + ")", Consejo.Tipo.ZOOM, 5)
                else Consejo("Acércate un paso", Consejo.Tipo.ACERCATE, 5)
            }
            val dx = r.centroX - 0.5f
            val dy = r.centroY - 0.5f
            if (abs(dx) > 0.08f) lista += Consejo(if (dx > 0) "Mueve el móvil un poco a la derecha" else "Mueve el móvil un poco a la izquierda", Consejo.Tipo.MUEVE, 6)
            if (abs(dy) > 0.08f) lista += Consejo(if (dy > 0) "Baja un poco el móvil" else "Sube un poco el móvil", Consejo.Tipo.MUEVE, 7)
        }
        if (lista.isEmpty() && sujetos.isNotEmpty()) lista += Consejo("Así está bien", Consejo.Tipo.LISTO, 9)
        return lista.sortedBy { it.prioridad }
    }
}

/**
 * Encuadrar como lo ves, derecho. El análisis va siempre en el vertical de la pantalla y sin espejo; aquí se pasa a lo
 * que ves: con el móvil en horizontal, girado (el aire sobre la cabeza es el de arriba de verdad), y con la de delante,
 * espejado como en el visor (así «a la derecha» en un consejo es tu derecha). La propuesta vuelve al análisis con
 * [deMarco].
 */
class MarcoVisto(val orientacion: Int, val frontal: Boolean) {
    val montaje = Encaje.comoLoVes(orientacion, frontal)
    val tumbado = Encaje.enHorizontal(orientacion)

    /** Los sujetos del análisis, como los ves (la mirada, espejada con la de delante). */
    fun sujetos(lista: List<Sujeto>): List<Sujeto> = lista.map { s ->
        s.copy(caja = Encaje.aFoto(s.caja, montaje), mirada = if (frontal) -s.mirada else s.mirada)
    }

    fun aMarco(p: Propuesta) = p.copy(recorte = Encaje.aFoto(p.recorte, montaje))
    fun deMarco(p: Propuesta) = p.copy(recorte = Encaje.deFoto(p.recorte, montaje))

    /**
     * La propuesta como la ves ([sujetos] ya pasados con [sujetos]; [ancho]×[alto], las medidas del análisis) y, si
     * hay [anterior] (también como la ves), estabilizada. Para la pantalla, con [deMarco].
     */
    fun proponer(sujetos: List<Sujeto>, proporcion: Proporcion, ancho: Int, alto: Int, plano: Plano, zoomMaximo: Float, anterior: Propuesta? = null): Propuesta {
        val (w, h) = if (tumbado) alto to ancho else ancho to alto
        val nueva = Encuadrador.proponer(sujetos, proporcion, w, h, plano, zoomMaximo, girada = tumbado)
        // las esquinas no saltan: solo se mueven si el encuadre nuevo es claramente mejor
        return Encuadrador.estabilizar(anterior, nueva, sujetos, plano)
    }
}

/**
 * Sigue a un sujeto entre fotogramas (para que el marco que dibujas, o el encuadre automático, vaya con él):
 * se queda con la detección que más se solapa con la anterior y suaviza el movimiento para que no tiemble.
 */
class Seguidor(private val suavizado: Float = 0.35f, private val perdidoTras: Int = 8) {
    var caja: Recorte? = null
        private set
    private var sinVer = 0

    val perdido get() = caja == null

    fun actualizar(detecciones: List<Recorte>): Recorte? {
        val anterior = caja
        val nueva = if (anterior == null) detecciones.maxByOrNull { it.area }
        else detecciones.maxByOrNull { it.solape(anterior) }?.takeIf { it.solape(anterior) > 0.1f }
        if (nueva == null) {
            sinVer++
            if (sinVer >= perdidoTras) caja = null
            return caja
        }
        sinVer = 0
        caja = if (anterior == null) nueva else Recorte(
            Mates.lerp(anterior.x, nueva.x, suavizado),
            Mates.lerp(anterior.y, nueva.y, suavizado),
            Mates.lerp(anterior.ancho, nueva.ancho, suavizado),
            Mates.lerp(anterior.alto, nueva.alto, suavizado),
        )
        return caja
    }

    fun olvidar() {
        caja = null
        sinVer = 0
    }
}

/**
 * El marco que dibujas en el visor tocando y arrastrando: con la proporción elegida, se mueve y se estira, y si hay
 * alguien dentro lo sigue cuando se mueve (guarda dónde estaba respecto a él).
 */
class MarcoPropio(var recorte: Recorte, val proporcion: Proporcion, private val relacionImagen: Float) {
    private var relativo: Recorte? = null

    /** Dibujado de una esquina a otra (coordenadas 0..1 del visor): se ajusta a la proporción. */
    companion object {
        fun dibujado(x0: Float, y0: Float, x1: Float, y1: Float, proporcion: Proporcion, relacionImagen: Float): MarcoPropio {
            val w = abs(x1 - x0).coerceAtLeast(0.08f)
            // alto en 0..1 de la imagen para que en píxeles tenga la proporción
            val h = w * relacionImagen / proporcion.relacion
            val cx = (x0 + x1) / 2f
            val cy = (y0 + y1) / 2f
            return MarcoPropio(Recorte.centrado(cx, cy, w, h).ajustado(), proporcion, relacionImagen)
        }
    }

    fun mover(dx: Float, dy: Float) {
        recorte = recorte.copy(x = recorte.x + dx, y = recorte.y + dy).ajustado()
        relativo = null
    }

    fun escalar(factor: Float) {
        val w = (recorte.ancho * factor).coerceIn(0.08f, 1f)
        val h = w * relacionImagen / proporcion.relacion
        if (h > 1f) return
        recorte = Recorte.centrado(recorte.centroX, recorte.centroY, w, h).ajustado()
        relativo = null
    }

    /** Engancha el marco a un sujeto: a partir de ahora se mueve con él. */
    fun engancharA(sujeto: Recorte) {
        relativo = Recorte(
            (recorte.x - sujeto.x) / sujeto.ancho,
            (recorte.y - sujeto.y) / sujeto.alto,
            recorte.ancho / sujeto.ancho,
            recorte.alto / sujeto.alto,
        )
    }

    fun seguir(sujeto: Recorte) {
        val rel = relativo ?: return
        // solo se mueve (no cambia de tamaño al acercarse: eso lo decides tú)
        val nuevoX = sujeto.x + rel.x * sujeto.ancho
        val nuevoY = sujeto.y + rel.y * sujeto.alto
        recorte = recorte.copy(x = nuevoX, y = nuevoY).ajustado()
    }
}

/**
 * El nivel: de la gravedad al giro del móvil. Va solo con el sensor (no espera a la cámara).
 * - Encaja al ángulo recto más cercano (en vertical, en horizontal a un lado o al otro, boca abajo) y mide la
 *   desviación desde ahí: en horizontal no se cree torcido 90°.
 * - Solo vale si la gravedad cae lo bastante en el plano de la pantalla: mirando al suelo o al cielo no hay ángulo
 *   ([valido] = false, [mirando] dice hacia dónde) y, al volver, arranca de cero, sin el ángulo de antes.
 * - Suaviza poco los cambios grandes (responde enseguida) y mucho los pequeños (quieto en reposo).
 * - [calibracion]: el error de este móvil (algunos sensores van 1–2° torcidos), medido con él recto.
 */
class Horizonte(private val suavizado: Float = 0.15f) {
    enum class Mirando { DELANTE, ABAJO, ARRIBA }

    /** La desviación (grados, −45..45) respecto al ángulo recto en que lo sujetas, ya sin la calibración. */
    var giro = 0f
        private set
    var inclinacion = 0f
        private set
    var nivelado = false
        private set
    var valido = false
        private set
    var mirando = Mirando.DELANTE
        private set
    /** Cómo sujetas el móvil: 0 en vertical, 90 girado a la izquierda, 180 boca abajo, 270 girado a la derecha. */
    var orientacion = 0
        private set
    /** El ángulo de la gravedad en el plano de la pantalla, sin encajar ni calibrar (para calibrar). */
    var bruto = 0f
        private set
    @Volatile var calibracion = 0f
    private var primero = true

    /** gx, gy, gz: la gravedad en m/s² en los ejes del móvil en vertical. */
    fun actualizar(gx: Float, gy: Float, gz: Float) {
        val g = sqrt(gx * gx + gy * gy + gz * gz).coerceAtLeast(0.1f)
        val incl = Math.toDegrees(kotlin.math.asin((gz / g).coerceIn(-1f, 1f).toDouble())).toFloat()
        inclinacion = if (primero || !valido) incl else inclinacion + (incl - inclinacion) * 0.3f
        // ¿cae bastante gravedad en el plano de la pantalla? (con margen, para no parpadear al borde)
        val enPlano = sqrt(gx * gx + gy * gy)
        val vale = if (valido) enPlano > PLANO_SALE else enPlano > PLANO_ENTRA
        if (!vale) {
            valido = false
            nivelado = false
            mirando = if (gz > 0f) Mirando.ABAJO else Mirando.ARRIBA
            primero = true
            return
        }
        valido = true
        mirando = Mirando.DELANTE
        val a = Math.toDegrees(atan2(gx.toDouble(), gy.toDouble())).toFloat()
        bruto = a
        // el ángulo recto más cercano, con margen: cambia de 0 a 90 pasados los 55°, no a los 45° justos
        val o = if (primero) recto(a) else if (abs(angulo(a - orientacion)) > 55f) recto(a) else orientacion
        val cambia = o != orientacion
        orientacion = o
        // hasta ±60°: entre los 45° y los 55° (antes de cambiar de postura) el nivel sigue moviéndose, sin zona muerta
        val d = (angulo(a - o) - calibracion).coerceIn(-GIRO_MAXIMO, GIRO_MAXIMO)
        if (primero || cambia || suavizado >= 1f) {
            giro = d
            primero = false
        } else {
            // cuanto más cambia, menos se suaviza: un giro de verdad se ve enseguida y el temblor en reposo no
            val delta = d - giro
            val k = (abs(delta) / 8f).coerceIn(suavizado, 1f)
            giro += delta * k
        }
        // entra en «nivelado» a menos de 1°, sale a más de 2°
        nivelado = if (nivelado) abs(giro) < 2f else abs(giro) < 1f
    }

    /** Empieza de cero (al volver a la app, por ejemplo). */
    fun reiniciar() { primero = true; valido = false; nivelado = false }

    /**
     * Toma la postura de ahora como «recto» (con el móvil apoyado recto). Solo si está casi recto (menos de 5°) en
     * vertical o en horizontal; si no, no cambia nada y devuelve null. Devuelve la calibración nueva.
     */
    fun calibrar(): Float? {
        if (!valido) return null
        val d = angulo(bruto - orientacion)
        if (abs(d) > 5f) return null
        calibracion = d
        giro = 0f
        nivelado = true
        return d
    }

    companion object {
        /** La gravedad en el plano de la pantalla (m/s²) a partir de la que hay ángulo, y por debajo de la que se pierde. */
        const val PLANO_ENTRA = 3.5f
        const val PLANO_SALE = 3f
        /** Hasta cuánto se tuerce el nivel (la postura cambia pasados los 55°: así no hay zona muerta). */
        const val GIRO_MAXIMO = 60f

        /**
         * La gravedad de los ejes del aparato a los de la pantalla, según su rotación (Surface.ROTATION_0..3): en un
         * móvil no cambia nada; en una tableta que de fábrica va en horizontal, la app en vertical va girada.
         */
        fun aPantalla(x: Float, y: Float, rotacion: Int): Pair<Float, Float> = when (((rotacion % 4) + 4) % 4) {
            1 -> -y to x
            2 -> -x to -y
            3 -> y to -x
            else -> x to y
        }

        /** El ángulo recto más cercano (0, 90, 180, 270) a un ángulo en grados (−180..180). */
        fun recto(a: Float): Int = ((Math.round(a / 90f) * 90) % 360 + 360) % 360

        private fun angulo(a: Float): Float {
            var x = a
            while (x > 180f) x -= 360f
            while (x < -180f) x += 360f
            return x
        }

        /**
         * Al girar una foto de w×h un ángulo, cuánto hay que encoger un recorte de esa proporción (centrado) para que
         * no se vean esquinas vacías. 1 = no hace falta.
         */
        fun escalaDentroDeGiro(w: Int, h: Int, grados: Float, relacion: Float): Float {
            val a = Math.toRadians(abs(grados).toDouble())
            val c = cos(a).toFloat()
            val s = sin(a).toFloat()
            // el recorte máximo (sin girar) de esa proporción
            val imagen = w.toFloat() / h
            val (rw, rh) = if (imagen > relacion) relacion * h to h.toFloat() else w.toFloat() to w / relacion
            // el rectángulo girado rw×rh tiene que caber dentro de w×h
            val necesitaW = rw * c + rh * s
            val necesitaH = rw * s + rh * c
            return min(1f, min(w / necesitaW, h / necesitaH))
        }
    }
}

/** El acelerómetro con un paso bajo, para los móviles sin sensor de gravedad: se queda con la gravedad y quita los golpes. */
class FiltroGravedad(private val alfa: Float = 0.88f) {
    private val g = FloatArray(3)
    private var primero = true

    fun filtrar(x: Float, y: Float, z: Float): FloatArray {
        if (primero) { g[0] = x; g[1] = y; g[2] = z; primero = false }
        else {
            g[0] = alfa * g[0] + (1 - alfa) * x
            g[1] = alfa * g[1] + (1 - alfa) * y
            g[2] = alfa * g[2] + (1 - alfa) * z
        }
        return g
    }

    /** Empieza de cero: la siguiente muestra se toma tal cual (al volver a la app, nada de lo de antes). */
    fun reiniciar() { primero = true }
}

/**
 * El nivel en vivo: cada muestra del sensor va al [Horizonte] y, unas 30 veces por segundo como mucho, sale una
 * lectura para la pantalla. No depende de la cámara: aunque el análisis vaya lento o esté parado, el nivel se mueve.
 */
class NivelEnVivo(val horizonte: Horizonte = Horizonte(), private val cadaMs: Long = 33) {
    data class Lectura(val giro: Float, val nivelado: Boolean, val valido: Boolean, val mirando: Horizonte.Mirando, val orientacion: Int)

    private var ultima = Long.MIN_VALUE / 2
    private var antes: Lectura? = null

    /** Empieza de cero (al volver a la app): la siguiente muestra sale enseguida, aunque el móvil no se haya movido. */
    fun reiniciar() {
        horizonte.reiniciar()
        ultima = Long.MIN_VALUE / 2
        antes = null
    }

    /** Una muestra del sensor; devuelve la lectura que toca enseñar, o null si aún no toca (o no ha cambiado nada). */
    fun muestra(gx: Float, gy: Float, gz: Float, ahoraMs: Long): Lectura? {
        horizonte.actualizar(gx, gy, gz)
        val l = Lectura(horizonte.giro, horizonte.nivelado, horizonte.valido, horizonte.mirando, horizonte.orientacion)
        val cambioDeEstado = antes?.let { it.valido != l.valido || it.orientacion != l.orientacion || it.nivelado != l.nivelado } ?: true
        if (!cambioDeEstado && ahoraMs - ultima < cadaMs) return null
        if (!cambioDeEstado && antes == l) return null
        ultima = ahoraMs
        antes = l
        return l
    }
}
