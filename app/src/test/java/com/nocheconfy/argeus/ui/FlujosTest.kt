package com.nocheconfy.argeus.ui

import androidx.compose.ui.semantics.getOrNull
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import com.nocheconfy.argeus.camara.Calidad
import com.nocheconfy.argeus.camara.ModoFabricante
import com.nocheconfy.argeus.logica.Marco
import com.nocheconfy.argeus.logica.Plantilla
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import com.nocheconfy.argeus.logica.Pelicula
import com.nocheconfy.argeus.logica.PlanDisparo
import com.nocheconfy.argeus.logica.Toma
import com.nocheconfy.argeus.ui.tema.Haptica
import com.nocheconfy.argeus.ui.tema.Sonido
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Recorridos completos de Argeus con comprobaciones: qué cambia en los datos, a qué pantalla se va y qué suena. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class FlujosTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun tocar(m: SemanticsMatcher) {
        compose.bajarHasta(m)
        compose.onAllNodes(m).onFirst().performClick()
        compose.waitForIdle()
    }
    private fun clic(etiqueta: String) = tocar(pulsar(etiqueta))
    /** Pulsa el obturador y deja pasar el tiempo del plan (la cuenta atrás o «varias» esperan con delay: el reloj de la prueba no corre solo). */
    private fun dispararYEsperar() {
        clic("Hacer la foto")
        compose.mainClock.advanceTimeBy(12_000)
        compose.waitForIdle()
    }
    private fun boton(texto: String) = tocar(hasText(texto) and hasClickAction())
    private fun atrasDelSistema() { compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; compose.waitForIdle() }
    private fun Banco.nuevas() = tomas.count { it.estado == Toma.Estado.NUEVA }
    private fun Banco.fuera() = tomas.count { it.estado == Toma.Estado.DESCARTADA }

    // ------------------------------------------------------------------ disparar

    @Test fun dispararAlMomento() {
        val b = compose.montar()
        val antes = b.tomas.size
        dispararYEsperar()
        assertEquals(antes + 1, b.tomas.size)
        assertEquals(15, b.acc.estado.value.fotosSesion)
        assertEquals(Toma.Estado.NUEVA, b.tomas.first().estado)
        assertEquals("la foto lleva la película elegida", "atica200", b.tomas.first().revelado.pelicula)
        assertTrue(Sonido.Obturador in b.sentidos.oidos)
        assertTrue(Haptica.Confirmar in b.sentidos.sentidas)
        assertFalse(b.acc.estado.value.disparando)
        compose.foto("flujos/disparar-al-momento")
    }

    @Test fun cuentaAtrasDeTres() {
        val b = compose.montar()
        clic("Cómo dispara: Al momento")
        assertEquals(HojaAbierta.Plan, b.nav.hoja)
        clic("Cuenta atrás de 3 s")
        assertNull("la hoja se cierra al elegir", b.nav.hoja)
        assertEquals(PlanDisparo.CuentaAtras(3), b.acc.estado.value.plan)
        b.sentidos.limpiar()
        val antes = b.tomas.size
        dispararYEsperar()
        assertEquals(antes + 1, b.tomas.size)
        assertEquals("un tic por número", 3, b.sentidos.oidos.count { it == Sonido.Cuenta })
        assertEquals(Sonido.Obturador, b.sentidos.oidos.last { it != Sonido.Cuenta })
    }

    @Test fun rafagaDeDiez() {
        val b = compose.montar()
        compose.runOnIdle { b.acc.plan(PlanDisparo.Rafaga()) }
        val antes = b.tomas.size
        dispararYEsperar()
        assertEquals(antes + PlanDisparo.Rafaga().momentos().size, b.tomas.size)
        assertTrue(Sonido.Rafaga in b.sentidos.oidos || Sonido.Obturador in b.sentidos.oidos)
        assertEquals("ids únicos", b.tomas.size, b.tomas.map { it.id }.toSet().size)
    }

    @Test fun variasConPausa() {
        val b = compose.montar()
        compose.runOnIdle { b.acc.plan(PlanDisparo.Varias()) }
        val antes = b.tomas.size
        dispararYEsperar()
        assertEquals(antes + PlanDisparo.Varias().momentos().size, b.tomas.size)
    }

    // ------------------------------------------------------------------ mandos de arriba

    @Test fun flashDaLaVuelta() {
        val b = compose.montar()
        clic("Sin flash"); assertEquals(Flash.AUTO, b.acc.flash.value)
        clic("Flash automático"); assertEquals(Flash.SI, b.acc.flash.value)
        compose.foto("flujos/flash-encendido")
        clic("Flash encendido"); assertEquals(Flash.NO, b.acc.flash.value)
    }

    @Test fun cambiarDePeliculaDeslizando() {
        val b = compose.montar()
        val antes = b.acc.estado.value.pelicula
        compose.onNode(hasContentDescription("Lo que ve la cámara")).performTouchInput { swipeLeft() }
        compose.waitForIdle()
        val despues = b.acc.estado.value.pelicula
        assertNotEquals(antes, despues)
        assertEquals(Pelicula.TODAS.indexOf(antes) + 1, Pelicula.TODAS.indexOf(despues))
        assertTrue(Sonido.Look in b.sentidos.oidos)
        compose.onNode(hasContentDescription("Lo que ve la cámara")).performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals(antes, b.acc.estado.value.pelicula)
    }

    @Test fun elegirPeliculaEnElCarrusel() {
        val b = compose.montar()
        val otra = Pelicula.TODAS.first { it.id != b.acc.estado.value.pelicula.id }
        clic("Usar ${otra.nombre}")
        assertEquals(otra.id, b.acc.estado.value.pelicula.id)
    }

    @Test fun girarLaCamara() {
        val b = compose.montar()
        clic("Usar la cámara de delante")
        assertTrue(b.acc.frontal.value)
        clic("Usar la cámara de atrás")
        assertFalse(b.acc.frontal.value)
    }

    @Test fun modoPro() {
        val b = compose.montar()
        clic("Mandos (Pro)")
        assertTrue(b.nav.mandos)
        clic("Tocar ISO")
        compose.foto("flujos/pro-iso")
        atrasDelSistema()
        assertFalse("atrás cierra los mandos", b.nav.mandos)
        assertEquals(Ruta.Visor, b.nav.actual)
    }

    // ------------------------------------------------------------------ la guía

    @Test fun guiaDeTuGaleriaHastaEncajar() {
        val b = compose.montar()
        clic("Elegir una guía de tu galería")
        assertEquals(HojaAbierta.Guias, b.nav.hoja)
        compose.foto("flujos/guia-1-hoja")
        clic("Usar esta guía")
        assertNull(b.nav.hoja)
        assertNotNull(b.acc.estado.value.guia)
        b.sentidos.limpiar()
        compose.runOnIdle { b.acc.leer(0.5f) }
        compose.waitForIdle()
        assertFalse(Sonido.Encaja in b.sentidos.oidos)
        compose.runOnIdle { b.acc.leer(0.9f) }
        compose.waitForIdle()
        assertTrue("al encajar suena", Sonido.Encaja in b.sentidos.oidos)
        compose.foto("flujos/guia-2-encaja")
        clic("Quitar la guía")
        assertNull(b.acc.estado.value.guia)
    }

    @Test fun guiaConFotoPropia() {
        val b = compose.montar()
        val antes = b.acc.guias.value.size
        compose.runOnIdle { b.nav.hoja = HojaAbierta.Guias }
        compose.waitForIdle()
        boton("Añadir de tu galería")
        assertEquals("guia-propia-${antes + 1}", b.acc.estado.value.guia?.id)
        assertEquals(antes + 1, b.acc.guias.value.size)
    }

    @Test fun losAjustesDeUnaCamaraSalenEnLaFoto() {
        val b = compose.montar()
        boton("Cámaras")
        clic("Usar Perla Instant")
        // tocar la cámara ya elegida abre sus ajustes
        clic("Ajustes de Perla Instant")
        assertEquals(HojaAbierta.Camara("perla"), b.nav.hoja)
        compose.foto("flujos/ajustes-de-camara")
        clic("Papel Negro")
        val negro = Marco.PAPELES.first { it.first == "Negro" }.second
        assertEquals(negro, b.acc.opciones.value["perla"]?.papel)
        compose.runOnIdle { b.nav.hoja = null }
        compose.waitForIdle()
        dispararYEsperar()
        assertEquals(Marco.Instantanea(papel = negro), b.tomas.first().revelado.marco)
        // sin la fecha, la compacta sale sin marco; y sin flash, sin destello
        clic("Usar Ágata 2 MP")
        compose.runOnIdle { b.acc.ponerOpciones("agata", com.nocheconfy.argeus.logica.OpcionesCamara(marco = false, flash = false)) }
        dispararYEsperar()
        val r = b.tomas.first().revelado
        assertEquals(Marco.Ninguno, r.marco)
        assertEquals(0f, r.efectosFinales().destello)
    }

    // ------------------------------------------------------------------ el carrete y la foto

    @Test fun carreteFotoYFavorita() {
        val b = compose.montar()
        clic("Abrir el carrete")
        assertEquals(Ruta.Carrete, b.nav.actual)
        assertTrue(Sonido.Abrir in b.sentidos.oidos)
        val primera = b.tomas.first { it.estado != Toma.Estado.DESCARTADA }
        tocar(SemanticsMatcher("primera foto") { n -> n.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.label?.startsWith("Abrir la foto") == true })
        assertTrue(b.nav.actual is Ruta.Foto)
        val id = (b.nav.actual as Ruta.Foto).id
        assertEquals(primera.id, id)
        val antes = b.toma(id).favorita
        clic(if (antes) "Quitar de favoritas" else "Marcar como favorita")
        assertEquals(!antes, b.toma(id).favorita)
        atrasDelSistema()
        assertEquals(Ruta.Carrete, b.nav.actual)
        atrasDelSistema()
        assertEquals(Ruta.Visor, b.nav.actual)
    }

    @Test fun fotoAPapeleraYDeshacer() {
        val b = compose.montar()
        val t = b.tomas.first { it.estado == Toma.Estado.GUARDADA }
        compose.runOnIdle { b.nav.ir(Ruta.Carrete); b.nav.ir(Ruta.Foto(t.id)) }
        compose.waitForIdle()
        val antes = b.fuera()
        boton("Papelera")
        assertEquals(antes + 1, b.fuera())
        assertEquals("Movida a la papelera", b.nav.aviso?.texto)
        compose.runOnIdle { b.nav.aviso?.alAccion?.invoke() }
        compose.waitForIdle()
        assertEquals(antes, b.fuera())
        assertEquals(Toma.Estado.GUARDADA, b.toma(t.id).estado)
    }

    // ------------------------------------------------------------------ repasar

    @Test fun repasarTodas() {
        val b = compose.montar()
        val n = b.nuevas()
        assertEquals(5, n)
        compose.runOnIdle { b.nav.ir(Ruta.Carrete) }
        compose.waitForIdle()
        boton("Repasar ahora")
        assertEquals(Ruta.Repaso, b.nav.actual)
        boton("Me quedo")
        boton("Fuera")
        assertEquals(3, b.nuevas())
        assertTrue(Sonido.Guardar in b.sentidos.oidos)
        assertTrue(Sonido.Pasar in b.sentidos.oidos)
        clic("Deshacer")
        assertEquals(4, b.nuevas())
        compose.foto("flujos/repaso-deshacer")
        clic("Quedarme con todas las que quedan")
        assertEquals(0, b.nuevas())
        compose.foto("flujos/repaso-final")
        boton("Volver al carrete")
        assertEquals(Ruta.Carrete, b.nav.actual)
    }

    // ------------------------------------------------------------------ revelar

    @Test fun revelarCambiarYGuardar() {
        val b = compose.montar()
        val t = b.tomas.first { it.estado == Toma.Estado.GUARDADA }
        compose.runOnIdle { b.nav.ir(Ruta.Carrete); b.nav.ir(Ruta.Foto(t.id)) }
        compose.waitForIdle()
        boton("Revelar")
        assertEquals(Ruta.Revelado(t.id), b.nav.actual)
        val otra = Pelicula.TODAS.first { it.id != t.revelado.pelicula && it != Pelicula.NATURAL }
        clic("Revelar con ${otra.nombre}")
        compose.mainClock.advanceTimeBy(800)
        compose.waitForIdle()
        assertEquals("se guarda solo", otra.id, b.toma(t.id).revelado.pelicula)
        clic("Deshacer")
        compose.mainClock.advanceTimeBy(800)
        compose.waitForIdle()
        assertEquals(t.revelado.pelicula, b.toma(t.id).revelado.pelicula)
        clic("Rehacer")
        compose.mainClock.advanceTimeBy(800)
        compose.waitForIdle()
        assertEquals(otra.id, b.toma(t.id).revelado.pelicula)
        clic("Marco")
        clic("Marco: Instantánea")
        clic("Recorte")
        clic("Recortar a 1:1")
        compose.foto("flujos/revelado-marco-recorte")
        b.sentidos.limpiar()
        boton("Guardar")
        compose.mainClock.advanceTimeBy(1200)
        compose.waitForIdle()
        assertTrue(t.id in b.acc.exportadas)
        assertTrue(Sonido.Revelar in b.sentidos.oidos)
    }

    // ------------------------------------------------------------------ papelera y ajustes

    @Test fun papeleraRecuperarYVaciar() {
        val b = compose.montar(Datos.lleno())
        compose.runOnIdle { b.nav.ir(Ruta.Ajustes) }
        compose.waitForIdle()
        clic("Abrir la papelera")
        assertEquals(Ruta.Papelera, b.nav.actual)
        val fuera = b.fuera()
        assertEquals(12, fuera)
        compose.onAllNodes(pulsar("Elegir esta foto")).onFirst().performClick()
        compose.waitForIdle()
        compose.onAllNodes(pulsar("Elegir esta foto")).onFirst().performClick()
        compose.waitForIdle()
        compose.foto("flujos/papelera-2-elegidas")
        boton("Recuperar 2")
        assertEquals(fuera - 2, b.fuera())
        assertEquals("2 fotos recuperadas", b.nav.aviso?.texto)
        boton("Vaciar")
        compose.foto("flujos/papelera-confirmar")
        boton("Cancelar")
        assertEquals(fuera - 2, b.fuera())
        boton("Vaciar")
        boton("Borrar")
        assertEquals(0, b.fuera())
        compose.foto("flujos/papelera-vacia")
    }

    @Test fun ajustesQueSeGuardan() {
        val b = compose.montar()
        compose.runOnIdle { b.nav.ir(Ruta.Ajustes) }
        compose.waitForIdle()
        clic("Cuadrícula")
        assertFalse(b.prefs.cuadricula)
        clic("Nivel")
        assertFalse(b.prefs.nivel)
        clic("Selfis como en un espejo")
        assertFalse(b.prefs.espejo)
        clic("Disparar sola al encajar")
        assertFalse(b.prefs.disparoSolo)
        clic("Vibración")
        assertFalse(b.sentidos.vibracion.value)
        clic("Sonidos")
        assertFalse(b.sentidos.sonido.value)
        compose.foto("flujos/ajustes-todo-apagado")
        atrasDelSistema()
        assertEquals(Ruta.Visor, b.nav.actual)
        compose.foto("flujos/visor-sin-cuadricula-ni-nivel")
    }

    @Test fun atrasDesdeCadaPagina() {
        val b = compose.montar()
        val t = b.tomas.first { it.estado == Toma.Estado.GUARDADA }
        for (r in listOf(Ruta.Carrete, Ruta.Ajustes, Ruta.Papelera, Ruta.Repaso, Ruta.Ordenar, Ruta.Vitrina, Ruta.Foto(t.id), Ruta.Revelado(t.id), Ruta.Collage(b.tomas.take(3).map { it.id }))) {
            compose.runOnIdle { b.nav.ir(r) }
            compose.waitForIdle()
            atrasDelSistema()
            assertEquals("atrás desde $r", Ruta.Visor, b.nav.actual)
        }
        compose.runOnIdle { b.nav.hoja = HojaAbierta.Plan }
        compose.waitForIdle()
        atrasDelSistema()
        assertNull("atrás cierra la hoja", b.nav.hoja)
    }

    // ------------------------------------------------------------------ cámaras de antes

    @Test fun camaraDeAntesConSuMarco() {
        val b = compose.montar()
        // «Cámaras» abre la primera de la vitrina, con su aparato entero
        boton("Cámaras")
        assertEquals("agata", b.acc.estado.value.pelicula.id)
        assertTrue(Sonido.Look in b.sentidos.oidos)
        dispararYEsperar()
        val t = b.tomas.first()
        assertEquals("agata", t.revelado.pelicula)
        assertEquals("la compacta pone la fecha naranja", Marco.Fecha, t.revelado.marco)
        // deslizar en la imagen pasa a la siguiente cámara (no a una película)
        compose.onNode(hasContentDescription("Lo que ve la cámara")).performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals("coral", b.acc.estado.value.pelicula.id)
        // una película no trae marco
        clic("Volver a las películas")
        assertEquals("vuelve a la última película", "atica200", b.acc.estado.value.pelicula.id)
        clic("Usar Egeo 400")
        dispararYEsperar()
        assertEquals(Marco.Ninguno, b.tomas.first().revelado.marco)
        compose.foto("flujos/camara-de-antes")
    }

    @Test fun revelarConUnaCamaraYVolverAPelicula() {
        val b = compose.montar()
        val t = b.tomas.first { it.estado == Toma.Estado.GUARDADA }
        compose.runOnIdle { b.nav.ir(Ruta.Revelado(t.id)) }
        compose.waitForIdle()
        clic("Revelar con Perla Instant")
        compose.mainClock.advanceTimeBy(800); compose.waitForIdle() // se guarda al parar de tocar
        assertTrue(b.toma(t.id).revelado.marco is Marco.Instantanea)
        clic("Revelar con Ática 200")
        compose.mainClock.advanceTimeBy(800); compose.waitForIdle()
        assertEquals("al dejar la cámara se va su marco", Marco.Ninguno, b.toma(t.id).revelado.marco)
    }

    // ------------------------------------------------------------------ pro

    @Test fun enfoqueAManoConLupaYVolverAAuto() {
        val b = compose.montar()
        compose.runOnIdle { b.nav.mandos = true }
        compose.waitForIdle()
        clic("Tocar Enfoque")
        assertEquals(Mando.ENFOQUE, b.acc.mandos.value.elegido)
        compose.onNode(hasContentDescription("Enfoque")).performSemanticsAction(SemanticsActions.SetProgress) { it(20f) }
        compose.waitForIdle()
        assertEquals(0.5f, b.acc.mandos.value.enfoque!!, 0.001f)
        assertEquals("20 cm", Mandos.distanciaTexto(0.5f, 10f))
        assertTrue("sale la lupa", compose.onAllNodes(hasText("Lupa · 20 cm")).fetchSemanticsNodes().isNotEmpty())
        compose.mainClock.advanceTimeBy(2000)
        compose.waitForIdle()
        assertTrue(compose.onAllNodes(hasText("Enfoque a mano")).fetchSemanticsNodes().isNotEmpty())
        // la calidad se queda al volver a automático
        clic("Guardar en RAW + JPEG")
        clic("Volver a automático")
        assertNull(b.acc.mandos.value.enfoque)
        assertEquals(Calidad.RAW, b.acc.mandos.value.calidad)
    }

    @Test fun calidadYModosDelFabricante() {
        val b = compose.montar()
        compose.runOnIdle { b.nav.mandos = true }
        compose.waitForIdle()
        assertTrue("sale el tamaño de la foto", compose.onAllNodes(hasText("JPEG · 12,5 MP")).fetchSemanticsNodes().isNotEmpty())
        clic("Guardar en Ultra HDR")
        assertEquals(Calidad.ULTRA_HDR, b.acc.mandos.value.calidad)
        assertTrue("lo dice arriba, sin tapar el obturador", compose.onAllNodes(hasText("Ultra HDR")).fetchSemanticsNodes().size >= 2)
        assertNull(b.nav.aviso)
        clic("Modo Noche del fabricante")
        assertEquals(ModoFabricante.NOCHE, b.acc.mandos.value.modo)
        assertEquals("con un modo del fabricante, JPEG", Calidad.MAXIMA, b.acc.mandos.value.calidad)
        assertTrue(compose.onAllNodes(hasText("Noche")).fetchSemanticsNodes().size >= 2)
        clic("Guardar en RAW + JPEG")
        assertEquals("RAW quita el modo", ModoFabricante.NINGUNO, b.acc.mandos.value.modo)
        clic("Modo HDR del fabricante")
        clic("Modo HDR del fabricante")
        assertEquals("tocar otra vez lo quita", ModoFabricante.NINGUNO, b.acc.mandos.value.modo)
    }

    // ------------------------------------------------------------------ collage

    @Test fun collageDePrincipioAFin() {
        val b = compose.montar(inicio = listOf(Ruta.Visor, Ruta.Carrete))
        clic("Hacer un collage")
        assertTrue(compose.onAllNodes(hasText("Elige las fotos")).fetchSemanticsNodes().isNotEmpty())
        val elegibles = { compose.onAllNodes(pulsar("Añadir al collage")) }
        repeat(4) { elegibles().onFirst().performClick(); compose.waitForIdle() }
        // quitar una y volver a ponerla (va al final)
        compose.onAllNodes(pulsar("Quitar del collage")).onFirst().performClick()
        compose.waitForIdle()
        assertTrue(compose.onAllNodes(hasText("3 fotos")).fetchSemanticsNodes().isNotEmpty())
        elegibles().onFirst().performClick()
        compose.waitForIdle()
        boton("Hacer collage")
        val r = b.nav.actual
        assertTrue("abre el collage: $r", r is Ruta.Collage)
        val ids = (r as Ruta.Collage).ids
        assertEquals(4, ids.size)
        assertEquals(4, ids.toSet().size)
        // cada plantilla, y que se queda elegida
        for (p in Plantilla.entries) {
            clic("Plantilla ${p.nombre}")
            assertTrue("${p.nombre} elegida", compose.onAllNodes(pulsar("Plantilla ${p.nombre}") and estado("Elegida")).fetchSemanticsNodes().isNotEmpty())
        }
        clic("Plantilla Cuadrícula")
        boton("9:16")
        clic("Fondo blanco")
        clic("Otra forma")
        // cambiar de sitio la 1 y la 3
        clic("Foto 1 del collage")
        assertTrue(compose.onAllNodes(estado("Elegida para mover")).fetchSemanticsNodes().isNotEmpty())
        clic("Foto 3 del collage")
        assertTrue(compose.onAllNodes(estado("Elegida para mover")).fetchSemanticsNodes().isEmpty())
        compose.foto("flujos/collage-antes-de-guardar")
        b.sentidos.limpiar()
        boton("Guardar en la galería")
        compose.mainClock.advanceTimeBy(2000)
        compose.waitForIdle()
        assertEquals(1, b.acc.collages.size)
        val c = b.acc.collages.first()
        assertEquals(listOf(ids[2], ids[1], ids[0], ids[3]), c.fotos)
        assertEquals(com.nocheconfy.argeus.logica.FormatoCollage.HISTORIA, c.formato)
        assertEquals(Plantilla.CUADRICULA, c.plantilla)
        assertEquals(1, c.variante)
        assertTrue(c.fondoClaro)
        assertTrue(Sonido.Revelar in b.sentidos.oidos)
        assertEquals("Collage guardado en tu galería", b.nav.aviso?.texto)
    }

    @Test fun collageConMuchasFotosYPlantillasQueNoCaben() {
        val b = compose.montar(Datos.lleno(), inicio = listOf(Ruta.Visor, Ruta.Carrete))
        clic("Hacer un collage")
        repeat(10) { compose.onAllNodes(pulsar("Añadir al collage")).onFirst().performClick(); compose.waitForIdle() }
        assertEquals("la décima no entra", "Como mucho 9 fotos por collage", b.nav.aviso?.texto)
        assertTrue(Sonido.Error in b.sentidos.oidos)
        boton("Hacer collage")
        assertEquals(9, (b.nav.actual as Ruta.Collage).ids.size)
        // el fotomatón (hasta 4) no se puede elegir; la cuadrícula sigue
        compose.onNode(pulsar("Plantilla Fotomatón")).performClick()
        compose.waitForIdle()
        assertTrue(compose.onAllNodes(pulsar("Plantilla Cuadrícula") and estado("Elegida")).fetchSemanticsNodes().isNotEmpty())
        // atrás vuelve al carrete sin el modo de elegir
        atrasDelSistema()
        assertEquals(Ruta.Carrete, b.nav.actual)
        assertTrue(compose.onAllNodes(hasText("Elige las fotos")).fetchSemanticsNodes().isEmpty())
    }

    @Test fun elegirParaCollageSeCancelaConAtras() {
        val b = compose.montar(inicio = listOf(Ruta.Visor, Ruta.Carrete))
        clic("Hacer un collage")
        compose.onAllNodes(pulsar("Añadir al collage")).onFirst().performClick()
        compose.waitForIdle()
        atrasDelSistema()
        assertEquals("atrás solo deja de elegir", Ruta.Carrete, b.nav.actual)
        assertTrue(compose.onAllNodes(pulsar("Añadir al collage")).fetchSemanticsNodes().isEmpty())
        // con la elección cancelada, tocar una foto la abre
        compose.onAllNodes(hasContentDescription("Foto")).onFirst().performClick()
        compose.waitForIdle()
        assertTrue(b.nav.actual is Ruta.Foto)
    }
}
