package app.balootv.cerebro.simkl

import app.balootv.cerebro.inicio.LoVisto
import java.time.Instant

/**
 * Lo visto de SIMKL resumido para guardarlo (común al móvil y a Windows): un título por fila, con la mayor
 * temporada vista y solo los episodios de la [LoVisto.VENTANA]. Cada app lo pasa a su tipo guardado.
 */
data class VistoResumido(
    val pelicula: Boolean,
    val tmdb: Int?,
    val imdb: String?,
    val nombre: String,
    val anio: Int?,
    val vistoEn: Instant,
    val ultimaTemporada: Int,
    val recientes: List<EpisodioVistoSimkl>,
)

object LoVistoSimkl {

    /** Lo que cambia en `sync/activities` al ver algo, como la tele (`CambiosSimkl`), y al quitar de la biblioteca. */
    val CAMPOS_VISTOS = listOf("watching", "completed", "hold", "dropped", "removed_from_list")

    /**
     * Lo visto de SIMKL ([ClienteSimkl.vistos]) como se guarda: un título por fila (el primero que llega si SIMKL lo
     * repite), con la mayor temporada vista y solo los episodios de la ventana de [ahora].
     */
    fun resumir(vistos: List<VistoSimkl>, ahora: Instant): List<VistoResumido> {
        val desde = ahora.minus(LoVisto.VENTANA)
        return vistos.map { v ->
            VistoResumido(
                pelicula = v.titulo.medio == MedioSimkl.PELICULA,
                tmdb = v.titulo.tmdb,
                imdb = v.titulo.imdb,
                nombre = v.titulo.titulo.orEmpty(),
                anio = v.titulo.anio,
                vistoEn = v.vistoEn,
                ultimaTemporada = v.episodios.maxOfOrNull { it.temporada } ?: 0,
                recientes = v.episodios.filter { !it.vistoEn.isBefore(desde) },
            )
        }.distinctBy { "${it.pelicula}|${it.tmdb ?: it.imdb}" }
    }
}
