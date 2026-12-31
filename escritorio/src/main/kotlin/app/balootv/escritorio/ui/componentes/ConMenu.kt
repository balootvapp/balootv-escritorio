package app.balootv.escritorio.ui.componentes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import app.balootv.cerebro.catalogo.DondeVisto
import app.balootv.escritorio.inicio.EnSeguir
import app.balootv.escritorio.modelo.Tarjeta

/**
 * Abre el menú de un cartel ([app.balootv.escritorio.ui.EstadoMenuCartel]): la tarjeta, la de Seguir viendo si es de
 * ahí, el punto en píxeles de la ventana y, si se abrió con el teclado, con qué devolver el foco al cartel.
 */
fun interface AbrirMenu {
    fun abrir(t: Tarjeta, enSeguir: EnSeguir?, donde: Offset, volver: (() -> Unit)?, fila: DondeVisto, enEstrenos: Boolean)
}

/** Qué hace con lo visto la fila en la que está un cartel (la pone quien pinta la fila). Sin decirlo, lo muestra. */
val LocalDondeVisto = staticCompositionLocalOf { DondeVisto.NUNCA }

/** Si la fila en la que está un cartel es una de las dos con los estrenos de las series que se siguen. */
val LocalEnEstrenos = staticCompositionLocalOf { false }

/** Lo pone [app.balootv.escritorio.ui.Programa]; sin él (pruebas, otras ventanas) el cartel no tiene menú. */
val LocalMenuCartel = staticCompositionLocalOf<AbrirMenu?> { null }

/** La tecla de menú del teclado (la de al lado de Ctrl derecho) o Mayúsculas + F10, lo de siempre en Windows. */
fun esTeclaMenu(k: KeyEvent): Boolean =
    k.type == KeyEventType.KeyDown &&
        ((k.nativeKeyEvent as? java.awt.event.KeyEvent)?.keyCode == java.awt.event.KeyEvent.VK_CONTEXT_MENU || (k.key == Key.F10 && k.isShiftPressed))

/**
 * El menú del cartel [t]: con el clic derecho, en el punto del clic; con la tecla de menú (el cartel con el foco), en
 * su esquina de arriba a la derecha, y al cerrarse el foco vuelve a él. Va antes de [pulsable] en la cadena, para recibir
 * las teclas del cartel cuando tiene el foco.
 */
@Composable
fun Modifier.conMenu(t: Tarjeta, enSeguir: EnSeguir? = null): Modifier {
    val menu = LocalMenuCartel.current ?: return this
    val fila = LocalDondeVisto.current
    val enEstrenos = LocalEnEstrenos.current
    return conMenu(listOf(t, enSeguir, fila, enEstrenos)) { donde, volver -> menu.abrir(t, enSeguir, donde, volver, fila, enEstrenos) }
}

/** Lo mismo para cualquier menú: [abrir] recibe el punto y, con el teclado, con qué devolver el foco. [clave]: de qué es. */
@Composable
fun Modifier.conMenu(clave: Any?, abrir: (donde: Offset, volver: (() -> Unit)?) -> Unit): Modifier {
    val alAbrir by rememberUpdatedState(abrir)
    val sitio = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val foco = remember { FocusRequester() }
    return this
        .onGloballyPositioned { sitio[0] = it }
        .pointerInput(clave) {
            awaitPointerEventScope {
                while (true) {
                    val ev = awaitPointerEvent()
                    if (ev.type == PointerEventType.Press && ev.buttons.isSecondaryPressed) {
                        val c = ev.changes.firstOrNull() ?: continue
                        val donde = sitio[0]?.takeIf { it.isAttached }?.localToRoot(c.position) ?: continue
                        ev.changes.forEach { it.consume() }
                        alAbrir(donde, null)
                    }
                }
            }
        }
        .focusRequester(foco)
        .onKeyEvent { k ->
            if (!esTeclaMenu(k)) return@onKeyEvent false
            val c = sitio[0]?.takeIf { it.isAttached } ?: return@onKeyEvent false
            val donde = c.localToRoot(Offset(c.size.width * 0.75f, c.size.height * 0.25f))
            alAbrir(donde) { runCatching { foco.requestFocus() } }
            true
        }
}
