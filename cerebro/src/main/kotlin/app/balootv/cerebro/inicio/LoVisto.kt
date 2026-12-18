package app.balootv.cerebro.inicio

import java.security.MessageDigest
import java.time.Duration
import java.time.Instant

/** Un episodio visto y cuándo (numeración de TMDB/TVDB). Lo implementan los tipos que guarda cada app. */
interface EpisodioConFecha {
    val temporada: Int
    val numero: Int
    val vistoEn: Instant
}

/** Un título visto, como lo guarda cada app: lo que cuenta para la [LoVisto.huella] y [LoVisto.enCurso]. */
interface TituloVisto {
    val serie: Boolean
    val tmdb: Int?
    val imdb: String?

    /** La mayor temporada con algo visto (series); 0 si ninguna o si es una película. */
    val ultimaTemporada: Int
}

/**
 * Lo visto, común al móvil y a Windows: la huella que dice si hay que rehacer las ideas y, de cada serie, lo
 * más avanzado de lo visto hace poco, de donde sale su siguiente episodio en «Seguir viendo» (C8, como la tele).
 */
object LoVisto {

    /** Lo que cuenta para el siguiente episodio: lo visto en los últimos 60 días (C8). */
    val VENTANA: Duration = Duration.ofDays(60)

    /**
     * Lo que, si cambia, obliga a rehacer las ideas: qué títulos se han visto y hasta qué temporada (no cada episodio ni
     * cuándo), como `SinCuenta.huella` de la tele.
     */
    fun huella(vistos: List<TituloVisto>): String {
        val texto = vistos.map { "${if (it.serie) "SERIE" else "PELICULA"}|${it.tmdb ?: it.imdb}|${it.ultimaTemporada}" }
            .sorted().joinToString("\n")
        return MessageDigest.getInstance("SHA-256").digest(texto.toByteArray()).take(12).joinToString("") { "%02x".format(it) }
    }

    /** De lo visto en la [VENTANA] de [ahora], lo más avanzado sin la temporada 0; a igualdad, la vez más reciente. */
    fun <E : EpisodioConFecha> masAvanzado(vistos: List<E>, ahora: Instant): E? {
        val desde = ahora.minus(VENTANA)
        return vistos.filter { it.temporada > 0 && !it.vistoEn.isBefore(desde) }
            .maxWithOrNull(compareBy<E>({ it.temporada }, { it.numero }, { it.vistoEn }))
    }

    /**
     * De cada serie de [vistos], lo más avanzado de sus [recientes] en la ventana de [ahora] ([masAvanzado]): de ahí sale
     * su siguiente episodio. La vista más recientemente primero; el tope lo pone cada app.
     */
    fun <V : TituloVisto, E : EpisodioConFecha> enCurso(vistos: List<V>, ahora: Instant, recientes: (V) -> List<E>): List<Pair<V, E>> =
        vistos.filter { it.serie }
            .mapNotNull { v -> masAvanzado(recientes(v), ahora)?.let { v to it } }
            .sortedByDescending { it.second.vistoEn }
}
