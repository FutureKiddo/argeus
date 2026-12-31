package com.nocheconfy.argeus

import com.nocheconfy.argeus.logica.EfectoCamara
import com.nocheconfy.argeus.logica.Maquetador
import com.nocheconfy.argeus.logica.Pelicula
import com.nocheconfy.argeus.ui.aparatos.LetraPixel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** La letra de píxeles de los aparatos: que tenga todas las letras que se usan y que las tildes no pisen la letra. */
class LetraPixelTest {

    private val textos = Pelicula.CAMARAS.map { it.nombre } + EfectoCamara.entries.map { it.nombre } + listOf(
        "Tus cámaras", "Esconder cámaras", "17 de 17 en la fila", "PLAY", "SP", "MENU", "DISP.", "10s", "3s",
        Maquetador.fechaCamara(java.time.LocalDateTime.of(2026, 12, 30, 12, 0)),
        "ÁÉÍÓÚÜÑ áéíóúüñ", "ABCDEFGHIJKLMNOPQRSTUVWXYZ", "abcdefghijklmnopqrstuvwxyz", "0123456789",
    )

    @Test fun conoceTodoLoQueSePinta() {
        val faltan = textos.flatMap { t -> t.filter { it != ' ' && !LetraPixel.conoce(it) }.toList() }.distinct()
        assertTrue("letras sin dibujo: $faltan", faltan.isEmpty())
    }

    @Test fun cadaLetraEsUnaRejillaDe11Por5() {
        for (c in textos.joinToString("").toSet()) {
            val f = LetraPixel.filas(c)
            assertEquals("filas de «$c»", LetraPixel.FILAS, f.size)
            assertTrue("columnas de «$c»", f.all { it.length == 5 && it.all { p -> p == '.' || p == '#' } })
        }
    }

    @Test fun lasTildesVanEncimaSinPisarLaLetra() {
        fun encendidas(c: Char, filas: IntRange) = filas.count { '#' in LetraPixel.filas(c)[it] }
        // en mayúscula, la tilde ocupa las dos filas de arriba y la letra es la misma de siempre
        for ((con, sin) in listOf('Á' to 'A', 'É' to 'E', 'Í' to 'I', 'Ó' to 'O', 'Ú' to 'U', 'Ñ' to 'N', 'Ü' to 'U')) {
            assertTrue("tilde de «$con»", encendidas(con, 0..1) > 0)
            assertEquals("cuerpo de «$con»", LetraPixel.filas(sin).subList(2, 9), LetraPixel.filas(con).subList(2, 9))
        }
        // en minúscula, la tilde va justo encima del cuerpo (que empieza en la fila 4)
        for ((con, sin) in listOf('á' to 'a', 'é' to 'e', 'ó' to 'o', 'ú' to 'u', 'ñ' to 'n', 'ü' to 'u')) {
            assertEquals("las filas de la tilde de «$sin» están libres", 0, encendidas(sin, 2..3))
            assertTrue("tilde de «$con»", encendidas(con, 2..3) > 0)
            assertEquals("cuerpo de «$con»", LetraPixel.filas(sin).subList(4, 11), LetraPixel.filas(con).subList(4, 11))
        }
        // la «í» lleva la tilde en lugar del punto
        assertEquals(0, encendidas('ı', 2..3))
    }

    @Test fun anchoYFilasUsadas() {
        assertEquals(0, LetraPixel.ancho(""))
        assertEquals(LetraPixel.COLUMNAS * 2 - 1, LetraPixel.ancho("Ab"))
        // sin tildes ni colas, solo las 7 filas de la letra
        assertEquals(2..8, LetraPixel.filasUsadas("MENU"))
        assertEquals(0, LetraPixel.filasUsadas("Ágata").first)
        assertTrue("la «g» tiene cola", LetraPixel.filasUsadas("Ágata").last > 8)
    }
}
