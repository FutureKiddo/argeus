package com.nocheconfy.argeus.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.Lifecycle
import com.nocheconfy.argeus.logica.Carpetas
import com.nocheconfy.argeus.logica.FotoGaleria
import com.nocheconfy.argeus.ui.demo.GaleriaDemo
import com.nocheconfy.argeus.ui.tema.Haptica
import com.nocheconfy.argeus.ui.tema.Sonido
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.coroutines.EmptyCoroutineContext

/**
 * «Ordenar fotos» con la galería de demostración (18 fotos: la cámara, capturas, WhatsApp, descargas y dos carpetas
 * tuyas). La de arriba es un café de la cámara (ML Kit «ve» comida), luego un retrato y luego una captura.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class OrdenarPantallaTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun tocar(m: SemanticsMatcher) {
        compose.bajarHasta(m)
        compose.onAllNodes(m).onFirst().performClick()
        compose.waitForIdle()
    }
    private fun clic(etiqueta: String) = tocar(pulsar(etiqueta))
    private fun boton(texto: String) = tocar(hasText(texto) and hasClickAction())
    private fun atrasDelSistema() { compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; compose.waitForIdle() }
    private fun quedan(n: Int) = compose.onNode(hasContentDescription("Quedan $n")).assertExists()
    private fun hay(texto: String) = compose.onAllNodes(hasText(texto)).onFirst().assertExists()
    private fun noHay(texto: String) = compose.onAllNodes(hasText(texto)).assertCountEquals(0)
    private val carta = SemanticsMatcher("la carta de arriba") { n ->
        n.config.getOrNull(SemanticsActions.CustomActions)?.any { it.label == "A la papelera" } == true
    }

    private fun abrir(
        galeria: GaleriaDemo = GaleriaDemo(trabajo = EmptyCoroutineContext),
        galeriaDeApp: Galeria = galeria,
    ): Banco {
        val b = compose.montar(inicio = listOf(Ruta.Visor, Ruta.Carrete), galeria = galeria, galeriaDeApp = galeriaDeApp)
        clic("Ordenar las fotos del móvil")
        assertEquals(Ruta.Ordenar, b.nav.actual)
        return b
    }

    @Test fun seAbreDesdeElCarreteConLaMasNuevaArriba() {
        abrir()
        quedan(18)
        // la de arriba es comida: su carpeta sugerida sale en la carta
        compose.onNode(pulsar("A Comida")).assertExists()
        hay("Parece comida")
        hay("Me la quedo")
        noHay("Aplicar 1")
        compose.foto("ordenar/01-monton")
    }

    @Test fun losBotonesYDeshacer() {
        val b = abrir()
        boton("Papelera")
        quedan(17)
        hay("Aplicar 1")
        assertTrue(Sonido.Pasar in b.sentidos.oidos)
        assertTrue(Haptica.Rechazar in b.sentidos.sentidas)
        clic("Deshacer")
        quedan(18)
        noHay("Aplicar 1")
        boton("Me la quedo")
        quedan(17)
        // quedársela donde está no espera a «Aplicar»
        noHay("Aplicar 1")
        clic("A Favoritas")
        quedan(16)
        hay("Aplicar 1")
        assertTrue(Sonido.Guardar in b.sentidos.oidos)
    }

    @Test fun deslizarEnLasTresDirecciones() {
        val b = abrir()
        compose.onAllNodes(carta).onFirst().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        quedan(17)
        compose.onAllNodes(carta).onFirst().performTouchInput { swipeRight() }
        compose.waitForIdle()
        quedan(16)
        compose.onAllNodes(carta).onFirst().performTouchInput { swipeUp() }
        compose.waitForIdle()
        quedan(15)
        // un arrastre corto vuelve a su sitio
        compose.onAllNodes(carta).onFirst().performTouchInput { down(center); moveBy(Offset(60f, 0f)); up() }
        compose.waitForIdle()
        quedan(15)
        hay("Aplicar 2")
        boton("Aplicar 2")
        val l = b.galeria.lotes.single()
        assertEquals(listOf(1001L), l.papelera.map { it.id })
        assertEquals(mapOf(Carpetas.FAVORITA to listOf(1003L)), l.mover.mapValues { (_, v) -> v.map { it.id } })
        assertEquals("las que te quedas y las movidas no vuelven a salir", setOf(1002L, 1003L), b.galeria.yaVistas())
    }

    @Test fun arrastrarEnseñaAdondeVa() {
        val b = abrir()
        compose.mainClock.autoAdvance = false
        val c = compose.onAllNodes(carta).onFirst()
        c.performTouchInput { down(center); moveBy(Offset(150f, 0f)); moveBy(Offset(200f, 0f)) }
        compose.mainClock.advanceTimeBy(120)
        compose.foto("ordenar/02-arrastre-derecha")
        assertTrue("al cruzar el umbral vibra", Haptica.Umbral in b.sentidos.sentidas)
        c.performTouchInput { moveBy(Offset(-700f, 0f)) }
        compose.mainClock.advanceTimeBy(120)
        compose.foto("ordenar/03-arrastre-papelera")
        c.performTouchInput { moveBy(Offset(350f, -520f)) }
        compose.mainClock.advanceTimeBy(120)
        compose.foto("ordenar/04-arrastre-favoritas")
        c.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1500)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        quedan(17)
        hay("Aplicar 1")
    }

    @Test fun laSugerenciaYUnaCarpetaElegida() {
        val b = abrir()
        // el café va a Comida tocando su sugerencia
        clic("A Comida")
        quedan(17)
        // el retrato, a Viajes: se elige la carpeta abajo y el botón lo dice
        clic("Viajes")
        compose.onNode(hasText("Viajes") and isSelected()).assertExists()
        hay("A Viajes")
        compose.foto("ordenar/05-carpeta-elegida")
        boton("A Viajes")
        hay("Aplicar 2")
        boton("Aplicar 2")
        val l = b.galeria.lotes.single()
        assertEquals(mapOf("Comida" to listOf(1001L), "Viajes" to listOf(1002L)), l.mover.mapValues { (_, v) -> v.map { it.id } })
        assertEquals("Pictures/Comida/", b.galeria.lista.first { it.id == 1001L }.carpeta)
        noHay("Aplicar 2")
        quedan(16)
    }

    @Test fun enModoSugeridaCadaUnaASuSitio() {
        val b = abrir()
        clic("Sugerida")
        hay("A Comida")
        repeat(3) { compose.onAllNodes(carta).onFirst().performTouchInput { swipeRight() }; compose.waitForIdle() }
        quedan(15)
        boton("Aplicar 2")
        // la captura ya estaba en Screenshots: se queda donde está
        assertEquals(mapOf("Comida" to listOf(1001L), "Personas" to listOf(1002L)), b.galeria.lotes.single().mover.mapValues { (_, v) -> v.map { it.id } })
    }

    @Test fun salirConCambiosPregunta() {
        val b = abrir()
        boton("Papelera")
        clic("Volver")
        hay("Tienes 1 cambio sin aplicar")
        compose.foto("ordenar/06-salir-sin-aplicar")
        boton("Salir sin aplicar")
        assertEquals(Ruta.Carrete, b.nav.actual)
        assertTrue("nada se ha tocado", b.galeria.lotes.isEmpty())
        assertTrue(b.galeria.yaVistas().isEmpty())
        // quedársela tal cual sí se recuerda, aunque se salga sin más
        clic("Ordenar las fotos del móvil")
        quedan(18)
        boton("Me la quedo")
        atrasDelSistema()
        assertEquals(Ruta.Carrete, b.nav.actual)
        assertEquals(setOf(1001L), b.galeria.yaVistas())
        clic("Ordenar las fotos del móvil")
        quedan(17)
    }

    @Test fun aplicarAntesDeSalir() {
        val b = abrir()
        boton("Papelera")
        atrasDelSistema()
        hay("Tienes 1 cambio sin aplicar")
        boton("Aplicar y salir")
        assertEquals(Ruta.Carrete, b.nav.actual)
        assertEquals(listOf(1001L), b.galeria.lotes.single().papelera.map { it.id })
        assertEquals(17, b.galeria.lista.size)
    }

    @Test fun unaCarpetaNueva() {
        val b = abrir()
        clic("Nueva")
        hay("Carpeta nueva")
        compose.onNode(hasSetTextAction()).performTextInput("Viajes/2026")
        compose.waitForIdle()
        compose.foto("ordenar/07-carpeta-nueva")
        boton("Crear")
        noHay("Carpeta nueva")
        // la fila de carpetas se va sola hasta la nueva, ya elegida
        compose.onNode(hasText("Viajes 2026") and isSelected()).assertExists()
        hay("A Viajes 2026")
        assertEquals(listOf("Viajes 2026"), b.galeria.propias)
    }

    @Test fun elegirElAlbum() {
        abrir()
        clic("Elegir el álbum")
        hay("Ver también las ya ordenadas")
        compose.foto("ordenar/08-albumes")
        clic("Ordenar Screenshots")
        quedan(2)
        compose.onNode(pulsar("Elegir el álbum") and hasText("Screenshots")).assertExists()
    }

    @Test fun todasVistasYAplicadas() {
        val b = abrir()
        repeat(18) { boton("Papelera") }
        hay("Ya las has visto todas")
        hay("Aplicar los cambios (18)")
        compose.foto("ordenar/09-final")
        boton("Aplicar los cambios (18)")
        hay("Todo ordenado")
        assertEquals(18, b.galeria.lotes.single().papelera.size)
        assertTrue(b.galeria.lista.isEmpty())
        compose.foto("ordenar/10-todo-ordenado")
        boton("Volver al carrete")
        assertEquals(Ruta.Carrete, b.nav.actual)
    }

    @Test fun sinPermisoLoPide() {
        val g = GaleriaDemo(com.nocheconfy.argeus.ui.Galeria.Acceso.NO, trabajo = EmptyCoroutineContext)
        abrir(g)
        hay("Ordena las fotos de tu móvil")
        compose.onNode(hasText("Dar permiso a tus fotos") and hasClickAction()).assertExists()
        compose.foto("ordenar/00-sin-permiso")
        // al volver de dar el permiso (en el aviso o en los ajustes del móvil) salen las fotos
        g.darPermiso()
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
        quedan(18)
    }

    @Test fun errorAlLeerLaGaleriaPermiteReintentar() {
        var falla = true
        val base = GaleriaDemo(trabajo = EmptyCoroutineContext)
        val g = object : Galeria by base {
            override suspend fun fotos(): List<FotoGaleria> {
                if (falla) error("fallo de MediaStore")
                return base.fotos()
            }
        }
        abrir(base, g)
        hay("No se pudo abrir la galería")
        noHay("No hay fotos aquí")

        falla = false
        boton("Intentar de nuevo")
        quedan(18)
    }
}
