package com.nocheconfy.argeus.logica

import java.time.LocalDateTime

/**
 * La fila «Efecto» de las cámaras de antes: un toque que va encima de la cámara que elijas, uno a la vez y para todas.
 * «Ninguno» deja cada cámara tal como es (con lo que le hayas tocado en sus ajustes). Solo cuenta con las cámaras:
 * con las películas no se ve la fila y no se aplica.
 *
 * Al disparar se resuelve en el marco y los efectos de siempre del revelado, así que la foto se sigue abriendo y
 * retocando en el editor como cualquier otra.
 */
enum class EfectoCamara(val nombre: String, val descripcion: String) {
    NINGUNO("Ninguno", "La cámara tal como es"),
    FECHA("Fecha", "La fecha naranja en la esquina"),
    MARCO("Marco", "El borde blanco de una copia"),
    LUZ("Luz", "Fugas de luz cálidas por los bordes"),
    SUENO("Sueño", "Un velo de luz sobre todo"),
    POLVO("Polvo", "Motas, pelusas y grano de carrete"),
    ;

    /** El marco con el que sale la foto de [p]: el de la cámara (con tus ajustes) y, encima, el de este efecto. */
    fun marco(p: Pelicula, op: OpcionesCamara, momento: LocalDateTime): Marco {
        val base = op.marcoDe(p)
        if (!p.esCamara) return base
        return when (this) {
            FECHA -> when (base) {
                // la videocámara ya lleva su fecha; en la instantánea se escribe en el papel
                Marco.Cinta, Marco.Fecha -> base
                is Marco.Instantanea -> base.copy(texto = Maquetador.fechaCamara(momento))
                else -> Marco.Fecha
            }
            // las de papel ya tienen su borde
            MARCO -> if (base is Marco.Instantanea || base is Marco.Despegable) base else Marco.Borde(blanco = true, grosor = GROSOR_MARCO)
            else -> base
        }
    }

    /**
     * Los efectos de la foto de [p]: los de la cámara con tus ajustes y lo que suma este efecto. null = como el look
     * (así el editor sigue a la cámara). [semilla] coloca las fugas y el polvo: cada foto, los suyos.
     */
    fun efectos(p: Pelicula, op: OpcionesCamara, semilla: Int): Efectos? {
        val propios = op.efectosDe(p)
        if (!p.esCamara || this == NINGUNO || this == FECHA || this == MARCO) return propios
        val e = propios ?: p.efectos
        return when (this) {
            LUZ -> e.copy(fugas = maxOf(e.fugas, 0.8f), semilla = semilla)
            SUENO -> e.copy(resplandor = maxOf(e.resplandor, 0.55f), bruma = maxOf(e.bruma, 0.3f), blando = maxOf(e.blando, 0.3f))
            POLVO -> e.copy(polvo = maxOf(e.polvo, 0.85f), grano = maxOf(e.grano, 0.35f), semilla = semilla)
            else -> e
        }
    }

    /** Lo que se ve en directo (el visor no pinta los marcos: la fecha la dibuja la pantalla del aparato). */
    fun efectosVivo(p: Pelicula, op: OpcionesCamara): Efectos = efectos(p, op, p.efectos.semilla) ?: p.efectos

    companion object {
        const val GROSOR_MARCO = 0.05f

        fun porNombre(n: String?): EfectoCamara = entries.firstOrNull { it.name == n } ?: NINGUNO

        /** Una semilla distinta para cada foto, sacada de su momento (en milisegundos). */
        fun semillaDe(milis: Long): Int = ((milis xor (milis ushr 17)) and 0x7fff).toInt() + 11
    }
}
