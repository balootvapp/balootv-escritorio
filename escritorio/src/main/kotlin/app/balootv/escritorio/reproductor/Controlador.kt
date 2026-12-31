package app.balootv.escritorio.reproductor

import app.balootv.cerebro.addons.FallosFuentes
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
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
import app.balootv.cerebro.fuentes.RegistroIdioma
import app.balootv.cerebro.fuentes.TextoSinEleccion
import app.balootv.cerebro.fuentes.TitulosTmdb
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.idioma.IdiomaPista
import app.balootv.cerebro.reproduccion.Acompasador
import app.balootv.cerebro.reproduccion.AlmacenPistas
import app.balootv.cerebro.reproduccion.Avance
import app.balootv.cerebro.reproduccion.EleccionAMano
import app.balootv.cerebro.reproduccion.EnlaceElegido
import app.balootv.cerebro.reproduccion.EnlaceEnCurso
import app.balootv.cerebro.reproduccion.EnlacesElegidos
import app.balootv.cerebro.reproduccion.LoQueSeVe
import app.balootv.cerebro.reproduccion.AvisoSinSubtitulos
import app.balootv.cerebro.reproduccion.FrasesPistas
import app.balootv.cerebro.reproduccion.IdiomasDelVideo
import app.balootv.cerebro.reproduccion.PistasDelVideo
import app.balootv.cerebro.reproduccion.ClienteIntroDb
import app.balootv.cerebro.reproduccion.ClienteSubtitulos
import app.balootv.cerebro.reproduccion.SiguienteDelVideo
import app.balootv.cerebro.reproduccion.AjusteImagen
import app.balootv.cerebro.reproduccion.ColocacionSubtitulos
import app.balootv.cerebro.reproduccion.CopiaQueSuena
import app.balootv.cerebro.reproduccion.PistaDelMkv
import app.balootv.cerebro.reproduccion.DesfaseSubtitulos
import app.balootv.cerebro.reproduccion.RetrasoPuesto
import app.balootv.cerebro.reproduccion.RetrasosDeSubtitulos
import app.balootv.cerebro.reproduccion.Oferta
import app.balootv.cerebro.reproduccion.Saltos
import app.balootv.cerebro.reproduccion.SaltosAnime
import app.balootv.cerebro.reproduccion.SaltosDelVideo
import app.balootv.cerebro.reproduccion.SinSubtitulos
import app.balootv.cerebro.reproduccion.SubtituloExterno
import app.balootv.cerebro.reproduccion.SubtitulosCastellano
import app.balootv.cerebro.reproduccion.SubtitulosDeFuera
import app.balootv.cerebro.reproduccion.LecturaEnVivo
import app.balootv.cerebro.reproduccion.VisibilidadSalto
import app.balootv.cerebro.servicio.Resolucion
import app.balootv.cerebro.servicio.Servicio
import app.balootv.escritorio.ui.ficha.EstadoFuentes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalTime

/** En qué está el reproductor. */
sealed interface Fase {
    data object Buscando : Fase
    data object Preparando : Fase
    data object Reproduciendo : Fase
    /**
     * [causa] en llano; [cambiar]: hay otras fuentes que probar; [irAFuentes]: puede faltar una fuente con castellano,
     * y se ofrece ir a Ajustes › Fuentes.
     */
    data class Fallo(val escrito: Escrito, val cambiar: Boolean, val irAFuentes: Boolean = false) : Fase {
        val causa: String get() = escrito.texto
    }
}

/** Donde se guardan los subtítulos de fuera ya leídos, en la carpeta temporal; se vacía al arrancar (`Main.kt`). */
fun carpetaSubtitulos(): java.io.File = java.io.File(System.getProperty("java.io.tmpdir"), "BalooTV-subtitulos")

/** Lo más que se espera a los nombres en castellano antes de buscar la fuente. */
private const val COMPLETAR_MS = 4_000L

/** Lo más que se espera a los subtítulos de fuera antes de poner el vídeo. */
private const val ESPERA_SUBTITULOS_MS = 4_000L

/** Los enlaces del siguiente episodio, con su rótulo («T1 · E3 · Título»). */
data class EligiendoSiguiente(val titulo: String, val lista: EstadoFuentes)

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
    /** Los de otro idioma, que van plegados tras «Ver otros idiomas» y solo se ponen a mano. */
    val otrosSubtitulos: List<Opcion> = emptyList(),
    /** Por qué no hay subtítulos completos del idioma que se busca; null si los hay. */
    val sinSubtitulos: SinSubtitulos? = null,
    /** El vídeo ya suena y aún se leen subtítulos de fuera. */
    val buscandoSubtitulos: Boolean = false,
    /** El idioma con el que se abrió lo que se ve. No cambia hasta abrir otra cosa. */
    val idiomas: IdiomasDelVideo = idiomasEnUso(),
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
    /** Lo que se ve se rodó en español. Solo cambia las frases buscando latino. */
    val rodadaEnEspanol: Boolean = false,
    /** Hay más de un servicio: cada fila de «Cambiar enlace» dice el suyo. */
    val variosServicios: Boolean = false,
    val anime: Boolean = false,
    /** Con la fuente elegida en la ficha, la lista de «Cambiar enlace» se está buscando aparte. */
    val buscandoFuentes: Boolean = false,
    /** Esa búsqueda aparte no trajo nada (sin red, fuentes caídas): el panel deja reintentar. */
    val listaFallida: Boolean = false,
    /** La fuente que eligió la app resultó no traer castellano y no queda otra segura: sigue, pero se dice. */
    val avisoIdioma: Escrito? = null,
    /** El nombre del servicio en uso, para «TorBox tiene que prepararla». */
    val servicio: String = "TorBox",
    /** Hay un episodio después. */
    val haySiguiente: Boolean = false,
    /** Con «Preguntar siempre», los enlaces del siguiente episodio, que se eligen sin quitar lo que suena. */
    val eligiendo: EligiendoSiguiente? = null,
    /** «T1 · E3 · Título» del que va después, cuando se pregunta «¿Sigues viendo?». */
    val siguiente: String? = null,
    /** Se terminó (sin siguiente, o nadie contesta a «¿Sigues viendo?»): la ventana se cierra. */
    val terminado: Boolean = false,
    /** Los subtítulos a mano: positivo, más tarde; negativo, antes (`DesfaseSubtitulos`). */
    val desfaseSubtitulosMs: Long = 0,
    /** Cómo llena la imagen la ventana; se recuerda para lo siguiente que se vea. */
    val ajusteImagen: AjusteImagen = AjusteImagen.AJUSTAR,
    /** Cuántas veces se ha pasado de episodio: los paneles abiertos se cierran al cambiar (`PanelAbierto`). */
    val cambiosEpisodio: Int = 0,
    /** Una línea que se quita sola («Enlace descartado»). */
    val aviso: Escrito? = null,
) {
    /** [urlFuente] mientras suena o se prepara. Con el fallo a la vista ninguna fila de «Cambiar enlace» es la que suena. */
    val sonando: String? get() = urlFuente.takeIf { fase !is Fase.Fallo }
}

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
    /** El ajuste «Siguiente episodio automático», mirado cada vez. */
    private val siguienteAutomatico: () -> Boolean = { true },
    /** Dónde se guardan el audio y los subtítulos elegidos a mano en cada serie (null: no se guardan, solo en las pruebas). */
    pistasRecordadas: AlmacenPistas? = null,
    /** La hora de casa, para «¿Sigues viendo?», que de madrugada sale antes. */
    hora: () -> LocalTime = LocalTime::now,
    /** El enlace elegido a mano en cada película o episodio, para seguir con él (null: no se recuerda, solo en las pruebas). */
    private val enlacesElegidos: EnlacesElegidos? = null,
    /** El ajuste «Preguntar siempre», mirado cada vez. Con él, ni el siguiente ni el enlace que sustituye a otro se eligen solos. */
    private val preguntar: () -> Boolean = { false },
    /** Dónde se guardan los subtítulos adelantados o retrasados a mano (en las pruebas, solo mientras dura el reproductor). */
    private val retrasos: RetrasosDeSubtitulos = RetrasosDeSubtitulos(),
    /** Las pistas de subtítulos que trae el vídeo de una dirección, para medir con ellas los de fuera (null: no se sabe). */
    private val pistasDeSubtitulos: suspend (String) -> List<PistaDelMkv>? = { null },
) {
    /** El servicio de lo que suena (con varios, el de su fuente); si no se sabe, el primero. */
    private fun servicio(): String = elegido?.servicio?.nombre ?: primerServicio()

    var peticion: PeticionReproduccion = if (preguntar()) peticionInicial else peticionInicial.conElegido(enlacesElegidos, idiomasEnUso().contenido)
        private set

    /** El idioma en que se ve lo abierto. Se fija al abrir la ventana, y lo que está puesto lo conserva aunque se cambie el ajuste. */
    private var idiomas: IdiomasDelVideo = idiomasEnUso()
    private val contenido: IdiomaContenido get() = idiomas.contenido

    private val _estado = MutableStateFlow(EstadoReproductor(peticion.titulo, peticion.subtitulo, peticion.fondo, peticion.logo, idiomas = idiomas, servicio = servicio()))

    /** Las peticiones ya completadas ([completar]), por su clave: otra fuente del mismo episodio no las repite. */
    private val completadas = HashSet<String>()
    val estado: StateFlow<EstadoReproductor> = _estado.asStateFlow()

    private var hallazgo: Hallazgo? = null
    private var busquedaHecha: Busqueda? = null
    private val rodadaEnEspanol: Boolean get() = busquedaHecha?.takeIf { hallazgo != null }?.peticion?.titulos?.idiomaOriginal == "es"
    private var preferenciasHechas: Preferencias? = null

    /** Los títulos y el idioma en que se rodó, con la clave de lo que son. Deciden el audio original y qué otros subtítulos se ofrecen. */
    private val titulosDe = MutableStateFlow<Pair<String, TitulosTmdb>?>(null)
    private var elegido: Candidato? = null
    private var lineaFuente: Puntuado? = null
    private var urlAddon: String? = peticion.urlAddon
    private var urlVideo: String? = null
    /** IntroDB y, en series de anime, AniSkip con la duración real (regla común de saltos). */
    private val saltosVideo = SaltosDelVideo(saltosAnime)
    private val saltos: Saltos get() = saltosVideo.actuales
    private var externos: List<SubtituloExterno> = emptyList()
    /** Se ha preguntado por los de fuera y no ha contestado ninguna fuente. */
    @Volatile private var sinRespuesta = false
    /** Los de fuera que se están bajando para mpv, con su vídeo, por si se eligen dos veces. */
    private val bajando = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private var pistasPuestas = false
    /** Falta mirar si hay que poner la pista del idioma original ([ponerLaOriginal]). Una vez por vídeo, y nunca si se elige a mano. */
    @Volatile private var faltaLaOriginal = true

    /** La fuente que suena la eligió la app (no a mano): si resulta no traer castellano, se salta a otra. */
    private var eleccionAutomatica = false

    /** Al fallar, si se ofrece «Cambiar enlace». Elegido a mano, también con la lista aún llegando, que el panel la espera y deja reintentarla. */
    private val puedeCambiar: Boolean get() = !eleccionAutomatica || _estado.value.fuentes.size > 1
    private var externoAnadido = false
    /** Lo que se va leyendo de las pistas de texto del vídeo mientras suenan (regla común, punto 1). */
    private val vivo = LecturaEnVivo()

    /** Lo que puso la app sola: `1:<id de mpv>` o `externo:<id>`; null si nada o lo cambió el usuario. */
    @Volatile private var subPuestoSolo: String? = null
    /** Con el audio con el que se empezó bastan los subtítulos forzados. */
    private var bastanForzados = false

    /** La persona ha tocado los subtítulos de este vídeo, así que ya no hay nada que avisarle. */
    private var subsTocados = false
    private val avisoSinSubtitulos = AvisoSinSubtitulos()

    private val visibilidadSalto = VisibilidadSalto()
    @Volatile private var controlesVisibles = true

    /** El siguiente episodio (regla común). La cuenta se queda quieta con los controles, un panel o la ventana minimizada. */
    private val siguienteDelVideo = SiguienteDelVideo(hora)
    /** El vídeo está en pausa porque se ha preguntado «¿Sigues viendo?», y no porque la persona lo parase. */
    private var paradoParaPreguntar = false

    /** Lo elegido a mano en esta serie, que manda sobre las reglas de cada idioma. */
    private val aMano = EleccionAMano(pistasRecordadas)
    private var panelAbierto = false
    private var enSegundoPlano = false
    /** El vídeo está parado en su final, ya contado como visto, con la pastilla del siguiente esperando. */
    private var finContado = false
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
    /** Cuándo se recuerda y cuándo se olvida el enlace que se está abriendo. */
    private val enCurso = EnlaceEnCurso(enlacesElegidos)
    /** El salto solo de esta búsqueda: enlaces fallidos, servicios caídos y cuántos saltos van. */
    private var intentos = IntentosFuente(emptyList())
    /** Los enlaces que su fuente daba por preparados y el servicio ha dicho que no: su fila de «Cambiar enlace» lo dice. */
    private var sinPreparar: Set<String> = emptySet()
    private var carga: Job? = null
    /** La búsqueda de los enlaces del siguiente episodio, con «Preguntar siempre». */
    private var buscandoSiguiente: Job? = null
    /** La búsqueda de la lista de «Cambiar enlace» que va aparte (con el enlace elegido en la ficha). */
    private var listaAparte: Job? = null
    /** Lo leído de las pistas antes de saber qué fuente de la lista es la que suena (se apunta al llegar la lista). */
    private var comprobadoSinElegido: Comprobado? = null
    private var pausaAntes = false
    private var quitarAviso: Job? = null
    private var faltaFn: () -> String? = { null }
    /** Los enlaces que ya se han roto a propósito ([romperParaProbar]). */
    private var rotas = 0
    private val esperado = SubtituloEsperado()

    /** Mide los de fuera y corrige los que van adelantados o atrasados. */
    private val acompasador = Acompasador.conCliente(openSubtitles, carpetaSubtitulos())

    /** Lo que se está midiendo y de cuáles ([mirarCompas]). */
    private var compas: Job? = null
    private var compasDe: String? = null

    /** El de fuera que se ve; null si es del vídeo o no hay ninguno. */
    private var externoPuesto: SubtituloExterno? = null

    /** Dónde caen los que se ven, y de cuáles y con qué corrección es. */
    private var colocacion = ColocacionSubtitulos()
    private var colocadoPara: Any? = null
    /** La pista que se está leyendo sin enseñarla (la segunda de mpv); null, ninguna. */
    private var leyendo: Int? = null

    // El último de los campos, porque al construirse ya empieza a cargar y los usa. Ninguno se declara más abajo (`CamposTrasInitTest`).
    init {
        mpv.imagen(ajusteInicial)
        _estado.update { it.copy(ajusteImagen = ajusteInicial) }
        ambito.launch { mpv.estado.collect(::alCambiarMpv) }
        mpv.alTexto = ::alTextoSubtitulos
        mpv.alTextoLeido = ::alTextoLeido
        ambito.launch { vigilar() }
        empezar(aMano = peticion.elegidoAMano)
    }

    // ── Carga ───────────────────────────────────────────────────────────────────────────────────────────────────

    private fun conSinPreparar(lista: List<Puntuado>): List<Puntuado> = sinPreparar.fold(lista, LineasFuente::sinPreparar)

    /**
     * El servicio ya da el vídeo del enlace puesto: su fila deja de decir que hay que prepararlo. [elegido] cambia con ella, que se
     * buscan por igualdad ([ComprobacionesIdioma.corregirLista]).
     */
    private fun yaPreparada() {
        val url = urlAddon ?: return
        sinPreparar = sinPreparar - url
        elegido = elegido?.copy(enCache = true)
        _estado.update { it.copy(fuentes = LineasFuente.preparada(it.fuentes, url)) }
    }

    /** [aMano]: el enlace, si se acaba de tocar en la lista de la ficha o del reproductor. */
    private fun empezar(fuente: Puntuado? = null, aMano: EnlaceElegido? = null) {
        // El enlace elegido a mano en la ficha (el de la petición) cuenta como elegido a mano: no salta solo (como el
        // móvil).
        val automatica = (fuente == null && (urlAddon == null || urlAddon != peticion.urlAddon)) || saltando
        saltando = false
        eleccionAutomatica = automatica
        enCurso.abre(fuente?.candidato?.enlace?.url ?: urlAddon, aMano)
        carga?.cancel()
        listaAparte?.cancel()
        listaAparte = null
        comprobadoSinElegido = null
        pistasPuestas = false
        faltaLaOriginal = true
        externoAnadido = false
        vivo.olvidar()
        // mpv guarda la segunda pista de un vídeo al siguiente: se quita, y se elige otra con las pistas nuevas.
        mpv.leerPista(null)
        leyendo = null
        subPuestoSolo = null
        esperado.olvidar()
        // Lo que se puso a mano se vuelve a buscar en las pistas del vídeo nuevo ([aMano]).
        subsTocados = false
        empezado = false
        vistos.otroEnlace()
        renovado = false
        renovando = false
        // Sin dirección no se da por empezado: un aviso rezagado del vídeo de antes no cuenta como el nuevo (ni su
        // duración vale para los saltos de anime).
        urlVideo = null
        ultimaPosS = 0.0
        ultimaDurS = 0.0
        val enPausa = finContado || paradoParaPreguntar
        finContado = false
        paradoParaPreguntar = false
        siguienteDelVideo.reiniciar()
        saltosVideo.parar()
        mpv.parar()
        // En su final, o al preguntar, mpv se había quedado en pausa y la guardaría para el vídeo siguiente.
        if (enPausa) mpv.pausar(false)
        // Otra fuente u otro episodio es otro vídeo: lo medido y lo movido a mano eran del anterior (mpv guarda el ajuste).
        compas?.cancel()
        compasDe = null
        acompasador.otroVideo()
        externoPuesto = null
        colocadoPara = null
        colocacion = ColocacionSubtitulos()
        mpv.colocarSubtitulos(colocacion)
        _estado.update {
            it.copy(
                titulo = peticion.titulo, subtitulo = peticion.subtitulo, fondo = peticion.fondo, logo = peticion.logo,
                nombresListos = peticion.clave in completadas,
                fase = if (fuente == null && urlAddon == null) Fase.Buscando else Fase.Preparando,
                oferta = Oferta.Ninguna, posicionS = 0.0, duracionS = 0.0, audios = emptyList(), subtitulos = emptyList(), otrosSubtitulos = emptyList(),
                sinSubtitulos = null, buscandoSubtitulos = false,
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
            // Si entretanto se ha elegido otra cosa, esto ya no sigue: pondría el enlace de antes o un fallo que no toca.
            ensureActive()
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
                val busqueda = runCatching { datosFuentes.busqueda(p, contenido) }.getOrElse { p.busqueda() }
                ensureActive()
                titulosDe.value = p.clave to busqueda.peticion.titulos
                val pref = preferencias().con(idiomas)
                val h = runCatching { motor.buscar(busqueda, pref, p.bingeGroup) }.getOrElse {
                    // Cancelada (otro episodio con N) no es un fallo.
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    // Sin lo que diga la excepción, que es técnico y puede traer rutas o direcciones.
                    fallar(Escrito { Frases.errores.fuentesNoResponden }, cambiar = false)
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
                        rodadaEnEspanol = rodadaEnEspanol,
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
                            else -> TextoSinEleccion.causa(p.titulo, e.motivo, contenido, busqueda.peticion.estrenoReciente, servicio(), rodadaEnEspanol)
                        }
                        fallar(Escrito.fijo(causa.texto), cambiar = e.mostrables.isNotEmpty(), irAFuentes = causa.irAFuentes)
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
            sinRespuesta = false
            val subs = async {
                SubtitulosDeFuera.preparar(
                    openSubtitles, idiomas, p.imdb, p.episodio?.temporada, p.episodio?.episodio,
                    c?.enlace?.filename, c?.enlace?.videoSize ?: c?.bytes, carpetaSubtitulos(),
                    avance = { parcial.set(it) }, alSaberSiContestan = { sinRespuesta = !it },
                )
            }
            val r = runCatching { motor.resolverUrl(urlAddon!!, elegido?.servicio) }
                .getOrElse { Resolucion.Fallo(servicio().let { s -> Escrito { Frases.ventana.sinConexionCon(s) } }, Resolucion.Alcance.RED) }
            // Cancelada porque se ha elegido otro enlace, no es un fallo.
            ensureActive()
            val url = when (r) {
                is Resolucion.Lista -> {
                    yaPreparada()
                    r.url
                }
                Resolucion.NoEnCache -> {
                    sinPreparar = sinPreparar + urlAddon!!
                    _estado.update { it.copy(fuentes = conSinPreparar(it.fuentes)) }
                    if (automatica && saltarDeFuente(r)) return@launch
                    val causa = servicio().let { s -> Escrito { Frases.reproductor.aunNoEstaEn(s) } }
                    // Una fuente elegida a mano dice su propio fallo, no el del correo de antes.
                    fallar(if (automatica) Escrito.fijo(intentos.textoFinal(causa.texto, r)) else causa, cambiar = true, r = r)
                    return@launch
                }
                is Resolucion.Fallo -> {
                    // Sin red no se salta; un fallo de la cuenta salta al siguiente servicio (IntentosFuente); el
                    // bloqueo por correo de AllDebrid y el vídeo de error, al enlace siguiente.
                    if (automatica && saltarDeFuente(r)) return@launch
                    fallar(if (automatica) Escrito.fijo(intentos.textoFinal(r.causa, r)) else r.escrito, cambiar = puedeCambiar, r = r)
                    return@launch
                }
            }
            saltosVideo.introDb(withTimeoutOrNull(2_500) { pasos.await() } ?: Saltos())
            // Si no da tiempo a todos, lo leído hasta entonces; lo demás se sigue leyendo con el vídeo ya puesto.
            externos = withTimeoutOrNull(ESPERA_SUBTITULOS_MS) { subs.await() } ?: parcial.get().also {
                _estado.update { it.copy(buscandoSubtitulos = true) }
                launch { alLlegarTarde(subs.await()) }
            }
            val progreso = withTimeoutOrNull(3_000) { guardado.await() }
            // En latino y en versión original hay que saber en qué se rodó para elegir el audio. En castellano no se espera.
            if (contenido != IdiomaContenido.CASTELLANO) withTimeoutOrNull(3_000) { titulosDe.first { it?.first == p.clave } }
            urlVideo = url
            mpv.abrir(romperParaProbar(url), inicio(p.posicionMs, progreso))
        }
    }

    private fun buscarListaAparte(p: PeticionReproduccion, elegida: String?): Job = ambito.launch {
        val busqueda = runCatching { datosFuentes.busqueda(p, contenido) }.getOrElse { p.busqueda() }
        ensureActive()
        titulosDe.value = p.clave to busqueda.peticion.titulos
        // Si las pistas ya estaban puestas, el panel se rehace con lo que se sabe ahora.
        if (pistasPuestas) alCambiarMpv(mpv.estado.value)
        val pref = preferencias().con(idiomas)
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
            lineaFuente = esta
            comprobadoSinElegido?.let { ComprobacionesIdioma.guardar(esta.candidato, it, contenido) }
        }
        val leido = comprobadoSinElegido?.takeIf { esta != null }
        comprobadoSinElegido = null
        val linea = lineaFuente
        val recomendada = (h.eleccion as? Eleccion.Elegido)?.mejor?.candidato?.enlace?.url
        // Elegida a mano: si sus pistas ya dijeron latino o sin español, su fila lo dice y deja de ser la recomendada.
        val mostrables = LineasFuente.sinRepetir(h.eleccion.mostrables, elegida, recomendada)
            .let { l -> if (leido != null && esta != null) ComprobacionesIdioma.corregirLista(l, esta.candidato, leido, automatica = false, contenido, rodadaEnEspanol) else l }
        val cambiada = mostrables.firstOrNull { it.candidato == esta?.candidato }?.idioma.let { it != null && it != esta?.idioma }
        _estado.update {
            it.copy(
                fuentes = conSinPreparar(mostrables), urlFuente = elegida,
                fuente = it.fuente ?: linea?.let { l -> SinDirecciones.limpiar(LineasFuente.conAudio(l, it.audioFuente, p.anime)) },
                recomendada = recomendada?.takeIf { u -> !(cambiada && u == elegida) },
                grupoAnterior = p.grupoDelAnterior, rodadaEnEspanol = rodadaEnEspanol,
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
        listaNegra?.apartar(huella, motivo, contenido, temporada, episodio)
            ?: ListaNegraFuentes.apartar(huella, motivo, contenido, temporada, episodio)
        val url = urlAddon
        _estado.update { e ->
            e.copy(
                fuentes = e.fuentes.filterNot { ListaNegraFuentes.contiene(it.candidato, contenido, temporada, episodio) },
                recomendada = e.recomendada.takeIf { it != url },
            )
        }
        enCurso.apartado(peticion.clave, contenido, url)
        peticion = peticion.sinElRecordado()
        // Es una tanda nueva: los topes del salto vuelven a empezar, pero lo que ya falló se sigue recordando.
        if (intentos.sinOrden) intentos = IntentosFuente(ordenServicios()) else intentos.nuevaTanda()
        val aviso = Escrito { motivo.aviso(contenido, rodadaEnEspanol) }
        val saltado = saltarDeFuente(Resolucion.Fallo(aviso))
        avisarUnRato(if (saltado) aviso else Escrito { motivo.avisoSinSalto(contenido, rodadaEnEspanol) })
        return saltado
    }

    private fun avisarUnRato(texto: Escrito) {
        _estado.update { it.copy(aviso = texto) }
        quitarAviso?.cancel()
        quitarAviso = ambito.launch {
            delay(AVISO_MS)
            _estado.update { if (it.aviso == texto) it.copy(aviso = null) else it }
        }
    }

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
        lineaFuente = f
        _estado.update { it.copy(fuente = SinDirecciones.limpiar(f.linea), urlFuente = urlAddon, audioFuente = null) }
    }

    /**
     * La fuente elegida sola no va ([r]): otra del mismo servicio y, agotado ese, del siguiente; con un fallo de la
     * cuenta, el servicio entero fuera. Sin red, no ([IntentosFuente]).
     */
    private fun saltarDeFuente(r: Resolucion = Resolucion.Fallo(Escrito { Frases.ventana.elVideoNoSeAbre })): Boolean {
        // Con «Preguntar siempre» no se salta a otro enlace: se dice lo que pasa y elige la persona.
        if (preguntar()) return false
        val h = hallazgo ?: return false
        val c = elegido ?: return false
        val otra = intentos.tras(c, r, h.eleccion.lista, busquedaHecha?.peticion ?: return false, preferenciasHechas ?: return false)
            ?: return false
        enCurso.falla(peticion.clave, contenido, urlAddon)
        // Puede ser otra copia de un fichero que la lista enseña una sola vez.
        _estado.update { it.copy(fuentes = LineasFuente.con(it.fuentes, otra)) }
        cambiarFuente(otra, sola = true)
        return true
    }

    /**
     * Solo en desarrollo (`balootv.prueba.romper=1`): la primera fuente se abre con una dirección que no responde, para
     * ver de verdad el salto a otra. En el programa instalado no hace nada.
     */
    private fun romperParaProbar(url: String): String {
        if (!Carpetas.esDesarrollo()) return url
        val cuantas = System.getProperty("balootv.prueba.romper")?.toIntOrNull() ?: 0
        return if (rotas < cuantas) { rotas++; "http://127.0.0.1:9/rota.mkv" } else url
    }

    /**
     * Lo que traen las pistas de verdad se apunta por la huella del enlace (regla común, sección 4). Si la fuente que
     * eligió la app no trae audio en castellano (o solo latino), se salta a la siguiente segura sin preguntar, igual que
     * cuando un enlace falla. true si ha saltado. Si no queda otra segura, sigue sonando y se avisa. Con el
     * enlace elegido en la ficha y la lista aún sin llegar, lo leído se apunta cuando llegue ([buscarListaAparte]). El que
     * eligió la persona se queda y, si prometía lo que se busca, se dice.
     */
    private fun comprobarIdioma(video: PistasDelVideo, audios: List<app.balootv.cerebro.reproduccion.Pista>): Boolean {
        val comprobado = video.comprobado(audios) ?: return false
        val desmiente = comprobado.desmiente(contenido, video.titulos.idiomaOriginal == "es")
        if (desmiente && !eleccionAutomatica && video.prometia()) avisarUnRato(Escrito { AvisoIdioma.sinAudio(contenido, rodadaEnEspanol) })
        val c = elegido ?: run { comprobadoSinElegido = comprobado; return false }
        ComprobacionesIdioma.guardar(c, comprobado, contenido)
        if (!desmiente) return false
        // Elegida por la app, sale de la lista; elegida a mano, se queda con su idioma de verdad. En las dos, deja de
        // ser la recomendada, y lo apuntado hace que no se vuelva a recomendar ni a decir «Castellano».
        val url = c.enlace?.url
        _estado.update { e ->
            e.copy(
                fuentes = ComprobacionesIdioma.corregirLista(e.fuentes, c, comprobado, eleccionAutomatica, contenido, rodadaEnEspanol),
                recomendada = e.recomendada.takeIf { it != url },
            )
        }
        if (!eleccionAutomatica) return false
        if (saltarDeFuente(Resolucion.Fallo(Escrito { AvisoIdioma.sinAudio(contenido, rodadaEnEspanol) }))) return true
        _estado.update { it.copy(avisoIdioma = AvisoIdioma.texto(comprobado, contenido, rodadaEnEspanol)?.let { Escrito { AvisoIdioma.texto(comprobado, contenido, rodadaEnEspanol).orEmpty() } }) }
        return false
    }

    private fun fallar(causa: Escrito, cambiar: Boolean, irAFuentes: Boolean = false, r: Resolucion? = null) {
        if (otroEnVezDelRecordado(r)) return
        _estado.update { it.copy(fase = Fase.Fallo(Escrito { SinDirecciones.enTexto(causa.texto) }, cambiar, irAFuentes), cargando = false) }
    }

    /**
     * Lo que se estaba abriendo no va ([r], lo que dijo el servicio). Si era el enlace recordado y aún no había dado imagen, se olvida y
     * se pone otro como si no lo hubiera, sin enseñar el fallo. Sin red no tiene la culpa el enlace y se sigue recordando. true si se
     * está buscando otro.
     */
    private fun otroEnVezDelRecordado(r: Resolucion?): Boolean {
        if ((r as? Resolucion.Fallo)?.alcance == Resolucion.Alcance.RED) return false
        enCurso.falla(peticion.clave, contenido, urlAddon)
        if (!peticion.recordado || enCurso.conImagen || urlAddon != peticion.urlAddon) return false
        peticion = peticion.sinElRecordado()
        carga?.cancel()
        mpv.parar()
        urlVideo = null
        _estado.update { it.copy(fase = Fase.Buscando) }
        carga = ambito.launch {
            // La lista ya se estaba buscando aparte. Con ella se salta sin volver a preguntar a las fuentes.
            listaAparte?.join()
            if (saltarDeFuente(r ?: Resolucion.Fallo(Escrito { Frases.ventana.elVideoNoSeAbre }))) return@launch
            urlAddon = null
            hallazgo = null
            elegido = null
            lineaFuente = null
            _estado.update { it.copy(fuente = null, urlFuente = null, fuentes = emptyList()) }
            empezar()
        }
        return true
    }

    // ── Lo que llega de mpv ─────────────────────────────────────────────────────────────────────────────────────

    /** Las reglas de pistas de `:cerebro` con lo que se sabe ahora de lo que suena. */
    private fun pistasDelVideo(): PistasDelVideo {
        val fichero = elegido?.enlace?.filename
        return PistasDelVideo(
            idiomas = idiomas, anime = peticion.anime, audioAnime = (preferenciasHechas ?: preferencias()).audioAnime,
            textoFuente = peticion.textoFuente ?: elegido?.texto,
            idiomaFuente = RegistroIdioma.idioma(contenido, urlAddon, fichero),
            titulos = titulosDe.value?.takeIf { it.first == peticion.clave }?.second ?: TitulosTmdb(),
            fichero = fichero,
        )
    }

    /**
     * Si el vídeo no trae el idioma que se busca, la pista del idioma de la obra en vez de la que eligió mpv
     * ([PistasDelVideo.laOriginal]). Espera a que mpv diga cuál suena y a saber en qué se rodó, que en castellano puede llegar con el
     * vídeo ya empezado.
     */
    private fun ponerLaOriginal(video: PistasDelVideo, pistas: List<PistaMpv>) {
        if (!faltaLaOriginal || !video.seSabeLaOriginal) return
        val suena = PistasMpv.suena(pistas) ?: return
        faltaLaOriginal = false
        video.laOriginal(PistasMpv.audiosComoPistas(pistas), suena)?.let { mpv.audio(it.indice) }
    }

    private fun loQueSeVe() = LoQueSeVe.de(peticion.tmdbId, peticion.serie, peticion.clave, idiomas)

    /** Los subtítulos con que se empieza, los elegidos a mano en esta serie y, si no hay o este vídeo no los trae, los de las reglas. */
    private fun ponerSubtitulosAlEmpezar(video: PistasDelVideo, pistas: List<PistaMpv>) {
        val opciones = PistasMpv.opciones(video, pistas, externos, vivo.lecturas)
        val recordados = aMano.subtitulosRecordados(loQueSeVe(), video, PistasMpv.textosDelVideo(pistas), externos, opciones)
        val deLasReglas = if (recordados != EleccionAMano.Subtitulos.SegunLasReglas) null
        else PistasMpv.subtitulos(video, pistas, externos, bastanForzados, vivo.lecturas)
        // Todos los descargados de la lista van ya a mpv, para probar otro sin salir del vídeo.
        val anadidos = if (externoAnadido) emptyList() else PistasMpv.paraAnadir(video, externos)
        externoAnadido = true
        when (recordados) {
            EleccionAMano.Subtitulos.SegunLasReglas -> Unit
            EleccionAMano.Subtitulos.Ninguno -> ponerSubtitulos(null)
            is EleccionAMano.Subtitulos.DelVideo -> ponerSubtitulos(recordados.pista.indice)
            // Se pone al salir en la lista de mpv, como el que se elige en el panel.
            is EleccionAMano.Subtitulos.DeFuera -> {
                ponerSubtitulos(null)
                esperado.pedir(recordados.externo.id)
                if (anadidos.none { it.id == recordados.externo.id }) anadirExterno(recordados.externo, poner = false)
            }
        }
        anadidos.forEach { anadirExterno(it, poner = it.id == deLasReglas?.externo) }
        if (deLasReglas == null) {
            subPuestoSolo = null
            subsTocados = true
            return
        }
        if (deLasReglas.externo == null) ponerSubtitulos(deLasReglas.subtitulos)
        subPuestoSolo = deLasReglas.externo?.let { "externo:$it" } ?: deLasReglas.subtitulos?.let { "1:$it" }
    }

    /**
     * Los de fuera que faltaban por leer, con el vídeo ya en marcha: se añaden a la lista. Se pone uno solo si es el recordado de la serie
     * o si las reglas lo piden y no hay ninguno puesto, y nunca si la persona ya los ha tocado.
     */
    private fun alLlegarTarde(todos: List<SubtituloExterno>) {
        val video = pistasDelVideo()
        val estaban = PistasMpv.paraAnadir(video, externos).mapTo(HashSet()) { it.id }
        externos = SubtitulosDeFuera.conLosTardios(externos, todos, idiomas)
        _estado.update { it.copy(buscandoSubtitulos = false) }
        // Sin las pistas del vídeo aún, los pone [ponerSubtitulosAlEmpezar].
        if (!pistasPuestas) return
        val pistas = mpv.estado.value.pistas
        val nuevos = PistasMpv.paraAnadir(video, externos).filter { it.id !in estaban }
        var poner: String? = null
        if (!subsTocados) {
            val opciones = PistasMpv.opciones(video, pistas, externos, vivo.lecturas)
            when (val r = aMano.subtitulosRecordados(loQueSeVe(), video, PistasMpv.textosDelVideo(pistas), externos, opciones)) {
                is EleccionAMano.Subtitulos.DeFuera -> poner = r.externo.id
                EleccionAMano.Subtitulos.SegunLasReglas ->
                    if (subPuestoSolo == null) poner = PistasMpv.subtitulos(video, pistas, externos, bastanForzados, vivo.lecturas).externo
                else -> Unit
            }
        }
        if (nuevos.any { it.id == poner }) subPuestoSolo = "externo:$poner"
        nuevos.forEach { anadirExterno(it, poner = it.id == poner) }
        alCambiarMpv(mpv.estado.value)
    }

    private fun alCambiarMpv(e: EstadoMpv) {
        val video = pistasDelVideo()
        // Sin dirección aún, las pistas son de un aviso rezagado del vídeo de antes: ni se ponen ni se comprueban.
        if (e.pistas.isNotEmpty() && !pistasPuestas && urlVideo != null) {
            pistasPuestas = true
            val audios = PistasMpv.audiosComoPistas(e.pistas)
            if (comprobarIdioma(video, audios)) return
            val recordado = aMano.audioRecordado(loQueSeVe(), audios)
            if (recordado != null) {
                // El elegido a mano en esta serie manda también sobre la pista original.
                faltaLaOriginal = false
                bastanForzados = video.bastanForzados(recordado, audios)
                mpv.audio(recordado.indice)
            } else {
                val inicial = video.alEmpezar(audios)
                bastanForzados = inicial.castellano
                inicial.pista?.indice?.let(mpv::audio)
            }
            ponerSubtitulosAlEmpezar(video, e.pistas)
        }
        if (pistasPuestas && urlVideo != null) ponerLaOriginal(video, e.pistas)
        if (urlVideo != null) esperado.llegado(e.pistas)?.let(::ponerSubtitulos)
        if (pistasPuestas && urlVideo != null) {
            ajustarLectura(video, e.pistas)
            externoPuesto = e.pistas.firstOrNull { it.tipo == "sub" && it.elegida }?.let { PistasMpv.externoDe(it, externos) }
            colocar(externoPuesto)
            mirarCompas()
        }
        val fase = _estado.value.fase
        if (!e.cargando && !empezado && e.fin == null && urlVideo != null && fase is Fase.Preparando) {
            // El «empezar» de la cuenta no va aquí: lo decide [vistos] cuando se haya visto algo.
            empezado = true
            enCurso.conImagen(peticion.clave, contenido, urlAddon)
            _estado.update { it.copy(fase = Fase.Reproduciendo) }
        }
        if (renovando && !e.cargando && e.fin == null && e.posicionS > 0) renovando = false
        if (!renovando && e.posicionS > 0) ultimaPosS = e.posicionS
        if (!renovando && e.duracionS > 0) ultimaDurS = e.duracionS
        if (empezado && !renovando && e.duracionS > 0) saltosVideo.duracion(ambito, (e.duracionS * 1000).toLong())
        if (e.fin == null) finContado = false
        if (empezado && !renovando) {
            val p = progreso(e)
            when (vistos.estado(e.posicionS, e.pausa, pausaAntes)) {
                AvisosDeVisto.Aviso.EMPEZAR -> avisar { seguimiento.empezar(peticion, p) }
                // Al llegar al final mpv se queda en pausa: si ya se ha contado como visto, no es una pausa.
                AvisosDeVisto.Aviso.PAUSAR -> if (!finContado) avisar { seguimiento.pausar(peticion, p) }
                null -> Unit
            }
        }
        pausaAntes = e.pausa
        val audioQueSuena = PistasMpv.audioQueSuena(video, e.pistas)
        val subtitulos = if (e.pistas.isEmpty()) OpcionesDelPanel(emptyList(), emptyList()) else PistasMpv.opcionesSubtitulos(video, e.pistas, externos, vivo.lecturas, sinRespuesta)
        _estado.update {
            it.copy(
                pausa = e.pausa, cargando = e.cargando, posicionS = e.posicionS, duracionS = e.duracionS, buferS = e.bufer,
                volumen = e.volumen,
                audios = PistasMpv.opcionesAudio(video, e.pistas),
                subtitulos = subtitulos.filas, otrosSubtitulos = subtitulos.otros, sinSubtitulos = subtitulos.sinNinguno,
                fuente = lineaFuente?.let { l -> SinDirecciones.limpiar(LineasFuente.conAudio(l, audioQueSuena, peticion.anime)) } ?: it.fuente,
                audioFuente = audioQueSuena,
            )
        }
        when (val fin = e.fin) {
            null -> Unit
            // Con keep-open, mpv también da por acabado el vídeo cuando la conexión se corta: solo es el final de
            // verdad si estaba a punto de acabar; si no, es un corte.
            Fin.Terminado -> when {
                renovando -> enlaceNuevoFallido(Escrito { Frases.errores.seCortoLaConexion })
                !empezado || finContado -> Unit
                alFinal(ultimaPosS, ultimaDurS) -> terminar()
                else -> errorAlReproducir(Fin.Error(Escrito { Frases.errores.seCortoLaConexion }, antesDeEmpezar = false))
            }
            is Fin.Error -> if (renovando) enlaceNuevoFallido(fin.escrito) else errorAlReproducir(fin)
        }
    }

    private fun errorAlReproducir(fin: Fin.Error) {
        if (_estado.value.fase is Fase.Fallo) return
        val automatica = elegido != null && peticion.urlAddon == null
        if (fin.antesDeEmpezar) {
            if (automatica && saltarDeFuente()) return
            val causa = Escrito { Frases.ventana.sinAbrirElVideo(fin.causa) }
            if (abreElElegidoAMano()) mirarSiEsLaRed(causa) else fallar(causa, cambiar = puedeCambiar)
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
                        // Cancelada porque se abre otra cosa, no es un fallo.
                        ensureActive()
                        renovando = false
                        guardarPunto()
                        fallar(Escrito { Frases.ventana.seHaCortado(fin.causa) }, cambiar = puedeCambiar, r = r)
                    }
                }
            }
            return
        }
        guardarPunto()
        fallar(Escrito { Frases.ventana.seHaCortado(fin.causa) }, cambiar = puedeCambiar)
    }

    /** Se está abriendo el enlace que se recuerda y aún no ha dado imagen: si falla, se olvidaría. */
    private fun abreElElegidoAMano(): Boolean =
        !enCurso.conImagen && urlAddon.let { it != null && it == enlacesElegidos?.de(peticion.clave, contenido)?.url }

    /** mpv solo dice que el vídeo no se abre ([causa]). Se le vuelve a preguntar a la fuente: si no contesta, es la red y no el enlace. */
    private fun mirarSiEsLaRed(causa: Escrito) {
        val url = urlAddon ?: return
        carga?.cancel()
        // Sin el fallo de mpv a la vista, que llegaría otra vez con cada aviso suyo.
        urlVideo = null
        mpv.parar()
        carga = ambito.launch {
            val r = runCatching { motor.resolverUrl(url, elegido?.servicio) }.getOrElse { Resolucion.Fallo(causa, Resolucion.Alcance.RED) }
            ensureActive()
            fallar(causa, cambiar = puedeCambiar, r = (r as? Resolucion.Fallo)?.takeIf { it.alcance == Resolucion.Alcance.RED })
        }
    }

    /** El enlace renovado tampoco suena: se guarda el punto y se prueba otra fuente o se explica. */
    private fun enlaceNuevoFallido(causa: Escrito) {
        if (!renovando) return
        renovando = false
        guardarPunto()
        if (elegido != null && peticion.urlAddon == null && saltarDeFuente()) return
        fallar(Escrito { Frases.ventana.seHaCortado(causa.texto) }, cambiar = puedeCambiar)
    }

    /** El final de verdad. Sin siguiente se cierra; con él, el episodio cuenta ya como visto y su pastilla espera ([vigilar]). */
    private fun terminar() {
        if (peticion.siguiente == null) {
            guardarPunto(final = true, progresoForzado = 100.0)
            _estado.update { it.copy(terminado = true) }
            return
        }
        finContado = true
        val p = peticion
        avisar { seguimiento.parar(p, 100.0) }
    }

    private suspend fun vigilar() {
        while (ambito.isActive) {
            // Mientras se pide un enlace nuevo, mpv está a 0: nada de cuentas ni botones con esa posición.
            if (renovando) { delay(500); continue }
            val s = _estado.value
            val posMs = (s.posicionS * 1000).toLong()
            val durMs = (s.duracionS * 1000).toLong()
            // Con la posición, porque al rebobinar desde el final mpv tarda un momento en decir que ya no lo es.
            val terminado = finContado && alFinal(s.posicionS, s.duracionS)
            val paso = if (!empezado) SiguienteDelVideo.Paso(Oferta.Ninguna) else siguienteDelVideo.paso(
                ahoraMs(), posMs, durMs, saltos, haySiguiente = peticion.siguiente != null, encendido = siguienteAutomatico(),
                viendose = !s.pausa && !s.cargando, terminado = terminado,
                quieta = panelAbierto || enSegundoPlano || (!terminado && controlesVisibles),
            )
            val oferta = paso.oferta
            val visible = visibilidadSalto.visible(oferta, controlesVisibles, ahoraMs())
            if (oferta != s.oferta || visible != s.ofertaVisible) {
                _estado.update { it.copy(oferta = oferta, ofertaVisible = visible, siguiente = if (oferta is Oferta.SiguesViendo) peticion.subtituloSiguiente else null) }
            }
            mirarSiFaltanSubtitulos(s)
            if (oferta is Oferta.SiguesViendo && !paradoParaPreguntar) {
                paradoParaPreguntar = true
                mpv.pausar(true)
            }
            if (paso.pasar) pasarAlSiguiente()
            // Nadie contesta: se cierra como con Esc, y el episodio cuenta por donde iba.
            if (paso.salir) _estado.update { it.copy(terminado = true) }
            delay(if (oferta is Oferta.Siguiente || oferta is Oferta.SiguesViendo) 250 else 500)
        }
    }

    /** La persona ha movido el ratón o pulsado una tecla o un botón: los episodios seguidos de «¿Sigues viendo?» vuelven a cero. */
    fun sigoAhi() = siguienteDelVideo.sigoAhi()

    /** «Seguir viendo», en «¿Sigues viendo?». */
    fun seguirViendo() {
        if (_estado.value.oferta !is Oferta.SiguesViendo) return
        _estado.update { it.copy(oferta = Oferta.Ninguna, ofertaVisible = false) }
        siguiente()
    }

    /** «No hay subtítulos en…», una vez por título, a los pocos segundos de sonar en otro idioma sin ellos ([AvisoSinSubtitulos]). */
    private fun mirarSiFaltanSubtitulos(s: EstadoReproductor) {
        val suena = empezado && pistasPuestas && !s.pausa && !s.cargando
        val faltan = suena && !subsTocados && !s.buscandoSubtitulos && PistasMpv.faltanSubtitulos(pistasDelVideo(), mpv.estado.value.pistas, externos, vivo.lecturas)
        if (avisoSinSubtitulos.mirar(peticion.clave, faltan, ahoraMs())) avisarUnRato(Escrito { FrasesPistas.faltanSubtitulos(idiomas) })
    }

    // ── Lo que pide la pantalla ─────────────────────────────────────────────────────────────────────────────────

    fun alternarPausa() {
        if (_estado.value.fase !is Fase.Reproduciendo || renovando) return
        // En el final, volver a darle es verlo desde el principio, como en Android.
        if (finContado) irA(0.0) else mpv.alternarPausa()
    }

    fun saltar(segundos: Double) {
        // En el final no hay más adelante.
        if (finContado && segundos > 0) return
        mpv.saltar(segundos)
        if (finContado) mpv.pausar(false)
    }

    /** En el final mpv se queda en pausa: al ir a otro punto se sigue viendo. */
    fun irA(segundos: Double) {
        mpv.saltarA(segundos)
        if (finContado) mpv.pausar(false)
    }
    fun volumen(v: Double) = mpv.volumen(v)
    fun elegirAudio(id: Int) {
        faltaLaOriginal = false
        PistasMpv.audiosComoPistas(mpv.estado.value.pistas).firstOrNull { it.indice == id }?.let { aMano.audio(loQueSeVe(), it) }
        mpv.audio(id)
    }
    fun elegirSubtitulos(o: Opcion) {
        // Elegida a mano: deja de ser «la que puso la app».
        subPuestoSolo = null
        subsTocados = true
        // Uno de fuera en otro idioma se baja ahora, al elegirlo, y se pone al llegar si nadie ha elegido otra cosa.
        val porBajar = o.externo?.let { id -> externos.firstOrNull { it.id == id } }
        recordarSubtitulos(o, porBajar)
        if (porBajar != null) {
            esperado.pedir(porBajar.id)
            anadirExterno(porBajar, poner = false)
        } else {
            esperado.olvidar()
            ponerSubtitulos(o.id)
        }
    }

    /** Lo elegido en el panel se queda para la serie ([EleccionAMano]). */
    private fun recordarSubtitulos(o: Opcion, porBajar: SubtituloExterno?) {
        val v = loQueSeVe()
        val pista = mpv.estado.value.pistas.firstOrNull { it.tipo == "sub" && it.id == o.id }
        val externo = porBajar ?: pista?.let { PistasMpv.externoDe(it, externos) }
        when {
            externo != null -> aMano.subtitulos(v, externo)
            pista != null -> PistasMpv.pista(pista).let { aMano.subtitulos(v, it, pistasDelVideo().esAutomatica(it, vivo.lecturas[SubtitulosCastellano.clave(it)])) }
            o.id == null && o.externo == null -> aMano.sinSubtitulos(v)
        }
    }

    /** Uno sin leer (los de otro idioma) se baja aquí primero, que mpv no arregla las tildes rotas. Si no se puede, lo intenta él. */
    private fun anadirExterno(x: SubtituloExterno, poner: Boolean) {
        if (x.fichero != null) return darAMpv(x, x.fichero!!, poner)
        val video = urlVideo
        val clave = "$video ${x.id}"
        if (!bajando.add(clave)) return
        ambito.launch {
            try {
                val fichero = SubtitulosDeFuera.bajar(openSubtitles, x, carpetaSubtitulos())
                // Mientras, se ha podido cambiar de vídeo o elegir otra cosa.
                if (urlVideo == video) darAMpv(x, fichero ?: x.url, poner && subPuestoSolo == "externo:${x.id}")
            } finally {
                bajando.remove(clave)
            }
        }
    }

    private fun darAMpv(x: SubtituloExterno, donde: String, poner: Boolean) {
        val idioma = if (IdiomaPista.grupo(x.idioma) == "es") "spa" else x.idioma
        mpv.anadirSubtitulos(donde, PistasMpv.tituloExterno(x.id), idioma, poner) {
            ambito.launch { sinBajar(x.id) }
        }
    }

    /** El de fuera con este [id] no se ha podido bajar. Si era el que se iba a ver, se dice; el vídeo sigue (como el móvil). */
    private fun sinBajar(id: String) {
        val puestoSolo = subPuestoSolo == "externo:$id"
        if (!esperado.fallado(id) && !puestoSolo) return
        if (puestoSolo) subPuestoSolo = null
        avisarUnRato(Escrito { Frases.reproductor.subtitulosSinBajar })
    }

    /** Pone [id] en pantalla; si era la que se leía aparte, deja de leerse así (mpv no deja la misma en las dos). */
    private fun ponerSubtitulos(id: Int?) {
        if (id != null && id == leyendo) {
            mpv.leerPista(null)
            leyendo = null
        }
        mpv.subtitulos(id)
    }

    /**
     * Lee aparte, sin enseñarla, la pista del vídeo en el idioma que se busca («Castellano») que aún no se sabe qué es: así una de
     * traductor o latina se aparta aunque solo suenen los forzados. Una cada vez; al decidirse, la siguiente.
     */
    private fun ajustarLectura(video: PistasDelVideo, pistas: List<PistaMpv>) {
        val toca = PistasMpv.aLeer(video, pistas, vivo.lecturas)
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
        val video = pistasDelVideo()
        // Lo de otro idioma, puesto a mano, no se juzga.
        if (!video.esDelIdioma(p)) return
        val clave = SubtitulosCastellano.clave(p)
        val delata = vivo.apuntar(clave, linea.lines(), idiomas)
        // Decidida (sea lo que sea), se pasa a leer la siguiente.
        ajustarLectura(video, pistas)
        if (!delata) return
        // Elegida a mano se quita también, salvo la automática que se eligió sabiendo que lo era: lo latino no se ofrece y lo automático se dice.
        if (subPuestoSolo == clave || PistasMpv.internaQueSuena(pistas) == p && !aMano.quiereLaAutomatica(loQueSeVe())) {
            val puesta = PistasMpv.subtitulos(video, pistas, externos, bastanForzados, vivo.lecturas)
            val id = puesta.externo?.let { PistasMpv.externo(pistas, it)?.id } ?: puesta.subtitulos
            subPuestoSolo = puesta.externo?.let { "externo:$it" } ?: id?.let { "1:$it" }
            ponerSubtitulos(id)
        }
        val lista = PistasMpv.opcionesSubtitulos(video, pistas, externos, vivo.lecturas, sinRespuesta)
        _estado.update { it.copy(subtitulos = lista.filas, otrosSubtitulos = lista.otros, sinSubtitulos = lista.sinNinguno) }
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

    /** Movidos a mano: se guarda para esos subtítulos, con la corrección que ya llevaban. */
    private fun desfase(ms: Long) {
        ponerColocacion(colocacion.copy(retrasoMs = ms))
        retrasos.poner(peticion.clave, RetrasoPuesto(ms, RetrasosDeSubtitulos.clave(externoPuesto), copiaQueSuena().fichero, colocacion.correccion))
    }

    private fun ponerColocacion(c: ColocacionSubtitulos) {
        colocacion = c
        mpv.colocarSubtitulos(c)
        _estado.update { it.copy(desfaseSubtitulosMs = c.retrasoMs) }
    }

    private fun copiaQueSuena() = CopiaQueSuena(elegido?.enlace?.filename, elegido?.texto ?: peticion.textoFuente)

    /** Pone a los subtítulos que se ven ([externo], null si son del vídeo) su corrección y lo que se les movió a mano. */
    private fun colocar(externo: SubtituloExterno?) {
        val correccion = acompasador.correccion(externo)
        val para = externo?.url to correccion
        if (para == colocadoPara) return
        colocadoPara = para
        val puesto = retrasos.de(peticion.clave, RetrasosDeSubtitulos.clave(externo), copiaQueSuena().fichero)
        val nueva = ColocacionSubtitulos(DesfaseSubtitulos.trasCorregir(puesto, correccion) { (mpv.estado.value.posicionS * 1000).toLong() }, correccion)
        if (nueva != colocacion) ponerColocacion(nueva)
    }

    /** Cada vez que quedan puestos unos de fuera, con la lista ya leída y el vídeo en marcha, se miran ([Acompasador]). */
    private fun mirarCompas() {
        val puesto = externoPuesto?.takeIf { !_estado.value.buscandoSubtitulos }
        if (puesto?.url == compasDe) return
        compasDe = puesto?.url
        compas?.cancel()
        if (puesto == null) return
        compas = ambito.launch {
            val e = _estado.first { it.fase == Fase.Reproduciendo && !it.pausa && !it.cargando && it.duracionS > 0 }
            val otro = acompasador.mirar(
                puesto, externos, copiaQueSuena(), (e.duracionS * 1000).toLong(), otros = ::completosDeFuera,
                sePuedenCambiar = { externoPuesto?.url == puesto.url && subPuestoSolo == "externo:${puesto.id}" },
                delVideo = { urlVideo?.let { pistasDeSubtitulos(it) } },
            )
            val id = otro?.let { PistasMpv.externo(mpv.estado.value.pistas, it.id)?.id }
            if (otro == null || id == null) return@launch colocar(externoPuesto)
            // Ya medidos: salen en su sitio desde la primera línea.
            colocar(otro)
            subPuestoSolo = "externo:${otro.id}"
            ponerSubtitulos(id)
        }
    }

    /** Los de fuera completos del idioma que se busca que ya tiene mpv, del mejor al peor. */
    private fun completosDeFuera(): List<SubtituloExterno> {
        val pistas = mpv.estado.value.pistas
        val o = PistasMpv.opciones(pistasDelVideo(), pistas, externos, vivo.lecturas)
        return (listOfNotNull(o.completoExterno) + o.otrosExternos).filter { PistasMpv.externo(pistas, it.id) != null }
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
        peticion = peticion.copy(posicionMs = pos, textoFuente = f.candidato.texto, bingeGroup = f.candidato.bingeGroup, recordado = false)
        val aMano = f.candidato.enlace?.url?.takeIf { !sola }?.let { EnlaceElegido(it, f.candidato.texto, f.candidato.bingeGroup) }
        empezar(f, aMano)
    }

    fun ofertaPulsada() {
        when (val o = _estado.value.oferta) {
            is Oferta.Saltar -> mpv.saltarExactoA(o.hastaMs / 1000.0)
            is Oferta.Siguiente -> siguiente()
            is Oferta.SiguesViendo -> seguirViendo()
            Oferta.Ninguna -> Unit
        }
    }

    /**
     * Esc o el aspa: se quita la cuenta del siguiente episodio y la pastilla se queda para pulsarla. false si no había
     * ninguna en marcha, y entonces Esc hace lo de siempre.
     */
    fun cancelarSiguiente(): Boolean {
        if (_estado.value.oferta !is Oferta.Siguiente || !siguienteDelVideo.cancelar()) return false
        _estado.update { it.copy(oferta = Oferta.Siguiente()) }
        return true
    }

    /** Con un panel abierto la cuenta del siguiente espera. */
    fun panelAbierto(si: Boolean) { panelAbierto = si }

    /** Y con la ventana minimizada. */
    fun segundoPlano(si: Boolean) { enSegundoPlano = si }

    /** La pantalla avisa de si los controles están a la vista: con ellos vuelve el botón de saltar. */
    fun controlesVisibles(visibles: Boolean) {
        controlesVisibles = visibles
        val o = _estado.value.oferta
        _estado.update { it.copy(ofertaVisible = visibilidadSalto.visible(o, visibles, ahoraMs())) }
    }

    /** Los controles tapan por abajo [parte] del alto de la ventana (0, si no se ven): los subtítulos se ponen encima. */
    fun controlesTapan(parte: Float) = mpv.subirSubtitulos(parte)

    private fun ahoraMs() = System.nanoTime() / 1_000_000

    /** El siguiente episodio, pedido por la persona (la pastilla, el botón, la tecla N o «Seguir viendo»). */
    fun siguiente() {
        sigoAhi()
        pasarAlSiguiente()
    }

    private fun pasarAlSiguiente() {
        val s = peticion.siguiente ?: return
        if (preguntar()) return elegirEnlaceDelSiguiente(s)
        dejarEsteEpisodio()
        carga = ambito.launch {
            val despues = runCatching { buscadorSiguiente.despues(peticion, s) }.getOrNull()
            val grupo = elegido?.bingeGroup ?: peticion.bingeGroup
            // El episodio nuevo ya va con lo que diga Ajustes › Idioma.
            idiomas = idiomasEnUso()
            abrirEpisodio(peticion.paraEpisodio(s, despues, grupo).conElegido(enlacesElegidos, contenido))
        }
    }

    private fun dejarEsteEpisodio() {
        guardarPunto(final = true)
        vistos.otroTitulo()
        // Ya, antes de buscar: lo que enseñaba un panel abierto era del episodio que se deja.
        _estado.update { it.copy(cambiosEpisodio = it.cambiosEpisodio + 1, eligiendo = null) }
        carga?.cancel()
    }

    private fun abrirEpisodio(p: PeticionReproduccion) {
        peticion = p
        urlAddon = p.urlAddon
        hallazgo = null
        elegido = null
        lineaFuente = null
        intentos = IntentosFuente(ordenServicios())
        _estado.update { it.copy(fuente = null, urlFuente = null, fuentes = emptyList(), idiomas = idiomas) }
        empezar(aMano = p.elegidoAMano)
    }

    /**
     * «Preguntar siempre»: los enlaces de [s] se eligen sin quitar lo que suena, así que cerrar la lista deja en el episodio que se veía. Ya
     * no empieza solo, y su pastilla se queda para tocarla.
     */
    private fun elegirEnlaceDelSiguiente(s: EpisodioReproducible) {
        if (_estado.value.eligiendo != null) return
        siguienteDelVideo.eligiendo()
        _estado.update { it.copy(eligiendo = EligiendoSiguiente(peticion.subtituloSiguiente.orEmpty(), EstadoFuentes.Buscando)) }
        val esta = peticion
        val grupo = elegido?.bingeGroup ?: peticion.bingeGroup
        buscandoSiguiente?.cancel()
        buscandoSiguiente = ambito.launch {
            val otra = idiomasEnUso()
            val despues = runCatching { buscadorSiguiente.despues(esta, s) }.getOrNull()
            val sinNombre = esta.paraEpisodio(s, despues, grupo)
            // El nombre en castellano, sin frenar la lista más de la cuenta.
            val p = withTimeoutOrNull(COMPLETAR_MS) {
                try { completar.completar(sinNombre) } catch (c: kotlinx.coroutines.CancellationException) { throw c } catch (_: Exception) { null }
            } ?: sinNombre
            ensureActive()
            _estado.update { it.copy(eligiendo = it.eligiendo?.copy(titulo = p.subtitulo.orEmpty())) }
            val lista = try {
                val busqueda = try { datosFuentes.busqueda(p, otra.contenido) } catch (c: kotlinx.coroutines.CancellationException) { throw c } catch (_: Exception) { p.busqueda() }
                EstadoFuentes.de(p, motor.buscar(busqueda, preferencias().con(otra), p.bingeGroup), ordenServicios().size > 1, falta())
            } catch (c: kotlinx.coroutines.CancellationException) {
                throw c
            } catch (e: Exception) {
                EstadoFuentes.sinPreguntar(e)
            }
            ensureActive()
            _estado.update { it.copy(eligiendo = it.eligiendo?.copy(lista = lista)) }
        }
    }

    /** El enlace elegido para el siguiente episodio: ahora sí se deja este. */
    fun elegirDelSiguiente(f: Puntuado) {
        val lista = _estado.value.eligiendo?.lista as? EstadoFuentes.Lista ?: return
        val p = EstadoFuentes.conFuente(lista.peticion, f) ?: return
        buscandoSiguiente?.cancel()
        dejarEsteEpisodio()
        // El episodio nuevo ya va con lo que diga Ajustes › Idioma.
        idiomas = idiomasEnUso()
        abrirEpisodio(p)
    }

    /** Se cierra la lista del siguiente sin elegir. Si el vídeo lo paró «¿Sigues viendo?», sigue. */
    fun dejarDeElegir() {
        if (_estado.value.eligiendo == null) return
        buscandoSiguiente?.cancel()
        _estado.update { it.copy(eligiendo = null) }
        if (paradoParaPreguntar) {
            paradoParaPreguntar = false
            if (!finContado) mpv.pausar(false)
        }
    }

    /** Al cerrar la ventana: guarda el punto (o lo da por visto) y avisa a Trakt. Espera a que se haya contado. */
    suspend fun salir() {
        if (!empezado) return
        empezado = false
        // En el final ya contado no hay nada nuevo que decir, pero sí esperar a que haya salido.
        if (finContado) {
            withContext(NonCancellable) { withTimeoutOrNull(5_000) { AVISOS.avisar { }.await() } }
            return
        }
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
        if (finContado) return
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
         * Dónde empieza mpv: en [posicionMs] si se pidió; si no, en el [progreso] guardado (en %) si está a medias
         * ([Avance.aMedias], como en Android); null es el principio.
         */
        fun inicio(posicionMs: Long?, progreso: Double?): String? {
            if (posicionMs != null) return if (posicionMs > 0) "%.1f".format(java.util.Locale.ROOT, posicionMs / 1000.0) else null
            if (progreso == null || !Avance.aMedias(progreso)) return null
            return "%.2f%%".format(java.util.Locale.ROOT, progreso)
        }
    }
}
