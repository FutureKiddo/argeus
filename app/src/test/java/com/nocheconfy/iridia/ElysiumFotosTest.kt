package com.nocheconfy.iridia

import com.nocheconfy.iridia.integracion.ElysiumFotos
import com.nocheconfy.iridia.integracion.ElysiumFotos.Archivo
import com.nocheconfy.iridia.integracion.ElysiumFotos.Datos
import com.nocheconfy.iridia.integracion.ElysiumFotos.Estado
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lo que Iridia le pasa a Elysium para mandar fotos al PC (contrato «fotos» v1), sin Android. */
class ElysiumFotosTest {
    private val jpg = Archivo(1234, "Iridia_1767100000000.jpg", 1_767_100_000_000, "image/jpeg", 4_123_456, 3000, 4000)
    private val dng = Archivo(1235, "Iridia_1767100000000.dng", 1_767_100_000_000, "image/x-adobe-dng", 24_000_000, 3000, 4000)

    @Test fun laParejaDeCadaFoto() {
        assertEquals("Iridia_1.dng", ElysiumFotos.nombrePareja("Iridia_1.jpg"))
        assertEquals("Iridia_1.dng", ElysiumFotos.nombrePareja("Iridia_1.jpeg"))
        assertEquals("Iridia_1.JPG".dropLast(4) + ".dng", ElysiumFotos.nombrePareja("Iridia_1.JPG"))
        assertEquals("Iridia_1.jpg", ElysiumFotos.nombrePareja("Iridia_1.dng"))
        assertNull("los collages no tienen", ElysiumFotos.nombrePareja("Iridia_collage_1.jpg", collage = true))
        assertNull(ElysiumFotos.nombrePareja("Iridia_1.png"))
    }

    @Test fun laFotoPrimeroYSuParejaEnLasDosDirecciones() {
        val f = ElysiumFotos.filas(listOf(jpg, dng), Datos(toma = "3f1c-uuid", camara = "SM-A576B", pelicula = "Ágata 200"))
        assertEquals(2, f.length())
        val a = f.getJSONObject(0)
        val b = f.getJSONObject(1)
        assertEquals("el id es el nombre del archivo", "Iridia_1767100000000.jpg", a.getString("id"))
        assertEquals("content://media/external/images/media/1234", a.getString("uri"))
        assertEquals("Iridia_1767100000000.jpg", a.getString("nombre"))
        assertEquals(1_767_100_000_000, a.getLong("tomada"))
        assertEquals("image/jpeg", a.getString("tipo"))
        assertEquals(4_123_456, a.getLong("bytes"))
        assertEquals(3000, a.getInt("ancho"))
        assertEquals("Iridia_1767100000000.dng", a.getString("pareja"))
        assertEquals("Iridia_1767100000000.jpg", b.getString("pareja"))
        assertEquals("SM-A576B", a.getString("camara"))
        assertEquals("Ágata 200", b.getString("pelicula"))
        assertEquals("3f1c-uuid", b.getString("toma"))
        assertFalse(a.has("collage"))
        for (k in listOf("ubicacion", "lat", "lon", "gps")) assertFalse("la ubicación nunca viaja", a.has(k))
    }

    @Test fun loQueNoSeSabeNoViaja() {
        val collage = Archivo(77, "Iridia_collage_1.jpg", 0, "image/jpeg", 900_000)
        val f = ElysiumFotos.filas(listOf(collage), Datos(collage = true, momento = 1_767_000_000_000)).getJSONObject(0)
        assertTrue(f.getBoolean("collage"))
        for (k in listOf("pareja", "camara", "pelicula", "toma", "ancho", "alto")) assertFalse("sin «$k» vacío", f.has(k))
        assertEquals("sin fecha en la galería, la de la toma", 1_767_000_000_000, f.getLong("tomada"))
    }

    @Test fun comoMuchoCincuenta() {
        val muchas = (1L..80L).map { jpg.copy(idMedia = it, nombre = "Iridia_$it.jpg") }
        assertEquals(ElysiumFotos.MAXIMO_FOTOS, ElysiumFotos.filas(muchas, Datos()).length())
    }

    @Test fun losEstadosSiguenALaFotoNoAlDng() {
        val g = JSONObject()
        val t = JSONObject()
        ElysiumFotos.apuntar(g, t, listOf(jpg.nombre, dng.nombre), Estado.EN_COLA, 10, toma = "toma-1")
        assertEquals(Estado.EN_COLA, ElysiumFotos.estadoEn(g, "toma-1"))
        val llegan = JSONArray()
            .put(JSONObject().put("id", jpg.nombre).put("estado", "en_el_pc").put("cuando", 20))
            .put(JSONObject().put("id", dng.nombre).put("estado", "subiendo").put("cuando", 21))
            .put(JSONObject().put("id", "x").put("estado", "algo_raro"))
            .put(JSONObject().put("estado", "en_el_pc"))
        assertEquals("lo que no se entiende se salta", 2, ElysiumFotos.recibir(g, t, llegan))
        assertEquals("la toma va con su JPEG", Estado.EN_EL_PC, ElysiumFotos.estadoEn(g, "toma-1"))
        assertEquals(Estado.SUBIENDO, ElysiumFotos.estadoEn(g, dng.nombre))
        assertNull(ElysiumFotos.estadoEn(g, "otra"))
    }

    @Test fun cadaEstadoConSuTextoYSuArreglo() {
        assertEquals(9, Estado.entries.size)
        for (e in Estado.entries) assertEquals(e, Estado.de(e.clave))
        assertNull(Estado.de("nada"))
        assertEquals("enlazar", Estado.SIN_PC.pantalla)
        assertEquals("fotos", Estado.SIN_PERMISO.pantalla)
        assertNull(Estado.EN_COLA.pantalla)
        assertEquals("Enlaza Elysium con tu PC", Estado.SIN_PC.texto)
    }
}
