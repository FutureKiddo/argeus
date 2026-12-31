package com.nocheconfy.argeus

import com.nocheconfy.argeus.logica.EfectoCamara
import com.nocheconfy.argeus.logica.Maquetador
import com.nocheconfy.argeus.logica.Marco
import com.nocheconfy.argeus.logica.OpcionesCamara
import com.nocheconfy.argeus.logica.Pelicula
import com.nocheconfy.argeus.logica.Vitrina
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/** La vitrina de las cámaras (orden, nombres, escondidas) y la fila «Efecto» que va encima de cada cámara. */
class VitrinaYEfectosTest {
    private val todas = Pelicula.CAMARAS
    private val ids = todas.map { it.id }
    private fun cam(id: String) = todas.first { it.id == id }

    // ------------------------------------------------------------------ vitrina

    @Test
    fun deFabricaSalenTodasEnSuOrden() {
        val v = Vitrina()
        assertFalse(v.tocada)
        assertEquals(ids, v.ordenadas().map { it.id })
        assertEquals(ids, v.aLaVista().map { it.id })
        assertEquals("Ágata 2 MP", v.nombre(cam("agata")))
    }

    @Test
    fun moverLlevaLaCamaraASuSitio() {
        val v = Vitrina().mover("ceres", 0)
        assertEquals(listOf("ceres") + ids.filter { it != "ceres" }, v.ordenadas().map { it.id })
        // y al final (un sitio de más se queda en el último)
        val w = v.mover("ceres", 999)
        assertEquals(ids.filter { it != "ceres" } + "ceres", w.ordenadas().map { it.id })
        // si vuelve a como era, se olvida el orden
        val vuelta = Vitrina().mover("agata", 3).mover("agata", 0)
        assertEquals(Vitrina(), vuelta)
    }

    @Test
    fun loDesconocidoSeIgnoraYLoNuevoVaAlFinal() {
        val v = Vitrina(orden = listOf("coral", "no-existe", "coral", "agata"))
        val o = v.ordenadas().map { it.id }
        assertEquals(listOf("coral", "agata"), o.take(2))
        assertEquals(ids.size, o.size)
        assertEquals(ids.filter { it != "coral" && it != "agata" }, o.drop(2))
        assertSame(v, v.mover("no-existe", 0))
    }

    @Test
    fun renombrarLimpiaYVuelveAlDeFabrica() {
        var v = Vitrina().renombrar("agata", "   La   de  \n mi abuela  ")
        assertEquals("La de mi abuela", v.nombre(cam("agata")))
        v = v.renombrar("agata", "Una cámara con un nombre larguísimo de verdad")
        val largo = v.nombre(cam("agata"))
        assertTrue(largo.codePointCount(0, largo.length) <= Vitrina.MAX_NOMBRE)
        assertEquals("Una cámara con un", largo)
        assertFalse("sin espacio al final del corte", largo.endsWith(" "))
        assertEquals(Vitrina(), v.renombrar("agata", "  "))
        assertEquals(Vitrina(), v.renombrar("agata", "Ágata 2 MP"))
        assertSame(v, v.renombrar("no-existe", "x"))
    }

    @Test
    fun alCortarNoSeParteUnaLetra() {
        // 17 letras y una letra de fuera del plano básico (dos mitades en UTF-16) justo en el corte: entra entera
        val n = "a".repeat(17) + "\uD840\uDC00" + "zz"
        val limpio = Vitrina.limpiar(n)
        assertFalse(limpio.last().isHighSurrogate())
        assertEquals(18, limpio.codePointCount(0, limpio.length))
    }

    @Test
    fun esconderNuncaDejaLaVitrinaVacia() {
        var v = Vitrina()
        for (id in ids) v = v.esconder(id, true)
        assertEquals(ids.size - 1, v.escondidas.size)
        assertEquals(1, v.aLaVista().size)
        // aunque se lea un JSON con todas escondidas, alguna queda a la vista
        val todasFuera = Vitrina(escondidas = ids.toSet())
        assertEquals(1, todasFuera.aLaVista().size)
        assertEquals(Vitrina(), Vitrina().esconder("coral", true).esconder("coral", false))
    }

    @Test
    fun vecinaSaltaLasEscondidas() {
        val v = Vitrina().esconder(ids[1], true)
        assertEquals(ids[2], v.vecina(ids[0], 1)!!.id)
        assertEquals(ids[0], v.vecina(ids[2], -1)!!.id)
        assertNull(v.vecina(ids[0], -1))
        assertEquals(ids[0], v.vecina("natural", 1)!!.id)
    }

    @Test
    fun seGuardaYSeLeeIgual() {
        val v = Vitrina().mover("perla", 0).renombrar("coral", "Playa").esconder("morfeo", true)
        assertEquals(v, Vitrina.deJson(Vitrina.aJson(v)))
        assertEquals(Vitrina(), Vitrina.deJson(Vitrina.aJson(Vitrina())))
        assertEquals(Vitrina(), Vitrina.deJson(null))
        assertEquals(Vitrina(), Vitrina.deJson("{roto"))
        // un nombre guardado con espacios o vacío se limpia al leer
        assertEquals(Vitrina(nombres = mapOf("coral" to "Playa")), Vitrina.deJson("""{"nombres":{"coral":"  Playa ","agata":"   "}}"""))
    }

    // ------------------------------------------------------------------ efectos

    private val momento = LocalDateTime.of(2026, 12, 30, 18, 5)

    @Test
    fun ningunoDejaLaCamaraComoEs() {
        for (p in todas) {
            val op = OpcionesCamara()
            assertEquals(p.id, op.marcoDe(p), EfectoCamara.NINGUNO.marco(p, op, momento))
            assertEquals(p.id, op.efectosDe(p), EfectoCamara.NINGUNO.efectos(p, op, 5))
        }
        // y lo que le hayas tocado a la cámara sigue contando
        val sinFecha = OpcionesCamara(marco = false)
        assertEquals(Marco.Ninguno, EfectoCamara.NINGUNO.marco(cam("agata"), sinFecha, momento))
    }

    @Test
    fun fechaVaEnTodasYEnLaInstantaneaSeEscribeEnElPapel() {
        assertEquals(Marco.Fecha, EfectoCamara.FECHA.marco(cam("coral"), OpcionesCamara(), momento))
        assertEquals(Marco.Fecha, EfectoCamara.FECHA.marco(cam("agata"), OpcionesCamara(marco = false), momento))
        assertEquals(Marco.Cinta, EfectoCamara.FECHA.marco(cam("cinta90"), OpcionesCamara(), momento))
        val perla = EfectoCamara.FECHA.marco(cam("perla"), OpcionesCamara(papel = Marco.PAPELES[1].second), momento)
        assertTrue(perla is Marco.Instantanea)
        perla as Marco.Instantanea
        assertEquals(Maquetador.fechaCamara(momento), perla.texto)
        assertEquals("el papel que elegiste se queda", Marco.PAPELES[1].second, perla.papel)
    }

    @Test
    fun marcoPoneElBordeSalvoEnLasDePapel() {
        assertEquals(Marco.Borde(true, EfectoCamara.GROSOR_MARCO), EfectoCamara.MARCO.marco(cam("agata"), OpcionesCamara(), momento))
        assertTrue(EfectoCamara.MARCO.marco(cam("perla"), OpcionesCamara(), momento) is Marco.Instantanea)
        assertTrue(EfectoCamara.MARCO.marco(cam("hermes"), OpcionesCamara(), momento) is Marco.Despegable)
    }

    @Test
    fun luzSuenoYPolvoSumanSuEfecto() {
        val p = cam("agata")
        val luz = EfectoCamara.LUZ.efectos(p, OpcionesCamara(), 123)!!
        assertTrue(luz.fugas >= 0.8f)
        assertEquals(123, luz.semilla)
        assertEquals("lo demás de la cámara se queda", p.efectos.ccd, luz.ccd)
        val sueno = EfectoCamara.SUENO.efectos(p, OpcionesCamara(), 1)!!
        assertTrue(sueno.resplandor >= 0.55f && sueno.bruma >= 0.3f)
        val polvo = EfectoCamara.POLVO.efectos(p, OpcionesCamara(), 9)!!
        assertTrue(polvo.polvo >= 0.85f && polvo.grano >= 0.35f)
        // con el flash apagado en sus ajustes, la luz no lo vuelve a encender
        val sinFlash = EfectoCamara.LUZ.efectos(cam("onix"), OpcionesCamara(flash = false), 1)!!
        assertEquals(0f, sinFlash.destello)
    }

    @Test
    fun conLasPeliculasNoCuenta() {
        val p = Pelicula.TODAS.first { !it.esCamara }
        for (ef in EfectoCamara.entries) {
            assertEquals(Marco.Ninguno, ef.marco(p, OpcionesCamara(), momento))
            assertNull(ef.efectos(p, OpcionesCamara(), 3))
        }
    }

    @Test
    fun semillasDistintasYNombres() {
        assertNotEquals(EfectoCamara.semillaDe(1_767_000_000_000), EfectoCamara.semillaDe(1_767_000_000_001))
        assertEquals(EfectoCamara.LUZ, EfectoCamara.porNombre("LUZ"))
        assertEquals(EfectoCamara.NINGUNO, EfectoCamara.porNombre(null))
        assertEquals(EfectoCamara.NINGUNO, EfectoCamara.porNombre("ASCII"))
    }
}
