package com.nocheconfy.argeus.ui

import com.nocheconfy.argeus.logica.Toma
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** Las palabras de fechas y cantidades, en castellano. */
object Textos {
    val es: Locale = Locale.forLanguageTag("es")

    fun fotos(n: Int) = if (n == 1) "1 foto" else "$n fotos"

    /** «Hoy», «Ayer», «Lunes 21», o «21 de noviembre» si es de hace más de una semana. */
    fun dia(d: LocalDate, hoy: LocalDate): String = when {
        d == hoy -> "Hoy"
        d == hoy.minusDays(1) -> "Ayer"
        d.isAfter(hoy.minusDays(7)) -> d.dayOfWeek.getDisplayName(TextStyle.FULL, es).replaceFirstChar { it.titlecase(es) } + " " + d.dayOfMonth
        d.year == hoy.year -> "${d.dayOfMonth} de " + d.month.getDisplayName(TextStyle.FULL, es)
        else -> "${d.dayOfMonth} de " + d.month.getDisplayName(TextStyle.FULL, es) + " de ${d.year}"
    }

    fun momento(ms: Long, zona: ZoneId = ZoneId.systemDefault()): LocalDateTime = Instant.ofEpochMilli(ms).atZone(zona).toLocalDateTime()

    fun hora(t: LocalDateTime) = String.format(es, "%d:%02d", t.hour, t.minute)

    /** «Hoy, 19:32» / «Ayer, 17:10» / «Lunes 21, 12:05». */
    fun cuando(t: Toma, hoy: LocalDate, zona: ZoneId = ZoneId.systemDefault()): String {
        val m = momento(t.momento, zona)
        return dia(m.toLocalDate(), hoy) + ", " + hora(m)
    }

    fun dias(n: Int) = if (n == 1) "1 día" else "$n días"
    private val MESES = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")
    fun mesCorto(m: Int) = MESES[(m - 1).coerceIn(0, 11)]
}
