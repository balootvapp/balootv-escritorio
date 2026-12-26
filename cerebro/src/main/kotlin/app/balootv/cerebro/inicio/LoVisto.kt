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

    /** El estado que le da la cuenta (`watching`, `hold`, `dropped`, `completed`, `plantowatch`); null si no se sabe. */
    val estado: String? get() = null

    /** De algo aparcado ([LoVisto.APARCADA]), la última fecha que la cuenta da de ello: lo hecho después en el aparato manda. */
    val estadoDesde: Instant? get() = null
}

/**
 * Lo visto, común al móvil y a Windows: la huella que dice si hay que rehacer las ideas y, de cada serie, lo
 * más avanzado de lo visto hace poco (o de todo, si la cuenta dice que se está viendo), de donde sale su siguiente
 * episodio en «Seguir viendo» (C8, como la tele).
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

    /** El estado de lo que se está viendo: su siguiente episodio sale siempre, sin caducar. */
    const val VIENDO = "watching"

    /** Los estados de lo aparcado (en pausa, abandonado o pendiente): no sale en «Seguir viendo». */
    val APARCADA = setOf("hold", "dropped", "plantowatch")

    /** De lo visto en la [VENTANA] de [ahora], lo más avanzado sin la temporada 0; a igualdad, la vez más reciente. */
    fun <E : EpisodioConFecha> masAvanzado(vistos: List<E>, ahora: Instant): E? {
        val desde = ahora.minus(VENTANA)
        return masAvanzadoDeTodo(vistos.filter { !it.vistoEn.isBefore(desde) })
    }

    /** Lo más avanzado de [vistos] sin mirar cuándo se vio, sin la temporada 0; a igualdad, la vez más reciente. */
    fun <E : EpisodioConFecha> masAvanzadoDeTodo(vistos: List<E>): E? =
        vistos.filter { it.temporada > 0 }.maxWithOrNull(compareBy<E>({ it.temporada }, { it.numero }, { it.vistoEn }))

    /**
     * De cada serie de [vistos], el episodio de sus [recientes] de donde sale su siguiente: de la que se está viendo
     * ([VIENDO]), lo más avanzado sin caducar; de la aparcada ([APARCADA]), nada; de las demás (terminada o sin estado
     * conocido), lo más avanzado de la ventana de [ahora] ([masAvanzado]). La vista más recientemente primero; el tope
     * lo pone cada app.
     */
    fun <V : TituloVisto, E : EpisodioConFecha> enCurso(vistos: List<V>, ahora: Instant, recientes: (V) -> List<E>): List<Pair<V, E>> =
        vistos.filter { it.serie && it.estado !in APARCADA }
            .mapNotNull { v -> (if (v.estado == VIENDO) masAvanzadoDeTodo(recientes(v)) else masAvanzado(recientes(v), ahora))?.let { v to it } }
            .sortedByDescending { it.second.vistoEn }

    /**
     * Los episodios vistos de una serie guardada, como (temporada, número) y sin especiales: [todos] si se guardaron y,
     * en lo guardado antes de guardarlos, los [recientes], que es lo que se sabe hasta que se baje otra vez.
     */
    fun episodiosVistos(todos: Map<Int, List<Int>>, recientes: List<EpisodioConFecha>): Set<Pair<Int, Int>> =
        if (todos.isNotEmpty()) todos.filterKeys { it > 0 }.flatMapTo(HashSet()) { (t, numeros) -> numeros.map { t to it } }
        else recientes.filter { it.temporada > 0 }.mapTo(HashSet()) { it.temporada to it.numero }

    /** Las series aparcadas de [vistos], con la fecha hasta la que manda la cuenta. */
    fun aparcadas(vistos: List<TituloVisto>): Aparcadas {
        val series = vistos.filter { it.serie && it.estado in APARCADA }
        fun <K> por(clave: (TituloVisto) -> K?): Map<K, Instant> =
            series.mapNotNull { v -> clave(v)?.let { it to (v.estadoDesde ?: Instant.MAX) } }.toMap()
        return Aparcadas(por { it.tmdb }, por { it.imdb })
    }

    /** Las series que la cuenta tiene aparcadas, por su id de TMDB y de IMDb, y hasta cuándo sabe la cuenta de cada una. */
    data class Aparcadas(private val porTmdb: Map<Int, Instant>, private val porImdb: Map<String, Instant>) {

        /**
         * Si la serie no debe salir en «Seguir viendo». Lo que viene de la cuenta (sin [cuando]) de una serie aparcada,
         * nunca; lo hecho en el aparato en [cuando] sale solo si es posterior a lo último que la cuenta sabe de ella.
         */
        fun oculta(tmdb: Int?, imdb: String?, cuando: Instant? = null): Boolean {
            val hasta = tmdb?.let(porTmdb::get) ?: imdb?.let(porImdb::get) ?: return false
            return cuando == null || !cuando.isAfter(hasta)
        }

        companion object {
            val NINGUNA = Aparcadas(emptyMap(), emptyMap())
        }
    }
}
