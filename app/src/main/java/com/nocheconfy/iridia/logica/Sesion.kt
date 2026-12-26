package com.nocheconfy.iridia.logica

/**
 * Una sesión de fotos: todo lo que disparas desde que abres la cámara. Al acabar la repasas deslizando: a la derecha
 * te la quedas, a la izquierda pasa (va a la papelera 30 días por si te arrepientes).
 */
data class Toma(
    val id: String,
    val archivo: String,
    val momento: Long,
    val estado: Estado = Estado.NUEVA,
    /** Cuándo se descartó (para borrarla de verdad a los 30 días). */
    val descartadaEn: Long? = null,
    val favorita: Boolean = false,
    val revelado: Revelado = Revelado(),
    val datos: DatosToma = DatosToma(),
    val ancho: Int = 0,
    val alto: Int = 0,
) {
    enum class Estado { NUEVA, GUARDADA, DESCARTADA }
}

class Repaso(tomas: List<Toma>) {
    private val lista = tomas.sortedBy { it.momento }.toMutableList()
    private val hechos = ArrayDeque<Toma>()

    val tomas: List<Toma> get() = lista
    val pendientes get() = lista.count { it.estado == Toma.Estado.NUEVA }
    val actual: Toma? get() = lista.firstOrNull { it.estado == Toma.Estado.NUEVA }
    val terminado get() = actual == null

    fun quedar(ahora: Long = System.currentTimeMillis()) = decidir(Toma.Estado.GUARDADA, ahora)
    fun pasar(ahora: Long = System.currentTimeMillis()) = decidir(Toma.Estado.DESCARTADA, ahora)

    /** Quedarse todas las que quedan (o pasar todas). */
    fun todas(estado: Toma.Estado, ahora: Long = System.currentTimeMillis()) {
        while (!terminado) decidir(estado, ahora)
    }

    private fun decidir(estado: Toma.Estado, ahora: Long): Toma? {
        val t = actual ?: return null
        val i = lista.indexOf(t)
        lista[i] = t.copy(estado = estado, descartadaEn = if (estado == Toma.Estado.DESCARTADA) ahora else null)
        hechos.addLast(t)
        return lista[i]
    }

    /** Deshace la última decisión: la foto vuelve a estar por repasar. */
    fun deshacer(): Toma? {
        val t = hechos.removeLastOrNull() ?: return null
        val i = lista.indexOfFirst { it.id == t.id }
        if (i >= 0) lista[i] = t
        return t
    }

    data class Resumen(val guardadas: Int, val descartadas: Int, val pendientes: Int)

    fun resumen() = Resumen(lista.count { it.estado == Toma.Estado.GUARDADA }, lista.count { it.estado == Toma.Estado.DESCARTADA }, pendientes)
}

object Papelera {
    const val DIAS = 30
    private const val DIA_MS = 24L * 60 * 60 * 1000

    /** Las que ya llevan 30 días descartadas: se borran de verdad. */
    fun caducadas(tomas: List<Toma>, ahora: Long): List<Toma> =
        tomas.filter { it.estado == Toma.Estado.DESCARTADA && it.descartadaEn != null && ahora - it.descartadaEn >= DIAS * DIA_MS }

    /** Días que le quedan a una foto en la papelera. */
    fun diasQueQuedan(t: Toma, ahora: Long): Int? {
        val d = t.descartadaEn ?: return null
        val quedan = DIAS - ((ahora - d) / DIA_MS).toInt()
        return quedan.coerceAtLeast(0)
    }

    fun recuperar(t: Toma) = t.copy(estado = Toma.Estado.GUARDADA, descartadaEn = null)
}

/**
 * Cómo dispara el obturador: al momento, con cuenta atrás, en ráfaga o «varias»: unas cuantas fotos separadas para
 * que te dé tiempo a cambiar de pose (sin tocar el móvil). Todo en milisegundos desde que pulsas.
 */
sealed class PlanDisparo {
    /** Los momentos (ms desde que se pulsa) en que se hace cada foto. */
    abstract fun momentos(): List<Long>

    object Ya : PlanDisparo() {
        override fun momentos() = listOf(0L)
    }

    data class CuentaAtras(val segundos: Int) : PlanDisparo() {
        override fun momentos() = listOf(segundos * 1000L)
    }

    data class Rafaga(val fotos: Int = 10, val cadaMs: Long = 120, val cuentaAtras: Int = 0) : PlanDisparo() {
        override fun momentos() = List(fotos) { cuentaAtras * 1000L + it * cadaMs }
    }

    data class Varias(val fotos: Int = 4, val separacionSeg: Int = 3, val cuentaAtras: Int = 3) : PlanDisparo() {
        override fun momentos() = List(fotos) { (cuentaAtras + it * separacionSeg) * 1000L }
    }

    /** Lo que enseña el visor en un momento: número de cuenta atrás (o null), y cuántas fotos van. */
    data class Marcador(val cuenta: Int?, val hechas: Int, val total: Int, val terminado: Boolean)

    fun marcador(transcurridoMs: Long): Marcador {
        val m = momentos()
        val hechas = m.count { it <= transcurridoMs }
        val siguiente = m.firstOrNull { it > transcurridoMs }
        val cuenta = siguiente?.let { s -> ((s - transcurridoMs + 999) / 1000).toInt().takeIf { s - transcurridoMs > 150 && (this is CuentaAtras || this is Varias || (this is Rafaga && hechas == 0)) } }
        return Marcador(cuenta, hechas, m.size, siguiente == null)
    }
}

/** «Luz para selfis»: la pantalla se pone de un color suave al máximo de brillo. Siete tonos. */
object LuzSelfi {
    data class Tono(val nombre: String, val color: Int)

    val TONOS = listOf(
        Tono("Blanco cálido", Color.hex("#FFF4E5")),
        Tono("Melocotón", Color.hex("#FFD9C2")),
        Tono("Rosa", Color.hex("#FFD3DE")),
        Tono("Lavanda", Color.hex("#E4DAFF")),
        Tono("Cielo", Color.hex("#D6ECFF")),
        Tono("Menta", Color.hex("#D7F5E6")),
        Tono("Ámbar", Color.hex("#FFE2A8")),
    )
}
