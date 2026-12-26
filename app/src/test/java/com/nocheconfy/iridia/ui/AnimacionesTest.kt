package com.nocheconfy.iridia.ui

import androidx.compose.ui.semantics.getOrNull
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performSemanticsAction
import com.nocheconfy.iridia.logica.Guia
import com.nocheconfy.iridia.ui.demo.Poses
import com.nocheconfy.iridia.ui.demo.dePose
import com.nocheconfy.iridia.logica.Toma
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Fotogramas en mitad de cada animación de Iridia (el reloj se para y avanza a mano), para ver que no hay
 * saltos, cosas que se pisan ni huecos raros entre un estado y otro.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class AnimacionesTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun fotogramas(nombre: String, n: Int, pasoMs: Long) {
        repeat(n) { i ->
            compose.foto("animaciones/$nombre/${"%02d".format(i)}")
            compose.mainClock.advanceTimeBy(pasoMs)
        }
    }

    private fun quieto() { compose.mainClock.advanceTimeBy(2500) }
    private fun parado(): Banco { compose.mainClock.autoAdvance = false; return compose.montar().also { quieto() } }
    private fun tocar(m: SemanticsMatcher) { compose.bajarHasta(m); compose.onAllNodes(m).onFirst().performClick() }

    @Test fun entradaDelVisor() {
        compose.mainClock.autoAdvance = false
        compose.montar()
        fotogramas("01-entrada-visor", 12, 60)
    }

    @Test fun obturadorYDestello() {
        parado()
        tocar(pulsar("Hacer la foto"))
        fotogramas("02-obturador-destello", 14, 30)
    }

    @Test fun cuentaAtras() {
        val b = parado()
        compose.runOnIdle { b.acc.plan(com.nocheconfy.iridia.logica.PlanDisparo.CuentaAtras(3)) }
        quieto()
        tocar(pulsar("Hacer la foto"))
        fotogramas("03-cuenta-atras", 16, 220)
    }

    @Test fun cambioDePelicula() {
        parado()
        compose.onNode(hasContentDescription("Lo que ve la cámara")).performTouchInput {
            down(center); moveBy(Offset(-120f, 0f)); moveBy(Offset(-120f, 0f)); up()
        }
        fotogramas("04-cambio-pelicula", 14, 50)
    }

    @Test fun guiaQueVaEncajando() {
        val b = parado()
        compose.runOnIdle { b.acc.usarGuia(Guia.dePose(Poses.TODAS.first())) }
        quieto()
        for ((i, p) in listOf(0.2f, 0.45f, 0.62f, 0.75f, 0.85f, 0.95f).withIndex()) {
            compose.runOnIdle { b.acc.leer(p) }
            fotogramas("05-guia-encajando/${i}-${(p * 100).toInt()}", 4, 80)
        }
    }

    @Test fun visorACarrete() {
        parado()
        tocar(pulsar("Abrir el carrete"))
        fotogramas("06-visor-a-carrete", 16, 40)
        quieto()
        tocar(pulsar("Volver"))
        fotogramas("07-carrete-a-visor", 12, 40)
    }

    @Test fun miniaturaQueCreceHastaLaFoto() {
        val b = compose.montar(inicio = listOf(Ruta.Visor, Ruta.Carrete))
        compose.mainClock.autoAdvance = false
        quieto()
        tocar(SemanticsMatcher("primera foto") { n -> n.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.label?.startsWith("Abrir la foto") == true })
        fotogramas("08-miniatura-a-foto", 16, 35)
        quieto()
        check(b.nav.actual is Ruta.Foto)
        tocar(pulsar("Volver"))
        fotogramas("09-foto-a-miniatura", 16, 35)
    }

    @Test fun repasoArrastrandoLaTarjeta() {
        compose.montar(inicio = listOf(Ruta.Visor, Ruta.Carrete, Ruta.Repaso))
        compose.mainClock.autoAdvance = false
        quieto()
        val tarjeta = compose.onAllNodes(SemanticsMatcher("tarjeta") { n -> n.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.CustomActions)?.any { it.label == "Me quedo" } == true }).onFirst()
        tarjeta.performTouchInput { down(center); moveBy(Offset(80f, 0f)) }
        compose.mainClock.advanceTimeBy(100)
        compose.foto("animaciones/10-repaso-arrastre/00-un-poco")
        tarjeta.performTouchInput { moveBy(Offset(220f, 30f)) }
        compose.mainClock.advanceTimeBy(100)
        compose.foto("animaciones/10-repaso-arrastre/01-sello-me-quedo")
        tarjeta.performTouchInput { up() }
        fotogramas("10-repaso-arrastre/02-sale", 12, 40)
        quieto()
        tocar(hasText("Fuera") and hasClickAction())
        fotogramas("11-repaso-fuera", 12, 40)
        quieto()
        tocar(pulsar("Deshacer"))
        fotogramas("12-repaso-deshacer", 12, 40)
    }

    @Test fun hojaDeGuias() {
        parado()
        tocar(pulsar("Elegir una guía de tu galería"))
        fotogramas("13-hoja-guias", 14, 40)
        quieto()
        tocar(pulsar("Usar esta guía"))
        fotogramas("14-guia-puesta", 10, 40)
    }

    @Test fun herramientasDelRevelado() {
        val t = Datos.tipico().first { it.estado == Toma.Estado.GUARDADA }
        compose.mainClock.autoAdvance = false
        compose.montar(inicio = listOf(Ruta.Visor, Ruta.Carrete, Ruta.Foto(t.id), Ruta.Revelado(t.id)))
        quieto()
        tocar(pulsar("Luz"))
        fotogramas("15-revelado-a-luz", 10, 40)
        quieto()
        tocar(pulsar("Película"))
        fotogramas("16-revelado-a-pelicula", 10, 40)
    }

    @Test fun modoPro() {
        parado()
        tocar(pulsar("Mandos (Pro)"))
        fotogramas("17-modo-pro", 14, 40)
    }

    @Test fun papeleraElegir() {
        compose.montar(Datos.lleno(), inicio = listOf(Ruta.Visor, Ruta.Ajustes, Ruta.Papelera))
        compose.mainClock.autoAdvance = false
        quieto()
        compose.onAllNodes(pulsar("Elegir esta foto")).onFirst().performClick()
        fotogramas("18-papelera-elegir", 10, 40)
        quieto()
        tocar(hasText("Vaciar") and hasClickAction())
        fotogramas("19-papelera-confirmar", 10, 40)
    }

    @Test fun interruptorDeAjustes() {
        compose.montar(inicio = listOf(Ruta.Visor, Ruta.Ajustes))
        compose.mainClock.autoAdvance = false
        quieto()
        tocar(pulsar("Cuadrícula"))
        fotogramas("20-interruptor", 10, 30)
    }

    @Test fun avisoConDeshacer() {
        val t = Datos.tipico().first { it.estado == Toma.Estado.GUARDADA }
        compose.montar(inicio = listOf(Ruta.Visor, Ruta.Carrete, Ruta.Foto(t.id)))
        compose.mainClock.autoAdvance = false
        quieto()
        tocar(hasText("Papelera") and hasClickAction())
        fotogramas("21-aviso-papelera", 12, 40)
    }

    @Test fun peliculasACamaras() {
        parado()
        tocar(hasText("Cámaras") and hasClickAction())
        fotogramas("22-peliculas-a-camaras", 12, 40)
        quieto()
        tocar(pulsar("Usar Nácar"))
        fotogramas("23-camara-elegida", 12, 60)
    }

    @Test fun enfoqueConLupa() {
        val b = parado()
        compose.runOnIdle { b.nav.mandos = true }
        quieto()
        tocar(pulsar("Tocar Enfoque"))
        quieto()
        compose.onNode(hasContentDescription("Enfoque")).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(28f) }
        fotogramas("24-lupa-entra", 10, 50)
        compose.mainClock.advanceTimeBy(900)
        fotogramas("25-lupa-sale", 10, 50)
    }

    @Test fun carreteEligiendo() {
        compose.mainClock.autoAdvance = false
        compose.montar(inicio = listOf(Ruta.Visor, Ruta.Carrete))
        quieto()
        tocar(pulsar("Hacer un collage"))
        fotogramas("26-carrete-elegir", 10, 40)
        quieto()
        repeat(2) { compose.onAllNodes(pulsar("Añadir al collage")).onFirst().performClick(); compose.mainClock.advanceTimeBy(500) }
        compose.onAllNodes(pulsar("Añadir al collage")).onFirst().performClick()
        fotogramas("27-carrete-tercera", 10, 40)
    }

    @Test fun collagePlantillasYCambio() {
        val ids = Datos.tipico().filter { it.estado != Toma.Estado.DESCARTADA }.take(4).map { it.id }
        compose.mainClock.autoAdvance = false
        compose.montar(inicio = listOf(Ruta.Visor, Ruta.Carrete, Ruta.Collage(ids)))
        quieto()
        tocar(pulsar("Plantilla Instantáneas"))
        fotogramas("28-collage-a-instantaneas", 12, 50)
        quieto()
        tocar(pulsar("Plantilla Revista"))
        fotogramas("29-collage-a-revista", 12, 50)
        quieto()
        tocar(hasText("9:16") and hasClickAction())
        fotogramas("30-collage-a-historia", 12, 50)
        quieto()
        tocar(pulsar("Foto 1 del collage"))
        quieto()
        tocar(pulsar("Foto 2 del collage"))
        fotogramas("31-collage-cambio", 12, 50)
    }
}
