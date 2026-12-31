package app.balootv.escritorio.ui.ajustes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import app.balootv.cerebro.ajustes.Desplegables
import app.balootv.escritorio.ui.componentes.Icono
import app.balootv.escritorio.ui.componentes.pulsable
import app.balootv.escritorio.ui.componentes.resaltado
import app.balootv.escritorio.ui.tema.Colores
import app.balootv.escritorio.ui.tema.Escala
import app.balootv.escritorio.ui.tema.cristal
import app.balootv.escritorio.ui.tema.estilo

/** Entre un grupo de ajustes y el siguiente: bastante más que entre una etiqueta y su recuadro (8 dp). */
val SEPARACION_GRUPOS = 26.dp

private val RECUADRO = RoundedCornerShape(14.dp)
private val FILA = RoundedCornerShape(10.dp)
private val HUECO_FILAS = 5.dp
private val LINEA = Color.White.copy(alpha = 0.10f)

/**
 * Opacidad de una fila oculta. En Android TV es el 40 %; aquí, como en Android, un poco más para que su nombre llegue a
 * 4,5:1 sobre el recuadro.
 */
internal const val ALFA_APAGADA = 0.48f

/** Opacidad de la etiqueta de un grupo: apagada frente a las filas, que son lo que se pulsa. */
private const val ALFA_ETIQUETA = 0.6f

/**
 * Un grupo de Ajustes, el mismo en todas las secciones y como el de la tele: el nombre fuera y encima, pequeño y
 * apagado, porque se lee y no se pulsa; dentro del recuadro de cristal, solo ajustes, con una línea fina entre ellos.
 * Sin [titulo], el recuadro solo. Cada hijo directo de [filas] es una fila.
 */
@Composable
fun GrupoAjustes(titulo: String? = null, filas: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        if (titulo != null) {
            Text(
                titulo, Modifier.padding(start = 22.dp, end = 22.dp, bottom = 8.dp),
                style = estilo(Escala.PIE_1, FontWeight.SemiBold), color = Color.White.copy(alpha = ALFA_ETIQUETA),
            )
        }
        FilasConLinea(Modifier.fillMaxWidth().cristal(RECUADRO).padding(8.dp), filas)
    }
}

/** Las filas una debajo de otra con una línea fina en medio de cada hueco; la línea queda debajo de la fila resaltada. */
@Composable
private fun FilasConLinea(modifier: Modifier, filas: @Composable () -> Unit) {
    val lineas = remember { mutableStateOf(emptyList<Float>()) }
    Layout(
        filas,
        modifier.drawBehind {
            val margen = 22.dp.toPx()
            lineas.value.forEach { y -> drawLine(LINEA, Offset(margen, y), Offset(size.width - margen, y), 1f) }
        },
    ) { medibles, limites ->
        val hueco = HUECO_FILAS.roundToPx()
        val puestas = medibles.map { it.measure(limites.copy(minHeight = 0)) }
        val alto = puestas.sumOf { it.height } + hueco * (puestas.size - 1).coerceAtLeast(0)
        layout(limites.maxWidth, alto) {
            var y = 0
            val nuevas = ArrayList<Float>(puestas.size)
            puestas.forEachIndexed { i, fila ->
                if (i > 0) nuevas += y - hueco / 2f
                fila.placeRelative(0, y)
                y += fila.height + hueco
            }
            if (nuevas != lineas.value) lineas.value = nuevas
        }
    }
}

/** Dentro de un grupo, lo que no es una fila que se pulsa (un estado, un campo, un texto), con el margen de las filas. */
@Composable
fun BloqueAjustes(contenido: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = contenido)
}

/** Una fila de un grupo que hace algo al pulsarla: nombre, detalle debajo y, a la derecha, [valor] y el icono. */
@Composable
fun FilaAjuste(
    titulo: String,
    detalle: String?,
    icono: String?,
    modifier: Modifier = Modifier,
    valor: String? = null,
    marcada: Boolean = false,
    /** Al pasar por la fila con el ratón o con el foco (en «Carteles», el cartel grande pasa al título en que se nota). */
    onSenalar: (() -> Unit)? = null,
    /** Al salir de ella. */
    alDejar: (() -> Unit)? = null,
    /** Una fila que se enciende y se apaga: apagada va atenuada entera, aunque se pulsa igual, y los lectores de pantalla dicen cómo está. */
    encendida: Boolean? = null,
    onClick: (() -> Unit)?,
) {
    val i = remember { MutableInteractionSource() }
    val luz = onClick != null && resaltado(i)
    if (luz && onSenalar != null) DisposableEffect(Unit) { onSenalar(); onDispose { alDejar?.invoke() } }
    val tinta = if (luz) Color.Black else Color.White
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp)
            .background(if (luz) Color.White else if (marcada) Colores.ELEGIDO else Color.Transparent, FILA)
            .then(if (onClick != null) Modifier.pulsable(i, onClick).semantics {
                if (encendida == null) role = Role.Button else { role = Role.Checkbox; toggleableState = ToggleableState(encendida) }
            } else Modifier)
            .padding(horizontal = 14.dp, vertical = 9.dp)
            // Señalada se ve entera: es lo que se va a pulsar.
            .alpha(if (encendida == false && !luz) ALFA_APAGADA else 1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(titulo, style = estilo(Escala.CUERPO, FontWeight.SemiBold), color = tinta)
            detalle?.let { Text(it, style = estilo(Escala.PIE_1), color = tinta.copy(alpha = 0.65f)) }
        }
        // Con la fila ya atenuada, «Oculta» no se atenúa otra vez.
        valor?.let { Text(it, style = estilo(Escala.CUERPO), color = if (encendida == false) tinta else tinta.copy(alpha = 0.72f), maxLines = 1) }
        icono?.let { Icono(it, 20.dp, tinta.copy(alpha = 0.7f)) }
    }
}

/**
 * Un ajuste con varias opciones en una sola fila, con lo elegido a la derecha. Al pulsarla se abre un panel pegado a la
 * fila, que flota encima y no mueve la lista: debajo si cabe y, si no, encima. La elegida va marcada; pulsar una la
 * elige y cierra; Escape o pulsar fuera cierra sin cambiar. Con una sola opción no hay nada que elegir. Uno abierto a
 * la vez ([EstadoAjustes.desplegable]).
 */
@Composable
fun FilaDesplegable(
    e: EstadoAjustes,
    titulo: String,
    opciones: List<String>,
    elegida: Int,
    ayuda: String? = null,
    /** Lo que se lee a la derecha, si no es el nombre de la opción elegida («Noir, modificado»). */
    valor: String? = null,
    onSenalar: (() -> Unit)? = null,
    /** La opción por la que se pasa con el panel abierto, antes de elegirla; null al cerrarlo o al salir de ella. */
    onPrevia: ((Int?) -> Unit)? = null,
    onElegir: (Int) -> Unit,
) {
    val abierto = e.desplegable == titulo && opciones.size > 1
    if (abierto && onPrevia != null) DisposableEffect(Unit) { onDispose { onPrevia(null) } }
    Column {
        FilaAjuste(
            titulo, ayuda, if (opciones.size > 1) "expand_more" else null, valor = valor ?: opciones.getOrNull(elegida).orEmpty(), marcada = abierto, onSenalar = onSenalar,
            onClick = if (opciones.size > 1) ({ e.desplegable = if (abierto) null else titulo }) else null,
        )
        if (abierto) {
            val d = LocalDensity.current
            val lugar = remember(d) { LugarPanel(with(d) { 4.dp.roundToPx() }, with(d) { 16.dp.roundToPx() }) }
            Popup(
                lugar, onDismissRequest = { e.desplegable = null }, properties = PopupProperties(focusable = true),
                onKeyEvent = { if (it.type == KeyEventType.KeyDown && it.key == Key.Escape) { e.desplegable = null; true } else false },
            ) {
                PanelDeOpciones(opciones, elegida, onPrevia) { e.desplegable = null; onElegir(it) }
            }
        }
    }
}

/** El panel de un desplegable abierto: sus opciones, con la elegida marcada. */
@Composable
fun PanelDeOpciones(opciones: List<String>, elegida: Int, onPrevia: ((Int?) -> Unit)? = null, onElegir: (Int) -> Unit) {
    Column(
        Modifier.shadow(16.dp, RECUADRO).background(FONDO_PANEL, RECUADRO).border(BorderStroke(0.75.dp, BORDE_PANEL), RECUADRO)
            .padding(8.dp).widthIn(min = 200.dp, max = 380.dp).width(IntrinsicSize.Max),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        opciones.forEachIndexed { n, o -> Opcion(o, n == elegida, onPrevia?.let { p -> { si -> p(n.takeIf { si }) } }) { onElegir(n) } }
    }
}

@Composable
internal fun Opcion(texto: String, elegida: Boolean, onSenalar: ((Boolean) -> Unit)?, onClick: () -> Unit) {
    val i = remember { MutableInteractionSource() }
    val luz = resaltado(i)
    if (luz && onSenalar != null) DisposableEffect(Unit) { onSenalar(true); onDispose { onSenalar(false) } }
    val tinta = if (luz) Color.Black else Color.White
    Row(
        Modifier.fillMaxWidth().heightIn(min = 40.dp).background(if (luz) Color.White else if (elegida) Colores.ELEGIDO else Color.Transparent, FILA)
            .pulsable(i, onClick).semantics { role = Role.RadioButton; selected = elegida }.padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text(texto, Modifier.weight(1f), style = estilo(Escala.CUERPO, if (elegida) FontWeight.Bold else FontWeight.Medium), color = tinta, maxLines = 1)
        if (elegida) Icono("check", 18.dp, tinta)
    }
}

/** El panel, con su borde derecho en el de la fila: debajo si cabe en la ventana y, si no, encima. */
private class LugarPanel(private val separacion: Int, private val margen: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        // El ancla es la columna de la fila: el panel se abre mientras ella sigue en su sitio.
        val y = Desplegables.lugar(anchorBounds.top, anchorBounds.bottom, popupContentSize.height, windowSize.height, separacion, margen)
        return IntOffset((anchorBounds.right - popupContentSize.width).coerceAtLeast(0), y)
    }
}

/** Más oscuro que el recuadro de un grupo y opaco: se lee como una capa por encima. */
private val FONDO_PANEL = Color(0xFF131316)
private val BORDE_PANEL = Color.White.copy(alpha = 0.24f)
