package com.nocheconfy.argeus

import com.nocheconfy.argeus.logica.*
import com.nocheconfy.argeus.ui.demo.Cuerpo
import com.nocheconfy.argeus.ui.demo.Poses
import com.nocheconfy.argeus.ui.demo.dePose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import kotlin.math.abs

/** Igual con margen, para enteros (JUnit solo lo tiene para decimales). */
fun casi(esperado: Int, real: Int, margen: Int, mensaje: String = "") =
    assertTrue("$mensaje: esperaba $esperado ± $margen y es $real", abs(esperado - real) <= margen)

class CurvaTest {
    @Test fun rectaEsRecta() {
        val c = Curva.RECTA
        for (i in 0..10) assertEquals(i / 10f, c(i / 10f), 0.002f)
        assertTrue(c.esRecta)
    }

    @Test fun pasaPorSusPuntosYNoBaja() {
        val c = Curva(listOf(PuntoCurva(0f, 0.1f), PuntoCurva(0.3f, 0.2f), PuntoCurva(0.7f, 0.85f), PuntoCurva(1f, 0.95f)))
        assertEquals(0.2f, c(0.3f), 0.003f)
        assertEquals(0.85f, c(0.7f), 0.003f)
        var antes = -1f
        for (i in 0..100) {
            val v = c(i / 100f)
            assertTrue("baja en $i", v >= antes - 1e-5f)
            antes = v
        }
    }

    @Test fun unSoloPuntoTieneEsquinas() {
        val c = Curva(listOf(PuntoCurva(0.5f, 0.6f)))
        assertEquals(3, c.puntos.size)
        assertEquals(0.6f, c(0.5f), 0.003f)
    }
}

class ReveladoTest {
    private fun gris(v: Int) = Color.rgb(v, v, v)

    @Test fun sinAjustesNoCambiaNada() {
        val f = FloatArray(3)
        val c = Ajustes().curvas.compiladas()
        for (v in listOf(0, 30, 128, 200, 255)) {
            Revelador.color(v / 255f, (255 - v) / 255f, 0.5f, Ajustes(), c, f)
            assertEquals(v / 255f, f[0], 0.004f)
            assertEquals((255 - v) / 255f, f[1], 0.004f)
        }
    }

    @Test fun exposicionAclaraYContrasteSepara() {
        val img = Imagen(3, 1, intArrayOf(gris(40), gris(128), gris(220)))
        val mas = Revelador.aplicar(img, Ajustes(exposicion = 1f))
        assertTrue(Color.r(mas[0, 0]) > 40)
        assertTrue(Color.r(mas[1, 0]) > 128)
        val con = Revelador.aplicar(img, Ajustes(contraste = 0.8f))
        assertTrue(Color.r(con[0, 0]) < 40)
        assertTrue(Color.r(con[2, 0]) > 220)
        casi(128, Color.r(con[1, 0]), 2)
    }

    @Test fun blancoYNegroIgualaCanales() {
        val img = Imagen(1, 1, intArrayOf(Color.rgb(200, 40, 90)))
        val p = Revelador.aplicar(img, Ajustes(monocromo = true))[0, 0]
        assertEquals(Color.r(p), Color.g(p))
        assertEquals(Color.g(p), Color.b(p))
    }

    @Test fun temperaturaCalienta() {
        val p = Revelador.aplicar(Imagen(1, 1, intArrayOf(gris(128))), Ajustes(temperatura = 0.8f))[0, 0]
        assertTrue(Color.r(p) > Color.b(p))
    }

    @Test fun laTabla3DSeParecaAlRevelado() {
        val a = Pelicula.porId("itaca").ajustes
        val lut = Lut3D.desde(a, 33)
        val img = Imagen(16, 16, IntArray(256) { Color.rgb((it * 37) % 256, (it * 91) % 256, (it * 13) % 256) })
        val exacto = Revelador.aplicar(img, a)
        val rapido = lut.aplicar(img)
        var peor = 0
        for (i in img.pixeles.indices) {
            peor = maxOf(peor, abs(Color.r(exacto.pixeles[i]) - Color.r(rapido.pixeles[i])), abs(Color.g(exacto.pixeles[i]) - Color.g(rapido.pixeles[i])), abs(Color.b(exacto.pixeles[i]) - Color.b(rapido.pixeles[i])))
        }
        assertTrue("diferencia $peor", peor <= 10)
    }

    @Test fun cubeIdaYVuelta() {
        val lut = Lut3D.desde(Pelicula.porId("olivo").ajustes, 9)
        val otra = Lut3D.deCube(lut.aCube("Olivo"))
        assertEquals(9, otra.n)
        for (i in lut.datos.indices) assertEquals(lut.datos[i], otra.datos[i], 1e-5f)
    }

    @Test fun intensidadCeroEsNatural() {
        val img = Imagen(16, 16, IntArray(256) { Color.rgb((it * 37) % 256, (it * 91) % 256, (it * 13) % 256) })
        for (p in Pelicula.TODAS) {
            val (a, e) = p.conIntensidad(0f)
            val r = Revelador.aplicar(img, a)
            for (i in img.pixeles.indices) {
                casi(Color.r(img.pixeles[i]), Color.r(r.pixeles[i]), 1, p.id)
                casi(Color.b(img.pixeles[i]), Color.b(r.pixeles[i]), 1, p.id)
            }
            assertTrue(e.nada)
        }
    }

    @Test fun todosLosLooksTienenIdUnico() {
        assertEquals(Pelicula.TODAS.size, Pelicula.TODAS.map { it.id }.toSet().size)
    }

    @Test fun historialDeshaceYRehace() {
        val h = Historial(Ajustes())
        h.poner(Ajustes(exposicion = 1f))
        h.poner(Ajustes(exposicion = 2f))
        assertEquals(1f, h.deshacer().exposicion)
        assertEquals(0f, h.deshacer().exposicion)
        assertFalse(h.puedeDeshacer)
        assertEquals(1f, h.rehacer().exposicion)
        h.poner(Ajustes(contraste = 1f))
        assertFalse(h.puedeRehacer)
    }
}

class EfectosTest {
    private fun gris(w: Int, h: Int, v: Int) = Imagen.llena(w, h, Color.rgb(v, v, v))

    @Test fun mismoGranoConMismaSemilla() {
        val img = gris(40, 30, 128)
        val e = Efectos(grano = 0.8f)
        assertTrue(e.aplicar(img).pixeles.contentEquals(e.aplicar(img).pixeles))
        assertFalse(e.aplicar(img).pixeles.contentEquals(img.pixeles))
        assertFalse(e.aplicar(img).pixeles.contentEquals(e.copy(semilla = 99).aplicar(img).pixeles))
    }

    @Test fun vinetaOscureceEsquinasNoCentro() {
        val img = gris(101, 101, 180)
        val v = Efectos(vineta = 1f).aplicar(img)
        casi(180, Color.r(v[50, 50]), 2)
        assertTrue(Color.r(v[0, 0]) < 140)
    }

    @Test fun halacionTineDeRojoAlrededorDeLaLuz() {
        val img = gris(60, 60, 20)
        for (y in 25..35) for (x in 25..35) img[x, y] = Color.rgb(255, 255, 255)
        val h = Efectos(halacion = 1f).aplicar(img)
        val p = h[22, 30]
        assertTrue(Color.r(p) > Color.b(p) + 5)
    }

    @Test fun polvoYFugasCambianLaImagen() {
        val img = gris(80, 60, 100)
        assertFalse(Efectos(polvo = 1f).aplicar(img).pixeles.contentEquals(img.pixeles))
        assertFalse(Efectos(fugas = 1f).aplicar(img).pixeles.contentEquals(img.pixeles))
    }
}

class EncuadreTest {
    @Test fun sinNadieDevuelveElMaximo() {
        val p = Encuadrador.proponer(emptyList(), Proporcion.P4_5, 3000, 4000)
        assertEquals(1f, p.recorte.ancho, 0.001f)
        assertEquals(0.9375f, p.recorte.alto, 0.001f)
    }

    @Test fun unaCaraVaAlTercioDeArriba() {
        val cara = Sujeto(Sujeto.Tipo.CARA, Recorte(0.45f, 0.45f, 0.1f, 0.1f))
        val p = Encuadrador.proponer(listOf(cara), Proporcion.P3_4, 3000, 4000, Plano.PRIMER)
        val v = (cara.interes.second - p.recorte.y) / p.recorte.alto
        assertTrue("ojos en $v", v in 0.22f..0.45f)
        // la cara entera dentro
        assertTrue(p.recorte.x <= cara.caja.x && p.recorte.derecha >= cara.caja.derecha)
        assertTrue(p.zoom > 1.3f)
    }

    @Test fun cuerpoEnteroNoCortaLosPies() {
        val persona = Sujeto(Sujeto.Tipo.PERSONA, Recorte(0.4f, 0.2f, 0.2f, 0.6f))
        val p = Encuadrador.proponer(listOf(persona), Proporcion.P3_4, 3000, 4000, Plano.GENERAL)
        assertTrue(p.recorte.abajo >= persona.caja.abajo - 0.01f)
        assertTrue(p.recorte.y <= persona.caja.y)
    }

    @Test fun miraHaciaUnLadoYDejaSitio() {
        val cara = Sujeto(Sujeto.Tipo.CARA, Recorte(0.45f, 0.4f, 0.1f, 0.1f), mirada = 1f)
        val p = Encuadrador.proponer(listOf(cara), Proporcion.P1_1, 3000, 4000, Plano.PRIMER)
        val u = (cara.caja.centroX - p.recorte.x) / p.recorte.ancho
        assertTrue("u = $u", u < 0.45f)
    }

    @Test fun torcidoNoSeEnderezaAEscondidas() {
        // antes se enderezaba y, para no enseñar esquinas vacías, se acercaba la foto: un zoom escondido.
        // Ahora la foto sale como la ves; el nivel avisa y el editor ofrece «Enderezar».
        val p = Encuadrador.proponer(emptyList(), Proporcion.P3_4, 3000, 4000, giroGrados = 4f)
        assertEquals(0f, p.giro, 0.001f)
        assertEquals(1f, p.zoom, 0.001f)
        assertTrue(Horizonte.escalaDentroDeGiro(3000, 4000, 0f, 0.75f) == 1f)
    }

    @Test fun elEntrenadorDiceAcercateSiHaceFalta() {
        val cara = Sujeto(Sujeto.Tipo.CARA, Recorte(0.47f, 0.45f, 0.06f, 0.06f))
        val prop = Encuadrador.proponer(listOf(cara), Proporcion.P3_4, 3000, 4000, Plano.PRIMER)
        val c = Entrenador.consejos(listOf(cara), prop, 0f, null, hayZoom = false)
        assertTrue(c.any { it.tipo == Consejo.Tipo.ACERCATE })
        val torcido = Entrenador.consejos(listOf(cara), prop, 5f, null, hayZoom = true)
        assertEquals(Consejo.Tipo.ENDEREZA, torcido.first().tipo)
    }

    @Test fun seguidorSuavizaYSePierde() {
        val s = Seguidor(perdidoTras = 2)
        s.actualizar(listOf(Recorte(0.1f, 0.1f, 0.2f, 0.2f)))
        val c = s.actualizar(listOf(Recorte(0.14f, 0.1f, 0.2f, 0.2f)))!!
        assertTrue(c.x > 0.1f && c.x < 0.14f)
        s.actualizar(emptyList())
        assertFalse(s.perdido)
        s.actualizar(emptyList())
        assertTrue(s.perdido)
    }

    @Test fun marcoPropioSigueAlSujeto() {
        val m = MarcoPropio.dibujado(0.2f, 0.2f, 0.6f, 0.5f, Proporcion.P1_1, 0.75f)
        m.engancharA(Recorte(0.3f, 0.3f, 0.1f, 0.2f))
        val antes = m.recorte
        m.seguir(Recorte(0.35f, 0.3f, 0.1f, 0.2f))
        assertEquals(antes.x + 0.05f, m.recorte.x, 0.001f)
    }

    @Test fun horizonteConMargen() {
        val h = Horizonte(suavizado = 1f)
        h.actualizar(0f, 9.8f, 0f)
        assertTrue(h.nivelado)
        h.actualizar(0.26f, 9.8f, 0f) // ~1,5°
        assertTrue(h.nivelado)
        h.actualizar(0.6f, 9.8f, 0f) // ~3,5°
        assertFalse(h.nivelado)
        h.actualizar(0.26f, 9.8f, 0f)
        assertFalse(h.nivelado)
    }
}

class PoseTest {
    @Test fun todasLasPosesTienenCuerposCompletos() {
        for (p in Poses.TODAS) {
            assertTrue(p.id, p.cuerpos.isNotEmpty())
            for (c in p.cuerpos) {
                assertEquals(p.id, 17, c.puntos.size)
                assertNotNull(c.ancla())
                for (pt in c.puntos.values) assertTrue("${p.id} se sale", pt.x in -0.2f..1.2f && pt.y in -0.1f..1.2f)
            }
        }
        assertEquals(Poses.TODAS.size, Poses.TODAS.map { it.id }.toSet().size)
    }

    @Test fun mismaPosturaEsUno() {
        val a = Cuerpo(brazoIzq = 120f).esqueleto(0.5f, 0.6f, 0.7f)
        val b = Cuerpo(brazoIzq = 120f).esqueleto(0.3f, 0.5f, 0.4f) // en otro sitio y más pequeño
        assertEquals(1f, Comparar.postura(a, b), 0.01f)
        val c = Cuerpo(brazoIzq = 10f).esqueleto(0.5f, 0.6f, 0.7f)
        assertTrue(Comparar.postura(a, c) < 0.8f)
    }

    @Test fun enEspejoTambienVale() {
        val izq = Cuerpo(brazoIzq = 150f).esqueleto(0.5f, 0.6f, 0.7f)
        val der = Cuerpo(brazoDer = 150f).esqueleto(0.5f, 0.6f, 0.7f)
        assertTrue(Comparar.postura(izq, der, espejo = true) > 0.95f)
        assertTrue(Comparar.postura(izq, der, espejo = false) < 0.9f)
    }

    @Test fun laGuiaSeEnciendeYDisparaSola() {
        val pose = Poses.porId("pelo")!!
        val al = Alineador(Guia.dePose(pose), sostenerMs = 500, esperaMs = 2000)
        val lejos = Cuerpo().esqueleto(0.25f, 0.5f, 0.4f)
        val l1 = al.leer(Fotograma(0, cuerpos = listOf(lejos)))
        assertNotEquals(Alineador.Estado.ALINEADO, l1.estado)
        assertNotNull(l1.consejo)
        var disparos = 0
        var ultima: Alineador.Lectura? = null
        for (t in 0..3000L step 100) {
            ultima = al.leer(Fotograma(1000 + t, cuerpos = pose.cuerpos))
            if (ultima.disparar) disparos++
        }
        assertEquals(Alineador.Estado.ALINEADO, ultima!!.estado)
        assertTrue(ultima.luz > 0.9f)
        assertEquals(2, disparos) // a los 500 ms y otra vez pasada la espera
    }

    @Test fun sinNadieNoDispara() {
        val al = Alineador(Guia.dePose(Poses.TODAS.first()))
        val l = al.leer(Fotograma(0))
        assertEquals(Alineador.Estado.SIN_NADIE, l.estado)
        assertFalse(l.disparar)
    }

    @Test fun bordesIgualesSePareceny() {
        val lumas = FloatArray(320 * 240) { i -> if ((i % 320) in 100..140) 1f else 0.1f }
        val a = Bordes.de(lumas, 320, 240)
        assertEquals(1f, Bordes.parecido(a, a), 0.001f)
        val otra = FloatArray(320 * 240) { i -> if ((i / 320) in 60..80) 1f else 0.1f }
        assertTrue(Bordes.parecido(a, Bordes.de(otra, 320, 240)) < 0.5f)
    }
}

class SesionTest {
    private fun toma(i: Int) = Toma("t$i", "f$i.jpg", i.toLong())

    @Test fun repasoQuedarPasarDeshacer() {
        val r = Repaso(listOf(toma(1), toma(2), toma(3)))
        assertEquals("t1", r.actual!!.id)
        r.quedar(10)
        r.pasar(20)
        assertEquals("t3", r.actual!!.id)
        r.deshacer()
        assertEquals("t2", r.actual!!.id)
        r.todas(Toma.Estado.GUARDADA, 30)
        assertTrue(r.terminado)
        assertEquals(Repaso.Resumen(3, 0, 0), r.resumen())
    }

    @Test fun papeleraCaducaALos30Dias() {
        val dia = 24L * 3600 * 1000
        val t = toma(1).copy(estado = Toma.Estado.DESCARTADA, descartadaEn = 0)
        assertTrue(Papelera.caducadas(listOf(t), 29 * dia).isEmpty())
        assertEquals(1, Papelera.caducadas(listOf(t), 30 * dia).size)
        assertEquals(10, Papelera.diasQueQuedan(t, 20 * dia))
        assertEquals(Toma.Estado.GUARDADA, Papelera.recuperar(t).estado)
    }

    @Test fun planesDeDisparo() {
        assertEquals(listOf(3000L), PlanDisparo.CuentaAtras(3).momentos())
        assertEquals(listOf(3000L, 6000L, 9000L), PlanDisparo.Varias(3, 3, 3).momentos())
        val m = PlanDisparo.Varias(3, 3, 3).marcador(4000)
        assertEquals(1, m.hechas)
        assertEquals(2, m.cuenta)
        assertTrue(PlanDisparo.Rafaga(5, 100).marcador(500).terminado)
        assertNull(PlanDisparo.Ya.marcador(10).cuenta)
    }
}

class MarcosTest {
    @Test fun fichaYFecha() {
        val d = DatosToma(26, 1.8f, 1 / 120.0, 200, LocalDateTime.of(2026, 12, 23, 7, 40), "Ática 200")
        assertEquals("26 mm · f/1.8 · 1/120 s · ISO 200", d.ficha())
        assertEquals("'26 12 23", Maquetador.fechaCamara(d.momento!!))
        val m = Maquetador.maquetar(3000, 4000, Marco.Ficha(), d)
        assertTrue(m.alto > 4000 && m.ancho > 3000)
        assertTrue(m.textos.any { it.texto == "Ática 200" })
        assertTrue(m.textos.all { it.x in 0f..1f && it.y in 0f..1f })
    }

    @Test fun proporcionesMaximas() {
        val r = Proporcion.P1_1.maximo(3000, 4000)
        assertEquals(1f, r.ancho, 1e-4f)
        assertEquals(0.75f, r.alto, 1e-4f)
        assertEquals(0.125f, r.y, 1e-4f)
    }

    @Test fun cineTiene239() {
        val m = Maquetador.maquetar(4000, 3000, Marco.Cine)
        assertEquals(1674, m.alto)
    }

    @Test fun tiempos() {
        assertEquals("1/4 s", DatosToma.tiempoTexto(0.25))
        assertEquals("2 s", DatosToma.tiempoTexto(2.0))
    }
}

class RetoqueYLuzTest {
    @Test fun rellenaConElColorDeAlrededor() {
        val img = Imagen.llena(40, 40, Color.rgb(90, 140, 200))
        for (y in 15..25) for (x in 15..25) img[x, y] = Color.rgb(255, 0, 0)
        val mascara = Retoque.pincel(40, 40, listOf(20f to 20f), 7f)
        val r = Retoque.borrar(img, mascara, grano = 0f)
        val p = r[20, 20]
        casi(90, Color.r(p), 6)
        casi(200, Color.b(p), 6)
    }

    @Test fun exposicionOscuraPideSubir() {
        val m = Exposicion.medir(FloatArray(1000) { 0.1f })
        assertTrue(Exposicion.correccion(m) > 1f)
        val clara = Exposicion.medir(FloatArray(1000) { if (it < 100) 1f else 0.5f })
        assertTrue(Exposicion.correccion(clara) <= 0f)
        assertTrue(Exposicion.contraluz(0.15f, Exposicion.medir(FloatArray(100) { 0.7f })))
    }
}

class JsonTest {
    @Test fun reveladoIdaYVuelta() {
        val r = Revelado(
            pelicula = "nyx1600", intensidad = 0.7f,
            ajustes = Ajustes(exposicion = 0.3f, hsl = mapOf(Banda.AZUL to Hsl(0.1f, 0.2f, -0.1f)), curvas = Curvas(general = listOf(PuntoCurva(0f, 0.1f), PuntoCurva(1f, 0.9f))), monocromo = true),
            efectos = Efectos(grano = 0.5f, semilla = 4), recorte = Recorte(0.1f, 0.1f, 0.8f, 0.8f), giro = -2f, marco = Marco.Ficha(oscura = true),
        )
        assertEquals(r, Json.revelado(org.json.JSONObject(Json.revelado(r).toString())))
    }

    @Test fun guiaIdaYVuelta() {
        val g = Guia.dePose(Poses.porId("pared")!!).copy(fuerza = 0.6f, espejo = true)
        val otra = Json.guia(org.json.JSONObject(Json.guia(g).toString()))
        assertEquals(g, otra)
        assertEquals(17, otra.cuerpos.first().puntos.size)
    }

    @Test fun camposQueFaltanTomanSuValor() {
        val r = Json.revelado(org.json.JSONObject("{\"pelicula\":\"olivo\"}"))
        assertEquals(1f, r.intensidad)
        assertEquals(Marco.Ninguno, r.marco)
    }
}
