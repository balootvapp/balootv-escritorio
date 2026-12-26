package app.balootv.cerebro.carteles

import app.balootv.cerebro.nota.WebNota
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.io.Reader
import java.util.Locale

/**
 * Lo que un cartel puede necesitar además de su imagen de siempre. Lo que ya trae la lista (el catálogo, el Inicio)
 * viene puesto en [TituloCartel.ficha]; lo que falta lo busca [FichasCarteles], una sola petición por título.
 * Como en la app de Android TV.
 * [limpio]: el cartel sin letras. [logo]: el logotipo del título. Las dos, rutas de TMDB («/abc.jpg») o direcciones enteras.
 * [conImagenes]: si ya se ha mirado si tiene cartel sin letras y logotipo (null es entonces «no tiene»).
 * [nota]: la de TMDB, para cuando no hay de IMDb.
 * [conFechas]: si ya se han mirado las de abajo, que solo hacen falta para las novedades y lo que está por salir ([ReglaEtiquetas]).
 */
data class FichaCartel(
    val genero: String? = null,
    val ano: String? = null,
    val nota: Float? = null,
    val limpio: String? = null,
    val logo: String? = null,
    val conImagenes: Boolean = false,
    val imdbId: String? = null,
    /** El estreno («2026-12-23»): en cines el de una película, y el primer episodio de una serie. */
    val estreno: String? = null,
    /** Desde cuándo se puede ver en casa: lo primero que salga en digital, en disco o en la televisión, en cualquier país. */
    val enCasa: String? = null,
    /** El estreno de sus últimas temporadas, sin la primera. */
    val temporadas: List<String> = emptyList(),
    val conFechas: Boolean = false,
) {
    /** Esta con lo que le falta tomado de [otra]. */
    fun mas(otra: FichaCartel?): FichaCartel = if (otra == null) this else FichaCartel(
        genero = genero ?: otra.genero,
        ano = ano ?: otra.ano,
        nota = nota ?: otra.nota,
        limpio = if (conImagenes) limpio else otra.limpio,
        logo = if (conImagenes) logo else otra.logo,
        conImagenes = conImagenes || otra.conImagenes,
        imdbId = imdbId ?: otra.imdbId,
        estreno = if (conFechas) estreno else otra.estreno,
        enCasa = if (conFechas) enCasa else otra.enCasa,
        temporadas = if (conFechas) temporadas else otra.temporadas,
        conFechas = conFechas || otra.conFechas,
    )

    /**
     * Si con [o] hay que preguntar a TMDB por este título. La nota que hace de reserva de la de IMDb va aparte; la de «Tus
     * webs» sí cuenta.
     */
    fun incompleta(o: OpcionesCarteles): Boolean =
        (o.arte == ArteCartel.LOGOTIPO && !conImagenes) ||
            (o.aspecto.genero != GeneroEnCartel.NO && genero == null) ||
            (o.aspecto.ano && ano == null) ||
            (o.aspecto.nota.conWebs && WebNota.TMDB in o.webs && nota == null) ||
            (o.conFechas && !conFechas)
}

/** El género que se escribe en un cartel: el primero de TMDB, en castellano, entero o abreviado. */
object GenerosCartel {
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

    /** Los largos, acortados; los dobles de las series se quedan con la mitad que más dice. */
    private val CORTOS = mapOf(
        "Ciencia ficción" to "Sci-Fi", "Documental" to "Docu", "Historia" to "Hist", "Biografía" to "Bio",
        "Película de TV" to "TV", "Acción y aventura" to "Acción", "Ciencia ficción y fantasía" to "Sci-Fi",
        "Bélica y política" to "Bélica",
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

    fun texto(genero: String?, como: GeneroEnCartel): String? = when (como) {
        GeneroEnCartel.NO -> null
        GeneroEnCartel.ENTERO -> genero
        GeneroEnCartel.ABREVIADO -> genero?.let { CORTOS[it] ?: it }
    }
}

/** Qué se elige de la respuesta de TMDB (`movie|tv/{id}?append_to_response=images,external_ids`, y `release_dates` en las películas). */
object LectorFichaCartel {
    private class Imagen(val ruta: String, val idioma: String?, val region: String?, val nota: Double, val votos: Int)

    fun de(entrada: Reader): FichaCartel? = de(entrada.readText())

    /** Null si no se entiende. */
    fun de(texto: String): FichaCartel? {
        val o = objetoJson(texto) ?: return null
        val ids = o.lista("genres").orEmpty().mapNotNull { (it as? JsonObject)?.entero("id")?.toInt() }
        // Una serie se ve en casa desde el primer día.
        val deSerie = o.texto("first_air_date")?.takeIf { it.length == 10 }
        val estreno = deSerie ?: o.texto("release_date")?.takeIf { it.length == 10 }
        var enCasa: String? = deSerie
        o.objeto("release_dates")?.lista("results").orEmpty().forEach { pais ->
            (pais as? JsonObject)?.lista("release_dates").orEmpty().forEach { e ->
                val d = e as? JsonObject ?: return@forEach
                val dia = d.texto("release_date")?.take(10) ?: return@forEach
                if ((d.entero("type")?.toInt() ?: 0) in EN_CASA && enCasa.let { it == null || dia < it }) enCasa = dia
            }
        }
        val temporadas = o.lista("seasons").orEmpty().mapNotNull { e ->
            val s = e as? JsonObject ?: return@mapNotNull null
            s.texto("air_date")?.takeIf { (s.entero("season_number") ?: 0) > 1 }
        }
        val imdb = (o.objeto("external_ids")?.texto("imdb_id") ?: o.texto("imdb_id"))?.takeIf { it.startsWith("tt") }
            ?: o.texto("imdb_id")?.takeIf { it.startsWith("tt") }
        val imagenes = o.objeto("images")
        return FichaCartel(
            GenerosCartel.deIds(ids), estreno?.take(4), o.decimal("vote_average")?.toFloat()?.takeIf { it > 0f },
            limpio(imagenes(imagenes?.lista("posters"))), logo(imagenes(imagenes?.lista("logos"))), conImagenes = true, imdbId = imdb,
            estreno, enCasa, temporadas.sorted().takeLast(3), conFechas = true,
        )
    }

    /** Los tipos de estreno de TMDB que se ven en casa: digital, disco y televisión. */
    private val EN_CASA = setOf(4, 5, 6)

    /** El cartel sin letras mejor votado. */
    private fun limpio(l: List<Imagen>): String? =
        l.filter { it.idioma == null }.maxWithOrNull(compareBy<Imagen>({ it.nota }, { it.votos }))?.ruta

    /** El logotipo, con la regla de la cabecera y la ficha: castellano de España, castellano, inglés o sin idioma. */
    private fun logo(l: List<Imagen>): String? = l.sortedWith(
        compareByDescending<Imagen> { it.idioma == "es" && it.region == "ES" }
            .thenByDescending { it.idioma == "es" && it.region == null }
            .thenByDescending { it.idioma == "es" }
            .thenByDescending { it.idioma == "en" },
    ).firstOrNull { it.idioma == null || it.idioma == "es" || it.idioma == "en" }?.ruta

    private fun imagenes(l: JsonArray?): List<Imagen> = l.orEmpty().mapNotNull { e ->
        val i = e as? JsonObject ?: return@mapNotNull null
        Imagen(i.texto("file_path") ?: return@mapNotNull null, i.texto("iso_639_1"), i.texto("iso_3166_1"), i.decimal("vote_average") ?: 0.0, i.entero("vote_count")?.toInt() ?: 0)
    }
}
