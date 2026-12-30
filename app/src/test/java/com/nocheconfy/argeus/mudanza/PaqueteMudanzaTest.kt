package com.nocheconfy.argeus.mudanza

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** El paquete de la mudanza sin Android: qué viaja, con qué nombre llega, y que un paquete roto no se usa nunca. */
class PaqueteMudanzaTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun poner(raiz: File, ruta: String, contenido: String) =
        File(raiz, ruta).apply { parentFile!!.mkdirs(); writeText(contenido) }

    /** Una carpeta de datos de Iridia como la de verdad, con lo suyo y lo de las librerías. */
    private fun iridia(): File {
        val r = tmp.newFolder("iridia")
        poner(r, "files/fotos/a.jpg", "foto a")
        poner(r, "files/fotos/b.JPG", "foto b")
        poner(r, "files/fotos/a_mini.webp", "mini")
        poner(r, "files/guias/g1.png", "guía")
        poner(r, "databases/iridia.db", "base")
        poner(r, "databases/iridia.db-wal", "wal")
        poner(r, "databases/androidx.work.workdb", "work")
        poner(r, "shared_prefs/iridia.xml", "<map>ajustes</map>")
        poner(r, "shared_prefs/iridia-ordenar.xml", "<map>ordenar</map>")
        poner(r, "shared_prefs/elysium_fotos.xml", "<map>estados</map>")
        poner(r, "shared_prefs/argeus_puente.xml", "<map>puente</map>")
        poner(r, "shared_prefs/androidx.work.workdb.xml", "<map/>")
        poner(r, "files/profileinstaller_profileWrittenFor_lastUpdateTime.dat", "x")
        poner(r, "files/mlkit_modelos/caras.tflite", "x")
        poner(r, "files/datastore/algo.preferences_pb", "x")
        poner(r, "cache/temporal.jpg", "x")
        poner(r, "code_cache/x.dex", "x")
        return r
    }

    private val LO_SUYO = listOf(
        "databases/iridia.db", "databases/iridia.db-wal", "files/fotos/a.jpg", "files/fotos/a_mini.webp", "files/fotos/b.JPG",
        "files/guias/g1.png", "shared_prefs/elysium_fotos.xml", "shared_prefs/iridia-ordenar.xml", "shared_prefs/iridia.xml",
    )

    private fun paquete(raiz: File): ByteArray = ByteArrayOutputStream().also { PaqueteMudanza.escribir(raiz, it) }.toByteArray()

    /** Un zip hecho a mano, para los paquetes estropeados. */
    private fun zip(vararg entradas: Pair<String, String>): ByteArray {
        val b = ByteArrayOutputStream()
        ZipOutputStream(b).use { z ->
            for ((nombre, texto) in entradas) {
                z.putNextEntry(ZipEntry(nombre)); z.write(texto.toByteArray()); z.closeEntry()
            }
        }
        return b.toByteArray()
    }

    private fun leerRoto(bytes: ByteArray, espera: File): IOException =
        assertThrows(IOException::class.java) { PaqueteMudanza.leer(ByteArrayInputStream(bytes), espera) }

    // ------------------------------------------------------------------ qué se lleva

    @Test fun seLlevaLoSuyoYNoLoDeLasLibrerias() {
        for (ruta in LO_SUYO) assertTrue(ruta, PaqueteMudanza.seLleva(ruta))
        for (ruta in listOf(
            "databases/androidx.work.workdb", "shared_prefs/androidx.work.workdb.xml", "shared_prefs/WebViewChromiumPrefs.xml",
            "shared_prefs/argeus_puente.xml", "shared_prefs/argeus_mudanza.xml",
            "files/profileinstaller_profileWrittenFor_lastUpdateTime.dat", "files/mlkit_modelos/caras.tflite",
            "files/datastore/algo.preferences_pb", "files/PersistedInstallation.x.json", "databases/com.google.android.datatransport.events",
            "cache/temporal.jpg", "code_cache/x.dex", "no_backup/x", "files", "databases/",
        )) assertFalse(ruta, PaqueteMudanza.seLleva(ruta))
    }

    @Test fun lasRutasQueSeSalenNoValen() {
        for (ruta in listOf("../files/x", "files/../../x", "/files/x", "files//x", "files/./x", "files\\x", "C:files/x", "")) {
            assertFalse(ruta, PaqueteMudanza.rutaSegura(ruta))
            assertFalse(ruta, PaqueteMudanza.seLleva(ruta))
        }
        assertTrue(PaqueteMudanza.rutaSegura("files/fotos/a b.jpg"))
    }

    @Test fun queSeLlevaVaEnOrdenYSinLoDeFuera() {
        assertEquals(LO_SUYO, PaqueteMudanza.queSeLleva(iridia()).map { it.first })
    }

    @Test fun lasFotosSonLosJpegDeFotos() {
        assertTrue(PaqueteMudanza.esFoto("files/fotos/a.jpg"))
        assertTrue(PaqueteMudanza.esFoto("files/fotos/b.JPEG"))
        assertFalse(PaqueteMudanza.esFoto("files/fotos/a_mini.webp"))
        assertFalse(PaqueteMudanza.esFoto("files/guias/g1.jpg"))
    }

    // ------------------------------------------------------------------ los nombres de Argeus

    @Test fun losNombresDeIridiaPasanALosDeArgeus() {
        assertEquals("databases/argeus.db", PaqueteMudanza.nombreEnArgeus("databases/iridia.db"))
        assertEquals("databases/argeus.db-wal", PaqueteMudanza.nombreEnArgeus("databases/iridia.db-wal"))
        assertEquals("databases/argeus.db-shm", PaqueteMudanza.nombreEnArgeus("databases/iridia.db-shm"))
        assertEquals("databases/argeus.db-journal", PaqueteMudanza.nombreEnArgeus("databases/iridia.db-journal"))
        assertEquals("shared_prefs/argeus.xml", PaqueteMudanza.nombreEnArgeus("shared_prefs/iridia.xml"))
        assertEquals("shared_prefs/argeus-ordenar.xml", PaqueteMudanza.nombreEnArgeus("shared_prefs/iridia-ordenar.xml"))
        // lo demás llega con su nombre
        for (ruta in listOf("databases/iridia.dbx", "databases/iridia.db-otra", "shared_prefs/elysium_fotos.xml", "shared_prefs/sentidos.xml", "files/fotos/iridia.db")) {
            assertEquals(ruta, PaqueteMudanza.nombreEnArgeus(ruta))
        }
    }

    // ------------------------------------------------------------------ ida y vuelta

    @Test fun loQueSaleEsLoQueLlega() {
        val origen = iridia()
        val bytes = paquete(origen)
        val espera = tmp.newFolder("espera")
        poner(espera, "files/basura.txt", "de una vez anterior")
        var visto = 0L
        val r = PaqueteMudanza.leer(ByteArrayInputStream(bytes), espera) { visto = it }

        val total = LO_SUYO.sumOf { File(origen, it).length() }
        assertEquals(PaqueteMudanza.Resumen(LO_SUYO.size, total, fotos = 2), r)
        assertEquals(total, visto)
        for (ruta in LO_SUYO) assertEquals(ruta, File(origen, ruta).readText(), File(espera, ruta).readText())
        val llegados = espera.walkTopDown().filter { it.isFile }.map { it.relativeTo(espera).invariantSeparatorsPath }.sorted().toList()
        assertEquals("solo lo suyo (y nada de la vez anterior)", LO_SUYO, llegados)
    }

    @Test fun elResumenDeEscribirCuadraConElDeLeer() {
        val origen = iridia()
        val salida = ByteArrayOutputStream()
        val escrito = PaqueteMudanza.escribir(origen, salida)
        val leido = PaqueteMudanza.leer(ByteArrayInputStream(salida.toByteArray()), tmp.newFolder("espera"))
        assertEquals(escrito, leido)
    }

    @Test fun unaIridiaVaciaDaUnPaqueteVacio() {
        val vacia = tmp.newFolder("vacia")
        val r = PaqueteMudanza.leer(ByteArrayInputStream(paquete(vacia)), tmp.newFolder("espera"))
        assertEquals(PaqueteMudanza.Resumen(0, 0, 0), r)
    }

    // ------------------------------------------------------------------ paquetes rotos

    @Test fun cortadoNoVale() {
        val bytes = paquete(iridia())
        for (corte in listOf(10, bytes.size / 3, bytes.size / 2)) {
            leerRoto(bytes.copyOf(corte), tmp.newFolder("espera$corte"))
        }
    }

    @Test fun sinResumenNoVale() {
        val e = leerRoto(zip("files/fotos/a.jpg" to "foto"), tmp.newFolder("espera"))
        assertTrue(e is PaqueteMudanza.PaqueteRoto)
    }

    @Test fun siFaltaAlgunoNoVale() {
        val e = leerRoto(zip("files/fotos/a.jpg" to "foto", PaqueteMudanza.RESUMEN to "4\tfiles/fotos/a.jpg\n4\tfiles/fotos/b.jpg\n"), tmp.newFolder("espera"))
        assertEquals("faltan 1 archivos", e.message)
    }

    @Test fun siUnTamanoNoCuadraNoVale() {
        val e = leerRoto(zip("files/fotos/a.jpg" to "foto", PaqueteMudanza.RESUMEN to "9\tfiles/fotos/a.jpg\n"), tmp.newFolder("espera"))
        assertEquals("los tamaños no cuadran", e.message)
    }

    @Test fun algoDetrasDelResumenNoVale() {
        val e = leerRoto(
            zip(PaqueteMudanza.RESUMEN to "", "files/fotos/a.jpg" to "foto"),
            tmp.newFolder("espera"),
        )
        assertEquals("hay algo después del resumen", e.message)
    }

    @Test fun unResumenMalEscritoNoVale() {
        val e = leerRoto(zip("files/fotos/a.jpg" to "foto", PaqueteMudanza.RESUMEN to "cuatro files/fotos/a.jpg\n"), tmp.newFolder("espera"))
        assertEquals("resumen mal escrito", e.message)
    }

    @Test fun unaRutaQueSeSaleNoEscribeFuera() {
        val espera = File(tmp.newFolder("dentro"), "espera")
        val e = leerRoto(zip("../fuera.txt" to "malo", PaqueteMudanza.RESUMEN to "4\t../fuera.txt\n"), espera)
        assertTrue(e is PaqueteMudanza.PaqueteRoto)
        assertFalse(File(espera.parentFile, "fuera.txt").exists())
    }

    @Test fun loQueNoSeLlevaTampocoSeAcepta() {
        val e = leerRoto(zip("shared_prefs/argeus_mudanza.xml" to "<map/>", PaqueteMudanza.RESUMEN to "6\tshared_prefs/argeus_mudanza.xml\n"), tmp.newFolder("espera"))
        assertTrue(e is PaqueteMudanza.PaqueteRoto)
    }

    @Test fun unByteCambiadoNoPasaElCrc() {
        val bytes = paquete(iridia())
        val marca = "foto a".toByteArray()
        val donde = (0..bytes.size - marca.size).first { i -> marca.indices.all { bytes[i + it] == marca[it] } }
        bytes[donde] = 'F'.code.toByte()
        leerRoto(bytes, tmp.newFolder("espera"))
    }

    // ------------------------------------------------------------------ las rutas guardadas

    private val VIEJA = "/data/user/0/com.nocheconfy.iridia"
    private val NUEVA = "/data/user/0/com.nocheconfy.argeus"

    @Test fun lasRaicesViejasSonLaDelPuenteYLasDeSiempre() {
        assertEquals(listOf(VIEJA, "/data/data/com.nocheconfy.iridia"), PaqueteMudanza.raicesViejas(null))
        assertEquals(listOf(VIEJA, "/data/data/com.nocheconfy.iridia"), PaqueteMudanza.raicesViejas("$VIEJA/"))
        assertEquals(
            listOf("/data/user/10/com.nocheconfy.iridia", VIEJA, "/data/data/com.nocheconfy.iridia"),
            PaqueteMudanza.raicesViejas("/data/user/10/com.nocheconfy.iridia"),
        )
    }

    @Test fun lasRutasPasanALaCarpetaDeArgeus() {
        val pares = PaqueteMudanza.paresDeRutas(PaqueteMudanza.raicesViejas(VIEJA), NUEVA)
        assertEquals("$NUEVA/files/fotos/t1.jpg", PaqueteMudanza.cambiarRutas("$VIEJA/files/fotos/t1.jpg", pares))
        assertEquals("$NUEVA/files/fotos/t1.jpg", PaqueteMudanza.cambiarRutas("/data/data/com.nocheconfy.iridia/files/fotos/t1.jpg", pares))
        // como lo escribe JSONObject en Android: con las barras escapadas
        val json = """{"foto":"\/data\/user\/0\/com.nocheconfy.iridia\/files\/guias\/g1.jpg"}"""
        assertEquals(
            """{"foto":"\/data\/user\/0\/com.nocheconfy.argeus\/files\/guias\/g1.jpg"}""",
            PaqueteMudanza.cambiarRutas(json, pares),
        )
        // lo demás no se toca: ni el nombre de la app suelto, ni otra carpeta parecida
        for (texto in listOf("com.nocheconfy.iridia", "Iridia_123.jpg", "/data/user/0/com.nocheconfy.iridia2/files/x", "content://media/external/images/media/7")) {
            assertEquals(texto, PaqueteMudanza.cambiarRutas(texto, pares))
        }
    }

    @Test fun siLaCarpetaEsLaMismaNoHayNadaQueCambiar() {
        assertTrue(PaqueteMudanza.paresDeRutas(listOf(NUEVA), "$NUEVA/").isEmpty())
    }

    @Test fun losAjustesQueLleganLlevanLasRutasNuevas() {
        val espera = tmp.newFolder("espera")
        poner(espera, "shared_prefs/argeus.xml", """<map><string name="guia">$VIEJA/files/guias/g1.jpg</string></map>""")
        poner(espera, "shared_prefs/sentidos.xml", """<map><boolean name="sonido" value="true" /></map>""")
        poner(espera, "files/fotos/t1.jpg", "$VIEJA/no se toca: es una foto")
        PaqueteMudanza.cambiarRutasEnAjustes(espera, PaqueteMudanza.paresDeRutas(PaqueteMudanza.raicesViejas(VIEJA), NUEVA))
        assertEquals("""<map><string name="guia">$NUEVA/files/guias/g1.jpg</string></map>""", File(espera, "shared_prefs/argeus.xml").readText())
        assertEquals("""<map><boolean name="sonido" value="true" /></map>""", File(espera, "shared_prefs/sentidos.xml").readText())
        assertEquals("$VIEJA/no se toca: es una foto", File(espera, "files/fotos/t1.jpg").readText())
    }

    // ------------------------------------------------------------------ colocar

    @Test fun colocarPoneLosNombresDeArgeusYQuitaLaBaseVacia() {
        val espera = tmp.newFolder("espera")
        PaqueteMudanza.leer(ByteArrayInputStream(paquete(iridia())), espera)
        val argeus = tmp.newFolder("argeus")
        poner(argeus, "databases/argeus.db", "la vacía que crea Argeus")
        poner(argeus, "databases/argeus.db-wal", "wal de la vacía")
        poner(argeus, "databases/argeus.db-shm", "shm de la vacía")
        poner(argeus, "files/fotos/c.jpg", "una de Argeus")
        poner(argeus, "shared_prefs/argeus_mudanza.xml", "<map>mudanza</map>")

        PaqueteMudanza.colocar(espera, argeus)

        assertFalse("la espera se borra", espera.exists())
        assertEquals("base", File(argeus, "databases/argeus.db").readText())
        assertEquals("wal", File(argeus, "databases/argeus.db-wal").readText())
        assertFalse("el -shm de la vacía no se queda junto a la que llega", File(argeus, "databases/argeus.db-shm").exists())
        assertFalse(File(argeus, "databases/iridia.db").exists())
        assertEquals("<map>ajustes</map>", File(argeus, "shared_prefs/argeus.xml").readText())
        assertEquals("<map>ordenar</map>", File(argeus, "shared_prefs/argeus-ordenar.xml").readText())
        assertEquals("<map>estados</map>", File(argeus, "shared_prefs/elysium_fotos.xml").readText())
        assertFalse(File(argeus, "shared_prefs/iridia.xml").exists())
        assertEquals("foto a", File(argeus, "files/fotos/a.jpg").readText())
        assertEquals("guía", File(argeus, "files/guias/g1.png").readText())
        // lo que ya tenía Argeus y no llega se queda
        assertEquals("una de Argeus", File(argeus, "files/fotos/c.jpg").readText())
        assertEquals("<map>mudanza</map>", File(argeus, "shared_prefs/argeus_mudanza.xml").readText())
    }

    @Test fun sinBaseQueLlegueNoSeBorraLaDeArgeus() {
        val espera = tmp.newFolder("espera")
        poner(espera, "files/fotos/a.jpg", "foto a")
        val argeus = tmp.newFolder("argeus")
        poner(argeus, "databases/argeus.db", "la de Argeus")
        PaqueteMudanza.colocar(espera, argeus)
        assertEquals("la de Argeus", File(argeus, "databases/argeus.db").readText())
        assertEquals("foto a", File(argeus, "files/fotos/a.jpg").readText())
    }

    @Test fun tieneDatosSoloConFotosOGuiasDeVerdad() {
        val r = tmp.newFolder("argeus")
        assertFalse(PaqueteMudanza.tieneDatos(r))
        poner(r, "shared_prefs/argeus.xml", "<map/>")
        poner(r, "files/fotos/vacia.jpg", "")
        assertFalse(PaqueteMudanza.tieneDatos(r))
        poner(r, "files/guias/g.png", "guía")
        assertTrue(PaqueteMudanza.tieneDatos(r))
    }
}
