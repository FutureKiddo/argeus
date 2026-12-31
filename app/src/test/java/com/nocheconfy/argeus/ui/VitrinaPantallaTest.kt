package com.nocheconfy.argeus.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import com.nocheconfy.argeus.logica.Pelicula
import com.nocheconfy.argeus.logica.Vitrina
import com.nocheconfy.argeus.ui.tema.Sonido
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** La vitrina de cámaras: llegar desde el aparato, usar una, ordenarlas, ponerles nombre y esconderlas. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class VitrinaPantallaTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun tocar(m: SemanticsMatcher) {
        compose.bajarHasta(m)
        compose.onAllNodes(m).onFirst().performClick()
        compose.waitForIdle()
    }
    private fun clic(etiqueta: String) = tocar(pulsar(etiqueta))
    private fun boton(texto: String) = tocar(hasText(texto) and hasClickAction())
    private fun abrir(): Banco = compose.montar(inicio = listOf(Ruta.Visor, Ruta.Vitrina))
    private fun Banco.ids() = acc.vitrina.value.ordenadas().map { it.id }

    @Test fun seLlegaDesdeElAparatoYUsarUnaVuelveALaCamara() {
        val b = compose.montar()
        boton("Cámaras")
        assertEquals("agata", b.acc.estado.value.pelicula.id)
        clic("Vitrina")
        assertEquals(Ruta.Vitrina, b.nav.actual)
        compose.onNode(hasContentDescription("Tus cámaras: 17 de 17 en la fila")).assertExists()
        compose.onNode(pulsar("Elegir Ágata 2 MP")).assertExists()
        compose.foto("vitrina/1-baldas")
        clic("Elegir Bronce B/N")
        assertEquals("bronce", b.acc.estado.value.pelicula.id)
        assertEquals(Ruta.Visor, b.nav.actual)
        assertTrue(Sonido.Look in b.sentidos.oidos)
    }

    @Test fun ponerleNombreYVolverAlDeFabrica() {
        val b = abrir()
        clic("Cambiar el nombre de Coral Zoom")
        compose.onNode(hasContentDescription("Nombre de la cámara")).performTextInput("  Mi   naranja ")
        compose.waitForIdle()
        compose.foto("vitrina/2-nombre")
        boton("Guardar")
        assertEquals("se guarda limpio", "Mi naranja", b.acc.vitrina.value.nombres["coral"])
        compose.onNode(pulsar("Elegir Mi naranja")).assertExists()
        // ya tocada: se puede volver al nombre de fábrica desde su panel
        clic("Cambiar el nombre de Mi naranja")
        boton("Volver a «Coral Zoom»")
        assertFalse("coral" in b.acc.vitrina.value.nombres)
        compose.onNode(pulsar("Elegir Coral Zoom")).assertExists()
    }

    @Test fun unNombreLargoSeCortaYCancelarNoCambiaNada() {
        val b = abrir()
        clic("Cambiar el nombre de Nácar")
        compose.onNode(hasContentDescription("Nombre de la cámara")).performTextInput("La cámara de la abuela en verano")
        boton("Guardar")
        val n = b.acc.vitrina.value.nombres.getValue("nacar")
        assertTrue(n.length <= Vitrina.MAX_NOMBRE)
        assertEquals("La cámara de la ab", n)
        clic("Cambiar el nombre de $n")
        compose.onNode(hasContentDescription("Nombre de la cámara")).performTextInput(" otra")
        boton("Cancelar")
        assertEquals(n, b.acc.vitrina.value.nombres["nacar"])
    }

    @Test fun esconderYSacarALaFila() {
        val b = abrir()
        boton("Esconder")
        clic("Esconder Ágata 2 MP")
        clic("Esconder Ónix Flash")
        assertEquals(setOf("agata", "onix"), b.acc.vitrina.value.escondidas)
        compose.onNode(hasContentDescription("Tus cámaras: 15 de 17 en la fila")).assertExists()
        compose.foto("vitrina/3-esconder")
        clic("Sacar Ónix Flash a la fila")
        assertEquals(setOf("agata"), b.acc.vitrina.value.escondidas)
        boton("Hecho")
        // fuera de «Esconder», tocar una escondida la usa (y sigue escondida de la fila)
        clic("Elegir Ágata 2 MP")
        assertEquals("agata", b.acc.estado.value.pelicula.id)
        assertEquals(setOf("agata"), b.acc.vitrina.value.escondidas)
    }

    @Test fun laUltimaNoSeDejaEsconder() {
        val b = abrir()
        boton("Esconder")
        Pelicula.CAMARAS.dropLast(1).forEach { clic("Esconder ${it.nombre}") }
        assertEquals(16, b.acc.vitrina.value.escondidas.size)
        b.sentidos.limpiar()
        clic("Esconder ${Pelicula.CAMARAS.last().nombre}")
        assertEquals(16, b.acc.vitrina.value.escondidas.size)
        assertEquals("Deja al menos una cámara en la fila", b.nav.aviso?.texto)
        assertTrue(Sonido.Error in b.sentidos.oidos)
    }

    @Test fun moverConLasAccionesDeTalkBack() {
        val b = abrir()
        compose.onNode(pulsar("Elegir Ágata 2 MP")).performCustomAccessibilityActionWithLabel("Mover después")
        compose.waitForIdle()
        assertEquals(listOf("coral", "agata", "nacar"), b.ids().take(3))
        compose.onNode(pulsar("Elegir Ceres 100")).performCustomAccessibilityActionWithLabel("Mover antes")
        compose.waitForIdle()
        assertEquals(listOf("ceres", "hermes"), b.ids().takeLast(2))
        compose.onNode(pulsar("Elegir Brisa 5")).performCustomAccessibilityActionWithLabel("Esconder")
        compose.waitForIdle()
        assertEquals(setOf("brisa"), b.acc.vitrina.value.escondidas)
        compose.onNode(pulsar("Elegir Brisa 5")).performCustomAccessibilityActionWithLabel("Cambiar el nombre")
        compose.waitForIdle()
        compose.onNode(hasContentDescription("Nombre de la cámara")).assertExists()
    }

    @Test fun arrastrarLaCambiaDeSitio() {
        val b = abrir()
        compose.onNode(pulsar("Elegir Ágata 2 MP")).performTouchInput {
            down(center)
            advanceEventTime(900)
            // algo más de una cámara y media a la derecha: cae en el hueco de la tercera
            val paso = width * 1.6f / 12f
            repeat(12) { moveBy(Offset(paso, 0f), delayMillis = 16) }
            up()
        }
        compose.waitForIdle()
        assertEquals(listOf("coral", "nacar", "agata", "brisa"), b.ids().take(4))
        // al soltar no la elige: solo la cambia de sitio
        assertEquals(Ruta.Vitrina, b.nav.actual)
        assertEquals("atica200", b.acc.estado.value.pelicula.id)
    }

    @Test fun dejarlaComoVeniaYDeshacer() {
        val b = abrir()
        compose.onNode(pulsar("Elegir Ágata 2 MP")).performCustomAccessibilityActionWithLabel("Mover después")
        compose.waitForIdle()
        val tocada = b.acc.vitrina.value
        assertTrue(tocada.tocada)
        boton("Dejarla como venía")
        assertEquals(Vitrina(), b.acc.vitrina.value)
        assertEquals("Vitrina como venía", b.nav.aviso?.texto)
        compose.runOnIdle { b.nav.aviso?.alAccion?.invoke() }
        compose.waitForIdle()
        assertEquals(tocada, b.acc.vitrina.value)
    }

    @Test fun laFilaDelAparatoSigueTuVitrina() {
        val b = abrir()
        compose.onNode(pulsar("Elegir Ágata 2 MP")).performCustomAccessibilityActionWithLabel("Esconder")
        clic("Cambiar el nombre de Coral Zoom")
        compose.onNode(hasContentDescription("Nombre de la cámara")).performTextInput("Naranjita")
        boton("Guardar")
        atras()
        assertEquals(Ruta.Visor, b.nav.actual)
        // «Cámaras» abre la primera a la vista (Ágata está escondida), ya con tu nombre
        boton("Cámaras")
        assertEquals("coral", b.acc.estado.value.pelicula.id)
        compose.onAllNodes(pulsar("Ajustes de Naranjita")).onFirst().assertExists()
        assertTrue(compose.onAllNodes(pulsar("Usar Ágata 2 MP")).fetchSemanticsNodes().isEmpty())
        compose.foto("vitrina/4-fila-del-aparato")
    }

    private fun atras() { compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; compose.waitForIdle() }
}
