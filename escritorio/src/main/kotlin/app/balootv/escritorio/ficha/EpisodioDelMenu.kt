package app.balootv.escritorio.ficha

import app.balootv.cerebro.catalogo.LoVistoDeTemporada
import app.balootv.escritorio.episodios.EpisodioCinemeta
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant

/**
 * El episodio que marca el menú del cartel de una serie: el primero emitido sin ver, como en la tele. Si la cuenta no dice lo
 * visto, o no se saben los episodios, null: marcarlo a ciegas podría contarlo dos veces.
 */
class EpisodioDelMenu(
    private val imdb: suspend (tmdb: Int) -> String?,
    private val episodios: suspend (imdb: String) -> List<EpisodioCinemeta>?,
    /** Lo visto de la serie en la cuenta; vacío sin cuenta, null si no lo ha dicho. */
    private val enCuenta: suspend (tmdb: Int, imdb: String) -> Set<Pair<Int, Int>>?,
    /** Lo de la cuenta con lo marcado y lo visto en este PC. */
    private val conLoDeAqui: (tmdb: Int, enCuenta: Set<Pair<Int, Int>>) -> Set<Pair<Int, Int>>,
    private val ahora: () -> Instant = Instant::now,
) {
    data class Toca(val imdb: String, val temporada: Int, val episodio: Int)

    suspend fun de(tmdb: Int, imdb: String?): Toca? = withTimeoutOrNull(TOPE_MS) {
        try {
            val id = imdb?.takeIf { it.startsWith("tt") } ?: this@EpisodioDelMenu.imdb(tmdb) ?: return@withTimeoutOrNull null
            val lista = episodios(id).orEmpty().filter { it.emision?.isAfter(ahora()) == false }.map { it.temporada to it.numero }
            if (lista.isEmpty()) return@withTimeoutOrNull null
            val vistos = conLoDeAqui(tmdb, enCuenta(tmdb, id) ?: return@withTimeoutOrNull null)
            LoVistoDeTemporada.queToca(lista, vistos)?.let { (t, e) -> Toca(id, t, e) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private companion object {
        /** Pasado esto, el menú se queda sin esa opción. */
        const val TOPE_MS = 6_000L
    }
}
