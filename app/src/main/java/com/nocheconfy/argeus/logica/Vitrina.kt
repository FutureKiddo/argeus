package com.nocheconfy.argeus.logica

import org.json.JSONArray
import org.json.JSONObject

/**
 * Tu vitrina de cámaras de antes: en qué orden las tienes, cómo las has llamado tú y cuáles has escondido. De fábrica
 * salen todas, en el orden de [Pelicula.CAMARAS] y con su nombre. Lo que no conoce (una cámara que ya no existe) se
 * ignora, y las cámaras nuevas de una versión salen al final, en su orden.
 */
data class Vitrina(
    val orden: List<String> = emptyList(),
    val nombres: Map<String, String> = emptyMap(),
    val escondidas: Set<String> = emptySet(),
) {
    val tocada get() = this != Vitrina()

    /** Todas, escondidas incluidas, en tu orden. */
    fun ordenadas(todas: List<Pelicula> = Pelicula.CAMARAS): List<Pelicula> {
        val porId = todas.associateBy { it.id }
        val tuyas = orden.distinct().mapNotNull { porId[it] }
        val vistas = tuyas.mapTo(HashSet()) { it.id }
        return tuyas + todas.filter { it.id !in vistas }
    }

    /** Las que salen en la hoja y al deslizar el visor: sin las escondidas (y nunca ninguna: entonces, la primera). */
    fun aLaVista(todas: List<Pelicula> = Pelicula.CAMARAS): List<Pelicula> {
        val o = ordenadas(todas)
        return o.filter { it.id !in escondidas }.ifEmpty { o.take(1) }
    }

    /** Cómo se llama [p] en tu vitrina. */
    fun nombre(p: Pelicula): String = nombres[p.id] ?: p.nombre

    fun escondida(p: Pelicula) = p.id in escondidas

    /** Lleva [id] al sitio [a] (0 = la primera), contando todas. Si queda como de fábrica, se olvida el orden. */
    fun mover(id: String, a: Int, todas: List<Pelicula> = Pelicula.CAMARAS): Vitrina {
        val ids = ordenadas(todas).map { it.id }.toMutableList()
        val de = ids.indexOf(id)
        if (de < 0) return this
        ids.removeAt(de)
        ids.add(a.coerceIn(0, ids.size), id)
        return copy(orden = if (ids == todas.map { it.id }) emptyList() else ids)
    }

    /**
     * Le pone tu nombre a [id]: sin espacios de más y como mucho [MAX_NOMBRE] letras. Vacío, o igual que el de
     * fábrica, vuelve al de fábrica.
     */
    fun renombrar(id: String, nombre: String, todas: List<Pelicula> = Pelicula.CAMARAS): Vitrina {
        val p = todas.firstOrNull { it.id == id } ?: return this
        val limpio = limpiar(nombre)
        return copy(nombres = if (limpio.isEmpty() || limpio == p.nombre) nombres - id else nombres + (id to limpio))
    }

    /** La esconde de la hoja (o la vuelve a sacar). La última que queda a la vista no se deja esconder. */
    fun esconder(id: String, si: Boolean, todas: List<Pelicula> = Pelicula.CAMARAS): Vitrina {
        if (todas.none { it.id == id }) return this
        if (!si) return copy(escondidas = escondidas - id)
        val quedan = todas.count { it.id != id && it.id !in escondidas }
        return if (quedan == 0) this else copy(escondidas = escondidas + id)
    }

    /** La siguiente (o la anterior, con [paso] = −1) de las que están a la vista, para deslizar en el visor. */
    fun vecina(id: String, paso: Int, todas: List<Pelicula> = Pelicula.CAMARAS): Pelicula? {
        val v = aLaVista(todas)
        val i = v.indexOfFirst { it.id == id }
        if (i < 0) return v.firstOrNull()
        return v.getOrNull(i + paso)
    }

    companion object {
        const val MAX_NOMBRE = 18

        /** Un nombre tal como se guarda: sin saltos de línea, sin espacios repetidos ni en los bordes, y no muy largo. */
        fun limpiar(nombre: String): String {
            val uno = nombre.replace(Regex("\\s+"), " ").trim()
            // sin partir una letra compuesta (los acentos sueltos, los emparejados de UTF-16) por la mitad
            val corte = uno.offsetByCodePoints(0, minOf(MAX_NOMBRE, uno.codePointCount(0, uno.length)))
            return uno.substring(0, corte).trimEnd()
        }

        fun aJson(v: Vitrina): String = JSONObject().apply {
            if (v.orden.isNotEmpty()) put("orden", JSONArray(v.orden))
            if (v.nombres.isNotEmpty()) put("nombres", JSONObject().apply { v.nombres.forEach { (k, n) -> put(k, n) } })
            if (v.escondidas.isNotEmpty()) put("escondidas", JSONArray(v.escondidas.sorted()))
        }.toString()

        fun deJson(texto: String?): Vitrina {
            if (texto.isNullOrBlank()) return Vitrina()
            return runCatching {
                val o = JSONObject(texto)
                fun lista(clave: String): List<String> = o.optJSONArray(clave)?.let { a -> (0 until a.length()).mapNotNull { a.optString(it).takeIf(String::isNotEmpty) } } ?: emptyList()
                val nombres = o.optJSONObject("nombres")?.let { n ->
                    n.keys().asSequence().mapNotNull { k -> limpiar(n.optString(k)).takeIf { it.isNotEmpty() }?.let { k to it } }.toMap()
                } ?: emptyMap()
                Vitrina(lista("orden").distinct(), nombres, lista("escondidas").toSet())
            }.getOrDefault(Vitrina())
        }
    }
}
