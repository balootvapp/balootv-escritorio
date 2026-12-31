package app.balootv.escritorio.ui

import app.balootv.cerebro.textos.Frases
import app.balootv.escritorio.ui.cabecera.claveTitulo
import app.balootv.escritorio.ui.cabecera.SeguimientoTitulo
import app.balootv.cerebro.cabecera.HuecoTitulo
import app.balootv.escritorio.inicio.enCastellano
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.balootv.escritorio.Aplicacion
import app.balootv.escritorio.catalogo.CatalogoBalooTV
import app.balootv.cerebro.catalogo.Catalogo
import app.balootv.cerebro.catalogo.ConfigCatalogo
import app.balootv.cerebro.catalogo.Portada
import app.balootv.cerebro.idioma.RegionContenido
import app.balootv.cerebro.idioma.RegionEnUso
import app.balootv.cerebro.idioma.enUnaRegion
import app.balootv.cerebro.catalogo.Plataforma
import app.balootv.cerebro.catalogo.EsperaVistos
import app.balootv.cerebro.catalogo.OpcionesCatalogo
import app.balootv.escritorio.inicio.EnTuLista
import app.balootv.escritorio.inicio.AccionCartel
import app.balootv.escritorio.inicio.Apuntado
import app.balootv.escritorio.inicio.QuitadosSeguir
import app.balootv.escritorio.inicio.RecienVistas
import app.balootv.cerebro.catalogo.DondeVisto
import app.balootv.escritorio.inicio.EnCurso
import app.balootv.escritorio.inicio.EnSeguir
import app.balootv.escritorio.inicio.EpisodioFicha
import app.balootv.escritorio.inicio.FilaInicio
import app.balootv.escritorio.inicio.FilasInicio
import app.balootv.escritorio.inicio.Ids
import app.balootv.escritorio.inicio.Marca
import app.balootv.escritorio.inicio.Tipo
import app.balootv.escritorio.modelo.Tarjeta
import app.balootv.escritorio.reproductor.Reproductor
import app.balootv.escritorio.ui.ajustes.EstadoAjustes
import app.balootv.escritorio.ui.historial.EstadoHistorial
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

/** Las pestañas de la barra, las de la tele. */
enum class Pestana {
    INICIO, PELICULAS, SERIES, ANIME, MI_LISTA;

    val titulo: String
        get() = when (this) {
            INICIO -> Frases.navegacion.inicio
            PELICULAS -> Frases.catalogo.peliculas
            SERIES -> Frases.catalogo.series
            ANIME -> Frases.catalogo.anime
            MI_LISTA -> Frases.ficha.miLista
        }
}

/** Adónde se puede ir. Las pestañas, Buscar y Ajustes son raíces; la ficha se apila encima. */
sealed interface Destino {
    data class EnPestana(val pestana: Pestana) : Destino
    data object Buscar : Destino
    data object Ajustes : Destino
    /** [reproducir]: al abrirla, reproduce lo que toca (Seguir viendo). */
    data class Ficha(val tarjeta: Tarjeta, val episodio: EpisodioFicha? = null, val reproducir: Boolean = false) : Destino

    /** Las películas y series de una persona de «Dirección y reparto» de la ficha. */
    data class Persona(val persona: app.balootv.cerebro.catalogo.Persona) : Destino

    /** Todo lo visto en Trakt, desde Mi lista. */
    data object Historial : Destino
}

/** La pila de pantallas: Esc (o el botón de atrás) vuelve a la anterior. */
class Navegacion {
    val pila = mutableStateListOf<Destino>(Destino.EnPestana(Pestana.INICIO))
    val actual: Destino get() = pila.last()

    /**
     * Hasta dónde se bajó en cada ficha de la pila (la clave del primer elemento visible y su desplazamiento), para que
     * al volver de una persona o de otra ficha siga donde estaba. Por identidad: la misma ficha abierta otra vez empieza
     * arriba.
     */
    val posiciones = java.util.IdentityHashMap<Destino, Pair<Any, Int>>()

    /**
     * Las películas y series ya cargadas de cada persona de la pila: al volver de una de sus fichas, la
     * rejilla sale entera al momento y [posiciones] la deja donde estaba, como en el móvil. Se olvidan con ella.
     */
    val obrasPersona = java.util.IdentityHashMap<Destino, List<app.balootv.escritorio.modelo.Tarjeta>>()

    private var regionObras = RegionEnUso.actual

    /** Lo de [obrasPersona] para [d], si es de la región de ahora. En otra, los títulos y los carteles son otros. */
    fun obras(d: Destino): List<Tarjeta>? {
        if (regionObras != RegionEnUso.actual) { obrasPersona.clear(); regionObras = RegionEnUso.actual }
        return obrasPersona[d]
    }

    /** Lo que se cierra con Esc antes de volver atrás (un panel abierto): devuelve true si había algo que cerrar. */
    var capa: (() -> Boolean)? = null

    /**
     * Cuántas veces se ha ido a una raíz (una pestaña, Buscar o Ajustes). Mientras no cambia, la raíz es la misma visita:
     * al volver a ella desde una ficha, sus listas siguen donde estaban ([claveDeRaiz]). Ir a otra pestaña, o a la
     * misma desde la barra, es otra visita y empieza arriba.
     */
    var visita by mutableStateOf(0)
        private set

    /** Con qué clave guarda la raíz de ahora dónde están sus listas. */
    val claveDeRaiz: String get() = "raiz:$visita"

    fun ir(d: Destino) {
        capa = null
        if (d is Destino.Ficha || d is Destino.Persona || d is Destino.Historial) pila.add(d) else { pila.clear(); posiciones.clear(); obrasPersona.clear(); pila.add(d); visita++ }
    }

    /** [d] encima de lo que hay, para volver con Esc (Ajustes › Fuentes desde la ficha). */
    fun encima(d: Destino) {
        capa = null
        pila.add(d)
    }

    /** false si ya estaba en una raíz. */
    fun atras(): Boolean {
        if (capa?.invoke() == true) return true
        capa = null
        if (pila.size <= 1) return false
        val fuera = pila.removeAt(pila.lastIndex)
        posiciones.remove(fuera)
        obrasPersona.remove(fuera)
        return true
    }

    /** La pestaña que se ve subrayada en la barra (con una ficha encima, la de debajo). */
    val pestana: Pestana? get() = (pila.firstOrNull() as? Destino.EnPestana)?.pestana
}

/** El título señalado de una pantalla y su nota de IMDb, que llega un poco después (como en la tele). */
class Enfoque(private val app: Aplicacion, private val ambito: CoroutineScope) {
    var tarjeta by mutableStateOf<Tarjeta?>(null)
        private set
    var nota by mutableStateOf<Float?>(null)
        private set
    private var pidiendo: Job? = null

    /** Lo que toca en el sitio del título: su logotipo, su nombre o nada mientras se sabe. */
    var hueco by mutableStateOf<HuecoTitulo>(HuecoTitulo.Vacio)
        private set
    private val seguimiento = SeguimientoTitulo(ambito, app.buscadorLogo) { clave, h -> if (tarjeta?.claveTitulo == clave) hueco = h }

    fun enfocar(t: Tarjeta) {
        if (t.id == tarjeta?.id && t.serie == tarjeta?.serie) {
            // La misma serie en otra fila dice otra cosa («Temporada 3», «Sábado · T2 E13»): cambia la cabecera, no la nota.
            if (t.detalle != tarjeta?.detalle) tarjeta = t
            return
        }
        tarjeta = t
        hueco = seguimiento.mostrar(t, SeguimientoTitulo.ESPERA_PEDIR_MS)
        nota = null
        pidiendo?.cancel()
        pidiendo = ambito.launch {
            delay(250) // al pasar el ratón por encima de una fila no se pide la de cada cartel
            nota = app.notas.nota(t)
        }
    }

    fun limpiar() { tarjeta = null; nota = null; pidiendo?.cancel(); seguimiento.soltar(); hueco = HuecoTitulo.Vacio }
}

/** Seguir viendo con su imagen (el fondo de la película o de la serie, de TMDB). */
data class TarjetaSeguir(val en: EnSeguir, val fondo: String?, val cartel: String?)

/**
 * El Inicio: lo guardado se enseña al momento y, detrás, se rehace si es de ayer. Seguir viendo y Mi lista se cruzan con
 * las ideas al dibujar (lo que está en ellos no sale como idea).
 */
class EstadoInicio(private val app: Aplicacion, private val ambito: CoroutineScope) {
    /** Las filas como salen de lo guardado; las que se pintan son [filas]. */
    private var cargadas by mutableStateOf<List<FilaInicio>>(emptyList())

    /** Lo marcado como visto desde el menú con el programa abierto: sus carteles dejan de pintarse sin rehacer nada. */
    private var recienVistas by mutableStateOf(RecienVistas())
    private var recienDe: Long? = null

    /** Los números de TMDB de las series que se han dejado de seguir; null hasta que se leen del disco, y mientras no se pinta nada. */
    private var sinSeguir: Set<Int>? = null

    /** Las filas que se pintan: las cargadas sin lo recién visto. */
    val filas: List<FilaInicio> get() = recienVistas.enInicio(cargadas)

    /** Se ha marcado [t] como visto: su cartel se quita de las ideas y, con «Ocultar lo ya visto», de la fila de temporada. */
    fun marcarVisto(t: Tarjeta) {
        recienVistas = recienVistas.con(t, app.ajustes.valor.value.ocultarVistos)
    }

    /** La marca no ha llegado a guardarse: el cartel vuelve a su sitio. */
    fun devolverVisto(t: Tarjeta) {
        recienVistas = recienVistas.sin(t)
    }
    var seguir by mutableStateOf<List<TarjetaSeguir>>(emptyList())
        private set
    var cargando by mutableStateOf(true)
        private set
    val enfoque = Enfoque(app, ambito)
    private var trabajo: Job? = null

    /** La fila de temporada («Películas de Navidad»), la segunda del Inicio en sus fechas; null si hoy no hay. */
    private var deTemporada: Pair<String, FilaInicio>? = null
    private var temporadaCon: OpcionesCatalogo? = null
    private var temporadaDia: LocalDate? = null
    private var pidiendoTemporada: Job? = null

    /**
     * Pide la fila de temporada un segundo después de entrar, para no competir con Seguir viendo; una vez al día y otra
     * si cambian las opciones del catálogo. Si no llega (sin red), se queda la que hubiera y se reintenta al volver.
     */
    private fun pedirTemporada() {
        val opciones = app.ajustes.valor.value.opcionesCatalogo()
        val hoy = LocalDate.now()
        if (pidiendoTemporada?.isActive == true || opciones == temporadaCon && hoy == temporadaDia) return
        pidiendoTemporada = ambito.launch {
            delay(ESPERA_TEMPORADA_MS)
            val region = RegionEnUso.actual
            val p = runCatching { app.catalogo.deTemporada() }.getOrElse { return@launch }
            if (region != RegionEnUso.actual) return@launch
            if (p != null && p.tarjetas.isEmpty()) return@launch
            temporadaCon = opciones
            temporadaDia = hoy
            deTemporada = p?.let { it.id to FilaInicio(RecienVistas.CLAVE_TEMPORADA, it.titulo, it.tarjetas.take(POR_FILA_TEMPORADA)) }
            // La fila nueva ya trae o no lo visto según el ajuste de ahora: lo quitado a mano de ella no se arrastra (como en las pestañas).
            recienVistas = recienVistas.sinPestana()
            cargadas = conTemporada(cargadas.filterNot { it.clave == RecienVistas.CLAVE_TEMPORADA })
        }
    }

    private fun conTemporada(ideas: List<FilaInicio>): List<FilaInicio> {
        val (id, fila) = deTemporada ?: return ideas
        return ideas.take(1) + fila.copy(titulo = Catalogo.tituloDeTemporada(id) ?: fila.titulo) + ideas.drop(1)
    }

    /** Todo se vuelve a pedir en la región nueva, y lo que venía de la otra ya no llega. */
    private fun otraRegion() {
        pidiendoTemporada?.cancel()
        deTemporada = null
        temporadaCon = null
        val abierto = trabajo != null
        trabajo?.cancel()
        cargadas = emptyList()
        seguir = emptyList()
        recienDe = null
        cargando = true
        enfoque.limpiar()
        if (abierto) refrescar()
    }

    init {
        ambito.launch { RegionEnUso.flujo.drop(1).collect { otraRegion() } }
        // Un Inicio que quedó a medias se rehace solo al rato: cuando llega, se pinta sin esperar a volver a entrar.
        ambito.launch {
            app.inicio.guardado.collect { g -> if (g != null && trabajo?.isActive != true) componer(seguir.map { EnCurso(it.en.id, it.en.serie) }) }
        }
        // Una serie que se deja de seguir o se vuelve a seguir, aquí o en la cuenta: sus estrenos se quitan o vuelven al momento.
        ambito.launch {
            app.sinSeguir.numeros.collect { n ->
                if (n == sinSeguir) return@collect
                sinSeguir = n
                componer(seguir.map { EnCurso(it.en.id, it.en.serie) })
            }
        }
        // Los nombres de las filas, «Temporada 2» y los días van escritos en ellas, así que con otro idioma se componen otra vez.
        ambito.launch { Frases.enUso.drop(1).collect { componer(seguir.map { EnCurso(it.en.id, it.en.serie) }) } }
    }

    fun refrescar() {
        pedirTemporada()
        if (trabajo?.isActive == true) return
        trabajo = ambito.launch {
            val region = RegionEnUso.actual
            cargando = cargadas.isEmpty()
            if (sinSeguir == null) sinSeguir = app.sinSeguir.numeros.first()
            app.sinSeguir.repasarAparte()
            val s = async { runCatching { app.seguir.cargar() }.getOrDefault(emptyList()) }
            launch { runCatching { app.miLista.refrescar() } }
            launch {
                runCatching { app.episodiosAMano.subir() }
                runCatching { app.historial.subirQuitadas() }
                runCatching { app.vistosCartel.refrescar() }
            }
            app.inicio.guardado.value?.let { componer(seguir.map { EnCurso(it.en.id, it.en.serie) }) }
            runCatching { app.inicio.asegurar() }
            val enSeguir = s.await()
            componer(enSeguir.map { EnCurso(it.id, it.serie) })
            val conImagenes = enSeguir.map { e -> async { conImagen(e) } }.awaitAll()
            if (region != RegionEnUso.actual) return@launch
            seguir = conImagenes
            cargando = false
        }
    }

    /** Lo quitado o marcado desde el menú del cartel sale ya, sin esperar a que se rehaga Seguir viendo. */
    fun olvidarSeguir(e: EnSeguir) {
        val clave = QuitadosSeguir.clave(e)
        seguir = seguir.filterNot { QuitadosSeguir.clave(it.en) == clave }
    }

    private fun componer(enCurso: List<EnCurso>) {
        val g = app.inicio.guardado.value?.takeIf { it.region == RegionEnUso.actual } ?: return
        val noSeSiguen = sinSeguir ?: return
        val enLista = app.miLista.titulos.value.map { Marca(if (it.serie) Tipo.SERIE else Tipo.PELICULA, Ids(it.tmdb, it.imdb, it.trakt)) }
        // Con las ideas rehechas (otro día), lo recién visto ya viene quitado de ellas.
        if (recienDe != g.refrescadaEn) {
            if (recienDe != null) recienVistas = RecienVistas()
            recienDe = g.refrescadaEn
        }
        cargadas = conTemporada(FilasInicio.de(g, enLista, enCurso, LocalDate.now(g.region.zona), noSeSiguen))
        // Como en la tele: al abrir, la cabecera enseña el primer título aunque el ratón no esté encima de ninguno.
        if (enfoque.tarjeta == null) filas.firstOrNull { it.tarjetas.isNotEmpty() }?.tarjetas?.first()?.let(enfoque::enfocar)
    }

    private companion object {
        const val ESPERA_TEMPORADA_MS = 1_000L
        const val POR_FILA_TEMPORADA = 20
    }

    private suspend fun conImagen(e: EnSeguir): TarjetaSeguir {
        val (enEspanol, ficha) = enCastellano(e, app.fichasTmdb) { imdb -> app.cinemeta.episodios(imdb)?.map { it.temporada to it.numero } }
        return TarjetaSeguir(enEspanol, ficha?.titulo?.fondo, ficha?.titulo?.cartel)
    }
}

/**
 * Una portada (Películas, Series o Anime): las filas del catálogo, página a página. En Películas y Series se puede ver
 * una sola plataforma ([plataforma], como los chips de la tele); entonces «Lo más visto del mes» es lo de esa plataforma. Si las opciones del catálogo cambiaron las filas desde
 * la última vez, al volver se cargan de nuevo. Con «Ocultar lo ya visto», si al arrancar lo visto de la cuenta llega
 * después que las filas, se cargan otra vez, una sola y sin que se note, mientras nadie haya movido nada ([haMovido]).
 */
class EstadoPortada(private val app: Aplicacion, private val ambito: CoroutineScope, val portada: Portada) {
    class Fila(val id: String, val tarjetas: List<Tarjeta>, val hayMas: Boolean, val siguiente: Int, val cargando: Boolean) {
        val titulo: String get() = ConfigCatalogo.fila(id)?.titulo ?: id
    }

    /** La de lo que se ve: de ella son las plataformas de los chips. */
    private var region by mutableStateOf(RegionEnUso.actual)

    /** La plataforma elegida en los chips; null: todas. Va antes que [filas], que la lee al crearse. */
    var plataforma by mutableStateOf<Plataforma?>(null)
        private set
    var filas by mutableStateOf<List<Fila>>(vacias())
        private set
    var fallo by mutableStateOf(false)
        private set
    /** El anime se pide sin plataformas: no tiene sentido filtrarlo por ellas. */
    val ofreceFiltro: Boolean get() = portada != Portada.ANIME
    val plataformas: List<Plataforma> get() = ConfigCatalogo.plataformas(region)
    val enfoque = Enfoque(app, ambito)

    /** Lo marcado como visto desde el menú con «Ocultar lo ya visto»: sus carteles dejan de pintarse hasta la siguiente carga. */
    private var recienVistas by mutableStateOf(RecienVistas())

    /** Las filas que se pintan: las cargadas sin lo recién visto. Los carteles de la derecha ocupan el sitio. */
    val pintadas: List<Fila>
        get() = filas.map { f ->
            val quedan = recienVistas.enFila(f.tarjetas, DondeVisto.PESTANA)
            if (quedan === f.tarjetas) f else Fila(f.id, quedan, f.hayMas, f.siguiente, f.cargando)
        }

    fun marcarVisto(t: Tarjeta) {
        recienVistas = recienVistas.con(t, app.ajustes.valor.value.ocultarVistos)
    }

    fun devolverVisto(t: Tarjeta) {
        recienVistas = recienVistas.sin(t)
    }

    private var empezado = false
    private var opciones: OpcionesCatalogo? = null
    private var carga: Job? = null
    /** Sube con cada carga: una página siguiente pedida antes (con otra plataforma) no se pega a las filas nuevas. */
    private var generacion = 0

    /** El repaso del arranque: se hace una vez y nunca después de que alguien mueva o elija algo. */
    private var repasada = false
    private var movido = false
    private var espera: Job? = null
    /** Con una plataforma recién elegida y su lista de lo más visto aún haciéndose: al acabar, la fila se completa. */
    private var completar: Job? = null

    /** La persona ha bajado por las filas o ha recorrido una: ya no se le cambia nada debajo. */
    fun haMovido() {
        movido = true
    }

    private fun vacias() = app.catalogo.filas(portada, conPlataforma = plataforma != null).map { Fila(it.id, emptyList(), true, 0, true) }

    init {
        ambito.launch { RegionEnUso.flujo.drop(1).collect { otraRegion(it) } }
    }

    /** En otra región las plataformas y las filas son otras: se empieza por todas. */
    private fun otraRegion(nueva: RegionContenido) {
        region = nueva
        plataforma = null
        enfoque.limpiar()
        if (empezado) cargar(forzar = true) else filas = vacias()
    }

    private fun extra() = plataforma?.let { mapOf("plataforma" to it.id.toString()) }.orEmpty()

    fun elegirPlataforma(p: Plataforma?) {
        if (p == plataforma) return
        plataforma = p
        cargar(forzar = true)
    }

    /** [repaso]: la carga del arranque repetida con lo visto ya llegado; las filas de ahora se quedan hasta tener las nuevas. */
    fun cargar(forzar: Boolean = false, repaso: Boolean = false) {
        val ahora = app.ajustes.valor.value.opcionesCatalogo()
        if (empezado && !forzar && ahora == opciones) return
        // Solo la primera carga es la del arranque: cualquier otra (plataforma, ajustes, reintento) ya no se repasa.
        if (empezado && !repaso) repasada = true
        empezado = true
        opciones = ahora
        val pedidas = vacias()
        if (!repaso) {
            fallo = false
            filas = pedidas
            // Una carga nueva ya trae o no lo visto según el ajuste: lo quitado a mano no se arrastra.
            recienVistas = RecienVistas()
        }
        carga?.cancel()
        espera?.cancel()
        if (!repaso) completar?.cancel()
        generacion++
        val elegida = plataforma
        carga = ambito.launch {
            val extra = extra()
            // La primera vez, la lista de lo más visto de la plataforma puede no estar entera: se guarda su trabajo.
            val lista = if (elegida != null && !repaso) runCatching { app.catalogo.prepararMasVisto(portada, conPlataforma = true) }.getOrNull() else null
            val paginas = pedidas.map { f -> async { runCatching { app.catalogo.fila(f.id, 0, extra) }.getOrNull() } }.awaitAll()
            val llenas = pedidas.zip(paginas).map { (f, p) -> Fila(f.id, p?.tarjetas.orEmpty(), p?.hayMas == true, p?.siguiente ?: 0, false) }
            if (repaso && (movido || llenas.all { it.tarjetas.isEmpty() })) return@launch
            filas = llenas
            fallo = filas.all { it.tarjetas.isEmpty() }
            val enfocada = enfoque.tarjeta
            // Tras el repaso, si el título de la cabecera ya no está (era uno visto), pasa al primero.
            if (enfocada == null || repaso && filas.none { f -> f.tarjetas.any { it.id == enfocada.id } }) {
                filas.firstOrNull { it.tarjetas.isNotEmpty() }?.tarjetas?.first()?.let(enfoque::enfocar)
            }
            if (!repaso) repasarVistos(llenas, ahora)
            // Con las filas ya puestas, la lista larga de lo más visto por plataforma se va haciendo por detrás (solo
            // para quien filtra por plataforma). Con una elegida, si la lista seguía a medias, al acabar se completa.
            if (elegida == null) runCatching { app.catalogo.prepararMasVisto(portada) }
            else if (lista?.isActive == true) completar = ambito.launch {
                lista.join()
                if (!movido) cargar(forzar = true, repaso = true)
            }
        }
    }

    /** Si las filas se cargaron antes de que llegara lo visto de la cuenta, se cargan otra vez: una sola, y sin mover a nadie. */
    private fun repasarVistos(puestas: List<Fila>, con: OpcionesCatalogo) {
        if (!con.ocultarVistos) repasada = true
        if (repasada || movido) return
        espera = ambito.launch {
            val llegaron = EsperaVistos.enFilas(app.vistosCartel.claves) { v ->
                puestas.any { f -> f.tarjetas.any { EnTuLista.contiene(v, it.serie, it.id, it.imdb) } }
            }
            repasada = true
            if (llegaron && !movido) cargar(forzar = true, repaso = true)
        }
    }

    /** La página siguiente de una fila, si la hay (al acercarse al final). */
    fun mas(id: String) {
        val f = filas.firstOrNull { it.id == id }?.takeIf { it.hayMas && !it.cargando } ?: return
        movido = true
        cambiar(id) { Fila(it.id, it.tarjetas, it.hayMas, it.siguiente, true) }
        val g = generacion
        val extra = extra()
        ambito.launch {
            val p = runCatching { app.catalogo.fila(id, f.siguiente, extra) }.getOrNull()
            if (g != generacion) return@launch
            cambiar(id) {
                val nuevas = (it.tarjetas + p?.tarjetas.orEmpty()).distinctBy { t -> t.id }
                Fila(it.id, nuevas, p?.hayMas == true, p?.siguiente ?: it.siguiente, false)
            }
        }
    }

    private fun cambiar(id: String, f: (Fila) -> Fila) { filas = filas.map { if (it.id == id) f(it) else it } }
}

/** Una lista propia de Trakt en Mi lista: su nombre y sus carteles. */
data class FilaPropia(val id: Long, val nombre: String, val tarjetas: List<Tarjeta>)

/**
 * Mi lista con sus carteles (la watchlist trae el nombre; el cartel y la sinopsis, la ficha de TMDB) y, debajo, las
 * listas propias de Trakt, una fila cada una.
 */
class EstadoMiLista(private val app: Aplicacion, private val ambito: CoroutineScope) {
    var tarjetas by mutableStateOf<List<Tarjeta>>(emptyList())
        private set
    var listas by mutableStateOf<List<FilaPropia>>(emptyList())
        private set
    var cargando by mutableStateOf(true)
        private set
    val enfoque = Enfoque(app, ambito)
    private val fichas = ConcurrentHashMap<String, Tarjeta>()
    private var abierta = false

    init {
        ambito.launch {
            RegionEnUso.flujo.drop(1).collect {
                tarjetas = emptyList()
                listas = emptyList()
                enfoque.limpiar()
                if (abierta) refrescar()
            }
        }
    }

    fun refrescar() {
        abierta = true
        if (tarjetas.isEmpty() && listas.isEmpty()) cargando = true
        ambito.launch {
            pintar()
            runCatching { app.miLista.refrescar() }
            pintar()
            cargando = false
        }
    }

    private suspend fun pintar() {
        val region = RegionEnUso.actual
        val suyas = conFichas(app.miLista.titulos.value, region)
        if (region != RegionEnUso.actual) return
        tarjetas = suyas
        val propias = app.miLista.listas.map { l -> FilaPropia(l.id, l.nombre, conFichas(l.titulos, region)) }
        if (region == RegionEnUso.actual) listas = propias
    }

    private suspend fun conFichas(lista: List<Apuntado>, region: RegionContenido): List<Tarjeta> {
        return lista.map { a -> ambito.async { enUnaRegion(region) { conFicha(a, a.id + a.serie + region.enClave) } } }.awaitAll()
    }

    /** Solo se recuerda la que llegó entera: sin red se enseña el nombre que haya y la próxima vez se vuelve a pedir. */
    private suspend fun conFicha(a: Apuntado, clave: String): Tarjeta {
        fichas[clave]?.let { return it }
        val ficha = a.tmdb?.let { app.fichasTmdb.ficha(if (a.serie) Tipo.SERIE else Tipo.PELICULA, it) }
            ?: return Tarjeta(a.id, a.serie, a.nombre, detalle = a.anio?.toString(), imdb = a.imdb)
        val tarjeta = FilasInicio.tarjeta(ficha.titulo)?.copy(imdb = a.imdb) ?: Tarjeta(a.id, a.serie, a.nombre)
        if (!ficha.incompleta) fichas[clave] = tarjeta
        return tarjeta
    }
}

/** Buscar: películas y series de TMDB en el idioma de la región, mientras se escribe (con una pausa corta). */
class EstadoBuscar(private val app: Aplicacion, private val ambito: CoroutineScope) {
    var texto by mutableStateOf("")
        private set
    var peliculas by mutableStateOf<List<Tarjeta>>(emptyList())
        private set
    var series by mutableStateOf<List<Tarjeta>>(emptyList())
        private set
    var buscando by mutableStateOf(false)
        private set
    var fallo by mutableStateOf(false)
        private set
    val enfoque = Enfoque(app, ambito)
    private var trabajo: Job? = null

    init {
        // Lo buscado se vuelve a pedir en la región nueva, y lo que venía de la otra ya no llega.
        ambito.launch {
            RegionEnUso.flujo.drop(1).collect {
                enfoque.limpiar()
                peliculas = emptyList()
                series = emptyList()
                escribir(texto)
            }
        }
    }

    fun escribir(nuevo: String) {
        texto = nuevo
        trabajo?.cancel()
        if (nuevo.isBlank()) { peliculas = emptyList(); series = emptyList(); buscando = false; fallo = false; return }
        trabajo = ambito.launch {
            delay(350)
            buscando = true
            val p = async { runCatching { app.catalogo.fila(CatalogoBalooTV.BUSCAR_PELICULAS, 0, mapOf("search" to nuevo)) }.getOrNull() }
            val s = async { runCatching { app.catalogo.fila(CatalogoBalooTV.BUSCAR_SERIES, 0, mapOf("search" to nuevo)) }.getOrNull() }
            val (rp, rs) = p.await() to s.await()
            peliculas = rp?.tarjetas.orEmpty()
            series = rs?.tarjetas.orEmpty()
            fallo = rp == null && rs == null
            buscando = false
        }
    }
}

/** Todos los estados de las pantallas, vivos mientras el programa está abierto: volver a una pestaña es inmediato. */
class Estados(val app: Aplicacion, val ambito: CoroutineScope) {
    val navegacion = Navegacion()
    val reproductor by lazy { Reproductor(app) }

    /** La ficha que se ve ahora (para el recorrido de pruebas). */
    @Volatile var fichaAbierta: app.balootv.escritorio.ui.ficha.EstadoFicha? = null
    val inicio = EstadoInicio(app, ambito)
    val portadas = Portada.entries.associateWith { EstadoPortada(app, ambito, it) }
    val miLista = EstadoMiLista(app, ambito)
    val buscar = EstadoBuscar(app, ambito)
    val ajustes = EstadoAjustes(app, ambito)
    val historial = EstadoHistorial(app, ambito)

    /** El menú de los carteles: tras aplicar algo, Inicio y Mi lista se rehacen. */
    /**
     * Una película se marca como vista desde el menú ([marcada]) o la marca no ha llegado a guardarse: su cartel se va
     * al momento de las filas que no muestran lo visto (las ideas del Inicio, siempre; Películas, Series, Anime y la
     * fila de temporada, con «Ocultar lo ya visto») o vuelve a su sitio.
     */
    fun cambiarVisto(t: Tarjeta, marcada: Boolean) {
        if (marcada) { inicio.marcarVisto(t); portadas.values.forEach { it.marcarVisto(t) } }
        else { inicio.devolverVisto(t); portadas.values.forEach { it.devolverVisto(t) } }
    }

    val menu = EstadoMenuCartel(app, ambito, alVisto = ::cambiarVisto, desmarcar = historial::quitar) { accion, enSeguir ->
        if (enSeguir != null && (accion == AccionCartel.QUITAR_DE_SEGUIR ||
                accion == AccionCartel.MARCAR_VISTA)) inicio.olvidarSeguir(enSeguir)
        // Seguir o no una serie solo cambia sus estrenos, que el Inicio quita y pone solo.
        if (accion !in setOf(AccionCartel.IR_A_FICHA, AccionCartel.DEJAR_DE_SEGUIR, AccionCartel.VOLVER_A_SEGUIR)) {
            inicio.refrescar()
            miLista.refrescar()
        }
    }

    init { ambito.launch { historial.avisos.collect(menu::avisar) } }
}
