package com.nocheconfy.iridia

import com.nocheconfy.iridia.logica.Collage
import com.nocheconfy.iridia.logica.Color
import com.nocheconfy.iridia.logica.Efectos
import com.nocheconfy.iridia.logica.FormatoCollage
import com.nocheconfy.iridia.logica.Imagen
import com.nocheconfy.iridia.logica.Json
import com.nocheconfy.iridia.logica.Marco
import com.nocheconfy.iridia.logica.Pelicula
import com.nocheconfy.iridia.logica.Plantilla
import com.nocheconfy.iridia.logica.Revelado
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

/** Los collages (cada plantilla con cada número de fotos y cada forma), las cámaras de antes y los efectos nuevos. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CollageYCamarasTest {

    private fun ids(n: Int) = (1..n).map { "f$it" }
    private val eps = 1e-4f

    // ------------------------------------------------------------------ collage

    @Test fun cadaPlantillaPoneCadaFotoYCabeEnElLienzo() {
        for (p in Plantilla.entries) for (n in p.minimo..p.maximo) for (f in FormatoCollage.entries) for (v in 0..3) for (e in listOf(0f, 0.02f, Collage.MAX_ESPACIO)) {
            val c = Collage(ids(n), p, f, espacio = e, variante = v)
            val hs = c.huecos()
            val caso = "$p n=$n $f v=$v e=$e"
            // cada foto sale al menos una vez (el fotomatón, dos: dos tiras iguales)
            assertEquals(caso, (0 until n).toSet(), hs.map { it.foto }.toSet())
            if (p == Plantilla.FOTOMATON) assertEquals(caso, n * (if (f == FormatoCollage.HISTORIA) 1 else 2), hs.size) else assertEquals(caso, n, hs.size)
            for (h in hs) {
                assertTrue("$caso ancho ${h.ancho}", h.ancho > 0.05f && h.alto > 0.03f)
                assertTrue("$caso fuera: $h", h.x >= -eps && h.y >= -eps && h.derecha <= 1f + eps && h.abajo <= 1f + eps)
            }
        }
    }

    @Test fun laCuadriculaNoSeSolapaYRespetaElEspacio() {
        for (n in 2..9) for (f in FormatoCollage.entries) for (v in 0..3) {
            val e = 0.03f
            val c = Collage(ids(n), Plantilla.CUADRICULA, f, espacio = e, variante = v)
            val hs = c.huecos()
            for (i in hs.indices) for (j in i + 1 until hs.size) {
                val a = hs[i]
                val b = hs[j]
                val separadosX = a.derecha + e * 0.99f <= b.x || b.derecha + e * 0.99f <= a.x
                val separadosY = a.abajo + e * f.relacion * 0.99f <= b.y || b.abajo + e * f.relacion * 0.99f <= a.y
                assertTrue("n=$n $f v=$v: $a y $b se tocan", separadosX || separadosY)
            }
            // el espacio con el borde es el mismo que entre fotos
            assertEquals(e, hs.minOf { it.x }, 1e-4f)
            assertEquals(1f - e, hs.maxOf { it.derecha }, 1e-4f)
        }
    }

    @Test fun lasInstantaneasLlenanLosLienzosAltos() {
        for (f in FormatoCollage.entries) for (n in 2..6) for (v in 0..3) {
            val hs = Collage(ids(n), Plantilla.POLAROIDS, f, variante = v).huecos()
            val caso = "$f n=$n v=$v"
            // las tarjetas no se quedan pequeñas: al menos un tercio del ancho con pocas fotos
            if (n <= 4) assertTrue("$caso: ${hs.first().ancho}", hs.minOf { it.ancho } >= 0.36f)
            // y nunca se tapan más de un cuarto de la foto de otra
            // la foto de cada tarjeta, en fracciones del lienzo: (izquierda, arriba, derecha, abajo)
            fun foto(h: com.nocheconfy.iridia.logica.Hueco): FloatArray {
                val r = h.dentro()
                val x = h.x + r.x * h.ancho
                val y = h.y + r.y * h.alto
                return floatArrayOf(x, y, x + r.ancho * h.ancho, y + r.alto * h.alto)
            }
            for (i in hs.indices) for (j in i + 1 until hs.size) {
                val a = foto(hs[i])
                val b = foto(hs[j])
                val ancho = minOf(a[2], b[2]) - maxOf(a[0], b[0])
                val alto = minOf(a[3], b[3]) - maxOf(a[1], b[1])
                if (ancho > 0 && alto > 0) {
                    val tapado = ancho * alto / minOf((a[2] - a[0]) * (a[3] - a[1]), (b[2] - b[0]) * (b[3] - b[1]))
                    assertTrue("$caso: ${hs[i].foto} y ${hs[j].foto} se tapan $tapado", tapado < 0.25f)
                }
            }
            // ni una franja vacía de más de un tercio del lienzo en medio
            val ys = hs.flatMap { listOf(it.y to it.abajo) }.sortedBy { it.first }
            var hasta = ys.first().second
            for ((a, b) in ys.drop(1)) {
                assertTrue("$caso: franja vacía ${a - hasta}", a - hasta < 0.12f)
                hasta = maxOf(hasta, b)
            }
        }
    }

    @Test fun laVarianteCambiaLaColocacionPeroNoLasFotos() {
        val a = Collage(ids(5), Plantilla.CUADRICULA)
        val b = a.copy(variante = 2)
        assertNotEquals(a.huecos(), b.huecos())
        assertEquals(a.huecos().map { it.foto }.toSet(), b.huecos().map { it.foto }.toSet())
        val r = Collage(ids(4), Plantilla.REVISTA)
        assertNotEquals("revista: la grande arriba o a la izquierda", r.huecos(), r.copy(variante = 1).huecos())
        val p = Collage(ids(4), Plantilla.POLAROIDS)
        assertNotEquals("las instantáneas se barajan", p.huecos(), p.copy(variante = 1).huecos())
        assertTrue(p.huecos().all { it.instantanea && abs(it.giro) <= 7.01f })
    }

    @Test fun cambiarDeSitioYPlantillasQueNoAdmiten() {
        val c = Collage(ids(4))
        assertEquals(listOf("f3", "f2", "f1", "f4"), c.cambiar(0, 2).fotos)
        assertEquals(c, c.cambiar(1, 1))
        assertEquals(c, c.cambiar(0, 9))
        // 7 fotos no caben en el fotomatón: vuelve a la cuadrícula
        assertEquals(Plantilla.CUADRICULA, Collage(ids(7), Plantilla.FOTOMATON).valida().plantilla)
        assertEquals(Plantilla.FOTOMATON, Collage(ids(3), Plantilla.FOTOMATON).valida().plantilla)
        assertFalse(Plantilla.REVISTA.admite(6))
    }

    @Test fun textosDeRevistaYFotomaton() {
        val r = Collage(ids(3), Plantilla.REVISTA, titulo = "Diciembre", subtitulo = "23 dic 2026")
        assertEquals(listOf("Diciembre", "23 dic 2026"), r.textos().map { it.texto })
        // la cabecera va por encima de la primera foto
        assertTrue(r.textos().first().y < r.huecos().minOf { it.y })
        val f = Collage(ids(3), Plantilla.FOTOMATON, subtitulo = "23 dic 2026")
        assertEquals("una fecha por tira", 2, f.textos().size)
        assertTrue(f.textos().all { t -> t.y > f.huecos().maxOf { it.abajo } })
        assertTrue(Collage(ids(3), Plantilla.CUADRICULA, titulo = "x").textos().isEmpty())
        assertTrue(Collage(ids(2), fondo = Color.rgb(250, 250, 247)).fondoClaro)
        assertFalse(Collage(ids(2)).fondoClaro)
    }

    @Test fun formatosEnPixeles() {
        assertEquals(2160 to 2160, FormatoCollage.CUADRADO.pixeles())
        assertEquals(2160 to 2700, FormatoCollage.RETRATO.pixeles())
        assertEquals(2160 to 3840, FormatoCollage.HISTORIA.pixeles())
    }

    // ------------------------------------------------------------------ cámaras de antes

    @Test fun lasCamarasSonSuyasYSeEncuentran() {
        val todas = Pelicula.TODAS + Pelicula.CAMARAS
        assertEquals("ids sin repetir", todas.size, todas.map { it.id }.toSet().size)
        assertTrue(Pelicula.CAMARAS.size >= 10)
        for (c in Pelicula.CAMARAS) {
            assertTrue(c.esCamara)
            assertEquals(c, Pelicula.porId(c.id))
            assertTrue("${c.id} tiene ficha", !c.ficha.isNullOrBlank())
            assertFalse("${c.id} cambia algo", c.efectos.nada && c.ajustes == com.nocheconfy.iridia.logica.Ajustes())
        }
        assertTrue(Pelicula.TODAS.none { it.esCamara })
        // las digitales tienen pocos megapíxeles de verdad y casi todas, sensor CCD
        assertTrue(Pelicula.CAMARAS.count { it.ladoMaximo != null } >= 5)
        assertTrue(Pelicula.CAMARAS.count { it.efectos.ccd > 0f } >= 5)
        assertEquals(Marco.Fecha, Pelicula.porId("agata").marco)
        assertTrue(Pelicula.porId("perla").marco is Marco.Instantanea)
    }

    @Test fun cadaCamaraRevelaDistintoYIgualDosVeces() {
        val img = escena(60, 80)
        val vistas = HashSet<Int>()
        for (c in Pelicula.CAMARAS) {
            val r = Revelado(pelicula = c.id)
            val a = r.revelar(img)
            val b = r.revelar(img)
            assertTrue("${c.id} siempre igual", a.pixeles.contentEquals(b.pixeles))
            assertFalse("${c.id} cambia la foto", a.pixeles.contentEquals(img.pixeles))
            vistas += a.pixeles.contentHashCode()
        }
        assertEquals("cada cámara se ve distinta", Pelicula.CAMARAS.size, vistas.size)
    }

    // ------------------------------------------------------------------ efectos nuevos

    @Test fun losEfectosNuevosHacenLoQueDicen() {
        val img = escena(120, 160)
        val nada = Efectos().aplicar(img)
        assertTrue(nada.pixeles.contentEquals(img.pixeles))
        // flash: el centro más claro que antes, las esquinas más oscuras
        val f = Efectos(destello = 1f).aplicar(img)
        assertTrue(luz(f, 60, 70) > luz(img, 60, 70))
        assertTrue(luz(f, 2, 2) < luz(img, 2, 2))
        // aberración: en el centro casi nada, en el borde rojo y azul se separan
        val a = Efectos(aberracion = 1f).aplicar(barras(200, 200))
        assertEquals(Color.r(barras(200, 200).pixeles[100 * 200 + 100]), Color.r(a.pixeles[100 * 200 + 100]))
        assertNotEquals("en el borde el rojo y el azul se separan", 0, Color.r(a.pixeles[100 * 200 + 197]) - Color.b(a.pixeles[100 * 200 + 197]))
        // CCD: ruido de color en las sombras y la misma foto dos veces sale igual
        val c1 = Efectos(ccd = 1f).aplicar(img)
        assertTrue(c1.pixeles.contentEquals(Efectos(ccd = 1f).aplicar(img).pixeles))
        assertFalse(c1.pixeles.contentEquals(img.pixeles))
        // bruma: aclara alrededor de las luces
        val br = Efectos(bruma = 1f).aplicar(img)
        assertTrue(media(br) > media(img))
        // la intensidad 0 lo apaga todo
        assertTrue(Efectos(ccd = 1f, destello = 1f, aberracion = 1f, bruma = 1f).por(0f).nada)
    }

    @Test fun losEfectosNuevosSeGuardanYLasFotosViejasSiguenAbriendo() {
        val e = Efectos(grano = 0.2f, aberracion = 0.3f, ccd = 0.7f, destello = 0.5f, bruma = 0.4f)
        assertEquals(e, Json.efectos(Json.efectos(e)))
        val viejo = org.json.JSONObject("""{"grano":0.3,"tamanoGrano":1.2,"granoColor":0.15,"halacion":0,"fugas":0,"polvo":0,"vineta":0.2,"semilla":7}""")
        val leido = Json.efectos(viejo)
        assertEquals(0f, leido.ccd); assertEquals(0f, leido.bruma); assertEquals(0.3f, leido.grano)
        val r = Revelado(pelicula = "agata", marco = Marco.Fecha)
        assertEquals(r, Json.revelado(Json.revelado(r)))
    }

    // ------------------------------------------------------------------ ayudas

    private fun escena(w: Int, h: Int) = Imagen(w, h).also { img ->
        for (y in 0 until h) for (x in 0 until w) {
            val cielo = y < h / 3
            val cara = (x - w / 2) * (x - w / 2) + (y - h / 2) * (y - h / 2) < (w / 6) * (w / 6)
            img.pixeles[y * w + x] = when {
                cara -> Color.rgb(225, 180, 150)
                cielo -> Color.rgb(120, 170, 230)
                else -> Color.rgb(40 + x % 30, 60, 50 + y % 20)
            }
        }
    }

    private fun barras(w: Int, h: Int) = Imagen(w, h).also { img ->
        for (y in 0 until h) for (x in 0 until w) img.pixeles[y * w + x] = if ((x / 6) % 2 == 0) Color.rgb(240, 240, 240) else Color.rgb(20, 20, 20)
    }

    private fun luz(i: Imagen, x: Int, y: Int) = Color.luma(i.pixeles[y * i.ancho + x])
    private fun media(i: Imagen) = i.pixeles.map { Color.luma(it) }.average()
}
