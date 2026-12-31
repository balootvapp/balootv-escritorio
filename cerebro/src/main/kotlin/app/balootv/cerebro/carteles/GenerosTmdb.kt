package app.balootv.cerebro.carteles

import java.util.Locale

/**
 * Las claves con las que se guardan y se comparan los géneros, que son sus nombres en castellano. No es lo que se lee, que lo escribe
 * `Frases.generos` en cada idioma.
 */
internal object GenerosTmdb {
    // Lo primero: la tabla de abajo lo usa al crearse.
    private val ESPANA = Locale.forLanguageTag("es-ES")

    /** Los de TMDB por su número (los de películas y los de series). */
    private val POR_ID = mapOf(
        28 to "Acción", 12 to "Aventura", 16 to "Animación", 35 to "Comedia", 80 to "Crimen", 99 to "Documental",
        18 to "Drama", 10751 to "Familia", 14 to "Fantasía", 36 to "Historia", 27 to "Terror", 10402 to "Música",
        9648 to "Misterio", 10749 to "Romance", 878 to "Ciencia ficción", 10770 to "Película de TV", 53 to "Suspense",
        10752 to "Bélica", 37 to "Western", 10759 to "Acción y aventura", 10762 to "Infantil", 10763 to "Noticias",
        10764 to "Reality", 10765 to "Ciencia ficción y fantasía", 10766 to "Telenovela", 10767 to "Entrevistas",
        10768 to "Bélica y política",
    )

    /** Como los escribe TMDB en inglés. */
    private val EN_INGLES = mapOf(
        "Action & Adventure" to "Acción y aventura", "Sci-Fi & Fantasy" to "Ciencia ficción y fantasía", "War & Politics" to "Bélica y política",
        "Kids" to "Infantil", "News" to "Noticias", "Reality" to "Reality", "Soap" to "Telenovela", "Talk" to "Entrevistas",
        "Action" to "Acción", "Adventure" to "Aventura", "Animation" to "Animación", "Comedy" to "Comedia", "Crime" to "Crimen",
        "Documentary" to "Documental", "Drama" to "Drama", "Family" to "Familia", "Fantasy" to "Fantasía", "History" to "Historia",
        "Horror" to "Terror", "Music" to "Música", "Mystery" to "Misterio", "Romance" to "Romance", "Science Fiction" to "Ciencia ficción",
        "TV Movie" to "Película de TV", "Thriller" to "Suspense", "War" to "Bélica", "Western" to "Western",
    )

    private val CONOCIDOS: Map<String, String> = buildMap {
        POR_ID.values.forEach { put(it.lowercase(ESPANA), it) }
        put("biografía", "Biografía")
        EN_INGLES.forEach { (ingles, es) -> put(ingles.lowercase(ESPANA), es) }
        // Como los escribe Trakt («science-fiction»).
        put("science fiction", "Ciencia ficción")
        put("sci fi", "Ciencia ficción")
        put("superhero", "Acción")
        put("anime", "Animación")
        put("children", "Infantil")
        put("biography", "Biografía")
    }

    fun deIds(ids: List<Int>): String? = ids.firstNotNullOfOrNull { POR_ID[it] }

    /** El primero de [nombres] que se conoce, venga en castellano (TMDB) o en inglés (TMDB o Trakt). */
    fun deNombres(nombres: List<String>): String? =
        nombres.firstNotNullOfOrNull { CONOCIDOS[it.trim().lowercase(ESPANA)] ?: CONOCIDOS[it.trim().lowercase(ESPANA).replace('-', ' ')] }
}
