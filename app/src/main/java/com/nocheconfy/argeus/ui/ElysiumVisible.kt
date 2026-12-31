package com.nocheconfy.argeus.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.nocheconfy.argeus.integracion.ElysiumFotos

/** Lo que una pantalla sabe de Elysium Móvil: si está (con su firma) y si tiene un PC enlazado (null: aún no lo ha dicho). */
data class EstadoElysium(val instalado: Boolean, val enlazado: Boolean?) {
    /** Está, pero sin PC: lo de «al PC» lleva a enlazarlo. */
    val faltaEnlazar get() = instalado && enlazado == false
}

/**
 * Elysium Móvil, mirado otra vez cada vez que la pantalla vuelve a primer plano (se puede instalar o quitar con Argeus
 * abierta) y cada vez que Elysium contesta. Sin Elysium, las pantallas no enseñan nada de «al PC».
 */
@Composable
fun rememberElysium(): EstadoElysium {
    val ctx = LocalContext.current
    var estado by remember { mutableStateOf(EstadoElysium(ElysiumFotos.instalada(ctx), ElysiumFotos.enlazado(ctx))) }
    LifecycleResumeEffect(Unit) {
        estado = EstadoElysium(ElysiumFotos.instalada(ctx), ElysiumFotos.enlazado(ctx))
        onPauseOrDispose { }
    }
    DisposableEffect(Unit) {
        val dejar = ElysiumFotos.escuchar(ctx) { estado = estado.copy(enlazado = ElysiumFotos.enlazado(ctx)) }
        onDispose { dejar() }
    }
    return estado
}
