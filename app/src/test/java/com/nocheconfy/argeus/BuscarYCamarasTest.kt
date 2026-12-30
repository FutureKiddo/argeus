package com.nocheconfy.argeus

import com.nocheconfy.argeus.logica.Ayudas
import com.nocheconfy.argeus.logica.Buscador
import com.nocheconfy.argeus.logica.Busqueda
import com.nocheconfy.argeus.logica.Color
import com.nocheconfy.argeus.logica.Efectos
import com.nocheconfy.argeus.logica.Json
import com.nocheconfy.argeus.logica.Lut3D
import com.nocheconfy.argeus.logica.Marco
import com.nocheconfy.argeus.logica.OpcionesCamara
import com.nocheconfy.argeus.logica.Pelicula
import com.nocheconfy.argeus.logica.Proporcion
import com.nocheconfy.argeus.logica.Rejilla
import com.nocheconfy.argeus.logica.Revelado
import com.nocheconfy.argeus.logica.Vista
import com.nocheconfy.argeus.logica.enTira
import com.nocheconfy.argeus.ui.Mandos
import com.nocheconfy.argeus.ui.demo.CamaraPrueba
import com.nocheconfy.argeus.ui.demo.Escenas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** «Buscar foto» de principio a fin, la cámara de prueba con su mano de mentira y lo nuevo de las cámaras de antes. */
class BuscarFotoTest {
    private val escena = Escenas.pintar(Escenas.Escena.ATARDECER, 600, 800, 5)

    @Test fun esperaAQueEstesQuietoYLuegoPropone() {
        val b = Buscador(Proporcion.P3_4, zoomMaximo = 3f)
        val v = Vista.deImagen(escena, 160)
        b.empezar(0, 1f)
        val primero = b.fotograma(v, emptyList(), 1f, 120, 3000, 4000)
        assertEquals(Busqueda.Fase.MIRANDO, primero?.fase)
        var t = 120L
        var r = primero
        while (r?.fase == Busqueda.Fase.MIRANDO && t < 3000) { t += 120; r = b.fotograma(v, emptyList(), 1f, t, 3000, 4000) }
        assertEquals(Busqueda.Fase.ELIGE, r?.fase)
        assertTrue("necesita su rato quieto", t >= 900)
        val hallazgos = r!!.hallazgos
        assertTrue(hallazgos.size in 1..3)
        for (h in hallazgos) assertTrue("${h.recorte} dentro", h.recorte.x >= -0.01f && h.recorte.derecha <= 1.01f && h.recorte.y >= -0.01f && h.recorte.abajo <= 1.01f)
        b.elegir(0)
        val s = b.fotograma(v, emptyList(), 1f, t + 120, 3000, 4000)
        assertEquals(Busqueda.Fase.SIGUE, s?.fase)
        assertNotNull(s?.estado?.consejo)
        b.cerrar()
        assertNull(b.actual)
    }

    @Test fun laManoDePruebaLlegaAlEncuadre() {
        // una escena grande: la cámara ve la mitad y se mueve con los consejos, como haría una persona
        val grande = Escenas.pintar(Escenas.Escena.PLAYA, 900, 1200, 3)
        val p = CamaraPrueba({ grande }, 1)
        var m = p.inicio(0)!!
        val b = Buscador(Proporcion.P3_4, zoomMaximo = 3f)
        var t = 0L
        b.empezar(t, 1f)
        var r: Busqueda? = null
        while (r?.fase != Busqueda.Fase.ELIGE && t < 3000) { t += 120; r = b.fotograma(p.vista(m)!!, emptyList(), p.zoomDe(m), t, 3000, 4000) }
        assertEquals(Busqueda.Fase.ELIGE, r?.fase)
        b.elegir(0)
        val az = Random(5)
        var encaja = false
        for (k in 0 until 200) {
            t += 120
            r = b.fotograma(p.vista(m)!!, emptyList(), p.zoomDe(m), t, 3000, 4000)
            val e = r?.estado ?: continue
            if (e.encaja) { encaja = true; break }
            m = p.paso(m, e.consejo, az)
        }
        assertTrue("al final encaja («${r?.estado?.consejo}»)", encaja)
    }

    @Test fun laCamaraDePruebaNoSeSaleDeLaFoto() {
        val img = Escenas.pintar(Escenas.Escena.CIUDAD, 400, 300, 1) // una foto apaisada
        val p = CamaraPrueba({ img }, 1)
        val m = p.inicio(0)!!
        val r = p.recorte(m)
        assertTrue(r.x >= 0f && r.y >= 0f && r.derecha <= 1.0001f && r.abajo <= 1.0001f)
        assertEquals(3f / 4f, (r.ancho * img.ancho) / (r.alto * img.alto), 0.01f)
        val lejos = p.paso(m.copy(cx = -500f), "Mueve el móvil a la izquierda", Random(1))
        assertTrue(p.recorte(lejos).x >= 0f)
        assertEquals(2f, p.zoomDe(p.conZoom(m, 2f)), 0.01f)
        // las caras de la foto se pasan a lo que se ve
        val cara = com.nocheconfy.argeus.logica.Recorte(r.centroX - 0.02f, r.centroY - 0.02f, 0.04f, 0.04f)
        val vista = p.enMirada(m, listOf(cara))
        assertEquals(1, vista.size)
        assertEquals(0.5f, vista[0].centroX, 0.02f)
    }
}

class CamarasNuevasTest {
    @Test fun todasTienenSuAparatoYHayDeCadaTipo() {
        for (c in Pelicula.CAMARAS) assertNotNull("${c.id} sin dibujo", c.cuerpo)
        assertEquals(Pelicula.Cuerpo.entries.toSet(), Pelicula.CAMARAS.mapNotNull { it.cuerpo }.toSet())
        assertTrue(Pelicula.CAMARAS.size >= 17)
        assertEquals(Marco.Cinta, Pelicula.porId("cinta90").marco)
        assertTrue(Pelicula.porId("hermes").marco is Marco.Despegable)
    }

    @Test fun lasOpcionesCambianElMarcoYLosEfectos() {
        val agata = Pelicula.porId("agata")
        assertEquals(Marco.Fecha, OpcionesCamara().marcoDe(agata))
        assertEquals(Marco.Ninguno, OpcionesCamara(marco = false).marcoDe(agata))
        assertNull("sin tocar, la foto sigue al look", OpcionesCamara().efectosDe(agata))
        val sinFlash = OpcionesCamara(flash = false).efectosDe(agata)!!
        assertEquals(0f, sinFlash.destello)
        assertEquals(agata.efectos.ccd, sinFlash.ccd)
        val suave = OpcionesCamara(ruido = OpcionesCamara.RUIDO_SUAVE).efectosDe(agata)!!
        assertEquals(agata.efectos.ccd * 0.5f, suave.ccd, 0.001f)
        val perla = Pelicula.porId("perla")
        val negro = Marco.PAPELES.first { it.first == "Negro" }.second
        assertEquals(Marco.Instantanea(papel = negro), OpcionesCamara(papel = negro).marcoDe(perla))
        assertTrue(OpcionesCamara.tienePapel(perla))
        assertFalse(OpcionesCamara.tienePapel(agata))
        assertTrue(OpcionesCamara.tieneFlash(agata))
        assertEquals("«PLAY», la fecha y la hora", OpcionesCamara.nombreMarco(Pelicula.porId("cinta90")))
        assertNull(OpcionesCamara.nombreMarco(Pelicula.porId("coral")))
    }

    @Test fun lasOpcionesSeGuardanYSeLeen() {
        val todas = mapOf("perla" to OpcionesCamara(papel = Marco.PAPELES[1].second), "agata" to OpcionesCamara(marco = false, ruido = 1.6f), "coral" to OpcionesCamara())
        val leidas = OpcionesCamara.deJson(OpcionesCamara.aJson(todas))
        assertEquals(todas - "coral", leidas) // las que no se tocan no se guardan
        assertEquals(emptyMap<String, OpcionesCamara>(), OpcionesCamara.deJson("esto no es json"))
    }

    @Test fun losMarcosYEfectosNuevosVanYVuelvenEnJson() {
        for (m in listOf(Marco.Cinta, Marco.Despegable(9), Marco.Instantanea("hola", Marco.PAPELES[2].second))) {
            val r = Revelado(pelicula = "cinta90", marco = m, efectos = Efectos(cinta = 0.7f, entrelazado = 0.3f, bloques = 0.2f, pixelado = 0.5f, resplandor = 0.4f, blando = 0.1f))
            assertEquals(r, Json.revelado(org.json.JSONObject(Json.revelado(r).toString())))
        }
    }

    @Test fun elBlancoYSuTinte() {
        val m = Mandos(blanco = 3200, tinte = 6)
        assertTrue("bombilla: más frío", m.ajustesBlanco.temperatura < 0f)
        assertTrue("tinte magenta", m.ajustesBlanco.matiz > 0f)
        assertTrue(m.tocados)
        assertEquals(Mandos.BLANCO_NEUTRO, Mandos.PRESETS_BLANCO.first().second)
        assertEquals("−3 V", Mandos.tinteTexto(-3))
    }
}

/** Lo aprendido en BlueStacks con fotos de verdad: un sujeto que toca el borde y las cosas que no son personas. */
class OjoTest {
    @Test fun loQueTocaElBordeArribaNoEsFondo() {
        // una manta clara que lo llena todo y la cabeza oscura de un perro asomando arriba a la izquierda
        val w = 120; val h = 160
        val px = IntArray(w * h) { i ->
            val x = (i % w) / w.toFloat(); val y = (i / w) / h.toFloat()
            val raya = if (((i % w) / 6 + (i / w) / 6) % 4 == 0) 0xFFE0B8C0.toInt() else 0xFFEDE3D2.toInt()
            if (x in 0.15f..0.45f && y < 0.3f) 0xFF3A2C24.toInt() else raya
        }
        val l = com.nocheconfy.argeus.logica.Ojo.leer(Vista.deArgb(px, w, h))
        val m = l.manchas.first()
        assertTrue("la mancha principal es la cabeza (${m.cx}, ${m.cy})", m.cx in 0.12f..0.48f && m.cy < 0.33f)
    }

    @Test fun lasCosasSeLimpian() {
        fun s(t: com.nocheconfy.argeus.logica.Sujeto.Tipo, x: Float, y: Float, a: Float, al: Float) = com.nocheconfy.argeus.logica.Sujeto(t, com.nocheconfy.argeus.logica.Recorte(x, y, a, al))
        val OBJ = com.nocheconfy.argeus.logica.Sujeto.Tipo.OBJETO
        val persona = s(com.nocheconfy.argeus.logica.Sujeto.Tipo.PERSONA, 0.3f, 0.2f, 0.3f, 0.7f)
        val perro = s(OBJ, 0.65f, 0.6f, 0.25f, 0.25f)
        val laPersonaOtraVez = s(OBJ, 0.32f, 0.22f, 0.26f, 0.6f)
        val todo = s(OBJ, 0f, 0f, 1f, 0.95f)
        val mota = s(OBJ, 0.1f, 0.1f, 0.02f, 0.02f)
        assertEquals(listOf(perro), com.nocheconfy.argeus.logica.Objetos.limpiar(listOf(perro, laPersonaOtraVez, todo, mota), listOf(persona)))
    }
}

class AyudasTest {
    @Test fun elColorFalsoSigueLaLuz() {
        assertEquals(Color.rgb(70, 190, 90), Ayudas.colorFalso(0.41f)) // el gris medio en verde
        assertEquals(Color.rgb(230, 40, 40), Ayudas.colorFalso(1f))
        val gris = Ayudas.colorFalso(0.3f)
        assertEquals(Color.r(gris), Color.g(gris))
    }

    @Test fun lasRejillasCaenDentro() {
        for (r in Rejilla.entries) for (l in r.lineas()) for (v in l.toList()) assertTrue("${r.nombre}", v in 0f..1f)
        assertEquals(4, Rejilla.TERCIOS.lineas().size)
        assertEquals(0.618f, Rejilla.AUREA.lineas()[1][0], 0.001f)
    }

    @Test fun laTiraDeLaTablaVaComoLaLeeLaGpu() {
        val lut = Lut3D.desde(Pelicula.porId("egeo400").ajustes, 5)
        val tira = lut.enTira()
        assertEquals(5 * 5 * 5, tira.size)
        // rojo 4, verde 1, azul 2 → x = 4 + 2·5, y = 1
        val k = ((2 * 5 + 1) * 5 + 4) * 3
        val px = tira[1 * 25 + 2 * 5 + 4]
        assertEquals(Color.byte(lut.datos[k].coerceIn(0f, 1f)), Color.r(px))
        assertEquals(Color.byte(lut.datos[k + 2].coerceIn(0f, 1f)), Color.b(px))
    }
}
