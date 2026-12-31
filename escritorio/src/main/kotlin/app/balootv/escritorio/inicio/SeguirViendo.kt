package app.balootv.escritorio.inicio

import app.balootv.cerebro.textos.Frases
import app.balootv.escritorio.datos.Punto
import app.balootv.escritorio.datos.PuntosLocales
import app.balootv.escritorio.episodios.ClienteCinemeta
import app.balootv.escritorio.episodios.EpisodioCinemeta
import app.balootv.escritorio.trakt.RepositorioTrakt
import app.balootv.escritorio.trakt.TraktPlayback
import app.balootv.escritorio.trakt.TraktVisto
import app.balootv.cerebro.inicio.LoVisto
import app.balootv.cerebro.inicio.PausaSuperada
import app.balootv.cerebro.reproduccion.Avance
import app.balootv.cerebro.simkl.MedioSimkl
import app.balootv.cerebro.simkl.PausadoSimkl
import app.balootv.escritorio.simkl.EpisodioEnSimkl
import app.balootv.escritorio.simkl.HistorialEnSimkl
import app.balootv.escritorio.simkl.HistorialSimkl
import app.balootv.escritorio.simkl.RepositorioSimkl
import app.balootv.escritorio.simkl.VistoEnSimkl
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.time.Duration
import java.time.Instant

/**
 * Una tarjeta de Seguir viendo: una película o un episodio empezado ([progreso] > 0) o el siguiente episodio de una
 * serie que se está viendo ([progreso] 0). [cuando]: lo que la ordena, lo último primero.
 */
data class EnSeguir(
    val serie: Boolean,
    val tmdb: Int?,
    val imdb: String?,
    val nombre: String,
    val temporada: Int? = null,
    val episodio: Int? = null,
    val tituloEpisodio: String? = null,
    val progreso: Double = 0.0,
    val cuando: Instant,
) {
    val id: String get() = tmdb?.let { "tmdb:$it" } ?: imdb.orEmpty()
    val clave: String get() = "${if (serie) "S" else "P"}:$id"

    /** «T2 · E3» en las series; nada en las películas. */
    val detalle: String? get() = if (temporada != null && episodio != null) Frases.formatos.codigoEpisodio(temporada, episodio) else null
}

/**
 * Seguir viendo, como la tele: lo empezado y sin terminar (entre el 2 % y el 90 %) y el siguiente episodio de las series
 * vistas en los últimos [DIAS] días, ya emitido. Con Trakt, de `sync/playback` y `progress/watched` (más lo de este PC,
 * por si aún no ha subido); con SIMKL, lo empezado de su `sync/playback` y lo de este PC, y el siguiente episodio de lo
 * visto en la cuenta y en este PC (como el móvil); sin cuenta, de los puntos y lo visto en este PC. El
 * siguiente, con la lista de episodios de Cinemeta. Con SIMKL manda además el estado de cada serie: la que se está
 * viendo sale siempre, sin caducar, y la aparcada (en pausa, abandonada o pendiente) no sale, salvo por lo que se haya
 * visto o pausado en este PC después de lo último que SIMKL sabe de ella.
 */
object SeguirViendo {
    const val DIAS = 60L
    const val MAXIMO = 20

    /** Lo empezado de [playback] y de [puntos] (clave → punto), sin repetir: si está en los dos, el más reciente. */
    fun empezados(playback: List<TraktPlayback>, puntos: Map<String, Punto>): List<EnSeguir> = juntarEmpezados(deTrakt(playback), puntos)

    /**
     * Lo empezado en SIMKL y en [puntos], sin repetir: si está en los dos, el más reciente. De una serie de las
     * [aparcadas] no sale la pausa de la cuenta, y la de este PC solo si es posterior a lo último que sabe la cuenta.
     */
    fun empezadosSimkl(pausados: List<PausadoSimkl>, puntos: Map<String, Punto>, aparcadas: LoVisto.Aparcadas = LoVisto.Aparcadas.NINGUNA): List<EnSeguir> =
        juntarEmpezados(deSimkl(pausados).filterNot { it.serie && aparcadas.oculta(it.tmdb, it.imdb) }, puntos) {
            it.serie && aparcadas.oculta(it.tmdb, it.imdb, it.cuando)
        }

    private fun deSimkl(pausados: List<PausadoSimkl>): List<EnSeguir> = pausados.mapNotNull { p ->
        val progreso = p.progreso.takeIf(Avance::aMedias) ?: return@mapNotNull null
        val t = p.titulo
        val cuando = p.pausadoEn ?: Instant.EPOCH
        when {
            t.medio == MedioSimkl.PELICULA -> EnSeguir(false, t.tmdb, t.imdb, t.titulo.orEmpty(), progreso = progreso, cuando = cuando)
            p.episodio != null -> EnSeguir(true, t.tmdb, t.imdb, t.titulo.orEmpty(), p.episodio!!.temporada, p.episodio!!.numero, null, progreso, cuando)
            else -> null
        }
    }

    private fun juntarEmpezados(remotos: List<EnSeguir>, puntos: Map<String, Punto>, fuera: (EnSeguir) -> Boolean = { false }): List<EnSeguir> {
        val dePc = puntos.mapNotNull { (clave, p) -> dePunto(clave, p) }.filterNot(fuera)
        return (remotos + dePc).filter { it.id.isNotEmpty() }
            .groupBy { it.clave }.values.map { mismos -> mismos.maxBy { it.cuando } }
    }

    private fun deTrakt(playback: List<TraktPlayback>): List<EnSeguir> =
        playback.mapNotNull { p ->
            val progreso = p.progress?.takeIf(Avance::aMedias) ?: return@mapNotNull null
            val cuando = p.pausedAt?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: Instant.EPOCH
            when {
                p.movie != null -> EnSeguir(false, p.movie.ids?.tmdb, p.movie.ids?.imdb, p.movie.title.orEmpty(), progreso = progreso, cuando = cuando)
                p.show != null && p.episode != null -> EnSeguir(
                    true, p.show.ids?.tmdb, p.show.ids?.imdb, p.show.title.orEmpty(), p.episode.season, p.episode.number, p.episode.title,
                    progreso, cuando,
                )
                else -> null
            }
        }

    /** Un punto de `puntos.json` (`tmdb:peli` o `tmdb:serie:T:E`) como tarjeta; sin nombre (de antes), nada. */
    fun dePunto(clave: String, p: Punto): EnSeguir? {
        if (!Avance.aMedias(p.progreso)) return null
        val partes = clave.split(':')
        val tmdb = partes.getOrNull(0)?.toIntOrNull() ?: return null
        val nombre = p.nombre ?: return null
        val cuando = Instant.ofEpochMilli(p.enMs)
        return when (partes.getOrNull(1)) {
            "peli" -> EnSeguir(false, tmdb, p.imdb, nombre, progreso = p.progreso, cuando = cuando)
            "serie" -> EnSeguir(true, tmdb, p.imdb, nombre, partes.getOrNull(2)?.toIntOrNull(), partes.getOrNull(3)?.toIntOrNull(), p.tituloEpisodio, p.progreso, cuando)
            else -> null
        }
    }

    /**
     * Junta lo empezado y los siguientes episodios: de cada serie, solo una tarjeta (la más reciente), y lo empezado
     * manda sobre el siguiente del mismo episodio, salvo que se dejara antes de ver ese mismo u otro posterior ([PausaSuperada],
     * según [vistos], de donde salen los siguientes). Lo último primero, como mucho [MAXIMO].
     */
    fun juntar(empezados: List<EnSeguir>, siguientes: List<EnSeguir>, vistos: List<RegistroVisto> = emptyList()): List<EnSeguir> =
        (empezados.filterNot { e -> vistos.any { superada(e, it) } } + siguientes)
            .sortedWith(compareByDescending<EnSeguir> { it.progreso > 0 }.thenByDescending { it.cuando })
            .distinctBy { if (it.serie) "S:${it.id}" else it.clave }
            .sortedByDescending { it.cuando }
            .take(MAXIMO)

    private fun superada(e: EnSeguir, visto: RegistroVisto): Boolean =
        e.serie && visto.serie && (e.tmdb?.let { it == visto.tmdb } ?: (e.imdb != null && e.imdb == visto.imdb)) &&
            PausaSuperada.es(
                (e.temporada ?: return false) to (e.episodio ?: return false), e.cuando,
                (visto.temporada ?: return false) to (visto.episodio ?: return false), Instant.ofEpochMilli(visto.vistoEnMs),
            )

    /**
     * De cada serie de [registros] vista desde [desde] y con IMDb (para Cinemeta), lo más avanzado (C8); la vista más
     * recientemente primero, como mucho [MAXIMO]. Las de [sinCaducar] (id de TMDB) cuentan aunque se vieran antes.
     */
    fun ultimosPorSerie(registros: List<RegistroVisto>, desde: Instant, sinCaducar: Set<Int> = emptySet()): List<RegistroVisto> = registros
        .filter { it.serie && it.imdb != null && (it.tmdb in sinCaducar || Instant.ofEpochMilli(it.vistoEnMs).isAfter(desde)) }
        .groupBy { it.tmdb }.values
        .map { eps -> eps.maxWith(compareBy({ it.temporada ?: 0 }, { it.episodio ?: 0 })) }
        .sortedByDescending { it.vistoEnMs }
        .take(MAXIMO)

    /** Sin Trakt: el episodio que va después del último visto de cada serie de [vistos], si ya se ha emitido. */
    fun siguienteLocal(serie: RegistroVisto, episodios: List<EpisodioCinemeta>, ahora: Instant): EnSeguir? {
        val t = serie.temporada ?: return null
        val e = serie.episodio ?: return null
        val s = ClienteCinemeta.siguiente(episodios, t, e, ahora) ?: return null
        return EnSeguir(true, serie.tmdb, serie.imdb, serie.nombre, s.temporada, s.numero, s.nombre, 0.0, Instant.ofEpochMilli(serie.vistoEnMs))
    }
}

/** Lee Seguir viendo de Trakt, de SIMKL o de este PC. */
class RepositorioSeguir(
    private val trakt: RepositorioTrakt,
    private val puntos: PuntosLocales,
    private val vistos: VistosLocales,
    private val cinemeta: ClienteCinemeta,
    private val simkl: RepositorioSimkl? = null,
    /** Lo quitado a mano desde el menú del cartel: no sale hasta que haya algo más reciente. */
    private val quitados: QuitadosSeguir? = null,
    /** Con SIMKL, lo visto en la cuenta, de donde sale el siguiente episodio de cada serie. */
    private val historial: HistorialSimkl? = null,
    /** Con SIMKL, para pasar a TMDB lo que la cuenta da solo con IMDb (y al revés, para la lista de Cinemeta). */
    private val fichas: FuenteFichas? = null,
    private val ahora: () -> Instant = Instant::now,
) {
    suspend fun cargar(): List<EnSeguir> = todo().let { quitados?.filtrar(it) ?: it }

    private suspend fun todo(): List<EnSeguir> = coroutineScope {
        val desde = ahora().minus(Duration.ofDays(SeguirViendo.DIAS))
        if (!trakt.conCuenta && simkl?.conCuenta == true) return@coroutineScope conSimkl(simkl, desde)
        if (trakt.conCuenta) {
            val playback = async { trakt.playback().orEmpty() }
            val series = async { trakt.vistos(series = true).orEmpty() }
            val siguientes = series.await()
                .filter { v -> v.lastWatchedAt?.let { runCatching { Instant.parse(it) }.getOrNull() }?.isAfter(desde) == true }
                .sortedByDescending { it.lastWatchedAt }
                .take(SeguirViendo.MAXIMO)
                .map { v -> async { siguienteTrakt(v) } }
                .awaitAll().filterNotNull()
            SeguirViendo.juntar(SeguirViendo.empezados(playback.await(), puntos.todos()), siguientes.mapNotNull { it.first }, siguientes.mapNotNull { it.second })
        } else {
            // Sin cuenta: lo empezado y el siguiente episodio, de lo visto en este PC.
            val ultimos = SeguirViendo.ultimosPorSerie(vistos.todos(), desde)
            SeguirViendo.juntar(SeguirViendo.empezados(emptyList(), puntos.todos()), siguientes(ultimos), ultimos)
        }
    }

    /**
     * Con SIMKL, como el móvil: lo empezado de su `sync/playback` (lo que solo trae IMDb se pasa a TMDB; si TMDB no lo
     * tiene, fuera) y el siguiente de cada serie de lo visto en la cuenta ([HistorialSimkl]) y en este PC, por si aún no
     * ha subido. De una serie manda lo que sigue a medias; uno casi terminado no cuenta y sale su siguiente. La serie
     * que SIMKL tiene como viéndose da su siguiente aunque se viera hace más de [SeguirViendo.DIAS] días; la aparcada no
     * sale, ni por una pausa de la cuenta: solo por lo visto o pausado en este PC después de lo último que sabe SIMKL.
     */
    private suspend fun conSimkl(simkl: RepositorioSimkl, desde: Instant): List<EnSeguir> = coroutineScope {
        val pausados = async { conTmdb(simkl.pausados().orEmpty()) }
        val enLaCuenta = historial?.actual()?.vistos.orEmpty()
        val aparcadas = LoVisto.aparcadas(enLaCuenta)
        val deLaCuenta = HistorialEnSimkl.vistoHasta(enLaCuenta, ahora())
            .take(SeguirViendo.MAXIMO)
            .map { (v, ep) -> async { registro(v, ep)?.let { it to (v.estado == LoVisto.VIENDO) } } }
            .awaitAll().filterNotNull()
        val viendose = deLaCuenta.filter { it.second }.mapTo(HashSet()) { it.first.tmdb }
        val dePc = vistos.todos().filterNot { it.serie && aparcadas.oculta(it.tmdb, it.imdb, Instant.ofEpochMilli(it.vistoEnMs)) }
        val ultimos = SeguirViendo.ultimosPorSerie(deLaCuenta.map { it.first } + dePc, desde, viendose)
        SeguirViendo.juntar(SeguirViendo.empezadosSimkl(pausados.await(), puntos.todos(), aparcadas), siguientes(ultimos), ultimos)
    }

    /** El siguiente de cada serie de [ultimos] ([SeguirViendo.ultimosPorSerie]), con la lista de Cinemeta. */
    private suspend fun siguientes(ultimos: List<RegistroVisto>): List<EnSeguir> = coroutineScope {
        ultimos
            .map { r -> async { cinemeta.episodios(r.imdb!!)?.let { SeguirViendo.siguienteLocal(r, it, ahora()) } } }
            .awaitAll().filterNotNull()
    }

    /** Las pausas que SIMKL da solo con IMDb, con su id de TMDB (como la tele y el móvil); sin él, fuera. */
    private suspend fun conTmdb(pausados: List<PausadoSimkl>): List<PausadoSimkl> = coroutineScope {
        val porImdb = pausados.filter { it.titulo.tmdb == null }.mapNotNull { it.titulo.imdb?.takeIf { i -> i.startsWith("tt") }?.let { i -> i to it.titulo.medio } }
            .distinct().map { (imdb, medio) -> async { imdb to fichas?.porImdb(imdb, tipo(medio)) } }.awaitAll().toMap()
        pausados.mapNotNull { p ->
            if (p.titulo.tmdb != null) return@mapNotNull p
            val tmdb = porImdb[p.titulo.imdb] ?: return@mapNotNull null
            p.copy(titulo = p.titulo.copy(tmdb = tmdb))
        }
    }

    /** Lo visto de una serie en SIMKL como un registro de este PC; hacen falta sus ids de TMDB y de IMDb (Cinemeta). */
    private suspend fun registro(v: VistoEnSimkl, ep: EpisodioEnSimkl): RegistroVisto? {
        val tmdb = v.tmdb ?: v.imdb?.let { fichas?.porImdb(it, Tipo.SERIE) } ?: return null
        val imdb = v.imdb?.takeIf { it.startsWith("tt") } ?: fichas?.imdb(Tipo.SERIE, tmdb) ?: return null
        return RegistroVisto(true, tmdb, v.nombre, ep.vistoEnMs, ep.temporada, ep.numero, imdb)
    }

    private fun tipo(medio: MedioSimkl) = if (medio == MedioSimkl.PELICULA) Tipo.PELICULA else Tipo.SERIE

    /** El siguiente de una serie de Trakt, si lo hay, y lo más avanzado que se ha visto de ella. */
    private suspend fun siguienteTrakt(v: TraktVisto): Pair<EnSeguir?, RegistroVisto?>? {
        val show = v.show ?: return null
        val traktId = show.ids?.trakt ?: return null
        val progreso = trakt.progreso(traktId) ?: return null
        val visto = show.ids.tmdb?.let { tmdb ->
            PausaSuperada.elQueDecide(DeTrakt.fechas(progreso))
                ?.let { (ep, en) -> RegistroVisto(true, tmdb, show.title.orEmpty(), en.toEpochMilli(), ep.first, ep.second, show.ids.imdb) }
        }
        val cuando = v.lastWatchedAt?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return null
        val siguiente = progreso.nextEpisode
            ?.let { EnSeguir(true, show.ids.tmdb, show.ids.imdb, show.title.orEmpty(), it.season, it.number, it.title, 0.0, cuando) }
        return siguiente to visto
    }
}
