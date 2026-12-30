package com.nocheconfy.argeus.ui.pantallas

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.pointer.pointerInput
import com.nocheconfy.argeus.ui.Ambiente
import com.nocheconfy.argeus.ui.piezas.BotonRedondo
import com.nocheconfy.argeus.ui.tema.Iconos
import com.nocheconfy.argeus.ui.tema.Sonido
import kotlinx.coroutines.delay

/** La fila de arriba de cada página: flecha para volver y, a la derecha, lo que haga falta. */
@Composable
fun Cabecera(amb: Ambiente, modifier: Modifier = Modifier, derecha: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        BotonRedondo(Iconos.atras, "Volver", sonido = Sonido.Cerrar) { amb.nav.volver() }
        Spacer(Modifier.weight(1f))
        derecha()
    }
}

/** Márgenes de 20 y el hueco de las barras del sistema (la app va de borde a borde). */
@Composable
fun rellenoPagina(abajo: Dp = 32.dp, arriba: Dp = 8.dp): PaddingValues {
    val b = WindowInsets.systemBars.asPaddingValues()
    return PaddingValues(start = 20.dp, end = 20.dp, top = b.calculateTopPadding() + arriba, bottom = b.calculateBottomPadding() + abajo)
}

/** True durante el primer instante de una pantalla: las entradas escalonadas solo se ven al abrirla. */
@Composable
fun recienAbierta(): Boolean {
    var r by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(1000); r = false }
    return r
}

/** Las páginas van encima de la cámara: esto hace que un toque en un hueco vacío no llegue al visor de debajo. */
fun Modifier.tapaLoDeDebajo(): Modifier = this.then(
    Modifier.pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
)
