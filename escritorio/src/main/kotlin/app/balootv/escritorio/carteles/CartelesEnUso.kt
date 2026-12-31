package app.balootv.escritorio.carteles

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.balootv.cerebro.carteles.Avance
import app.balootv.cerebro.carteles.DatosCarteles
import app.balootv.cerebro.carteles.OpcionesCarteles
import app.balootv.cerebro.carteles.ProgresoEnCarteles
import app.balootv.cerebro.carteles.PuntoAMedias
import app.balootv.cerebro.carteles.TituloCartel
import app.balootv.escritorio.inicio.EnSeguir
import app.balootv.escritorio.modelo.Tarjeta
import app.balootv.escritorio.ui.tema.Medidas

/**
 * Lo que necesitan los carteles de todo el programa (lo pone `Programa`): lo elegido en Ajustes › Catálogo › «Carteles»,
 * de dónde sale lo que llevan escrito y por dónde va cada título a medias.
 */
@Immutable
data class CartelesEnUso(
    val opciones: OpcionesCarteles = OpcionesCarteles.DE_FABRICA,
    val datos: DatosCarteles = SIN_DATOS,
    val avances: Map<String, Avance> = emptyMap(),
) {
    private companion object {
        val SIN_DATOS = DatosCarteles()
    }
}

val LocalCarteles = staticCompositionLocalOf { CartelesEnUso() }

/** El ancho de un cartel con «Tamaño de los carteles» aplicado: filas, rejillas y los huecos de lo que está llegando. */
@Composable
@ReadOnlyComposable
fun anchoCartel(): Dp = LocalCarteles.current.opciones.tamano.ancho(Medidas.ANCHO_CARTEL.value).dp

/** El ancho de la tarjeta de «Seguir viendo», que crece como los carteles. */
@Composable
@ReadOnlyComposable
fun anchoSeguir(): Dp = LocalCarteles.current.opciones.tamano.anchoSeguir(Medidas.ANCHO_SEGUIR.value).dp

/** Una tarjeta del programa, para su cartel. El año, el género y las fechas no van en ella: llegan con la ficha del cartel. */
fun Tarjeta.paraCartel(): TituloCartel = TituloCartel(id, imdb, if (serie) "series" else "movie")

/** Por dónde va cada título de «Seguir viendo», para la barra de progreso de los carteles; un mapa por cambio. */
fun avancesDe(seguir: List<EnSeguir>): Map<String, Avance> = ProgresoEnCarteles.de(
    seguir.filter { it.id.isNotEmpty() }.flatMap { e ->
        // Lo que aún no se ha empezado (el siguiente episodio) no lleva barra.
        val punto = PuntoAMedias(
            e.id, pelicula = !e.serie, fraccion = (e.progreso / 100).toFloat(), aMedias = e.progreso > 0, cuando = e.cuando.toEpochMilli(),
            temporada = e.temporada, episodio = e.episodio,
        )
        // Un cartel puede llegar con el id de TMDB o con el de IMDb: el mismo punto vale para los dos.
        listOfNotNull(punto, e.imdb?.takeIf { it.isNotEmpty() && it != e.id }?.let { punto.copy(id = it) })
    },
)
