package app.balootv.escritorio.simkl

import app.balootv.cerebro.inicio.SerieSinContar
import app.balootv.escritorio.datos.FicheroJson
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.time.Instant

/** Un episodio visto en este PC del que la cuenta [cuenta] de SIMKL no se ha enterado. */
@Serializable
data class EpisodioSinContar(val cuenta: String, val tmdb: Int, val imdb: String?, val nombre: String, val temporada: Int, val episodio: Int, val enMs: Long)

/**
 * Lo que se ha visto en este PC y no ha llegado a SIMKL, porque el aviso falló o porque no conoce la serie
 * (`simkl-sin-contar.json`). Lo que aún se puede subir está además en lo pendiente; aquí queda también lo que SIMKL rechaza,
 * para que esas series sigan saliendo en los estrenos. Un episodio se quita al desmarcarlo o cuando por fin llega.
 */
class SinContarSimkl(carpeta: File, private val cuenta: () -> String?) {
    private val fichero = FicheroJson(File(carpeta, "simkl-sin-contar.json"), ListSerializer(EpisodioSinContar.serializer())) { emptyList() }

    fun apuntar(tmdb: Int, imdb: String?, nombre: String, episodios: Collection<Pair<Int, Int>>, en: Instant) {
        val de = cuenta() ?: return
        if (episodios.isEmpty()) return
        fichero.cambiar { antes ->
            (antes.filterNot { it.cuenta == de && it.tmdb == tmdb && (it.temporada to it.episodio) in episodios } +
                episodios.map { (t, e) -> EpisodioSinContar(de, tmdb, imdb, nombre, t, e, en.toEpochMilli()) }).takeLast(MAXIMO)
        }
    }

    fun olvidar(tmdb: Int, episodios: Set<Pair<Int, Int>>) {
        if (fichero.leer().any { it.tmdb == tmdb && (it.temporada to it.episodio) in episodios })
            fichero.cambiar { lista -> lista.filterNot { it.tmdb == tmdb && (it.temporada to it.episodio) in episodios } }
    }

    /** SIMKL ya sabe que se han visto esos [episodios] en la cuenta de ahora. */
    fun haLlegado(tmdb: Int, episodios: Set<Pair<Int, Int>>) {
        val de = cuenta() ?: return
        fun suyo(e: EpisodioSinContar) = e.cuenta == de && e.tmdb == tmdb && (e.temporada to e.episodio) in episodios
        if (fichero.leer().any(::suyo)) fichero.cambiar { lista -> lista.filterNot(::suyo) }
    }

    /** Las series de la cuenta de ahora; cuáles faltan de verdad lo dice [app.balootv.cerebro.inicio.SeriesSinContar.faltan]. */
    fun series(): List<SerieSinContar> {
        val de = cuenta() ?: return emptyList()
        return fichero.leer().filter { it.cuenta == de }.map { SerieSinContar(it.tmdb, it.imdb, it.nombre, it.temporada, Instant.ofEpochMilli(it.enMs)) }
    }

    private companion object {
        const val MAXIMO = 500
    }
}
