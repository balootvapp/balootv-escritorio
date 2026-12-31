package app.balootv.escritorio.ui.historial

import app.balootv.cerebro.historial.HistorialPorMeses
import app.balootv.cerebro.idioma.RegionContenido
import app.balootv.cerebro.idioma.RegionEnUso
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import app.balootv.escritorio.Aplicacion
import app.balootv.escritorio.historial.EntradaHistorial
import app.balootv.escritorio.historial.EpisodioVisto
import app.balootv.escritorio.historial.FalloHistorial
import app.balootv.escritorio.historial.FichaGuardada
import app.balootv.escritorio.historial.FichasDelHistorial
import app.balootv.escritorio.inicio.FiltroIdeas
import app.balootv.escritorio.inicio.NombreEpisodio
import app.balootv.escritorio.inicio.Tipo
import app.balootv.escritorio.inicio.Titulo
import app.balootv.escritorio.inicio.enTmdb
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

typealias MesVisto = HistorialPorMeses.Mes<EntradaHistorial>
typealias FilaVista = HistorialPorMeses.Fila<EntradaHistorial>

/** Lo que enseña la pantalla. */
sealed interface VistaHistorial {
    data object SinTrakt : VistaHistorial
    data object SesionCaducada : VistaHistorial

    /** La primera descarga: aún no hay nada guardado. */
    data object Cargando : VistaHistorial

    /** Los meses con el filtro y la búsqueda (sin ninguno si nada coincide). [aviso]: por qué no se ha podido poner al día. */
    class Datos(val meses: List<MesVisto>, val aviso: Escrito? = null) : VistaHistorial

    /** Trakt no tiene nada visto. */
    data object Vacio : VistaHistorial

    /** No hay nada guardado y la descarga ha fallado. */
    class Error(val escrito: Escrito) : VistaHistorial
}

/**
 * El Historial (el botón de Mi lista, con Trakt): todo lo visto por meses, con su filtro y su buscador, y las reglas de Android TV y
 * de Android. Lo guardado se enseña al momento y, detrás, se pide lo nuevo.
 */
class EstadoHistorial(private val app: Aplicacion, private val ambito: CoroutineScope) {
    private val _filtro = MutableStateFlow(FiltroIdeas.Todo)
    val filtro: StateFlow<FiltroIdeas> = _filtro.asStateFlow()
    private val _busqueda = MutableStateFlow("")
    val busqueda: StateFlow<String> = _busqueda.asStateFlow()

    /** Las filas desplegadas, para que sigan así al volver de una ficha. */
    private val _abiertas = MutableStateFlow(emptySet<String>())
    val abiertas: StateFlow<Set<String>> = _abiertas.asStateFlow()

    /** El nombre de cada episodio pintado, por su vez, en el idioma de la región. */
    private val _nombres = MutableStateFlow(emptyMap<Long, String>())
    val nombres: StateFlow<Map<Long, String>> = _nombres.asStateFlow()
    private val preguntados = HashSet<Long>()

    /** El número en la ficha de los episodios pintados que Trakt numera de otra manera, por su vez. */
    private val _enLaFicha = MutableStateFlow(emptyMap<Long, EpisodioVisto>())
    val enLaFicha: StateFlow<Map<Long, EpisodioVisto>> = _enLaFicha.asStateFlow()

    /** Lo que ya no se enseña, aunque Trakt aún no haya contestado. */
    private val quitadas = MutableStateFlow(emptySet<Long>())

    private val _avisos = Channel<Escrito>(Channel.UNLIMITED)

    /** Lo que se quitó y Trakt no ha querido quitar, para decirlo en cualquier pantalla: puede saberse mucho después. */
    val avisos: Flow<Escrito> = _avisos.receiveAsFlow()

    init {
        ambito.launch {
            app.historial.rechazadas.collect { veces ->
                quitadas.update { it - veces.mapTo(HashSet()) { v -> v.id } }
                _avisos.send(noQuitado(veces))
            }
        }
    }

    private class Resultado(val fallo: Exception?)

    /** null mientras no acaba la primera petición. */
    private val resultado = MutableStateFlow<Resultado?>(null)
    private var actualizando: Job? = null
    private var completando: Job? = null

    /** Cambia para volver a pedir las fichas que falten. [pidiendoFichas]: ya se están pidiendo. */
    private val otraVez = MutableStateFlow(0)
    @Volatile private var pidiendoFichas = false

    private class Fichas(val region: RegionContenido, val suyas: Map<String, FichaGuardada>)

    /** null hasta leer lo guardado: hasta entonces no se enseña nada, para no enseñarlo antes en inglés. */
    private val fichas = MutableStateFlow<Fichas?>(null)

    private val entradas = combine(app.historial.guardado, fichas.filterNotNull()) { g, f ->
        if (g == null) return@combine null to f.region
        // Una vez por título, y no por cada vez que se vio.
        val titulos = HashMap<String, Titulo>()
        g.entradas.map { e -> e.copy(titulo = titulos.getOrPut(e.titulo.clave) { FichasDelHistorial.enSuIdioma(e.titulo, f.suyas[e.titulo.clave]) }) } to f.region
    }.flowOn(Dispatchers.Default)

    val vista: StateFlow<VistaHistorial> = combine(
        app.sesionTrakt.sesion, entradas, combine(_filtro, _busqueda) { f, b -> f to b }, quitadas, resultado,
    ) { sesion, (todas, region), (filtro, busqueda), fuera, ultimo ->
        val quedan = todas?.filterNot { it.id in fuera }
        when {
            sesion == null -> VistaHistorial.SinTrakt
            sesion.caducada -> VistaHistorial.SesionCaducada
            quedan.isNullOrEmpty() && ultimo == null -> VistaHistorial.Cargando
            quedan == null -> VistaHistorial.Error(aviso(ultimo?.fallo, hayGuardado = false))
            quedan.isEmpty() -> VistaHistorial.Vacio
            else -> VistaHistorial.Datos(porMeses(quedan, filtro, busqueda, region), ultimo?.fallo?.let { aviso(it, hayGuardado = true) })
        }
    }.flowOn(Dispatchers.Default).stateIn(ambito, SharingStarted.WhileSubscribed(5_000), VistaHistorial.Cargando)

    /** Desde Mi lista: empieza sin filtro ni búsqueda. */
    fun desdeElPrincipio() {
        _filtro.value = FiltroIdeas.Todo
        _busqueda.value = ""
        _abiertas.value = emptySet()
    }

    /** Cada vez que se ve la pantalla, también al volver de una ficha: puede haber algo nuevo visto. */
    fun entrar() {
        // Las que fallaron antes (sin red, o TMDB sin contestar) se piden de nuevo.
        if (completando == null) completarNombres() else if (!pidiendoFichas) otraVez.update { it + 1 }
        actualizar()
    }

    fun elegir(f: FiltroIdeas) { _filtro.value = f }
    fun buscar(texto: String) { _busqueda.value = texto }
    fun desplegar(clave: String) = _abiertas.update { if (clave in it) it - clave else it + clave }

    /** Sin nada guardado, el fallo de antes se quita y se ve que se está descargando. */
    fun reintentar() {
        if (app.historial.guardado.value == null) resultado.value = null
        actualizar()
    }

    private fun actualizar() {
        if (actualizando?.isActive == true || !app.trakt.conCuenta) return
        actualizando = ambito.launch {
            resultado.value = try {
                app.historial.actualizar()
                Resultado(null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Resultado(e)
            }
        }
    }

    /** Los nombres y los carteles de la región, los guardados y los que falten, mientras el programa está abierto. */
    private fun completarNombres() {
        completando = ambito.launch {
            RegionEnUso.flujo.collectLatest { region ->
                _nombres.value = emptyMap()
                synchronized(preguntados) { preguntados.clear() }
                fichas.value = Fichas(region, app.fichasHistorial.leer(region))
                app.historial.guardado.filterNotNull().map { g -> g.entradas.sortedByDescending { it.vistoEn }.map { it.titulo }.distinctBy { it.clave } }
                    .distinctUntilChanged()
                    .combine(otraVez) { titulos, _ -> titulos }
                    .collectLatest { titulos ->
                        pidiendoFichas = true
                        try {
                            app.fichasHistorial.completar(titulos, region) { fichas.value = Fichas(region, it) }
                        } finally {
                            pidiendoFichas = false
                        }
                    }
            }
        }
    }

    /** «Marcar como no visto» de esas veces: salen al momento y, si Trakt dice que no, ahora o más tarde, vuelven y se avisa ([avisos]). */
    suspend fun quitar(ids: List<Long>) {
        quitadas.update { it + ids }
        app.historial.quitar(ids)
    }

    /** Con un solo título se dice cuál y, si es una vez, qué episodio, con el nombre y el número que se ven en la lista. */
    private suspend fun noQuitado(veces: List<EntradaHistorial>): Escrito {
        val titulo = veces.map { it.titulo }.distinctBy { it.clave }.singleOrNull()
            ?.let { t -> FichasDelHistorial.enSuIdioma(t, app.fichasHistorial.leer(RegionEnUso.actual)[t.clave]).titulo }?.takeIf { it.isNotBlank() }
        val sola = veces.singleOrNull()
        val episodio = sola?.episodio?.let { e ->
            sola.titulo.ids.imdb?.let { app.numeroEnLaFicha.de(it, e.temporada, e.numero) }?.let { (t, n) -> EpisodioVisto(t, n) } ?: e
        }
        return Escrito {
            listOfNotNull(
                titulo ?: Frases.historial.historial, episodio?.let { Frases.formatos.codigoEpisodio(it.temporada, it.numero) },
                Frases.historial.noQuitado(varios = veces.size > 1),
            ).joinToString(" · ")
        }
    }

    /**
     * Pregunta qué número tienen en la ficha y cómo se llaman los episodios que se están pintando, una sola vez cada uno si contestan. Con la regla de Seguir viendo: Trakt los da en
     * inglés, y mejor sin nombre que en otro idioma.
     */
    fun nombrar(e: EntradaHistorial) {
        val episodio = e.episodio ?: return
        val tmdb = e.titulo.ids.tmdb ?: return
        if (!synchronized(preguntados) { preguntados.add(e.id) }) return
        val region = RegionEnUso.actual
        ambito.launch {
            // Si no contesta, se le vuelve a preguntar la próxima vez que se pinte.
            fun sinRespuesta() { if (region == RegionEnUso.actual) synchronized(preguntados) { preguntados.remove(e.id) } }
            val imdb = e.titulo.ids.imdb
            val dichoSuyo = imdb?.let { app.numeroEnLaFicha.de(it, episodio.temporada, episodio.numero) }
            if (dichoSuyo == null && imdb != null && !app.numeroEnLaFicha.sabe(imdb)) sinRespuesta()
            val suyo = dichoSuyo ?: (episodio.temporada to episodio.numero)
            EpisodioVisto(suyo.first, suyo.second).let { if (it != episodio) _enLaFicha.update { m -> m + (e.id to it) } }
            val ficha = app.fichasTmdb.ficha(Tipo.SERIE, tmdb) ?: return@launch sinRespuesta()
            val lista = imdb?.let { app.cinemeta.episodios(it)?.map { x -> x.temporada to x.numero } }
            val (t, n) = enTmdb(suyo, ficha.episodiosPorTemporada, lista) ?: return@launch
            val dicho = app.fichasTmdb.nombreEpisodio(tmdb, t, n) ?: return@launch sinRespuesta()
            val nombre = NombreEpisodio.limpio(dicho) ?: return@launch
            if (region == RegionEnUso.actual) _nombres.update { it + (e.id to nombre) }
        }
    }

    companion object {
        internal fun porMeses(entradas: List<EntradaHistorial>, filtro: FiltroIdeas, busqueda: String, region: RegionContenido): List<MesVisto> =
            HistorialPorMeses.agrupar(
                entradas,
                { HistorialPorMeses.Vez(it.id, it.titulo.clave, it.titulo.titulo, it.titulo.tipo == Tipo.SERIE, it.episodio != null, it.vistoEn) },
                series = when (filtro) {
                    FiltroIdeas.Todo -> null
                    FiltroIdeas.Peliculas -> false
                    FiltroIdeas.Series -> true
                },
                busqueda = busqueda, zona = region.zona,
            )

        internal fun aviso(fallo: Exception?, hayGuardado: Boolean): Escrito {
            val codigo = (fallo as? FalloHistorial)?.codigo
            return when {
                fallo is FalloHistorial && codigo == null -> Escrito { if (hayGuardado) Frases.historial.sinConexion else Frases.historial.sinRed }
                codigo != null -> Escrito { Frases.cuentas.haRespondidoConError("Trakt", codigo) }
                else -> Escrito { Frases.cuentas.sinLeer("Trakt") }
            }
        }
    }
}
