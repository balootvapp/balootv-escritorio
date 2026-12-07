package app.balootv.cerebro.catalogo

import java.time.LocalDate

/** Plataforma de streaming en España, con su id y la ruta de su logo en TMDB. */
data class Plataforma(val id: Int, val nombre: String, val logo: String)

enum class TipoFila { PELICULA, SERIE }

enum class Orden { POPULARIDAD, FECHA, VALORACION }

/** Un género de TMDB: su id en películas y en series (null si no existe ahí) y el nombre de su fila. */
data class Genero(val clave: String, val nombre: String, val pelicula: Int?, val serie: Int?, val nombreSerie: String = nombre) {
    fun id(tipo: TipoFila): Int? = if (tipo == TipoFila.PELICULA) pelicula else serie
}

/**
 * Lo que cambia el modo avanzado de Ajustes; por defecto, la app de siempre. [generosPeliculas] y [generosSeries]:
 * las claves de [ConfigCatalogo.generos] que tienen fila (null: las de siempre).
 */
data class OpcionesCatalogo(
    val soloEstrenoDigital: Boolean = false,
    val generosPeliculas: Set<String>? = null,
    val generosSeries: Set<String>? = null,
)

/** Pantallas que muestran filas del catálogo. */
enum class Portada { PELICULAS, SERIES, ANIME }

/**
 * Una fila de catálogo. `ventanaDias`: solo títulos con algo estrenado en esos últimos días (en emisión).
 * `extra`: parámetros de `discover` propios de la fila (género, país, votos mínimos…).
 * `portadas`: en qué pantallas sale, en el orden de [ConfigCatalogo.filas].
 * `sinPlataformas`: se pide sin filtrar por plataforma (el anime vive sobre todo en Crunchyroll, que no está).
 */
data class Fila(
    val id: String,
    val titulo: String,
    val tipo: TipoFila,
    val orden: Orden,
    val extra: Map<String, String> = emptyMap(),
    val ventanaDias: Int? = null,
    val portadas: Set<Portada> = emptySet(),
    val sinPlataformas: Boolean = false,
)

/**
 * Catálogo de BalooTV como código (ARQUITECTURA §4): plataformas en orden de preferencia para el logo y
 * filas por intención, todas mezclando plataformas y en castellano.
 */
object ConfigCatalogo {

    val plataformas = listOf(
        Plataforma(8, "Netflix", "/rK1KljqmbvO9HQa1PBFLILWah72.png"),
        Plataforma(119, "Prime Video", "/gMZdpavHmxFNnLpMHwVxfqeux2g.png"),
        Plataforma(337, "Disney+", "/5eZ872CghnHFLB1j8grszbrx0dx.png"),
        Plataforma(1899, "HBO Max", "/skypuy7SXuugIQeYg0IglmzoKaS.png"),
        Plataforma(350, "Apple TV+", "/9icYBfYFcwgCbky5VdGUIKJ4C5i.png"),
        Plataforma(2241, "Movistar Plus+", "/53JKjrhdG4z8DQ4pfdbHoAgPWeO.png"),
        Plataforma(1773, "SkyShowtime", "/ube1pVpP3FklRkeyQjlDkkC3tL2.png"),
        Plataforma(63, "Filmin", "/pQ3G3Ts5SWjy3Ds4Y6QZWoZFAKJ.png"),
    )

    private val conVotos = mapOf("vote_count.gte" to "200")
    private val anime = mapOf("with_genres" to "16", "with_original_language" to "ja")
    private val P = Portada.PELICULAS
    private val S = Portada.SERIES
    private val A = Portada.ANIME

    /**
     * Los géneros que se pueden elegir en el modo avanzado, con su id de TMDB en películas y en series (null: no
     * existe ahí). El orden es el de las filas.
     */
    val generos = listOf(
        Genero("thriller", "Thriller", 53, null),
        Genero("comedia", "Comedia", 35, 35),
        Genero("animacion", "Animación", 16, 16),
        Genero("ciencia-ficcion", "Ciencia ficción", 878, 10765, "Ciencia ficción y fantasía"),
        Genero("crimen", "Crimen", 80, 80),
        Genero("accion", "Acción", 28, 10759, "Acción y aventura"),
        Genero("aventura", "Aventura", 12, null),
        Genero("drama", "Drama", 18, 18),
        Genero("terror", "Terror", 27, null),
        Genero("misterio", "Misterio", 9648, 9648),
        Genero("romance", "Romance", 10749, null),
        Genero("fantasia", "Fantasía", 14, null),
        Genero("familia", "Familia", 10751, 10751),
        Genero("infantil", "Infantil", null, 10762),
        Genero("documental", "Documental", 99, 99),
        Genero("historia", "Historia", 36, null),
        Genero("belica", "Bélica", 10752, 10768, "Bélica y política"),
        Genero("western", "Western", 37, 37),
        Genero("musica", "Música", 10402, null),
    )

    /** Los géneros con fila sin el modo avanzado (la app de siempre). */
    val GENEROS_PELICULAS = listOf("thriller", "comedia", "animacion", "ciencia-ficcion")
    val GENEROS_SERIES = listOf("comedia", "crimen")

    /** Los géneros que se pueden elegir para [tipo]. */
    fun generos(tipo: TipoFila): List<Genero> = generos.filter { it.id(tipo) != null }

    /** Los que tienen fila para [tipo] con [elegidos] (null: los de siempre). */
    fun generosElegidos(tipo: TipoFila, elegidos: Set<String>?): Set<String> =
        elegidos ?: (if (tipo == TipoFila.PELICULA) GENEROS_PELICULAS else GENEROS_SERIES).toSet()

    private fun filaGenero(g: Genero, tipo: TipoFila): Fila = if (tipo == TipoFila.PELICULA)
        Fila(g.clave, g.nombre, tipo, Orden.POPULARIDAD, conVotos + ("with_genres" to g.pelicula.toString()), portadas = setOf(P))
    else
        Fila("series-${g.clave}", g.nombreSerie, tipo, Orden.POPULARIDAD, conVotos + ("with_genres" to g.serie.toString()), portadas = setOf(S))

    private fun filasGenero(tipo: TipoFila, elegidos: Set<String>?): List<Fila> {
        val claves = generosElegidos(tipo, elegidos)
        return generos(tipo).filter { it.clave in claves }.map { filaGenero(it, tipo) }
    }

    private val novedades = Fila("novedades-peliculas", "Novedades en películas", TipoFila.PELICULA, Orden.FECHA, mapOf("vote_count.gte" to "20"), portadas = setOf(P))
    private val peliculasPopulares = Fila("peliculas-populares", "Películas populares en España", TipoFila.PELICULA, Orden.POPULARIDAD, portadas = setOf(P))
    private val cineEspanol = Fila("cine-espanol", "Cine español", TipoFila.PELICULA, Orden.POPULARIDAD, mapOf("with_origin_country" to "ES"), portadas = setOf(P))
    private val mejorValoradas = Fila("mejor-valoradas", "Mejor valoradas", TipoFila.PELICULA, Orden.VALORACION, mapOf("vote_count.gte" to "2000"), portadas = setOf(P))
    private val enEmision = Fila("series-en-emision", "Series en emisión", TipoFila.SERIE, Orden.POPULARIDAD, ventanaDias = 30, portadas = setOf(S))
    private val seriesPopulares = Fila("series-populares", "Series populares en España", TipoFila.SERIE, Orden.POPULARIDAD, portadas = setOf(S))
    private val seriesEspanolas = Fila("series-espanolas", "Series españolas", TipoFila.SERIE, Orden.POPULARIDAD, mapOf("with_origin_country" to "ES"), portadas = setOf(S))
    private val seriesMejorValoradas = Fila("series-mejor-valoradas", "Series mejor valoradas", TipoFila.SERIE, Orden.VALORACION, mapOf("vote_count.gte" to "1000"), portadas = setOf(S))
    private val filasAnime = listOf(
        Fila("anime-en-emision", "En emisión esta temporada", TipoFila.SERIE, Orden.POPULARIDAD, anime, ventanaDias = 30, portadas = setOf(A), sinPlataformas = true),
        Fila("anime-populares", "Populares", TipoFila.SERIE, Orden.POPULARIDAD, anime + ("vote_count.gte" to "300"), portadas = setOf(A), sinPlataformas = true),
        Fila("anime-mejor-valorados", "Mejor valorados", TipoFila.SERIE, Orden.VALORACION, anime + ("vote_count.gte" to "500"), portadas = setOf(A), sinPlataformas = true),
        Fila("anime-peliculas", "Películas de anime", TipoFila.PELICULA, Orden.POPULARIDAD, anime + conVotos, portadas = setOf(A), sinPlataformas = true),
    )

    /** Las filas de [portada], en su orden, con los géneros que digan [opciones]. */
    fun filas(portada: Portada, opciones: OpcionesCatalogo = OpcionesCatalogo()): List<Fila> = when (portada) {
        Portada.PELICULAS -> listOf(novedades, peliculasPopulares, cineEspanol) +
            filasGenero(TipoFila.PELICULA, opciones.generosPeliculas) + mejorValoradas
        Portada.SERIES -> listOf(enEmision, seriesPopulares, seriesEspanolas, seriesMejorValoradas) +
            filasGenero(TipoFila.SERIE, opciones.generosSeries)
        Portada.ANIME -> filasAnime
    }

    /** Las filas sin el modo avanzado, de todas las portadas. */
    val filas: List<Fila> get() = Portada.entries.flatMap { filas(it) }

    /** La fila con [id], también la de cualquier género aunque no esté elegido; null si no existe. */
    fun fila(id: String): Fila? = filas.firstOrNull { it.id == id }
        ?: TipoFila.entries.flatMap { t -> generos(t).map { filaGenero(it, t) } }.firstOrNull { it.id == id }

    /** Animación japonesa: la que va en Anime y no en Series (el criterio de `fuentes/Anime.kt`). */
    fun esAnime(t: Titulo): Boolean = 16 in t.generos && t.idiomaOriginal == "ja"

    // Tertulias, noticias y realities: llenan las series populares de España y no son lo que se busca aquí.
    private const val SIN_PROGRAMAS = "10763,10764,10767"

    /** Parámetros de `discover/<movie|tv>` para una fila, una plataforma (null = sin filtrar) y una página. */
    fun parametros(fila: Fila, plataforma: Plataforma?, pagina: Int, hoy: LocalDate, opciones: OpcionesCatalogo = OpcionesCatalogo()): Map<String, String> {
        val pelicula = fila.tipo == TipoFila.PELICULA
        val p = linkedMapOf("language" to "es-ES", "page" to pagina.toString())
        if (plataforma != null) {
            p["watch_region"] = "ES"
            p["with_watch_monetization_types"] = "flatrate"
            p["with_watch_providers"] = plataforma.id.toString()
        }
        p["sort_by"] = when (fila.orden) {
            Orden.POPULARIDAD -> "popularity.desc"
            Orden.VALORACION -> "vote_average.desc"
            Orden.FECHA -> if (pelicula) "primary_release_date.desc" else "first_air_date.desc"
        }
        if (fila.orden == Orden.FECHA) p[if (pelicula) "primary_release_date.lte" else "first_air_date.lte"] = hoy.toString()
        fila.ventanaDias?.let { dias ->
            p[if (pelicula) "primary_release_date.gte" else "air_date.gte"] = hoy.minusDays(dias.toLong()).toString()
            p[if (pelicula) "primary_release_date.lte" else "air_date.lte"] = hoy.toString()
        }
        if (!pelicula && !fila.sinPlataformas) p["without_genres"] = SIN_PROGRAMAS
        // Estreno digital, físico o en tele (tipos 4, 5 y 6 de TMDB) en algún país, ya pasado.
        if (pelicula && opciones.soloEstrenoDigital) {
            p["with_release_type"] = "4|5|6"
            p["release_date.lte"] = hoy.toString()
        }
        p.putAll(fila.extra)
        return p
    }
}
