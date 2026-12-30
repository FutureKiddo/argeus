package com.nocheconfy.argeus.ui

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import com.nocheconfy.argeus.logica.Pelicula
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Las capturas de la tienda: un móvil de 411 × 891 dp a 2,625× (≈ 1080 × 2340, luego se ajusta al píxel), letra normal,
 * solo escenas pintadas por nosotros. Salen en build/capturas/tienda/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-420dpi")
class TiendaTest {
    @get:Rule val compose = createComposeRule()

    /** Lo que se calcula fuera del hilo principal («Así sale», las muestras de color): se le da su rato. */
    private fun esperarFuera() {
        repeat(40) { Thread.sleep(100); compose.waitForIdle() }
    }

    @Test fun buscarFoto() {
        val b = compose.montar()
        compose.runOnIdle { b.acc.buscarAlInstante() }
        esperarFuera()
        compose.foto("tienda/01-buscar-foto")
    }

    @Test fun encuadreElegido() {
        val b = compose.montar()
        compose.runOnIdle { b.acc.buscarAlInstante(elegido = 0) }
        compose.waitForIdle()
        compose.foto("tienda/02-encuadre")
    }

    @Test fun camaras() {
        val b = compose.montar()
        compose.onNode(hasText("Cámaras") and hasClickAction()).performClick()
        compose.waitForIdle()
        compose.runOnIdle { b.acc.pelicula(Pelicula.porId("nacar")) }
        esperarFuera()
        compose.foto("tienda/03-camaras")
    }

    @Test fun ajustesDeCamara() {
        val b = compose.montar()
        compose.runOnIdle { b.acc.pelicula(Pelicula.porId("cinta90")); b.nav.hoja = HojaAbierta.Camara("cinta90") }
        esperarFuera()
        compose.foto("tienda/04-ajustes-camara")
    }

    @Test fun pro() {
        val b = compose.montar()
        compose.runOnIdle { b.nav.mandos = true; b.acc.ponerMandos(Mandos(elegido = Mando.BLANCO, blanco = 5500)) }
        compose.waitForIdle()
        compose.foto("tienda/05-pro")
    }
}
