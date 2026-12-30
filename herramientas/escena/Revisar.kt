// Herramienta de revisión del encuadre inteligente (no va en la app): pasa el «ojo» de Argeus por una carpeta de
// fotos y pinta lo que ve. Uso: java -cp ... RevisarKt <carpeta de fotos> <carpeta de salida> [anotaciones.txt]
// Las anotaciones (opcionales) simulan lo que verían los detectores del móvil (caras y personas), una por línea:
//   p64.jpg cara 0.42 0.18 0.2 0.16 0.3      (archivo tipo x y ancho alto [mirada])
import com.nocheconfy.argeus.logica.*
import java.awt.BasicStroke
import java.awt.Color as AwtColor
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.roundToInt

private val COLORES = listOf(AwtColor(0xC3, 0xA6, 0xFF), AwtColor(0x6E, 0xD2, 0xDC), AwtColor(0xFF, 0xB0, 0x70))

fun main(args: Array<String>) {
    val entrada = File(args[0])
    val salida = File(args[1]).apply { mkdirs() }
    val anotaciones = args.getOrNull(2)?.let { File(it) }?.takeIf { it.exists() }?.readLines().orEmpty()
        .mapNotNull { l -> l.trim().split(Regex("\\s+")).takeIf { it.size >= 6 && !l.startsWith("#") } }
        .groupBy({ it[0] }, { p ->
            val tipo = when (p[1]) { "cara" -> Sujeto.Tipo.CARA; "persona" -> Sujeto.Tipo.PERSONA; else -> Sujeto.Tipo.OBJETO }
            Sujeto(tipo, Recorte(p[2].toFloat(), p[3].toFloat(), p[4].toFloat(), p[5].toFloat()), mirada = p.getOrNull(6)?.toFloat() ?: 0f)
        })
    val informe = StringBuilder()
    val fotos = entrada.listFiles { f -> f.extension.lowercase() in setOf("jpg", "jpeg", "png") }!!.sortedBy { it.name }
    for (f in fotos) {
        val bi = ImageIO.read(f) ?: continue
        val w = bi.width; val h = bi.height
        val px = IntArray(w * h); bi.getRGB(0, 0, w, h, px, 0, w)
        val img = Imagen(w, h, IntArray(w * h) { px[it] or (0xFF shl 24) })
        val t0 = System.nanoTime()
        val vista = Vista.deImagen(img, 160)
        val sujetos = anotaciones[f.name].orEmpty()
        val l = Ojo.leer(vista, sujetos)
        val cand = Compositor.candidatos(l, Proporcion.P3_4, w, h, zoomMaximo = 3f)
        val ahora = Compositor.notaActual(l, Proporcion.P3_4, w, h)
        val ms = (System.nanoTime() - t0) / 1e6
        // diagnóstico: el punto de la foto hacia el que apuntan más bordes
        val diag = run {
            val yb = Mates.desenfocar(vista.y, vista.ancho, vista.alto, 1, 1)
            val (mg, an) = Ojo.sobel(yb, vista.ancho, vista.alto)
            val b = Ojo.BordesFuertes(mg, an, vista.ancho, vista.alto)
            var mejor = Triple(0f, 0f, -1f)
            for (j in 0..24) for (i in 0..24) { val x = -0.1f + 1.2f * i / 24; val y = -0.1f + 1.2f * j / 24; val c = b.convergencia(x, y); if (c > mejor.third) mejor = Triple(x, y, c) }
            "max=%.2f,%.2f/%.2f".format(mejor.first, mejor.second, mejor.third)
        }
        informe.append("${f.name}\t${l.tipo.nombre}\tahora $ahora\t" + cand.joinToString("\t") { "${it.nota} ${it.regla.nombre} ×${"%.1f".format(it.zoom)}" } +
            "\thz=${l.horizonte?.let { "%.2f/%.0f°/%.2f".format(it.y, it.angulo, it.fuerza) }}\tfuga=${l.fuga?.let { "%.2f,%.2f/%.2f(%d)a%.2f".format(it.x, it.y, it.fuerza, it.lineas, it.apoyo) }}" +
            "\t$diag\tsim=${l.simetria?.let { "%.2f/%.2f".format(it.first, it.second) }}\tmanchas=${l.manchas.take(3).joinToString { "%.2f".format(it.peso) }}\t${"%.0f".format(ms)} ms\n")

        // la foto con lo que ve, y al lado el mapa de atención
        val esc = 2
        val out = BufferedImage(w * 2, h + 70, BufferedImage.TYPE_INT_RGB)
        val g = out.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.drawImage(bi, 0, 0, null)
        // atención en calor
        val mapa = BufferedImage(vista.ancho, vista.alto, BufferedImage.TYPE_INT_RGB)
        for (j in 0 until vista.alto) for (i in 0 until vista.ancho) {
            val a = l.atencion[j * vista.ancho + i]
            val b = l.bordes[j * vista.ancho + i]
            mapa.setRGB(i, j, AwtColor((a * 255).toInt().coerceIn(0, 255), (b * 120).toInt().coerceIn(0, 255), ((1 - a) * 90).toInt().coerceIn(0, 255)).rgb)
        }
        g.drawImage(mapa, w, 0, w, h, null)
        g.stroke = BasicStroke(2f)
        g.color = AwtColor(255, 255, 255, 160)
        for (m in l.manchas.take(4)) g.drawRect(w + (m.caja.x * w).toInt(), (m.caja.y * h).toInt(), (m.caja.ancho * w).toInt(), (m.caja.alto * h).toInt())
        for (s in sujetos) { g.color = AwtColor.GREEN; g.drawRect((s.caja.x * w).toInt(), (s.caja.y * h).toInt(), (s.caja.ancho * w).toInt(), (s.caja.alto * h).toInt()) }
        // líneas fuertes (finas), horizonte (amarillo), fuga (rojo), simetría (cian)
        g.stroke = BasicStroke(1f); g.color = AwtColor(255, 255, 255, 110)
        for (li in l.lineas) g.drawLine(w + (li.x0 * w).toInt(), (li.y0 * h).toInt(), w + (li.x1 * w).toInt(), (li.y1 * h).toInt())
        l.horizonte?.let { hz ->
            g.stroke = BasicStroke(3f); g.color = AwtColor.YELLOW
            val t = Math.tan(Math.toRadians(hz.angulo.toDouble()))
            g.drawLine(0, ((hz.y - 0.5 * t * w / h) * h).toInt(), w, ((hz.y + 0.5 * t * w / h) * h).toInt())
        }
        l.fuga?.let { fu -> g.stroke = BasicStroke(3f); g.color = AwtColor.RED; g.drawOval((fu.x * w).toInt() - 12, (fu.y * h).toInt() - 12, 24, 24) }
        l.simetria?.let { s -> g.stroke = BasicStroke(2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, floatArrayOf(8f, 6f), 0f); g.color = AwtColor.CYAN; g.drawLine((s.first * w).toInt(), 0, (s.first * w).toInt(), h) }
        g.font = Font("SansSerif", Font.BOLD, 16)
        for ((k, c) in cand.withIndex()) {
            g.color = COLORES[k % 3]; g.stroke = BasicStroke(if (k == 0) 4f else 2.5f)
            val r = c.recorte
            g.drawRect((r.x * w).roundToInt(), (r.y * h).roundToInt(), (r.ancho * w).roundToInt(), (r.alto * h).roundToInt())
            g.drawString("${k + 1}", (r.x * w).roundToInt() + 6, (r.y * h).roundToInt() + 20)
        }
        g.color = AwtColor.BLACK; g.fillRect(0, h, w * 2, 70)
        g.font = Font("SansSerif", Font.PLAIN, 13)
        g.color = AwtColor.WHITE
        g.drawString("${f.name} · ${l.tipo.nombre} · ahora $ahora · ${"%.0f".format(ms)} ms", 6, h + 18)
        for ((k, c) in cand.withIndex()) { g.color = COLORES[k % 3]; g.drawString("${k + 1}) ${c.nota} ${c.regla.nombre}: ${c.motivo} ×${"%.1f".format(c.zoom)}", 6, h + 36 + k * 16) }
        g.dispose()
        ImageIO.write(out, "png", File(salida, f.nameWithoutExtension + ".png"))
    }
    File(salida, "informe.txt").writeText(informe.toString())
    print(informe)
}
