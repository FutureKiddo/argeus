package com.nocheconfy.argeus.ui

import android.content.IntentSender
import androidx.compose.ui.graphics.ImageBitmap
import com.nocheconfy.argeus.logica.FotoGaleria
import com.nocheconfy.argeus.logica.Hecho
import com.nocheconfy.argeus.logica.Lote
import com.nocheconfy.argeus.logica.Pistas

/**
 * La galería del móvil para «Ordenar fotos». Las pantallas no saben si detrás está la de verdad
 * ([com.nocheconfy.argeus.galeria.GaleriaReal], con MediaStore) o la de la demostración y las pruebas.
 */
interface Galeria {
    enum class Acceso {
        /** Puede verlas todas. */
        TODO,
        /** Android 14 o más con «acceso limitado»: solo las que elegiste. */
        ALGUNAS,
        /** Aún no hay permiso (o se negó). */
        NO,
        /** Android 10: no deja mandar a la papelera ni mover fotos de otras apps de una vez. */
        ANTIGUO,
    }

    fun acceso(): Acceso
    /** Los permisos que hay que pedir para verlas (dependen de la versión de Android). */
    val permisos: List<String>

    /** Todas las fotos de la galería (sin las de la papelera ni las que se están guardando). */
    suspend fun fotos(): List<FotoGaleria>
    suspend fun miniatura(f: FotoGaleria, lado: Int): ImageBitmap?
    /** Qué se ve en la foto (caras y cosas), con ML Kit en el móvil. Null si no se ha podido mirar. */
    suspend fun pistas(f: FotoGaleria): Pistas?

    /** Las que ya ordenaste otra vez (se saltan al volver). */
    fun yaVistas(): Set<Long>
    fun marcarVistas(ids: Collection<Long>)

    /** La carpeta de arriba (deslizar hacia arriba). */
    var favorita: String
    /** Las carpetas que has creado tú (aunque aún no tengan fotos). */
    var propias: List<String>

    /**
     * Hace lo decidido: primero la papelera y luego lo que se mueve, por tandas. [preguntar] enseña el aviso del
     * sistema («¿Permitir que Argeus mueva 12 fotos a la papelera?») y dice si se ha aceptado.
     */
    suspend fun aplicar(l: Lote, preguntar: suspend (IntentSender) -> Boolean): Hecho
}
