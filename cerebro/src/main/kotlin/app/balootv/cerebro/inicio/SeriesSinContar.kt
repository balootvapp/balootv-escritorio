package app.balootv.cerebro.inicio

import java.time.Instant

/**
 * Una serie con algo visto en el aparato de lo que la cuenta no se ha enterado, porque el aviso no llegó o porque no la conoce.
 * [temporada], la mayor con algo visto; null si se marcó la serie entera. [en], cuándo se vio.
 */
data class SerieSinContar(val tmdb: Int, val imdb: String?, val nombre: String, val temporada: Int?, val en: Instant)

/**
 * Con cuenta, las series que se siguen son las que ella dice, y además las que falta contarle (`balootv-web`,
 * `docs/reglas-dejar-de-seguir.md`, 1). Un episodio a medias no cuenta.
 */
object SeriesSinContar {

    /** Una por serie, con su mayor temporada y la última vez; los especiales no cuentan. */
    fun juntar(series: List<SerieSinContar>): List<SerieSinContar> = series.filter { it.temporada != 0 }.groupBy { it.tmdb }.values.map { suyas ->
        val ultima = suyas.maxBy { it.en }
        ultima.copy(
            imdb = suyas.firstNotNullOfOrNull { it.imdb },
            nombre = ultima.nombre.ifBlank { suyas.firstNotNullOfOrNull { s -> s.nombre.ifBlank { null } }.orEmpty() },
            temporada = if (suyas.any { it.temporada == null }) null else suyas.maxOf { it.temporada!! },
        )
    }

    /**
     * Las de [series] que la cuenta aún no tiene según lo que da por visto ([vistos]): no la conoce, va por una temporada de antes,
     * solo le consta un especial, o la tenía abandonada y se ha vuelto a ver después.
     */
    fun faltan(series: List<SerieSinContar>, vistos: List<TituloVisto>): List<SerieSinContar> = juntar(series).filter { s ->
        val suya = vistos.firstOrNull { v -> v.serie && (v.tmdb == s.tmdb || (v.tmdb == null && v.imdb != null && v.imdb == s.imdb)) }
        when {
            suya == null -> true
            suya.estado == ABANDONADA -> suya.estadoDesde?.let { s.en.isAfter(it) } ?: false
            suya.ultimaTemporada == 0 -> true
            else -> s.temporada != null && s.temporada > suya.ultimaTemporada
        }
    }

    /** El estado de una serie que se ha dejado a medias en la cuenta. */
    const val ABANDONADA = "dropped"
}
