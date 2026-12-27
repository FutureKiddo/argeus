package com.nocheconfy.iridia.ui

import androidx.compose.ui.test.junit4.createComposeRule
import com.nocheconfy.iridia.logica.Toma
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Las pantallas en una tableta (de pie y tumbada) y en un móvil pequeño, para ver que nada se estira ni se corta. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TabletaTest {
    @get:Rule val compose = createComposeRule()

    private fun todas(carpeta: String) {
        val b = compose.montar(Datos.tipico())
        val t = b.tomas.first { it.estado == Toma.Estado.GUARDADA }
        val rutas = listOf(
            emptyList<Ruta>() to "visor",
            listOf(Ruta.Carrete) to "carrete",
            listOf(Ruta.Carrete, Ruta.Foto(t.id)) to "foto",
            listOf(Ruta.Carrete, Ruta.Foto(t.id), Ruta.Revelado(t.id)) to "revelado",
            listOf(Ruta.Carrete, Ruta.Repaso) to "repaso",
            listOf(Ruta.Carrete, Ruta.Ordenar) to "ordenar",
            listOf(Ruta.Ajustes) to "ajustes",
            listOf(Ruta.Ajustes, Ruta.Papelera) to "papelera",
            listOf(Ruta.Carrete, Ruta.Collage(Datos.tipico().filter { it.estado != com.nocheconfy.iridia.logica.Toma.Estado.DESCARTADA }.take(4).map { it.id })) to "collage",
        )
        rutas.forEach { (pila, n) ->
            compose.runOnIdle { b.nav.alVisor(); b.nav.mandos = false; pila.forEach { b.nav.ir(it) } }
            compose.waitForIdle()
            compose.foto("tableta/$carpeta/$n")
        }
        compose.runOnIdle { b.nav.alVisor(); b.nav.mandos = true }
        compose.waitForIdle()
        compose.foto("tableta/$carpeta/visor-pro")
        compose.runOnIdle { b.nav.mandos = false; b.nav.hoja = HojaAbierta.Guias }
        compose.waitForIdle()
        compose.foto("tableta/$carpeta/hoja-guias")
    }

    @Test @Config(sdk = [35], qualifiers = "w800dp-h1280dp-mdpi") fun dePie() = todas("de-pie")
    @Test @Config(sdk = [35], qualifiers = "w1280dp-h800dp-mdpi") fun tumbada() = todas("tumbada")
    @Test @Config(sdk = [35], qualifiers = "w360dp-h640dp-xhdpi") fun movilPequeno() = todas("movil-pequeno")
}
