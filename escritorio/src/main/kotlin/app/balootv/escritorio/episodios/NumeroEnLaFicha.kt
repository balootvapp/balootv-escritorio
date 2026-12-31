package app.balootv.escritorio.episodios

import app.balootv.cerebro.catalogo.EntradaEpisodio
import app.balootv.cerebro.catalogo.NumeracionTele
import app.balootv.escritorio.trakt.TraktTemporada
import kotlinx.coroutines.CompletableDeferred
import java.util.concurrent.ConcurrentHashMap

/**
 * El número que tiene en la ficha un episodio que Trakt numera a su manera, con la regla de Android ([NumeracionTele]): por su título o
 * por el puesto que ocupa. Lo que dice Trakt de cada serie se recuerda mientras el programa está abierto.
 */
class NumeroEnLaFicha(
    private val enTrakt: suspend (imdb: String) -> List<TraktTemporada>?,
    private val enLaFicha: suspend (imdb: String) -> List<EpisodioCinemeta>?,
) {
    private class Listas(val trakt: List<EntradaEpisodio>, val ficha: List<EntradaEpisodio>)

    private val sabidas = ConcurrentHashMap<String, Listas>()

    /** Las que se están pidiendo: los demás episodios de la misma serie esperan a esa respuesta. */
    private val pidiendo = ConcurrentHashMap<String, CompletableDeferred<Listas?>>()

    /** Si ya han contestado los dos: lo que [de] no case entonces no va a casar por volver a preguntar. */
    fun sabe(imdb: String): Boolean = sabidas.containsKey(imdb)

    /** null si no se sabe: no contesta alguno de los dos o no casa con ninguno. Un especial lleva el mismo número en todas partes. */
    suspend fun de(imdb: String, temporada: Int, numero: Int): Pair<Int, Int>? {
        if (temporada == 0) return temporada to numero
        val l = listas(imdb) ?: return null
        return NumeracionTele.deTrakt(temporada, numero, null, l.trakt, l.ficha)?.let { it.temporada to it.numero }
    }

    private suspend fun listas(imdb: String): Listas? {
        sabidas[imdb]?.let { return it }
        val mia = CompletableDeferred<Listas?>()
        pidiendo.putIfAbsent(imdb, mia)?.let { return it.await() }
        var dichas: Listas? = null
        try {
            // Otro ha podido acabar justo antes.
            dichas = sabidas[imdb] ?: pedir(imdb)?.also { sabidas[imdb] = it }
            return dichas
        } finally {
            pidiendo.remove(imdb)
            mia.complete(dichas)
        }
    }

    private suspend fun pedir(imdb: String): Listas? {
        val ficha = enLaFicha(imdb)?.map { EntradaEpisodio(it.temporada, it.numero, it.nombre) } ?: return null
        val trakt = enTrakt(imdb)?.flatMap { t ->
            t.episodes.orEmpty().mapNotNull { e -> EntradaEpisodio(e.season ?: t.number ?: return@mapNotNull null, e.number ?: return@mapNotNull null, e.title) }
        } ?: return null
        return Listas(trakt, ficha)
    }
}
