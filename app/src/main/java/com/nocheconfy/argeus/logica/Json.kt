package com.nocheconfy.argeus.logica

import org.json.JSONArray
import org.json.JSONObject

/**
 * Guardar y leer en JSON lo que se guarda con cada foto (su revelado), las guías y tus looks propios.
 * Los campos que faltan toman su valor por defecto: así las fotos viejas siguen abriéndose cuando añadamos mandos.
 */
object Json {

    // ------------------------------------------------------------------ revelado

    fun revelado(r: Revelado): JSONObject = JSONObject()
        .put("pelicula", r.pelicula)
        .put("intensidad", r.intensidad.toDouble())
        .put("ajustes", ajustes(r.ajustes))
        .apply { r.efectos?.let { put("efectos", efectos(it)) } }
        .apply { r.recorte?.let { put("recorte", recorte(it)) } }
        .put("giro", r.giro.toDouble())
        .put("marco", marco(r.marco))

    fun revelado(o: JSONObject) = Revelado(
        pelicula = o.optString("pelicula", Pelicula.NATURAL.id),
        intensidad = o.f("intensidad", 1f),
        ajustes = o.optJSONObject("ajustes")?.let { ajustes(it) } ?: Ajustes(),
        efectos = o.optJSONObject("efectos")?.let { efectos(it) },
        recorte = o.optJSONArray("recorte")?.let { recorteDe(it) },
        giro = o.f("giro", 0f),
        marco = o.optJSONObject("marco")?.let { marco(it) } ?: Marco.Ninguno,
    )

    fun ajustes(a: Ajustes): JSONObject = JSONObject().apply {
        val d = Ajustes()
        fun num(k: String, v: Float, def: Float) { if (v != def) put(k, v.toDouble()) }
        num("exposicion", a.exposicion, d.exposicion); num("contraste", a.contraste, d.contraste)
        num("luces", a.luces, d.luces); num("sombras", a.sombras, d.sombras)
        num("blancos", a.blancos, d.blancos); num("negros", a.negros, d.negros)
        num("temperatura", a.temperatura, d.temperatura); num("matiz", a.matiz, d.matiz)
        num("saturacion", a.saturacion, d.saturacion); num("intensidad", a.intensidad, d.intensidad)
        num("desvanecido", a.desvanecido, d.desvanecido)
        if (a.curvas != Curvas()) put("curvas", JSONObject().put("general", puntos(a.curvas.general)).put("rojo", puntos(a.curvas.rojo)).put("verde", puntos(a.curvas.verde)).put("azul", puntos(a.curvas.azul)))
        if (a.hsl.isNotEmpty()) put("hsl", JSONObject().apply { a.hsl.forEach { (b, v) -> put(b.name, JSONArray().put(v.tono.toDouble()).put(v.saturacion.toDouble()).put(v.luz.toDouble())) } })
        if (!a.calibracion.nada) with(a.calibracion) {
            put("calibracion", JSONArray(listOf(tonoRojo, saturacionRojo, tonoVerde, saturacionVerde, tonoAzul, saturacionAzul, tinteSombras).map { it.toDouble() }))
        }
        if (!a.virado.nada) with(a.virado) {
            put("virado", JSONObject().put("sombras", sombras).put("fuerzaSombras", fuerzaSombras.toDouble()).put("luces", luces).put("fuerzaLuces", fuerzaLuces.toDouble()).put("balance", balance.toDouble()))
        }
        if (a.monocromo) put("monocromo", true)
        if (a.mezclaMono != d.mezclaMono) put("mezclaMono", JSONArray().put(a.mezclaMono.first.toDouble()).put(a.mezclaMono.second.toDouble()).put(a.mezclaMono.third.toDouble()))
    }

    fun ajustes(o: JSONObject): Ajustes {
        val d = Ajustes()
        val c = o.optJSONObject("curvas")
        val cal = o.optJSONArray("calibracion")
        val vir = o.optJSONObject("virado")
        val mm = o.optJSONArray("mezclaMono")
        return Ajustes(
            exposicion = o.f("exposicion", d.exposicion), contraste = o.f("contraste", d.contraste),
            luces = o.f("luces", d.luces), sombras = o.f("sombras", d.sombras),
            blancos = o.f("blancos", d.blancos), negros = o.f("negros", d.negros),
            temperatura = o.f("temperatura", d.temperatura), matiz = o.f("matiz", d.matiz),
            saturacion = o.f("saturacion", d.saturacion), intensidad = o.f("intensidad", d.intensidad),
            desvanecido = o.f("desvanecido", d.desvanecido),
            curvas = if (c == null) Curvas() else Curvas(puntos(c.optJSONArray("general")), puntos(c.optJSONArray("rojo")), puntos(c.optJSONArray("verde")), puntos(c.optJSONArray("azul"))),
            hsl = o.optJSONObject("hsl")?.let { h ->
                h.keys().asSequence().mapNotNull { k ->
                    val b = runCatching { Banda.valueOf(k) }.getOrNull() ?: return@mapNotNull null
                    val v = h.getJSONArray(k)
                    b to Hsl(v.getDouble(0).toFloat(), v.getDouble(1).toFloat(), v.getDouble(2).toFloat())
                }.toMap()
            } ?: emptyMap(),
            calibracion = if (cal == null || cal.length() < 7) Calibracion() else Calibracion(
                cal.getDouble(0).toFloat(), cal.getDouble(1).toFloat(), cal.getDouble(2).toFloat(), cal.getDouble(3).toFloat(),
                cal.getDouble(4).toFloat(), cal.getDouble(5).toFloat(), cal.getDouble(6).toFloat(),
            ),
            virado = if (vir == null) Virado() else Virado(vir.optInt("sombras"), vir.f("fuerzaSombras", 0f), vir.optInt("luces"), vir.f("fuerzaLuces", 0f), vir.f("balance", 0f)),
            monocromo = o.optBoolean("monocromo", false),
            mezclaMono = if (mm == null || mm.length() < 3) d.mezclaMono else Triple(mm.getDouble(0).toFloat(), mm.getDouble(1).toFloat(), mm.getDouble(2).toFloat()),
        )
    }

    fun efectos(e: Efectos): JSONObject = JSONObject()
        .put("grano", e.grano.toDouble()).put("tamanoGrano", e.tamanoGrano.toDouble()).put("granoColor", e.granoColor.toDouble())
        .put("halacion", e.halacion.toDouble()).put("fugas", e.fugas.toDouble()).put("polvo", e.polvo.toDouble())
        .put("vineta", e.vineta.toDouble()).put("semilla", e.semilla)
        .apply {
            if (e.aberracion != 0f) put("aberracion", e.aberracion.toDouble())
            if (e.ccd != 0f) put("ccd", e.ccd.toDouble())
            if (e.destello != 0f) put("destello", e.destello.toDouble())
            if (e.bruma != 0f) put("bruma", e.bruma.toDouble())
            if (e.cinta != 0f) put("cinta", e.cinta.toDouble())
            if (e.entrelazado != 0f) put("entrelazado", e.entrelazado.toDouble())
            if (e.bloques != 0f) put("bloques", e.bloques.toDouble())
            if (e.pixelado != 0f) put("pixelado", e.pixelado.toDouble())
            if (e.resplandor != 0f) put("resplandor", e.resplandor.toDouble())
            if (e.blando != 0f) put("blando", e.blando.toDouble())
        }

    fun efectos(o: JSONObject): Efectos {
        val d = Efectos()
        return Efectos(
            o.f("grano", d.grano), o.f("tamanoGrano", d.tamanoGrano), o.f("granoColor", d.granoColor), o.f("halacion", d.halacion),
            o.f("fugas", d.fugas), o.f("polvo", d.polvo), o.f("vineta", d.vineta), o.optInt("semilla", d.semilla),
            aberracion = o.f("aberracion", 0f), ccd = o.f("ccd", 0f), destello = o.f("destello", 0f), bruma = o.f("bruma", 0f),
            cinta = o.f("cinta", 0f), entrelazado = o.f("entrelazado", 0f), bloques = o.f("bloques", 0f), pixelado = o.f("pixelado", 0f),
            resplandor = o.f("resplandor", 0f), blando = o.f("blando", 0f),
        )
    }

    fun recorte(r: Recorte): JSONArray = JSONArray().put(r.x.toDouble()).put(r.y.toDouble()).put(r.ancho.toDouble()).put(r.alto.toDouble())
    fun recorteDe(a: JSONArray) = Recorte(a.getDouble(0).toFloat(), a.getDouble(1).toFloat(), a.getDouble(2).toFloat(), a.getDouble(3).toFloat())

    fun marco(m: Marco): JSONObject = when (m) {
        Marco.Ninguno -> JSONObject().put("tipo", "ninguno")
        is Marco.Borde -> JSONObject().put("tipo", "borde").put("blanco", m.blanco).put("grosor", m.grosor.toDouble())
        is Marco.Instantanea -> JSONObject().put("tipo", "instantanea").put("texto", m.texto).put("papel", m.papel)
        is Marco.Ficha -> JSONObject().put("tipo", "ficha").put("oscura", m.oscura)
        Marco.Fecha -> JSONObject().put("tipo", "fecha")
        Marco.Cine -> JSONObject().put("tipo", "cine")
        Marco.Cinta -> JSONObject().put("tipo", "cinta")
        is Marco.Despegable -> JSONObject().put("tipo", "despegable").put("semilla", m.semilla)
    }

    fun marco(o: JSONObject): Marco = when (o.optString("tipo")) {
        "borde" -> Marco.Borde(o.optBoolean("blanco", true), o.f("grosor", 0.04f))
        "instantanea" -> Marco.Instantanea(o.optString("texto", ""), o.optInt("papel", Marco.PAPEL_BLANCO))
        "ficha" -> Marco.Ficha(o.optBoolean("oscura", false))
        "fecha" -> Marco.Fecha
        "cine" -> Marco.Cine
        "cinta" -> Marco.Cinta
        "despegable" -> Marco.Despegable(o.optInt("semilla", 3))
        else -> Marco.Ninguno
    }

    // ------------------------------------------------------------------ guías

    fun guia(g: Guia): JSONObject = JSONObject()
        .put("id", g.id)
        .apply { g.foto?.let { put("foto", it) }; g.nombre?.let { put("nombre", it) } }
        .put("modo", g.modo.name)
        .put("fuerza", g.fuerza.toDouble())
        .put("espejo", g.espejo)
        .put("disparoSolo", g.disparoSolo)
        .put("cuerpos", JSONArray(g.cuerpos.map { esqueleto(it) }))
        .apply { g.bordes?.let { b -> put("bordes", JSONArray(b.map { (it * 1000).toInt() })) } }

    fun guia(o: JSONObject): Guia {
        val cuerpos = o.optJSONArray("cuerpos")?.let { a -> List(a.length()) { esqueleto(a.getJSONObject(it)) } } ?: emptyList()
        return Guia(
            id = o.getString("id"),
            foto = o.optString("foto", "").ifEmpty { null },
            nombre = o.optString("nombre", "").ifEmpty { null },
            modo = runCatching { Guia.Modo.valueOf(o.optString("modo")) }.getOrDefault(Guia.Modo.PERSONA),
            fuerza = o.f("fuerza", 0.45f),
            cuerpos = cuerpos,
            bordes = o.optJSONArray("bordes")?.let { a -> FloatArray(a.length()) { a.getInt(it) / 1000f } },
            espejo = o.optBoolean("espejo", false),
            disparoSolo = o.optBoolean("disparoSolo", true),
        )
    }

    fun esqueleto(e: Esqueleto): JSONObject = JSONObject().apply {
        e.puntos.forEach { (a, p) -> put(a.name, JSONArray().put(p.x.toDouble()).put(p.y.toDouble()).put(p.confianza.toDouble())) }
    }

    fun esqueleto(o: JSONObject) = Esqueleto(
        o.keys().asSequence().mapNotNull { k ->
            val a = runCatching { Articulacion.valueOf(k) }.getOrNull() ?: return@mapNotNull null
            val v = o.getJSONArray(k)
            a to PuntoCuerpo(v.getDouble(0).toFloat(), v.getDouble(1).toFloat(), v.optDouble(2, 1.0).toFloat())
        }.toMap(),
    )

    // ------------------------------------------------------------------ looks propios

    /** Un look tuyo: el revelado entero con nombre (se aplica igual que los de película). */
    data class LookPropio(val id: String, val nombre: String, val revelado: Revelado)

    fun look(l: LookPropio): JSONObject = JSONObject().put("id", l.id).put("nombre", l.nombre).put("revelado", revelado(l.revelado))
    fun look(o: JSONObject) = LookPropio(o.getString("id"), o.optString("nombre", "Mi look"), revelado(o.getJSONObject("revelado")))

    // ------------------------------------------------------------------ ayudas

    private fun puntos(p: List<PuntoCurva>) = JSONArray(p.map { JSONArray().put(it.x.toDouble()).put(it.y.toDouble()) })
    private fun puntos(a: JSONArray?): List<PuntoCurva> =
        if (a == null || a.length() < 2) Curvas.RECTA else List(a.length()) { val q = a.getJSONArray(it); PuntoCurva(q.getDouble(0).toFloat(), q.getDouble(1).toFloat()) }

    private fun JSONObject.f(k: String, def: Float): Float = if (has(k)) optDouble(k, def.toDouble()).toFloat() else def
}
