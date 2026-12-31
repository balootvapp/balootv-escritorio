package app.balootv.escritorio.inicio

import app.balootv.cerebro.catalogo.ConfigCatalogo
import app.balootv.cerebro.catalogo.NumeracionTmdb
import app.balootv.cerebro.catalogo.TituloEspanol
import app.balootv.cerebro.idioma.RegionContenido
import app.balootv.cerebro.idioma.enUnaRegion
import app.balootv.cerebro.idioma.regionDeAhora
import app.balootv.cerebro.inicio.DiaDeEmision
import app.balootv.cerebro.inicio.EpisodiosSemana
import app.balootv.cerebro.inicio.IdeasDeLoVisto
import app.balootv.cerebro.inicio.SerieSinContar
import app.balootv.cerebro.inicio.SeriesSinContar
import app.balootv.escritorio.datos.FicheroJson
import app.balootv.escritorio.episodios.EpisodioCinemeta
import app.balootv.escritorio.simkl.HistorialEnSimkl
import app.balootv.escritorio.simkl.HistorialSimkl
import app.balootv.escritorio.simkl.VistoEnSimkl
import app.balootv.escritorio.trakt.RepositorioTrakt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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

/**
 * Las filas de ideas del Inicio, las mismas peticiones que la tele (`RepositorioInicio.kt`): lo visto, las
 * recomendaciones de Trakt, lo más visto de la semana y del mes, «Porque viste» (`related` de las semillas del día) y
 * las series que siguen en emisión con su progreso y sus estrenos de TMDB. Se rehace una vez al día de Madrid y se
 * guarda en `inicio.json`: al abrir se dibuja lo guardado y, si es de ayer, se pide de nuevo detrás.
 * Cada región ([RegionContenido]) tiene su fichero, y el trabajo entero se hace con la que hubiera al empezar.
 *
 * Sin cuenta, las mismas filas con lo visto en este PC y TMDB ([SinCuenta]); se rehace también cuando cambia lo visto.
 * Con SIMKL, igual pero con lo visto en la cuenta ([HistorialSimkl], como el móvil).
 * Diferencia con la tele: la temporada nueva se abre en la numeración de TMDB (la tele la casa con la de Cinemeta).
 *
 * Si al rehacerlo falla la red, lo que sale queda marcado como incompleto: no vale para todo el día, se vuelve a
 * intentar solo (con [ambito]) y no pisa uno entero.
 */
class RepositorioInicio(
    carpeta: File,
    private val trakt: RepositorioTrakt,
    private val fichas: FuenteFichas,
    private val vistosLocales: VistosLocales,
    /** Con SIMKL vinculado, lo visto en la cuenta: las ideas salen de ahí, como en el móvil y la tele. */
    private val simkl: HistorialSimkl? = null,
    /** Dónde corre el reintento de un Inicio a medias; sin él, se reintenta al volver a pedirlo. */
    private val ambito: CoroutineScope? = null,
    /** Los números de TMDB de las series que se han dejado de seguir. */
    private val sinSeguir: suspend () -> Set<Int> = { emptySet() },
    /** Los episodios de una serie por su id de IMDb, los de su ficha: de ahí sale el día de «Episodios de esta semana». */
    private val episodios: suspend (String) -> List<EpisodioCinemeta>? = { null },
    /** Con SIMKL, las series vistas en este PC de las que la cuenta no se ha enterado: también se siguen. */
    private val sinContar: () -> List<SerieSinContar> = { emptyList() },
    private val ahora: () -> Instant = Instant::now,
) {
    private val ficheros = RegionContenido.TODAS.associateWith { region ->
        FicheroJson(File(carpeta, region.fichero("inicio.json")), InicioGuardado.serializer().nullable) { null }
    }
    private val cerrojo = Mutex()

    /** Alguna petición del Inicio que se está rehaciendo falló (no es que no hubiera nada). */
    @Volatile private var falloRed = false
    /** Cuándo quedó a medias el último intento, y cuántos van seguidos. */
    private var ultimoFallo: Instant? = null
    private var fallosSeguidos = 0
    /** De qué región son los fallos y lo que se enseña. */
    private var region = RegionContenido.CASTELLANO
    private var reintento: Job? = null

    private val _guardado = MutableStateFlow<InicioGuardado?>(null)
    /** Lo último que se sabe. Al cambiar de región sigue siendo lo de antes ([InicioGuardado.region]) hasta que se vuelve a [asegurar]. */
    val guardado: StateFlow<InicioGuardado?> = _guardado.asStateFlow()

    /**
     * Lee lo guardado y, si no hay, es de otro día de Madrid o de otra cuenta de Trakt, lo rehace. Si Trakt o TMDB
     * fallan, se queda lo que había.
     */
    suspend fun asegurar() {
        val aMedias = enUnaRegion { cerrojo.withLock { asegurarConCerrojo() } }
        if (aMedias) reintentarLuego()
    }

    /** La película deja de contar como vista ya, sin esperar a rehacer el Inicio mañana. */
    suspend fun olvidarVista(pelicula: Ids) = cerrojo.withLock {
        val g = _guardado.value ?: return@withLock
        val vistos = g.entrada.vistos.filterNot { m ->
            m.tipo == Tipo.PELICULA && ((pelicula.tmdb != null && m.ids.tmdb == pelicula.tmdb) || (pelicula.trakt != null && m.ids.trakt == pelicula.trakt))
        }
        if (vistos.size == g.entrada.vistos.size) return@withLock
        val nuevo = g.copy(entrada = g.entrada.copy(vistos = vistos))
        _guardado.value = nuevo
        withContext(Dispatchers.IO) { runCatching { ficheros.getValue(g.region).cambiar { nuevo } } }
        Unit
    }

    /** Vuelve a intentarlo solo al rato, unas pocas veces seguidas: después, al volver al Inicio. */
    private fun reintentarLuego() {
        if (reintento?.isActive == true || fallosSeguidos > Ideas.REINTENTOS_SOLOS) return
        reintento = ambito?.launch {
            delay(Ideas.ESPERA_REINTENTO_MS)
            runCatching { asegurar() }
        }
    }

    /** Devuelve si quedó a medias (falló la red y hay que volver a intentarlo). */
    private suspend fun asegurarConCerrojo(): Boolean {
        val pedida = regionDeAhora()
        if (pedida != region) {
            region = pedida
            _guardado.value = null
            ultimoFallo = null
            fallosSeguidos = 0
        }
        val fichero = ficheros.getValue(pedida)
        val deTrakt = trakt.cliente.sesion.sesion.value?.takeIf { trakt.conCuenta }?.usuario
        // Con SIMKL, lo visto en la cuenta; si aún no se ha podido bajar, como sin cuenta (lo de este PC).
        val historial = if (deTrakt == null) simkl?.actual() else null
        val cuenta = deTrakt ?: historial?.let { cuentaSimkl(it) }
        if (_guardado.value?.cuenta != cuenta) _guardado.value = null
        if (_guardado.value == null) {
            _guardado.value = withContext(Dispatchers.IO) { fichero.leer() }
                ?.takeIf { it.version in InicioGuardado.VERSION_ANTERIOR..InicioGuardado.VERSION && it.cuenta == cuenta }
                // El de la versión anterior se enseña mientras tanto, pero se rehace aunque sea de hoy.
                ?.let { if (it.version == InicioGuardado.VERSION) it else it.copy(refrescadaEn = 0) }
                ?.copy(region = pedida)
        }
        val locales = if (deTrakt == null) SinCuenta.vistos(vistosLocales.todos()) else null
        val faltan = historial?.let { SeriesSinContar.faltan(sinContar(), it.vistos) }.orEmpty()
        val huella = historial?.let { huellaSimkl(it, faltan) } ?: locales?.let(SinCuenta::huella)
        val vigente = _guardado.value?.takeIf { it.cuenta == cuenta && it.huella == huella }
        val momento = ahora()
        if (!Ideas.hayQueRehacer(momento, vigente?.refrescadaEn?.let(Instant::ofEpochMilli), vigente?.incompleta == true, ultimoFallo)) return false
        falloRed = false
        val nuevo = runCatching {
            when {
                historial != null -> rehacerConSimkl(historial, locales.orEmpty(), faltan)
                locales != null -> rehacerSinCuenta(locales)
                else -> rehacer(cuenta)
            }
        }.onFailure { if (it is CancellationException) throw it }.getOrNull()
        if (nuevo == null || nuevo.incompleta) {
            ultimoFallo = momento
            fallosSeguidos++
        } else {
            ultimoFallo = null
            fallosSeguidos = 0
        }
        // Uno a medias no pisa uno entero de la misma cuenta, aunque sea de ayer: se sigue viendo el de ayer.
        val actual = _guardado.value
        if (nuevo == null || (nuevo.incompleta && actual != null && actual.cuenta == cuenta && !actual.incompleta)) return true
        _guardado.value = nuevo
        withContext(Dispatchers.IO) { runCatching { fichero.cambiar { nuevo } } }
        return nuevo.incompleta
    }

    private suspend fun hoy(): LocalDate = ahora().atZone(regionDeAhora().zona).toLocalDate()

    /** Con la cuenta de Trakt [cuenta]. Si lo más visto de Trakt falla o sale vacío, el de TMDB. */
    private suspend fun rehacer(cuenta: String?): InicioGuardado? = coroutineScope {
        val hoy = hoy()
        val peliculasVistas = async { trakt.vistos(series = false) }
        val seriesVistas = async { trakt.vistos(series = true) }
        val recomendadasPeliculas = async { trakt.peliculasRecomendadas().oFallo().mapNotNull(DeTrakt::pelicula) }
        val recomendadasSeries = async { trakt.seriesRecomendadas().oFallo().mapNotNull(DeTrakt::serie) }
        val semana = async { IdeasDeLoVisto.masVisto({ masVisto("weekly") }, ::semanaTmdb) }
        val mes = async { IdeasDeLoVisto.masVisto({ masVisto("monthly") }, ::mesTmdb) }
        val abandonadasEnTrakt = async { trakt.ocultas("dropped") }

        val pv = peliculasVistas.await() ?: return@coroutineScope null
        val sv = seriesVistas.await() ?: return@coroutineScope null
        val vistasP = pv.mapNotNull { v -> DeTrakt.pelicula(v.movie)?.let { t -> DeTrakt.instante(v.lastWatchedAt)?.let { VistoFechado(t, it) } } }
        val vistasS = sv.mapNotNull { v -> DeTrakt.serie(v.show)?.let { t -> DeTrakt.instante(v.lastWatchedAt)?.let { VistoFechado(t, it) } } }
        val porqueViste = Semillas.elegir(vistasP, vistasS, hoy).map { s -> async { Semilla(s, relacionados(s)) } }
        // Sin saber cuáles se han abandonado salen todas, como antes, y se vuelve a intentar.
        val abandonadas = abandonadasEnTrakt.await().oFallo().mapNotNullTo(HashSet()) { it.ids?.trakt }
        val locales = vistosLocales.todos().filter { it.serie }
        val estrenos = sv.filter { DeTrakt.puedeEstrenar(it.show) && DeTrakt.seSigue(it, abandonadas) }
            .mapNotNull { v -> DeTrakt.serie(v.show)?.let { it to DeTrakt.instante(v.resetAt) } }
            .map { (s, cero) -> async { estrenosDe(s, locales, cero) } }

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
        /** Las series que se siguen, si no son las de [locales]. */
        seguidas: List<VistoLocal>? = null,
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
        val estrenos = SinCuenta.aMirar(seguidas ?: recientes, sinSeguir())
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
     * la cuenta y en este PC ([locales], por si aún no ha subido) no sale en las ideas. En los estrenos cuentan también las series
     * que falta contarle a la cuenta ([faltan]).
     */
    private suspend fun rehacerConSimkl(historial: HistorialEnSimkl, locales: List<VistoLocal>, faltan: List<SerieSinContar>): InicioGuardado? = coroutineScope {
        val resueltos = IdeasDeLoVisto.resolverRecientes(historial.vistos, VistoEnSimkl::vistoEn) { v ->
            val tmdb = v.tmdb ?: v.imdb?.let { fichas.porImdb(it, v.tipo) } ?: return@resolverRecientes null
            VistoLocal(v.tipo, tmdb, v.nombre, v.vistoEn, v.ultimaTemporada, abandonada = v.estado == ABANDONADA)
        }
        val aparte = historial.vistos.mapNotNull { v -> v.tmdb?.let { Marca(v.tipo, Ids(it)) } } +
            locales.map { Marca(it.tipo, Ids(it.tmdb)) }
        val sinContar = faltan.mapTo(HashSet()) { it.tmdb }
        // En este PC solo se marcan episodios sueltos o temporadas, así que la temporada siempre se sabe.
        val seguidas = (faltan.map { VistoLocal(Tipo.SERIE, it.tmdb, it.nombre, it.en, it.temporada ?: 1) } +
            resueltos.filterNot { it.tipo == Tipo.SERIE && it.tmdb in sinContar }).sortedByDescending { it.vistoEn }
        rehacerSinCuenta(resueltos, aparte, cuentaSimkl(historial), huellaSimkl(historial, faltan), seguidas)
    }

    private suspend fun cerrar(minima: EntradaIdeas, series: List<Seguida>, cuenta: String?, huella: String?): InicioGuardado =
        InicioGuardado(
            ahora().toEpochMilli(), InicioGuardado.VERSION, conFichas(minima), series.map { it.estrenos }, series.flatMap { it.enLaFicha.entries }.associate { it.toPair() },
            cuenta, huella, region = regionDeAhora(),
        ).let { it.copy(incompleta = falloRed) }

    /** Una serie que se sigue y, de lo que puede salir de ella en las filas, con qué número está en su ficha ([InicioGuardado.enLaFicha]). */
    private class Seguida(val estrenos: SerieEstrenos, val enLaFicha: Map<String, EpisodioFicha>)

    private suspend fun recomendaciones(t: Titulo): List<Titulo> {
        val id = t.ids.tmdb ?: return emptyList()
        return lista("${t.tipo.tmdb}/$id/recommendations", t.tipo, votosMinimos = IdeasDeLoVisto.votosRecomendacion(t.tipo == Tipo.PELICULA)).orEmpty()
    }

    /** Una lista de TMDB; si TMDB falla (null), queda apuntado para no dar el Inicio por bueno. */
    private suspend fun lista(ruta: String, tipo: Tipo, parametros: Map<String, String> = emptyMap(), votosMinimos: Int = 0): List<Titulo>? =
        fichas.lista(ruta, tipo, parametros, votosMinimos).also { if (it == null) falloRed = true }

    private fun <T> List<T>?.oFallo(): List<T> = this ?: emptyList<T>().also { falloRed = true }

    private suspend fun semanaTmdb(): List<Titulo> = coroutineScope {
        val p = async { lista("trending/movie/week", Tipo.PELICULA) }
        val s = async { lista("trending/tv/week", Tipo.SERIE) }
        SinCuenta.juntar(p.await(), s.await())
    }

    /** TMDB no tiene lo más visto del mes: las películas populares en el país de la región y las series estrenadas hace poco. */
    private suspend fun mesTmdb(): List<Titulo> = coroutineScope {
        val hoy = hoy()
        val p = async { lista("movie/popular", Tipo.PELICULA, mapOf("region" to regionDeAhora().pais)) }
        val s = async {
            lista(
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
        val p = async { lista("discover/movie", Tipo.PELICULA, mapOf("sort_by" to "vote_average.desc", "vote_count.gte" to "${ConfigCatalogo.VOTOS_IMPRESCINDIBLES_PELICULAS}")) }
        val s = async { lista("discover/tv", Tipo.SERIE, mapOf("sort_by" to "vote_average.desc", "vote_count.gte" to "${ConfigCatalogo.VOTOS_IMPRESCINDIBLES_SERIES}")) }
        SinCuenta.juntar(p.await(), s.await())
    }

    /**
     * Pone el nombre y las imágenes de TMDB solo a lo que puede salir: lo que entra en las filas con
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
        val ficha = pedirFicha(t.tipo, tmdb) ?: return t
        return deFicha(t, ficha)
    }

    /** Una ficha a la que le faltó por red lo de otro idioma sirve, pero el Inicio no se da por bueno. */
    private suspend fun pedirFicha(tipo: Tipo, tmdb: Int): FichaTmdb? = fichas.ficha(tipo, tmdb).also { if (it?.incompleta == true) falloRed = true }

    /** El título de TMDB con los ids de Trakt (TMDB no los da) y, si TMDB lo deja en japonés, el nombre de Trakt. */
    private fun deFicha(t: Titulo, ficha: FichaTmdb): Titulo {
        val nombre = ficha.titulo.titulo.ifBlank { t.titulo }
        return ficha.titulo.copy(ids = t.ids.copy(tmdb = ficha.titulo.ids.tmdb), titulo = TituloEspanol.elegir(nombre, t.titulo))
    }

    /** Sin cuenta: la serie vista hasta la temporada [ultima] con sus estrenos de TMDB. */
    private suspend fun estrenosDe(s: Titulo, ultima: Int): Seguida? {
        val ficha = s.ids.tmdb?.let { pedirFicha(Tipo.SERIE, it) } ?: return null
        return conDiaDeAqui(s, ficha, ultima)
    }

    /** La serie con sus estrenos, y el próximo episodio en el día que dice su ficha ([DiaDeEmision]). */
    private suspend fun conDiaDeAqui(s: Titulo, ficha: FichaTmdb, ultima: Int): Seguida {
        if (ultima <= 0) return Seguida(SerieEstrenos(deFicha(s, ficha), ultima, ficha.estrenos, ficha.proximo), emptyMap())
        val hoy = hoy()
        val proximo = DiaDeEmision.proximo(ficha.proximo, ficha.ultimo, hoy) { t, e -> diasEnFicha(s, ficha, t, e) }
        val serie = SerieEstrenos(deFicha(s, ficha), ultima, DiaDeEmision.estrenos(ficha.estrenos, proximo), proximo)
        val salen = TemporadaNueva.calcular(listOf(serie), hoy).map { it.temporada to 1 } +
            listOfNotNull(proximo?.takeIf { it.fecha <= hoy.plusDays(EpisodiosSemana.DIAS + 1L) }?.let { it.temporada to it.episodio })
        val lista = if (salen.isEmpty()) null else episodiosDeFicha(s)
        val enLaFicha = salen.associate { e ->
            val (t, n) = NumeracionTmdb.enFicha(e, lista.orEmpty().map { it.temporada to it.numero }, ficha.episodiosPorTemporada)
            InicioGuardado.claveEpisodio(serie.titulo, e.first, e.second) to EpisodioFicha(t, n)
        }
        return Seguida(serie, enLaFicha)
    }

    private suspend fun episodiosDeFicha(s: Titulo): List<EpisodioCinemeta>? =
        (s.ids.imdb ?: s.ids.tmdb?.let { fichas.imdb(Tipo.SERIE, it) })?.let { episodios(it) }

    /** Los días en que puede salir el episodio [t]x[e] (de TMDB) según la lista de la ficha, que es la de Cinemeta: el que casa con él y el del mismo número. */
    private suspend fun diasEnFicha(s: Titulo, ficha: FichaTmdb, t: Int, e: Int): List<LocalDate> {
        val lista = episodiosDeFicha(s) ?: return emptyList()
        val enFicha = NumeracionTmdb.enFicha(t to e, lista.map { it.temporada to it.numero }, ficha.episodiosPorTemporada)
        val zona = regionDeAhora().zona
        return listOf(lista.firstOrNull { it.temporada to it.numero == enFicha }, lista.firstOrNull { it.temporada == t && it.numero == e })
            .mapNotNull { it?.emision?.let { en -> DiaDeEmision.de(en, zona) } }
    }

    /**
     * Con Trakt: la serie con su progreso de Trakt y sus estrenos de TMDB. Lo visto en este PC ([locales]) sirve para saber por
     * qué temporada se va, si es de después de ponerla a cero ([cero]).
     */
    private suspend fun estrenosDe(s: Titulo, locales: List<RegistroVisto>, cero: Instant?): Seguida? {
        val progreso = s.ids.trakt?.let { trakt.progreso(it) }
        val ficha = s.ids.tmdb?.let { pedirFicha(Tipo.SERIE, it) } ?: return null
        val aqui = locales.filter { v -> (v.tmdb == s.ids.tmdb || (!v.imdb.isNullOrBlank() && v.imdb == s.ids.imdb)) && (cero == null || v.vistoEnMs >= cero.toEpochMilli()) }
            .maxOfOrNull { it.temporada ?: 0 } ?: 0
        return conDiaDeAqui(s, ficha, maxOf(DeTrakt.ultimaTemporadaVista(progreso), aqui))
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

        /** El estado de SIMKL de una serie que se ha dejado a medias. */
        const val ABANDONADA = SeriesSinContar.ABANDONADA

        /** La de la cuenta y, si falta contarle alguna serie, también esas: al verla se rehace, y al llegar a la cuenta, otra vez. */
        fun huellaSimkl(h: HistorialEnSimkl, faltan: List<SerieSinContar>): String =
            if (faltan.isEmpty()) h.huella else h.huella + faltan.sortedBy { it.tmdb }.joinToString("") { "+${it.tmdb}:${it.temporada}" }

        /**
         * Lo guardado con SIMKL lleva su cuenta con `simkl:` delante (la de la sesión ya lo trae), para que no se
         * confunda con una de Trakt ni con sin cuenta.
         */
        fun cuentaSimkl(h: HistorialEnSimkl): String = h.cuenta.takeIf { it.startsWith("simkl:") } ?: "simkl:${h.cuenta}"
    }
}
