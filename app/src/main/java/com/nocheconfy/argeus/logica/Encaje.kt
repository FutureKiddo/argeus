package com.nocheconfy.argeus.logica

import kotlin.math.abs

/**
 * Lo que ves es lo que sale. La vista, el análisis y la foto comparten el mismo campo: el 3:4 entero en vertical (la
 * cámara los monta juntos con un ViewPort de 3:4 y el visor lo enseña entero, sin cortar los lados).
 *
 * Coordenadas «del análisis»: 0..1 de ese 3:4, derechas en el visor (que va siempre en vertical) y sin espejo. Con la
 * cámara de delante, el visor las pinta espejadas (como un espejo). Las de «la foto»: 0..1 de la foto guardada, ya
 * derecha (si sujetas el móvil en horizontal, la foto se guarda en horizontal).
 *
 * La proporción elegida (4:5, 1:1, 9:16, 2:3) y el plano elegido a mano se ven en el visor como la zona clara (lo de
 * fuera va oscurecido) y se guardan como recorte del revelado, sin tocar el original. El encuadre automático no recorta
 * nunca: solo guía (las esquinas y los consejos).
 */
object Encaje {
    /** El campo de todo: 3:4 en vertical. */
    const val ANCHO = 3
    const val ALTO = 4

    /** La imagen entera. */
    val ENTERA = Recorte(0f, 0f, 1f, 1f)

    /**
     * La zona clara del visor, que es lo que se guarda (en las del análisis). Null = la imagen entera.
     * - Las cámaras de antes enseñan su pantalla entera: sin máscara.
     * - Con un plano elegido a mano, su recorte (el que propone Argeus para ese plano), tal cual se ve.
     * - Si no, la proporción, centrada y lo más grande posible.
     */
    fun zona(proporcion: Proporcion, plano: Plano, propuesta: Propuesta?, esCamara: Boolean): Recorte? {
        if (esCamara) return null
        if (plano != Plano.AUTO && propuesta != null) return propuesta.recorte.ajustado().takeUnless { it.casiEntera() }
        if (proporcion == Proporcion.P3_4) return null
        return proporcion.maximo(ANCHO, ALTO)
    }

    /** Cómo está puesta la cámara al disparar: cómo sujetas el móvil, cuál de las dos y si la foto sale espejada. */
    data class Montaje(val orientacion: Int = 0, val frontal: Boolean = false, val espejoFoto: Boolean = false)

    /**
     * El recorte que se guarda con la foto, ya en las coordenadas de la foto: el de «Buscar foto» si has elegido uno, y
     * si no, la zona clara del visor. Los dos vienen en las del análisis. Null = la foto entera (en automático, siempre).
     */
    fun recorteAlDisparar(deBusqueda: Recorte?, zona: Recorte?, m: Montaje): Recorte? =
        (deBusqueda ?: zona)?.let { aFoto(it, m) }

    /**
     * De las coordenadas del análisis a las de la foto guardada. La foto va girada [giroFotoDe] respecto al visor; con la
     * de delante, lo que ves es el espejo del análisis, y la foto sale como lo ves ([Montaje.espejoFoto]) o sin espejar.
     */
    fun aFoto(r: Recorte, m: Montaje): Recorte {
        val g = giroFotoDe(m.orientacion)
        if (!m.frontal) return girar(r, g)
        val comoLoVes = girar(espejar(r), g)
        return if (m.espejoFoto) comoLoVes else espejar(comoLoVes)
    }

    /** Lo contrario de [aFoto]. */
    fun deFoto(r: Recorte, m: Montaje): Recorte {
        val g = (360 - giroFotoDe(m.orientacion)) % 360
        if (!m.frontal) return girar(r, g)
        val comoLoVes = if (m.espejoFoto) r else espejar(r)
        return espejar(girar(comoLoVes, g))
    }

    /** Un punto del análisis en la foto (para las pruebas y el enfoque). */
    fun puntoAFoto(x: Float, y: Float, m: Montaje): Pair<Float, Float> {
        val g = giroFotoDe(m.orientacion)
        if (!m.frontal) return girarPunto(x, y, g)
        val (vx, vy) = girarPunto(1f - x, y, g)
        return (if (m.espejoFoto) vx else 1f - vx) to vy
    }

    /** Gira un punto (en 0..1) [grados] en el sentido de las agujas del reloj, con la imagen entera. */
    fun girarPunto(x: Float, y: Float, grados: Int): Pair<Float, Float> = when (norma(grados)) {
        90 -> (1f - y) to x
        180 -> (1f - x) to (1f - y)
        270 -> y to (1f - x)
        else -> x to y
    }

    /** Gira un recorte (en 0..1) [grados] en el sentido de las agujas del reloj, con la imagen entera. */
    fun girar(r: Recorte, grados: Int): Recorte = when (norma(grados)) {
        90 -> Recorte(1f - r.y - r.alto, r.x, r.alto, r.ancho)
        180 -> Recorte(1f - r.x - r.ancho, 1f - r.y - r.alto, r.ancho, r.alto)
        270 -> Recorte(r.y, 1f - r.x - r.ancho, r.alto, r.ancho)
        else -> r
    }

    fun espejar(r: Recorte) = Recorte(1f - r.x - r.ancho, r.y, r.ancho, r.alto)

    /**
     * Cuánto gira la foto (en el sentido de las agujas) respecto a lo que enseña el visor, según cómo sujetas el móvil:
     * [orientacion] = 0 en vertical, 90 girado a la izquierda (lo de arriba hacia la izquierda), 180 boca abajo,
     * 270 girado a la derecha. Es la rotación de pantalla de Android (Surface.ROTATION_*) en grados.
     */
    fun giroFotoDe(orientacion: Int): Int = (360 - norma(orientacion)) % 360

    /**
     * Surface.ROTATION_0..3 desde los grados (0, 90, 180, 270), sumando la rotación de la pantalla ([pantalla],
     * Surface.ROTATION_*): 0 en un móvil; en una tableta que de fábrica va en horizontal, la app en vertical va girada.
     */
    fun rotacionDe(orientacion: Int, pantalla: Int = 0): Int = (norma(orientacion) / 90 + ((pantalla % 4) + 4) % 4) % 4

    /**
     * Cuánto hay que girar (en el sentido de las agujas) la imagen del análisis, sin espejo, para que el mundo quede
     * derecho: lo que necesita ML Kit para ver a la gente de pie también con el móvil en horizontal. Es lo mismo que
     * [aFoto] con la foto sin espejar.
     */
    fun giroMundo(orientacion: Int, frontal: Boolean): Int = if (frontal) norma(orientacion) else giroFotoDe(orientacion)

    /** Un recorte del mundo derecho ([giroMundo]) de vuelta a las coordenadas del análisis. */
    fun deMundo(r: Recorte, giroMundo: Int): Recorte = girar(r, (360 - norma(giroMundo)) % 360)

    /** Un punto del mundo derecho ([giroMundo]) de vuelta a las coordenadas del análisis. */
    fun puntoDeMundo(x: Float, y: Float, giroMundo: Int): Pair<Float, Float> = girarPunto(x, y, (360 - norma(giroMundo)) % 360)

    /**
     * Cómo lo ves, derecho: el marco en el que se encuadra y se aconseja (con la de delante, espejado como en el visor;
     * en horizontal, girado como sujetas el móvil). Se pasa con [aFoto] y se vuelve con [deFoto].
     */
    fun comoLoVes(orientacion: Int, frontal: Boolean) = Montaje(orientacion, frontal, espejoFoto = frontal)

    /** La proporción vista en horizontal: el 9:16 de pie es un 16:9 tumbado (el recorte más grande, centrado). */
    fun maximoGirado(proporcion: Proporcion, w: Int, h: Int): Recorte =
        proporcion.maximo(h, w).let { Recorte(it.y, it.x, it.alto, it.ancho) }

    /** La forma de la foto guardada: en vertical (3:4) o en horizontal (4:3) según cómo sujetas el móvil. */
    fun enHorizontal(orientacion: Int): Boolean = norma(orientacion) % 180 != 0

    /**
     * De las coordenadas de la imagen entera del análisis a las de la zona que comparten la vista y la foto
     * ([zonaAnalisis], 0..1 de la imagen del análisis ya derecha). Con el ViewPort de 3:4 y el análisis en 4:3 es la
     * imagen entera y no cambia nada; si el móvil diera otra forma, así las cajas siguen cayendo en su sitio.
     */
    fun deAnalisis(r: Recorte, zonaAnalisis: Recorte): Recorte {
        if (zonaAnalisis.casiEntera()) return r
        return Recorte(
            (r.x - zonaAnalisis.x) / zonaAnalisis.ancho, (r.y - zonaAnalisis.y) / zonaAnalisis.alto,
            r.ancho / zonaAnalisis.ancho, r.alto / zonaAnalisis.alto,
        )
    }

    /**
     * La zona de recorte que da CameraX (en píxeles del búfer del análisis, sin girar) como 0..1 de la imagen derecha
     * ([grados] es lo que hay que girar el búfer para verlo derecho).
     */
    fun zonaDeBufer(izq: Int, arr: Int, der: Int, aba: Int, w: Int, h: Int, grados: Int): Recorte {
        val r = Recorte(izq / w.toFloat(), arr / h.toFloat(), (der - izq) / w.toFloat(), (aba - arr) / h.toFloat())
        return girar(r, grados)
    }

    fun Recorte.casiEntera() = abs(x) < 0.005f && abs(y) < 0.005f && abs(ancho - 1f) < 0.01f && abs(alto - 1f) < 0.01f

    private fun norma(g: Int) = ((g % 360) + 360) % 360
}
