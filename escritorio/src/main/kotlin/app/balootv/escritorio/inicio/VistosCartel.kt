package app.balootv.escritorio.inicio

import app.balootv.cerebro.simkl.MedioSimkl
import app.balootv.cerebro.simkl.TituloSimkl
import app.balootv.escritorio.datos.FicheroJson
import app.balootv.escritorio.trakt.TraktSerieVista
import app.balootv.escritorio.trakt.TraktVisto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import java.io.File
import java.time.Duration
import java.time.Instant

/** Lo visto de la cuenta como se guarda (`vistos-cuenta.json`): las claves, de qué cuenta y su última actividad. */
@Serializable
data class VistosGuardados(
    val claves: Set<String> = emptySet(),
    val marca: String? = null,
    val cuenta: String? = null,
    val guardadoEnMs: Long = 0,
)

/**
 * Qué títulos están vistos, para la marca de los carteles (como la tele y el móvil): películas vistas y
 * series vistas enteras. Con cuenta, lo de la cuenta (Trakt: todos los episodios emitidos vistos; SIMKL: «Completed»)
 * y solo eso (lo desmarcado en la cuenta deja de salir aquí); sin cuenta, las películas vistas en este PC (una serie vista
 * aquí no se sabe si está entera). Las claves son las de [EnTuLista] (por TMDB y por IMDb), y cada cartel pregunta con
 * [EnTuLista.contiene]: nunca una petición por cartel.
 *
 * [refrescar] pregunta antes a la cuenta si lo visto cambió (una petición) y solo entonces lo baja entero; una vez al
 * día se baja igual (una serie con un episodio nuevo deja de estar vista sin que la cuenta cambie).
 */
class VistosCartel(
    carpeta: File,
    private val cuenta: () -> Cuenta?,
    private val locales: () -> List<RegistroVisto>,
    private val ahora: () -> Instant = Instant::now,
) {
    /** La cuenta vinculada, con lo que hace falta para leer lo visto. */
    sealed interface Cuenta {
        val id: String

        class Trakt(
            override val id: String,
            val marca: suspend () -> String?,
            val peliculas: suspend () -> List<TraktVisto>?,
            val series: suspend () -> List<TraktSerieVista>?,
        ) : Cuenta

        /** [completados]: la marca nueva y lo completado, o lo completado null si no cambió; todo null si no contesta. */
        class Simkl(override val id: String, val completados: suspend (String?) -> Pair<String, List<TituloSimkl>?>?) : Cuenta
    }

    private val fichero = FicheroJson(File(carpeta, "vistos-cuenta.json"), VistosGuardados.serializer()) { VistosGuardados() }
    private val cerrojo = Mutex()
    private val _claves = MutableStateFlow(calcular())

    /** Las claves vistas de ahora. */
    val claves: StateFlow<Set<String>> = _claves.asStateFlow()

    /** Vuelve a leer lo guardado y, sin cuenta, lo visto en este PC, sin pedir nada. */
    fun recalcular() {
        _claves.value = calcular()
    }

    /** Se ha quitado algo de lo visto de la cuenta: la próxima vez se baja entero aunque ella no diga que ha cambiado. */
    fun caducar() {
        fichero.cambiar { it.copy(marca = null) }
    }

    /** Sin red o si la cuenta no contesta, se queda lo de antes. */
    suspend fun refrescar() = cerrojo.withLock {
        val c = cuenta() ?: return@withLock recalcular()
        val guardado = fichero.leer().takeIf { it.cuenta == c.id }
        val reciente = guardado != null && Duration.between(Instant.ofEpochMilli(guardado.guardadoEnMs), ahora()) < Duration.ofDays(1)
        val anterior = guardado?.marca?.takeIf { reciente }
        val nuevo: VistosGuardados? = when (c) {
            is Cuenta.Trakt -> {
                val marca = c.marca() ?: return@withLock recalcular()
                if (marca == anterior) null else {
                    val peliculas = c.peliculas() ?: return@withLock recalcular()
                    val series = c.series() ?: return@withLock recalcular()
                    VistosGuardados(deTrakt(peliculas, series), marca, c.id)
                }
            }
            is Cuenta.Simkl -> {
                val (marca, titulos) = c.completados(anterior) ?: return@withLock recalcular()
                titulos?.let { VistosGuardados(deSimkl(it), marca, c.id) }
            }
        }
        if (nuevo != null) fichero.cambiar { nuevo.copy(guardadoEnMs = ahora().toEpochMilli()) }
        recalcular()
    }

    private fun calcular(): Set<String> {
        // Con cuenta manda la cuenta: una película desmarcada en Trakt o SIMKL deja de salir vista también aquí.
        val c = cuenta() ?: return peliculasLocales(locales())
        return fichero.leer().takeIf { g -> g.cuenta == c.id }?.claves.orEmpty()
    }

    companion object {
        /** Una serie está vista entera cuando se han visto todos sus episodios emitidos (sin especiales), como la tele. */
        fun serieEntera(emitidos: Int?, vistos: Collection<Pair<Int, Int>>): Boolean {
            if (emitidos == null || emitidos <= 0) return false
            return vistos.filterTo(HashSet()) { it.first > 0 }.size >= emitidos
        }

        fun deTrakt(peliculas: List<TraktVisto>, series: List<TraktSerieVista>): Set<String> {
            val p = peliculas.flatMap { v -> claves(false, v.movie?.ids?.tmdb, v.movie?.ids?.imdb) }
            val s = series.filter { v ->
                val episodios = v.seasons.orEmpty().flatMap { t -> t.episodes.orEmpty().mapNotNull { e -> (t.number ?: return@mapNotNull null) to (e.number ?: return@mapNotNull null) } }
                serieEntera(v.show?.airedEpisodes, episodios)
            }.flatMap { v -> claves(true, v.show?.ids?.tmdb, v.show?.ids?.imdb) }
            return (p + s).toSet()
        }

        fun deSimkl(titulos: List<TituloSimkl>): Set<String> =
            titulos.flatMapTo(HashSet()) { claves(it.medio != MedioSimkl.PELICULA, it.tmdb, it.imdb) }

        /** Las películas vistas enteras en este PC. */
        fun peliculasLocales(locales: List<RegistroVisto>): Set<String> =
            locales.filter { !it.serie }.flatMapTo(HashSet()) { claves(false, it.tmdb, it.imdb) }

        private fun claves(serie: Boolean, tmdb: Int?, imdb: String?): List<String> =
            listOfNotNull(tmdb?.let { "tmdb:$it" }, imdb?.takeIf { it.isNotBlank() }).map { EnTuLista.clave(serie, it) }
    }
}
