package com.nocheconfy.iridia

import com.nocheconfy.iridia.logica.Ajustes
import com.nocheconfy.iridia.logica.Color
import com.nocheconfy.iridia.logica.Lut3D
import com.nocheconfy.iridia.logica.Pelicula
import com.nocheconfy.iridia.logica.VistaPrevia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** El look en directo (una matriz de color) tiene que parecerse al revelado de verdad (la tabla 3D). */
class VistaPreviaTest {

    @Test fun naturalEsLaIdentidad() {
        val m = VistaPrevia.matriz(Ajustes())
        for (k in 0..2) for (j in 0..2) assertEquals("m[$k][$j]", if (k == j) 1f else 0f, m[k * 5 + j], 0.02f)
        for (k in 0..2) assertEquals("suma $k", 0f, m[k * 5 + 4], 3f)
        assertEquals(1f, m[18], 0f)
        val gris = Color.rgb(128, 128, 128)
        val r = VistaPrevia.aplicar(m, gris)
        assertTrue(abs(Color.r(r) - 128) <= 2 && abs(Color.g(r) - 128) <= 2 && abs(Color.b(r) - 128) <= 2)
    }

    @Test fun cadaPeliculaSeParecePorDentroDeLosMediosTonos() {
        val muestras = buildList {
            for (r in 40..215 step 35) for (g in 40..215 step 35) for (b in 40..215 step 35) add(Color.rgb(r, g, b))
        }
        val informe = StringBuilder()
        for (p in Pelicula.TODAS) {
            val lut = Lut3D.desde(p.ajustes, 17)
            val m = VistaPrevia.matriz(p)
            val f = FloatArray(3)
            var suma = 0.0
            for (c in muestras) {
                lut.aplicar(c, f)
                val v = VistaPrevia.aplicar(m, c)
                suma += (abs(Color.r(v) / 255f - f[0]) + abs(Color.g(v) / 255f - f[1]) + abs(Color.b(v) / 255f - f[2])) / 3.0
            }
            val media = suma / muestras.size
            informe.append("${p.nombre}: ${"%.3f".format(media)}\n")
            // una matriz no puede copiar curvas raras, pero en los medios tonos tiene que quedarse cerca (≈ 25 de 255)
            assertTrue("${p.nombre} se aleja demasiado: media ${"%.3f".format(media)}", media < 0.10)
        }
        println("Error medio de la vista previa por película:\n$informe")
    }

    @Test fun laIntensidadCeroEsNatural() {
        val p = Pelicula.TODAS.first { it != Pelicula.NATURAL }
        val m = VistaPrevia.matriz(p, 0f)
        val id = VistaPrevia.matriz(Ajustes())
        for (i in m.indices) assertEquals("m[$i]", id[i], m[i], 0.03f * if (i % 5 == 4) 255f else 1f)
    }
}
