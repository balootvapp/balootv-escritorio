package app.balootv.cerebro.simkl

import app.balootv.cerebro.inicio.LoVisto
import java.time.Instant

/**
 * Lo visto de SIMKL resumido para guardarlo (común al móvil y a Windows): un título por fila, con la mayor
 * temporada vista, los episodios de la [LoVisto.VENTANA] (y, si se está viendo, el más avanzado aunque sea de antes),
 * su [estado] en SIMKL y, si está aparcado, hasta cuándo sabe SIMKL de él ([estadoDesde]). [episodios], todos los
 * vistos por temporada (los especiales, en la 0) y sin fechas, para la marca de visto de la ficha. [entera], si no queda nada
 * emitido por ver ([VistoSimkl.entera]). Cada app lo pasa a su tipo guardado.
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
    val estado: String? = null,
    val estadoDesde: Instant? = null,
    val episodios: Map<Int, List<Int>> = emptyMap(),
    val entera: Boolean = false,
)

object LoVistoSimkl {

    /** Lo que cambia en `sync/activities` al ver algo, como la tele (`CambiosSimkl`), y al quitar de la biblioteca. */
    val CAMPOS_VISTOS = listOf("watching", "completed", "hold", "dropped", "removed_from_list")

    /**
     * La versión de lo guardado. Lo guardado con otra no trae lo que hace falta (el estado de cada título): vale
     * mientras tanto, pero se vuelve a bajar entero una vez. La 3 añade todos los episodios vistos de cada serie; la
     * 4, si está vista entera; la 5, las películas de anime como películas; la 6, los especiales.
     */
    const val VERSION = 6

    /**
     * Lo visto de SIMKL ([ClienteSimkl.vistos]) como se guarda: un título por fila, con la mayor temporada vista y los
     * episodios de la ventana de [ahora]. Si SIMKL da el mismo título varias veces (cada temporada de un anime es un
     * título suyo con el mismo id de TMDB), se juntan: los datos del primero, los episodios de todos y la última vez
     * de todas; se está viendo si alguno se está viendo y, si no, vale el estado del visto más recientemente. Lo que
     * se está viendo conserva su episodio más avanzado aunque ya no esté en la ventana.
     */
    fun resumir(vistos: List<VistoSimkl>, ahora: Instant): List<VistoResumido> {
        val desde = ahora.minus(LoVisto.VENTANA)
        return vistos.groupBy { "${it.titulo.medio}|${it.titulo.tmdb ?: it.titulo.imdb}" }.values.map { mismos ->
            val titulo = mismos.first().titulo
            val episodios = mismos.flatMap { it.episodios }.groupBy { it.temporada to it.numero }.values.map { veces -> veces.maxBy { it.vistoEn } }
            val estado = if (mismos.any { it.estado == LoVisto.VIENDO }) LoVisto.VIENDO
            else mismos.filter { it.estado != null }.maxByOrNull { it.vistoEn }?.estado
            val recientes = episodios.filter { !it.vistoEn.isBefore(desde) }
            val masAvanzado = if (estado == LoVisto.VIENDO) LoVisto.masAvanzadoDeTodo(episodios) else null
            VistoResumido(
                pelicula = titulo.medio == MedioSimkl.PELICULA,
                tmdb = titulo.tmdb,
                imdb = titulo.imdb,
                nombre = titulo.titulo.orEmpty(),
                anio = titulo.anio,
                vistoEn = mismos.maxOf { it.vistoEn },
                ultimaTemporada = episodios.maxOfOrNull { it.temporada } ?: 0,
                recientes = if (masAvanzado != null && masAvanzado !in recientes) recientes + masAvanzado else recientes,
                estado = estado,
                estadoDesde = if (estado in LoVisto.APARCADA) mismos.maxOf { it.ultimaVez ?: ahora } else null,
                episodios = episodios.groupBy({ it.temporada }, { it.numero })
                    .mapValues { it.value.sorted() }.toSortedMap(),
                entera = mismos.all { it.entera },
            )
        }
    }
}
