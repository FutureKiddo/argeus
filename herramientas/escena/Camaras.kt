// Pasa unas fotos libres por cada cámara (look + efectos + marco, como la exportación) y hace una hoja para mirarlas.
// Uso: CamarasKt <carpeta de fotos> <hoja.png> <id1,id2,...> <foto1,foto2,...>

import com.nocheconfy.iridia.logica.*
import java.awt.BasicStroke
import java.awt.Font
import java.awt.RenderingHints
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import java.awt.Color as AwtColor

private fun aImagen(bi: BufferedImage): Imagen {
    val px = IntArray(bi.width * bi.height); bi.getRGB(0, 0, bi.width, bi.height, px, 0, bi.width)
    return Imagen(bi.width, bi.height, IntArray(px.size) { px[it] or (0xFF shl 24) })
}

private fun aBuffered(img: Imagen): BufferedImage {
    val bi = BufferedImage(img.ancho, img.alto, BufferedImage.TYPE_INT_RGB)
    bi.setRGB(0, 0, img.ancho, img.alto, img.pixeles, 0, img.ancho)
    return bi
}

/** Como Revelar.enMarco, pero con AWT. */
private fun enMarco(foto: BufferedImage, marco: Marco): BufferedImage {
    val m = Maquetador.maquetar(foto.width, foto.height, marco, DatosToma(momento = java.time.LocalDateTime.of(2026, 12, 25, 19, 40, 12)))
    val out = BufferedImage(m.ancho, m.alto, BufferedImage.TYPE_INT_RGB)
    val g = out.createGraphics()
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
    g.color = AwtColor(m.fondo); g.fillRect(0, 0, m.ancho, m.alto)
    g.drawImage(foto, m.foto[0], m.foto[1], m.foto[2], m.foto[3], null)
    m.contorno?.let { pts ->
        val p = Path2D.Float(Path2D.WIND_EVEN_ODD)
        p.moveTo(0f, 0f); p.lineTo(m.ancho.toFloat(), 0f); p.lineTo(m.ancho.toFloat(), m.alto.toFloat()); p.lineTo(0f, m.alto.toFloat()); p.closePath()
        p.moveTo(pts[0].first * m.ancho, pts[0].second * m.alto)
        for (q in pts.drop(1)) p.lineTo(q.first * m.ancho, q.second * m.alto)
        p.closePath()
        g.color = AwtColor(m.fondo); g.fill(p)
    }
    val corto = minOf(m.ancho, m.alto)
    for (t in m.textos) {
        g.font = Font(if (t.estilo == TextoMarco.Estilo.NORMAL || t.estilo == TextoMarco.Estilo.NEGRITA) "SansSerif" else "Monospaced", Font.BOLD, (corto * t.tamano).toInt())
        val ancho = g.fontMetrics.stringWidth(t.texto)
        val x = when (t.alinear) { TextoMarco.Alinear.IZQUIERDA -> t.x * m.ancho; TextoMarco.Alinear.CENTRO -> t.x * m.ancho - ancho / 2; TextoMarco.Alinear.DERECHA -> t.x * m.ancho - ancho }
        if (t.estilo == TextoMarco.Estilo.PANTALLA) { g.color = AwtColor(0, 0, 0, 200); g.drawString(t.texto, x + corto * 0.002f, t.y * m.alto + corto * 0.002f) }
        g.color = AwtColor(t.color); g.drawString(t.texto, x, t.y * m.alto)
    }
    return out
}

fun main(args: Array<String>) {
    val carpeta = File(args[0])
    val ids = args[2].split(',')
    val fotos = args[3].split(',')
    val celda = args.getOrNull(4)?.toInt() ?: 300
    val alto = celda * 22 / 15
    val hoja = BufferedImage(celda * (fotos.size + 0), alto * ids.size, BufferedImage.TYPE_INT_RGB)
    val g = hoja.createGraphics()
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
    for ((fila, id) in ids.withIndex()) {
        val peli = Pelicula.porId(id)
        for ((col, nombre) in fotos.withIndex()) {
            val bi = ImageIO.read(File(carpeta, nombre)) ?: continue
            val t0 = System.nanoTime()
            val img = aImagen(bi)
            val r = Revelado(pelicula = id, marco = peli.marco ?: Marco.Ninguno)
            var revelada = aBuffered(r.revelar(img))
            peli.ladoMaximo?.let { lm ->
                val lado = maxOf(revelada.width, revelada.height)
                if (lado > lm) {
                    val k = lm.toFloat() / lado
                    val p = BufferedImage((revelada.width * k).toInt(), (revelada.height * k).toInt(), BufferedImage.TYPE_INT_RGB)
                    p.createGraphics().apply { setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR); drawImage(revelada, 0, 0, p.width, p.height, null) }
                    revelada = p
                }
            }
            val final = enMarco(revelada, r.marco)
            val ms = (System.nanoTime() - t0) / 1e6
            // cabe en la celda
            val k = minOf(celda.toFloat() / final.width, (alto - 24f) / final.height)
            val w = (final.width * k).toInt(); val h = (final.height * k).toInt()
            g.drawImage(final, col * celda + (celda - w) / 2, fila * alto, w, h, null)
            g.color = AwtColor.WHITE; g.font = Font("SansSerif", Font.PLAIN, 13)
            g.drawString("${peli.nombre} · ${"%.0f".format(ms)} ms", col * celda + 6, fila * alto + alto - 8)
        }
    }
    ImageIO.write(hoja, "png", File(args[1]))
    println("hoja ${hoja.width}×${hoja.height}")
}
