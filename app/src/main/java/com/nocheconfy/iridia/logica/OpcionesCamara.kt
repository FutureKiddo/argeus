package com.nocheconfy.iridia.logica

import org.json.JSONObject

/**
 * Lo que se puede tocar de cada cámara de antes, como en las apps de cámaras retro: su marco (la fecha, los textos de
 * vídeo, el papel), su flash, sus fugas de luz, cuánto ruido mete el sensor y el color del papel de la instantánea.
 * Lo que no se toca sigue a la cámara tal como está pensada.
 */
data class OpcionesCamara(
    val marco: Boolean = true,
    val flash: Boolean = true,
    val fugas: Boolean = true,
    /** Cuánto ruido y grano: [RUIDO_SUAVE], 1 = como es, [RUIDO_FUERTE]. */
    val ruido: Float = 1f,
    /** Solo la instantánea: el color del papel (null = el suyo). */
    val papel: Int? = null,
) {
    val tocadas get() = this != OpcionesCamara()

    /** El marco con el que sale la foto de [p] con estas opciones. */
    fun marcoDe(p: Pelicula): Marco {
        val m = p.marco ?: return Marco.Ninguno
        if (!marco) return Marco.Ninguno
        return if (m is Marco.Instantanea && papel != null) m.copy(papel = papel) else m
    }

    /** Los efectos de [p] con estas opciones; null si no cambian nada (así la foto sigue al look en el editor). */
    fun efectosDe(p: Pelicula): Efectos? {
        val e = p.efectos
        if (flash && fugas && ruido == 1f) return null
        return e.copy(
            destello = if (flash) e.destello else 0f,
            fugas = if (fugas) e.fugas else 0f,
            grano = (e.grano * ruido).coerceIn(0f, 1f),
            ccd = (e.ccd * ruido).coerceIn(0f, 1f),
            polvo = (e.polvo * ruido).coerceIn(0f, 1f),
        )
    }

    companion object {
        const val RUIDO_SUAVE = 0.5f
        const val RUIDO_FUERTE = 1.6f

        fun tieneFlash(p: Pelicula) = p.efectos.destello > 0f
        fun tieneFugas(p: Pelicula) = p.efectos.fugas > 0f
        fun tieneRuido(p: Pelicula) = p.efectos.grano > 0f || p.efectos.ccd > 0f
        fun tienePapel(p: Pelicula) = p.marco is Marco.Instantanea

        /** Cómo se llama el marco de cada cámara en la hoja de sus ajustes (null = no tiene). */
        fun nombreMarco(p: Pelicula): String? = when (p.marco) {
            Marco.Fecha -> "La fecha en la esquina"
            Marco.Cinta -> "«PLAY», la fecha y la hora"
            is Marco.Instantanea -> "El marco de papel"
            is Marco.Despegable -> "La orilla de la química"
            is Marco.Ficha -> "La tira con los datos"
            is Marco.Borde -> "El borde"
            Marco.Cine -> "Las bandas de cine"
            Marco.Ninguno, null -> null
        }

        /** Todas las opciones, por cámara, como JSON (para guardarlas entre usos). */
        fun aJson(todas: Map<String, OpcionesCamara>): String = JSONObject().apply {
            for ((id, o) in todas) if (o.tocadas) put(id, JSONObject().apply {
                put("marco", o.marco); put("flash", o.flash); put("fugas", o.fugas); put("ruido", o.ruido.toDouble())
                o.papel?.let { put("papel", it) }
            })
        }.toString()

        fun deJson(texto: String?): Map<String, OpcionesCamara> {
            if (texto.isNullOrBlank()) return emptyMap()
            return runCatching {
                val o = JSONObject(texto)
                o.keys().asSequence().associateWith { id ->
                    val j = o.getJSONObject(id)
                    OpcionesCamara(
                        marco = j.optBoolean("marco", true),
                        flash = j.optBoolean("flash", true),
                        fugas = j.optBoolean("fugas", true),
                        ruido = j.optDouble("ruido", 1.0).toFloat().coerceIn(0f, 2f),
                        papel = if (j.has("papel")) j.getInt("papel") else null,
                    )
                }
            }.getOrDefault(emptyMap())
        }
    }
}
