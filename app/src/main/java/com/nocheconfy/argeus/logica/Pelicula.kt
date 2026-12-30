package com.nocheconfy.argeus.logica

/**
 * Un look de película: un punto de partida que puedes desmontar (cada mando sigue a la vista en el editor) con una
 * barra de intensidad. Los nombres y las recetas son nuestros (de la Grecia de Elysium), no copias de marcas.
 */
data class Pelicula(
    val id: String,
    val nombre: String,
    val descripcion: String,
    val familia: Familia,
    val ajustes: Ajustes,
    val efectos: Efectos = Efectos(),
    /** ISO «de mentira» que sale en el marco «Ficha» y decide el grano por defecto. */
    val iso: Int = 200,
    /** Solo las cámaras: el marco con el que sale cada foto (la fecha naranja, la instantánea…). */
    val marco: Marco? = null,
    /** Solo las cámaras: el lado largo de la foto final, en píxeles (las de antes tenían pocos megapíxeles). */
    val ladoMaximo: Int? = null,
    /** Solo las cámaras: el año y los megapíxeles que se ven en el carrusel. */
    val ficha: String? = null,
    /** Solo las cámaras: qué aparato era (para dibujarlo en el selector). */
    val cuerpo: Cuerpo? = null,
) {
    /** Los aparatos de antes, para el dibujo del selector de cámaras. */
    enum class Cuerpo(val nombre: String) {
        COMPACTA("Compacta digital"), VIDEO("Videocámara"), MOVIL("Móvil"), INSTANTANEA("Instantánea"),
        DESECHABLE("Usar y tirar"), CARRETE("De carrete"), DESPEGABLE("Instantánea despegable"),
    }

    enum class Familia(val nombre: String) {
        COLOR("Color"), DIAPOSITIVA("Diapositiva"), NOCHE("Noche"), BLANCO_Y_NEGRO("Blanco y negro"), COPIA("Copia antigua"),
        /** Una cámara entera de antes: look, sensor, flash, resolución y marco. */
        CAMARA("Cámara"),
    }

    val esCamara get() = familia == Familia.CAMARA

    /** Ajustes y efectos con la intensidad de la barra (0..1; 1 = como está pensada). */
    fun conIntensidad(t: Float): Pair<Ajustes, Efectos> = ajustes.por(t) to efectos.por(t)

    companion object {
        private fun c(vararg p: Float) = p.toList().chunked(2).map { PuntoCurva(it[0], it[1]) }

        val NATURAL = Pelicula("natural", "Natural", "La foto tal cual sale de la cámara.", Familia.COLOR, Ajustes())

        val TODAS: List<Pelicula> = listOf(
            NATURAL,
            Pelicula(
                "atica200", "Ática 200", "Negativo de todos los días: pieles cálidas, sombras suaves, verdes tranquilos.", Familia.COLOR,
                Ajustes(
                    contraste = -0.1f, sombras = 0.15f, luces = -0.15f, temperatura = 0.12f, saturacion = -0.08f, intensidad = 0.12f, desvanecido = 0.12f,
                    curvas = Curvas(general = c(0f, 0.04f, 0.25f, 0.24f, 0.75f, 0.78f, 1f, 0.97f)),
                    hsl = mapOf(Banda.VERDE to Hsl(tono = 0.25f, saturacion = -0.25f), Banda.NARANJA to Hsl(saturacion = 0.05f, luz = 0.1f)),
                ),
                Efectos(grano = 0.25f, tamanoGrano = 1.1f, halacion = 0.08f),
                iso = 200,
            ),
            Pelicula(
                "egeo400", "Egeo 400", "Azules de mar y sombras frías: para la playa y los días claros.", Familia.COLOR,
                Ajustes(
                    contraste = 0.15f, temperatura = -0.08f, intensidad = 0.2f,
                    hsl = mapOf(Banda.AZUL to Hsl(tono = -0.15f, saturacion = 0.25f), Banda.AGUAMARINA to Hsl(saturacion = 0.2f), Banda.AMARILLO to Hsl(saturacion = -0.1f)),
                    calibracion = Calibracion(tonoAzul = -0.2f, saturacionAzul = 0.2f, tinteSombras = -0.2f),
                    virado = Virado(sombras = Color.hex("#1F4E66"), fuerzaSombras = 0.35f),
                ),
                Efectos(grano = 0.35f, vineta = 0.15f),
                iso = 400,
            ),
            Pelicula(
                "nyx1600", "Nyx 1600", "Película rápida para la noche: grano gordo, halos rojos en las luces, sombras verdosas.", Familia.NOCHE,
                Ajustes(
                    exposicion = 0.2f, contraste = -0.15f, sombras = 0.25f, negros = -0.1f, temperatura = 0.05f, saturacion = -0.1f, desvanecido = 0.2f,
                    curvas = Curvas(general = c(0f, 0.06f, 0.5f, 0.52f, 1f, 0.95f)),
                    calibracion = Calibracion(tinteSombras = -0.5f),
                    virado = Virado(sombras = Color.hex("#16443F"), fuerzaSombras = 0.4f, luces = Color.hex("#FFB070"), fuerzaLuces = 0.25f),
                ),
                Efectos(grano = 0.75f, tamanoGrano = 1.8f, granoColor = 0.35f, halacion = 0.55f),
                iso = 1600,
            ),
            Pelicula(
                "helios64", "Helios 64", "Diapositiva de colores muy vivos y negros profundos, como las fotos de viaje de antes.", Familia.DIAPOSITIVA,
                Ajustes(
                    contraste = 0.35f, negros = 0.15f, saturacion = 0.2f, intensidad = 0.15f, temperatura = 0.04f,
                    curvas = Curvas(general = c(0f, 0f, 0.3f, 0.26f, 0.7f, 0.75f, 1f, 1f)),
                    hsl = mapOf(Banda.ROJO to Hsl(saturacion = 0.2f, luz = -0.1f), Banda.AMARILLO to Hsl(tono = -0.1f, saturacion = 0.15f), Banda.AZUL to Hsl(luz = -0.15f, saturacion = 0.2f)),
                ),
                Efectos(grano = 0.15f, vineta = 0.25f),
                iso = 64,
            ),
            Pelicula(
                "itaca", "Ítaca", "De cine: piel naranja sobre fondos azul verdosos.", Familia.COLOR,
                Ajustes(
                    contraste = 0.2f, luces = -0.2f, sombras = 0.1f, saturacion = -0.05f,
                    virado = Virado(sombras = Color.hex("#1D5C63"), fuerzaSombras = 0.5f, luces = Color.hex("#F2A65A"), fuerzaLuces = 0.35f, balance = 0.1f),
                    hsl = mapOf(Banda.NARANJA to Hsl(saturacion = 0.1f), Banda.VERDE to Hsl(tono = 0.4f, saturacion = -0.3f), Banda.AZUL to Hsl(tono = -0.2f)),
                ),
                Efectos(grano = 0.2f, halacion = 0.15f, vineta = 0.2f),
                iso = 500,
            ),
            Pelicula(
                "delos", "Delos", "Luminosa y pastel, un poco pasada de luz: mañanas, flores, ropa blanca.", Familia.COLOR,
                Ajustes(
                    exposicion = 0.35f, contraste = -0.25f, luces = -0.3f, sombras = 0.3f, saturacion = -0.2f, temperatura = 0.05f, matiz = 0.08f, desvanecido = 0.3f,
                    hsl = mapOf(Banda.AZUL to Hsl(tono = 0.15f, saturacion = -0.2f, luz = 0.15f), Banda.VERDE to Hsl(tono = 0.2f, luz = 0.1f)),
                ),
                Efectos(grano = 0.15f),
                iso = 100,
            ),
            Pelicula(
                "olivo", "Olivo", "Verdes apagados y luces doradas: campo, otoño, tardes largas.", Familia.COLOR,
                Ajustes(
                    contraste = 0.05f, temperatura = 0.18f, saturacion = -0.15f, desvanecido = 0.15f,
                    hsl = mapOf(Banda.VERDE to Hsl(tono = -0.3f, saturacion = -0.35f, luz = -0.1f), Banda.AMARILLO to Hsl(tono = -0.2f, saturacion = 0.1f)),
                    virado = Virado(luces = Color.hex("#E8B04B"), fuerzaLuces = 0.35f),
                ),
                Efectos(grano = 0.3f, vineta = 0.2f),
                iso = 200,
            ),
            Pelicula(
                "anfora", "Ánfora", "Copia vieja de álbum: tonos tierra, negros lavados y alguna fuga de luz.", Familia.COPIA,
                Ajustes(
                    contraste = -0.1f, temperatura = 0.25f, matiz = 0.05f, saturacion = -0.25f, desvanecido = 0.45f,
                    curvas = Curvas(azul = c(0f, 0.08f, 1f, 0.88f), rojo = c(0f, 0.02f, 1f, 1f)),
                    virado = Virado(sombras = Color.hex("#5A3A2A"), fuerzaSombras = 0.4f, luces = Color.hex("#F3D9A4"), fuerzaLuces = 0.3f),
                ),
                Efectos(grano = 0.35f, fugas = 0.35f, polvo = 0.3f, vineta = 0.3f),
                iso = 100,
            ),
            Pelicula(
                "papiro", "Papiro", "Foto encontrada en un cajón: amarillenta, suave, con polvo.", Familia.COPIA,
                Ajustes(
                    contraste = -0.2f, temperatura = 0.3f, saturacion = -0.45f, desvanecido = 0.55f, luces = -0.2f,
                    virado = Virado(luces = Color.hex("#EBD8A8"), fuerzaLuces = 0.5f, sombras = Color.hex("#4A3B2A"), fuerzaSombras = 0.3f),
                ),
                Efectos(grano = 0.45f, polvo = 0.6f, vineta = 0.35f, fugas = 0.1f),
                iso = 50,
            ),
            Pelicula(
                "selene", "Selene", "Blanco y negro plateado, con mucho contraste y negros de verdad.", Familia.BLANCO_Y_NEGRO,
                Ajustes(
                    contraste = 0.35f, negros = 0.1f, blancos = 0.05f, monocromo = true, mezclaMono = Triple(0.45f, 0.45f, 0.10f),
                    curvas = Curvas(general = c(0f, 0f, 0.25f, 0.2f, 0.75f, 0.8f, 1f, 1f)),
                ),
                Efectos(grano = 0.4f, tamanoGrano = 1.4f, granoColor = 0f, vineta = 0.2f),
                iso = 400,
            ),
            Pelicula(
                "ceniza", "Ceniza", "Blanco y negro suave y lavado, de grises tranquilos.", Familia.BLANCO_Y_NEGRO,
                Ajustes(contraste = -0.2f, sombras = 0.2f, monocromo = true, desvanecido = 0.35f, mezclaMono = Triple(0.35f, 0.5f, 0.15f)),
                Efectos(grano = 0.3f, granoColor = 0f),
                iso = 125,
            ),
            Pelicula(
                "marmol", "Mármol", "Blanco y negro de estudio: piel clara, cielos oscuros (como con filtro rojo).", Familia.BLANCO_Y_NEGRO,
                Ajustes(contraste = 0.2f, luces = -0.1f, monocromo = true, mezclaMono = Triple(0.7f, 0.3f, 0.0f)),
                Efectos(grano = 0.2f, granoColor = 0f),
                iso = 100,
            ),
        )

        /**
         * Las cámaras de antes: cada una es un look entero (color, sensor, flash, lente, resolución y marco).
         * Nombres y recetas nuestros, inventados para Argeus (no copian ninguna app ni marca).
         */
        val CAMARAS: List<Pelicula> = listOf(
            Pelicula(
                "agata", "Ágata 2 MP", "Compacta digital de bolsillo: azules fríos, flash duro y la fecha naranja.", Familia.CAMARA,
                Ajustes(
                    contraste = 0.2f, luces = -0.1f, temperatura = -0.12f, matiz = -0.04f, saturacion = 0.08f, intensidad = 0.1f,
                    curvas = Curvas(azul = c(0f, 0.06f, 1f, 1f)),
                    hsl = mapOf(Banda.AZUL to Hsl(saturacion = 0.2f), Banda.NARANJA to Hsl(luz = 0.08f)),
                ),
                Efectos(ccd = 0.8f, destello = 0.55f, aberracion = 0.35f, vineta = 0.1f),
                iso = 100, marco = Marco.Fecha, ladoMaximo = 1600, ficha = "2003 · 2 MP", cuerpo = Cuerpo.COMPACTA,
            ),
            Pelicula(
                "coral", "Coral Zoom", "Colores de verano muy vivos, cielos cian y un poco de color corrido en los bordes.", Familia.CAMARA,
                Ajustes(
                    contraste = 0.25f, saturacion = 0.25f, intensidad = 0.2f, temperatura = 0.04f,
                    hsl = mapOf(Banda.AZUL to Hsl(tono = -0.25f, saturacion = 0.25f, luz = 0.05f), Banda.AGUAMARINA to Hsl(saturacion = 0.3f), Banda.ROJO to Hsl(saturacion = 0.1f)),
                ),
                Efectos(ccd = 0.55f, aberracion = 0.6f, vineta = 0.12f),
                iso = 100, ladoMaximo = 2272, ficha = "2005 · 4 MP", cuerpo = Cuerpo.COMPACTA,
            ),
            Pelicula(
                "nacar", "Nácar", "Lechosa y rosada, con bruma en las luces: fiestas, velas, luces de Navidad.", Familia.CAMARA,
                Ajustes(
                    exposicion = 0.15f, contraste = -0.2f, sombras = 0.2f, temperatura = 0.05f, matiz = 0.12f, saturacion = -0.1f, desvanecido = 0.25f,
                    virado = Virado(luces = Color.hex("#FFD3E0"), fuerzaLuces = 0.3f),
                ),
                Efectos(ccd = 0.5f, bruma = 0.6f, destello = 0.25f),
                iso = 200, marco = Marco.Fecha, ladoMaximo = 2048, ficha = "2004 · 3 MP", cuerpo = Cuerpo.COMPACTA,
            ),
            Pelicula(
                "brisa", "Brisa 5", "Cálida y suave, piel dorada y el ruido verdoso de los sensores de antes.", Familia.CAMARA,
                Ajustes(
                    contraste = 0.05f, sombras = 0.1f, temperatura = 0.15f, saturacion = -0.05f,
                    calibracion = Calibracion(tinteSombras = -0.35f),
                    hsl = mapOf(Banda.NARANJA to Hsl(saturacion = 0.1f, luz = 0.08f), Banda.VERDE to Hsl(tono = -0.15f, saturacion = -0.15f)),
                ),
                Efectos(ccd = 0.65f, aberracion = 0.25f, vineta = 0.08f),
                iso = 200, ladoMaximo = 2592, ficha = "2006 · 5 MP", cuerpo = Cuerpo.COMPACTA,
            ),
            Pelicula(
                "onix", "Ónix Flash", "Noche de fiesta: flash a quemarropa, fondo negro y brillos duros.", Familia.CAMARA,
                Ajustes(
                    contraste = 0.4f, negros = 0.25f, sombras = -0.2f, temperatura = -0.05f, saturacion = 0.1f,
                    curvas = Curvas(general = c(0f, 0f, 0.3f, 0.2f, 0.75f, 0.82f, 1f, 1f)),
                ),
                Efectos(ccd = 0.6f, destello = 1f, aberracion = 0.3f, vineta = 0.2f),
                iso = 400, marco = Marco.Fecha, ladoMaximo = 2048, ficha = "2006 · 3 MP", cuerpo = Cuerpo.COMPACTA,
            ),
            Pelicula(
                "pixel", "Píxel 1.3", "El primer móvil con cámara: poca resolución, verdes amarillos y todo blando.", Familia.CAMARA,
                Ajustes(
                    contraste = -0.05f, luces = -0.25f, temperatura = 0.08f, matiz = -0.12f, saturacion = -0.2f, desvanecido = 0.15f,
                    hsl = mapOf(Banda.VERDE to Hsl(tono = -0.3f), Banda.AZUL to Hsl(saturacion = -0.3f)),
                ),
                Efectos(ccd = 1f, aberracion = 0.5f, vineta = 0.15f),
                iso = 100, ladoMaximo = 1280, ficha = "2004 · 1,3 MP", cuerpo = Cuerpo.MOVIL,
            ),
            Pelicula(
                "lucerna", "Lucerna 35", "Compacta de carrete de juguete: viñeta fuerte, colores cruzados y fugas de luz.", Familia.CAMARA,
                Ajustes(
                    contraste = 0.35f, saturacion = 0.2f, intensidad = 0.15f,
                    curvas = Curvas(rojo = c(0f, 0f, 0.5f, 0.56f, 1f, 1f), azul = c(0f, 0.1f, 0.5f, 0.45f, 1f, 0.9f)),
                    virado = Virado(sombras = Color.hex("#16304F"), fuerzaSombras = 0.3f),
                ),
                Efectos(grano = 0.35f, vineta = 0.7f, fugas = 0.45f, aberracion = 0.2f),
                iso = 400, ficha = "1998 · 35 mm", cuerpo = Cuerpo.CARRETE,
            ),
            Pelicula(
                "sirena", "Sirena", "Cámara de usar y tirar con flash: grano, piel cálida y la fecha en la esquina.", Familia.CAMARA,
                Ajustes(
                    exposicion = 0.05f, contraste = 0.15f, temperatura = 0.14f, saturacion = 0.05f, desvanecido = 0.1f,
                    hsl = mapOf(Banda.VERDE to Hsl(tono = 0.2f, saturacion = -0.15f)),
                ),
                Efectos(grano = 0.5f, tamanoGrano = 1.5f, destello = 0.7f, vineta = 0.25f, halacion = 0.1f),
                iso = 400, marco = Marco.Fecha, ficha = "1999 · 27 fotos", cuerpo = Cuerpo.DESECHABLE,
            ),
            Pelicula(
                "perla", "Perla Instant", "Foto instantánea: suave, poco contraste, sombras cian y su marco blanco.", Familia.CAMARA,
                Ajustes(
                    exposicion = 0.1f, contraste = -0.25f, sombras = 0.15f, luces = -0.2f, saturacion = -0.15f, desvanecido = 0.3f,
                    virado = Virado(sombras = Color.hex("#2E6F73"), fuerzaSombras = 0.35f, luces = Color.hex("#FFF1D6"), fuerzaLuces = 0.25f),
                ),
                Efectos(grano = 0.15f, bruma = 0.25f, vineta = 0.2f),
                iso = 640, marco = Marco.Instantanea(), ficha = "Instantánea", cuerpo = Cuerpo.INSTANTANEA,
            ),
            Pelicula(
                "bronce", "Bronce B/N", "Blanco y negro de compacta con flash: duro, con grano y negros de verdad.", Familia.CAMARA,
                Ajustes(contraste = 0.45f, negros = 0.2f, monocromo = true, mezclaMono = Triple(0.5f, 0.42f, 0.08f)),
                Efectos(grano = 0.45f, tamanoGrano = 1.6f, granoColor = 0f, destello = 0.6f, vineta = 0.2f),
                iso = 400, marco = Marco.Fecha, ficha = "2001 · 400 B/N", cuerpo = Cuerpo.COMPACTA,
            ),
            // --- las de vídeo, la del móvil de teclas, las de ensueño y las de película (como en las apps de cámaras retro;
            //     nombres y recetas nuestros)
            Pelicula(
                "cinta90", "Cinta 90", "Videocámara de cinta: color corrido, líneas de tele, el temblor del cabezal y «PLAY» en pantalla.", Familia.CAMARA,
                Ajustes(
                    exposicion = 0.05f, contraste = -0.12f, luces = -0.25f, sombras = 0.1f, temperatura = 0.06f, saturacion = 0.22f, desvanecido = 0.12f,
                    hsl = mapOf(Banda.ROJO to Hsl(saturacion = 0.2f), Banda.AZUL to Hsl(tono = -0.1f, saturacion = 0.1f)),
                ),
                Efectos(cinta = 1f, grano = 0.2f, tamanoGrano = 1.6f, granoColor = 0.5f, vineta = 0.12f),
                iso = 400, marco = Marco.Cinta, ladoMaximo = 960, ficha = "1990 · VHS", cuerpo = Cuerpo.VIDEO,
            ),
            Pelicula(
                "icaro", "Ícaro DV", "Videocámara digital de cinta pequeña: nitidez de vídeo, líneas entrelazadas y cuadritos de compresión.", Familia.CAMARA,
                Ajustes(
                    contraste = 0.18f, luces = -0.15f, temperatura = -0.06f, saturacion = 0.05f, intensidad = 0.1f,
                    curvas = Curvas(general = c(0f, 0.03f, 0.5f, 0.5f, 1f, 0.97f)),
                ),
                Efectos(entrelazado = 0.85f, bloques = 0.5f, ccd = 0.35f, aberracion = 0.2f),
                iso = 200, marco = Marco.Cinta, ladoMaximo = 960, ficha = "2002 · MiniDV", cuerpo = Cuerpo.VIDEO,
            ),
            Pelicula(
                "velorosa", "Velo Rosa", "Compacta de ensueño: un velo de luz, pieles rosadas y blancas, flash suave. Para retratos.", Familia.CAMARA,
                Ajustes(
                    exposicion = 0.18f, contraste = -0.2f, luces = -0.3f, sombras = 0.15f, matiz = 0.1f, saturacion = -0.08f, desvanecido = 0.12f,
                    virado = Virado(luces = Color.hex("#FFD6E5"), fuerzaLuces = 0.35f, sombras = Color.hex("#4A3550"), fuerzaSombras = 0.15f),
                    hsl = mapOf(Banda.NARANJA to Hsl(luz = 0.12f, saturacion = -0.1f), Banda.ROJO to Hsl(tono = 0.1f)),
                ),
                Efectos(ccd = 0.45f, resplandor = 0.65f, bruma = 0.45f, destello = 0.3f),
                iso = 200, marco = Marco.Fecha, ladoMaximo = 2816, ficha = "2005 · 6 MP", cuerpo = Cuerpo.COMPACTA,
            ),
            Pelicula(
                "morfeo", "Morfeo", "Móvil de teclas: poquísima resolución, píxeles gordos y un brillo morado en las luces.", Familia.CAMARA,
                Ajustes(
                    contraste = -0.08f, luces = -0.22f, temperatura = -0.14f, matiz = 0.22f, saturacion = -0.1f, desvanecido = 0.12f,
                    virado = Virado(sombras = Color.hex("#2B1A4A"), fuerzaSombras = 0.45f, luces = Color.hex("#DCC2FF"), fuerzaLuces = 0.35f),
                ),
                Efectos(pixelado = 1f, ccd = 0.8f, bruma = 0.6f, resplandor = 0.3f, aberracion = 0.3f),
                iso = 100, ladoMaximo = 640, ficha = "2007 · VGA", cuerpo = Cuerpo.MOVIL,
            ),
            Pelicula(
                "calipso", "Calipso", "Compacta de foto suave, como de película japonesa: luz de más, verdes tiernos y sombras cian.", Familia.CAMARA,
                Ajustes(
                    exposicion = 0.22f, contraste = -0.22f, luces = -0.28f, sombras = 0.22f, temperatura = -0.03f, matiz = -0.05f, saturacion = -0.12f, desvanecido = 0.18f,
                    hsl = mapOf(Banda.VERDE to Hsl(tono = 0.2f, saturacion = -0.1f, luz = 0.1f), Banda.AZUL to Hsl(saturacion = -0.15f, luz = 0.1f), Banda.NARANJA to Hsl(luz = 0.08f)),
                    virado = Virado(sombras = Color.hex("#2D6670"), fuerzaSombras = 0.3f),
                ),
                Efectos(grano = 0.3f, blando = 0.35f, halacion = 0.12f, ccd = 0.2f),
                iso = 200, ladoMaximo = 3264, ficha = "2009 · 14 MP", cuerpo = Cuerpo.COMPACTA,
            ),
            Pelicula(
                "hermes", "Hermes Pack", "Instantánea despegable: colores apagados, sombras verdosas y la orilla negra de la química.", Familia.CAMARA,
                Ajustes(
                    contraste = -0.12f, sombras = 0.12f, luces = -0.15f, temperatura = -0.04f, saturacion = -0.2f, desvanecido = 0.25f,
                    curvas = Curvas(azul = c(0f, 0.07f, 1f, 0.94f)),
                    calibracion = Calibracion(tinteSombras = -0.3f),
                    virado = Virado(sombras = Color.hex("#24463A"), fuerzaSombras = 0.3f, luces = Color.hex("#F4E9D2"), fuerzaLuces = 0.2f),
                ),
                Efectos(grano = 0.25f, resplandor = 0.15f, vineta = 0.22f, fugas = 0.12f),
                iso = 100, marco = Marco.Despegable(), ladoMaximo = 2400, ficha = "Despegable", cuerpo = Cuerpo.DESPEGABLE,
            ),
            Pelicula(
                "ceres", "Ceres 100", "Negativo de carrete revelado del natural: sin enfocar de más, grano fino, colores de verdad.", Familia.CAMARA,
                Ajustes(
                    contraste = -0.05f, sombras = 0.12f, luces = -0.18f, temperatura = 0.06f, saturacion = -0.06f, desvanecido = 0.08f,
                    curvas = Curvas(general = c(0f, 0.03f, 0.25f, 0.23f, 0.75f, 0.78f, 1f, 0.98f)),
                    hsl = mapOf(Banda.VERDE to Hsl(tono = 0.15f, saturacion = -0.15f), Banda.NARANJA to Hsl(luz = 0.06f)),
                ),
                Efectos(grano = 0.3f, tamanoGrano = 1.2f, blando = 0.4f, halacion = 0.1f),
                iso = 100, ficha = "35 mm · RAW", cuerpo = Cuerpo.CARRETE,
            ),
        )

        fun porId(id: String): Pelicula = TODAS.firstOrNull { it.id == id } ?: CAMARAS.firstOrNull { it.id == id } ?: NATURAL
    }
}

/**
 * Lo que tiene una foto en el editor: el look, su intensidad, lo que has tocado tú encima y los efectos.
 * Se guarda con la foto (como JSON) y nunca se pisa el original: revelar otra vez siempre parte del archivo de la cámara.
 */
data class Revelado(
    val pelicula: String = Pelicula.NATURAL.id,
    val intensidad: Float = 1f,
    val ajustes: Ajustes = Ajustes(),
    val efectos: Efectos? = null,
    val recorte: Recorte? = null,
    val giro: Float = 0f,
    val marco: Marco = Marco.Ninguno,
) {
    /** Ajustes finales = look con su intensidad + lo tuyo. */
    fun ajustesFinales(): Ajustes = Pelicula.porId(pelicula).ajustes.por(intensidad) + ajustes

    /** Efectos finales: los tuyos si los has tocado; si no, los del look con su intensidad. */
    fun efectosFinales(): Efectos = efectos ?: Pelicula.porId(pelicula).efectos.por(intensidad)

    /** Revela en memoria (para miniaturas o pruebas; el móvil usa la tabla 3D en la GPU para la vista previa). */
    fun revelar(img: Imagen): Imagen = efectosFinales().aplicar(Lut3D.desde(ajustesFinales(), 33).aplicar(img))
}

/** Deshacer y rehacer en el editor. */
class Historial<T>(inicial: T, private val maximo: Int = 100) {
    private val atras = ArrayDeque<T>()
    private val adelante = ArrayDeque<T>()
    var actual: T = inicial
        private set

    fun poner(nuevo: T) {
        if (nuevo == actual) return
        atras.addLast(actual)
        if (atras.size > maximo) atras.removeFirst()
        adelante.clear()
        actual = nuevo
    }

    val puedeDeshacer get() = atras.isNotEmpty()
    val puedeRehacer get() = adelante.isNotEmpty()

    fun deshacer(): T {
        if (atras.isEmpty()) return actual
        adelante.addLast(actual)
        actual = atras.removeLast()
        return actual
    }

    fun rehacer(): T {
        if (adelante.isEmpty()) return actual
        atras.addLast(actual)
        actual = adelante.removeLast()
        return actual
    }
}
