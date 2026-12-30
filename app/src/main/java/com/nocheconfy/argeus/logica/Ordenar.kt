package com.nocheconfy.argeus.logica

/**
 * «Ordenar fotos»: las fotos de la galería del móvil (de cualquier app, no solo de Argeus), una a una como cartas.
 * A la derecha te la quedas (y va a la carpeta elegida), arriba va a tu carpeta favorita y a la izquierda a la
 * papelera del móvil. Nada se toca hasta «Aplicar»: entonces va todo junto, con un solo aviso del sistema por tanda.
 */
data class FotoGaleria(
    val id: Long,
    /** content://media/… (o «demo:…» en la demostración). */
    val uri: String,
    val nombre: String,
    /** La carpeta donde está, como la da la galería: «DCIM/Camera/», «Pictures/Screenshots/»… */
    val carpeta: String,
    /** Cuándo se hizo (o, si no se sabe, cuándo llegó al móvil), en ms. */
    val momento: Long,
    val ancho: Int = 0,
    val alto: Int = 0,
    val tipo: String = "image/jpeg",
    val bytes: Long = 0,
) {
    val album: String get() = Carpetas.nombre(carpeta)
}

/** Adónde va cada foto. */
sealed interface Destino {
    /** A la derecha sin carpeta: te la quedas donde está. */
    data object Dejar : Destino

    /** A la derecha con una carpeta elegida, o arriba (la favorita): se mueve a Imágenes/<nombre>. */
    data class Carpeta(val nombre: String) : Destino

    /** A la izquierda: a la papelera del móvil (se recupera durante 30 días desde la galería). */
    data object Papelera : Destino
}

data class Decision(val foto: FotoGaleria, val destino: Destino) {
    /** Si de verdad cambia algo (quedársela donde está, o «moverla» a la carpeta donde ya estaba, no cambia nada). */
    val cambia: Boolean get() = when (destino) {
        Destino.Dejar -> false
        Destino.Papelera -> true
        is Destino.Carpeta -> !Carpetas.esta(foto, destino.nombre)
    }
}

/** Lo que hay que hacer de una vez: lo que va a la papelera y lo que se mueve, por carpeta. */
data class Lote(val papelera: List<FotoGaleria>, val mover: Map<String, List<FotoGaleria>>) {
    val movidas: Int get() = mover.values.sumOf { it.size }
    val cuantas: Int get() = papelera.size + movidas
    val vacio: Boolean get() = cuantas == 0

    /** En tandas de [MAXIMO] (una petición al sistema por tanda: así el aviso no se hace eterno ni revienta). */
    fun tandasPapelera(): List<List<FotoGaleria>> = papelera.chunked(MAXIMO)
    fun tandasMover(): List<List<Pair<String, FotoGaleria>>> = mover.flatMap { (c, fs) -> fs.map { c to it } }.chunked(MAXIMO)

    companion object {
        const val MAXIMO = 500
        val VACIO = Lote(emptyList(), emptyMap())
    }
}

/**
 * Cómo ha ido «Aplicar». [sinHacer]: las fotos de las tandas que cancelaste en el aviso del sistema (siguen
 * pendientes, para poder aplicarlas otra vez).
 */
data class Hecho(
    val borradas: Int = 0,
    val movidas: Int = 0,
    val fallidas: Int = 0,
    val canceladas: Int = 0,
    val sinHacer: Set<Long> = emptySet(),
) {
    operator fun plus(o: Hecho) = Hecho(borradas + o.borradas, movidas + o.movidas, fallidas + o.fallidas, canceladas + o.canceladas, sinHacer + o.sinHacer)

    /** «Hecho: 3 a la papelera y 5 movidas» (y lo que no se ha podido). */
    fun texto(): String {
        val partes = listOfNotNull(
            borradas.takeIf { it > 0 }?.let { "$it a la papelera" },
            movidas.takeIf { it > 0 }?.let { if (it == 1) "1 movida" else "$it movidas" },
        )
        val bien = if (partes.isEmpty()) "Nada que cambiar" else "Hecho: " + partes.joinToString(" y ")
        val mal = listOfNotNull(
            canceladas.takeIf { it > 0 }?.let { "$it sin hacer (lo cancelaste)" },
            fallidas.takeIf { it > 0 }?.let { if (it == 1) "1 no se ha podido" else "$it no se han podido" },
        )
        return if (mal.isEmpty()) bien else bien + " · " + mal.joinToString(" · ")
    }
}

/**
 * El montón: lo que queda por ver (la primera es la de arriba) y lo decidido que aún no se ha aplicado.
 * Inmutable: cada gesto da un montón nuevo (así deshacer es volver al anterior y las pruebas son sencillas).
 */
data class Monton(
    val cola: List<FotoGaleria>,
    val hechas: List<Decision> = emptyList(),
    /** Las ya aplicadas en esta vez (solo para contar). */
    val aplicadas: Int = 0,
) {
    val actual: FotoGaleria? get() = cola.firstOrNull()
    val quedan: Int get() = cola.size
    val vistas: Int get() = hechas.size + aplicadas
    val total: Int get() = cola.size + vistas
    val ultima: Decision? get() = hechas.lastOrNull()
    /** Los cambios que esperan a «Aplicar» (quedársela donde está no cuenta). */
    val pendientes: Int get() = hechas.count { it.cambia }

    fun decidir(d: Destino): Monton {
        val f = actual ?: return this
        return copy(cola = cola.drop(1), hechas = hechas + Decision(f, d))
    }

    /** La última decisión vuelve arriba del montón. */
    fun deshacer(): Monton {
        val u = ultima ?: return this
        return copy(cola = listOf(u.foto) + cola, hechas = hechas.dropLast(1))
    }

    fun lote(): Lote {
        val cambian = hechas.filter { it.cambia }
        val papelera = cambian.filter { it.destino == Destino.Papelera }.map { it.foto }
        val mover = cambian.mapNotNull { d -> (d.destino as? Destino.Carpeta)?.let { it.nombre to d.foto } }
            .groupBy({ it.first }, { it.second })
        return Lote(papelera, mover)
    }

    /**
     * Hecho «Aplicar»: lo decidido se olvida (ya no se puede deshacer) y se cuenta. Las de [sinHacer] (cancelaste
     * su aviso) siguen pendientes.
     */
    fun aplicado(sinHacer: Set<Long> = emptySet()): Monton {
        val siguen = hechas.filter { it.foto.id in sinHacer }
        return copy(hechas = siguen, aplicadas = aplicadas + hechas.size - siguen.size)
    }

    /** Cuántas van a cada sitio (para el resumen del final). */
    fun resumen(de: List<Decision> = hechas): Resumen = Resumen(
        quedan = de.count { !it.cambia },
        movidas = de.count { it.destino is Destino.Carpeta && it.cambia },
        papelera = de.count { it.destino == Destino.Papelera },
    )

    data class Resumen(val quedan: Int = 0, val movidas: Int = 0, val papelera: Int = 0) {
        operator fun plus(o: Resumen) = Resumen(quedan + o.quedan, movidas + o.movidas, papelera + o.papelera)
    }

    companion object {
        /**
         * El montón de una galería: de la más nueva a la más vieja, solo las del álbum elegido (null = todas) y sin
         * las que ya ordenaste otra vez (salvo que pidas verlas).
         */
        fun de(fotos: List<FotoGaleria>, album: String? = null, yaVistas: Set<Long> = emptySet(), conVistas: Boolean = false): Monton =
            Monton(
                fotos.asSequence()
                    .filter { album == null || it.carpeta.equals(album, ignoreCase = true) }
                    .filter { conVistas || it.id !in yaVistas }
                    .sortedByDescending { it.momento }
                    .toList(),
            )
    }
}

/** Los álbumes de la galería (las carpetas con fotos), de la que más tiene a la que menos. */
data class Album(val carpeta: String, val nombre: String, val fotos: Int)

object Carpetas {
    /** Las carpetas nuevas van dentro de Imágenes (Pictures), como las de Argeus. */
    const val RAIZ = "Pictures"
    const val FAVORITA = "Favoritas"
    private const val LARGO = 40

    /**
     * El nombre de una carpeta tal y como lo escribe alguien: sin barras ni signos que el sistema no admite, sin
     * espacios de más, sin punto al principio (sería oculta) y de 40 letras como mucho. Null si no queda nada.
     */
    fun limpiar(nombre: String): String? {
        val s = nombre
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trimStart('.')
            .trim()
            .take(LARGO)
            .trim()
        return s.takeIf { it.isNotEmpty() && it != ".." }
    }

    fun ruta(nombre: String) = "$RAIZ/$nombre/"

    /** «DCIM/Camera/» → «Camera»; «Pictures/Comida/» → «Comida». */
    fun nombre(carpeta: String): String = carpeta.trimEnd('/').substringAfterLast('/').ifEmpty { carpeta.trimEnd('/').ifEmpty { "Galería" } }

    /** Si la foto ya está en Imágenes/<nombre> (da igual mayúsculas o minúsculas). */
    fun esta(f: FotoGaleria, nombre: String): Boolean = f.carpeta.trimEnd('/').equals(ruta(nombre).trimEnd('/'), ignoreCase = true)

    fun albumes(fotos: List<FotoGaleria>): List<Album> =
        fotos.groupBy { it.carpeta.lowercase() }
            .map { (_, l) -> Album(l.first().carpeta, l.first().album, l.size) }
            .sortedWith(compareByDescending<Album> { it.fotos }.thenBy { it.nombre.lowercase() })

    /**
     * Las carpetas que salen abajo para elegir, sin repetir: la favorita primero, luego las que ya hay en Imágenes
     * (las que más fotos tienen antes) y las que has creado tú.
     */
    fun paraElegir(fotos: List<FotoGaleria>, favorita: String, propias: List<String>): List<String> {
        val enImagenes = albumes(fotos).filter { it.carpeta.trimEnd('/').substringBeforeLast('/').equals(RAIZ, ignoreCase = true) }.map { it.nombre }
        val vistas = HashSet<String>()
        return (listOf(favorita) + propias + enImagenes).filter { vistas.add(it.lowercase()) }
    }
}

/** Lo que ML Kit ha visto en una foto (en el móvil, sin internet): cuántas caras y qué tipo de cosas. */
data class Pistas(val caras: Int = 0, val etiquetas: List<String> = emptyList())

/** La carpeta que le pega a una foto y por qué («Parece comida»). */
data class Sugerencia(val carpeta: String, val porque: String)

object Sugerencias {
    const val CAPTURAS = "Capturas"
    const val PERSONAS = "Personas"
    const val COMIDA = "Comida"
    const val PLANTAS = "Plantas"
    const val PAISAJES = "Paisajes"
    const val ROPA = "Ropa"
    const val CASA = "Casa"

    /** Las cinco clases del detector de cosas de ML Kit (su modelo base), en inglés como las da. */
    private val CLASES = mapOf(
        "food" to (COMIDA to "Parece comida"),
        "plant" to (PLANTAS to "Hay plantas"),
        "place" to (PAISAJES to "Parece un paisaje"),
        "fashion good" to (ROPA to "Parece ropa"),
        "home good" to (CASA to "Son cosas de casa"),
    )
    private val ORDEN = listOf("food", "plant", "place", "fashion good", "home good")

    private val CARPETAS_CAPTURAS = setOf("screenshots", "screenshot", "capturas", "capturas de pantalla", "screen recordings")

    /** Una captura de pantalla: por su carpeta o por su nombre (Screenshot_…, Captura…). */
    fun esCaptura(f: FotoGaleria): Boolean {
        val n = f.nombre.lowercase()
        return f.album.lowercase() in CARPETAS_CAPTURAS || n.startsWith("screenshot") || n.startsWith("captura") || n.startsWith("screen_")
    }

    /**
     * La carpeta sugerida: captura > gente > comida > plantas > paisaje > ropa > casa. Null si no se ve nada claro
     * o si ya está en esa carpeta (o en la de capturas del sistema, que ya es su sitio).
     */
    fun sugerir(f: FotoGaleria, p: Pistas?): Sugerencia? {
        val s = when {
            esCaptura(f) -> if (f.album.lowercase() in CARPETAS_CAPTURAS) null else Sugerencia(CAPTURAS, "Es una captura")
            p == null -> null
            p.caras >= 1 -> Sugerencia(PERSONAS, if (p.caras == 1) "Sale una persona" else "Sale gente")
            else -> {
                val vistas = p.etiquetas.map { it.trim().lowercase() }.toSet()
                ORDEN.firstOrNull { it in vistas }?.let { CLASES.getValue(it) }?.let { (c, porque) -> Sugerencia(c, porque) }
            }
        }
        return s?.takeIf { !Carpetas.esta(f, it.carpeta) }
    }
}
