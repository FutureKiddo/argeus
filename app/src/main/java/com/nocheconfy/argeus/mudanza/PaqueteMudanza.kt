package com.nocheconfy.argeus.mudanza

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * El paquete de la mudanza de Iridia (com.nocheconfy.iridia, el puente) a Argeus (com.nocheconfy.argeus).
 * Es un zip con los datos de la app: las fotos, las guías, la base de datos y los ajustes. Al final lleva un
 * resumen con cada archivo y su tamaño. No usa nada de Android, para poder probarlo en el ordenador
 * (PaqueteMudanzaTest).
 *
 * - El puente lo escribe ([escribir]) desde su ContentProvider (PuenteMudanza.kt).
 * - Argeus lo lee en una carpeta de espera ([leer]). El zip comprueba el CRC de cada archivo y el resumen dice qué
 *   tiene que haber. Si no cuadra, no se usa nada.
 * - Luego lo pone en su sitio ([colocar]) con los nombres de Argeus ([nombreEnArgeus]).
 */
object PaqueteMudanza {
    private const val VIEJO = "com.nocheconfy.iridia"

    /** Las carpetas de la app que se llevan (dentro de su carpeta de datos). */
    val CARPETAS = listOf("files", "databases", "shared_prefs")

    /**
     * Lo que no se lleva: lo que guardan las librerías (WorkManager, ML Kit, la instalación de perfiles…), que cada
     * app crea de nuevo, y los ajustes de la propia mudanza de cada lado.
     */
    private val FUERA_PREFIJOS = listOf(
        "databases/androidx.work", "databases/google_app_measurement", "databases/com.google",
        "shared_prefs/androidx.work", "shared_prefs/com.google", "shared_prefs/WebView",
        "files/PersistedInstallation", "files/generatefid", "files/profileinstaller", "files/profileInstalled",
        "files/com.google", "files/mlkit", "files/datastore/",
    )
    /** Los ajustes de la mudanza: los del puente (en Iridia) y los de Argeus. No viajan. */
    const val PREFS_PUENTE = "argeus_puente"
    const val PREFS_MUDANZA = "argeus_mudanza"
    private val PREFS_PROPIAS = setOf("shared_prefs/$PREFS_PUENTE.xml", "shared_prefs/$PREFS_MUDANZA.xml")

    private val RESTOS_DE_BASE = listOf("-wal", "-shm", "-journal")

    /** Los nombres de Iridia que en Argeus son otros (datos/Nombres.kt). */
    private val RENOMBRES = listOf(
        "databases/iridia.db" to "databases/argeus.db", // también sus -wal, -shm y -journal
        "shared_prefs/iridia.xml" to "shared_prefs/argeus.xml",
        "shared_prefs/iridia-ordenar.xml" to "shared_prefs/argeus-ordenar.xml",
    )

    /** El último archivo del zip: una línea «tamaño<TAB>ruta» por archivo. */
    const val RESUMEN = "_resumen_mudanza.txt"

    /** Cuántos archivos, cuántos bytes y cuántas fotos (las de files/fotos). */
    data class Resumen(val archivos: Int, val bytes: Long, val fotos: Int = 0)

    class PaqueteRoto(motivo: String) : IOException(motivo)

    /** Una ruta del zip que no se sale de la carpeta («a/b.txt», sin «..», sin «/» delante). */
    fun rutaSegura(ruta: String): Boolean =
        ruta.isNotEmpty() && !ruta.startsWith("/") && !ruta.contains('\\') && !ruta.contains(':') &&
            ruta.split('/').none { it.isEmpty() || it == "." || it == ".." }

    /** ¿Se lleva este archivo (ruta relativa a la carpeta de datos, con «/»)? */
    fun seLleva(ruta: String): Boolean {
        if (!rutaSegura(ruta)) return false
        val partes = ruta.split('/')
        if (partes.size < 2 || partes[0] !in CARPETAS) return false
        if (FUERA_PREFIJOS.any { ruta.startsWith(it) }) return false
        return ruta !in PREFS_PROPIAS
    }

    /** La ruta que tiene en Argeus un archivo que llega de Iridia. */
    fun nombreEnArgeus(ruta: String): String {
        for ((antes, ahora) in RENOMBRES) {
            if (ruta == antes) return ahora
            if (antes.endsWith(".db") && ruta.startsWith(antes) && ruta.removePrefix(antes) in RESTOS_DE_BASE) {
                return ahora + ruta.removePrefix(antes)
            }
        }
        return ruta
    }

    /** ¿Es una foto de la app (no una miniatura ni otra cosa)? */
    fun esFoto(ruta: String): Boolean = ruta.startsWith("files/fotos/") && ruta.lowercase().let { it.endsWith(".jpg") || it.endsWith(".jpeg") }

    /** Los archivos de [raiz] que se llevan, con su ruta relativa, en orden. */
    fun queSeLleva(raiz: File): List<Pair<String, File>> {
        val lista = mutableListOf<Pair<String, File>>()
        for (carpeta in CARPETAS) {
            val dir = File(raiz, carpeta)
            if (!dir.isDirectory) continue
            dir.walkTopDown().onEnter { !java.nio.file.Files.isSymbolicLink(it.toPath()) }.filter { it.isFile }.forEach { f ->
                val ruta = f.relativeTo(raiz).invariantSeparatorsPath
                if (seLleva(ruta)) lista += ruta to f
            }
        }
        return lista.sortedBy { it.first }
    }

    /** Escribe el paquete de [raiz] en [salida] (y la cierra). Las fotos ya van comprimidas: no se comprime nada. */
    fun escribir(raiz: File, salida: OutputStream): Resumen {
        val archivos = queSeLleva(raiz)
        val lineas = StringBuilder()
        var bytes = 0L
        ZipOutputStream(salida.buffered()).use { zip ->
            zip.setLevel(Deflater.NO_COMPRESSION)
            for ((ruta, f) in archivos) {
                zip.putNextEntry(ZipEntry(ruta))
                val n = f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
                lineas.append(n).append('\t').append(ruta).append('\n')
                bytes += n
            }
            zip.putNextEntry(ZipEntry(RESUMEN))
            zip.write(lineas.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        return Resumen(archivos.size, bytes, archivos.count { esFoto(it.first) })
    }

    /**
     * Lee el paquete de [entrada] dentro de [espera] (la vacía antes) y comprueba que está entero.
     * [alAvanzar] recibe los bytes leídos hasta ahora. Lanza [PaqueteRoto] si algo no cuadra.
     */
    fun leer(entrada: InputStream, espera: File, alAvanzar: (Long) -> Unit = {}): Resumen {
        if (espera.exists()) espera.deleteRecursively()
        espera.mkdirs()
        val escritos = mutableMapOf<String, Long>()
        var resumen: Map<String, Long>? = null
        var total = 0L
        ZipInputStream(entrada.buffered()).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                if (resumen != null) throw PaqueteRoto("hay algo después del resumen")
                if (e.isDirectory) continue
                if (e.name == RESUMEN) {
                    resumen = leerResumen(zip.readBytes().toString(Charsets.UTF_8))
                    continue
                }
                if (!seLleva(e.name)) throw PaqueteRoto("ruta no válida: ${e.name}")
                if (e.name in escritos) throw PaqueteRoto("repetido: ${e.name}")
                val destino = File(espera, e.name)
                destino.parentFile?.mkdirs()
                var n = 0L
                destino.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val leidos = zip.read(buf) // el zip comprueba el CRC al acabar cada archivo
                        if (leidos < 0) break
                        out.write(buf, 0, leidos)
                        n += leidos
                        total += leidos
                        alAvanzar(total)
                    }
                }
                escritos[e.name] = n
            }
        }
        val esperado = resumen ?: throw PaqueteRoto("el paquete está cortado (no llega el resumen)")
        if (esperado != escritos) {
            val faltan = esperado.keys - escritos.keys
            throw PaqueteRoto(if (faltan.isNotEmpty()) "faltan ${faltan.size} archivos" else "los tamaños no cuadran")
        }
        return Resumen(escritos.size, escritos.values.sum(), escritos.keys.count { esFoto(it) })
    }

    private fun leerResumen(texto: String): Map<String, Long> = texto.lineSequence().filter { it.isNotBlank() }.associate { linea ->
        val tab = linea.indexOf('\t')
        if (tab <= 0) throw PaqueteRoto("resumen mal escrito")
        val n = linea.substring(0, tab).toLongOrNull() ?: throw PaqueteRoto("resumen mal escrito")
        linea.substring(tab + 1) to n
    }

    /**
     * Pone lo de [espera] en [raiz] con los nombres de Argeus (encima de lo que haya con el mismo nombre; lo demás
     * se queda) y borra [espera]. Va archivo a archivo con renameTo, que en la misma partición es instantáneo.
     */
    fun colocar(espera: File, raiz: File) {
        limpiarBases(espera, raiz)
        espera.walkTopDown().filter { it.isFile }.forEach { f ->
            val ruta = nombreEnArgeus(f.relativeTo(espera).invariantSeparatorsPath)
            val destino = File(raiz, ruta)
            destino.parentFile?.mkdirs()
            if (destino.exists() && !destino.delete()) throw IOException("no se puede sustituir $ruta")
            if (!f.renameTo(destino)) {
                f.copyTo(destino, overwrite = true)
                f.delete()
            }
        }
        espera.deleteRecursively()
    }

    /**
     * Si llega la base de datos, se quita antes la que hubiera aquí con sus -wal, -shm y -journal: un -wal de una
     * base junto a otra la estropearía, y la base vacía que crea Argeus al abrirse taparía la que llega.
     */
    fun limpiarBases(espera: File, raiz: File) {
        val llegan = File(espera, "databases").listFiles()?.filter { it.isFile }?.map { "databases/" + it.name } ?: return
        for ((antes, ahora) in RENOMBRES) {
            if (!antes.endsWith(".db") || antes !in llegan) continue
            (listOf("") + RESTOS_DE_BASE).forEach { File(raiz, ahora + it).delete() }
        }
    }

    /**
     * Las carpetas de datos de Iridia como pueden salir en una ruta guardada: la que dice el puente y las dos formas de
     * siempre del usuario principal. La base guarda rutas completas (tomas.archivo, la «foto» de cada guía), que en
     * Argeus tienen que apuntar a su propia carpeta.
     */
    fun raicesViejas(raizDelPuente: String?): List<String> =
        listOfNotNull(raizDelPuente?.trimEnd('/')?.takeIf { it.isNotEmpty() }, "/data/user/0/$VIEJO", "/data/data/$VIEJO").distinct()

    /** Lo que hay que cambiar, en texto normal y como lo escribe JSONObject en Android (con «\/»). */
    fun paresDeRutas(viejas: List<String>, nueva: String): List<Pair<String, String>> {
        val n = nueva.trimEnd('/')
        return viejas.filter { it != n }.flatMap { v ->
            listOf("$v/" to "$n/", "$v/".replace("/", "\\/") to "$n/".replace("/", "\\/"))
        }
    }

    /** [texto] con las rutas de Iridia cambiadas por las de Argeus. */
    fun cambiarRutas(texto: String, pares: List<Pair<String, String>>): String =
        pares.fold(texto) { s, (antes, ahora) -> s.replace(antes, ahora) }

    /** Cambia las rutas en los ajustes que llegan (los .xml de shared_prefs, en [espera]). */
    fun cambiarRutasEnAjustes(espera: File, pares: List<Pair<String, String>>) {
        File(espera, "shared_prefs").listFiles()?.filter { it.isFile && it.name.endsWith(".xml") }?.forEach { f ->
            val antes = f.readText(Charsets.UTF_8)
            val ahora = cambiarRutas(antes, pares)
            if (ahora != antes) f.writeText(ahora, Charsets.UTF_8)
        }
    }

    /** ¿Tiene ya Argeus fotos o guías suyas? Si las tiene, la mudanza pregunta antes de sustituirlas. */
    fun tieneDatos(raiz: File): Boolean =
        listOf("files/fotos", "files/guias").any { File(raiz, it).listFiles()?.any { f -> f.isFile && f.length() > 0 } == true }
}
