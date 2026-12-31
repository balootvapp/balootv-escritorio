package app.balootv.escritorio.inicio

import app.balootv.cerebro.idioma.RegionContenido
import app.balootv.cerebro.idioma.TmdbDeLaRegion
import app.balootv.cerebro.idioma.regionDeAhora
import app.balootv.cerebro.inicio.ProximoEpisodio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.concurrent.TimeUnit

/**
 * La ficha de TMDB (en castellano, `es-ES`) de un título del Inicio, como la lee el móvil (`TmdbDtos.aTitulo` y `aEmision`): nombre,
 * cartel w342, fondo w1280 (el del catálogo; el móvil usa w780) y sinopsis; en las series, además, el estreno de cada
 * temporada (sin la 0; si el próximo episodio es el 1 de una temporada, su fecha manda) y cuántos episodios tiene cada una.
 * El logo, w500 y elegido como en la ficha (`TmdbMetadataService`): en castellano, si no en inglés, si no sin idioma. Los
 * géneros, en castellano y en el orden de TMDB, como los de la ficha.
 */
data class FichaTmdb(
    val titulo: Titulo,
    val estrenos: Map<Int, LocalDate> = emptyMap(),
    val episodiosPorTemporada: Map<Int, Int> = emptyMap(),
    /** El próximo episodio por salir, con la numeración de TMDB. */
    val proximo: ProximoEpisodio? = null,
    /** El último que ha salido según TMDB, con su numeración. */
    val ultimo: ProximoEpisodio? = null,
    /** Faltó por red parte de lo de la región ([TmdbDeLaRegion]): sirve para enseñarla, no para guardarla. */
    val incompleta: Boolean = false,
) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun de(cuerpo: String, tipo: Tipo): FichaTmdb? {
            val d = runCatching { json.decodeFromString(DetalleTmdb.serializer(), cuerpo) }.getOrNull() ?: return null
            val id = d.id ?: return null
            val titulo = Titulo(
                tipo = tipo,
                ids = Ids(id),
                titulo = d.title ?: d.name ?: d.originalTitle ?: d.originalName ?: "",
                anio = (d.releaseDate ?: d.firstAirDate)?.take(4)?.toIntOrNull(),
                cartel = imagen("w342", d.posterPath),
                fondo = imagen("w1280", d.backdropPath),
                sinopsis = d.overview?.takeIf { it.isNotBlank() },
                logo = imagen("w500", logo(d.images?.logos.orEmpty())),
                generos = d.genres.orEmpty().mapNotNull { it.name?.trim()?.takeIf(String::isNotEmpty) },
            )
            val temporadas = d.seasons.orEmpty().filter { (it.numero ?: 0) > 0 }
            val proximo = d.proximo?.takeIf { it.episodio == 1 && it.temporada != null }
            val estrenos = temporadas.mapNotNull { t -> fecha(t.fecha)?.let { t.numero!! to it } }.toMap() +
                listOfNotNull(proximo?.let { p -> fecha(p.fecha)?.let { p.temporada!! to it } })
            return FichaTmdb(
                titulo, estrenos, temporadas.associate { it.numero!! to (it.episodios ?: 0) },
                proximo = conFecha(d.proximo), ultimo = conFecha(d.ultimo), incompleta = d.incompleta,
            )
        }

        private fun logo(logos: List<ImagenTmdb>): String? = logos.sortedWith(
            compareByDescending<ImagenTmdb> { it.idioma == "es" && it.region == "ES" }
                .thenByDescending { it.idioma == "es" && it.region == null }
                .thenByDescending { it.idioma == "es" }
                .thenByDescending { it.idioma == "en" }
                .thenByDescending { it.idioma == null },
        ).firstOrNull { it.idioma in IDIOMAS_LOGO }?.ruta

        private val IDIOMAS_LOGO = setOf("es", "en", null)

        private fun imagen(tamano: String, ruta: String?) = ruta?.takeIf { it.isNotBlank() }?.let { "$IMAGENES/$tamano$it" }

        private fun conFecha(e: EpisodioTmdb?): ProximoEpisodio? =
            ProximoEpisodio(e?.temporada ?: return null, e.episodio ?: return null, fecha(e.fecha) ?: return null)

        private fun fecha(texto: String?): LocalDate? = try {
            texto?.takeIf { it.isNotBlank() }?.let(LocalDate::parse)
        } catch (_: DateTimeParseException) {
            null
        }
    }
}

const val IMAGENES = "https://image.tmdb.org/t/p"

@Serializable
private data class DetalleTmdb(
    val id: Int? = null,
    val title: String? = null,
    val name: String? = null,
    @SerialName("original_title") val originalTitle: String? = null,
    @SerialName("original_name") val originalName: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    val overview: String? = null,
    val seasons: List<TemporadaTmdb>? = null,
    @SerialName("next_episode_to_air") val proximo: EpisodioTmdb? = null,
    @SerialName("last_episode_to_air") val ultimo: EpisodioTmdb? = null,
    val images: ImagenesTmdb? = null,
    val genres: List<GeneroTmdb>? = null,
    @SerialName(TmdbDeLaRegion.INCOMPLETA) val incompleta: Boolean = false,
)

@Serializable
private data class GeneroTmdb(val name: String? = null)

@Serializable
private data class ImagenesTmdb(val logos: List<ImagenTmdb>? = null)

@Serializable
private data class ImagenTmdb(
    @SerialName("iso_639_1") val idioma: String? = null,
    @SerialName("iso_3166_1") val region: String? = null,
    @SerialName("file_path") val ruta: String? = null,
)

@Serializable
private data class TemporadaTmdb(
    @SerialName("season_number") val numero: Int? = null,
    @SerialName("air_date") val fecha: String? = null,
    @SerialName("episode_count") val episodios: Int? = null,
)

@Serializable
private data class EpisodioTmdb(
    @SerialName("season_number") val temporada: Int? = null,
    @SerialName("episode_number") val episodio: Int? = null,
    @SerialName("air_date") val fecha: String? = null,
)

/**
 * Una página de resultados de TMDB (`trending`, `discover`, `recommendations`…) como títulos mínimos del Inicio, en su
 * orden: sin cartel, para adultos o con menos de [votosMinimos] votos, fuera (las recomendaciones de un estreno traen
 * rarezas de los años 50). Una a la que le faltó por red lo de otro idioma es como si no hubiera llegado. El nombre en castellano y las imágenes los pone luego la ficha.
 */
object ListaTmdb {
    private val json = Json { ignoreUnknownKeys = true }

    fun de(cuerpo: String, tipo: Tipo, votosMinimos: Int = 0): List<Titulo>? {
        val p = runCatching { json.decodeFromString(PaginaTmdb.serializer(), cuerpo) }.getOrNull()?.takeUnless { it.incompleta } ?: return null
        return p.results.orEmpty().mapNotNull { r ->
            val id = r.id ?: return@mapNotNull null
            if (r.adult == true || r.posterPath.isNullOrBlank() || (r.votos ?: 0) < votosMinimos) return@mapNotNull null
            Titulo(
                tipo = tipo,
                ids = Ids(id),
                titulo = r.title ?: r.name ?: r.originalTitle ?: r.originalName ?: return@mapNotNull null,
                anio = (r.releaseDate ?: r.firstAirDate)?.take(4)?.toIntOrNull(),
                cartel = "$IMAGENES/w342${r.posterPath}",
                fondo = r.backdropPath?.takeIf { it.isNotBlank() }?.let { "$IMAGENES/w1280$it" },
                sinopsis = r.overview?.takeIf { it.isNotBlank() },
            )
        }
    }
}

@Serializable
private data class PaginaTmdb(
    val results: List<ResultadoTmdb>? = null,
    @SerialName(TmdbDeLaRegion.INCOMPLETA) val incompleta: Boolean = false,
)

@Serializable
private data class ResultadoTmdb(
    val id: Int? = null,
    val adult: Boolean? = null,
    val title: String? = null,
    val name: String? = null,
    @SerialName("original_title") val originalTitle: String? = null,
    @SerialName("original_name") val originalName: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    val overview: String? = null,
    @SerialName("vote_count") val votos: Int? = null,
)

/** Las fichas de TMDB del Inicio. null si TMDB falla o no tiene el título. */
interface FuenteFichas {
    suspend fun ficha(tipo: Tipo, tmdbId: Int): FichaTmdb?

    /** Una lista de TMDB ([ruta] sin la base, p. ej. `trending/movie/week`); null si TMDB falla. */
    suspend fun lista(ruta: String, tipo: Tipo, parametros: Map<String, String> = emptyMap(), votosMinimos: Int = 0): List<Titulo>? = null

    /** El nombre en castellano de un episodio, tal cual lo da TMDB (puede ser genérico); null si TMDB falla. */
    suspend fun nombreEpisodio(serie: Int, temporada: Int, episodio: Int): String? = null

    /** El id de TMDB de un título de [tipo] que solo se conoce por IMDb (`find`); null si TMDB no lo tiene o falla. */
    suspend fun porImdb(imdb: String, tipo: Tipo): Int? = null

    /** El id de IMDb de un título de TMDB (`external_ids`); null si no lo tiene o TMDB falla. */
    suspend fun imdb(tipo: Tipo, tmdbId: Int): String? = null
}

/** Los ids que TMDB da de otros sitios: `find/{imdb}` y `{tipo}/{id}/external_ids`. */
object IdsTmdb {
    private val json = Json { ignoreUnknownKeys = true }

    /** El primer resultado de [tipo] de `find/{imdb}?external_source=imdb_id`. */
    fun deFind(cuerpo: String, tipo: Tipo): Int? {
        val r = runCatching { json.decodeFromString(BusquedaPorIdTmdb.serializer(), cuerpo) }.getOrNull() ?: return null
        return (if (tipo == Tipo.PELICULA) r.peliculas else r.series).orEmpty().firstNotNullOfOrNull { it.id }
    }

    /** El `imdb_id` de `external_ids`, solo si tiene forma de id de IMDb. */
    fun imdbDe(cuerpo: String): String? =
        runCatching { json.decodeFromString(IdsExternosTmdb.serializer(), cuerpo) }.getOrNull()?.imdb?.takeIf { it.startsWith("tt") }
}

@Serializable
private data class BusquedaPorIdTmdb(
    @SerialName("movie_results") val peliculas: List<ResultadoTmdb>? = null,
    @SerialName("tv_results") val series: List<ResultadoTmdb>? = null,
)

@Serializable
private data class IdsExternosTmdb(@SerialName("imdb_id") val imdb: String? = null)

/**
 * Pide a TMDB `movie|tv/{id}` con sus logos, en el idioma de la región (`es-ES` en castellano), como mucho 4 a la vez para no saturar la red mientras se dibuja. Caché
 * propia en disco de 10 MB y respuestas guardadas 24 h: el Inicio se rehace una vez al día.
 */
class ClienteTmdbInicio(
    http: OkHttpClient,
    private val apiKey: String,
    private val base: String = "https://api.themoviedb.org/3",
) : FuenteFichas {
    private val http = http.newBuilder().addInterceptor(TmdbDeLaRegion()).build()
    private val turnos = Semaphore(4)

    override suspend fun ficha(tipo: Tipo, tmdbId: Int): FichaTmdb? = turnos.withPermit {
        val region = regionDeAhora()
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "$base/${tipo.tmdb}/$tmdbId".toHttpUrl().newBuilder()
                    .addQueryParameter("language", region.idiomaTmdb)
                    .addQueryParameter("append_to_response", "images")
                    .addQueryParameter("include_image_language", "es,en,null")
                    .addQueryParameter("api_key", apiKey)
                    .build()
                http.newCall(Request.Builder().url(url).tag(RegionContenido::class.java, region).build()).execute().use { r ->
                    val cuerpo = r.body?.string()
                    if (!r.isSuccessful || cuerpo == null) null else FichaTmdb.de(cuerpo, tipo)
                }
            }.getOrNull()
        }
    }

    override suspend fun nombreEpisodio(serie: Int, temporada: Int, episodio: Int): String? = turnos.withPermit {
        val region = regionDeAhora()
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "$base/tv/$serie/season/$temporada/episode/$episodio".toHttpUrl().newBuilder()
                    .addQueryParameter("language", region.idiomaTmdb)
                    .addQueryParameter("api_key", apiKey)
                    .build()
                http.newCall(Request.Builder().url(url).tag(RegionContenido::class.java, region).build()).execute().use { r ->
                    val cuerpo = r.body?.string()
                    if (!r.isSuccessful || cuerpo == null) null else NombreEpisodio.de(cuerpo)
                }
            }.getOrNull()
        }
    }

    override suspend fun lista(ruta: String, tipo: Tipo, parametros: Map<String, String>, votosMinimos: Int): List<Titulo>? =
        // Un 404 (TMDB borró ese título) es «no hay», no un fallo de red: no deja el Inicio a medias.
        pedir(ruta, mapOf("language" to regionDeAhora().idiomaTmdb) + parametros, siNoExiste = emptyList()) { ListaTmdb.de(it, tipo, votosMinimos) }

    override suspend fun porImdb(imdb: String, tipo: Tipo): Int? =
        pedir("find/$imdb", mapOf("external_source" to "imdb_id")) { IdsTmdb.deFind(it, tipo) }

    override suspend fun imdb(tipo: Tipo, tmdbId: Int): String? = pedir("${tipo.tmdb}/$tmdbId/external_ids", emptyMap(), leer = IdsTmdb::imdbDe)

    private suspend fun <T> pedir(ruta: String, parametros: Map<String, String>, siNoExiste: T? = null, leer: (String) -> T?): T? = turnos.withPermit {
        val region = regionDeAhora()
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "$base/$ruta".toHttpUrl().newBuilder()
                    .apply { parametros.forEach { (k, v) -> addQueryParameter(k, v) } }
                    .addQueryParameter("api_key", apiKey)
                    .build()
                http.newCall(Request.Builder().url(url).tag(RegionContenido::class.java, region).build()).execute().use { r ->
                    val cuerpo = r.body?.string()
                    if (r.code == 404) siNoExiste else if (!r.isSuccessful || cuerpo == null) null else leer(cuerpo)
                }
            }.getOrNull()
        }
    }

    companion object {
        private const val HORAS_CACHE = 24

        fun deLaApp(base: OkHttpClient, cache: File, apiKey: String): ClienteTmdbInicio {
            val http = base.newBuilder()
                .cache(Cache(File(cache, "balootv_tmdb_inicio"), 10L * 1024 * 1024))
                .addNetworkInterceptor { cadena ->
                    cadena.proceed(cadena.request()).newBuilder()
                        .removeHeader("Pragma")
                        .header("Cache-Control", "public, max-age=${HORAS_CACHE * 3600}")
                        .build()
                }
                .callTimeout(8, TimeUnit.SECONDS)
                .build()
            return ClienteTmdbInicio(http, apiKey)
        }
    }
}
