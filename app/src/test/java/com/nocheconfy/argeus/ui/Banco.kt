package com.nocheconfy.argeus.ui

import androidx.compose.ui.semantics.getOrNull
import android.view.View
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import com.nocheconfy.argeus.logica.Toma
import com.nocheconfy.argeus.ui.demo.AccionesDemo
import com.nocheconfy.argeus.ui.demo.Escenas
import com.nocheconfy.argeus.ui.demo.ImagenDemo
import com.nocheconfy.argeus.ui.tema.Haptica
import com.nocheconfy.argeus.ui.tema.Sentidos
import com.nocheconfy.argeus.ui.tema.Sonido
import com.nocheconfy.argeus.ui.tema.TemaArgeus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.coroutines.EmptyCoroutineContext

/** Unos sentidos que no suenan: apuntan lo que se ha pedido, para comprobarlo. */
class SentidosDePrueba : Sentidos {
    val oidos = ArrayList<Sonido>()
    val sentidas = ArrayList<Haptica>()
    override val sonido = MutableStateFlow(true)
    override val vibracion = MutableStateFlow(true)
    override fun ponerSonido(si: Boolean) { sonido.value = si }
    override fun ponerVibracion(si: Boolean) { vibracion.value = si }
    override fun oir(s: Sonido) { if (sonido.value) oidos += s }
    override fun sentir(h: Haptica, vista: View?) { if (vibracion.value) sentidas += h }
    fun limpiar() { oidos.clear(); sentidas.clear() }
}

/** Todo lo de una prueba: los datos (la demo), la navegación, lo que ha sonado y las preferencias. */
class Banco(val nav: Navegacion, val sentidos: SentidosDePrueba, var prefs: Preferencias, val galeria: com.nocheconfy.argeus.ui.demo.GaleriaDemo) {
    lateinit var acc: AccionesDemo
    val tomas: List<Toma> get() = acc.tomas.value
    fun toma(id: String) = tomas.first { it.id == id }
}

/** Los juegos de datos de las pruebas. */
object Datos {
    fun tipico() = AccionesDemo.carrete()
    fun vacio() = emptyList<Toma>()
    fun uno() = AccionesDemo.carrete().filter { it.estado == Toma.Estado.GUARDADA }.take(1)
    /** Todo repasado: nada por repasar ni en la papelera. */
    fun repasado() = AccionesDemo.carrete().filter { it.estado != Toma.Estado.DESCARTADA }.map { it.copy(estado = Toma.Estado.GUARDADA) }
    /** Un carrete muy largo: 3 semanas, unas 70 fotos, y la papelera llena. */
    fun lleno(): List<Toma> {
        val base = AccionesDemo.carrete()
        val extra = (1..56).map { i ->
            val t = base[i % base.size]
            val dias = 5L + i / 4
            t.copy(id = "extra-$i", momento = t.momento - dias * 86_400_000L - i * 60_000L, estado = if (i % 9 == 0) Toma.Estado.NUEVA else Toma.Estado.GUARDADA, favorita = i % 11 == 0, descartadaEn = null)
        }
        val papelera = (1..9).map { i ->
            val t = base[i % base.size]
            t.copy(id = "fuera-$i", estado = Toma.Estado.DESCARTADA, descartadaEn = AccionesDemo.ms(AccionesDemo.DIA.minusDays(i * 3L), 9, 0), favorita = false)
        }
        return (base + extra + papelera).sortedByDescending { it.momento }
    }

    fun de(nombre: String): List<Toma> = when (nombre) {
        "vacio" -> vacio()
        "uno" -> uno()
        "repasado" -> repasado()
        "lleno" -> lleno()
        else -> tipico()
    }
}

/**
 * Monta Argeus con la demo: día y hora fijos, la escena pintada en lugar de la cámara y las miniaturas
 * reveladas en el mismo hilo (así la prueba las espera sola). La guía no se mueve sola: se pone a mano con `acc.leer`.
 */
fun ComposeContentTestRule.montar(
    tomas: List<Toma> = Datos.tipico(),
    inicio: List<Ruta> = listOf(Ruta.Visor),
    letra: Float = 1f,
    menos: Boolean = false,
    bucles: Boolean = false,
    guion: Boolean = false,
    prefs: Preferencias = Preferencias(),
    escena: Escenas.Escena = AccionesDemo.ESCENA_VISOR,
    /** La galería del móvil para «Ordenar fotos» (las miniaturas se pintan en el mismo hilo). */
    galeria: com.nocheconfy.argeus.ui.demo.GaleriaDemo = com.nocheconfy.argeus.ui.demo.GaleriaDemo(trabajo = EmptyCoroutineContext),
    galeriaDeApp: Galeria = galeria,
): Banco {
    val b = Banco(Navegacion(inicio), SentidosDePrueba(), prefs, galeria)
    setContent {
        val ambito = rememberCoroutineScope()
        val acc = remember {
            AccionesDemo(ambito, tomas, guionGuia = guion, estadoInicial = AccionesDemo.estadoTipico(tomas), trabajo = EmptyCoroutineContext).also { b.acc = it }
        }
        val d = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(d.density, letra),
            LocalImagenCamara provides { m, matriz -> ImagenDemo(m, matriz, escena) },
        ) {
            TemaArgeus(menos, b.sentidos, bucles) {
                AppArgeus(acc, b.nav, prefs, alCambiarPrefs = { b.prefs = it }, elegirFotoGuia = { acc.guiaDeUnaFoto() }, galeria = galeriaDeApp)
            }
        }
    }
    waitForIdle()
    return b
}

/** El botón (o lo que sea pulsable) cuya acción de toque se llama así. */
fun pulsar(etiqueta: String) = SemanticsMatcher("se pulsa como «$etiqueta»") {
    it.config.getOrNull(SemanticsActions.OnClick)?.label == etiqueta
}

fun estado(e: String) = SemanticsMatcher("estado «$e»") { it.config.getOrNull(SemanticsProperties.StateDescription) == e }

/** Carpeta de las capturas (build/capturas/…), relativa al módulo. Solo la ventana principal. */
fun ComposeContentTestRule.foto(nombre: String) {
    onAllNodes(isRoot()).onFirst().captureRoboImage("build/capturas/$nombre.png")
}

/**
 * Baja por la lista que contiene [m] hasta que se vea. Con el reloj parado el desplazamiento animado no avanza
 * nunca (la prueba se quedaba colgada): el reloj se suelta solo mientras baja y se vuelve a parar.
 */
fun ComposeContentTestRule.bajarHasta(m: SemanticsMatcher) {
    val parado = !mainClock.autoAdvance
    mainClock.autoAdvance = true
    try {
        val suya = onAllNodes(hasScrollAction() and hasAnyDescendant(m))
        if (suya.fetchSemanticsNodes().isNotEmpty()) runCatching { suya.onLast().performScrollToNode(m) }
        // ya está y no va dentro de ninguna lista (un botón fijo): no se desliza nada (si no, pasaba de foto en el carrusel)
        else if (onAllNodes(m).fetchSemanticsNodes().isEmpty()) {
            // aún no está compuesto (lista perezosa): se prueba lista por lista, de la más grande a la más pequeña,
            // hasta que aparece (la fila de herramientas del editor, por ejemplo, no es la lista grande de la página)
            val todas = onAllNodes(hasScrollAction())
            val nodos = todas.fetchSemanticsNodes()
            val orden = nodos.indices.sortedByDescending { nodos[it].size.width.toLong() * nodos[it].size.height }
            for (i in orden) {
                runCatching { todas[i].performScrollToNode(m) }
                if (onAllNodes(m).fetchSemanticsNodes().isNotEmpty()) break
            }
        }
        waitForIdle()
    } finally {
        if (parado) mainClock.autoAdvance = false
    }
}
