package com.nocheconfy.argeus.ui.pantallas

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.nocheconfy.argeus.mudanza.MudanzaArgeus
import com.nocheconfy.argeus.ui.piezas.Pildora
import com.nocheconfy.argeus.ui.piezas.PildoraOscura
import com.nocheconfy.argeus.ui.tema.Colores
import com.nocheconfy.argeus.ui.tema.Icono
import com.nocheconfy.argeus.ui.tema.Iconos
import com.nocheconfy.argeus.ui.tema.texto
import com.nocheconfy.argeus.ui.tema.titulo
import kotlinx.coroutines.launch
import java.util.Locale

/** «1,2 GB» o «340 MB». */
fun tamano(bytes: Long): String {
    val mb = bytes / 1_048_576.0
    return if (mb >= 1024) String.format(Locale.forLanguageTag("es"), "%.1f GB", mb / 1024) else "${Math.round(mb).coerceAtLeast(1)} MB"
}

/** El hueco de todas: el icono, el título, el texto y, debajo, lo que toque (botones, la barra). */
@Composable
private fun Hueco(titulo: String, texto: String, icono: androidx.compose.ui.graphics.vector.ImageVector = Iconos.ojo, abajo: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Colores.Hondo).statusBarsPadding().navigationBarsPadding().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icono(icono, Colores.Iris, tam = 44.dp)
        Spacer(Modifier.height(18.dp))
        BasicText(titulo, style = titulo(26.sp).copy(textAlign = TextAlign.Center))
        Spacer(Modifier.height(8.dp))
        BasicText(texto, style = texto(16.sp, Colores.Gris).copy(textAlign = TextAlign.Center))
        Spacer(Modifier.height(28.dp))
        abajo()
    }
}

/** Lo que va pasando en la mudanza. */
private sealed interface Paso {
    data object Pregunta : Paso
    data object SinPuente : Paso
    data class Trayendo(val bytes: Long, val total: Long) : Paso
    data class Fallo(val motivo: String) : Paso
}

/**
 * La mudanza de Iridia a Argeus, al abrir Argeus por primera vez. Si Argeus está vacía, empieza sola. Si ya tiene
 * fotos suyas, pregunta antes. Con la Iridia de antes (sin el puente), pide actualizarla. [traer] hace el trabajo
 * (MudanzaArgeus.traer) y [alAcabar] sigue cuando ya está todo en su sitio.
 */
@Composable
fun PantallaMudanza(
    vieja: MudanzaArgeus.Vieja,
    tieneDatos: Boolean,
    traer: suspend (alAvanzar: (Long, Long) -> Unit) -> MudanzaArgeus.Resultado,
    alAcabar: (MudanzaArgeus.Resultado.Bien) -> Unit,
    sinTraerNada: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var paso by remember {
        mutableStateOf(
            when {
                vieja != MudanzaArgeus.Vieja.PUENTE -> Paso.SinPuente
                tieneDatos -> Paso.Pregunta
                else -> Paso.Trayendo(0, 0)
            },
        )
    }
    fun empezar() {
        paso = Paso.Trayendo(0, 0)
        scope.launch {
            when (val r = traer { b, t -> paso = Paso.Trayendo(b, t) }) {
                is MudanzaArgeus.Resultado.Bien -> alAcabar(r)
                is MudanzaArgeus.Resultado.Mal -> paso = Paso.Fallo(r.motivo)
            }
        }
    }
    // Argeus vacía: no hay nada que decidir, se trae todo nada más abrir
    LaunchedEffect(Unit) { if (paso is Paso.Trayendo) empezar() }

    when (val p = paso) {
        Paso.Pregunta -> Hueco(
            "Tus fotos de Iridia",
            "Argeus es Iridia con otro nombre. Ya tienes fotos en Argeus: si traes las de Iridia, las sustituyen.",
        ) {
            Pildora("Traer las de Iridia", Modifier.fillMaxWidth(), icono = Iconos.descargar) { empezar() }
            Spacer(Modifier.height(10.dp))
            PildoraOscura("Quedarme con las de Argeus", Modifier.fillMaxWidth()) { sinTraerNada() }
        }
        Paso.SinPuente -> Hueco(
            "Actualiza Iridia primero",
            "Para traerte tus fotos, guías y ajustes, Iridia tiene que estar en su última versión. Actualízala en la tienda de Elysium y vuelve a abrir Argeus.",
        ) {
            PildoraOscura("Empezar sin traer nada", Modifier.fillMaxWidth()) { sinTraerNada() }
        }
        is Paso.Trayendo -> {
            val parte = if (p.total > 0) (p.bytes.toFloat() / p.total).coerceIn(0f, 1f) else 0f
            val visto by animateFloatAsState(parte, label = "mudanza")
            Hueco(
                "Trayendo tus fotos",
                "Argeus es Iridia con otro nombre. Se trae tus fotos, tus guías y tus ajustes; no cierres la app.",
                icono = Iconos.descargar,
            ) {
                Box(
                    Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Colores.Panel3)
                        .semantics { progressBarRangeInfo = ProgressBarRangeInfo(parte, 0f..1f) },
                ) {
                    Box(Modifier.fillMaxWidth(visto).height(8.dp).clip(CircleShape).background(Colores.Iris))
                }
                Spacer(Modifier.height(10.dp))
                BasicText(
                    if (p.total > 0) "${tamano(p.bytes)} de ${tamano(p.total)}" else "Preparando…",
                    style = texto(14.sp, Colores.Gris),
                )
            }
        }
        is Paso.Fallo -> Hueco("No se ha podido", p.motivo, icono = Iconos.cerrar) {
            Pildora("Volver a probar", Modifier.fillMaxWidth(), icono = Iconos.girar) { empezar() }
            Spacer(Modifier.height(10.dp))
            PildoraOscura("Empezar sin traer nada", Modifier.fillMaxWidth()) { sinTraerNada() }
        }
    }
}

/**
 * Después de la mudanza (ya reiniciada): todo está en Argeus y se ofrece quitar Iridia. Si Iridia ya no está al
 * volver (se ha quitado), se sigue sola.
 */
@Composable
fun PantallaQuitarIridia(hecha: MudanzaArgeus.Hecha?, iridiaInstalada: () -> Boolean, quitar: () -> Unit, empezar: () -> Unit) {
    LifecycleResumeEffect(Unit) {
        if (!iridiaInstalada()) empezar()
        onPauseOrDispose { }
    }
    val cuanto = when {
        hecha == null -> "Tus fotos, tus guías y tus ajustes"
        hecha.fotos == 1 -> "Tu foto (${tamano(hecha.bytes)} en total), tus guías y tus ajustes"
        else -> "Tus ${hecha.fotos} fotos (${tamano(hecha.bytes)} en total), tus guías y tus ajustes"
    }
    Hueco("Ya tienes todo en Argeus", "$cuanto ya están aquí. Iridia ya no hace falta: puedes quitarla.", icono = Iconos.hecho) {
        Pildora("Quitar Iridia", Modifier.fillMaxWidth(), icono = Iconos.papelera) { quitar() }
        Spacer(Modifier.height(10.dp))
        PildoraOscura("Empezar", Modifier.fillMaxWidth()) { empezar() }
    }
}

/** En el puente (la última Iridia), cuando Argeus ya se ha llevado los datos: solo esto. */
@Composable
fun PantallaYaUsasArgeus(argeusInstalada: Boolean, abrirArgeus: () -> Unit, quitarEsta: () -> Unit) {
    Hueco("Ya usas Argeus", "Tus fotos, tus guías y tus ajustes están en Argeus, que es esta misma cámara con otro nombre. Esta app ya no hace falta.") {
        if (argeusInstalada) {
            Pildora("Abrir Argeus", Modifier.fillMaxWidth(), icono = Iconos.ojo) { abrirArgeus() }
            Spacer(Modifier.height(10.dp))
        }
        PildoraOscura("Quitar esta app", Modifier.fillMaxWidth(), icono = Iconos.papelera) { quitarEsta() }
    }
}
