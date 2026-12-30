// Simula a alguien usando «Buscar foto» con fotos libres: la «cámara» ve una parte de la foto (3:4), busca, elige el
// primer encuadre y se mueve / hace zoom según lo que le dice Argeus, con un poco de pulso, hasta que encaja.
// Mide si llega, en cuántos fotogramas y si acaba viendo lo que se le propuso (solape con el encuadre de verdad).
// Uso: SimularKt <carpeta de fotos> <informe.txt>

import com.nocheconfy.argeus.logica.*
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

private class Mundo(val w: Int, val h: Int, val px: IntArray) {
    /** Lo que ve una cámara que mira el rectángulo (en píxeles del mundo), reducido a 120×160. */
    fun ver(cx: Double, cy: Double, vw: Double): Vista {
        val vh = vw * 4.0 / 3.0
        val ow = 120; val oh = 160
        val out = IntArray(ow * oh)
        for (j in 0 until oh) for (i in 0 until ow) {
            // media de 2×2 muestras por píxel
            var r = 0; var g = 0; var b = 0
            for (sj in 0..1) for (si in 0..1) {
                val x = (cx - vw / 2 + (i + 0.25 + si * 0.5) / ow * vw).toInt().coerceIn(0, w - 1)
                val y = (cy - vh / 2 + (j + 0.25 + sj * 0.5) / oh * vh).toInt().coerceIn(0, h - 1)
                val c = px[y * w + x]
                r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF
            }
            out[j * ow + i] = (0xFF shl 24) or ((r / 4) shl 16) or ((g / 4) shl 8) or (b / 4)
        }
        return Vista.deArgb(out, ow, oh)
    }
}

fun main(args: Array<String>) {
    val entrada = File(args[0])
    val informe = StringBuilder()
    var llegan = 0; var total = 0; var sumaPasos = 0; var sumaSolape = 0.0
    val fotos = entrada.listFiles { f -> f.extension.lowercase() in setOf("jpg", "jpeg", "png") }!!.sortedBy { it.name }
    for (f in fotos) {
        val bi = ImageIO.read(f) ?: continue
        val px = IntArray(bi.width * bi.height); bi.getRGB(0, 0, bi.width, bi.height, px, 0, bi.width)
        val mundo = Mundo(bi.width, bi.height, px)
        val az = Random(f.name.hashCode())
        // la cámara empieza viendo el 62 % del ancho (hay mundo alrededor para girar), un poco descentrada
        val base = mundo.w * 0.62
        var vw = base
        var cx = mundo.w / 2.0 + (az.nextDouble() - 0.5) * mundo.w * 0.12
        var cy = mundo.h / 2.0 + (az.nextDouble() - 0.5) * mundo.h * 0.08
        fun limitar() {
            val vh = vw * 4 / 3
            cx = cx.coerceIn(vw / 2, mundo.w - vw / 2); cy = cy.coerceIn(vh / 2, mundo.h - vh / 2)
        }
        limitar()
        val b = Buscador(Proporcion.P3_4, zoomMaximo = 3f)
        var t = 0L
        b.empezar(t, 1f)
        var res: Busqueda? = null
        while (res?.fase != Busqueda.Fase.ELIGE && t < 3000) { res = b.fotograma(mundo.ver(cx, cy, vw), emptyList(), (base / vw).toFloat(), t, 3000, 4000); t += 120 }
        val h = res?.hallazgos?.firstOrNull()
        total++
        if (h == null) { informe.append("${f.name}\tsin encuadres\n"); continue }
        // el encuadre propuesto, en píxeles del mundo
        val vh0 = vw * 4 / 3
        val objX = cx - vw / 2 + h.recorte.x * vw; val objY = cy - vh0 / 2 + h.recorte.y * vh0
        val objW = h.recorte.ancho * vw; val objH = h.recorte.alto * vh0
        b.elegir(0)
        var pasos = 0
        var ultimo = ""
        var encaja = false
        while (pasos < 160) {
            val z = (base / vw).toFloat()
            res = b.fotograma(mundo.ver(cx, cy, vw), emptyList(), z, t, 3000, 4000)
            t += 120; pasos++
            val e = res?.estado
            if (res?.fase == Busqueda.Fase.PERDIDO) { ultimo = "perdido"; break }
            if (e == null) continue
            ultimo = e.consejo
            if (e.encaja) { encaja = true; break }
            // lo que haría una persona: un pasito en la dirección que dice, con algo de pulso
            val paso = mundo.w * 0.012
            when {
                "derecha" in e.consejo -> cx += paso
                "izquierda" in e.consejo -> cx -= paso
                "Baja" in e.consejo -> cy += paso
                "Sube" in e.consejo -> cy -= paso
                "zoom" in e.consejo -> vw /= 1.04
                "Quita" in e.consejo -> vw = min(vw * 1.04, base)
                "Aléjate" in e.consejo -> vw = min(vw * 1.04, mundo.w * 0.74)
            }
            cx += (az.nextDouble() - 0.5) * mundo.w * 0.004
            cy += (az.nextDouble() - 0.5) * mundo.w * 0.004
            limitar()
        }
        // lo que ve al final contra lo propuesto
        val vh = vw * 4 / 3
        val ix = (min(cx + vw / 2, objX + objW) - max(cx - vw / 2, objX)).coerceAtLeast(0.0)
        val iy = (min(cy + vh / 2, objY + objH) - max(cy - vh / 2, objY)).coerceAtLeast(0.0)
        val inter = ix * iy
        val solape = inter / (vw * vh + objW * objH - inter)
        if (encaja) { llegan++; sumaPasos += pasos }
        sumaSolape += solape
        informe.append("${f.name}\t${if (encaja) "ENCAJA" else "no"}\t$pasos fotogramas\tsolape %.2f\t%s\t%d %s ×%.1f\tzoom final ×%.2f\n".format(solape, ultimo, h.nota, h.regla.nombre, h.zoom, base / vw))
    }
    informe.append("\nLlegan $llegan de $total; de media en ${if (llegan > 0) sumaPasos / llegan else 0} fotogramas; solape medio %.2f\n".format(sumaSolape / max(1, total)))
    File(args[1]).writeText(informe.toString())
    print(informe)
}
