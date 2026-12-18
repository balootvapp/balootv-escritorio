package app.balootv.escritorio.ventana

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * La pantalla completa del programa (sin barra de título ni barra de tareas): F11 o el botón de arriba a la derecha
 * la ponen; F11 o Esc la quitan, y vuelve a como estaba (maximizada o con su tamaño). Es la «sin bordes» de
 * [SinBordes], no `WindowPlacement.Fullscreen` de Compose, que usa la exclusiva y hacía parpadear algunos monitores.
 */
class PantallaCompleta(private val ventana: () -> ComposeWindow? = { null }) {
    /** Para que el botón de la barra cambie de texto: el estado de [SinBordes] no es de Compose. */
    var activa: Boolean by mutableStateOf(false)
        private set

    /** Cómo estaba antes de entrar, para guardarlo si se cierra el programa en pantalla completa. */
    val maximizadaAntes: Boolean get() = ventana()?.let { SinBordes.de(it).maximizadaAntes } ?: true
    val limitesAntes: java.awt.Rectangle? get() = ventana()?.let { SinBordes.de(it).limitesAntes }

    fun alternar() = poner(!activa)

    fun poner(si: Boolean) {
        val v = ventana() ?: return
        val sb = SinBordes.de(v)
        sb.poner(si)
        activa = sb.activa
    }

    /** Para `onPreviewKeyEvent` de la ventana: F11 alterna; Esc solo la quita (si no, Esc es «atrás»). */
    fun teclas(e: KeyEvent): Boolean {
        if (e.type != KeyEventType.KeyDown) return false
        return when {
            e.key == Key.F11 -> { alternar(); true }
            e.key == Key.Escape && activa -> { poner(false); true }
            else -> false
        }
    }
}

val LocalPantallaCompleta = staticCompositionLocalOf<PantallaCompleta?> { null }
