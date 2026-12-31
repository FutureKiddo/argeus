package com.nocheconfy.argeus

import com.nocheconfy.argeus.logica.Articulacion
import com.nocheconfy.argeus.logica.Comparar
import com.nocheconfy.argeus.logica.Compositor
import com.nocheconfy.argeus.logica.Consejo
import com.nocheconfy.argeus.logica.Encaje
import com.nocheconfy.argeus.logica.Encuadrador
import com.nocheconfy.argeus.logica.Entrenador
import com.nocheconfy.argeus.logica.Esqueleto
import com.nocheconfy.argeus.logica.Fotograma
import com.nocheconfy.argeus.logica.FiltroGravedad
import com.nocheconfy.argeus.logica.Horizonte
import com.nocheconfy.argeus.logica.MarcoVisto
import com.nocheconfy.argeus.logica.NivelEnVivo
import com.nocheconfy.argeus.logica.Ojo
import com.nocheconfy.argeus.logica.Plano
import com.nocheconfy.argeus.logica.Proporcion
import com.nocheconfy.argeus.logica.Propuesta
import com.nocheconfy.argeus.logica.PuntoCuerpo
import com.nocheconfy.argeus.logica.Recorte
import com.nocheconfy.argeus.logica.Sujeto
import com.nocheconfy.argeus.logica.Vista
import com.nocheconfy.argeus.logica.girado
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Con el móvil en horizontal, con la de delante y en una tableta: ML Kit ve el mundo derecho, el encuadre mide el aire
 * sobre la cabeza arriba de verdad, los consejos hablan de tu derecha, el nivel no tiene zona muerta ni se queda
 * escondido al volver, y los ejes del sensor van con la pantalla.
 */
class HorizontalTest {
    private val g0 = 9.81f
    private val posturas = listOf(0, 90, 180, 270)

    private fun cerca(a: Float, b: Float, margen: Float = 0.001f) = abs(a - b) <= margen
    private fun igual(a: Recorte, b: Recorte, margen: Float = 0.001f) =
        cerca(a.x, b.x, margen) && cerca(a.y, b.y, margen) && cerca(a.ancho, b.ancho, margen) && cerca(a.alto, b.alto, margen)
    private fun dentro(r: Recorte, c: Recorte) =
        r.x <= c.x + 1e-3f && r.y <= c.y + 1e-3f && r.derecha >= c.derecha - 1e-3f && r.abajo >= c.abajo - 1e-3f

    /**
     * La física, aparte del código: un punto del análisis (3×4 en vertical, sin espejo) visto en el mundo con el móvil
     * girado [o] grados a la izquierda; la cámara de delante mira hacia ti, así que su imagen sin espejo es la del
     * mundo visto desde detrás del móvil (de lado, al revés que la tuya).
     */
    private fun fisicaSinEspejo(xa: Float, ya: Float, o: Int, frontal: Boolean): Pair<Float, Float> {
        val xv = if (frontal) 1f - xa else xa
        val dx = (xv - 0.5f) * 3f
        val dy = (0.5f - ya) * 4f
        val f = Math.toRadians(o.toDouble())
        val wx = (dx * cos(f) - dy * sin(f)).toFloat()
        val wy = (dx * sin(f) + dy * cos(f)).toFloat()
        val (ancho, alto) = if (o % 180 == 0) 3f to 4f else 4f to 3f
        val u = 0.5f + wx / ancho
        val v = 0.5f - wy / alto
        return (if (frontal) 1f - u else u) to v
    }

    @Test fun mlKitVeElMundoDerechoYLoQueEncuentraVuelveASuSitio() {
        val r = Recorte(0.1f, 0.2f, 0.3f, 0.25f)
        for (o in posturas) for (frontal in listOf(false, true)) {
            val g = Encaje.giroMundo(o, frontal)
            val mundo = Encaje.girar(r, g)
            assertTrue("$o $frontal: es la foto sin espejo", igual(mundo, Encaje.aFoto(r, Encaje.Montaje(o, frontal, false))))
            assertTrue("$o $frontal: vuelve", igual(Encaje.deMundo(mundo, g), r))
            for ((x, y) in listOf(0.2f to 0.3f, 0.8f to 0.1f, 0.5f to 0.9f)) {
                val (mx, my) = Encaje.girarPunto(x, y, g)
                val (fx, fy) = fisicaSinEspejo(x, y, o, frontal)
                assertTrue("$o $frontal ($x, $y): ($mx, $my) y la física ($fx, $fy)", cerca(mx, fx, 0.01f) && cerca(my, fy, 0.01f))
                val (vx, vy) = Encaje.puntoDeMundo(mx, my, g)
                assertTrue("$o $frontal: el punto vuelve", cerca(vx, x) && cerca(vy, y))
            }
        }
    }

    @Test fun laRotacionDeLaFotoSumaLaDeLaPantalla() {
        assertEquals(0, Encaje.rotacionDe(0))
        assertEquals(1, Encaje.rotacionDe(90))
        assertEquals(3, Encaje.rotacionDe(270))
        // una tableta que de fábrica va en horizontal: la app en vertical va a 90° (o a 270°)
        assertEquals(1, Encaje.rotacionDe(0, 1))
        assertEquals(2, Encaje.rotacionDe(90, 1))
        assertEquals(0, Encaje.rotacionDe(270, 1))
        assertEquals(2, Encaje.rotacionDe(270, 3))
    }

    @Test fun laProporcionTumbadaEsLaDeLaFoto() {
        for (p in Proporcion.entries) {
            val tumbada = Encaje.maximoGirado(p, 4, 3)
            val deLaFoto = Encaje.aFoto(p.maximo(3, 4), Encaje.Montaje(90, false, false))
            assertTrue("${p.nombre}: $tumbada y $deLaFoto", igual(tumbada, deLaFoto))
            // y en píxeles de la foto tumbada (4000 × 3000), la proporción al revés (9:16 → 16:9)
            val relacion = (tumbada.ancho * 4000) / (tumbada.alto * 3000)
            assertTrue("${p.nombre}: $relacion", abs(relacion * p.relacion - 1f) < 0.01f)
        }
    }

    @Test fun enHorizontalElAireSobreLaCabezaEsElDeArribaDeVerdad() {
        // una persona de pie (en el mundo) y su cara, con el móvil en horizontal: el análisis la ve tumbada
        val enElMundo = listOf(
            Sujeto(Sujeto.Tipo.CARA, Recorte(0.34f, 0.18f, 0.08f, 0.13f)),
            Sujeto(Sujeto.Tipo.PERSONA, Recorte(0.28f, 0.14f, 0.2f, 0.8f)),
        )
        for (o in listOf(90, 270)) for (frontal in listOf(false, true)) {
            val marco = MarcoVisto(o, frontal)
            val delAnalisis = enElMundo.map { it.copy(caja = Encaje.deFoto(it.caja, marco.montaje)) }
            // en el análisis está tumbada: más ancha que alta
            assertTrue("$o $frontal: tumbada", delAnalisis[1].caja.ancho * 3 > delAnalisis[1].caja.alto * 4)
            val vista = marco.proponer(marco.sujetos(delAnalisis), Proporcion.P3_4, 300, 400, Plano.GENERAL, 3f)
            // lo mismo que encuadrar la foto derecha
            val derecha = Encuadrador.proponer(enElMundo, Proporcion.P3_4, 400, 300, Plano.GENERAL, 3f, girada = true)
            assertTrue("$o $frontal: ${vista.recorte} y ${derecha.recorte}", igual(vista.recorte, derecha.recorte))
            val r = vista.recorte
            assertTrue("$o $frontal: entra entera", dentro(r, enElMundo[1].caja))
            val v = (enElMundo[0].caja.centroY - r.y) / r.alto
            assertTrue("$o $frontal: la cara arriba (v = $v)", v < 0.45f)
            // para el visor vuelve al análisis, y de ahí a la foto cae en el mismo sitio
            val enPantalla = marco.deMarco(vista)
            assertTrue("$o $frontal: vuelve", igual(Encaje.aFoto(enPantalla.recorte, marco.montaje), r))
        }
    }

    @Test fun conLaDeDelanteElAireVaHaciaDondeMira() {
        // una cara que mira a su izquierda (a la derecha de la imagen sin espejo): el sitio libre, delante de ella
        val cara = Sujeto(Sujeto.Tipo.CARA, Recorte(0.45f, 0.4f, 0.1f, 0.1f), mirada = 1f)
        for (frontal in listOf(false, true)) {
            val marco = MarcoVisto(0, frontal)
            val p = marco.deMarco(marco.proponer(marco.sujetos(listOf(cara)), Proporcion.P1_1, 3000, 4000, Plano.PRIMER, 3f))
            val u = (cara.caja.centroX - p.recorte.x) / p.recorte.ancho
            assertTrue("frontal $frontal: u = $u", u < 0.45f)
        }
    }

    @Test fun conLaDeDelanteADerechaEsTuDerecha() {
        // lo bueno queda a la izquierda de la imagen sin espejo: en el visor (espejo), a tu derecha
        val cara = Sujeto(Sujeto.Tipo.CARA, Recorte(0.15f, 0.3f, 0.1f, 0.1f))
        val enAnalisis = Propuesta(Recorte(0f, 0.1f, 0.6f, 0.6f), zoom = 1.2f, puntuacion = 3f, plano = Plano.MEDIO)
        for ((frontal, esperado) in listOf(false to "izquierda", true to "derecha")) {
            val marco = MarcoVisto(0, frontal)
            val consejos = Entrenador.consejos(marco.sujetos(listOf(cara)), marco.aMarco(enAnalisis), 0f, null, hayZoom = true)
            val mueve = consejos.firstOrNull { it.tipo == Consejo.Tipo.MUEVE && "a la" in it.texto }
            assertNotNull("frontal $frontal: $consejos", mueve)
            assertTrue("frontal $frontal: ${mueve!!.texto}", mueve.texto.endsWith(esperado))
        }
    }

    // ------------------------------------------------------------------ el nivel

    /** La gravedad con el móvil girado [giro] grados a la izquierda (ejes de la pantalla). */
    private fun gravedad(giro: Float): FloatArray {
        val a = Math.toRadians(giro.toDouble())
        return floatArrayOf((g0 * sin(a)).toFloat(), (g0 * cos(a)).toFloat(), 0f)
    }

    private fun Horizonte.dar(v: FloatArray, veces: Int = 1) = repeat(veces) { actualizar(v[0], v[1], v[2]) }

    @Test fun sinZonaMuertaHastaCambiarDePostura() {
        val h = Horizonte()
        h.dar(gravedad(0f), 5)
        for (a in listOf(40f, 47f, 50f, 54f)) {
            h.dar(gravedad(a), 80)
            assertEquals("a $a°", 0, h.orientacion)
            assertEquals("a $a°", a, h.giro, 0.5f)
        }
        // pasados los 55°, horizontal: el mismo móvil, contado desde la otra postura
        h.dar(gravedad(57f), 80)
        assertEquals(90, h.orientacion)
        assertEquals(-33f, h.giro, 0.5f)
        // y de vuelta, sin saltos raros
        h.dar(gravedad(30f), 80)
        assertEquals(0, h.orientacion)
        assertEquals(30f, h.giro, 0.5f)
    }

    @Test fun alVolverALaAppConElMovilQuietoElNivelSaleEnseguida() {
        val n = NivelEnVivo()
        val g = gravedad(4f)
        var t = 0L
        repeat(50) { n.muestra(g[0], g[1], g[2], t); t += 20 }
        // la app se va y vuelve (onResume) con el móvil igual: la primera muestra ya sale, y vale
        n.reiniciar()
        val l = n.muestra(g[0], g[1], g[2], t)
        assertNotNull("no se queda escondido", l)
        assertTrue(l!!.valido)
        assertEquals(4f, l.giro, 0.5f)
    }

    @Test fun elFiltroEmpiezaDeCeroAlVolver() {
        val f = FiltroGravedad()
        repeat(100) { f.filtrar(0f, g0, 0f) }
        f.reiniciar()
        val v = f.filtrar(g0, 0f, 0f)
        assertEquals(g0, v[0], 0.001f)
        assertEquals(0f, v[1], 0.001f)
    }

    @Test fun enUnaTabletaLosEjesVanConLaPantalla() {
        // sujeta recta en vertical: según cómo esté girada la pantalla respecto al aparato, el sensor ve la gravedad
        // en otro eje; en la pantalla es siempre la de un móvil recto
        val recta = listOf(0 to (0f to g0), 1 to (g0 to 0f), 2 to (0f to -g0), 3 to (-g0 to 0f))
        for ((rot, crudo) in recta) {
            val (x, y) = Horizonte.aPantalla(crudo.first, crudo.second, rot)
            assertEquals("rot $rot", 0f, x, 0.001f)
            assertEquals("rot $rot", g0, y, 0.001f)
        }
        // torcida 5° a la izquierda con la pantalla a 270°: el nivel marca esos 5°
        val p = gravedad(5f)
        val (cx, cy) = -p[1] to p[0] // lo que mide el aparato (lo contrario de aPantalla con rotación 3)
        val (x, y) = Horizonte.aPantalla(cx, cy, 3)
        val h = Horizonte()
        h.dar(floatArrayOf(x, y, 0f), 30)
        assertEquals(0, h.orientacion)
        assertEquals(5f, h.giro, 0.3f)
    }

    // ------------------------------------------------------------------ «Buscar foto» y la guía de postura

    @Test fun laVistaGiraComoLosRecortes() {
        val w = 6; val h = 8
        for ((px, py) in listOf(1 to 2, 4 to 7, 0 to 0)) {
            val y = FloatArray(w * h); y[py * w + px] = 1f
            val v = Vista(w, h, y, FloatArray(w * h), FloatArray(w * h))
            for (g in listOf(90, 180, 270)) {
                val r = v.girada(g)
                val i = r.y.indexOfFirst { it == 1f }
                val (ex, ey) = Encaje.girarPunto((px + 0.5f) / w, (py + 0.5f) / h, g)
                assertTrue("($px, $py) a $g°", cerca((i % r.ancho + 0.5f) / r.ancho, ex) && cerca((i / r.ancho + 0.5f) / r.alto, ey))
            }
            // cuatro cuartos de vuelta: la misma
            val vuelta = v.girada(90).girada(90).girada(90).girada(90)
            assertTrue(vuelta.y.contentEquals(v.y) && vuelta.ancho == w)
        }
    }

    @Test fun buscarFotoEnHorizontalProponeLaProporcionTumbada() {
        // la escena ya derecha y tumbada (160 × 120), con algo que mirar
        val r = Random(4)
        val w = 160; val h = 120
        val y = FloatArray(w * h) { i -> val x = i % w; val yy = i / w; if ((x - 50) * (x - 50) + (yy - 60) * (yy - 60) < 300) 0.9f else 0.2f + 0.05f * r.nextFloat() }
        val v = Vista(w, h, y, FloatArray(w * h), FloatArray(w * h))
        val l = Ojo.leer(v)
        for (p in listOf(Proporcion.P9_16, Proporcion.P4_5, Proporcion.P1_1)) {
            val c = Compositor.candidatos(l, p, 4000, 3000, girada = true)
            assertTrue("${p.nombre}: hay encuadres", c.isNotEmpty())
            for (k in c) {
                val relacion = (k.recorte.ancho * 4000) / (k.recorte.alto * 3000)
                assertTrue("${p.nombre}: ${k.recorte} da $relacion", abs(relacion * p.relacion - 1f) < 0.02f)
            }
        }
    }

    @Test fun elRecorteDeBuscarFotoLlegaALaFotoComoSeVio() {
        // lo que propone «Buscar foto» va en el mundo derecho y sin espejo; pasado al visor y de ahí a la foto, es él
        val enElMundo = Recorte(0.2f, 0.15f, 0.5f, 0.45f)
        for (o in posturas) for (frontal in listOf(false, true)) {
            val g = Encaje.giroMundo(o, frontal)
            val enVisor = Encaje.deMundo(enElMundo, g)
            val sinEspejo = Encaje.aFoto(enVisor, Encaje.Montaje(o, frontal, false))
            assertTrue("$o $frontal", igual(sinEspejo, enElMundo))
            if (frontal) {
                // el selfi como en un espejo: el mismo encuadre, espejado
                val conEspejo = Encaje.aFoto(enVisor, Encaje.Montaje(o, true, true))
                assertTrue("$o espejo", igual(conEspejo, Encaje.espejar(enElMundo)))
            }
        }
    }

    private fun dePie(): Esqueleto {
        val p = mapOf(
            Articulacion.NARIZ to (0.5f to 0.2f),
            Articulacion.OJO_IZQ to (0.52f to 0.19f), Articulacion.OJO_DER to (0.48f to 0.19f),
            Articulacion.OREJA_IZQ to (0.54f to 0.2f), Articulacion.OREJA_DER to (0.46f to 0.2f),
            Articulacion.HOMBRO_IZQ to (0.58f to 0.3f), Articulacion.HOMBRO_DER to (0.42f to 0.3f),
            // el brazo izquierdo levantado, el derecho abajo
            Articulacion.CODO_IZQ to (0.66f to 0.22f), Articulacion.MUNECA_IZQ to (0.7f to 0.12f),
            Articulacion.CODO_DER to (0.4f to 0.42f), Articulacion.MUNECA_DER to (0.39f to 0.52f),
            Articulacion.CADERA_IZQ to (0.55f to 0.55f), Articulacion.CADERA_DER to (0.45f to 0.55f),
            Articulacion.RODILLA_IZQ to (0.56f to 0.72f), Articulacion.RODILLA_DER to (0.44f to 0.72f),
            Articulacion.TOBILLO_IZQ to (0.56f to 0.9f), Articulacion.TOBILLO_DER to (0.44f to 0.9f),
        )
        return Esqueleto(p.mapValues { (_, xy) -> PuntoCuerpo(xy.first, xy.second, 0.95f) })
    }

    @Test fun laGuiaDePosturaFuncionaEnHorizontal() {
        val guia = dePie()
        for (o in listOf(90, 270)) for (frontal in listOf(false, true)) {
            val g = Encaje.giroMundo(o, frontal)
            // lo que llega del análisis con el móvil en horizontal: la misma persona, tumbada
            val vivo = guia.girado((360 - g) % 360)
            val tumbado = Comparar.postura(vivo, guia)
            val derecho = Comparar.postura(Fotograma(0L, cuerpos = listOf(vivo)).girado(g).cuerpos.single(), guia)
            assertTrue("$o $frontal: tumbado $tumbado", tumbado < 0.6f)
            assertTrue("$o $frontal: derecho $derecho", derecho > 0.97f)
        }
    }
}
