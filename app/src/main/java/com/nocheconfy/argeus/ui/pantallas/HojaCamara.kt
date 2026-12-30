package com.nocheconfy.argeus.ui.pantallas

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nocheconfy.argeus.logica.DatosToma
import com.nocheconfy.argeus.logica.Marco
import com.nocheconfy.argeus.logica.OpcionesCamara
import com.nocheconfy.argeus.logica.Pelicula
import com.nocheconfy.argeus.logica.Revelado
import com.nocheconfy.argeus.revelado.Revelar
import com.nocheconfy.argeus.ui.Ambiente
import com.nocheconfy.argeus.ui.demo.Escenas
import com.nocheconfy.argeus.ui.piezas.DibujoCamara
import com.nocheconfy.argeus.ui.piezas.Interruptor
import com.nocheconfy.argeus.ui.piezas.PildoraOscura
import com.nocheconfy.argeus.ui.piezas.Seccion
import com.nocheconfy.argeus.ui.piezas.Segmentado
import com.nocheconfy.argeus.ui.piezas.panel
import com.nocheconfy.argeus.ui.tema.Colores
import com.nocheconfy.argeus.ui.tema.Haptica
import com.nocheconfy.argeus.ui.tema.Iconos
import com.nocheconfy.argeus.ui.tema.Sonido
import com.nocheconfy.argeus.ui.tema.entrada
import com.nocheconfy.argeus.ui.tema.fuerte
import com.nocheconfy.argeus.ui.tema.pulsable
import com.nocheconfy.argeus.ui.tema.texto
import com.nocheconfy.argeus.ui.tema.titulo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDateTime

/**
 * Los ajustes de una cámara de antes, como en las apps de cámaras retro: arriba cómo sale una foto con ella (con lo
 * que elijas aquí), y debajo su marco o su fecha, el flash, las fugas de luz, cuánto ruido mete el sensor y, en la
 * instantánea, el color del papel. Se guardan para la próxima vez.
 */
@Composable
fun ColumnScope.HojaCamara(amb: Ambiente, id: String) {
    val acc = amb.acc
    val p = Pelicula.porId(id)
    val todas by acc.opciones.collectAsState()
    val o = todas[id] ?: OpcionesCamara()
    fun poner(n: OpcionesCamara) = acc.ponerOpciones(id, n)
    val alto = LocalConfiguration.current.screenHeightDp.dp * 0.82f

    Column(Modifier.fillMaxWidth().heightIn(max = alto).padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DibujoCamara(p, Modifier.size(76.dp, 64.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                BasicText(p.nombre, style = titulo(28.sp), maxLines = 1)
                BasicText(listOfNotNull(p.ficha, p.cuerpo?.nombre).joinToString(" · "), style = fuerte(13.sp, Colores.Iris), maxLines = 1)
            }
        }
        Spacer(Modifier.height(8.dp))
        BasicText(p.descripcion, style = texto(14.sp, Colores.Gris))
        Spacer(Modifier.height(14.dp))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            AsiSale(p, o)
            var fila = 0
            OpcionesCamara.nombreMarco(p)?.let { nombre ->
                FilaOpcion(nombre, "Sale pintado en la foto", o.marco, fila++) { poner(o.copy(marco = it)) }
            }
            if (OpcionesCamara.tieneFlash(p)) FilaOpcion("Flash de la cámara", "El brillo duro en lo que está cerca", o.flash, fila++) { poner(o.copy(flash = it)) }
            if (OpcionesCamara.tieneFugas(p)) FilaOpcion("Fugas de luz", "Las manchas cálidas de un carrete velado", o.fugas, fila++) { poner(o.copy(fugas = it)) }
            if (OpcionesCamara.tieneRuido(p)) {
                Seccion("Ruido del sensor")
                val niveles = listOf(OpcionesCamara.RUIDO_SUAVE, 1f, OpcionesCamara.RUIDO_FUERTE)
                val k = niveles.indexOfFirst { kotlin.math.abs(it - o.ruido) < 0.01f }.coerceAtLeast(1)
                Segmentado(listOf("Suave", "Como es", "Fuerte"), k, Modifier.fillMaxWidth().entrada(fila++)) { i -> poner(o.copy(ruido = niveles[i])) }
            }
            if (OpcionesCamara.tienePapel(p) && o.marco) {
                Seccion("Papel")
                val actual = o.papel ?: (p.marco as? Marco.Instantanea)?.papel ?: Marco.PAPEL_BLANCO
                Row(Modifier.fillMaxWidth().entrada(fila++), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for ((nombre, c) in Marco.PAPELES) {
                        val sel = c == actual
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                            Box(
                                Modifier
                                    .size(40.dp)
                                    .pulsable(Sonido.Tic, Haptica.Tic, etiqueta = "Papel $nombre") { poner(o.copy(papel = c.takeIf { it != Marco.PAPEL_BLANCO })) }
                                    .semantics { stateDescription = if (sel) "Elegido" else "" }
                                    .clip(CircleShape)
                                    .background(Color(c))
                                    .border(if (sel) 3.dp else 1.dp, if (sel) Colores.Iris else Colores.Panel3, CircleShape),
                            )
                            Spacer(Modifier.height(4.dp))
                            BasicText(nombre, style = texto(11.sp, if (sel) Colores.Iris else Colores.Gris), maxLines = 1)
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            if (o.tocadas) PildoraOscura("Dejarla como venía", Modifier.fillMaxWidth(), icono = Iconos.girar) { poner(OpcionesCamara()) }
            Spacer(Modifier.height(22.dp))
        }
    }
}

/** «Así sale»: una escena de ejemplo revelada con la cámara y sus ajustes, con su marco. */
@Composable
private fun AsiSale(p: Pelicula, o: OpcionesCamara) {
    val ctx = LocalContext.current
    val foto by produceState<ImageBitmap?>(null, p.id, o) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                val r = Revelado(pelicula = p.id, marco = o.marcoDe(p), efectos = o.efectosDe(p))
                val base = Escenas.pintar(Escenas.Escena.RETRATO, 420, 560, 3)
                var b = Revelar.aBitmap(r.revelar(base))
                // como saldría: con los pocos megapíxeles de la cámara (a esta escala, en proporción)
                p.ladoMaximo?.let { lm ->
                    val k = (lm / 3000f).coerceIn(0.2f, 1f)
                    if (k < 0.99f) {
                        val chica = android.graphics.Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(8), (b.height * k).toInt().coerceAtLeast(8), true)
                        b = android.graphics.Bitmap.createScaledBitmap(chica, b.width, b.height, true)
                    }
                }
                Revelar.enMarco(ctx, b, r, DatosToma(momento = LocalDateTime.now(), pelicula = p.nombre)).asImageBitmap()
            }.getOrNull()
        }
    }
    Column(Modifier.fillMaxWidth().panel(Colores.Panel2, 22.dp).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(236.dp), contentAlignment = Alignment.Center) {
            Crossfade(foto, animationSpec = tween(220), label = "asi") { f ->
                if (f != null) Image(f, "Así sale una foto con ${p.nombre}", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                else Box(Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.height(8.dp))
        BasicText("Así sale", style = texto(12.sp, Colores.Gris))
    }
}

@Composable
private fun FilaOpcion(nombre: String, que: String, activo: Boolean, i: Int, alCambiar: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp).entrada(i).panel(Colores.Panel2, 20.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(nombre, style = fuerte(15.sp))
            BasicText(que, style = texto(12.sp, Colores.Gris))
        }
        Interruptor(activo, nombre, alCambiar = alCambiar)
    }
}

/**
 * Las ayudas de la imagen en Pro, como en las apps de cine: la rejilla para componer, las cebras donde se queman las
 * luces, el enfoque resaltado (los bordes nítidos se pintan en Iris) y el color falso para medir la luz a ojo.
 */
@Composable
fun ColumnScope.HojaAyudas(amb: Ambiente) {
    val p = amb.prefs()
    val a = p.ayudas
    fun poner(n: com.nocheconfy.argeus.logica.Ayudas) = amb.ponerPrefs(p.copy(ayudas = n))
    val conGpu = android.os.Build.VERSION.SDK_INT >= 33
    val alto = LocalConfiguration.current.screenHeightDp.dp * 0.82f
    Column(Modifier.fillMaxWidth().heightIn(max = alto).padding(horizontal = 20.dp)) {
        BasicText("Ayudas", style = titulo(30.sp))
        Spacer(Modifier.height(6.dp))
        BasicText("Para medir la luz y el enfoque como en las cámaras de cine. Solo se ven con los mandos abiertos y no salen en la foto.", style = texto(14.sp, Colores.Gris))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Seccion("Rejilla")
            FilaOpcion("Cuadrícula", "Para colocar lo importante", p.cuadricula, 0) { amb.ponerPrefs(p.copy(cuadricula = it)) }
            if (p.cuadricula) {
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth().entrada(1), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (r in com.nocheconfy.argeus.logica.Rejilla.entries) {
                        val sel = r == p.rejilla
                        Column(
                            Modifier
                                .weight(1f)
                                .pulsable(Sonido.Tic, Haptica.Tic, etiqueta = "Rejilla ${r.nombre}") { amb.ponerPrefs(p.copy(rejilla = r)) }
                                .semantics(mergeDescendants = true) { stateDescription = if (sel) "Elegida" else "" },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            androidx.compose.foundation.Canvas(
                                Modifier.fillMaxWidth().aspectRatio(0.75f).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                                    .background(if (sel) Colores.IrisHondo else Colores.Panel2)
                                    .border(if (sel) 2.dp else 0.dp, if (sel) Colores.Iris else Color.Transparent, androidx.compose.foundation.shape.RoundedCornerShape(10.dp)),
                            ) {
                                val c = if (sel) Colores.Iris else Colores.Gris
                                for (l in r.lineas()) drawLine(c, androidx.compose.ui.geometry.Offset(size.width * l[0], size.height * l[1]), androidx.compose.ui.geometry.Offset(size.width * l[2], size.height * l[3]), 1.4.dp.toPx())
                            }
                            Spacer(Modifier.height(4.dp))
                            BasicText(r.nombre, style = texto(11.sp, if (sel) Colores.Iris else Colores.Gris), maxLines = 1)
                        }
                    }
                }
            }
            Seccion("Luz y enfoque")
            if (!conGpu) BasicText("Las cebras, el enfoque resaltado y el color falso necesitan Android 13 o más.", style = texto(13.sp, Colores.Aviso))
            FilaOpcion("Cebras", "Rayas donde las luces se queman", a.cebras, 2) { poner(a.copy(cebras = it)) }
            if (a.cebras) {
                Spacer(Modifier.height(8.dp))
                val umbrales = listOf(0.9f, 0.95f, 0.99f)
                Segmentado(listOf("90 %", "95 %", "100 %"), umbrales.indexOfFirst { kotlin.math.abs(it - a.umbralCebras) < 0.01f }.coerceAtLeast(1), Modifier.fillMaxWidth().entrada(3)) { i ->
                    poner(a.copy(umbralCebras = umbrales[i]))
                }
            }
            FilaOpcion("Enfoque resaltado", "Lo nítido brilla en lila: gira el enfoque hasta que brille", a.picos, 4) { poner(a.copy(picos = it)) }
            FilaOpcion("Color falso", "Cada luz en un color: verde es el gris medio, rosa la piel", a.falso, 5) { poner(a.copy(falso = it)) }
            if (a.falso) {
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth().entrada(6), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for ((nombre, luz) in listOf("Negro" to 0.01f, "Sombra" to 0.06f, "Medio" to 0.41f, "Piel" to 0.6f, "Casi" to 0.96f, "Quemado" to 1f)) {
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape).background(Color(com.nocheconfy.argeus.logica.Ayudas.colorFalso(luz))))
                            Spacer(Modifier.height(4.dp))
                            BasicText(nombre, style = texto(10.sp, Colores.Gris), maxLines = 1)
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
