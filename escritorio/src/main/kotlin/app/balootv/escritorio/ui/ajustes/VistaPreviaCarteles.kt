package app.balootv.escritorio.ui.ajustes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.balootv.cerebro.carteles.FilaDeMuestra
import app.balootv.cerebro.carteles.InicioDeMuestra
import app.balootv.cerebro.carteles.OpcionesCarteles
import app.balootv.cerebro.carteles.SeguirDeMuestra
import app.balootv.cerebro.carteles.TextosVistaPrevia
import app.balootv.cerebro.textos.Frases
import app.balootv.escritorio.carteles.MuestraCarteles
import app.balootv.escritorio.carteles.anchoCartel
import app.balootv.escritorio.carteles.anchoSeguir
import app.balootv.escritorio.ui.componentes.BotonCristal
import app.balootv.escritorio.ui.componentes.BotonIcono
import app.balootv.escritorio.ui.componentes.CartelDeEjemplo
import app.balootv.escritorio.ui.componentes.FilaDesplazable
import app.balootv.escritorio.ui.componentes.Icono
import app.balootv.escritorio.ui.componentes.Progreso
import app.balootv.escritorio.ui.tema.Colores
import app.balootv.escritorio.ui.tema.Escala
import app.balootv.escritorio.ui.tema.Medidas
import app.balootv.escritorio.ui.tema.estilo
import app.balootv.escritorio.ui.tema.estiloFijo
import coil3.compose.AsyncImage

/**
 * La vista previa de Ajustes › Catálogo › «Carteles», a la izquierda de sus opciones: un solo cartel real, todo lo
 * grande que cabe en la ventana, que cambia al pasar por cada fila y por cada opción antes de elegirla, y debajo «Ver en
 * pantalla», que abre el Inicio de ejemplo a ventana completa. El cartel mide siempre lo mismo: «Tamaño de los
 * carteles» se ve en el Inicio de ejemplo.
 */
@Composable
internal fun VistaPreviaCarteles(e: EstadoAjustes, modifier: Modifier = Modifier) {
    val a by e.guardados.collectAsState()
    val muestra by e.muestraCarteles.collectAsState()
    val o = e.cartelesAPrueba ?: a.carteles().actual
    // Buscados y sin ninguno: no hay conexión ni nada guardado. Mientras se buscan no se dice nada.
    val sinMuestra = muestra?.let { it.ejemplos == null } == true
    BoxWithConstraints(modifier) {
        // Lo que cabe de alto con el botón debajo, sin comerse el sitio de las opciones.
        val alto = (maxHeight - ALTO_BOTON - HUECO - if (sinMuestra) ALTO_AVISO else 0.dp).coerceIn(ALTO_MINIMO, ALTO_MAXIMO)
        val ancho = alto * 2 / 3
        Column(Modifier.width(ancho), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(HUECO)) {
            CartelDeEjemplo(muestra?.ejemplos?.de(e.casoCartel), e.casoCartel, o, ancho, grande = true)
            if (sinMuestra) {
                Text(TextosVistaPrevia.SIN_CONEXION, Modifier.height(ALTO_AVISO - HUECO), style = estilo(Escala.PIE_1), color = Colores.TEXTO_2, textAlign = TextAlign.Center)
            } else {
                BotonCristal(TextosVistaPrevia.BOTON, { e.verEnPantalla = true }, icono = "fit_screen", principal = true)
            }
        }
    }
}

private val ALTO_MINIMO = 240.dp
private val ALTO_MAXIMO = 660.dp
private val ALTO_BOTON = 44.dp
private val ALTO_AVISO = 58.dp
private val HUECO = 14.dp

/**
 * El Inicio de ejemplo a ventana completa, encima de Ajustes: «Seguir viendo» y tres filas, siempre con los mismos
 * títulos reales y en el mismo estado, con los carteles como dice [o] (estilo, tamaño, notas, etiquetas y marcas). Nada
 * se pulsa salvo la flecha de volver; Esc lo cierra y Ajustes sigue donde estaba.
 */
@Composable
fun InicioDeEjemplo(muestra: MuestraCarteles?, o: OpcionesCarteles, onCerrar: () -> Unit) {
    val inicio = remember(muestra?.titulos) { InicioDeMuestra.de(muestra?.titulos.orEmpty()) }
    // Tapa Ajustes entero y se queda con los clics: lo de debajo no se pulsa.
    Column(Modifier.fillMaxSize().background(Colores.ESCENA).clickable(remember { MutableInteractionSource() }, indication = null) {}) {
        Row(
            Modifier.fillMaxWidth().padding(start = Medidas.MARGEN - 8.dp, end = Medidas.MARGEN, top = 18.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BotonIcono("arrow_back", onCerrar, tamano = 40.dp, descripcion = Frases.ajustes.volverAAjustes)
            Text(TextosVistaPrevia.TITULO, style = estilo(Escala.TITULO_3, FontWeight.Bold))
            Text("${o.resumenEstilo} · ${o.tamano.nombre}", Modifier.padding(start = 8.dp), style = estilo(Escala.CUERPO), color = Colores.TEXTO_3)
        }
        if (muestra?.completa == true && inicio.vacio) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(TextosVistaPrevia.SIN_CONEXION_INICIO, style = estilo(Escala.TITULAR), color = Colores.TEXTO_2, textAlign = TextAlign.Center)
            }
            return@Column
        }
        val ancho = anchoCartel()
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 8.dp, bottom = 48.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
            if (inicio.seguir.isNotEmpty()) item(key = "seguir") { SeguirDeEjemplo(inicio.seguir) }
            items(inicio.filas, key = { it.clave }) { fila -> FilaDeEjemplo(fila, o, ancho) }
            // El sitio de las filas que aún no han llegado.
            if (muestra?.completa != true) items(InicioDeMuestra.FILAS - inicio.filas.size, key = { "hueco-$it" }) { FilaPorLlegar(ancho) }
        }
    }
}

private val RADIO = RoundedCornerShape(8.dp)

/** «Seguir viendo», con las tarjetas del Inicio de verdad y su mismo ancho, que crece con el tamaño de los carteles. */
@Composable
private fun SeguirDeEjemplo(tarjetas: List<SeguirDeMuestra>) {
    val ancho = anchoSeguir()
    FilaDesplazable(TextosVistaPrevia.SEGUIR, cuantos = tarjetas.size) { relleno, estado ->
        LazyRow(state = estado, contentPadding = relleno, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            items(tarjetas, key = { it.titulo.item.id }) { t ->
                Column(Modifier.width(ancho), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.fillMaxWidth().height(ancho * 9f / 16f).clip(RADIO).background(Colores.TARJETA)) {
                        AsyncImage(t.titulo.fondo ?: t.titulo.cartel, contentDescription = t.titulo.nombre, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        if (!t.siguiente) {
                            Progreso(t.progreso, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(10.dp))
                        } else {
                            Box(Modifier.align(Alignment.BottomStart).padding(8.dp).background(Colores.CRISTAL_OPACO, RoundedCornerShape(50)).padding(4.dp)) {
                                Icono("skip_next", 16.dp)
                            }
                        }
                    }
                    Text(t.titulo.nombre, Modifier.padding(top = 4.dp), style = estiloFijo(Escala.PIE_1, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(t.detalle, style = estiloFijo(Escala.PIE_2), color = Colores.TEXTO_3, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun FilaDeEjemplo(fila: FilaDeMuestra, o: OpcionesCarteles, ancho: Dp) {
    FilaDesplazable(fila.titulo, cuantos = fila.carteles.size) { relleno, estado ->
        LazyRow(state = estado, contentPadding = relleno, horizontalArrangement = Arrangement.spacedBy(Medidas.HUECO_CARTELES)) {
            items(fila.carteles, key = { it.titulo.item.id }) { c -> CartelDeEjemplo(c.titulo, c.caso, o, ancho) }
        }
    }
}

@Composable
private fun FilaPorLlegar(ancho: Dp) {
    Row(Modifier.padding(start = Medidas.MARGEN, top = 36.dp), horizontalArrangement = Arrangement.spacedBy(Medidas.HUECO_CARTELES)) {
        repeat(8) { Box(Modifier.width(ancho).height(ancho * 1.5f).background(Colores.TARJETA, RADIO)) }
    }
}
