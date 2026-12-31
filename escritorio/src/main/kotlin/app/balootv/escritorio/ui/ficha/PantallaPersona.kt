package app.balootv.escritorio.ui.ficha

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.balootv.cerebro.idioma.RegionEnUso
import app.balootv.cerebro.textos.Frases
import app.balootv.escritorio.modelo.Tarjeta
import app.balootv.escritorio.ui.Destino
import app.balootv.escritorio.ui.Estados
import app.balootv.escritorio.ui.componentes.Aviso
import app.balootv.escritorio.ui.componentes.BotonCristal
import app.balootv.escritorio.ui.componentes.Cartel
import app.balootv.escritorio.ui.componentes.FilaCargando
import app.balootv.escritorio.ui.componentes.FondoEscena
import app.balootv.escritorio.ui.tema.Escala
import app.balootv.escritorio.ui.tema.Medidas
import app.balootv.escritorio.ui.tema.estilo

/**
 * Las películas y series de una persona de «Dirección y reparto»: su nombre arriba y sus carteles en la
 * rejilla de Mi lista, con las marcas de «visto» y «en tu lista». Sin biografía, retrato ni pestañas. Se pide al abrir;
 * «Volver» (o Esc) vuelve a la ficha donde estaba.
 */
@Composable
fun PantallaPersona(e: Estados, d: Destino.Persona) {
    val nav = e.navegacion
    // Al volver de una de sus fichas, lo ya cargado y la rejilla donde estaba.
    val region by RegionEnUso.flujo.collectAsState()
    var obras by remember(d, region) { mutableStateOf(nav.obras(d)) }
    var fallo by remember(d) { mutableStateOf(false) }
    var intento by remember(d) { mutableIntStateOf(0) }
    var fondo by remember(d, region) { mutableStateOf<String?>(null) }
    val rejilla = remember(d) {
        val (indice, desplazamiento) = nav.posiciones.remove(d) ?: (0 to 0)
        LazyGridState((indice as? Int) ?: 0, desplazamiento)
    }
    LaunchedEffect(d, intento, region) {
        if (obras != null) return@LaunchedEffect
        fallo = false
        val r = e.app.fichas.filmografia(d.persona.id, d.persona.papel)
        if (r == null) fallo = true else { obras = r; nav.obrasPersona[d] = r }
    }
    DisposableEffect(d, rejilla) {
        onDispose {
            if (nav.pila.any { it === d }) nav.posiciones[d] = rejilla.firstVisibleItemIndex to rejilla.firstVisibleItemScrollOffset
        }
    }
    Box(Modifier.fillMaxSize()) {
        FondoEscena(fondo ?: obras?.firstOrNull()?.fondo)
        Column(Modifier.fillMaxSize()) {
            BotonCristal(Frases.navegacion.volver, { e.navegacion.atras() }, Modifier.padding(start = Medidas.MARGEN, top = 22.dp), icono = "arrow_back")
            Text(d.persona.nombre, Modifier.padding(start = Medidas.MARGEN, top = 20.dp, bottom = 8.dp), style = estilo(Escala.TITULO_2, FontWeight.Bold))
            val lista = obras
            when {
                fallo -> Aviso(Frases.ventana.sinObras, Frases.ventana.tmdbNoResponde, onReintentar = { intento++ })
                lista == null -> FilaCargando(null)
                lista.isEmpty() -> Aviso(Frases.ventana.nadaQueMostrar, Frases.ventana.nadaQueMostrarTexto, icono = "movie")
                else -> LazyVerticalGrid(
                    GridCells.Adaptive(app.balootv.escritorio.carteles.anchoCartel() + Medidas.HUECO_CARTELES),
                    Modifier.weight(1f),
                    state = rejilla,
                    contentPadding = PaddingValues(start = Medidas.MARGEN, end = Medidas.MARGEN, top = 10.dp, bottom = 48.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    items(lista, key = { "${it.serie}:${it.id}" }) { t ->
                        Box(contentAlignment = Alignment.TopCenter) {
                            Cartel(t, { fondo = it.fondo }, { e.navegacion.ir(Destino.Ficha(it)) }, conNombre = true)
                        }
                    }
                }
            }
        }
    }
}
