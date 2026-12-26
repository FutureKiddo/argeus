package com.nocheconfy.iridia.ui.demo

import com.nocheconfy.iridia.logica.Imagen
import com.nocheconfy.iridia.logica.Recorte
import com.nocheconfy.iridia.logica.Vista
import kotlin.random.Random

/**
 * La cámara de prueba, para los emuladores que no tienen cámara (BlueStacks): las fotos de una carpeta hacen de «lo que
 * ve el móvil». La cámara mira una parte de la foto (3:4, como si estuvieras de pie delante de la escena) y se mueve con
 * una «mano» de mentira: cuando «Buscar foto» dice «Mueve el móvil a la derecha», la mano da un pasito a la derecha, con
 * algo de pulso, hasta que encaja. Así se prueba el encuadre automático con fotos de verdad, sin cámara.
 */
class CamaraPrueba(private val cargar: (Int) -> Imagen?, val cuantas: Int, val nombres: List<String> = emptyList()) {

    /** Hacia dónde mira la cámara: la foto, el centro y el ancho de lo que ve (en píxeles de la foto). */
    data class Mirada(val foto: Int, val cx: Float, val cy: Float, val ancho: Float) {
        val alto get() = ancho * 4f / 3f
    }

    private val hechas = HashMap<Int, Imagen>()

    fun foto(i: Int): Imagen? = synchronized(hechas) { hechas[i] } ?: cargar(i)?.also { img -> synchronized(hechas) { hechas[i] = img } }

    /**
     * El ancho que ve sin zoom: la mitad de la foto, de ancho y de alto. Así hay mundo alrededor para moverse y cualquier
     * encuadre que se vea sin zoom se puede centrar sin salirse de la foto (con más, la mano se quedaba en el borde
     * oyendo «mueve el móvil a la derecha» sin poder).
     */
    fun base(img: Imagen): Float = minOf(img.ancho * 0.5f, img.alto * 0.5f * 3f / 4f)

    /** Al empezar con una foto: sin zoom, un poco descentrada (como al levantar el móvil). */
    fun inicio(i: Int): Mirada? {
        val img = foto(i) ?: return null
        val az = Random(i * 7919 + 3)
        val m = Mirada(i, img.ancho / 2f + (az.nextFloat() - 0.5f) * img.ancho * 0.1f, img.alto / 2f + (az.nextFloat() - 0.5f) * img.alto * 0.06f, base(img))
        return limitar(m)
    }

    fun limitar(m: Mirada): Mirada {
        val img = foto(m.foto) ?: return m
        // de cerca, hasta ×3; de lejos, un paso atrás (algo más de lo que se ve sin zoom)
        val a = m.ancho.coerceIn(base(img) / 3f, minOf(img.ancho * 0.74f, img.alto * 0.98f * 3f / 4f).coerceAtLeast(base(img)))
        val h = a * 4f / 3f
        return m.copy(ancho = a, cx = m.cx.coerceIn(a / 2f, img.ancho - a / 2f), cy = m.cy.coerceIn(h / 2f, img.alto - h / 2f))
    }

    fun zoomDe(m: Mirada): Float = foto(m.foto)?.let { base(it) / m.ancho } ?: 1f

    fun conZoom(m: Mirada, z: Float): Mirada = foto(m.foto)?.let { limitar(m.copy(ancho = base(it) / z.coerceIn(1f, 3f))) } ?: m

    /** Lo que se ve, en 0..1 de la foto (para pintarlo en el visor). */
    fun recorte(m: Mirada): Recorte {
        val img = foto(m.foto) ?: return Recorte.TODO
        return Recorte((m.cx - m.ancho / 2f) / img.ancho, (m.cy - m.alto / 2f) / img.alto, m.ancho / img.ancho, m.alto / img.alto)
    }

    /** Lo que ve la cámara, reducido a 120 × 160 (con 2 × 2 muestras por píxel), para el análisis de la escena. */
    fun vista(m: Mirada): Vista? {
        val img = foto(m.foto) ?: return null
        val ow = 120; val oh = 160
        val out = IntArray(ow * oh)
        val x0 = m.cx - m.ancho / 2f; val y0 = m.cy - m.alto / 2f
        for (j in 0 until oh) for (i in 0 until ow) {
            var r = 0; var g = 0; var b = 0
            for (sj in 0..1) for (si in 0..1) {
                val x = (x0 + (i + 0.25f + si * 0.5f) / ow * m.ancho).toInt().coerceIn(0, img.ancho - 1)
                val y = (y0 + (j + 0.25f + sj * 0.5f) / oh * m.alto).toInt().coerceIn(0, img.alto - 1)
                val c = img.pixeles[y * img.ancho + x]
                r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF
            }
            out[j * ow + i] = (0xFF shl 24) or ((r / 4) shl 16) or ((g / 4) shl 8) or (b / 4)
        }
        return Vista.deArgb(out, ow, oh)
    }

    /** Las cajas de las caras de la foto entera (0..1 de la foto) pasadas a lo que se ve ahora; fuera las que no se ven. */
    fun enMirada(m: Mirada, cajas: List<Recorte>): List<Recorte> {
        val v = recorte(m)
        return cajas.mapNotNull { c ->
            val r = Recorte((c.x - v.x) / v.ancho, (c.y - v.y) / v.alto, c.ancho / v.ancho, c.alto / v.alto)
            r.takeIf { it.centroX in 0f..1f && it.centroY in 0f..1f }
        }
    }

    /** Lo que haría una persona con el consejo de «Buscar foto»: un pasito en esa dirección, con un poco de pulso. */
    fun paso(m: Mirada, consejo: String, az: Random): Mirada {
        val img = foto(m.foto) ?: return m
        val p = img.ancho * 0.012f
        var n = m
        when {
            "derecha" in consejo -> n = n.copy(cx = n.cx + p)
            "izquierda" in consejo -> n = n.copy(cx = n.cx - p)
            "Baja" in consejo -> n = n.copy(cy = n.cy + p)
            "Sube" in consejo -> n = n.copy(cy = n.cy - p)
            "zoom ×" in consejo || "Acércate" in consejo -> n = n.copy(ancho = n.ancho / 1.04f)
            "Quita" in consejo || "Aléjate" in consejo -> n = n.copy(ancho = n.ancho * 1.04f)
        }
        n = n.copy(cx = n.cx + (az.nextFloat() - 0.5f) * img.ancho * 0.004f, cy = n.cy + (az.nextFloat() - 0.5f) * img.ancho * 0.004f)
        return limitar(n)
    }
}
