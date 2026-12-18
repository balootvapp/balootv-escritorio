package app.balootv.escritorio.inicio

import app.balootv.cerebro.catalogo.ConfigCatalogo
import app.balootv.cerebro.catalogo.TituloEspanol
import app.balootv.cerebro.inicio.IdeasDeLoVisto
import app.balootv.escritorio.datos.FicheroJson
import app.balootv.escritorio.simkl.HistorialEnSimkl
import app.balootv.escritorio.simkl.HistorialSimkl
import app.balootv.escritorio.simkl.VistoEnSimkl
import app.balootv.escritorio.trakt.RepositorioTrakt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.nullable
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Las filas de ideas del Inicio, las mismas peticiones que la tele (`RepositorioInicio.kt`): lo visto, las
 * recomendaciones de Trakt, lo más visto de la semana y del mes, «Porque viste» (`related` de las semillas del día) y
 * las series que siguen en emisión con su progreso y sus estrenos de TMDB. Se rehace una vez al día de Madrid y se
 * guarda en `inicio.json`: al abrir se dibuja lo guardado y, si es de ayer, se pide de nuevo detrás.
 *
 * Sin cuenta, las mismas filas con lo visto en este PC y TMDB ([SinCuenta]); se rehace también cuando cambia lo visto.
 * Con SIMKL, igual pero con lo visto en la cuenta ([HistorialSimkl], como el móvil).
 * Diferencia con la tele: la temporada nueva se abre en la numeración de TMDB (la tele la casa con la de Cinemeta).
 */
class RepositorioInicio(
    carpeta: File,
    private val trakt: RepositorioTrakt,
    private val fichas: FuenteFichas,
    private val vistosLocales: VistosLocales,
    /** Con SIMKL vinculado, lo visto en la cuenta: las ideas salen de ahí, como en el móvil y la tele. */
    private val simkl: HistorialSimkl? = null,
    private val ahora: () -> Instant = Instant::now,
) {
    private val fichero = FicheroJson(File(carpeta, "inicio.json"), InicioGuardado.serializer().nullable) { null }
    private val cerrojo = Mutex()

    private val _guardado = MutableStateFlow<InicioGuardado?>(null)
    val guardado: StateFlow<InicioGuardado?> = _guardado.asStateFlow()

    /**
     * Lee lo guardado y, si no hay, es de otro día de Madrid o de otra cuenta de Trakt, lo rehace. Si Trakt o TMDB
     * fallan, se queda lo que había.
     */
    suspend fun asegurar() = cerrojo.withLock { asegurarConCerrojo() }

    private suspend fun asegurarConCerrojo() {
        val deTrakt = trakt.cliente.sesion.sesion.value?.takeIf { trakt.conCuenta }?.usuario
        // Con SIMKL, lo visto en la cuenta; si aún no se ha podido bajar, como sin cuenta (lo de este PC).
        val historial = if (deTrakt == null) simkl?.actual() else null
        val cuenta = deTrakt ?: historial?.let { cuentaSimkl(it) }
        if (_guardado.value?.cuenta != cuenta) _guardado.value = null
        if (_guardado.value == null) {
            _guardado.value = withContext(Dispatchers.IO) { fichero.leer() }
                ?.takeIf { it.version == InicioGuardado.VERSION && it.cuenta == cuenta }
        }
        val locales = if (deTrakt == null) SinCuenta.vistos(vistosLocales.todos()) else null
        val huella = historial?.huella ?: locales?.let(SinCuenta::huella)
        val antes = _guardado.value?.takeIf { it.cuenta == cuenta && it.huella == huella }?.refrescadaEn?.let(Instant::ofEpochMilli)
        if (!Ideas.hayQueRefrescar(ahora(), antes)) return
        val nuevo = runCatching {
            when {
                historial != null -> rehacerConSimkl(historial, locales.orEmpty())
                locales != null -> rehacerSinCuenta(locales)
                else -> rehacer(cuenta)
            }
        }.getOrNull() ?: return
        _guardado.value = nuevo
        withContext(Dispatchers.IO) { runCatching { fichero.cambiar { nuevo } } }
    }

    private fun hoy(): LocalDate = ahora().atZone(MADRID).toLocalDate()

    /** Con la cuenta de Trakt [cuenta]. Si lo más visto de Trakt falla o sale vacío, el de TMDB. */
    private suspend fun rehacer(cuenta: String?): InicioGuardado? = coroutineScope {
        val hoy = hoy()
        val peliculasVistas = async { trakt.vistos(series = false) }
        val seriesVistas = async { trakt.vistos(series = true) }
        val recomendadasPeliculas = async { trakt.peliculasRecomendadas().orEmpty().mapNotNull(DeTrakt::pelicula) }
        val recomendadasSeries = async { trakt.seriesRecomendadas().orEmpty().mapNotNull(DeTrakt::serie) }
        val semana = async { IdeasDeLoVisto.masVisto({ masVisto("weekly") }, ::semanaTmdb) }
        val mes = async { IdeasDeLoVisto.masVisto({ masVisto("monthly") }, ::mesTmdb) }

        val pv = peliculasVistas.await() ?: return@coroutineScope null
        val sv = seriesVistas.await() ?: return@coroutineScope null
        val vistasP = pv.mapNotNull { v -> DeTrakt.pelicula(v.movie)?.let { t -> DeTrakt.instante(v.lastWatchedAt)?.let { VistoFechado(t, it) } } }
        val vistasS = sv.mapNotNull { v -> DeTrakt.serie(v.show)?.let { t -> DeTrakt.instante(v.lastWatchedAt)?.let { VistoFechado(t, it) } } }
        val porqueViste = Semillas.elegir(vistasP, vistasS, hoy).map { s -> async { Semilla(s, relacionados(s)) } }
        val estrenos = sv.filter { DeTrakt.puedeEstrenar(it.show) }.mapNotNull { DeTrakt.serie(it.show) }
            .map { s -> async { estrenosDe(s) } }

        val minima = EntradaIdeas(
            paraTi = Ideas.ordenDelDia(recomendadasPeliculas.await() + recomendadasSeries.await(), hoy),
            porqueViste = porqueViste.awaitAll(),
            estaSemana = semana.await(),
            esteMes = mes.await(),
            vistos = (vistasP + vistasS).map { Marca(it.titulo.tipo, it.titulo.ids) },
            enLista = emptyList(),
        )
        cerrar(minima, estrenos.awaitAll().filterNotNull(), cuenta, null)
    }

    /**
     * Sin cuenta: lo visto en este PC ([locales], el último primero), las semillas y «Para ti» con las recomendaciones
     * de TMDB, la temporada nueva con las fichas de TMDB de las series vistas hace poco, lo más visto de Trakt (la
     * llamada pública; si falla, lo de TMDB) e «Imprescindibles» de TMDB. Si TMDB no da ninguna lista, no se guarda (se queda lo que había).
     */
    private suspend fun rehacerSinCuenta(
        locales: List<VistoLocal>,
        vistosAparte: List<Marca> = emptyList(),
        cuenta: String? = null,
        huella: String = SinCuenta.huella(locales),
    ): InicioGuardado? = coroutineScope {
        val hoy = hoy()
        val semana = async { IdeasDeLoVisto.masVisto({ masVisto("weekly") }, ::semanaTmdb) }
        val mes = async { IdeasDeLoVisto.masVisto({ masVisto("monthly") }, ::mesTmdb) }
        val imprescindibles = async { imprescindiblesTmdb() }

        val recientes = locales.take(IdeasDeLoVisto.A_RESOLVER)
        val vistas = recientes.map { v -> VistoFechado(Titulo.minimo(v.tipo, Ids(v.tmdb), v.nombre, null), v.vistoEn) }
        val semillas = Semillas.elegir(
            vistas.filter { it.titulo.tipo == Tipo.PELICULA }, vistas.filter { it.titulo.tipo == Tipo.SERIE }, hoy, Ids::tmdb,
        )
        val deSemillas = semillas.map { s -> async { s to recomendaciones(s) } }
        val deFuentes = SinCuenta.fuentesParaTi(vistas, semillas).map { t -> async { recomendaciones(t) } }
        val estrenos = recientes.filter { it.tipo == Tipo.SERIE && it.ultimaTemporada > 0 }.take(SinCuenta.SERIES_A_MIRAR)
            .map { v -> async { estrenosDe(Titulo.minimo(Tipo.SERIE, Ids(v.tmdb), v.nombre, null), v.ultimaTemporada) } }

        val porqueViste = deSemillas.awaitAll()
        if (semana.await().isEmpty() && mes.await().isEmpty() && imprescindibles.await().isEmpty()) return@coroutineScope null
        val minima = EntradaIdeas(
            paraTi = SinCuenta.paraTi(deFuentes.awaitAll(), porqueViste.map { it.second }, hoy),
            porqueViste = porqueViste.map { (s, r) -> Semilla(s, r) },
            estaSemana = semana.await(),
            esteMes = mes.await(),
            vistos = (locales.map { Marca(it.tipo, Ids(it.tmdb)) } + vistosAparte).distinct(),
            enLista = emptyList(),
            imprescindibles = imprescindibles.await(),
        )
        cerrar(minima, estrenos.awaitAll().filterNotNull(), cuenta, huella)
    }

    /**
     * Con SIMKL, como el móvil (`pedirYGuardarSinTrakt`) y la tele: las mismas filas que sin cuenta, pero con lo visto en
     * la cuenta ([historial]; los [IdeasDeLoVisto.A_RESOLVER] más recientes, pasados a TMDB si solo traen IMDb). Lo visto en
     * la cuenta y en este PC ([locales], por si aún no ha subido) no sale en las ideas.
     */
    private suspend fun rehacerConSimkl(historial: HistorialEnSimkl, locales: List<VistoLocal>): InicioGuardado? = coroutineScope {
        val resueltos = IdeasDeLoVisto.resolverRecientes(historial.vistos, VistoEnSimkl::vistoEn) { v ->
            val tmdb = v.tmdb ?: v.imdb?.let { fichas.porImdb(it, v.tipo) } ?: return@resolverRecientes null
            VistoLocal(v.tipo, tmdb, v.nombre, v.vistoEn, v.ultimaTemporada)
        }
        val aparte = historial.vistos.mapNotNull { v -> v.tmdb?.let { Marca(v.tipo, Ids(it)) } } +
            locales.map { Marca(it.tipo, Ids(it.tmdb)) }
        rehacerSinCuenta(resueltos, aparte, cuentaSimkl(historial), historial.huella)
    }

    private suspend fun cerrar(minima: EntradaIdeas, series: List<SerieEstrenos>, cuenta: String?, huella: String?): InicioGuardado =
        InicioGuardado(ahora().toEpochMilli(), InicioGuardado.VERSION, conFichas(minima), series, emptyMap(), cuenta, huella)

    private suspend fun recomendaciones(t: Titulo): List<Titulo> {
        val id = t.ids.tmdb ?: return emptyList()
        return fichas.lista("${t.tipo.tmdb}/$id/recommendations", t.tipo, votosMinimos = IdeasDeLoVisto.votosRecomendacion(t.tipo == Tipo.PELICULA)).orEmpty()
    }

    private suspend fun semanaTmdb(): List<Titulo> = coroutineScope {
        val p = async { fichas.lista("trending/movie/week", Tipo.PELICULA) }
        val s = async { fichas.lista("trending/tv/week", Tipo.SERIE) }
        SinCuenta.juntar(p.await(), s.await())
    }

    /** TMDB no tiene lo más visto del mes: las películas populares en España y las series estrenadas hace poco. */
    private suspend fun mesTmdb(): List<Titulo> = coroutineScope {
        val hoy = hoy()
        val p = async { fichas.lista("movie/popular", Tipo.PELICULA, mapOf("region" to "ES")) }
        val s = async {
            fichas.lista(
                "discover/tv", Tipo.SERIE,
                mapOf(
                    "sort_by" to "popularity.desc", "first_air_date.gte" to hoy.minusDays(90).toString(),
                    "first_air_date.lte" to hoy.toString(), "vote_count.gte" to "50",
                ),
            )
        }
        SinCuenta.juntar(p.await(), s.await())
    }

    /** Lo mejor valorado con muchos votos (el `top_rated` de TMDB mete estrenos con cuatro votos). */
    private suspend fun imprescindiblesTmdb(): List<Titulo> = coroutineScope {
        val p = async { fichas.lista("discover/movie", Tipo.PELICULA, mapOf("sort_by" to "vote_average.desc", "vote_count.gte" to "${ConfigCatalogo.VOTOS_IMPRESCINDIBLES_PELICULAS}")) }
        val s = async { fichas.lista("discover/tv", Tipo.SERIE, mapOf("sort_by" to "vote_average.desc", "vote_count.gte" to "${ConfigCatalogo.VOTOS_IMPRESCINDIBLES_SERIES}")) }
        SinCuenta.juntar(p.await(), s.await())
    }

    /**
     * Pone el nombre en castellano y las imágenes de TMDB solo a lo que puede salir: lo que entra en las filas con
     * [MARGEN] de más por si Mi lista o Seguir viendo quitan algo, y los títulos de «Porque viste».
     */
    private suspend fun conFichas(e: EntradaIdeas): EntradaIdeas = coroutineScope {
        val visibles = Ideas.componer(e, FiltroIdeas.Todo, FilasInicio.POR_FILA + MARGEN).flatMap { it.titulos } +
            e.porqueViste.map { it.titulo }
        val resueltos = visibles.distinctBy { it.clave }.map { t -> async { t.clave to conFicha(t) } }.awaitAll().toMap()
        val r: (Titulo) -> Titulo = { resueltos[it.clave] ?: it }
        e.copy(
            paraTi = e.paraTi.map(r),
            porqueViste = e.porqueViste.map { Semilla(r(it.titulo), it.relacionados.map(r)) },
            estaSemana = e.estaSemana.map(r),
            esteMes = e.esteMes.map(r),
            imprescindibles = e.imprescindibles.map(r),
        )
    }

    private suspend fun conFicha(t: Titulo): Titulo {
        val tmdb = t.ids.tmdb ?: return t
        val ficha = fichas.ficha(t.tipo, tmdb) ?: return t
        return deFicha(t, ficha)
    }

    /** El título de TMDB con los ids de Trakt (TMDB no los da) y, si TMDB lo deja en japonés, el nombre de Trakt. */
    private fun deFicha(t: Titulo, ficha: FichaTmdb): Titulo {
        val nombre = ficha.titulo.titulo.ifBlank { t.titulo }
        return ficha.titulo.copy(ids = t.ids.copy(tmdb = ficha.titulo.ids.tmdb), titulo = TituloEspanol.elegir(nombre, t.titulo))
    }

    /** Sin cuenta: la serie vista hasta la temporada [ultima] con sus estrenos de TMDB. */
    private suspend fun estrenosDe(s: Titulo, ultima: Int): SerieEstrenos? {
        val ficha = s.ids.tmdb?.let { fichas.ficha(Tipo.SERIE, it) } ?: return null
        return SerieEstrenos(deFicha(s, ficha), ultima, ficha.estrenos)
    }

    /** Con Trakt: la serie con su progreso de Trakt y sus estrenos de TMDB. */
    private suspend fun estrenosDe(s: Titulo): SerieEstrenos? {
        val progreso = s.ids.trakt?.let { trakt.progreso(it) }
        val ficha = s.ids.tmdb?.let { fichas.ficha(Tipo.SERIE, it) } ?: return null
        return SerieEstrenos(deFicha(s, ficha), DeTrakt.ultimaTemporadaVista(progreso), ficha.estrenos)
    }

    private suspend fun relacionados(s: Titulo): List<Titulo> {
        val id = s.ids.trakt ?: return emptyList()
        return when (s.tipo) {
            Tipo.PELICULA -> trakt.peliculasRelacionadas(id).orEmpty().mapNotNull(DeTrakt::pelicula)
            Tipo.SERIE -> trakt.seriesRelacionadas(id).orEmpty().mapNotNull(DeTrakt::serie)
        }
    }

    /** Lo más visto de [periodo] (`weekly` o `monthly`): películas y luego series, como en el móvil. */
    private suspend fun masVisto(periodo: String): List<Titulo> = coroutineScope {
        val p = async { trakt.masVisto(false, periodo).orEmpty().mapNotNull { DeTrakt.pelicula(it.movie) } }
        val s = async { trakt.masVisto(true, periodo).orEmpty().mapNotNull { DeTrakt.serie(it.show) } }
        p.await() + s.await()
    }

    private companion object {
        const val MARGEN = 6

        /**
         * Lo guardado con SIMKL lleva su cuenta con `simkl:` delante (la de la sesión ya lo trae), para que no se
         * confunda con una de Trakt ni con sin cuenta.
         */
        fun cuentaSimkl(h: HistorialEnSimkl): String = h.cuenta.takeIf { it.startsWith("simkl:") } ?: "simkl:${h.cuenta}"
        val MADRID: ZoneId = ZoneId.of("Europe/Madrid")
    }
}
