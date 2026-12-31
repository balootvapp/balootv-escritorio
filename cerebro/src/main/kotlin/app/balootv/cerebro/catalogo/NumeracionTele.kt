package app.balootv.cerebro.catalogo

/** Un episodio en una numeración (la de Trakt o la de la ficha, que es la de la tele), con su título para emparejar. */
data class EntradaEpisodio(val temporada: Int, val numero: Int, val nombre: String?)

/**
 * De la numeración de Trakt a la de la tele, como hace ella (`TraktEpisodeMapping.kt` de la app de Android TV, al revés): con
 * las mismas temporadas, el mismo número; si no, el único de la tele con el mismo título y, si no, el que ocupa la misma
 * posición contando desde el primero. Sin los especiales (temporada 0) en ninguna de las dos.
 */
object NumeracionTele {

    fun deTrakt(
        temporada: Int,
        numero: Int,
        nombre: String?,
        trakt: List<EntradaEpisodio>,
        tele: List<EntradaEpisodio>,
    ): EntradaEpisodio? {
        val enTele = tele.filter { it.temporada > 0 }.sortedWith(compareBy(EntradaEpisodio::temporada, EntradaEpisodio::numero))
        val enTrakt = trakt.filter { it.temporada > 0 }.sortedWith(compareBy(EntradaEpisodio::temporada, EntradaEpisodio::numero))
        if (enTele.isEmpty()) return null
        if (enTrakt.isNotEmpty() && porTemporada(enTrakt) == porTemporada(enTele)) {
            return enTele.firstOrNull { it.temporada == temporada && it.numero == numero }
        }
        val origen = enTrakt.firstOrNull { it.temporada == temporada && it.numero == numero }
        val titulo = normalizar(nombre ?: origen?.nombre)
        if (util(titulo)) {
            enTele.filter { normalizar(it.nombre) == titulo }.singleOrNull()?.let { return it }
        }
        val posicion = origen?.let(enTrakt::indexOf) ?: return null
        return enTele.getOrNull(posicion)
    }

    private fun porTemporada(episodios: List<EntradaEpisodio>) = episodios.groupingBy { it.temporada }.eachCount()

    private fun normalizar(titulo: String?): String =
        titulo.orEmpty().lowercase().replace(NO_ALFANUMERICO, " ").trim().replace(ESPACIOS, " ")

    /** «Episode 3» no dice nada: con esos títulos se va por la posición. */
    private fun util(titulo: String) = titulo.isNotBlank() && !GENERICO.matches(titulo)

    private val NO_ALFANUMERICO = Regex("[^a-z0-9]+")
    private val ESPACIOS = Regex("\\s+")
    private val GENERICO = Regex("(episode|ep|e) \\d+")
}
