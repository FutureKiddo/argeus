package com.nocheconfy.argeus.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.nocheconfy.argeus.logica.Guia
import com.nocheconfy.argeus.logica.PlanDisparo
import com.nocheconfy.argeus.ui.demo.Poses
import com.nocheconfy.argeus.ui.demo.dePose
import com.nocheconfy.argeus.logica.Toma
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Cada pantalla de Argeus con cada juego de datos (normal, vacío, una foto, todo repasado, carrete lleno)
 * y con la letra normal y grande. Arriba y abajo de las listas, el visor en todos sus modos y cada herramienta del revelado.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class CapturasTest(private val datos: String, private val letra: Float) {

    @get:Rule val compose = createComposeRule()

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}-letra{1}")
        fun casos(): List<Array<Any>> = listOf("tipico", "vacio", "uno", "repasado", "lleno").flatMap { d -> listOf(1f, 1.3f).map { arrayOf<Any>(d, it) } }
    }

    private val nombre get() = "$datos-${if (letra > 1f) "grande" else "normal"}"
    private fun tomas() = Datos.de(datos)
    private fun primera(): Toma? = tomas().firstOrNull { it.estado != Toma.Estado.DESCARTADA }

    private fun bajar() {
        repeat(2) {
            compose.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp(durationMillis = 250) }
            compose.waitForIdle()
        }
    }

    private fun pagina(r: Ruta, clave: String, conScroll: Boolean = true) {
        compose.montar(tomas(), listOf(Ruta.Visor, r), letra)
        compose.foto("pantallas/$clave/$nombre-1arriba")
        if (conScroll && compose.onAllNodes(hasScrollAction()).fetchSemanticsNodes().isNotEmpty()) {
            bajar()
            compose.foto("pantallas/$clave/$nombre-2abajo")
        }
    }

    // ------------------------------------------------------------------ el visor

    @Test fun visor() {
        compose.montar(tomas(), letra = letra)
        compose.foto("visor/normal/$nombre")
    }

    @Test fun visorPro() {
        val b = compose.montar(tomas(), letra = letra)
        compose.runOnIdle { b.nav.mandos = true }
        compose.waitForIdle()
        compose.foto("visor/pro/$nombre-1auto")
        compose.onNode(pulsar("Tocar ISO")).performClick()
        compose.waitForIdle()
        compose.foto("visor/pro/$nombre-2iso")
        compose.onNode(pulsar("Tocar Blanco")).performClick()
        compose.waitForIdle()
        compose.foto("visor/pro/$nombre-3blanco")
    }

    @Test fun visorConGuia() {
        val b = compose.montar(tomas(), letra = letra)
        compose.runOnIdle { b.acc.usarGuia(Guia.dePose(Poses.TODAS.first())) }
        for ((i, p) in listOf(-1f, 0.3f, 0.6f, 0.92f).withIndex()) {
            compose.runOnIdle { b.acc.leer(p) }
            compose.waitForIdle()
            compose.foto("visor/guia/$nombre-${i + 1}-parecido${(p * 100).toInt()}")
        }
    }

    @Test fun visorCuentaAtras() {
        if (datos != "tipico") return
        val b = compose.montar(tomas(), letra = letra)
        compose.runOnIdle { b.acc.plan(PlanDisparo.CuentaAtras(3)) }
        compose.mainClock.autoAdvance = false
        compose.onNode(pulsar("Hacer la foto")).performClick()
        compose.mainClock.advanceTimeBy(1200)
        compose.foto("visor/cuenta/$nombre-2")
        compose.mainClock.advanceTimeBy(2500)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    @Test fun visorDelante() {
        if (datos != "tipico") return
        val b = compose.montar(tomas(), letra = letra)
        compose.runOnIdle { b.acc.girar() }
        compose.waitForIdle()
        compose.foto("visor/delante/$nombre")
    }

    /** Las cámaras de antes, cada una con su aparato: la compacta, el móvil deslizante y otra con la imagen en directo. */
    @Test fun visorCamaras() {
        compose.montar(tomas(), letra = letra)
        compose.onNode(hasText("Cámaras") and hasClickAction()).performClick()
        compose.waitForIdle()
        compose.foto("visor/camaras/$nombre-1agata")
        if (datos != "tipico" && datos != "lleno") return
        compose.bajarHasta(pulsar("Usar Píxel 1.3"))
        compose.onAllNodes(pulsar("Usar Píxel 1.3")).onFirst().performClick()
        compose.waitForIdle()
        compose.foto("visor/camaras/$nombre-2pixel")
        compose.bajarHasta(pulsar("Usar Bronce B/N"))
        compose.onAllNodes(pulsar("Usar Bronce B/N")).onFirst().performClick()
        compose.mainClock.advanceTimeBy(3000)
        compose.waitForIdle()
        compose.foto("visor/camaras/$nombre-3bronce")
    }

    /** Pro: el enfoque a mano con la lupa, la fila de calidad (RAW, Ultra HDR) y un modo del fabricante. */
    @Test fun visorProEnfoqueYCalidad() {
        if (datos != "tipico" && datos != "vacio") return
        val b = compose.montar(tomas(), letra = letra)
        compose.runOnIdle { b.nav.mandos = true }
        compose.waitForIdle()
        compose.onNode(pulsar("Tocar Enfoque")).performClick()
        compose.waitForIdle()
        compose.foto("visor/pro-enfoque/$nombre-1auto")
        compose.onNode(hasContentDescription("Enfoque")).performSemanticsAction(SemanticsActions.SetProgress) { it(30f) }
        compose.waitForIdle()
        compose.foto("visor/pro-enfoque/$nombre-2lupa")
        compose.mainClock.advanceTimeBy(2000)
        compose.waitForIdle()
        compose.bajarHasta(pulsar("Guardar en RAW + JPEG"))
        compose.onNode(pulsar("Guardar en RAW + JPEG")).performClick()
        compose.waitForIdle()
        compose.foto("visor/pro-enfoque/$nombre-3raw")
        compose.bajarHasta(pulsar("Modo Noche del fabricante"))
        compose.onNode(pulsar("Modo Noche del fabricante")).performClick()
        compose.waitForIdle()
        compose.foto("visor/pro-enfoque/$nombre-4noche")
    }

    // ------------------------------------------------------------------ el collage

    private fun vivas() = tomas().filter { it.estado != Toma.Estado.DESCARTADA }

    /** Cada plantilla en cada forma (con 4 fotos) y la cuadrícula con 2, 5 y 9. */
    @Test fun collage() {
        val v = vivas()
        if (v.size < 2) return
        val completo = datos == "tipico" || (datos == "lleno" && letra == 1f)
        val cuatro = v.take(minOf(4, v.size)).map { it.id }
        compose.montar(tomas(), listOf(Ruta.Visor, Ruta.Carrete, Ruta.Collage(cuatro)), letra)
        compose.foto("collage/$nombre/0-inicio")
        if (!completo) return
        for (p in com.nocheconfy.argeus.logica.Plantilla.entries) {
            compose.bajarHasta(pulsar("Plantilla ${p.nombre}"))
            compose.onNode(pulsar("Plantilla ${p.nombre}")).performClick()
            for (f in com.nocheconfy.argeus.logica.FormatoCollage.entries) {
                // la pestaña del collage (debajo sigue el visor, con su propio «4:5»)
                compose.onNode(hasText(f.nombre) and hasClickAction() and androidx.compose.ui.test.SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab)).performClick()
                compose.mainClock.advanceTimeBy(1500)
                compose.waitForIdle()
                compose.foto("collage/$nombre/${p.ordinal + 1}-${p.name.lowercase()}-${f.nombre.replace(":", "x")}")
            }
        }
    }

    private fun collageDe(n: Int) {
        if (datos != "tipico" && datos != "lleno") return
        val v = vivas()
        if (v.size < n) return
        compose.montar(tomas(), listOf(Ruta.Visor, Ruta.Carrete, Ruta.Collage(v.take(n).map { it.id })), letra)
        compose.foto("collage/$nombre/n$n")
    }

    @Test fun collageDeDos() = collageDe(2)
    @Test fun collageDeCinco() = collageDe(5)
    @Test fun collageDeNueve() = collageDe(9)

    @Test fun carreteEligiendoParaCollage() {
        if (vivas().size < 2) return
        compose.montar(tomas(), listOf(Ruta.Visor, Ruta.Carrete), letra)
        compose.onNode(pulsar("Hacer un collage")).performClick()
        compose.waitForIdle()
        compose.foto("pantallas/carrete-collage/$nombre-1nada")
        repeat(3) { compose.onAllNodes(pulsar("Añadir al collage")).onFirst().performClick(); compose.waitForIdle() }
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
        compose.foto("pantallas/carrete-collage/$nombre-2tres")
    }

    // ------------------------------------------------------------------ las páginas

    @Test fun carrete() = pagina(Ruta.Carrete, "carrete")
    @Test fun ajustes() = pagina(Ruta.Ajustes, "ajustes")
    @Test fun papelera() = pagina(Ruta.Papelera, "papelera")
    @Test fun ordenar() = pagina(Ruta.Ordenar, "ordenar", conScroll = false)

    /** Con fotos por repasar sale la primera tarjeta; sin ninguna, la pantalla del final. */
    @Test fun repaso() = pagina(Ruta.Repaso, "repaso", conScroll = false)

    @Test fun foto() {
        val t = primera() ?: return
        compose.montar(tomas(), listOf(Ruta.Visor, Ruta.Carrete, Ruta.Foto(t.id)), letra)
        compose.foto("pantallas/foto/$nombre")
    }

    @Test fun revelado() {
        val t = primera() ?: return
        compose.montar(tomas(), listOf(Ruta.Visor, Ruta.Carrete, Ruta.Foto(t.id), Ruta.Revelado(t.id)), letra)
        compose.foto("pantallas/revelado/$nombre-0pelicula")
        if (datos != "tipico" && datos != "lleno") return
        listOf("Luz", "Color", "Efectos", "Marco", "Recorte").forEachIndexed { i, h ->
            // la fila de herramientas se desliza de lado: «Marco» y «Recorte» quedan fuera en un móvil estrecho
            compose.bajarHasta(pulsar(h))
            compose.onNode(pulsar(h)).performClick()
            compose.waitForIdle()
            compose.foto("pantallas/revelado/$nombre-${i + 1}${h.lowercase()}")
        }
    }

    // ------------------------------------------------------------------ las hojas

    @Test fun hojaGuias() {
        val b = compose.montar(tomas(), letra = letra)
        compose.runOnIdle { b.nav.hoja = HojaAbierta.Guias }
        compose.waitForIdle()
        compose.foto("hojas/guias/$nombre")
    }

    @Test fun hojaCamara() {
        val b = compose.montar(tomas(), letra = letra)
        for (id in listOf("perla", "cinta90", "agata")) {
            compose.runOnIdle { b.acc.pelicula(com.nocheconfy.argeus.logica.Pelicula.porId(id)); b.nav.hoja = HojaAbierta.Camara(id) }
            // «Así sale» se revela fuera del hilo principal: se le da su rato
            repeat(if (datos == "tipico") 30 else 1) { Thread.sleep(100); compose.waitForIdle() }
            compose.foto("hojas/camara/$nombre-$id")
        }
    }

    @Test fun hojaAyudas() {
        val b = compose.montar(tomas(), letra = letra, prefs = Preferencias(ayudas = com.nocheconfy.argeus.logica.Ayudas(cebras = true, falso = true)))
        compose.runOnIdle { b.nav.mandos = true; b.nav.hoja = HojaAbierta.Ayudas }
        compose.waitForIdle()
        compose.foto("hojas/ayudas/$nombre")
    }

    @Test fun hojaPlan() {
        val b = compose.montar(tomas(), letra = letra)
        compose.runOnIdle { b.nav.hoja = HojaAbierta.Plan }
        compose.waitForIdle()
        compose.foto("hojas/plan/$nombre")
    }
}
