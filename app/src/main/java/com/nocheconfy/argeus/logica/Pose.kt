package com.nocheconfy.argeus.logica

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

/** Los 17 puntos del cuerpo que usa Argeus (los de ML Kit, sin los de los dedos ni la boca). */
enum class Articulacion {
    NARIZ, OJO_IZQ, OJO_DER, OREJA_IZQ, OREJA_DER,
    HOMBRO_IZQ, HOMBRO_DER, CODO_IZQ, CODO_DER, MUNECA_IZQ, MUNECA_DER,
    CADERA_IZQ, CADERA_DER, RODILLA_IZQ, RODILLA_DER, TOBILLO_IZQ, TOBILLO_DER,
    ;

    /** Su pareja del otro lado (para comparar en espejo). */
    val espejo: Articulacion
        get() = when {
            name.endsWith("_IZQ") -> valueOf(name.removeSuffix("_IZQ") + "_DER")
            name.endsWith("_DER") -> valueOf(name.removeSuffix("_DER") + "_IZQ")
            else -> this
        }
}

/** Un punto del cuerpo: dónde (0..1 de la imagen) y cuánta seguridad tiene el detector. */
data class PuntoCuerpo(val x: Float, val y: Float, val confianza: Float = 1f)

/** Los huesos que se dibujan en la guía (líneas entre articulaciones). */
val HUESOS: List<Pair<Articulacion, Articulacion>> = with(Articulacion.entries) {
    listOf(
        Articulacion.HOMBRO_IZQ to Articulacion.HOMBRO_DER,
        Articulacion.HOMBRO_IZQ to Articulacion.CODO_IZQ, Articulacion.CODO_IZQ to Articulacion.MUNECA_IZQ,
        Articulacion.HOMBRO_DER to Articulacion.CODO_DER, Articulacion.CODO_DER to Articulacion.MUNECA_DER,
        Articulacion.HOMBRO_IZQ to Articulacion.CADERA_IZQ, Articulacion.HOMBRO_DER to Articulacion.CADERA_DER,
        Articulacion.CADERA_IZQ to Articulacion.CADERA_DER,
        Articulacion.CADERA_IZQ to Articulacion.RODILLA_IZQ, Articulacion.RODILLA_IZQ to Articulacion.TOBILLO_IZQ,
        Articulacion.CADERA_DER to Articulacion.RODILLA_DER, Articulacion.RODILLA_DER to Articulacion.TOBILLO_DER,
    )
}

/** Un cuerpo visto por la cámara o sacado de una foto de referencia. */
data class Esqueleto(val puntos: Map<Articulacion, PuntoCuerpo>) {
    fun visible(a: Articulacion, minimo: Float = 0.5f) = puntos[a]?.takeIf { it.confianza >= minimo }

    /** La caja que lo rodea (de lo visible). */
    fun caja(): Recorte? {
        val v = puntos.values.filter { it.confianza >= 0.5f }
        if (v.size < 3) return null
        val x0 = v.minOf { it.x }; val x1 = v.maxOf { it.x }
        val y0 = v.minOf { it.y }; val y1 = v.maxOf { it.y }
        // la cabeza sobresale por encima de los ojos
        val alto = y1 - y0
        return Recorte(x0, (y0 - alto * 0.08f).coerceAtLeast(0f), (x1 - x0).coerceAtLeast(0.01f), alto * 1.08f)
    }

    /** Centro (entre las caderas, o entre los hombros si no se ven) y escala (largo del torso o ancho de hombros). */
    fun ancla(): Triple<Float, Float, Float>? {
        val hi = visible(Articulacion.HOMBRO_IZQ); val hd = visible(Articulacion.HOMBRO_DER)
        val ci = visible(Articulacion.CADERA_IZQ); val cd = visible(Articulacion.CADERA_DER)
        if (hi == null || hd == null) return null
        val hx = (hi.x + hd.x) / 2f; val hy = (hi.y + hd.y) / 2f
        return if (ci != null && cd != null) {
            val cx = (ci.x + cd.x) / 2f; val cy = (ci.y + cd.y) / 2f
            Triple(cx, cy, dist(hx, hy, cx, cy).coerceAtLeast(1e-3f))
        } else {
            Triple(hx, hy, (dist(hi.x, hi.y, hd.x, hd.y) * 1.3f).coerceAtLeast(1e-3f))
        }
    }

    /** El mismo cuerpo dado la vuelta (izquierda ↔ derecha), en espejo sobre x. */
    fun espejo() = Esqueleto(puntos.entries.associate { (a, p) -> a.espejo to p.copy(x = 1f - p.x) })

    /** El mismo esqueleto con la imagen girada [grados] en el sentido de las agujas ([Encaje.girarPunto]). */
    fun girado(grados: Int): Esqueleto = if (((grados % 360) + 360) % 360 == 0) this else Esqueleto(puntos.mapValues { (_, p) ->
        val (x, y) = Encaje.girarPunto(p.x, p.y, grados)
        p.copy(x = x, y = y)
    })

    companion object {
        fun dist(x0: Float, y0: Float, x1: Float, y1: Float) = sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0))
    }
}

/**
 * Comparar dos cuerpos: «de forma» (la postura, sin importar dónde ni de qué tamaño) y «de sitio» (dónde está y de
 * qué tamaño en la foto). La guía usa las dos: primero ponte en el sitio, luego copia la postura.
 */
object Comparar {
    /** Parecido de postura 0..1 (1 = igual). Admite el espejo si [espejo] es cierto. */
    fun postura(a: Esqueleto, b: Esqueleto, espejo: Boolean = false): Float {
        val normal = posturaDirecta(a, b)
        return if (espejo) maxOf(normal, posturaDirecta(a, b.espejo())) else normal
    }

    private fun posturaDirecta(a: Esqueleto, b: Esqueleto): Float {
        val aa = a.ancla() ?: return 0f
        val bb = b.ancla() ?: return 0f
        var suma = 0f
        var pesos = 0f
        for (art in Articulacion.entries) {
            val pa = a.visible(art) ?: continue
            val pb = b.visible(art) ?: continue
            val ax = (pa.x - aa.first) / aa.third; val ay = (pa.y - aa.second) / aa.third
            val bx = (pb.x - bb.first) / bb.third; val by = (pb.y - bb.second) / bb.third
            // las manos y los pies cuentan más: es lo que más cambia una pose
            val w = when (art) {
                Articulacion.MUNECA_IZQ, Articulacion.MUNECA_DER, Articulacion.TOBILLO_IZQ, Articulacion.TOBILLO_DER -> 1.5f
                Articulacion.CODO_IZQ, Articulacion.CODO_DER, Articulacion.RODILLA_IZQ, Articulacion.RODILLA_DER -> 1.2f
                Articulacion.OJO_IZQ, Articulacion.OJO_DER, Articulacion.OREJA_IZQ, Articulacion.OREJA_DER -> 0.4f
                else -> 1f
            }
            val d = Esqueleto.dist(ax, ay, bx, by)
            suma += w * d * d
            pesos += w
        }
        if (pesos < 4f) return 0f
        // media cuadrática (lo que más se aleja pesa más que en una media normal), en largos de torso
        val error = sqrt(suma / pesos)
        // error 0 → 1; 0,2 torsos (temblor del detector) → ~0,85; un brazo cambiado (~0,5) → ~0,3
        return exp(-(error / 0.45f) * (error / 0.45f))
    }

    /** Parecido de sitio y tamaño 0..1, y hacia dónde moverse. */
    data class Sitio(val parecido: Float, val dx: Float, val dy: Float, val escala: Float)

    fun sitio(vivo: Esqueleto, objetivo: Esqueleto): Sitio? {
        val v = vivo.ancla() ?: return null
        val o = objetivo.ancla() ?: return null
        val dx = o.first - v.first
        val dy = o.second - v.second
        val escala = o.third / v.third
        val errorPos = sqrt(dx * dx + dy * dy) / 0.15f
        val errorTam = abs(kotlin.math.ln(escala)) / 0.25f
        return Sitio(exp(-(errorPos * errorPos + errorTam * errorTam) / 2f), dx, dy, escala)
    }

    /** La parte del cuerpo que más se aleja de la pose (para decir «sube el brazo izquierdo»). */
    fun peorParte(vivo: Esqueleto, objetivo: Esqueleto): Pair<Articulacion, Pair<Float, Float>>? {
        val v = vivo.ancla() ?: return null
        val o = objetivo.ancla() ?: return null
        return listOf(
            Articulacion.MUNECA_IZQ, Articulacion.MUNECA_DER, Articulacion.CODO_IZQ, Articulacion.CODO_DER,
            Articulacion.TOBILLO_IZQ, Articulacion.TOBILLO_DER, Articulacion.RODILLA_IZQ, Articulacion.RODILLA_DER, Articulacion.NARIZ,
        ).mapNotNull { a ->
            val pv = vivo.visible(a) ?: return@mapNotNull null
            val po = objetivo.visible(a) ?: return@mapNotNull null
            val dx = (po.x - o.first) / o.third - (pv.x - v.first) / v.third
            val dy = (po.y - o.second) / o.third - (pv.y - v.second) / v.third
            a to (dx to dy)
        }.maxByOrNull { (_, d) -> d.first * d.first + d.second * d.second }
            ?.takeIf { (_, d) -> sqrt(d.first * d.first + d.second * d.second) > 0.35f }
    }
}
