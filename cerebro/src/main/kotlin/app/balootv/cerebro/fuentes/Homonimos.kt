package app.balootv.cerebro.fuentes

import app.balootv.cerebro.idioma.IdiomaContenido

/** Una película de la búsqueda de TMDB por título. */
data class PeliculaBuscada(val id: Int, val titulo: String?, val tituloOriginal: String?, val anio: Int?, val votos: Int)

/**
 * ¿Hay otra película con el mismo título, de otro año y algo conocida? (remakes: «El faro de Brumas» de 1978 y de
 * 2018). Misma regla que la tele; la búsqueda la hace quien llama, con los títulos de [consultas].
 */
object Homonimos {
    /** Una película poco conocida con el mismo título no confunde a los addons: hacen falta votos. */
    const val VOTOS = 100

    /**
     * Los títulos por los que buscar en TMDB: el que llevan los nombres de los enlaces en ese idioma (el de España; en latino el de
     * México, si lo hay; en versión original, el original) y el inglés.
     */
    fun consultas(titulos: TitulosTmdb, contenido: IdiomaContenido): List<String> = listOfNotNull(
        when (contenido) {
            IdiomaContenido.CASTELLANO -> titulos.es
            IdiomaContenido.LATINO -> titulos.mx ?: titulos.es
            IdiomaContenido.VERSION_ORIGINAL -> titulos.original
        },
        titulos.en,
    ).distinct()

    /** El título de México cuenta como suyo solo en latino. */
    fun hay(tmdbId: Int, anio: Int, titulos: TitulosTmdb, resultados: List<PeliculaBuscada>, contenido: IdiomaContenido): Boolean {
        val propios = listOfNotNull(titulos.es, titulos.mx.takeIf { contenido == IdiomaContenido.LATINO }, titulos.original, titulos.en)
            .map(::comoPalabras).toSet()
        return resultados.any { r ->
            val otroAnio = r.anio
            r.id != tmdbId && otroAnio != null && kotlin.math.abs(otroAnio - anio) > 1 && r.votos >= VOTOS &&
                (comoPalabras(r.titulo.orEmpty()) in propios || comoPalabras(r.tituloOriginal.orEmpty()) in propios)
        }
    }
}
