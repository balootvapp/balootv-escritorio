package app.balootv.escritorio.trakt

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Lo que el programa lee de Trakt: solo los campos que usa (lo demás se ignora al leer).

@Serializable
data class TraktIds(
    val trakt: Int? = null,
    val tmdb: Int? = null,
    val imdb: String? = null,
    val slug: String? = null,
)

@Serializable
data class TraktPelicula(val title: String? = null, val year: Int? = null, val ids: TraktIds? = null)

@Serializable
data class TraktSerie(val title: String? = null, val year: Int? = null, val ids: TraktIds? = null, val status: String? = null)

@Serializable
data class TraktEpisodio(
    val season: Int? = null,
    val number: Int? = null,
    val title: String? = null,
    val ids: TraktIds? = null,
)

/** `sync/watched/movies|shows`. */
@Serializable
data class TraktVisto(
    @SerialName("last_watched_at") val lastWatchedAt: String? = null,
    val movie: TraktPelicula? = null,
    val show: TraktSerie? = null,
    /** Cuándo se puso a cero la serie: lo visto antes ya no cuenta. */
    @SerialName("reset_at") val resetAt: String? = null,
)

/** `users/hidden/{sección}`: una serie oculta. */
@Serializable
data class TraktOculta(val show: TraktSerie? = null)

/** Lo que contesta Trakt al ocultar o devolver series: las que no conoce. */
@Serializable
data class TraktOcultar(@SerialName("not_found") val noEstan: TraktNoEstan? = null)

@Serializable
data class TraktNoEstan(val shows: List<TraktOculta>? = null)

/** `{movies|shows}/watched/{weekly|monthly}`. */
@Serializable
data class TraktMasVisto(val movie: TraktPelicula? = null, val show: TraktSerie? = null)

@Serializable
data class TraktEpisodioProgreso(
    val number: Int? = null,
    val completed: Boolean? = null,
    @SerialName("last_watched_at") val lastWatchedAt: String? = null,
)

@Serializable
data class TraktTemporadaProgreso(val number: Int? = null, val episodes: List<TraktEpisodioProgreso>? = null)

/** `shows/{id}/progress/watched`. */
@Serializable
data class TraktProgreso(
    val aired: Int? = null,
    val completed: Int? = null,
    @SerialName("last_watched_at") val lastWatchedAt: String? = null,
    @SerialName("reset_at") val resetAt: String? = null,
    val seasons: List<TraktTemporadaProgreso>? = null,
    @SerialName("next_episode") val nextEpisode: TraktEpisodio? = null,
    @SerialName("last_episode") val lastEpisode: TraktEpisodio? = null,
)

/** `sync/playback`: lo empezado y sin terminar. */
@Serializable
data class TraktPlayback(
    val id: Long? = null,
    val progress: Double? = null,
    @SerialName("paused_at") val pausedAt: String? = null,
    val type: String? = null,
    val movie: TraktPelicula? = null,
    val episode: TraktEpisodio? = null,
    val show: TraktSerie? = null,
)

/** `shows/{id}/seasons?extended=episodes`: una temporada, con sus episodios. */
@Serializable
data class TraktTemporada(val number: Int? = null, val episodes: List<TraktEpisodio>? = null)

/** `sync/history`: una vez que se vio algo; [id] es el de esa vez. */
@Serializable
data class TraktVez(
    val id: Long? = null,
    @SerialName("watched_at") val watchedAt: String? = null,
    val movie: TraktPelicula? = null,
    val episode: TraktEpisodio? = null,
    val show: TraktSerie? = null,
)

/** Una lista propia del usuario (`users/me/lists`): su nombre, su id y cuántos títulos tiene. */
@Serializable
data class TraktListaPropia(
    val name: String? = null,
    @SerialName("item_count") val itemCount: Int? = null,
    val ids: TraktIds? = null,
)

/** `sync/watchlist` y los elementos de una lista propia. */
@Serializable
data class TraktApuntado(
    @SerialName("listed_at") val listedAt: String? = null,
    val type: String? = null,
    val movie: TraktPelicula? = null,
    val show: TraktSerie? = null,
)

@Serializable
data class TraktCodigoDispositivo(
    @SerialName("device_code") val deviceCode: String,
    @SerialName("user_code") val userCode: String,
    @SerialName("verification_url") val verificationUrl: String,
    @SerialName("expires_in") val expiresIn: Long,
    val interval: Int,
)

@Serializable
data class TraktToken(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("expires_in") val expiresIn: Long,
    @SerialName("created_at") val createdAt: Long,
) {
    override fun toString() = "TraktToken(…)"
}

@Serializable
data class TraktUsuario(val username: String? = null, val ids: TraktIds? = null)

@Serializable
data class TraktAjustes(val user: TraktUsuario? = null)

/** `sync/watched/shows?extended=full,progress`: lo emitido (sin especiales) y lo visto por temporadas. */
@Serializable
data class TraktSerieVista(val show: TraktSerieEmitida? = null, val seasons: List<TraktTemporadaVista>? = null)

@Serializable
data class TraktSerieEmitida(
    val title: String? = null,
    val ids: TraktIds? = null,
    @SerialName("aired_episodes") val airedEpisodes: Int? = null,
)

@Serializable
data class TraktTemporadaVista(val number: Int? = null, val episodes: List<TraktEpisodioVisto>? = null)

@Serializable
data class TraktEpisodioVisto(val number: Int? = null)

/** `sync/last_activities`: solo lo que dice si cambió lo visto. */
@Serializable
data class TraktActividades(val movies: TraktActividad? = null, val episodes: TraktActividad? = null)

@Serializable
data class TraktActividad(@SerialName("watched_at") val watchedAt: String? = null)
