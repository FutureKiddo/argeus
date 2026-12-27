package com.nocheconfy.iridia

import com.nocheconfy.iridia.logica.Carpetas
import com.nocheconfy.iridia.logica.Destino
import com.nocheconfy.iridia.logica.FotoGaleria
import com.nocheconfy.iridia.logica.Hecho
import com.nocheconfy.iridia.logica.Lote
import com.nocheconfy.iridia.logica.Monton
import com.nocheconfy.iridia.logica.Pistas
import com.nocheconfy.iridia.logica.Sugerencias
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** «Ordenar fotos» sin pantalla: el montón, deshacer, los lotes por tandas, los nombres de carpeta y las sugerencias. */
class OrdenarTest {
    private fun foto(id: Long, carpeta: String = "DCIM/Camera/", nombre: String = "IMG_$id.jpg", momento: Long = id * 1000) =
        FotoGaleria(id, "content://media/external/images/media/$id", nombre, carpeta, momento)

    private val cinco = (1L..5L).map { foto(it) }

    // ------------------------------------------------------------------ el montón

    @Test fun laMasNuevaArribaYCuentaLasQueQuedan() {
        val m = Monton.de(cinco)
        assertEquals("la más nueva primero", 5L, m.actual?.id)
        assertEquals(5, m.quedan)
        val d = m.decidir(Destino.Papelera).decidir(Destino.Dejar)
        assertEquals(3, d.quedan)
        assertEquals(5, d.total)
        assertEquals(2, d.vistas)
        assertEquals("quedársela donde está no espera a «Aplicar»", 1, d.pendientes)
        assertEquals(3L, d.actual?.id)
    }

    @Test fun deshacerDevuelveLaUltimaArriba() {
        val m = Monton.de(cinco).decidir(Destino.Papelera).decidir(Destino.Carpeta("Viajes"))
        val u = m.deshacer()
        assertEquals(4L, u.actual?.id)
        assertEquals(1, u.hechas.size)
        assertEquals(Destino.Papelera, u.ultima?.destino)
        val dos = u.deshacer()
        assertEquals(5L, dos.actual?.id)
        assertEquals(5, dos.quedan)
        assertEquals("sin nada que deshacer no cambia", dos, dos.deshacer())
        assertEquals("sin fotos no se decide nada", Monton(emptyList()), Monton(emptyList()).decidir(Destino.Papelera))
    }

    @Test fun elAlbumYLasYaOrdenadas() {
        val fotos = cinco + foto(6, "Pictures/Screenshots/", "Screenshot_1.png") + foto(7, "pictures/screenshots/", "Screenshot_2.png")
        assertEquals("da igual mayúsculas", listOf(7L, 6L), Monton.de(fotos, album = "Pictures/Screenshots/").cola.map { it.id })
        val sinVistas = Monton.de(fotos, yaVistas = setOf(7L, 5L))
        assertEquals(listOf(6L, 4L, 3L, 2L, 1L), sinVistas.cola.map { it.id })
        assertEquals("pidiendo verlas otra vez salen todas", 7, Monton.de(fotos, yaVistas = setOf(7L, 5L), conVistas = true).quedan)
    }

    // ------------------------------------------------------------------ el lote

    @Test fun elLoteJuntaPorCarpetaYSaltaLoQueNoCambia() {
        val ya = foto(9, "Pictures/Comida/")
        val m = Monton(listOf(foto(1), foto(2), ya, foto(3), foto(4)))
            .decidir(Destino.Carpeta("Comida"))
            .decidir(Destino.Papelera)
            .decidir(Destino.Carpeta("comida"))   // ya estaba en Comida: no se mueve
            .decidir(Destino.Dejar)
            .decidir(Destino.Carpeta("Viajes"))
        val l = m.lote()
        assertEquals(listOf(2L), l.papelera.map { it.id })
        assertEquals(mapOf("Comida" to listOf(1L), "Viajes" to listOf(4L)), l.mover.mapValues { (_, v) -> v.map { it.id } })
        assertEquals(3, l.cuantas)
        assertEquals(3, m.pendientes)
        val r = m.resumen()
        assertEquals(2, r.quedan)
        assertEquals(2, r.movidas)
        assertEquals(1, r.papelera)
    }

    @Test fun porTandasDeQuinientos() {
        val muchas = (1L..1203L).map { foto(it) }
        val l = Lote(muchas, mapOf("A" to muchas.take(600), "B" to muchas.drop(600).take(10)))
        assertEquals(listOf(500, 500, 203), l.tandasPapelera().map { it.size })
        assertEquals(listOf(500, 110), l.tandasMover().map { it.size })
        assertEquals("cada una con su carpeta", "B", l.tandasMover()[1].last().first)
        assertTrue(Lote.VACIO.vacio)
    }

    @Test fun loCanceladoSigueDecidido() {
        val m = Monton.de(cinco).decidir(Destino.Papelera).decidir(Destino.Carpeta("X")).decidir(Destino.Dejar)
        val tras = m.aplicado(sinHacer = setOf(5L))
        assertEquals("la papelera cancelada sigue pendiente", listOf(5L), tras.hechas.map { it.foto.id })
        assertEquals(1, tras.pendientes)
        assertEquals(2, tras.aplicadas)
        assertEquals("el total no cambia", 5, tras.total)
        val todo = tras.aplicado()
        assertEquals(0, todo.pendientes)
        assertEquals(3, todo.vistas)
    }

    // ------------------------------------------------------------------ las carpetas

    @Test fun nombresDeCarpetaLimpios() {
        assertEquals("Viajes 2026", Carpetas.limpiar("  Viajes/2026 "))
        assertEquals("oculta", Carpetas.limpiar(".oculta"))
        assertEquals("a b c d", Carpetas.limpiar("a:b*c?\"d"))
        assertEquals("Mis cosas", Carpetas.limpiar("Mis\n\tcosas"))
        assertNull(Carpetas.limpiar("   "))
        assertNull(Carpetas.limpiar("///"))
        assertNull(Carpetas.limpiar(".."))
        assertEquals(40, Carpetas.limpiar("x".repeat(90))!!.length)
        assertEquals("Ñandú y café", Carpetas.limpiar("Ñandú y café"))
    }

    @Test fun rutasYAlbumes() {
        assertEquals("Pictures/Comida/", Carpetas.ruta("Comida"))
        assertEquals("Camera", Carpetas.nombre("DCIM/Camera/"))
        assertEquals("Comida", Carpetas.nombre("Pictures/Comida"))
        assertTrue(Carpetas.esta(foto(1, "Pictures/comida/"), "Comida"))
        assertFalse(Carpetas.esta(foto(1, "DCIM/Comida/"), "Comida"))
        val fotos = listOf(foto(1), foto(2), foto(3, "Pictures/Viajes/"), foto(4, "Pictures/Comida/"), foto(5, "Pictures/Comida/"), foto(6, "Download/"))
        val a = Carpetas.albumes(fotos)
        assertEquals(listOf("Camera", "Comida", "Download", "Viajes"), a.map { it.nombre })
        assertEquals(2, a.first().fotos)
        val elegir = Carpetas.paraElegir(fotos, favorita = "Favoritas", propias = listOf("comida", "Perros"))
        assertEquals("la favorita, las tuyas y luego las de Imágenes, sin repetir", listOf("Favoritas", "comida", "Perros", "Viajes"), elegir)
    }

    // ------------------------------------------------------------------ las sugerencias

    @Test fun capturas() {
        val enWhatsApp = foto(1, "Pictures/WhatsApp Images/", "Screenshot_20261222.png")
        assertEquals("Capturas", Sugerencias.sugerir(enWhatsApp, null)?.carpeta)
        assertNull("ya está en su sitio", Sugerencias.sugerir(foto(2, "Pictures/Screenshots/", "Screenshot_1.png"), Pistas(caras = 1)))
        assertNull(Sugerencias.sugerir(foto(3, "DCIM/Screenshots/", "algo.jpg"), null))
        assertTrue(Sugerencias.esCaptura(foto(4, "Download/", "Captura de pantalla 2026.png")))
    }

    @Test fun loQueVeMLKit() {
        val f = foto(1)
        assertEquals("Personas", Sugerencias.sugerir(f, Pistas(caras = 1, etiquetas = listOf("Food")))?.carpeta)
        assertEquals("Sale gente", Sugerencias.sugerir(f, Pistas(caras = 3))?.porque)
        assertEquals("Comida", Sugerencias.sugerir(f, Pistas(etiquetas = listOf("Home good", "Food")))?.carpeta)
        assertEquals("Plantas", Sugerencias.sugerir(f, Pistas(etiquetas = listOf("Plant")))?.carpeta)
        assertEquals("Paisajes", Sugerencias.sugerir(f, Pistas(etiquetas = listOf("place")))?.carpeta)
        assertEquals("Ropa", Sugerencias.sugerir(f, Pistas(etiquetas = listOf("Fashion good")))?.carpeta)
        assertEquals("Casa", Sugerencias.sugerir(f, Pistas(etiquetas = listOf("Home good")))?.carpeta)
        assertNull("nada claro, nada sugerido", Sugerencias.sugerir(f, Pistas()))
        assertNull("sin mirar aún", Sugerencias.sugerir(f, null))
        assertNull("ya está en Comida", Sugerencias.sugerir(foto(2, "Pictures/Comida/"), Pistas(etiquetas = listOf("Food"))))
    }

    @Test fun elTextoDeComoHaIdo() {
        assertEquals("Hecho: 3 a la papelera y 1 movida", Hecho(borradas = 3, movidas = 1).texto())
        assertEquals("Hecho: 5 movidas · 2 sin hacer (lo cancelaste)", Hecho(movidas = 5, canceladas = 2).texto())
        assertEquals("Nada que cambiar · 1 no se ha podido", Hecho(fallidas = 1).texto())
        assertEquals(Hecho(1, 2, 3, 4, setOf(1L, 2L)), Hecho(1, 0, 3, 0, setOf(1L)) + Hecho(0, 2, 0, 4, setOf(2L)))
    }
}
