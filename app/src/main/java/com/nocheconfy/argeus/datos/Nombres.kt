package com.nocheconfy.argeus.datos

import com.nocheconfy.argeus.BuildConfig

/**
 * Los nombres de lo que se guarda en el móvil. Argeus usa los suyos. El puente (com.nocheconfy.iridia, la última
 * Iridia) sigue con los de Iridia, porque son los que ya tiene ese móvil. La mudanza les cambia el nombre al
 * traerlos (mudanza/PaqueteMudanza.kt).
 */
object Nombres {
    private val antes = BuildConfig.PUENTE

    /** La base de datos de las tomas y las guías. */
    val BASE = if (antes) "iridia.db" else "argeus.db"

    /** Los ajustes de la app (Preferencias, el envío al PC…). */
    val AJUSTES = if (antes) "iridia" else "argeus"

    /** Lo que recuerda «Ordenar fotos» (las carpetas usadas, lo ya visto). */
    val ORDENAR = if (antes) "iridia-ordenar" else "argeus-ordenar"
}
