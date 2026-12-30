// Pinta las escenas de la demostración (las de las capturas) a 600×800 para pasarlas por la revisión.
// Uso: PintarDemoKt <carpeta de salida>
import com.nocheconfy.argeus.ui.demo.Escenas
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

fun main(args: Array<String>) {
    val salida = File(args[0]).apply { mkdirs() }
    for (e in Escenas.Escena.entries) {
        val img = Escenas.pintar(e, 600, 800, 7)
        val bi = BufferedImage(img.ancho, img.alto, BufferedImage.TYPE_INT_RGB)
        bi.setRGB(0, 0, img.ancho, img.alto, img.pixeles, 0, img.ancho)
        ImageIO.write(bi, "png", File(salida, "${e.name.lowercase()}.png"))
    }
}
