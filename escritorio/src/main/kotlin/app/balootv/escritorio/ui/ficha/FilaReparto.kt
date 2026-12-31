package app.balootv.escritorio.ui.ficha

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.balootv.cerebro.catalogo.Persona
import app.balootv.cerebro.textos.Frases
import app.balootv.escritorio.inicio.IMAGENES
import app.balootv.escritorio.ui.componentes.FilaDesplazable
import app.balootv.escritorio.ui.componentes.pulsable
import app.balootv.escritorio.ui.componentes.resaltado
import app.balootv.escritorio.ui.tema.Colores
import app.balootv.escritorio.ui.tema.Escala
import app.balootv.escritorio.ui.tema.Medidas
import app.balootv.escritorio.ui.tema.estilo
import coil3.compose.AsyncImage

/**
 * «Dirección y reparto»: la última fila de la ficha, tras «Más como esta». Un
 * círculo con la foto (o las iniciales de un director sin foto) y el nombre debajo; la segunda línea dice «Dirección»,
 * «Creación» o el personaje. Como las demás filas: flechas y arrastre con el ratón, Tab y flechas del teclado, Intro pulsa.
 * Las fotos se piden pequeñas (w185) y solo cuando la fila entra en pantalla (va en la lista perezosa de la ficha).
 */
@Composable
fun FilaReparto(personas: List<Persona>, onPersona: (Persona) -> Unit) {
    val primero = remember { FocusRequester() }
    var primeroConFoco by remember { mutableStateOf(false) }
    FilaDesplazable(Frases.ficha.direccionYReparto, cuantos = personas.size, primero = primero, enPrimero = { primeroConFoco }) { relleno, estado ->
        LazyRow(state = estado, contentPadding = relleno, horizontalArrangement = Arrangement.spacedBy(Medidas.HUECO_CARTELES)) {
            itemsIndexed(personas, key = { _, p -> "${p.papel}:${p.id}" }) { i, p ->
                CirculoPersona(
                    p,
                    if (i == 0) Modifier.focusRequester(primero).onFocusChanged { primeroConFoco = it.hasFocus } else Modifier,
                ) { onPersona(p) }
            }
        }
    }
}

@Composable
private fun CirculoPersona(p: Persona, modifier: Modifier, onClick: () -> Unit) {
    val i = remember { MutableInteractionSource() }
    val luz = resaltado(i)
    val escala by animateFloatAsState(if (luz) 1.06f else 1f, tween(150))
    Column(modifier.width(ANCHO), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier.size(CIRCULO)
                .graphicsLayer { scaleX = escala; scaleY = escala }
                .clip(CircleShape)
                .background(Colores.TARJETA)
                .border(if (luz) 2.dp else 0.dp, if (luz) Color.White else Color.Transparent, CircleShape)
                .pulsable(i, onClick),
            contentAlignment = Alignment.Center,
        ) {
            if (p.foto != null) {
                AsyncImage("$IMAGENES/w185${p.foto}", contentDescription = p.nombre, contentScale = ContentScale.Crop, modifier = Modifier.size(CIRCULO))
            } else {
                Text(p.iniciales, style = estilo(Escala.TITULO_3, FontWeight.Bold), color = Colores.TEXTO_2)
            }
        }
        Text(p.nombre, style = estilo(Escala.PIE_1, FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        p.segundaLinea?.let {
            Text(it, style = estilo(Escala.PIE_2), color = Colores.TEXTO_3, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
    }
}

/** Un poco menor que un cartel (132): la fila no compite con «Más como esta». */
private val CIRCULO = 104.dp
private val ANCHO = 120.dp
