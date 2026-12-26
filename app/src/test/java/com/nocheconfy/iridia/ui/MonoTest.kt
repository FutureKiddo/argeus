package com.nocheconfy.iridia.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import com.nocheconfy.iridia.logica.Toma
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Random

/**
 * El mono: con cada semilla toca, desliza, pellizca, mueve la guía y vuelve atrás al azar 80 veces por toda Iridia,
 * con distintos carretes. Después de cada paso comprueba que nada se ha roto (los datos cuadran y la pantalla
 * sigue ahí). Así se prueban combinaciones que a mano no se nos ocurrirían.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class MonoTest(private val semilla: Int) {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "semilla{0}")
        fun semillas(): List<Array<Any>> = (1..10).map { arrayOf<Any>(it) }
    }

    @Test fun alAzar() {
        val r = Random(semilla.toLong())
        val datos = listOf("tipico", "vacio", "uno", "repasado", "lleno")[semilla % 5]
        val b = compose.montar(Datos.de(datos))
        val pasos = ArrayList<String>()
        repeat(80) { paso ->
            val raiz = compose.onAllNodes(isRoot()).onFirst().fetchSemanticsNode().boundsInRoot
            val dado = r.nextInt(100)
            try {
                when {
                    dado < 60 -> {
                        val nodos = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().filter { visible(it.boundsInRoot, raiz) }
                        if (nodos.isNotEmpty()) {
                            val n = nodos[r.nextInt(nodos.size)]
                            pasos += "toca «${n.config.getOrNull(SemanticsActions.OnClick)?.label ?: n.config.toString().take(60)}»"
                            val todos = compose.onAllNodes(hasClickAction())
                            todos[todos.fetchSemanticsNodes().indexOfFirst { it.id == n.id }].performClick()
                        }
                    }
                    dado < 70 -> {
                        val listas = compose.onAllNodes(hasScrollAction())
                        if (listas.fetchSemanticsNodes().isNotEmpty()) {
                            pasos += "desliza"
                            listas[0].performTouchInput { if (r.nextBoolean()) swipeUp() else swipeDown() }
                        }
                    }
                    dado < 78 -> {
                        // de lado: cambia de película en el visor, pasa fotos o decide en el repaso
                        val nodos = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().filter { visible(it.boundsInRoot, raiz) }
                        val camara = compose.onAllNodes(hasContentDescription("Lo que ve la cámara")).fetchSemanticsNodes()
                        if (b.nav.enVisor && camara.isNotEmpty()) {
                            pasos += "desliza la cámara"
                            compose.onAllNodes(hasContentDescription("Lo que ve la cámara")).onFirst().performTouchInput { if (r.nextBoolean()) swipeLeft() else swipeRight() }
                        } else if (nodos.isNotEmpty()) {
                            val n = nodos[r.nextInt(nodos.size)]
                            pasos += "arrastra de lado"
                            val todos = compose.onAllNodes(hasClickAction())
                            todos[todos.fetchSemanticsNodes().indexOfFirst { it.id == n.id }]
                                .performTouchInput { if (r.nextBoolean()) swipeRight(left, left + 600f) else swipeLeft(right, right - 600f) }
                        }
                    }
                    dado < 83 -> {
                        val camara = compose.onAllNodes(hasContentDescription("Lo que ve la cámara"))
                        if (b.nav.enVisor && camara.fetchSemanticsNodes().isNotEmpty()) {
                            pasos += "pellizca"
                            camara.onFirst().performTouchInput {
                                val d = if (r.nextBoolean()) 120f else -80f
                                pinch(center + Offset(-60f, 0f), center + Offset(-60f - d, 0f), center + Offset(60f, 0f), center + Offset(60f + d, 0f))
                            }
                        }
                    }
                    dado < 90 -> {
                        // la persona de la guía se mueve
                        if (b.acc.estado.value.guia != null) {
                            val p = r.nextFloat()
                            pasos += "la guía lee ${"%.2f".format(p)}"
                            compose.runOnIdle { b.acc.leer(p) }
                        }
                    }
                    else -> {
                        pasos += "atrás"
                        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
                    }
                }
                compose.waitForIdle()
                // la cuenta atrás y «varias» esperan con delay: en la prueba el reloj no corre solo, se deja pasar el plan entero
                if (b.acc.estado.value.disparando) {
                    compose.mainClock.advanceTimeBy(12_000)
                    compose.waitForIdle()
                }
            } catch (e: AssertionError) {
                // un nodo que se fue mientras tanto (una animación de salida): se ignora y se sigue
                pasos += "(se fue: ${e.message?.take(60)})"
            }
            // lo que nunca puede pasar
            val historia = { pasos.takeLast(12).joinToString("\n") }
            val tomas = b.tomas
            assertTrue("paso $paso: ids repetidos\n${historia()}", tomas.size == tomas.map { it.id }.toSet().size)
            assertTrue("paso $paso: la pila de pantallas está vacía", b.nav.pila.isNotEmpty())
            assertTrue("paso $paso: el visor no está debajo", b.nav.pila.first() == Ruta.Visor)
            assertFalse("paso $paso: se ha quedado disparando\n${historia()}", b.acc.estado.value.disparando)
            assertTrue("paso $paso: una descartada sin fecha", tomas.none { it.estado == Toma.Estado.DESCARTADA && it.descartadaEn == null })
            assertTrue("paso $paso: zoom fuera de rango", b.acc.zoom.value in b.acc.capacidades.value.zoom)
            (b.nav.actual as? Ruta.Foto)?.let { f -> assertTrue("paso $paso: abierta una foto que no existe", tomas.any { it.id == f.id }) }
            (b.nav.actual as? Ruta.Collage)?.let { c -> assertTrue("paso $paso: collage con ${c.ids.size} fotos", c.ids.size in 2..9 && c.ids.toSet().size == c.ids.size) }
            compose.onAllNodes(isRoot()).onFirst().assertExists()
        }
        compose.foto("mono/semilla-$semilla-final")
        println("Mono $semilla ($datos): ${pasos.size} pasos\n" + pasos.joinToString("\n"))
    }

    private fun visible(b: Rect, raiz: Rect) = b.width > 0 && b.height > 0 && b.center.x in raiz.left..raiz.right && b.center.y in raiz.top..raiz.bottom
}
