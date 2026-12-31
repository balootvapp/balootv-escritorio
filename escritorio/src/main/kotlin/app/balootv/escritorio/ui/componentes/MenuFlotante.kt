package app.balootv.escritorio.ui.componentes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.balootv.escritorio.ui.tema.Colores
import app.balootv.escritorio.ui.tema.Escala
import app.balootv.escritorio.ui.tema.cristal
import app.balootv.escritorio.ui.tema.estilo

/**
 * Un menú encima de todo: lo que pinta [contenido] para [abierto], en el punto [donde] de la ventana (en píxeles) sin
 * salirse de ella. Al pulsar fuera, [onCerrar].
 */
@Composable
internal fun <T : Any> MenuFlotante(
    abierto: T?,
    donde: (T) -> Offset,
    onCerrar: () -> Unit,
    /** Sitio que se guarda debajo para lo que aún puede llegar. */
    reserva: (T) -> Dp = { 0.dp },
    contenido: @Composable (T) -> Unit,
) {
    var origen by remember { mutableStateOf(Offset.Zero) }
    // Lo último abierto, para que se vea mientras se va.
    var ultimo by remember { mutableStateOf<T?>(null) }
    if (abierto != null) ultimo = abierto
    // Dónde quedó al abrirse: si después le llega otra fila, las que ya estaban no se mueven bajo el ratón.
    val sitio = remember { SitioDelMenu() }
    if (abierto == null) sitio.cerrado = true else if (sitio.cerrado) { sitio.cerrado = false; sitio.arriba = null }
    Box(Modifier.fillMaxSize().onGloballyPositioned { origen = it.positionInRoot() }) {
        if (abierto != null) {
            Box(
                Modifier.fillMaxSize().pointerInput(abierto) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false).consume()
                        onCerrar()
                    }
                },
            )
        }
        val m = ultimo ?: return@Box
        val punto = donde(m) - origen
        Box(
            Modifier.layout { medible, limites ->
                val p = medible.measure(limites.copy(minWidth = 0, minHeight = 0))
                val margen = 12.dp.roundToPx()
                val x = punto.x.toInt().coerceIn(margen, (limites.maxWidth - p.width - margen).coerceAtLeast(margen))
                // Si no cabe debajo del punto, se abre hacia arriba.
                val hastaAbajo = limites.maxHeight - margen - p.height - reserva(m).roundToPx()
                val y = (sitio.arriba ?: if (punto.y > hastaAbajo) minOf(punto.y.toInt() - p.height, hastaAbajo) else punto.y.toInt())
                    .coerceIn(margen, (limites.maxHeight - p.height - margen).coerceAtLeast(margen))
                if (p.height > 0) sitio.arriba = y
                layout(limites.maxWidth, limites.maxHeight) { p.place(x, y) }
            },
        ) {
            AnimatedVisibility(
                abierto != null,
                enter = fadeIn(tween(120)) + scaleIn(tween(120), initialScale = 0.96f, transformOrigin = TransformOrigin(0f, 0f)),
                exit = fadeOut(tween(100)),
            ) { contenido(m) }
        }
    }
}

private class SitioDelMenu {
    var arriba: Int? = null
    var cerrado = true
}

/** Una fila de [TarjetaDeMenu]. */
internal class FilaDeMenu(val icono: String, val texto: String, val onClick: () -> Unit)

/**
 * La tarjeta de cristal de un menú: el título, una línea debajo (hasta [lineas]) y una fila por acción. Al abrirse con
 * otra [clave] el foco va a la primera fila. Las flechas y el tabulador se quedan dentro.
 */
@Composable
internal fun TarjetaDeMenu(clave: Any, titulo: String, linea: String?, filas: List<FilaDeMenu>, lineas: Int = 1, ancho: Dp = 300.dp) {
    val focos = remember(clave, filas.size) { filas.map { FocusRequester() } }
    var enFoco by remember(clave) { mutableStateOf(0) }
    LaunchedEffect(clave) { runCatching { focos.firstOrNull()?.requestFocus() } }
    Column(
        Modifier.width(ancho).cristal(RoundedCornerShape(16.dp), Colores.CRISTAL_OPACO).padding(8.dp)
            .onPreviewKeyEvent { k ->
                if (k.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val paso = when (k.key) {
                    Key.DirectionDown -> 1
                    Key.DirectionUp -> -1
                    Key.Tab -> if (k.isShiftPressed) -1 else 1
                    Key.DirectionLeft, Key.DirectionRight -> 0
                    else -> return@onPreviewKeyEvent false
                }
                if (paso != 0) {
                    enFoco = (enFoco + paso).mod(focos.size)
                    runCatching { focos[enFoco].requestFocus() }
                }
                true
            },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 8.dp)) {
            Text(titulo, style = estilo(Escala.CUERPO, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            linea?.let { Text(it, style = estilo(Escala.PIE_1), color = Colores.TEXTO_3, maxLines = lineas, overflow = TextOverflow.Ellipsis) }
        }
        filas.forEachIndexed { i, f -> FilaMenu(f.icono, f.texto, Modifier.focusRequester(focos[i]), f.onClick) }
    }
}

@Composable
private fun FilaMenu(icono: String, texto: String, modifier: Modifier, onClick: () -> Unit) {
    val i = remember { MutableInteractionSource() }
    val luz = resaltado(i)
    val forma = RoundedCornerShape(10.dp)
    val tinta = if (luz) Color.Black else Color.White
    Row(
        modifier.fillMaxWidth().background(if (luz) Color.White else Color.Transparent, forma)
            .pulsable(i, onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icono(icono, 18.dp, tinta)
        Text(texto, style = estilo(Escala.CUERPO, FontWeight.SemiBold), color = tinta, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
