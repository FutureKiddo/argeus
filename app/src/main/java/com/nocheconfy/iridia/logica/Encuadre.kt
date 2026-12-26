package com.nocheconfy.iridia.logica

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

/** Plano: cuánto de la persona entra. AUTO prueba los tres y se queda con el mejor. */
enum class Plano(val nombre: String) { AUTO("Automático"), GENERAL("Cuerpo entero"), MEDIO("Medio cuerpo"), PRIMER("Primer plano") }

/** El encuadre que propone Iridia: el recorte, el zoom que supone, cómo de bueno es y, si hace falta, el giro. */
data class Propuesta(val recorte: Recorte, val zoom: Float, val puntuacion: Float, val plano: Plano, val giro: Float = 0f)

/**
 * Encuadre automático: busca entre muchos recortes posibles (tamaños y sitios) el que mejor coloca a lo importante
 * según las reglas de siempre: tercios, aire sobre la cabeza, sitio hacia donde se mira, nadie cortado por una
 * articulación y lo más grande posible (menos zoom = más calidad).
 */
object Encuadrador {

    fun proponer(
        sujetos: List<Sujeto>,
        proporcion: Proporcion,
        anchoImagen: Int,
        altoImagen: Int,
        plano: Plano = Plano.AUTO,
        zoomMaximo: Float = 3f,
        giroGrados: Float = 0f,
    ): Propuesta {
        // enderezar si está torcido un poco (más de 12° se toma como hecho a propósito)
        val giro = if (abs(giroGrados) in 0.5f..12f) -giroGrados else 0f
        val escalaGiro = if (giro == 0f) 1f else Horizonte.escalaDentroDeGiro(anchoImagen, altoImagen, giro, proporcion.relacion)
        val base = proporcion.maximo(anchoImagen, altoImagen).let {
            Recorte.centrado(0.5f, 0.5f, it.ancho * escalaGiro, it.alto * escalaGiro)
        }
        if (sujetos.isEmpty()) return Propuesta(base, 1f / escalaGiro, 0f, Plano.AUTO, giro)

        val planos = if (plano == Plano.AUTO) listOf(Plano.GENERAL, Plano.MEDIO, Plano.PRIMER) else listOf(plano)
        var mejor: Propuesta? = null
        val minimo = 1f / zoomMaximo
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
                    val punt = puntuar(r, sujetos, p, s)
                    if (mejor == null || punt > mejor.puntuacion) mejor = Propuesta(r, 1f / (s * escalaGiro), punt, p, giro)
                }
            }
            s -= 0.04f
        }
        return mejor!!
    }

    /** Cómo de bueno es un recorte (más = mejor). Público para las pruebas y para la «luz del obturador». */
    fun puntuar(r: Recorte, sujetos: List<Sujeto>, plano: Plano, escala: Float): Float {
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

        // 4) mejor cuanto menos zoom (más calidad), poco
        p += escala * 0.6f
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

/** El nivel: de la gravedad del acelerómetro al giro del móvil, suavizado y con margen para no parpadear. */
class Horizonte(private val suavizado: Float = 0.15f) {
    var giro = 0f
        private set
    var inclinacion = 0f
        private set
    var nivelado = false
        private set
    private var primero = true

    /** gx, gy, gz: la gravedad en m/s² en los ejes del móvil en vertical. */
    fun actualizar(gx: Float, gy: Float, gz: Float) {
        val g = sqrt(gx * gx + gy * gy + gz * gz).coerceAtLeast(0.1f)
        val incl = Math.toDegrees(kotlin.math.asin((gz / g).coerceIn(-1f, 1f).toDouble())).toFloat()
        // mirando al suelo o al cielo el giro no tiene sentido: se deja quieto
        val nuevoGiro = if (abs(incl) > 70f) giro else Math.toDegrees(atan2(gx.toDouble(), gy.toDouble())).toFloat()
        if (primero) {
            giro = nuevoGiro; inclinacion = incl; primero = false
        } else {
            giro += angulo(nuevoGiro - giro) * suavizado
            inclinacion += (incl - inclinacion) * suavizado
        }
        // entra en «nivelado» a menos de 1°, sale a más de 2°
        nivelado = if (nivelado) abs(giro) < 2f else abs(giro) < 1f
    }

    companion object {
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
