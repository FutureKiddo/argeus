package com.nocheconfy.argeus.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import com.nocheconfy.argeus.mudanza.MudanzaArgeus
import com.nocheconfy.argeus.mudanza.PaqueteMudanza
import com.nocheconfy.argeus.ui.pantallas.PantallaMudanza
import com.nocheconfy.argeus.ui.pantallas.PantallaQuitarIridia
import com.nocheconfy.argeus.ui.pantallas.PantallaYaUsasArgeus
import com.nocheconfy.argeus.ui.pantallas.tamano
import com.nocheconfy.argeus.ui.tema.Mudos
import com.nocheconfy.argeus.ui.tema.TemaArgeus
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Las pantallas de la mudanza: lo que dicen en cada paso y a dónde lleva cada botón. Salen en build/capturas/mudanza/. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class MudanzaPantallaTest {
    @get:Rule val compose = createComposeRule()

    private val MB = 1_048_576L

    private fun montar(contenido: @Composable () -> Unit) {
        compose.setContent { TemaArgeus(false, Mudos) { contenido() } }
        compose.waitForIdle()
    }

    private fun hay(texto: String) = compose.onAllNodes(hasText(texto, substring = true)).fetchSemanticsNodes().isNotEmpty()
    private fun boton(texto: String) { compose.onNode(hasText(texto) and hasClickAction()).performClick(); compose.waitForIdle() }

    /** Lo que hace «traer»: avisa de cómo va y espera a que la prueba diga cómo acaba. */
    private inner class Traer {
        var veces = 0
        var fin = CompletableDeferred<MudanzaArgeus.Resultado>()
        var avance: Pair<Long, Long>? = null
        val funcion: suspend ((Long, Long) -> Unit) -> MudanzaArgeus.Resultado = { alAvanzar ->
            veces++
            avance?.let { (b, t) -> alAvanzar(b, t) }
            fin.await()
        }
        fun acabar(r: MudanzaArgeus.Resultado) { compose.runOnIdle { fin.complete(r) }; compose.waitForIdle() }
    }

    @Test fun losTamanos() {
        assertEquals("300 MB", tamano(300 * MB))
        assertEquals("1 MB", tamano(10))
        assertEquals("1,2 GB", tamano(1_300_000_000))
    }

    @Test fun argeusVaciaTraeSinPreguntar() {
        val traer = Traer().apply { avance = 300 * MB to 1_300_000_000L }
        var acabada: MudanzaArgeus.Resultado.Bien? = null
        montar { PantallaMudanza(MudanzaArgeus.Vieja.PUENTE, tieneDatos = false, traer.funcion, alAcabar = { acabada = it }, sinTraerNada = {}) }

        assertEquals(1, traer.veces)
        assertTrue(hay("Trayendo tus fotos"))
        assertTrue(hay("300 MB de 1,2 GB"))
        compose.foto("mudanza/01-trayendo")

        val bien = MudanzaArgeus.Resultado.Bien(PaqueteMudanza.Resumen(12, 1_300_000_000L, 240))
        traer.acabar(bien)
        assertEquals(bien, acabada)
    }

    @Test fun antesDeEmpezarSeVePreparando() {
        montar { PantallaMudanza(MudanzaArgeus.Vieja.PUENTE, tieneDatos = false, Traer().funcion, alAcabar = {}, sinTraerNada = {}) }
        assertTrue(hay("Preparando…"))
    }

    @Test fun conFotosEnArgeusPregunta() {
        val traer = Traer()
        var sinTraer = 0
        montar { PantallaMudanza(MudanzaArgeus.Vieja.PUENTE, tieneDatos = true, traer.funcion, alAcabar = {}, sinTraerNada = { sinTraer++ }) }

        assertEquals("no se trae nada sin preguntar", 0, traer.veces)
        assertTrue(hay("Tus fotos de Iridia"))
        compose.foto("mudanza/02-pregunta")
        boton("Quedarme con las de Argeus")
        assertEquals(1, sinTraer)
        assertEquals(0, traer.veces)
    }

    @Test fun conFotosEnArgeusSePuedenTraerIgual() {
        val traer = Traer()
        montar { PantallaMudanza(MudanzaArgeus.Vieja.PUENTE, tieneDatos = true, traer.funcion, alAcabar = {}, sinTraerNada = {}) }
        boton("Traer las de Iridia")
        assertEquals(1, traer.veces)
        assertTrue(hay("Trayendo tus fotos"))
    }

    @Test fun conLaIridiaDeAntesPideActualizarla() {
        val traer = Traer()
        var sinTraer = 0
        montar { PantallaMudanza(MudanzaArgeus.Vieja.SIN_PUENTE, tieneDatos = false, traer.funcion, alAcabar = {}, sinTraerNada = { sinTraer++ }) }

        assertEquals(0, traer.veces)
        assertTrue(hay("Actualiza Iridia primero"))
        compose.foto("mudanza/03-actualiza-iridia")
        boton("Empezar sin traer nada")
        assertEquals(1, sinTraer)
    }

    @Test fun siFallaLoDiceYSePuedeVolverAProbar() {
        val traer = Traer()
        var acabada = 0
        var sinTraer = 0
        montar { PantallaMudanza(MudanzaArgeus.Vieja.PUENTE, tieneDatos = false, traer.funcion, alAcabar = { acabada++ }, sinTraerNada = { sinTraer++ }) }
        val motivo = "Los datos llegaron incompletos (faltan 2 archivos). No se ha cambiado nada: vuelve a probar."
        traer.acabar(MudanzaArgeus.Resultado.Mal(motivo))

        assertTrue(hay("No se ha podido"))
        assertTrue(hay(motivo))
        compose.foto("mudanza/04-fallo")

        traer.fin = CompletableDeferred()
        boton("Volver a probar")
        assertEquals(2, traer.veces)
        assertTrue(hay("Trayendo tus fotos"))
        traer.acabar(MudanzaArgeus.Resultado.Mal(motivo))
        boton("Empezar sin traer nada")
        assertEquals(1 to 0, sinTraer to acabada)
    }

    @Test fun despuesOfreceQuitarIridia() {
        var quitar = 0
        var empezar = 0
        montar {
            PantallaQuitarIridia(MudanzaArgeus.Hecha(240, 1_300_000_000L), iridiaInstalada = { true }, quitar = { quitar++ }, empezar = { empezar++ })
        }
        assertTrue(hay("Ya tienes todo en Argeus"))
        assertTrue(hay("Tus 240 fotos (1,2 GB en total), tus guías y tus ajustes ya están aquí."))
        compose.foto("mudanza/05-quitar-iridia")
        boton("Quitar Iridia")
        assertEquals(1, quitar)
        boton("Empezar")
        assertEquals(1, empezar)
    }

    @Test fun conUnaSolaFoto() {
        montar { PantallaQuitarIridia(MudanzaArgeus.Hecha(1, 3 * MB), iridiaInstalada = { true }, quitar = {}, empezar = {}) }
        assertTrue(hay("Tu foto (3 MB en total)"))
    }

    @Test fun siIridiaYaNoEstaSigueSola() {
        var empezar = 0
        montar { PantallaQuitarIridia(MudanzaArgeus.Hecha(3, 9 * MB), iridiaInstalada = { false }, quitar = {}, empezar = { empezar++ }) }
        assertEquals(1, empezar)
    }

    @Test fun enElPuenteYaMudadoSoloEsto() {
        var abrir = 0
        var quitar = 0
        montar { PantallaYaUsasArgeus(argeusInstalada = true, abrirArgeus = { abrir++ }, quitarEsta = { quitar++ }) }
        assertTrue(hay("Ya usas Argeus"))
        compose.foto("mudanza/06-ya-usas-argeus")
        boton("Abrir Argeus")
        boton("Quitar esta app")
        assertEquals(1 to 1, abrir to quitar)
    }

    @Test fun sinArgeusSoloSePuedeQuitar() {
        montar { PantallaYaUsasArgeus(argeusInstalada = false, abrirArgeus = {}, quitarEsta = {}) }
        compose.onAllNodes(hasText("Abrir Argeus")).assertCountEquals(0)
        assertTrue(hay("Quitar esta app"))
    }
}
