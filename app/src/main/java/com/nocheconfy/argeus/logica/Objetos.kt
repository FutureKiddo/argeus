package com.nocheconfy.argeus.logica

import kotlin.math.max
import kotlin.math.min

/**
 * Lo que ve el detector de objetos (un perro, un plato, una planta, una taza…) antes de pasárselo a [Ojo]: fuera las
 * cajas que son casi toda la imagen (eso es el fondo, no una cosa), las motas y las que son una persona que ya han
 * visto los detectores de caras y cuerpos (contaría dos veces).
 */
object Objetos {

    fun limpiar(objetos: List<Sujeto>, personas: List<Sujeto>): List<Sujeto> =
        objetos
            .filter { it.caja.area in 0.004f..0.7f }
            .filter { o -> personas.none { p -> solape(o.caja, p.caja) > 0.5f } }
            .sortedByDescending { it.caja.area }
            .take(4)

    /** La parte de [a] que cae dentro de [b] (0..1). */
    fun solape(a: Recorte, b: Recorte): Float {
        val ancho = min(a.derecha, b.derecha) - max(a.x, b.x)
        val alto = min(a.abajo, b.abajo) - max(a.y, b.y)
        if (ancho <= 0f || alto <= 0f || a.area <= 0f) return 0f
        return (ancho * alto) / a.area
    }
}
