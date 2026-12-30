package com.nocheconfy.argeus.ui.demo

import com.nocheconfy.argeus.logica.Articulacion
import com.nocheconfy.argeus.logica.Esqueleto
import com.nocheconfy.argeus.logica.Guia
import com.nocheconfy.argeus.logica.PuntoCuerpo
import kotlin.math.cos
import kotlin.math.sin

/*
 * Posturas de alambre SOLO para la demostración y las pruebas: la app de verdad no trae poses de serie
 * (las guías son siempre fotos de tu galería). Sirven para pintar guías de ejemplo sin fotos de nadie.
 */

/** Una pose del catálogo: su nombre, para cuántos, un consejo y los cuerpos (calculados de ángulos, ver [Cuerpo]). */
data class Pose(val id: String, val nombre: String, val categoria: Categoria, val consejo: String, val cuerpos: List<Esqueleto>) {
    enum class Categoria(val nombre: String) { SOLO("Tú solo"), SENTADO("Sentado"), PAREJA("En pareja"), GRUPO("En grupo"), SELFI("Selfi") }
}

/**
 * Un cuerpo de alambre para crear poses con ángulos (en grados, 0 = hacia abajo, positivo = hacia fuera del cuerpo /
 * hacia delante) en vez de escribir 17 coordenadas a mano. Las medidas son proporciones de una persona media.
 */
data class Cuerpo(
    val inclinacion: Float = 0f,
    val cabeza: Float = 0f,
    val brazoIzq: Float = 10f, val codoIzq: Float = 0f,
    val brazoDer: Float = 10f, val codoDer: Float = 0f,
    val piernaIzq: Float = 4f, val rodillaIzq: Float = 0f,
    val piernaDer: Float = 4f, val rodillaDer: Float = 0f,
    /** Girado hacia un lado (0 = de frente, 1 = de perfil): estrecha hombros y caderas. */
    val perfil: Float = 0f,
    /** Sentado: muslos horizontales hacia delante. */
    val sentado: Boolean = false,
) {
    /** Las articulaciones de este cuerpo centrado en (cx, cy) = caderas, con alto total ≈ [alto] (0..1 de la imagen). */
    fun esqueleto(cx: Float, cy: Float, alto: Float, relacion: Float = 0.75f): Esqueleto {
        val u = alto / 7.5f // la «cabeza» como unidad: una persona mide unas 7,5 cabezas
        val ax = 1f / relacion // en una foto vertical, 1 de ancho vale menos que 1 de alto
        val p = mutableMapOf<Articulacion, PuntoCuerpo>()
        fun pon(a: Articulacion, x: Float, y: Float) {
            p[a] = PuntoCuerpo(cx + x * u * ax, cy + y * u)
        }
        val estrecho = 1f - perfil * 0.65f
        val inc = Math.toRadians(inclinacion.toDouble()).toFloat()
        // torso: de las caderas a los hombros (2,8 cabezas), inclinado
        val hx = sin(inc) * 2.8f
        val hy = -cos(inc) * 2.8f
        val medioHombro = 0.95f * estrecho
        val medioCadera = 0.7f * estrecho
        pon(Articulacion.CADERA_IZQ, medioCadera, 0f)
        pon(Articulacion.CADERA_DER, -medioCadera, 0f)
        pon(Articulacion.HOMBRO_IZQ, hx + medioHombro, hy)
        pon(Articulacion.HOMBRO_DER, hx - medioHombro, hy)
        // cabeza
        val ca = Math.toRadians((inclinacion + cabeza).toDouble()).toFloat()
        val nx = hx + sin(ca) * 1.15f
        val ny = hy - cos(ca) * 1.15f
        pon(Articulacion.NARIZ, nx, ny)
        pon(Articulacion.OJO_IZQ, nx + 0.22f * estrecho, ny - 0.18f)
        pon(Articulacion.OJO_DER, nx - 0.22f * estrecho, ny - 0.18f)
        pon(Articulacion.OREJA_IZQ, nx + 0.45f * estrecho, ny - 0.05f)
        pon(Articulacion.OREJA_DER, nx - 0.45f * estrecho, ny - 0.05f)
        // brazos: hombro → codo (1,5) → muñeca (1,3); el ángulo se abre hacia fuera de cada lado
        fun brazo(lado: Float, angulo: Float, codo: Float, h: Articulacion, c: Articulacion, m: Articulacion) {
            val hp = p[h]!!
            val a1 = Math.toRadians(angulo.toDouble()).toFloat()
            val ex = (hp.x - cx) / (u * ax) + lado * sin(a1) * 1.5f
            val ey = (hp.y - cy) / u + cos(a1) * 1.5f
            pon(c, ex, ey)
            val a2 = Math.toRadians((angulo + codo).toDouble()).toFloat()
            pon(m, ex + lado * sin(a2) * 1.3f, ey + cos(a2) * 1.3f)
        }
        brazo(1f, brazoIzq, codoIzq, Articulacion.HOMBRO_IZQ, Articulacion.CODO_IZQ, Articulacion.MUNECA_IZQ)
        brazo(-1f, brazoDer, codoDer, Articulacion.HOMBRO_DER, Articulacion.CODO_DER, Articulacion.MUNECA_DER)
        // piernas: cadera → rodilla (1,9) → tobillo (1,8)
        fun pierna(lado: Float, angulo: Float, rodilla: Float, cad: Articulacion, rod: Articulacion, tob: Articulacion) {
            val cp = p[cad]!!
            val bx = (cp.x - cx) / (u * ax)
            if (sentado) {
                // muslo hacia delante (en la foto, se acorta y baja poco); espinilla hacia abajo
                pon(rod, bx + lado * sin(Math.toRadians(angulo.toDouble()).toFloat()) * 0.6f, 0.55f)
                val r = p[rod]!!
                pon(tob, (r.x - cx) / (u * ax) + lado * sin(Math.toRadians(rodilla.toDouble()).toFloat()) * 0.4f, 0.55f + 1.8f)
                return
            }
            val a1 = Math.toRadians(angulo.toDouble()).toFloat()
            val kx = bx + lado * sin(a1) * 1.9f
            val ky = cos(a1) * 1.9f
            pon(rod, kx, ky)
            val a2 = Math.toRadians((angulo + rodilla).toDouble()).toFloat()
            pon(tob, kx + lado * sin(a2) * 1.8f, ky + cos(a2) * 1.8f)
        }
        pierna(1f, piernaIzq, rodillaIzq, Articulacion.CADERA_IZQ, Articulacion.RODILLA_IZQ, Articulacion.TOBILLO_IZQ)
        pierna(-1f, piernaDer, rodillaDer, Articulacion.CADERA_DER, Articulacion.RODILLA_DER, Articulacion.TOBILLO_DER)
        return Esqueleto(p)
    }
}

/** Posturas de ejemplo (hechas con [Cuerpo]) para la demo y las pruebas. */
object Poses {
    private fun solo(id: String, nombre: String, cat: Pose.Categoria, consejo: String, c: Cuerpo, x: Float = 0.5f) =
        Pose(id, nombre, cat, consejo, listOf(c.esqueleto(x, 0.58f, 0.78f)))

    private fun dos(id: String, nombre: String, consejo: String, a: Cuerpo, b: Cuerpo, separacion: Float = 0.22f) =
        Pose(id, nombre, Pose.Categoria.PAREJA, consejo, listOf(a.esqueleto(0.5f - separacion / 2, 0.58f, 0.76f), b.esqueleto(0.5f + separacion / 2, 0.58f, 0.72f)))

    val TODAS: List<Pose> = listOf(
        solo("de-pie", "De pie, tranquilo", Pose.Categoria.SOLO, "Peso en una pierna y los hombros sueltos.", Cuerpo(piernaIzq = 2f, piernaDer = 10f, rodillaDer = 12f)),
        solo("bolsillos", "Manos en los bolsillos", Pose.Categoria.SOLO, "Mete solo los pulgares si quieres que se vean las manos.", Cuerpo(brazoIzq = 20f, codoIzq = -45f, brazoDer = 20f, codoDer = -45f)),
        solo("brazos-cruzados", "Brazos cruzados", Pose.Categoria.SOLO, "Sin apretar: que no parezca que tienes frío.", Cuerpo(brazoIzq = 15f, codoIzq = -110f, brazoDer = 15f, codoDer = -110f)),
        solo("pared", "Apoyado en la pared", Pose.Categoria.SOLO, "Un hombro en la pared y cruza un pie por delante.", Cuerpo(inclinacion = 8f, piernaIzq = -8f, piernaDer = 14f, perfil = 0.3f)),
        solo("pelo", "Mano al pelo", Pose.Categoria.SOLO, "Lleva la mano al pelo despacio y dispara a mitad.", Cuerpo(brazoIzq = 150f, codoIzq = 110f, cabeza = -6f)),
        solo("caminando", "Caminando", Pose.Categoria.SOLO, "Camina hacia la cámara sin mirarla; usa la ráfaga.", Cuerpo(brazoIzq = -15f, brazoDer = 20f, piernaIzq = -15f, piernaDer = 18f, rodillaDer = 10f)),
        solo("mirar-atras", "Mirando atrás", Pose.Categoria.SOLO, "De espaldas, gira solo la cabeza hacia la cámara.", Cuerpo(perfil = 0.8f, cabeza = 15f)),
        solo("chaqueta", "Agarrando la chaqueta", Pose.Categoria.SOLO, "Una mano en la solapa, la otra suelta.", Cuerpo(brazoIzq = 5f, codoIzq = -150f, brazoDer = 8f)),
        solo("brazos-arriba", "Brazos arriba", Pose.Categoria.SOLO, "Estírate de verdad, como al despertarte.", Cuerpo(brazoIzq = 165f, brazoDer = 165f, cabeza = -10f)),
        solo("cintura", "Mano en la cintura", Pose.Categoria.SOLO, "Separa el codo del cuerpo para que se vea la cintura.", Cuerpo(brazoIzq = 45f, codoIzq = -100f, piernaDer = 10f)),
        solo("silla", "Sentado en una silla", Pose.Categoria.SENTADO, "Espalda recta y un poco hacia delante.", Cuerpo(sentado = true, brazoIzq = 15f, codoIzq = -60f, brazoDer = 15f, codoDer = -60f)),
        solo("escalon", "Sentado en un escalón", Pose.Categoria.SENTADO, "Codos en las rodillas y mira lejos.", Cuerpo(sentado = true, inclinacion = 15f, brazoIzq = 25f, codoIzq = -70f, brazoDer = 25f, codoDer = -70f, piernaIzq = 15f, piernaDer = 15f)),
        solo("suelo", "En el suelo, piernas cruzadas", Pose.Categoria.SENTADO, "Manos en las rodillas, hombros abajo.", Cuerpo(sentado = true, piernaIzq = 40f, rodillaIzq = -60f, piernaDer = 40f, rodillaDer = -60f, brazoIzq = 25f, brazoDer = 25f)),
        solo("barbilla", "Mano en la barbilla", Pose.Categoria.SENTADO, "Apoya la barbilla sin aplastarla.", Cuerpo(sentado = true, brazoIzq = 20f, codoIzq = -160f, cabeza = 5f)),
        solo("selfi-alto", "Selfi desde arriba", Pose.Categoria.SELFI, "Brazo estirado un poco por encima de los ojos.", Cuerpo(brazoDer = 150f, codoDer = 10f, cabeza = 8f)),
        solo("selfi-espejo", "Selfi en el espejo", Pose.Categoria.SELFI, "Móvil a la altura del pecho y cadera hacia un lado.", Cuerpo(brazoDer = 40f, codoDer = -120f, piernaIzq = 10f, inclinacion = -4f)),
        solo("selfi-perfil", "Selfi de medio lado", Pose.Categoria.SELFI, "Gira un poco la cara: el lado que más te guste.", Cuerpo(brazoIzq = 120f, codoIzq = 15f, perfil = 0.35f, cabeza = -8f)),
        dos("pareja-hombro", "Brazo por el hombro", "Juntaos de lado, la cabeza un poco hacia el otro.", Cuerpo(brazoIzq = 80f, codoIzq = 60f, cabeza = 6f), Cuerpo(cabeza = -6f)),
        dos("pareja-espaldas", "Espalda con espalda", "Brazos cruzados los dos y mirad a la cámara.", Cuerpo(perfil = 0.7f, brazoIzq = 15f, codoIzq = -110f, brazoDer = 15f, codoDer = -110f), Cuerpo(perfil = 0.7f, brazoIzq = 15f, codoIzq = -110f, brazoDer = 15f, codoDer = -110f), 0.2f),
        dos("pareja-caminando", "Caminando juntos", "De la mano y hablando entre vosotros: ráfaga.", Cuerpo(brazoIzq = 30f, piernaIzq = -14f, piernaDer = 16f), Cuerpo(brazoDer = 30f, piernaIzq = 16f, piernaDer = -14f)),
        dos("pareja-sentados", "Sentados juntos", "Hombro con hombro, rodillas hacia el mismo lado.", Cuerpo(sentado = true, inclinacion = -5f), Cuerpo(sentado = true, inclinacion = 5f), 0.2f),
        Pose(
            "grupo-fila", "En fila", Pose.Categoria.GRUPO, "Los más altos detrás o en los extremos; nadie tapado.",
            listOf(0.2f, 0.4f, 0.6f, 0.8f).mapIndexed { i, x -> Cuerpo(cabeza = if (i < 2) 5f else -5f, brazoIzq = 30f, brazoDer = 30f).esqueleto(x, 0.6f, 0.62f) },
        ),
        Pose(
            "grupo-v", "En uve", Pose.Categoria.GRUPO, "Uno delante en el centro y los demás abriéndose hacia atrás.",
            listOf(0.5f to 0.66f, 0.3f to 0.6f, 0.7f to 0.6f, 0.15f to 0.55f, 0.85f to 0.55f).map { (x, y) -> Cuerpo(brazoIzq = 20f, brazoDer = 20f).esqueleto(x, y, 0.55f) },
        ),
    )

    fun porId(id: String) = TODAS.firstOrNull { it.id == id }
}


/** Una guía de ejemplo a partir de una postura de alambre (demo y pruebas). */
fun Guia.Companion.dePose(p: Pose) = Guia("pose-" + p.id, nombre = p.nombre, modo = Guia.Modo.ESQUELETO, cuerpos = p.cuerpos)
