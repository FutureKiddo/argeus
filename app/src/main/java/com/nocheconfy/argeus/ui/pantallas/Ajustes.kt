package com.nocheconfy.argeus.ui.pantallas

import androidx.compose.foundation.layout.Arrangement
import com.nocheconfy.argeus.BuildConfig
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nocheconfy.argeus.logica.Papelera
import com.nocheconfy.argeus.logica.Toma
import com.nocheconfy.argeus.integracion.ElysiumFotos
import com.nocheconfy.argeus.ui.Ambiente
import com.nocheconfy.argeus.ui.Ruta
import com.nocheconfy.argeus.ui.Textos
import com.nocheconfy.argeus.ui.rememberElysium
import com.nocheconfy.argeus.ui.piezas.Interruptor
import com.nocheconfy.argeus.ui.piezas.PildoraOscura
import com.nocheconfy.argeus.ui.piezas.Seccion
import com.nocheconfy.argeus.ui.piezas.panel
import com.nocheconfy.argeus.ui.tema.Colores
import com.nocheconfy.argeus.ui.tema.Haptica
import com.nocheconfy.argeus.ui.tema.Icono
import com.nocheconfy.argeus.ui.tema.Iconos
import com.nocheconfy.argeus.ui.tema.LocalSentidos
import com.nocheconfy.argeus.ui.tema.Sonido
import com.nocheconfy.argeus.ui.tema.entrada
import com.nocheconfy.argeus.ui.tema.fuerte
import com.nocheconfy.argeus.ui.tema.pulsable
import com.nocheconfy.argeus.ui.tema.texto
import com.nocheconfy.argeus.ui.tema.titulo
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** AJUSTES: lo que se ve en la cámara, cómo dispara la guía, el sonido y la papelera. */
@Composable
fun PantallaAjustes(amb: Ambiente) {
    val context = LocalContext.current
    val nav = amb.nav
    val sentidos = LocalSentidos.current
    val sonido by sentidos.sonido.collectAsState()
    val vibracion by sentidos.vibracion.collectAsState()
    val tomas by amb.acc.tomas.collectAsState()
    val p = amb.prefs()
    val scope = rememberCoroutineScope()
    val recien = recienAbierta()
    val enPapelera = tomas.count { it.estado == Toma.Estado.DESCARTADA }
    var mandarElysiumAuto by remember { mutableStateOf(ElysiumFotos.auto(context)) }
    val elysium = rememberElysium()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = rellenoPagina(abajo = 40.dp)) {
        item("cabecera") { Cabecera(amb, Modifier.entrada(0, recien)) }
        item("titulo") { BasicText("Ajustes", Modifier.semantics { heading() }.entrada(1, recien), style = titulo(44.sp)) }

        item("camara") {
            Bloque("En la cámara", Modifier.entrada(2, recien)) {
                Opcion(Iconos.rejilla, "Cuadrícula", "Los tercios, para colocar lo importante.") {
                    Interruptor(p.cuadricula, "Cuadrícula") { amb.ponerPrefs(p.copy(cuadricula = it)) }
                }
                Opcion(Iconos.nivel, "Nivel", "Una línea que se pone lila cuando el móvil está recto.") {
                    Interruptor(p.nivel, "Nivel") { amb.ponerPrefs(p.copy(nivel = it)) }
                }
                if (p.nivel) Opcion(
                    Iconos.nivel, "Calibrar el nivel",
                    if (p.calibracionNivel != 0f) "Calibrado: corrige " + String.format(java.util.Locale.forLanguageTag("es"), "%.1f", p.calibracionNivel) + "°. Apoya el móvil recto y vuelve a tocar para repetirlo."
                    else "Si marca torcido con el móvil recto: apóyalo recto (de pie o tumbado) y toca «Calibrar».",
                ) {
                    PildoraOscura("Calibrar", icono = Iconos.nivel, alto = 40.dp) {
                        val c = amb.acc.calibrarNivel()
                        if (c != null) {
                            amb.ponerPrefs(p.copy(calibracionNivel = c))
                            nav.avisar("Nivel calibrado", if (p.calibracionNivel != 0f || c != 0f) "Quitar" else null) {
                                amb.ponerPrefs(amb.prefs().copy(calibracionNivel = 0f))
                            }
                        } else nav.avisar("Pon el móvil casi recto (de pie o tumbado) para calibrar")
                    }
                }
                if (p.nivel && p.calibracionNivel != 0f) PildoraOscura(
                    "Quitar la calibración", Modifier.fillMaxWidth().padding(top = 6.dp), icono = Iconos.cerrar,
                ) { amb.ponerPrefs(p.copy(calibracionNivel = 0f)); nav.avisar("Nivel sin calibrar") }
                Opcion(Iconos.selfi, "Selfis como en un espejo", "La foto sale igual que la ves al hacerla.") {
                    Interruptor(p.espejo, "Selfis como en un espejo") { amb.ponerPrefs(p.copy(espejo = it)) }
                }
            }
        }

        item("guia") {
            Bloque("Con una guía", Modifier.entrada(3, recien)) {
                Opcion(Iconos.guia, "Disparar sola al encajar", "Cuando tu postura coincide con la guía, hace la foto sin tocar nada.") {
                    Interruptor(p.disparoSolo, "Disparar sola al encajar") { amb.ponerPrefs(p.copy(disparoSolo = it)) }
                }
            }
        }

        item("sentidos") {
            Bloque("Sonido y vibración", Modifier.entrada(4, recien)) {
                Opcion(Iconos.sonido, "Sonidos", "Obturador de cristal y toques suaves. Callan con el móvil en silencio.") {
                    Interruptor(sonido, "Sonidos") { sentidos.ponerSonido(it); if (it) sentidos.oir(Sonido.Obturador) }
                }
                Opcion(Iconos.vibrar, "Vibración", "Un toque en cada foto y al encajar con la guía.") {
                    Interruptor(vibracion, "Vibración") { sentidos.ponerVibracion(it) }
                }
                PildoraOscura("Escuchar los sonidos", Modifier.fillMaxWidth().padding(top = 6.dp), icono = Iconos.sonido, sonido = null, habilitado = sonido) {
                    scope.launch {
                        listOf(Sonido.Enfoque, Sonido.Obturador, Sonido.Encaja, Sonido.Guardar, Sonido.Revelar).forEach { s ->
                            sentidos.oir(s); delay(if (s == Sonido.Revelar) 1400 else 750)
                        }
                    }
                }
            }
        }

        item("fotos") {
            Bloque("Tus fotos", Modifier.entrada(5, recien)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .pulsable(Sonido.Abrir, Haptica.Toque, etiqueta = "Abrir la papelera") { nav.ir(Ruta.Papelera) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.padding(end = 14.dp)) { Icono(Iconos.papelera, Colores.Iris) }
                    Column(Modifier.weight(1f)) {
                        BasicText("Papelera", style = fuerte(16.sp))
                        BasicText(
                            if (enPapelera == 0) "Vacía. Lo descartado se borra solo a los ${Papelera.DIAS} días." else "${Textos.fotos(enPapelera)} · se borran solas a los ${Papelera.DIAS} días",
                            style = texto(13.sp, Colores.Gris),
                        )
                    }
                    Icono(Iconos.derecha, Colores.Gris2, tam = 18.dp)
                }
                Opcion(Iconos.descargar, "Al revelar", "La foto revelada se guarda en tu galería, en el álbum Argeus. La original no se toca.") {}
                // solo con Elysium Móvil (y su firma): es Elysium quien las sube a tu PC (cifradas). Sin PC enlazado,
                // la opción lleva a enlazarlo.
                if (elysium.faltaEnlazar) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .pulsable(Sonido.Abrir, Haptica.Toque, etiqueta = "Enlaza tu PC") {
                                if (!ElysiumFotos.abrir(context, "enlazar")) nav.avisar("No se ha podido abrir Elysium")
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.padding(end = 14.dp)) { Icono(Iconos.compartir, Colores.Iris, tam = 22.dp) }
                        Column(Modifier.weight(1f).padding(end = 10.dp)) {
                            BasicText("Mandar al PC", style = fuerte(16.sp))
                            Spacer(Modifier.height(2.dp))
                            BasicText("Enlaza Elysium con tu PC y tus fotos podrán ir solas.", style = texto(13.sp, Colores.Gris))
                        }
                        Icono(Iconos.derecha, Colores.Gris2, tam = 18.dp)
                    }
                } else if (elysium.instalado) Opcion(Iconos.compartir, "Mandar al PC", "Las fotos y los collages que guardes van solos a tu PC, con Elysium. Cada foto tiene también su botón.") {
                    Interruptor(mandarElysiumAuto, "Mandar al PC las fotos que guardes") {
                        mandarElysiumAuto = it
                        ElysiumFotos.ponerAuto(context, it)
                    }
                }
            }
        }

        item("pie") {
            Row(Modifier.fillMaxWidth().padding(top = 28.dp).entrada(6, recien), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icono(Iconos.pelicula, Colores.Iris, tam = 18.dp)
                Spacer(Modifier.width(10.dp))
                BasicText("Argeus ${BuildConfig.VERSION_NAME} · nada sale de tu móvil si no lo pides", style = texto(13.sp, Colores.Gris))
            }
        }
    }
}

@Composable
private fun Bloque(titulo: String, modifier: Modifier = Modifier, contenido: @Composable ColumnScope.() -> Unit) {
    Column(modifier) {
        Seccion(titulo)
        Column(Modifier.fillMaxWidth().panel().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = contenido)
    }
}

@Composable
private fun Opcion(icono: ImageVector, nombre: String, detalle: String?, derecha: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.padding(end = 14.dp)) { Icono(icono, Colores.Iris, tam = 22.dp) }
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            BasicText(nombre, style = fuerte(16.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (detalle != null) {
                Spacer(Modifier.height(2.dp))
                BasicText(detalle, style = texto(13.sp, Colores.Gris))
            }
        }
        derecha()
    }
}
