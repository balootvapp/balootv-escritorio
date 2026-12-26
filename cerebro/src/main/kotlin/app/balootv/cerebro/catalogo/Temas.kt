package app.balootv.cerebro.catalogo

import java.time.LocalDate
import java.time.MonthDay
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Los días del año en que sale una fila de temporada, los dos incluidos; [hasta] puede caer en el año siguiente. */
data class DiasDelAno(val desde: MonthDay, val hasta: MonthDay) {
    operator fun contains(dia: LocalDate): Boolean {
        val d = MonthDay.from(dia)
        return if (desde <= hasta) d in desde..hasta else d >= desde || d <= hasta
    }
}

/**
 * Las filas temáticas de Películas y Series, como datos: cada una es una consulta de `discover`, así que añadir un tema es
 * añadir su línea. Los números son palabras clave de TMDB (`with_keywords`, con `|` para «cualquiera de estas») y
 * géneros. Antes de añadir uno, mirar los primeros títulos que devuelve: las palabras clave traen a veces lo que no pega.
 *
 * Como en la app de Android TV.
 *
 * Las fijas están apagadas mientras no se enciendan en Ajustes › Catálogo; las de [DiasDelAno], encendidas en sus fechas.
 */
object Temas {
    /** Del 1 de diciembre al 6 de enero. */
    val NAVIDAD = DiasDelAno(MonthDay.of(12, 1), MonthDay.of(1, 6))
    /** Del 15 de octubre al 2 de noviembre. */
    val HALLOWEEN = DiasDelAno(MonthDay.of(10, 15), MonthDay.of(11, 2))

    private const val K_NAVIDAD = "207317"
    private const val K_PAPA_NOEL = "1991"
    private const val K_HALLOWEEN = "3335"
    private const val K_CASA_ENCANTADA = "3358"
    private const val K_BRUJAS = "616"
    private const val K_VAMPIROS = "3133"
    private const val K_HECHOS_REALES = "9672"
    private const val K_SUPERHEROES = "9715"
    private const val K_ATRACOS = "10051"
    private const val K_VIAJES_TIEMPO = "4379"
    private const val K_DEPORTES = "6075"

    private const val PROGRAMAS = ConfigCatalogo.SIN_PROGRAMAS
    private const val TELENOVELAS = "10766"
    private const val INFANTIL = ConfigCatalogo.INFANTIL

    private fun pelicula(id: String, titulo: String, votos: Int, vararg extra: Pair<String, String>, temporada: DiasDelAno? = null) =
        tema(id, titulo, TipoFila.PELICULA, Portada.PELICULAS, votos, extra, temporada)

    private fun serie(id: String, titulo: String, votos: Int, vararg extra: Pair<String, String>, temporada: DiasDelAno? = null) =
        tema(id, titulo, TipoFila.SERIE, Portada.SERIES, votos, extra, temporada)

    private fun tema(id: String, titulo: String, tipo: TipoFila, portada: Portada, votos: Int, extra: Array<out Pair<String, String>>, temporada: DiasDelAno?) =
        Fila(id, titulo, tipo, Orden.POPULARIDAD, mapOf("vote_count.gte" to votos.toString()) + extra, portadas = setOf(portada),
            encendida = temporada != null, tematica = true, temporada = temporada)

    private val DIA = DateTimeFormatter.ofPattern("d 'de' MMMM", Locale.forLanguageTag("es-ES"))

    /** Lo que Ajustes dice de una de temporada: en qué fechas aparece; null en las demás. */
    fun fechas(f: Fila): String? = f.temporada?.let { t ->
        "Aparece del ${DIA.format(t.desde)} al ${DIA.format(t.hasta)}${if (f.tipo == TipoFila.PELICULA) ", también en Inicio" else ""}."
    }

    /** Las de temporada: de fábrica van arriba, detrás de «Lo más visto del mes». */
    val deTemporada = listOf(
        // Sin terror, suspense ni crimen: la palabra clave trae también el terror navideño.
        pelicula("tema-navidad-peliculas", "Navidad", 200, "with_keywords" to K_NAVIDAD, "without_genres" to "27,53,80", temporada = NAVIDAD),
        // Pocas series tienen la palabra clave: con más votos se quedaba en nada.
        serie("tema-navidad-series", "Navidad", 10, "with_keywords" to "$K_NAVIDAD|$K_PAPA_NOEL", "without_genres" to "$PROGRAMAS,9648,80", temporada = NAVIDAD),
        // Terror, fantasía o animación: sin eso entraban E.T. y otras en las que solo sale la fiesta.
        pelicula("tema-halloween-peliculas", "Halloween", 300, "with_keywords" to K_HALLOWEEN, "with_genres" to "27|14|16", temporada = HALLOWEEN),
        serie("tema-halloween-series", "Halloween", 200, "with_keywords" to "$K_HALLOWEEN|$K_CASA_ENCANTADA|$K_BRUJAS|$K_VAMPIROS",
            "without_genres" to "$PROGRAMAS,$INFANTIL,$TELENOVELAS", temporada = HALLOWEEN),
    )

    /** Las que están siempre, apagadas de fábrica; en este orden salen en Ajustes. */
    val fijas = listOf(
        // De imagen real: la animación tiene su fila en «Infantil».
        pelicula("tema-familia-peliculas", "Para ver en familia", 500, "with_genres" to "10751", "without_genres" to "27,16"),
        pelicula("tema-infantil-peliculas", "Infantil", 300, "with_genres" to "16,10751"),
        pelicula("tema-hechos-reales-peliculas", "Basadas en hechos reales", 500, "with_keywords" to K_HECHOS_REALES),
        pelicula("tema-superheroes-peliculas", "Superhéroes", 300, "with_keywords" to K_SUPERHEROES),
        pelicula("tema-clasicos-peliculas", "Clásicos", 1000, "primary_release_date.lte" to "1980-12-31"),
        pelicula("tema-atracos-peliculas", "Robos y atracos", 300, "with_keywords" to K_ATRACOS),
        pelicula("tema-viajes-tiempo-peliculas", "Viajes en el tiempo", 300, "with_keywords" to K_VIAJES_TIEMPO),
        pelicula("tema-deportes-peliculas", "Deportes", 300, "with_keywords" to K_DEPORTES),
        serie("tema-familia-series", "Para ver en familia", 200, "with_genres" to "10751",
            "without_genres" to "$PROGRAMAS,$INFANTIL,$TELENOVELAS,16", "first_air_date.gte" to "1985-01-01"),
        serie("tema-infantil-series", "Infantil", 100, "with_genres" to INFANTIL.toString(), "first_air_date.gte" to "1990-01-01"),
        serie("tema-hechos-reales-series", "Basadas en hechos reales", 50, "with_keywords" to K_HECHOS_REALES,
            "without_genres" to "$PROGRAMAS,99,$TELENOVELAS"),
        serie("tema-superheroes-series", "Superhéroes", 200, "with_keywords" to K_SUPERHEROES),
        serie("tema-clasicos-series", "Clásicos", 300, "first_air_date.lte" to "1995-12-31", "without_genres" to "$PROGRAMAS,$INFANTIL,$TELENOVELAS"),
        serie("tema-viajes-tiempo-series", "Viajes en el tiempo", 200, "with_keywords" to K_VIAJES_TIEMPO),
    )
}
