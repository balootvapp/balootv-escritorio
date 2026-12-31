package app.balootv.escritorio.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.balootv.cerebro.novedades.Novedad
import app.balootv.cerebro.textos.Frases
import app.balootv.escritorio.Construccion
import app.balootv.escritorio.ui.componentes.BotonCristal
import app.balootv.escritorio.ui.tema.Colores
import app.balootv.escritorio.ui.tema.Escala
import app.balootv.escritorio.ui.tema.estilo

// Adaptado de la tele (novedades/PantallaNovedades.kt).

private val ANCHO = 608.dp
/** El texto, algo más ancho que la imagen, para que la línea quepa en una. */
private val ANCHO_TEXTO = 760.dp
private val ALTO = 342.dp
private val FORMA = RoundedCornerShape(18.dp)
private val VELO = Color.Black.copy(alpha = 0.86f)

/**
 * Las novedades de la versión, una vez, al abrir el programa ya actualizado: centradas sobre lo que haya, una por paso,
 * con su imagen si la lleva, un título y una línea. El botón o la flecha derecha pasan, la izquierda vuelve, la última
 * es «Entendido» y Esc cierra. Si ninguna lleva imagen, no se guarda su hueco. La imagen es de adorno para el lector de
 * pantalla: lo que enseña lo dicen el título y la línea.
 */
@Composable
fun PantallaNovedades(novedades: List<Novedad>, paso: Int, onPaso: (Int) -> Unit, onCerrar: () -> Unit, version: String = Construccion.VERSION) {
    val actual = paso.coerceIn(novedades.indices)
    // Una sola en memoria: la del paso que se ve.
    val imagen = remember(novedades, actual) { imagenDe(novedades[actual].imagenes) }
    val hayImagenes = remember(novedades) { novedades.any { it.imagenes.any(::hayImagen) } }
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    Box(
        Modifier.fillMaxSize().background(VELO)
            // Lo de debajo no recibe el ratón mientras tanto.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
            .onPreviewKeyEvent { e ->
                val a = when (e.key) {
                    Key.DirectionRight -> actual + 1
                    Key.DirectionLeft -> actual - 1
                    Key.DirectionUp, Key.DirectionDown, Key.Tab -> return@onPreviewKeyEvent true
                    else -> return@onPreviewKeyEvent false
                }
                if (e.type == KeyEventType.KeyDown && a in novedades.indices) onPaso(a)
                true
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(Frases.novedades.cabecera(version), style = estilo(Escala.PIE_1, FontWeight.SemiBold), color = Colores.TEXTO_2)
            Spacer(Modifier.height(14.dp))
            if (hayImagenes) {
                val marco = Modifier.size(ANCHO, ALTO)
                if (imagen != null) {
                    Image(imagen, contentDescription = null, contentScale = ContentScale.Crop, modifier = marco.clip(FORMA).border(0.5.dp, Colores.TEXTO_3, FORMA))
                } else {
                    Box(marco)
                }
                Spacer(Modifier.height(18.dp))
            }
            val n = novedades[actual]
            Column(Modifier.width(ANCHO_TEXTO), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(n.titulo, style = estilo(Escala.TITULAR, FontWeight.Bold), maxLines = 1)
                Text(n.linea, style = estilo(Escala.CUERPO), color = Colores.TEXTO_2, textAlign = TextAlign.Center, maxLines = 2)
            }
            Spacer(Modifier.height(18.dp))
            if (novedades.size > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    novedades.indices.forEach { Box(Modifier.size(6.dp).background(Color.White.copy(alpha = if (it == actual) 0.9f else 0.28f), CircleShape)) }
                }
                Spacer(Modifier.height(18.dp))
            }
            val ultima = actual == novedades.lastIndex
            BotonCristal(if (ultima) Frases.novedades.entendido else Frases.bienvenida.siguiente, { if (ultima) onCerrar() else onPaso(actual + 1) }, Modifier.focusRequester(foco), principal = true)
        }
    }
}

/** Dónde está la imagen de una novedad entre los recursos del programa. */
internal fun recursoDeNovedad(nombre: String): String = "novedades/$nombre.webp"

private fun hayImagen(nombre: String): Boolean =
    Thread.currentThread().contextClassLoader.getResource(recursoDeNovedad(nombre)) != null

/** La imagen de una novedad, de los recursos del programa; null si no la lleva o no está. */
private fun imagenDe(nombres: List<String>): ImageBitmap? = nombres.firstOrNull(::hayImagen)?.let {
    runCatching {
        Thread.currentThread().contextClassLoader.getResourceAsStream(recursoDeNovedad(it))?.use { f ->
            org.jetbrains.skia.Image.makeFromEncoded(f.readBytes()).toComposeImageBitmap()
        }
    }.getOrNull()
}
