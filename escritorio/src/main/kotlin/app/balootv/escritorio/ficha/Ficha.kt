package app.balootv.escritorio.ficha

import app.balootv.cerebro.catalogo.Papel
import app.balootv.cerebro.catalogo.Persona
import app.balootv.cerebro.catalogo.Reparto
import app.balootv.cerebro.catalogo.TipoFila
import app.balootv.cerebro.catalogo.nombreDeSaga
import app.balootv.cerebro.idioma.RegionContenido
import app.balootv.cerebro.idioma.RegionEnUso
import app.balootv.cerebro.idioma.TmdbDeLaRegion
import app.balootv.cerebro.idioma.regionDeAhora
import app.balootv.cerebro.inicio.PausaSuperada
import app.balootv.cerebro.inicio.TextoEstreno
import app.balootv.cerebro.reproduccion.Avance
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import app.balootv.escritorio.inicio.IMAGENES
import app.balootv.escritorio.modelo.Tarjeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import app.balootv.cerebro.catalogo.Titulo as TituloCatalogo

/** Una película de la saga, con si ya está vista (en Trakt o en este PC). */
data class ParteSaga(val tarjeta: Tarjeta, val estreno: LocalDate?, val vista: Boolean = false)

data class Saga(private val deTmdb: String?, val partes: List<ParteSaga>) {
    val nombre: String get() = nombreDeSaga(deTmdb)
}

/** Un episodio de TMDB en castellano. */
data class EpisodioTmdb(val numero: Int, val nombre: String?, val sinopsis: String?, val imagen: String?, val duracionMin: Int?)

/**
 * Un episodio como se enseña en la ficha: numerado como Cinemeta (la numeración de las fuentes y de la tele) y con el
 * nombre, la sinopsis y la imagen de TMDB en castellano cuando casan.
 */
data class EpisodioVista(
    val temporada: Int,
    val numero: Int,
    val nombre: String?,
    val sinopsis: String? = null,
    val imagen: String? = null,
    val duracionMin: Int? = null,
    val emision: Instant? = null,
) {
    val etiqueta: String get() = Frases.formatos.codigoEpisodio(temporada, numero)

    /** «Se estrena el 6 nov»; null si ya ha salido. */
    fun estreno(ahora: Instant): String? = TextoEstreno.de(emision, ahora, RegionEnUso.actual.zona)
}

/**
 * Lo que enseña la ficha de un título, de una sola petición a TMDB (`movie|tv/{id}` con palabras clave, recomendaciones,
 * traducciones, ids externos y logos). [temporadas]: cuántos episodios tiene cada temporada en TMDB, sin especiales.
 */
data class FichaCompleta(
    val tarjeta: Tarjeta,
    val tmdb: Int,
    val serie: Boolean,
    val imdb: String?,
    val tituloOriginal: String?,
    val tituloMx: String?,
    val anio: Int?,
    val duracionMin: Int?,
    val generos: List<String>,
    val anime: Boolean,
    val coleccion: Int?,
    val poscreditos: Escrito?,
    val parecidas: List<Tarjeta>,
    val temporadas: Map<Int, Int> = emptyMap(),
    /** «Dirección y reparto» con la regla de `:cerebro` (`Reparto`); vacía si no hay nadie que enseñar. */
    val reparto: List<Persona> = emptyList(),
    /** Faltó por red parte de lo de la región ([TmdbDeLaRegion]): sirve para enseñarla, no para recordarla. */
    val incompleta: Boolean = false,
) {
    /** «2022 · 2 h 18 min · Ciencia ficción, Acción» o «2022 · 2 temporadas · Drama» ([cuantas]: las que hay de verdad). */
    val linea: String get() = linea(null)

    fun linea(cuantas: Int?): String =
        listOfNotNull(
            anio?.toString(),
            if (serie) (cuantas ?: temporadas.size).takeIf { it > 0 }?.let(Frases.ficha::temporadas) else duracionMin?.let(::duracion),
            generos.take(3).joinToString(", ", transform = Frases.generos::de).ifBlank { null },
        ).joinToString(" · ")

    companion object {
        private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

        /** null si el cuerpo no es una ficha de TMDB. */
        fun de(cuerpo: String, serie: Boolean, region: RegionContenido = RegionContenido.CASTELLANO): FichaCompleta? {
            val d = runCatching { json.decodeFromString(DetalleTmdb.serializer(), cuerpo) }.getOrNull() ?: return null
            val id = d.id ?: return null
            val nombre = (if (serie) d.name else d.title)?.takeIf { it.isNotBlank() } ?: return null
            val original = (if (serie) d.originalName else d.originalTitle)?.takeIf { it.isNotBlank() && it != nombre }
            val fecha = if (serie) d.firstAirDate else d.releaseDate
            val anio = fecha?.take(4)?.toIntOrNull()
            val imdb = (d.externalIds?.imdb ?: d.imdbId)?.takeIf { it.startsWith("tt") }
            val mx = d.translations?.translations.orEmpty()
                .firstOrNull { it.pais == "MX" && it.idioma == "es" }?.data?.let { if (serie) it.name else it.title }
                ?.takeIf { it.isNotBlank() && (it != nombre || region != RegionContenido.CASTELLANO) }
            val generos = d.genres.orEmpty().mapNotNull { it.name }
            val palabras = (d.keywords?.keywords ?: d.keywords?.results).orEmpty()
            val logo = d.images?.logos.orEmpty().let { l ->
                (l.firstOrNull { it.idioma == "es" } ?: l.firstOrNull { it.idioma == "en" } ?: l.firstOrNull { it.idioma == null })?.ruta
            }
            val tarjeta = Tarjeta(
                id = "tmdb:$id", serie = serie, nombre = nombre,
                cartel = imagen("w342", d.posterPath), fondo = imagen("w1280", d.backdropPath), logo = imagen("w500", logo),
                sinopsis = d.overview?.takeIf { it.isNotBlank() }, detalle = anio?.toString(), generos = generos,
                idiomaOriginal = d.originalLanguage, imdb = imdb,
            )
            return FichaCompleta(
                tarjeta = tarjeta, tmdb = id, serie = serie, imdb = imdb, tituloOriginal = original, tituloMx = mx, anio = anio,
                duracionMin = if (serie) d.episodeRunTime?.firstOrNull() else d.runtime?.takeIf { it > 0 },
                generos = generos,
                anime = d.originalLanguage == "ja" && d.genres.orEmpty().any { it.id == ANIMACION },
                coleccion = d.belongsToCollection?.id,
                poscreditos = if (serie) null else poscreditos(palabras),
                parecidas = d.recommendations?.results.orEmpty().mapNotNull { tarjetaDe(it, serie) }.take(20),
                temporadas = d.seasons.orEmpty().mapNotNull { t ->
                    val n = t.numero?.takeIf { it > 0 } ?: return@mapNotNull null
                    n to (t.episodios?.takeIf { it > 0 } ?: return@mapNotNull null)
                }.toMap(),
                reparto = Reparto.deFicha(cuerpo, if (serie) TipoFila.SERIE else TipoFila.PELICULA).orEmpty(),
                incompleta = aMedias(cuerpo),
            )
        }

        /**
         * La saga de una colección de TMDB: las partes ya estrenadas ([hoy] incluido; sin fecha, fuera), por estreno; con
         * menos de dos, no hay saga. [vistas]: ids de TMDB vistos.
         */
        fun saga(cuerpo: String, hoy: LocalDate, vistas: Set<Int> = emptySet()): Saga? {
            val c = runCatching { json.decodeFromString(ColeccionTmdb.serializer(), cuerpo) }.getOrNull() ?: return null
            val partes = c.parts.orEmpty().mapNotNull { p ->
                val estreno = p.releaseDate?.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return@mapNotNull null
                if (estreno.isAfter(hoy)) return@mapNotNull null
                val t = tarjetaDe(p, serie = false, conCartel = false) ?: return@mapNotNull null
                ParteSaga(t, estreno, p.id in vistas)
            }.sortedWith(compareBy({ it.estreno }, { it.tarjeta.id }))
            if (partes.size < 2) return null
            return Saga(c.name, partes)
        }

        /** Una temporada de TMDB por número de episodio. */
        fun temporada(cuerpo: String): Map<Int, EpisodioTmdb> =
            runCatching { json.decodeFromString(TemporadaTmdb.serializer(), cuerpo) }.getOrNull()?.episodes.orEmpty()
                .mapNotNull { e ->
                    val n = e.episodeNumber ?: return@mapNotNull null
                    n to EpisodioTmdb(n, e.name?.takeIf { it.isNotBlank() }, e.overview?.trim()?.takeIf { it.isNotEmpty() }, imagen("w300", e.stillPath), e.runtime)
                }.toMap()

        /** Escena durante o después de los créditos, si TMDB lo sabe (C6, como la tele y el móvil). Solo en positivo. */
        fun poscreditos(palabras: List<PalabraClave>): Escrito? {
            val durante = palabras.any { it.id == DURANTE || it.name == "duringcreditsstinger" }
            val despues = palabras.any { it.id == DESPUES || it.name == "aftercreditsstinger" }
            return when {
                durante && despues -> Escrito { Frases.ficha.escenasDuranteYDespues }
                despues -> Escrito { Frases.ficha.escenaPoscreditos }
                durante -> Escrito { Frases.ficha.escenaDurante }
                else -> null
            }
        }

        /** Si a la respuesta le ha faltado algo por red. */
        fun aMedias(cuerpo: String): Boolean = "\"${TmdbDeLaRegion.INCOMPLETA}\"" in cuerpo

        fun duracion(min: Int): String = Frases.formatos.duracion(min)

        private fun tarjetaDe(r: ResultadoTmdb, serie: Boolean, conCartel: Boolean = true): Tarjeta? {
            val id = r.id ?: return null
            val esSerie = when (r.mediaType) { "tv" -> true; "movie" -> false; else -> serie }
            val nombre = (if (esSerie) r.name else r.title)?.takeIf { it.isNotBlank() } ?: return null
            val anio = (if (esSerie) r.firstAirDate else r.releaseDate)?.take(4)?.toIntOrNull()
            return Tarjeta(
                id = "tmdb:$id", serie = esSerie, nombre = nombre, cartel = imagen("w342", r.posterPath),
                fondo = imagen("w1280", r.backdropPath), sinopsis = r.overview?.takeIf { it.isNotBlank() }, detalle = anio?.toString(),
                idiomaOriginal = r.originalLanguage,
            ).takeIf { !conCartel || it.cartel != null }
        }

        private fun imagen(tamano: String, ruta: String?) = ruta?.takeIf { it.isNotBlank() }?.let { "$IMAGENES/$tamano$it" }

        private const val ANIMACION = 16
        private const val DESPUES = 179430
        private const val DURANTE = 179431
    }
}

/**
 * El episodio que toca en una serie: el pedido (desde Seguir viendo o Temporada nueva), si ya ha salido; si no, el que está a medias;
 * si no, el siguiente ya emitido al último visto; si no hay nada visto (o está todo visto), el primero. Los especiales (temporada 0)
 * no siguen un orden: solo se ponen si se piden, si están a medias o si no hay otra cosa.
 */
object Toca {
    /**
     * De los empezados ([progresos], en %), el último que se dejó a medias. [cuando], de cada uno. Uno apenas abierto no cuenta, ni
     * los que se dejaron antes de ver ese mismo u otro posterior ([PausaSuperada]), según [vistoEn], lo visto con su fecha.
     */
    fun aMedias(progresos: Map<Pair<Int, Int>, Double>, cuando: (Pair<Int, Int>) -> Long, vistoEn: Map<Pair<Int, Int>, Instant> = emptyMap()): Pair<Int, Int>? {
        val decide = PausaSuperada.elQueDecide(vistoEn)
        return progresos.filterValues(Avance::aMedias).keys
            .filterNot { decide != null && PausaSuperada.es(it, Instant.ofEpochMilli(cuando(it)), decide.key, decide.value) }
            .maxByOrNull(cuando)
    }

    fun episodio(
        lista: List<EpisodioVista>,
        vistos: Set<Pair<Int, Int>>,
        aMedias: Pair<Int, Int>?,
        pedido: Pair<Int, Int>?,
        ahora: Instant,
    ): EpisodioVista? {
        fun buscar(p: Pair<Int, Int>?) = p?.let { (t, n) -> lista.firstOrNull { it.temporada == t && it.numero == n } }
        fun emitido(e: EpisodioVista) = e.emision == null || !e.emision.isAfter(ahora)
        buscar(pedido)?.takeIf(::emitido)?.let { return it }
        buscar(aMedias)?.let { return it }
        val normales = sinEspeciales(lista)
        val ultimo = normales.indexOfLast { (it.temporada to it.numero) in vistos }
        if (ultimo >= 0) {
            val despues = normales.drop(ultimo + 1)
            despues.firstOrNull(::emitido)?.let { return it }
            // Al día con una serie que sigue: el último visto (no el primero de la serie), hasta que salga el siguiente.
            if (despues.isNotEmpty()) return normales[ultimo]
        }
        return normales.firstOrNull(::emitido) ?: normales.firstOrNull()
    }

    private fun sinEspeciales(lista: List<EpisodioVista>) = lista.filter { it.temporada > 0 }.ifEmpty { lista }

    /** El de después de [e], si ya se ha emitido. */
    fun despues(todos: List<EpisodioVista>, e: EpisodioVista, ahora: Instant): EpisodioVista? {
        val lista = sinEspeciales(todos)
        val i = lista.indexOfFirst { it.temporada == e.temporada && it.numero == e.numero }
        if (i < 0) return null
        return lista.getOrNull(i + 1)?.takeIf { it.emision == null || !it.emision.isAfter(ahora) }
    }
}

/**
 * Las peticiones a TMDB de la ficha, en el idioma de la región, recordadas para cada una mientras el programa está abierto. Nunca lanza: si
 * falla, null. Lo que llega a medias por la red se enseña, pero no se recuerda.
 */
class ClienteFicha(
    http: OkHttpClient,
    private val apiKey: String,
    private val base: String = "https://api.themoviedb.org/3",
) {
    private val http = http.newBuilder().addInterceptor(TmdbDeLaRegion()).build()
    private val fichas = ConcurrentHashMap<String, FichaCompleta>()
    private val temporadas = ConcurrentHashMap<String, Map<Int, EpisodioTmdb>>()
    private val colecciones = ConcurrentHashMap<String, String>()

    suspend fun ficha(serie: Boolean, tmdb: Int): FichaCompleta? {
        val region = regionDeAhora()
        val clave = "$serie:$tmdb${region.enClave}"
        fichas[clave]?.let { return it }
        val cuerpo = pedir(
            "${if (serie) "tv" else "movie"}/$tmdb",
            mapOf(
                "language" to region.idiomaTmdb,
                "append_to_response" to "keywords,recommendations,translations,external_ids,images,${Reparto.anexo(if (serie) TipoFila.SERIE else TipoFila.PELICULA)}",
                "include_image_language" to "es,en,null",
            ),
            region,
        ) ?: return null
        return FichaCompleta.de(cuerpo, serie, region)?.also { if (!it.incompleta) fichas[clave] = it }
    }

    suspend fun saga(coleccion: Int, hoy: LocalDate, vistas: Set<Int>): Saga? {
        val region = regionDeAhora()
        val clave = "$coleccion${region.enClave}"
        val cuerpo = colecciones[clave] ?: pedir("collection/$coleccion", mapOf("language" to region.idiomaTmdb), region)
            ?.also { if (!FichaCompleta.aMedias(it)) colecciones[clave] = it } ?: return null
        return FichaCompleta.saga(cuerpo, hoy, vistas)
    }

    /** Las películas y series de una persona de «Dirección y reparto», solo al abrir su pantalla; null si falla. */
    suspend fun filmografia(persona: Int, papel: Papel): List<Tarjeta>? {
        val region = regionDeAhora()
        val cuerpo = pedir("person/$persona/combined_credits", mapOf("language" to region.idiomaTmdb, "include_adult" to "false"), region) ?: return null
        return Reparto.filmografia(cuerpo, papel)?.map(::tarjetaDeCatalogo)
    }

    suspend fun temporada(tmdb: Int, temporada: Int): Map<Int, EpisodioTmdb>? {
        val region = regionDeAhora()
        val clave = "$tmdb:$temporada${region.enClave}"
        temporadas[clave]?.let { return it }
        val cuerpo = pedir("tv/$tmdb/season/$temporada", mapOf("language" to region.idiomaTmdb), region) ?: return null
        return FichaCompleta.temporada(cuerpo).takeIf { it.isNotEmpty() }?.also { if (!FichaCompleta.aMedias(cuerpo)) temporadas[clave] = it }
    }

    private suspend fun pedir(ruta: String, parametros: Map<String, String>, region: RegionContenido): String? = withContext(Dispatchers.IO) {
        runCatching {
            val url = "$base/$ruta".toHttpUrl().newBuilder().apply {
                parametros.forEach { (k, v) -> addQueryParameter(k, v) }
                addQueryParameter("api_key", apiKey)
            }.build()
            http.newCall(Request.Builder().url(url).tag(RegionContenido::class.java, region).build()).execute().use { r -> r.body?.string()?.takeIf { r.isSuccessful } }
        }.getOrNull()
    }
}

/** Un título de `:cerebro` como tarjeta del programa (cartel w342 y fondo w1280, como la ficha). */
fun tarjetaDeCatalogo(t: TituloCatalogo): Tarjeta {
    val serie = t.tipo == TipoFila.SERIE
    val anio = t.fecha?.take(4)?.toIntOrNull()
    return Tarjeta(
        id = "tmdb:${t.tmdbId}", serie = serie, nombre = t.nombre,
        cartel = t.poster?.let { "$IMAGENES/w342$it" }, fondo = t.fondo?.let { "$IMAGENES/w1280$it" },
        sinopsis = t.sinopsis, detalle = anio?.toString(), idiomaOriginal = t.idiomaOriginal,
    )
}

@Serializable
data class PalabraClave(val id: Int? = null, val name: String? = null)

@Serializable
private data class DetalleTmdb(
    val id: Int? = null,
    val title: String? = null,
    val name: String? = null,
    @SerialName("original_title") val originalTitle: String? = null,
    @SerialName("original_name") val originalName: String? = null,
    @SerialName("original_language") val originalLanguage: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    val overview: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    val runtime: Int? = null,
    @SerialName("episode_run_time") val episodeRunTime: List<Int>? = null,
    @SerialName("imdb_id") val imdbId: String? = null,
    val genres: List<GeneroTmdb>? = null,
    @SerialName("belongs_to_collection") val belongsToCollection: ColeccionRef? = null,
    val keywords: PalabrasTmdb? = null,
    val recommendations: ResultadosTmdb? = null,
    val translations: TraduccionesTmdb? = null,
    @SerialName("external_ids") val externalIds: IdsTmdb? = null,
    val images: ImagenesTmdb? = null,
    val seasons: List<TemporadaRef>? = null,
)

@Serializable private data class GeneroTmdb(val id: Int? = null, val name: String? = null)
@Serializable private data class ColeccionRef(val id: Int? = null)
@Serializable private data class PalabrasTmdb(val keywords: List<PalabraClave>? = null, val results: List<PalabraClave>? = null)
@Serializable private data class ResultadosTmdb(val results: List<ResultadoTmdb>? = null)
@Serializable private data class TraduccionesTmdb(val translations: List<TraduccionTmdb>? = null)
@Serializable private data class TraduccionTmdb(
    @SerialName("iso_3166_1") val pais: String? = null,
    @SerialName("iso_639_1") val idioma: String? = null,
    val data: DatosTraduccion? = null,
)
@Serializable private data class DatosTraduccion(val title: String? = null, val name: String? = null)
@Serializable private data class IdsTmdb(@SerialName("imdb_id") val imdb: String? = null)
@Serializable private data class ImagenesTmdb(val logos: List<LogoTmdb>? = null)
@Serializable private data class LogoTmdb(@SerialName("file_path") val ruta: String? = null, @SerialName("iso_639_1") val idioma: String? = null)
@Serializable private data class TemporadaRef(
    @SerialName("season_number") val numero: Int? = null,
    @SerialName("episode_count") val episodios: Int? = null,
)

@Serializable
private data class ResultadoTmdb(
    val id: Int? = null,
    val title: String? = null,
    val name: String? = null,
    @SerialName("media_type") val mediaType: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    val overview: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    @SerialName("original_language") val originalLanguage: String? = null,
)

@Serializable private data class ColeccionTmdb(val name: String? = null, val parts: List<ResultadoTmdb>? = null)

@Serializable private data class TemporadaTmdb(val episodes: List<EpisodioTmdbJson>? = null)
@Serializable private data class EpisodioTmdbJson(
    @SerialName("episode_number") val episodeNumber: Int? = null,
    val name: String? = null,
    val overview: String? = null,
    @SerialName("still_path") val stillPath: String? = null,
    val runtime: Int? = null,
)
