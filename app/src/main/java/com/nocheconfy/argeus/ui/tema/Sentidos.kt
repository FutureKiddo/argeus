package com.nocheconfy.argeus.ui.tema

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.staticCompositionLocalOf
import com.nocheconfy.argeus.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Los sonidos de Argeus («cristal y prisma»): los genera herramientas/sonidos.py, no son de nadie más. */
enum class Sonido(val recurso: Int, val volumen: Float) {
    Toque(R.raw.i_toque, 0.35f),
    Obturador(R.raw.i_obturador, 0.7f),
    Rafaga(R.raw.i_rafaga, 0.5f),
    Cuenta(R.raw.i_cuenta, 0.5f),
    Encaja(R.raw.i_encaja, 0.6f),
    Look(R.raw.i_look, 0.35f),
    Guardar(R.raw.i_guardar, 0.6f),
    Pasar(R.raw.i_pasar, 0.4f),
    Revelar(R.raw.i_revelar, 0.7f),
    Abrir(R.raw.i_abrir, 0.4f),
    Cerrar(R.raw.i_cerrar, 0.35f),
    Enfoque(R.raw.i_enfoque, 0.4f),
    Error(R.raw.i_error, 0.5f),
    Tic(R.raw.i_tic, 0.3f),
}

/** Las vibraciones, cada una con su sitio (lo mismo que el sonido, pero en la mano). */
enum class Haptica { Toque, Confirmar, Rechazar, Tic, Umbral, Largo }

/** Sonido + vibración. En las pruebas se cambia por uno que solo apunta lo que se ha pedido. */
interface Sentidos {
    val sonido: StateFlow<Boolean>
    val vibracion: StateFlow<Boolean>
    fun ponerSonido(si: Boolean)
    fun ponerVibracion(si: Boolean)
    fun oir(s: Sonido)
    fun sentir(h: Haptica, vista: View?)

    /** Lo normal: un toque suena y vibra a la vez. */
    fun las2(s: Sonido, h: Haptica, vista: View?) { oir(s); sentir(h, vista) }
}

val LocalSentidos = staticCompositionLocalOf<Sentidos> { Mudos }

/** Para las vistas previas: no hace nada. */
object Mudos : Sentidos {
    override val sonido = MutableStateFlow(false)
    override val vibracion = MutableStateFlow(false)
    override fun ponerSonido(si: Boolean) {}
    override fun ponerVibracion(si: Boolean) {}
    override fun oir(s: Sonido) {}
    override fun sentir(h: Haptica, vista: View?) {}
}

/**
 * Los de verdad: SoundPool (sale al instante, sin cortar la música que suene) y las vibraciones del sistema.
 * Si el móvil está en silencio o en vibración, no suena nada; lo que el usuario apague en Ajustes, tampoco.
 */
class SentidosReales(ctx: Context) : Sentidos {
    private val app = ctx.applicationContext
    private val prefs = app.getSharedPreferences("sentidos", Context.MODE_PRIVATE)
    private val audio = app.getSystemService(AudioManager::class.java)
    private val pool = SoundPool.Builder()
        .setMaxStreams(6)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        ).build()
    private val listos = HashSet<Int>()
    private val ids = Sonido.entries.associateWith { pool.load(app, it.recurso, 1) }

    init {
        pool.setOnLoadCompleteListener { _, id, estado -> if (estado == 0) synchronized(listos) { listos += id } }
    }

    override val sonido = MutableStateFlow(prefs.getBoolean("sonido", true))
    override val vibracion = MutableStateFlow(prefs.getBoolean("vibracion", true))

    override fun ponerSonido(si: Boolean) { sonido.value = si; prefs.edit().putBoolean("sonido", si).apply() }
    override fun ponerVibracion(si: Boolean) { vibracion.value = si; prefs.edit().putBoolean("vibracion", si).apply() }

    override fun oir(s: Sonido) {
        if (!sonido.value) return
        if (audio?.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        val id = ids[s] ?: return
        if (synchronized(listos) { id !in listos }) return
        pool.play(id, s.volumen, s.volumen, 1, 0, 1f)
    }

    override fun sentir(h: Haptica, vista: View?) {
        if (!vibracion.value || vista == null) return
        val c = when (h) {
            Haptica.Toque -> HapticFeedbackConstants.VIRTUAL_KEY
            Haptica.Confirmar -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
            Haptica.Rechazar -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
            Haptica.Tic -> if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_FREQUENT_TICK else HapticFeedbackConstants.CLOCK_TICK
            Haptica.Umbral -> if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE else HapticFeedbackConstants.CONTEXT_CLICK
            Haptica.Largo -> HapticFeedbackConstants.LONG_PRESS
        }
        vista.performHapticFeedback(c)
    }
}
