package app.balootv.escritorio.reproductor

import app.balootv.cerebro.addons.FallosFuentes
import app.balootv.escritorio.datos.Carpetas
import app.balootv.cerebro.Busqueda
import app.balootv.cerebro.Hallazgo
import app.balootv.cerebro.MotorFuentes
import app.balootv.cerebro.fuentes.AvisoIdioma
import app.balootv.cerebro.fuentes.Candidato
import app.balootv.cerebro.fuentes.ComprobacionesIdioma
import app.balootv.cerebro.fuentes.Comprobado
import app.balootv.cerebro.fuentes.Eleccion
import app.balootv.cerebro.fuentes.LineasFuente
import app.balootv.cerebro.fuentes.mostrables
import app.balootv.cerebro.fuentes.Preferencias
import app.balootv.cerebro.fuentes.Puntuado
import app.balootv.cerebro.fuentes.IntentosFuente
import app.balootv.cerebro.fuentes.AlmacenListaNegra
import app.balootv.cerebro.fuentes.HuellaEnlace
import app.balootv.cerebro.fuentes.ListaNegraFuentes
import app.balootv.cerebro.fuentes.MotivoDescarte
import app.balootv.cerebro.fuentes.TextoSinEleccion
import app.balootv.cerebro.reproduccion.Avance
import app.balootv.cerebro.reproduccion.ClienteIntroDb
import app.balootv.cerebro.reproduccion.ClienteSubtitulos
import app.balootv.cerebro.reproduccion.CuentaSiguiente
import app.balootv.cerebro.reproduccion.AjusteImagen
import app.balootv.cerebro.reproduccion.DesfaseSubtitulos
import app.balootv.cerebro.reproduccion.Oferta
import app.balootv.cerebro.reproduccion.Saltos
import app.balootv.cerebro.reproduccion.SaltosAnime
import app.balootv.cerebro.reproduccion.SaltosDelVideo
import app.balootv.cerebro.reproduccion.SubtituloExterno
import app.balootv.cerebro.reproduccion.SubtitulosCastellano
import app.balootv.cerebro.reproduccion.SubtitulosDeFuera
import app.balootv.cerebro.reproduccion.LecturaEnVivo
import app.balootv.cerebro.reproduccion.EleccionPistas
import app.balootv.cerebro.reproduccion.VisibilidadSalto
import app.balootv.cerebro.servicio.Resolucion
import app.balootv.cerebro.servicio.Servicio
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** En qué está el reproductor. */
sealed interface Fase {
    data object Buscando : Fase
    data object Preparando : Fase
    data object Reproduciendo : Fase
    /**
     * [causa] en llano; [cambiar]: hay otras fuentes que probar; [irAFuentes]: puede faltar una fuente con castellano,
     * y se ofrece ir a Ajustes › Fuentes.
     */
    data class Fallo(val causa: String, val cambiar: Boolean, val irAFuentes: Boolean = false) : Fase
}

/** Donde se guardan los subtítulos de fuera ya leídos, en la carpeta temporal; se vacía al arrancar (`Main.kt`). */
fun carpetaSubtitulos(): java.io.File = java.io.File(System.getProperty("java.io.tmpdir"), "BalooTV-subtitulos")

/** Lo más que se espera a los nombres en castellano antes de buscar la fuente. */
private const val COMPLETAR_MS = 4_000L

data class EstadoReproductor(
    val titulo: String,
    val subtitulo: String?,
    val fondo: String?,
    /** El logo del título: la pantalla de carga lo enseña en lugar del nombre, como la tele. */
    val logo: String? = null,
    /**
     * Si el título y el episodio ya están en castellano ([CompletarPeticion]): hasta entonces la pantalla de carga no los
     * enseña, para que no salgan un momento en inglés.
     */
    val nombresListos: Boolean = false,
    val fase: Fase = Fase.Buscando,
    val pausa: Boolean = false,
    val cargando: Boolean = true,
    val posicionS: Double = 0.0,
    val duracionS: Double = 0.0,
    val buferS: Double = 0.0,
    val volumen: Double = 100.0,
    val audios: List<Opcion> = emptyList(),
    val subtitulos: List<Opcion> = emptyList(),
    val oferta: Oferta = Oferta.Ninguna,
    /** Si [oferta] se ve: el botón de saltar se va solo a los 10 s y vuelve con los controles ([VisibilidadSalto]). */
    val ofertaVisible: Boolean = false,
    /** La línea de la fuente que suena («4K HDR10 · Castellano AC-3»). */
    val fuente: String? = null,
    /** Las fuentes para «Cambiar enlace», sin repetir la misma publicación. */
    val fuentes: List<Puntuado> = emptyList(),
    val urlFuente: String? = null,
    /** La URL de la que pondría sola la app: arriba en «Cambiar enlace», aunque suene otra. */
    val recomendada: String? = null,
    /** El audio de verdad de la que suena («Castellano AC-3»), para su fila en «Cambiar enlace». */
    val audioFuente: String? = null,
    /** El grupo de publicación con el que se vio el episodio anterior (`PeticionReproduccion.grupoDelAnterior`). */
    val grupoAnterior: String? = null,
    /** Hay más de un servicio: cada fila de «Cambiar enlace» dice el suyo. */
    val variosServicios: Boolean = false,
    val anime: Boolean = false,
    /** Con la fuente elegida en la ficha, la lista de «Cambiar enlace» se está buscando aparte. */
    val buscandoFuentes: Boolean = false,
    /** Esa búsqueda aparte no trajo nada (sin red, fuentes caídas): el panel deja reintentar. */
    val listaFallida: Boolean = false,
    /** La fuente que eligió la app resultó no traer castellano y no queda otra segura: sigue, pero se dice. */
    val avisoIdioma: String? = null,
    /** El nombre del servicio en uso, para «TorBox tiene que prepararla». */
    val servicio: String = "TorBox",
    /** Hay un episodio después. */
    val haySiguiente: Boolean = false,
    /** Se terminó (sin siguiente): la ventana se cierra. */
    val terminado: Boolean = false,
    /** Los subtítulos a mano: positivo, más tarde; negativo, antes (`DesfaseSubtitulos`). */
    val desfaseSubtitulosMs: Long = 0,
    /** Cómo llena la imagen la ventana; se recuerda para lo siguiente que se vea. */
    val ajusteImagen: AjusteImagen = AjusteImagen.AJUSTAR,
    /** Cuántas veces se ha pasado de episodio: los paneles abiertos se cierran al cambiar (`PanelAbierto`). */
    val cambiosEpisodio: Int = 0,
    /** Una línea que se quita sola («Enlace descartado»). */
    val aviso: String? = null,
)

/**
 * La reproducción de una [PeticionReproduccion] en el PC (el `ReproductorViewModel` del móvil con mpv): busca la fuente
 * con el motor de `:cerebro` si no viene elegida, la resuelve en el servicio, la abre en mpv, pone el castellano con
 * [PistasMpv], salta sola de fuente si la elegida no abre, ofrece saltar la intro y el siguiente episodio y cuenta el
 * progreso a [Seguimiento] (punto para retomar y aviso a Trakt).
 */
class Controlador(
    peticionInicial: PeticionReproduccion,
    private val mpv: MotorMpv,
    private val motor: MotorFuentes,
    private val datosFuentes: DatosFuentes,
    private val openSubtitles: ClienteSubtitulos,
    private val introDb: ClienteIntroDb,
    private val seguimiento: Seguimiento,
    private val buscadorSiguiente: BuscadorSiguiente,
    private val preferencias: () -> Preferencias,
    private val ambito: CoroutineScope,
    /** Los servicios puestos, en orden: para saltar de uno a otro. */
    private val ordenServicios: () -> List<Servicio> = { emptyList() },
    /** El nombre del primer servicio, para los textos cuando no se sabe de cuál es la fuente. */
    private val primerServicio: () -> String = { "TorBox" },
    /** El modo de imagen guardado, con el que se abre. */
    ajusteInicial: AjusteImagen = AjusteImagen.AJUSTAR,
    /** Guarda el modo elegido para lo siguiente (`ajustes.json`). */
    private val guardarAjuste: (AjusteImagen) -> Unit = {},
    /** Los nombres en castellano y el logo, antes de buscar. */
    private val completar: CompletarPeticion = CompletarPeticion { it },
    /** AniSkip para las series de anime (null: solo IntroDB). */
    saltosAnime: SaltosAnime? = null,
    /** Dónde se guardan los enlaces apartados a mano (null: no se guardan, solo en las pruebas). */
    private val listaNegra: AlmacenListaNegra? = null,
) {
    /** El servicio de lo que suena (con varios, el de su fuente); si no se sabe, el primero. */
    private fun servicio(): String = elegido?.servicio?.nombre ?: primerServicio()

    var peticion: PeticionReproduccion = peticionInicial
        private set

    private val _estado = MutableStateFlow(EstadoReproductor(peticion.titulo, peticion.subtitulo, peticion.fondo, peticion.logo, servicio = servicio()))

    /** Las peticiones ya completadas ([completar]), por su clave: otra fuente del mismo episodio no las repite. */
    private val completadas = HashSet<String>()
    val estado: StateFlow<EstadoReproductor> = _estado.asStateFlow()

    private var hallazgo: Hallazgo? = null
    private var busquedaHecha: Busqueda? = null
    private var preferenciasHechas: Preferencias? = null
    private var elegido: Candidato? = null
    private var lineaFuente: String? = null
    private var urlAddon: String? = peticion.urlAddon
    private var urlVideo: String? = null
    /** IntroDB y, en series de anime, AniSkip con la duración real (regla común de saltos). */
    private val saltosVideo = SaltosDelVideo(saltosAnime)
    private val saltos: Saltos get() = saltosVideo.actuales
    private var externos: List<SubtituloExterno> = emptyList()
    private var pistasPuestas = false

    /** La fuente que suena la eligió la app (no a mano): si resulta no traer castellano, se salta a otra. */
    private var eleccionAutomatica = false
    private var externoAnadido = false
    /** Lo que se va leyendo de las pistas de texto del vídeo mientras suenan (regla común, punto 1). */
    private val vivo = LecturaEnVivo()

    /** Lo que puso la app sola: `1:<id de mpv>` o `externo:<id>`; null si nada o lo cambió el usuario. */
    @Volatile private var subPuestoSolo: String? = null
    private var audioCastellano = false

    private var descartadoSiguiente = false
    private val visibilidadSalto = VisibilidadSalto()
    private val cuenta = CuentaSiguiente()
    @Volatile private var controlesVisibles = true
    private var empezado = false
    /** Abrir y salir sin ver nada no avisa a la cuenta ni le sube el punto (la regla común, como el móvil). */
    private val vistos = AvisosDeVisto()
    private var renovado = false
    /** Mientras se pide un enlace nuevo tras un corte: mpv está a 0 y no cuenta como avance. */
    private var renovando = false
    /** Lo último que sonó de verdad (mpv pone 0 al abrir otra dirección). */
    private var ultimaPosS = 0.0
    private var ultimaDurS = 0.0
    private var saltando = false
    /** El salto solo de esta búsqueda: enlaces fallidos, servicios caídos y cuántos saltos van. */
    private var intentos = IntentosFuente(emptyList())
    private var carga: Job? = null
    /** La búsqueda de la lista de «Cambiar enlace» que va aparte (con el enlace elegido en la ficha). */
    private var listaAparte: Job? = null
    /** Lo leído de las pistas antes de saber qué fuente de la lista es la que suena (se apunta al llegar la lista). */
    private var comprobadoSinElegido: Comprobado? = null

    init {
        mpv.imagen(ajusteInicial)
        _estado.update { it.copy(ajusteImagen = ajusteInicial) }
        ambito.launch { mpv.estado.collect(::alCambiarMpv) }
        mpv.alTexto = ::alTextoSubtitulos
        mpv.alTextoLeido = ::alTextoLeido
        ambito.launch { vigilar() }
        empezar()
    }

    // ── Carga ───────────────────────────────────────────────────────────────────────────────────────────────────

    private fun empezar(fuente: Puntuado? = null) {
        // El enlace elegido a mano en la ficha (el de la petición) cuenta como elegido a mano: no salta solo (como el
        // móvil).
        val automatica = (fuente == null && (urlAddon == null || urlAddon != peticion.urlAddon)) || saltando
        saltando = false
        eleccionAutomatica = automatica
        carga?.cancel()
        listaAparte?.cancel()
        listaAparte = null
        comprobadoSinElegido = null
        pistasPuestas = false
        externoAnadido = false
        vivo.olvidar()
        // mpv guarda la segunda pista de un vídeo al siguiente: se quita, y se elige otra con las pistas nuevas.
        mpv.leerPista(null)
        leyendo = null
        subPuestoSolo = null
        empezado = false
        vistos.otroEnlace()
        renovado = false
        renovando = false
        // Sin dirección no se da por empezado: un aviso rezagado del vídeo de antes no cuenta como el nuevo (ni su
        // duración vale para los saltos de anime).
        urlVideo = null
        ultimaPosS = 0.0
        ultimaDurS = 0.0
        descartadoSiguiente = false
        cuenta.reiniciar()
        saltosVideo.parar()
        mpv.parar()
        // Otra fuente u otro episodio es otro vídeo: los subtítulos a mano vuelven a cero (mpv guarda el ajuste).
        mpv.desfaseSubtitulos(0)
        _estado.update {
            it.copy(
                titulo = peticion.titulo, subtitulo = peticion.subtitulo, fondo = peticion.fondo, logo = peticion.logo,
                nombresListos = peticion.clave in completadas,
                fase = if (fuente == null && urlAddon == null) Fase.Buscando else Fase.Preparando,
                oferta = Oferta.Ninguna, posicionS = 0.0, duracionS = 0.0, audios = emptyList(), subtitulos = emptyList(),
                haySiguiente = peticion.siguiente != null, terminado = false, desfaseSubtitulosMs = 0,
                buscandoFuentes = false, listaFallida = false, avisoIdioma = null,
            )
        }
        carga = ambito.launch {
            if (peticion.clave !in completadas) {
                // Con un tope: si TMDB tarda, se busca igual con lo que había.
                // Una cancelación (otro episodio con N) no se traga: si no, se daría por completada la petición nueva.
                peticion = withTimeoutOrNull(COMPLETAR_MS) {
                    try { completar.completar(peticion) } catch (c: kotlinx.coroutines.CancellationException) { throw c } catch (_: Exception) { null }
                } ?: peticion
                completadas += peticion.clave
                _estado.update { it.copy(titulo = peticion.titulo, subtitulo = peticion.subtitulo, logo = peticion.logo, nombresListos = true) }
            }
            peticion.episodio?.takeIf { peticion.siguiente == null }?.let { e ->
                runCatching { buscadorSiguiente.despues(peticion, e) }.getOrNull()?.let {
                    peticion = peticion.copy(siguiente = it)
                    _estado.update { s -> s.copy(haySiguiente = true) }
                }
            }
            val p = peticion
            val pasos = async { runCatching { introDb.saltos(p.imdb, p.episodio?.temporada, p.episodio?.episodio) }.getOrDefault(Saltos()) }
            // En anime, el episodio de MyAnimeList se busca ya; AniSkip, en cuanto mpv sepa la duración.
            saltosVideo.empezar(ambito, p.anime, p.imdb, p.episodio?.temporada, p.episodio?.episodio)
            val guardado = async { if (p.posicionMs != null) null else runCatching { seguimiento.progresoGuardado(p) }.getOrNull() }

            if (fuente != null) {
                elegir(fuente)
            } else if (urlAddon != null && hallazgo == null) {
                // Llega con el enlace elegido en la ficha: la lista de «Cambiar enlace» se busca aparte, sin frenar el
                // vídeo, y la fuente que suena se reconoce en ella (como el móvil).
                _estado.update { it.copy(buscandoFuentes = true, listaFallida = false, urlFuente = urlAddon) }
                listaAparte = buscarListaAparte(p, urlAddon)
            } else if (urlAddon == null) {
                val busqueda = runCatching { datosFuentes.busqueda(p) }.getOrElse { p.busqueda() }
                val pref = preferencias()
                val h = runCatching { motor.buscar(busqueda, pref, p.bingeGroup) }.getOrElse {
                    fallar("No se pudo preguntar a las fuentes (${it.message ?: "sin conexión"}).", cambiar = false)
                    return@launch
                }
                hallazgo = h
                intentos = IntentosFuente(ordenServicios())
                busquedaHecha = busqueda
                preferenciasHechas = pref
                val mejor = (h.eleccion as? Eleccion.Elegido)?.mejor?.candidato?.enlace?.url
                _estado.update {
                    it.copy(
                        fuentes = LineasFuente.sinRepetir(h.eleccion.mostrables, mejor), recomendada = mejor, grupoAnterior = p.grupoDelAnterior,
                        variosServicios = ordenServicios().size > 1, anime = p.anime,
                    )
                }
                when (val e = h.eleccion) {
                    is Eleccion.Elegido -> elegir(e.mejor)
                    is Eleccion.SinEleccion -> {
                        val causa = when {
                            e.lista.isEmpty() && h.fallos.isNotEmpty() ->
                                TextoSinEleccion.Causa(FallosFuentes.texto(h.fallos), irAFuentes = false)
                            e.lista.isEmpty() && h.fallos.isEmpty() && falta() != null -> TextoSinEleccion.Causa(falta()!!, irAFuentes = false)
                            else -> TextoSinEleccion.causa(p.titulo, e.motivo, servicio())
                        }
                        fallar(causa.texto, cambiar = e.mostrables.isNotEmpty(), irAFuentes = causa.irAFuentes)
                        return@launch
                    }
                }
            }
            _estado.update { it.copy(fase = Fase.Preparando) }
            // Lo de fuera se pide ya, con el nombre del fichero que va a sonar, mientras el servicio lo prepara; se
            // bajan y se leen unos pocos (regla común de subtítulos).
            val c = elegido
            // Lo que va llegando, por si la espera de abajo se acaba antes de leerlos todos.
            val parcial = java.util.concurrent.atomic.AtomicReference<List<SubtituloExterno>>(emptyList())
            val subs = async {
                SubtitulosDeFuera.preparar(
                    openSubtitles, p.imdb, p.episodio?.temporada, p.episodio?.episodio,
                    c?.enlace?.filename, c?.enlace?.videoSize ?: c?.bytes, carpetaSubtitulos(),
                    avance = { parcial.set(it) },
                )
            }
            val url = when (val r = runCatching { motor.resolverUrl(urlAddon!!, elegido?.servicio) }.getOrElse { Resolucion.Fallo("Sin conexión con ${servicio()}.", Resolucion.Alcance.RED) }) {
                is Resolucion.Lista -> r.url
                Resolucion.NoEnCache -> {
                    if (automatica && saltarDeFuente(r)) return@launch
                    val causa = "Este enlace aún no está en ${servicio()}. Elige otro en «Cambiar enlace»."
                    // Una fuente elegida a mano dice su propio fallo, no el del correo de antes.
                    fallar(if (automatica) intentos.textoFinal(causa, r) else causa, cambiar = true)
                    return@launch
                }
                is Resolucion.Fallo -> {
                    // Sin red no se salta; un fallo de la cuenta salta al siguiente servicio (IntentosFuente); el
                    // bloqueo por correo de AllDebrid y el vídeo de error, al enlace siguiente.
                    if (automatica && saltarDeFuente(r)) return@launch
                    fallar(if (automatica) intentos.textoFinal(r.causa, r) else r.causa, cambiar = _estado.value.fuentes.size > 1)
                    return@launch
                }
            }
            saltosVideo.introDb(withTimeoutOrNull(2_500) { pasos.await() } ?: Saltos())
            // Si no da tiempo a todos, lo leído hasta entonces; lo demás se deja de pedir.
            externos = withTimeoutOrNull(4_000) { subs.await() } ?: parcial.get().also { subs.cancel() }
            val progreso = withTimeoutOrNull(3_000) { guardado.await() }
            urlVideo = url
            mpv.abrir(romperParaProbar(url), inicio(p.posicionMs, progreso))
        }
    }

    private fun buscarListaAparte(p: PeticionReproduccion, elegida: String?): Job = ambito.launch {
        val busqueda = runCatching { datosFuentes.busqueda(p) }.getOrElse { p.busqueda() }
        val pref = preferencias()
        val encontrado = try { motor.buscar(busqueda, pref, p.bingeGroup) } catch (c: kotlinx.coroutines.CancellationException) { throw c } catch (_: Exception) { null }
        // Cancelada (otra fuente u otro episodio), la búsqueda nueva lleva ya su propia marca.
        ensureActive()
        _estado.update { it.copy(buscandoFuentes = false) }
        if (urlAddon != elegida || hallazgo != null) return@launch
        // Sin lista (sin red, fuentes caídas): el panel deja reintentar.
        _estado.update { it.copy(listaFallida = encontrado == null) }
        val h = encontrado ?: return@launch
        hallazgo = h
        intentos = IntentosFuente(ordenServicios())
        busquedaHecha = busqueda
        preferenciasHechas = pref
        // En mostrables, no en lista: la elegida puede ser de lo que está en duda o de la versión original.
        val esta = h.eleccion.mostrables.firstOrNull { it.candidato.enlace?.url == elegida }
        if (esta != null && elegido == null) {
            elegido = esta.candidato
            lineaFuente = SinDirecciones.limpiar(esta.linea)
            comprobadoSinElegido?.let { ComprobacionesIdioma.guardar(esta.candidato, it) }
        }
        val leido = comprobadoSinElegido?.takeIf { esta != null }
        comprobadoSinElegido = null
        val linea = lineaFuente
        // Elegida a mano: si sus pistas ya dijeron latino o sin español, su fila lo dice y deja de ser la recomendada.
        val mostrables = LineasFuente.sinRepetir(h.eleccion.mostrables, elegida)
            .let { l -> if (leido != null && esta != null) ComprobacionesIdioma.corregirLista(l, esta.candidato, leido, automatica = false) else l }
        val cambiada = mostrables.firstOrNull { it.candidato == esta?.candidato }?.idioma.let { it != null && it != esta?.idioma }
        _estado.update {
            it.copy(
                fuentes = mostrables, urlFuente = elegida,
                fuente = it.fuente ?: linea?.let { l -> LineasFuente.conAudio(l, it.audioFuente, p.anime) },
                recomendada = (h.eleccion as? Eleccion.Elegido)?.mejor?.candidato?.enlace?.url?.takeIf { u -> !(cambiada && u == elegida) },
                grupoAnterior = p.grupoDelAnterior,
                variosServicios = ordenServicios().size > 1, anime = p.anime,
            )
        }
    }

    /** «Reintentar» en el panel de «Cambiar enlace» cuando la lista no llegó. */
    fun reintentarLista() {
        if (hallazgo != null || listaAparte?.isActive == true) return
        _estado.update { it.copy(buscandoFuentes = true, listaFallida = false) }
        listaAparte = buscarListaAparte(peticion, urlAddon)
    }

    /** «Seguir así» en el aviso de [EstadoReproductor.avisoIdioma]. */
    fun descartarAvisoIdioma() {
        _estado.update { it.copy(avisoIdioma = null) }
    }

    /**
     * «No es este título» o «No está en castellano» en «Cambiar enlace»: el enlace que suena se aparta (no vuelve a
     * salir ni a elegirse hasta restablecerlo en Ajustes) y se salta al siguiente que el programa elegiría solo. true
     * si ha saltado; si no hay a cuál, sigue sonando y se dice que se elija otro.
     */
    fun descartarEnlace(motivo: MotivoDescarte): Boolean {
        // Por la huella de lo que suena; con el enlace elegido en la ficha y la lista aún sin llegar, por su dirección.
        val huella = elegido?.let(HuellaEnlace::de) ?: urlAddon ?: return false
        val temporada = peticion.episodio?.temporada
        val episodio = peticion.episodio?.episodio
        listaNegra?.apartar(huella, temporada, episodio) ?: ListaNegraFuentes.apartar(huella, temporada, episodio)
        val url = urlAddon
        _estado.update { e ->
            e.copy(
                fuentes = e.fuentes.filterNot { ListaNegraFuentes.contiene(it.candidato, temporada, episodio) },
                recomendada = e.recomendada.takeIf { it != url },
            )
        }
        // Es una tanda nueva: los topes del salto vuelven a empezar, pero lo que ya falló se sigue recordando.
        if (intentos.sinOrden) intentos = IntentosFuente(ordenServicios()) else intentos.nuevaTanda()
        val saltado = saltarDeFuente(Resolucion.Fallo(motivo.aviso))
        avisarUnRato(if (saltado) motivo.aviso else motivo.avisoSinSalto)
        return saltado
    }

    private var quitarAviso: Job? = null

    private fun avisarUnRato(texto: String) {
        _estado.update { it.copy(aviso = texto) }
        quitarAviso?.cancel()
        quitarAviso = ambito.launch {
            delay(AVISO_MS)
            _estado.update { if (it.aviso == texto) it.copy(aviso = null) else it }
        }
    }

    private var faltaFn: () -> String? = { null }
    private fun falta() = faltaFn()

    /**
     * Para decir qué falta (fuentes, la clave o fuentes de este servicio) en vez de «no hay nada en castellano» cuando
     * no se pudo preguntar a ninguna fuente.
     */
    fun faltaSi(f: () -> String?) {
        faltaFn = f
    }

    private fun elegir(f: Puntuado) {
        elegido = f.candidato
        urlAddon = f.candidato.enlace?.url
        lineaFuente = SinDirecciones.limpiar(f.linea)
        _estado.update { it.copy(fuente = lineaFuente, urlFuente = urlAddon, audioFuente = null) }
    }

    /**
     * La fuente elegida sola no va ([r]): otra del mismo servicio y, agotado ese, del siguiente; con un fallo de la
     * cuenta, el servicio entero fuera. Sin red, no ([IntentosFuente]).
     */
    private fun saltarDeFuente(r: Resolucion = Resolucion.Fallo("El vídeo no se pudo abrir")): Boolean {
        val h = hallazgo ?: return false
        val c = elegido ?: return false
        val otra = intentos.tras(c, r, h.eleccion.lista, busquedaHecha?.peticion ?: return false, preferenciasHechas ?: return false)
            ?: return false
        cambiarFuente(otra, sola = true)
        return true
    }

    /**
     * Solo en desarrollo (`balootv.prueba.romper=1`): la primera fuente se abre con una dirección que no responde, para
     * ver de verdad el salto a otra. En el programa instalado no hace nada.
     */
    private var rotas = 0
    private fun romperParaProbar(url: String): String {
        if (!Carpetas.esDesarrollo()) return url
        val cuantas = System.getProperty("balootv.prueba.romper")?.toIntOrNull() ?: 0
        return if (rotas < cuantas) { rotas++; "http://127.0.0.1:9/rota.mkv" } else url
    }

    /**
     * Lo que traen las pistas de verdad se apunta por la huella del enlace (regla común, sección 4). Si la fuente que
     * eligió la app no trae audio en castellano (o solo latino), se salta a la siguiente segura sin preguntar, igual que
     * cuando un enlace falla. true si ha saltado. Si no queda otra segura, sigue sonando y se avisa. Con el
     * enlace elegido en la ficha y la lista aún sin llegar, lo leído se apunta cuando llegue ([buscarListaAparte]).
     */
    private fun comprobarIdioma(audios: List<app.balootv.cerebro.reproduccion.Pista>): Boolean {
        if (peticion.anime) return false
        val comprobado = ComprobacionesIdioma.de(audios) ?: return false
        val c = elegido ?: run { comprobadoSinElegido = comprobado; return false }
        ComprobacionesIdioma.guardar(c, comprobado)
        if (comprobado != Comprobado.LATINO && comprobado != Comprobado.SIN_ESPANOL) return false
        // Elegida por la app, sale de la lista; elegida a mano, se queda con su idioma de verdad. En las dos, deja de
        // ser la recomendada, y lo apuntado hace que no se vuelva a recomendar ni a decir «Castellano».
        val url = c.enlace?.url
        _estado.update { e ->
            e.copy(
                fuentes = ComprobacionesIdioma.corregirLista(e.fuentes, c, comprobado, eleccionAutomatica),
                recomendada = e.recomendada.takeIf { it != url },
            )
        }
        if (!eleccionAutomatica) return false
        if (saltarDeFuente(Resolucion.Fallo("Este enlace no trae audio en castellano."))) return true
        _estado.update { it.copy(avisoIdioma = AvisoIdioma.texto(comprobado)) }
        return false
    }

    private fun fallar(causa: String, cambiar: Boolean, irAFuentes: Boolean = false) {
        _estado.update { it.copy(fase = Fase.Fallo(SinDirecciones.enTexto(causa), cambiar, irAFuentes), cargando = false) }
    }

    // ── Lo que llega de mpv ─────────────────────────────────────────────────────────────────────────────────────

    private var pausaAntes = false

    private fun alCambiarMpv(e: EstadoMpv) {
        val texto = peticion.textoFuente ?: elegido?.texto
        // Sin dirección aún, las pistas son de un aviso rezagado del vídeo de antes: ni se ponen ni se comprueban.
        if (e.pistas.isNotEmpty() && !pistasPuestas && urlVideo != null) {
            pistasPuestas = true
            if (comprobarIdioma(PistasMpv.audiosComoPistas(e.pistas))) return
            val inicial = EleccionPistas.alEmpezar(PistasMpv.audiosComoPistas(e.pistas), texto, peticion.anime, audioAnime = (preferenciasHechas ?: preferencias()).audioAnime)
            audioCastellano = inicial.castellano
            inicial.pista?.indice?.let(mpv::audio)
            val puesta = PistasMpv.subtitulos(e.pistas, externos, audioCastellano, vivo.lecturas)
            if (!externoAnadido) {
                externoAnadido = true
                // Todos los descargados de la lista van ya a mpv, para probar otro sin salir del vídeo.
                PistasMpv.paraAnadir(externos).forEach { x ->
                    mpv.anadirSubtitulos(x.fichero ?: x.url, PistasMpv.tituloExterno(x.id), "spa", poner = x.id == puesta.externo)
                }
            }
            if (puesta.externo == null) ponerSubtitulos(puesta.subtitulos)
            subPuestoSolo = puesta.externo?.let { "externo:$it" } ?: puesta.subtitulos?.let { "1:$it" }
        }
        if (pistasPuestas && urlVideo != null) ajustarLectura(e.pistas)
        val fase = _estado.value.fase
        if (!e.cargando && !empezado && e.fin == null && urlVideo != null && fase is Fase.Preparando) {
            // El «empezar» de la cuenta no va aquí: lo decide [vistos] cuando se haya visto algo.
            empezado = true
            _estado.update { it.copy(fase = Fase.Reproduciendo) }
        }
        if (renovando && !e.cargando && e.fin == null && e.posicionS > 0) renovando = false
        if (!renovando && e.posicionS > 0) ultimaPosS = e.posicionS
        if (!renovando && e.duracionS > 0) ultimaDurS = e.duracionS
        if (empezado && !renovando && e.duracionS > 0) saltosVideo.duracion(ambito, (e.duracionS * 1000).toLong())
        if (empezado && !renovando) {
            val p = progreso(e)
            when (vistos.estado(e.posicionS, e.pausa, pausaAntes)) {
                AvisosDeVisto.Aviso.EMPEZAR -> avisar { seguimiento.empezar(peticion, p) }
                AvisosDeVisto.Aviso.PAUSAR -> avisar { seguimiento.pausar(peticion, p) }
                null -> Unit
            }
        }
        pausaAntes = e.pausa
        val audioQueSuena = PistasMpv.audioQueSuena(e.pistas, texto, peticion.anime)
        _estado.update {
            it.copy(
                pausa = e.pausa, cargando = e.cargando, posicionS = e.posicionS, duracionS = e.duracionS, buferS = e.bufer,
                volumen = e.volumen,
                audios = PistasMpv.opcionesAudio(e.pistas, texto, peticion.anime),
                subtitulos = if (e.pistas.isEmpty()) emptyList() else PistasMpv.opcionesSubtitulos(e.pistas, externos, vivo.lecturas),
                fuente = lineaFuente?.let { l -> LineasFuente.conAudio(l, audioQueSuena, peticion.anime) } ?: it.fuente,
                audioFuente = audioQueSuena,
            )
        }
        when (val fin = e.fin) {
            null -> Unit
            // Con keep-open, mpv también da por acabado el vídeo cuando la conexión se corta: solo es el final de
            // verdad si estaba a punto de acabar; si no, es un corte.
            Fin.Terminado -> when {
                renovando -> enlaceNuevoFallido("se cortó la conexión")
                !empezado -> Unit
                alFinal(ultimaPosS, ultimaDurS) -> terminar()
                else -> errorAlReproducir(Fin.Error("se cortó la conexión", antesDeEmpezar = false))
            }
            is Fin.Error -> if (renovando) enlaceNuevoFallido(fin.causa) else errorAlReproducir(fin)
        }
    }

    private fun errorAlReproducir(fin: Fin.Error) {
        if (_estado.value.fase is Fase.Fallo) return
        val automatica = elegido != null && peticion.urlAddon == null
        if (fin.antesDeEmpezar) {
            if (automatica && saltarDeFuente()) return
            fallar("No se pudo abrir el vídeo de este enlace (${fin.causa}).", cambiar = _estado.value.fuentes.size > 1)
            return
        }
        // Los enlaces del servicio caducan: se pide otro al addon y se sigue donde iba (una vez).
        val url = urlAddon
        if (!renovado && url != null) {
            renovado = true
            renovando = true
            val pos = ultimaPosS
            carga?.cancel()
            // En `carga`: si mientras tanto se elige otro enlace, empezar() la cancela y no se abre el enlace viejo.
            carga = ambito.launch {
                when (val r = runCatching { motor.resolverUrl(url, elegido?.servicio) }.getOrNull()) {
                    is Resolucion.Lista -> {
                        urlVideo = r.url
                        mpv.abrir(r.url, "%.1f".format(java.util.Locale.ROOT, pos))
                    }
                    else -> {
                        renovando = false
                        guardarPunto()
                        fallar("Se ha cortado el vídeo (${fin.causa}).", cambiar = _estado.value.fuentes.size > 1)
                    }
                }
            }
            return
        }
        guardarPunto()
        fallar("Se ha cortado el vídeo (${fin.causa}).", cambiar = _estado.value.fuentes.size > 1)
    }

    /** El enlace renovado tampoco suena: se guarda el punto y se prueba otra fuente o se explica. */
    private fun enlaceNuevoFallido(causa: String) {
        if (!renovando) return
        renovando = false
        guardarPunto()
        if (elegido != null && peticion.urlAddon == null && saltarDeFuente()) return
        fallar("Se ha cortado el vídeo ($causa).", cambiar = _estado.value.fuentes.size > 1)
    }

    private fun terminar() {
        if (peticion.siguiente != null && !descartadoSiguiente) siguiente()
        else {
            guardarPunto(final = true, progresoForzado = 100.0)
            _estado.update { it.copy(terminado = true) }
        }
    }

    private suspend fun vigilar() {
        while (ambito.isActive) {
            // Mientras se pide un enlace nuevo, mpv está a 0: nada de cuentas ni botones con esa posición.
            if (renovando) { delay(500); continue }
            val s = _estado.value
            val posMs = (s.posicionS * 1000).toLong()
            val durMs = (s.duracionS * 1000).toLong()
            // Rebobinar por delante de la cuenta cerrada la deja volver a salir al llegar otra vez.
            if (descartadoSiguiente && empezado && !Avance.descarteSigue(posMs, durMs, saltos)) descartadoSiguiente = false
            val oferta = if (empezado) cuenta.oferta(posMs, durMs, saltos, peticion.siguiente != null, descartadoSiguiente) else Oferta.Ninguna
            val visible = visibilidadSalto.visible(oferta, controlesVisibles, ahoraMs())
            if (oferta != s.oferta || visible != s.ofertaVisible) _estado.update { it.copy(oferta = oferta, ofertaVisible = visible) }
            if (oferta is Oferta.Siguiente && oferta.segundos == 0 && !s.pausa) siguiente()
            delay(500)
        }
    }

    // ── Lo que pide la pantalla ─────────────────────────────────────────────────────────────────────────────────

    fun alternarPausa() {
        if (_estado.value.fase is Fase.Reproduciendo && !renovando) mpv.alternarPausa()
    }

    fun saltar(segundos: Double) = mpv.saltar(segundos)
    fun irA(segundos: Double) = mpv.saltarA(segundos)
    fun volumen(v: Double) = mpv.volumen(v)
    fun elegirAudio(id: Int) = mpv.audio(id)
    fun elegirSubtitulos(id: Int?) {
        // Elegida a mano: deja de ser «la que puso la app».
        subPuestoSolo = null
        ponerSubtitulos(id)
    }

    /** La pista que se está leyendo sin enseñarla (la segunda de mpv); null, ninguna. */
    private var leyendo: Int? = null

    /** Pone [id] en pantalla; si era la que se leía aparte, deja de leerse así (mpv no deja la misma en las dos). */
    private fun ponerSubtitulos(id: Int?) {
        if (id != null && id == leyendo) {
            mpv.leerPista(null)
            leyendo = null
        }
        mpv.subtitulos(id)
    }

    /**
     * Lee aparte, sin enseñarla, la pista «Castellano» del vídeo que aún no se sabe qué es: así una de
     * traductor o latina se aparta aunque solo suenen los forzados. Una cada vez; al decidirse, la siguiente.
     */
    private fun ajustarLectura(pistas: List<PistaMpv>) {
        val toca = PistasMpv.aLeer(pistas, vivo.lecturas)
        if (toca == leyendo) return
        leyendo = toca
        mpv.leerPista(toca)
    }

    /** Una línea de la pista que se lee aparte (llega del hilo de mpv). */
    private fun alTextoLeido(id: Int, linea: String) {
        ambito.launch {
            val pistas = mpv.estado.value.pistas
            // Solo si la que mpv dice que se lee es aún aquella de la que salió la línea (al cambiar, llega antes el texto).
            if (pistas.none { it.id == id && it.leyendo }) return@launch
            val p = PistasMpv.internaQueSeLee(pistas) ?: return@launch
            apuntar(p, linea, pistas)
        }
    }

    /**
     * Una línea de subtítulos en pantalla (llega del hilo de mpv): si es de una pista del vídeo, se apunta; si con ella
     * resulta latina o automática, se elige otra vez según la regla.
     */
    private fun alTextoSubtitulos(linea: String) {
        ambito.launch {
            val pistas = mpv.estado.value.pistas
            val p = PistasMpv.internaQueSuena(pistas) ?: return@launch
            apuntar(p, linea, pistas)
        }
    }

    /** Apunta una línea de [p] (en pantalla o leída aparte); si la delata y la puso la app sola, se elige otra vez. */
    private fun apuntar(p: app.balootv.cerebro.reproduccion.Pista, linea: String, pistas: List<PistaMpv>) {
        val clave = SubtitulosCastellano.clave(p)
        val delata = vivo.apuntar(clave, linea.lines())
        // Decidida (sea lo que sea), se pasa a leer la siguiente.
        ajustarLectura(pistas)
        if (!delata) return
        // Elegida a mano se quita también: ni lo latino ni lo automático se ofrecen, y quedaría puesta sin fila en el panel.
        if (subPuestoSolo == clave || PistasMpv.internaQueSuena(pistas) == p) {
            val puesta = PistasMpv.subtitulos(pistas, externos, audioCastellano, vivo.lecturas)
            val id = puesta.externo?.let { PistasMpv.externo(pistas, it)?.id } ?: puesta.subtitulos
            subPuestoSolo = puesta.externo?.let { "externo:$it" } ?: id?.let { "1:$it" }
            ponerSubtitulos(id)
        }
        _estado.update { it.copy(subtitulos = PistasMpv.opcionesSubtitulos(pistas, externos, vivo.lecturas)) }
    }
    fun adelantarSubtitulos() = desfase(DesfaseSubtitulos.adelantar(_estado.value.desfaseSubtitulosMs))
    fun retrasarSubtitulos() = desfase(DesfaseSubtitulos.retrasar(_estado.value.desfaseSubtitulosMs))
    fun restablecerSubtitulos() = desfase(0)

    /** Otro modo de imagen (el panel o la tecla I): mpv lo pone al momento y se guarda para lo siguiente. */
    fun imagen(a: AjusteImagen) {
        if (a == _estado.value.ajusteImagen) return
        mpv.imagen(a)
        _estado.update { it.copy(ajusteImagen = a) }
        guardarAjuste(a)
    }

    fun siguienteImagen() = imagen(_estado.value.ajusteImagen.siguiente())

    private fun desfase(ms: Long) {
        mpv.desfaseSubtitulos(ms)
        _estado.update { it.copy(desfaseSubtitulosMs = ms) }
    }
    fun reintentar() {
        intentos = IntentosFuente(ordenServicios())
        if (hallazgo == null) urlAddon = peticion.urlAddon
        empezar(fuente = _estado.value.fuentes.firstOrNull { it.candidato.enlace?.url == urlAddon }?.takeIf { hallazgo != null })
    }

    fun cambiarFuente(f: Puntuado) = cambiarFuente(f, sola = false)

    private fun cambiarFuente(f: Puntuado, sola: Boolean) {
        saltando = sola
        val pos = if (empezado) (ultimaPosS * 1000).toLong() else peticion.posicionMs
        guardarPunto()
        peticion = peticion.copy(posicionMs = pos, textoFuente = f.candidato.texto, bingeGroup = f.candidato.bingeGroup)
        empezar(f)
    }

    fun ofertaPulsada() {
        when (val o = _estado.value.oferta) {
            is Oferta.Saltar -> mpv.saltarExactoA(o.hastaMs / 1000.0)
            is Oferta.Siguiente -> siguiente()
            Oferta.Ninguna -> Unit
        }
    }

    fun descartarSiguiente() {
        descartadoSiguiente = true
        _estado.update { it.copy(oferta = Oferta.Ninguna, ofertaVisible = false) }
    }

    /** La pantalla avisa de si los controles están a la vista: con ellos vuelve el botón de saltar. */
    fun controlesVisibles(visibles: Boolean) {
        controlesVisibles = visibles
        val o = _estado.value.oferta
        _estado.update { it.copy(ofertaVisible = visibilidadSalto.visible(o, visibles, ahoraMs())) }
    }

    private fun ahoraMs() = System.nanoTime() / 1_000_000

    fun siguiente() {
        val s = peticion.siguiente ?: return
        guardarPunto(final = true)
        vistos.otroTitulo()
        // Ya, antes de buscar: lo que enseñaba un panel abierto era del episodio que se deja.
        _estado.update { it.copy(cambiosEpisodio = it.cambiosEpisodio + 1) }
        carga?.cancel()
        carga = ambito.launch {
            val despues = runCatching { buscadorSiguiente.despues(peticion, s) }.getOrNull()
            val grupo = elegido?.bingeGroup ?: peticion.bingeGroup
            peticion = peticion.paraEpisodio(s, despues, grupo)
            urlAddon = null
            hallazgo = null
            elegido = null
            lineaFuente = null
            intentos = IntentosFuente(ordenServicios())
            _estado.update { it.copy(fuente = null, urlFuente = null, fuentes = emptyList()) }
            empezar()
        }
    }

    /** Al cerrar la ventana: guarda el punto (o lo da por visto) y avisa a Trakt. Espera a que se haya contado. */
    suspend fun salir() {
        if (!empezado) return
        empezado = false
        val p = peticion
        val pr = Avance.progreso((ultimaPosS * 1000).toLong(), (ultimaDurS * 1000).toLong())
        // Abrir y salir sin ver nada no toca el punto: subirlo otra vez lo dejaría como recién visto.
        if (!vistos.alSalir(ultimaPosS)) return
        // Detrás de los avisos que aún no han llegado, para no adelantarse a ellos.
        withContext(NonCancellable) { withTimeoutOrNull(5_000) { AVISOS.avisar { seguimiento.parar(p, pr) }.await() } }
    }

    private fun guardarPunto(final: Boolean = false, progresoForzado: Double? = null) {
        if (!empezado) return
        val p = peticion
        val pr = progresoForzado ?: progreso(EstadoMpv(posicionS = ultimaPosS, duracionS = ultimaDurS))
        empezado = false
        // «Reintentar» o «Cambiar enlace» después de un corte siguen desde aquí, no desde donde se pidió al abrir.
        if (!final && ultimaPosS > 0) peticion = peticion.copy(posicionMs = (ultimaPosS * 1000).toLong())
        // Sin haber visto nada no se sube; el final de verdad (llegó a los créditos) se cuenta siempre.
        if (!vistos.alSalir(ultimaPosS) && progresoForzado == null) return
        avisar { if (final) seguimiento.parar(p, pr) else seguimiento.pausar(p, pr) }
    }

    private fun progreso(e: EstadoMpv) = Avance.progreso((e.posicionS * 1000).toLong(), (e.duracionS * 1000).toLong())

    private fun avisar(accion: suspend () -> Unit) {
        AVISOS.avisar(accion)
    }

    companion object {
        /** A cuántos segundos del final un «fin de fichero» de mpv es el final de verdad. */
        private const val FINAL_S = 20.0
        /** Lo que dura a la vista una línea de aviso («Enlace descartado»). */
        private const val AVISO_MS = 4_000L
        /** Una sola cola para todo el programa: el «parar» de un vídeo va antes que el «empezar» del siguiente. */
        private val AVISOS = AvisosEnOrden(CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO))

        /** Si [posicionS] está a punto de acabar (sin duración conocida, nunca). */
        fun alFinal(posicionS: Double, duracionS: Double): Boolean = duracionS > 0 && posicionS >= duracionS - FINAL_S

        /**
         * Dónde empieza mpv: en [posicionMs] si se pidió; si no, en el [progreso] guardado (en %) salvo que apenas se
         * empezó o ya pasó del límite de «Seguir viendo» (las reglas de [Avance]); null es el principio.
         */
        fun inicio(posicionMs: Long?, progreso: Double?): String? {
            if (posicionMs != null) return if (posicionMs > 0) "%.1f".format(java.util.Locale.ROOT, posicionMs / 1000.0) else null
            if (progreso == null || progreso >= Avance.SEGUIR_HASTA || progreso < 0.5) return null
            return "%.2f%%".format(java.util.Locale.ROOT, progreso)
        }
    }
}
