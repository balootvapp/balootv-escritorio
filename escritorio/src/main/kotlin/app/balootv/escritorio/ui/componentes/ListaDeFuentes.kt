package app.balootv.escritorio.ui.componentes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.widthIn
import app.balootv.cerebro.fuentes.AvisoFuente
import app.balootv.cerebro.fuentes.FilaFuente
import app.balootv.cerebro.fuentes.ListaFuentes
import app.balootv.cerebro.fuentes.ListasFuentes
import app.balootv.escritorio.ui.tema.Colores
import app.balootv.escritorio.ui.tema.Escala
import app.balootv.escritorio.ui.tema.estilo

/**
 * «Cambiar enlace» por grupos (regla común con la tele y el móvil, `ListasFuentes`), con el diseño de Windows: arriba
 * la recomendada en su recuadro de cristal claro, y un bloque por resolución con su cabecera y «Sin preparar» (o, sin
 * castellano seguro, el aviso y los bloques «En duda» y «Versión original»). Cada fila, dos líneas (la segunda con el
 * tipo de copia, la fuente y el servicio según Ajustes › Fuentes; si se pide, una tercera con el nombre del archivo) y
 * el tamaño a la derecha; con el ratón o el foco, blanca. Con castellano seguro y algo en duda, al final una línea
 * discreta «Ver N en duda» que despliega ese bloque debajo; cada vez que se abre el panel vuelve plegada. Lo usan el
 * panel del reproductor y el de la ficha.
 */
@Composable
fun ListaDeFuentes(lista: ListaFuentes, onElegir: (FilaFuente) -> Unit, modifier: Modifier = Modifier) {
    var desplegado by remember { mutableStateOf(PruebaListaDeFuentes.desplegadaAlAbrir) }
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        lista.aviso?.let { aviso ->
            item(key = "aviso-sin-castellano") {
                Text(
                    aviso, style = estilo(Escala.CUERPO), color = Colores.TEXTO_2,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 6.dp),
                )
            }
        }
        lista.recomendada?.let { r ->
            item(key = "cabecera-recomendada") { Cabecera(ListasFuentes.RECOMENDADA, primera = true) }
            item(key = "recomendada") { FilaFuenteWindows(r, destacada = true) { onElegir(r) } }
        }
        lista.bloques.forEachIndexed { i, b ->
            item(key = "cabecera-${b.titulo}") { Cabecera(b.titulo, primera = i == 0 && lista.recomendada == null && !lista.sinCastellano) }
            items(b.filas, key = { it.clave }) { f -> FilaFuenteWindows(f, destacada = false) { onElegir(f) } }
        }
        lista.enDuda?.let { b ->
            item(key = "ver-en-duda") { FilaPlegada(lista.textoEnDuda(desplegado)!!) { desplegado = !desplegado } }
            if (desplegado) {
                item(key = "cabecera-plegada-${b.titulo}") { Cabecera(b.titulo, primera = false) }
                items(b.filas, key = { "en-duda-" + it.clave }) { f -> FilaFuenteWindows(f, destacada = false) { onElegir(f) } }
            }
        }
    }
}

/** Solo para `pruebaPantallas`: abre la lista con lo que está en duda ya desplegado, para la captura. */
object PruebaListaDeFuentes {
    @Volatile var desplegadaAlAbrir = false
}

/** «Ver N en duda» / «Ocultar en duda», y «Ver otros idiomas» en los subtítulos: una sola línea, más discreta que una fila de fuente; blanca con ratón o foco. */
@Composable
internal fun FilaPlegada(texto: String, onClick: () -> Unit) {
    val i = remember { MutableInteractionSource() }
    val luz = resaltado(i)
    Text(
        texto, style = estilo(Escala.PIE_1, FontWeight.SemiBold), color = if (luz) Color.Black else Colores.TEXTO_2, maxLines = 1,
        modifier = Modifier.padding(top = 10.dp).fillMaxWidth()
            .background(if (luz) Color.White else Color.Transparent, RoundedCornerShape(10.dp))
            .pulsable(i, onClick).padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

@Composable
private fun Cabecera(texto: String, primera: Boolean) {
    Text(
        texto, style = estilo(Escala.PIE_1, FontWeight.Bold), color = Colores.TEXTO_3,
        modifier = Modifier.padding(start = 12.dp, top = if (primera) 0.dp else 14.dp, bottom = 4.dp),
    )
}

/**
 * Las filas de ejemplo de Ajustes › Fuentes › «Cómo mostrar los enlaces»: las mismas filas de la lista, sin pulsar, en
 * un recuadro.
 */
@Composable
fun EjemploDeFuentes(filas: List<FilaFuente>, modifier: Modifier = Modifier) {
    val forma = RoundedCornerShape(10.dp)
    Column(modifier.widthIn(max = 560.dp).fillMaxWidth().background(Color.White.copy(alpha = 0.05f), forma).border(1.dp, Colores.BORDE, forma).padding(4.dp)) {
        filas.forEach { FilaFuenteWindows(it, destacada = false, onClick = null) }
    }
}

@Composable
private fun FilaFuenteWindows(f: FilaFuente, destacada: Boolean, onClick: (() -> Unit)?) {
    val i = remember { MutableInteractionSource() }
    val luz = resaltado(i)
    val forma = RoundedCornerShape(10.dp)
    val tinta = if (luz) Color.Black else Color.White
    val fondo = when {
        luz -> Color.White
        destacada -> Colores.ELEGIDO
        else -> Color.Transparent
    }
    Row(
        Modifier.fillMaxWidth()
            .background(fondo, forma)
            .then(if (destacada && !luz) Modifier.border(1.dp, Colores.BORDE, forma) else Modifier)
            .then(if (onClick != null) Modifier.pulsable(i, onClick) else Modifier).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                f.linea1, style = estilo(Escala.CUERPO, if (destacada) FontWeight.Bold else FontWeight.SemiBold), color = tinta,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (f.linea2 != null || f.avisos.isNotEmpty()) {
                Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    f.linea2?.let { Text(it, Modifier.weight(1f, fill = false), style = estilo(Escala.PIE_2), color = tinta.copy(alpha = 0.65f), maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    f.avisos.forEach { Marca(it, luz) }
                }
            }
            f.linea3?.let {
                Text(it, Modifier.padding(top = 2.dp), style = estilo(Escala.PIE_2), color = tinta.copy(alpha = 0.5f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        f.tamano?.let {
            Spacer(Modifier.width(10.dp))
            Text(it, style = estilo(Escala.PIE_1), color = tinta.copy(alpha = 0.72f), maxLines = 1)
        }
    }
}

/** El aviso, pequeño: «Suena ahora» relleno de blanco; los demás, con borde. */
@Composable
private fun Marca(a: AvisoFuente, luz: Boolean) {
    val forma = RoundedCornerShape(6.dp)
    val suena = a == AvisoFuente.SUENA_AHORA
    val (fondo, tinta) = when {
        luz -> Color.Black.copy(alpha = 0.08f) to Color.Black
        suena -> Color.White to Color.Black
        else -> Color.White.copy(alpha = 0.08f) to Color.White
    }
    Text(
        a.texto,
        style = estilo(Escala.PIE_2, FontWeight.SemiBold), color = tinta, maxLines = 1,
        modifier = Modifier.background(fondo, forma)
            .then(if (!suena && !luz) Modifier.border(1.dp, Colores.BORDE, forma) else Modifier)
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}
