package app.balootv.escritorio

import app.balootv.cerebro.inicio.SeriesSinSeguir
import app.balootv.escritorio.datos.AlmacenCifrado
import app.balootv.escritorio.datos.Carpetas
import app.balootv.escritorio.datos.Cifrador
import app.balootv.escritorio.datos.CifradorDpapi
import app.balootv.escritorio.datos.Cuenta
import app.balootv.escritorio.datos.PuntosLocales
import app.balootv.escritorio.reproductor.BuscadorSiguiente
import app.balootv.escritorio.reproductor.DatosFuentes
import app.balootv.escritorio.reproductor.Seguimiento
import app.balootv.escritorio.reproductor.SeguimientoLocal
import app.balootv.cerebro.MotorFuentes
import app.balootv.cerebro.addons.ClienteAddons
import app.balootv.cerebro.addons.FuentesUsuario
import app.balootv.cerebro.fuentes.Origenes
import app.balootv.cerebro.fuentes.Preferencias
import app.balootv.cerebro.idioma.RegionContenido
import app.balootv.cerebro.idioma.RegionEnUso
import app.balootv.cerebro.reproduccion.ClienteIntroDb
import app.balootv.cerebro.reproduccion.ClienteSubtitulos
import app.balootv.cerebro.servicio.CuentaServicio
import app.balootv.cerebro.servicio.Resolutor
import app.balootv.escritorio.catalogo.CatalogoBalooTV
import app.balootv.cerebro.catalogo.ClienteTmdbCatalogo
import app.balootv.cerebro.catalogo.ClienteTraktMasVisto
import app.balootv.escritorio.episodios.BuscadorSiguienteCinemeta
import app.balootv.escritorio.episodios.ClienteCinemeta
import app.balootv.escritorio.inicio.ClienteTmdbInicio
import app.balootv.escritorio.inicio.MiLista
import app.balootv.escritorio.inicio.RepositorioInicio
import app.balootv.escritorio.inicio.RepositorioSeguir
import app.balootv.escritorio.inicio.VistosLocales
import app.balootv.escritorio.simkl.AlmacenSimkl
import app.balootv.escritorio.simkl.RepositorioSimkl
import app.balootv.escritorio.simkl.SeguimientoDeCuenta
import app.balootv.escritorio.simkl.SeguimientoSimkl
import app.balootv.escritorio.simkl.VinculacionSimkl
import app.balootv.escritorio.tmdb.DatosFuentesTmdb
import app.balootv.escritorio.tmdb.Notas
import app.balootv.escritorio.trakt.AlmacenSesion
import app.balootv.escritorio.trakt.ClienteTrakt
import app.balootv.escritorio.trakt.RepositorioTrakt
import app.balootv.escritorio.trakt.SeguimientoTrakt
import app.balootv.escritorio.trakt.Vinculacion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Las piezas del programa, hechas a mano (en el escritorio no hay Hilt): una por programa, creadas al arrancar.
 */
open class Aplicacion(
    val carpeta: File = Carpetas.datos(),
    cifrador: Cifrador = CifradorDpapi(),
) {
    /** Antes que nada, para que lo demás ya se cree en el idioma guardado. */
    val ajustes = app.balootv.escritorio.datos.Ajustes(carpeta).also {
        // Lo primero, en qué idioma se lee el programa y se ve todo: de eso depende lo que se pide y lo que se pinta.
        app.balootv.cerebro.idioma.IdiomasEnUso.poner(it.valor.value.idiomas())
        // «Cómo mostrar los enlaces», para todas las listas de enlaces; al cambiarla en Ajustes se pone al día allí.
        app.balootv.cerebro.fuentes.VistaEnlacesAparato.actual = it.valor.value.vistaEnlaces()
        app.balootv.escritorio.ui.tema.LetraEnUso.cargar(it.valor.value.tamanoLetra, it.valor.value.tamanoDescripcion)
        app.balootv.escritorio.ui.componentes.Antispoiler.activo = it.valor.value.difuminarSinVer
    }

    init {
        // Antes que nada del motor: la lista de orígenes configurable al compilar.
        Origenes.fijar(Origenes.leer(Construccion.ORIGENES))
        // Lo comprobado al reproducir (qué audio traía de verdad cada enlace), junto a los demás datos.
        app.balootv.cerebro.fuentes.ComprobacionesIdioma.fijar(
            app.balootv.cerebro.fuentes.AlmacenComprobacionesFichero.deCarpeta(carpeta),
        )
    }

    /** Los enlaces apartados, junto a los demás datos; leídos antes de la primera búsqueda. */
    val listaNegra = app.balootv.cerebro.fuentes.AlmacenListaNegra(carpeta).also { it.cargar() }

    /** El audio y los subtítulos elegidos a mano en cada serie, en la misma carpeta. */
    val pistasRecordadas = app.balootv.cerebro.reproduccion.AlmacenPistas(carpeta)

    /** Los subtítulos adelantados o retrasados a mano, en la misma carpeta. */
    val retrasosDeSubtitulos = app.balootv.cerebro.reproduccion.RetrasosDeSubtitulos(carpeta)

    val almacen = AlmacenCifrado(carpeta, cifrador)

    /** El enlace elegido a mano en cada película o episodio, cifrado porque su dirección puede llevar la clave de la persona. */
    val enlacesElegidos = app.balootv.cerebro.reproduccion.EnlacesElegidos(
        leer = { almacen.texto(app.balootv.escritorio.datos.Secretos.ENLACES) },
        escribir = { almacen.guardar(app.balootv.escritorio.datos.Secretos.ENLACES, it) },
    )
    val cuenta = Cuenta(almacen)
    val puntos = PuntosLocales(carpeta)

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    val motor = MotorFuentes(
        ClienteAddons(http, AGENTE), Resolutor(http, AGENTE) { cuenta.enUso.servicio.nombre },
        servicios = { cuenta.servicios.value.orden },
    ) {
        FuentesUsuario.para(cuenta.fuentes.value, cuenta.servicios.value)
    }
    /** Pregunta a las fuentes de subtítulos de Ajustes (cifradas, [subtitulos]) en cada búsqueda. */
    val openSubtitles = ClienteSubtitulos(http, agente = AGENTE, fuentes = { subtitulos.actuales() })
    val introDb = ClienteIntroDb(http, agente = AGENTE)
    val saltosAnime = app.balootv.cerebro.reproduccion.SaltosAnime(http, agente = AGENTE)
    val cuentaServicio = CuentaServicio(http, AGENTE)

    /**
     * El PC decodifica 4K, HEVC y Dolby Vision con mpv (lo pasa a la pantalla que haya), con el tope de peso del móvil
     * (80 Mbps, el de la tele) y los ajustes «Calidad automática» y «Audio del anime».
     */
    open val preferencias: () -> Preferencias = {
        val a = ajustes.valor.value
        Preferencias().con(app.balootv.escritorio.reproductor.idiomasEnUso()).con(app.balootv.cerebro.fuentes.CalidadAutomatica.de(a.calidadAutomatica))
            .con(app.balootv.cerebro.fuentes.AudioDelAnime.de(a.audioAnime))
    }

    val vistos = VistosLocales(carpeta)
    /** Después de [ajustes]: al abrir pasa a cifrado lo que una versión anterior guardó en claro en `ajustes.json`. */
    val subtitulos = app.balootv.escritorio.datos.AlmacenSubtitulos(almacen, ajustes)
    open val actualizador by lazy {
        app.balootv.escritorio.actualizador.Actualizador(
            http, Construccion.ACTUALIZACIONES_URL, Construccion.VERSION, File(cache, "actualizacion"), soloHttps = !Carpetas.esDesarrollo(),
        )
    }
    val cache: File by lazy { Carpetas.cache(carpeta) }

    val sesionTrakt = AlmacenSesion(almacen)
    open val clienteTrakt by lazy { ClienteTrakt(http, Construccion.TRAKT_CLIENT_ID, sesionTrakt) }
    val trakt by lazy { RepositorioTrakt(clienteTrakt) }
    // Una cuenta a la vez: al vincular una, la otra se desvincula en este PC.
    val vinculacion: Vinculacion by lazy { Vinculacion(clienteTrakt, Construccion.TRAKT_CLIENT_ID, ambito, alVincular = { cambioDeCuenta { vinculacionSimkl.desvincular() } }) }

    /** Al vincular una cuenta: se desvincula la otra y Mi lista deja de enseñar la de antes. */
    private fun cambioDeCuenta(desvincularOtra: () -> Unit) {
        desvincularOtra()
        kotlinx.coroutines.runBlocking { miLista.olvidarTitulos() }
    }

    val sesionSimkl = AlmacenSimkl(almacen)
    val configSimkl = app.balootv.cerebro.simkl.ConfigSimkl(Construccion.SIMKL_CLIENT_ID, "windows", Construccion.VERSION)
    val clienteSimkl by lazy { app.balootv.cerebro.simkl.ClienteSimkl(configSimkl, sesionSimkl, http = http) }
    val simkl by lazy { RepositorioSimkl(clienteSimkl, sesionSimkl) }
    val vinculacionSimkl: VinculacionSimkl by lazy {
        val vinculo = app.balootv.cerebro.simkl.VinculoSimkl(clienteSimkl)
        VinculacionSimkl(sesionSimkl, configSimkl.disponible, { vinculo.vincular(it) }, ambito, alVincular = { cambioDeCuenta { vinculacion.desvincular() } })
    }

    open val fichasTmdb: app.balootv.escritorio.inicio.FuenteFichas by lazy { ClienteTmdbInicio.deLaApp(http, cache, Construccion.TMDB_API_KEY) }
    /** En qué plataformas está cada título: un solo cliente, con su caché, para los logos y lo más visto. */
    private val plataformasTmdb by lazy { app.balootv.cerebro.catalogo.ClienteTmdbPlataformas.deLaApp(http, cache, Construccion.TMDB_API_KEY) }
    open val catalogo by lazy {
        val tmdb = ClienteTmdbCatalogo.deLaApp(http, cache, Construccion.TMDB_API_KEY)
        val masVisto = ClienteTraktMasVisto.deLaApp(http, cache, Construccion.TRAKT_CLIENT_ID)
        CatalogoBalooTV(
            tmdb,
            opciones = { ajustes.valor.value.opcionesCatalogo() },
            masVisto = masVisto,
            // «Lo más visto del mes» de cada plataforma: se hace por detrás, una vez al día, y se guarda con los datos.
            porPlataforma = app.balootv.cerebro.catalogo.MasVistoPlataformas.deLaApp(masVisto, plataformasTmdb, tmdb, carpeta),
            // Las filas de Anime, de AniList; lo cruzado con TMDB se guarda en la carpeta de datos, no en la caché. Con
            // su propio cliente de TMDB: las búsquedas del primer día no deben hacer esperar a las filas.
            anime = app.balootv.cerebro.catalogo.AniListAnime(
                app.balootv.cerebro.catalogo.AniListAnime.pedirPorHttp(http),
                ClienteTmdbCatalogo.deLaApp(http, cache, Construccion.TMDB_API_KEY, "balootv_tmdb_anilist", 5),
                carpeta,
            ),
            vistos = { vistosCartel.claves.value },
        )
    }
    /** El logo de la plataforma en los carteles: lo que TMDB dice de cada título, guardado tres días. */
    val logos by lazy {
        app.balootv.cerebro.catalogo.LogosPlataforma(plataformasTmdb)
    }
    open val cinemeta by lazy { ClienteCinemeta(http) }
    /** La nota de IMDb en los carteles (si se pide lo decide el estilo de Ajustes › Catálogo › «Carteles»): id de TMDB y nota de Cinemeta, días en disco. */
    val notasCarteles by lazy {
        app.balootv.cerebro.catalogo.NotasCarteles(
            app.balootv.cerebro.catalogo.ClienteNotasImdb.deLaApp(http, cache, Construccion.TMDB_API_KEY), activa = { true },
        )
    }
    /**
     * Lo que llevan escrito los carteles con estilo: la ficha de TMDB de cada título (cartel sin letras, logotipo,
     * género y año), una por región, guardada con los datos del programa, y la nota de IMDb.
     */
    val datosCarteles by lazy {
        fun fichas(region: RegionContenido) = app.balootv.cerebro.carteles.FichasCarteles(
            app.balootv.cerebro.carteles.ClienteFichas(http, Construccion.TMDB_API_KEY, tmdbDe = { _, _ -> null }, region = region)::leer,
            File(carpeta, region.fichero("fichas_carteles.json")), ambito = ambito,
        )
        app.balootv.cerebro.carteles.DatosCarteles(
            fichas = fichas(RegionContenido.CASTELLANO),
            notas = notasCarteles,
            webs = notasWebs,
            conClave = { notasWebs.estado.value != app.balootv.cerebro.nota.EstadoMdblist.SIN_CLAVE },
            fichasDe = ::fichas,
        )
    }
    private val clienteMdblist by lazy { app.balootv.cerebro.nota.ClienteMdblist(http) }
    /** Las notas de las demás webs («Tus webs»), que llegan con la clave de MDBList de la persona; guardadas con los datos del programa. */
    val notasWebs by lazy { app.balootv.cerebro.nota.NotasWebs(clienteMdblist::leer, File(carpeta, "notas_webs.json"), ambito = ambito) }
    /** La clave de MDBList: cifrada como las de los servicios, comprobada antes de guardarla. */
    val mdblist by lazy { app.balootv.escritorio.carteles.MdblistEnUso(app.balootv.escritorio.carteles.ClaveMdblistGuardada(almacen), notasWebs, clienteMdblist) }
    /** Los títulos reales de la vista previa de Ajustes › Catálogo › «Carteles». */
    val ejemplosCarteles by lazy { app.balootv.escritorio.carteles.BuscadorDeEjemplos(fichasTmdb, datosCarteles, logos, ambito) }
    /** Los logotipos de la cabecera y de la ficha, ya mirados para la escena oscura. */
    val imagenesDeLogo by lazy { app.balootv.escritorio.ui.cabecera.ImagenesDeLogoSkia({ coil3.SingletonImageLoader.get(coil3.PlatformContext.INSTANCE) }) }
    open val buscadorLogo by lazy { app.balootv.escritorio.ui.cabecera.BuscadorLogo(app.balootv.escritorio.ui.cabecera.LogosDeFichas { datosCarteles.fichas }, imagenesDeLogo) }
    val precargaLogos by lazy { app.balootv.escritorio.ui.cabecera.PrecargaLogos(ambito, buscadorLogo) }
    open val fichas by lazy { app.balootv.escritorio.ficha.ClienteFicha(http, Construccion.TMDB_API_KEY) }
    open val notas by lazy { Notas(http, Construccion.TMDB_API_KEY, cinemeta) }
    /** Lo visto en SIMKL (Seguir viendo y las ideas del Inicio), bajado solo cuando cambia. */
    val historialSimkl by lazy { app.balootv.escritorio.simkl.HistorialSimkl(carpeta, simkl) }
    val inicio: RepositorioInicio by lazy { RepositorioInicio(carpeta, trakt, fichasTmdb, vistos, historialSimkl, ambito = ambito, sinSeguir = { sinSeguir.numeros.first() }, episodios = cinemeta::episodios, sinContar = sinContarSimkl::series) }

    /** Lo visto en este PC que no ha llegado a SIMKL. */
    private val sinContarSimkl by lazy { app.balootv.escritorio.simkl.SinContarSimkl(carpeta) { simkl.cuenta.takeIf { simkl.conCuenta } } }

    /** Las series que se han dejado de seguir: en la carpeta de datos y, con Trakt, también en su calendario. */
    val sinSeguir: SeriesSinSeguir by lazy {
        SeriesSinSeguir(
            File(carpeta, "sin-seguir.json"), app.balootv.escritorio.trakt.ApartadasEnTrakt(trakt),
            object : app.balootv.cerebro.inicio.SeriesDeTmdb {
                override suspend fun numero(imdb: String) = fichasTmdb.porImdb(imdb, app.balootv.escritorio.inicio.Tipo.SERIE)
                override suspend fun nombre(tmdb: Int) = fichasTmdb.ficha(app.balootv.escritorio.inicio.Tipo.SERIE, tmdb)?.titulo?.titulo?.ifBlank { null }
            },
            ambito,
        )
    }
    val miLista by lazy { MiLista(carpeta, trakt, simkl) }

    /** Lo visto, para la marca de los carteles: SIMKL si está vinculada, si no Trakt, y lo de este PC. */
    val vistosCartel by lazy {
        app.balootv.escritorio.inicio.VistosCartel(carpeta, cuenta = {
            when {
                simkl.conCuenta -> app.balootv.escritorio.inicio.VistosCartel.Cuenta.Simkl("simkl:${simkl.cuenta}", simkl::completadosSiCambio)
                trakt.conCuenta -> app.balootv.escritorio.inicio.VistosCartel.Cuenta.Trakt(
                    "trakt:${trakt.usuario}", trakt::marcaDeVistos, { trakt.vistos(series = false) }, trakt::seriesVistasConProgreso,
                )
                else -> null
            }
        }, locales = vistos::todos)
    }
    /** Lo quitado de Seguir viendo con el menú del cartel. */
    val quitadosSeguir by lazy { app.balootv.escritorio.inicio.QuitadosSeguir(carpeta) }
    val seguir by lazy { RepositorioSeguir(trakt, puntos, vistos, cinemeta, simkl, quitadosSeguir, historialSimkl, fichasTmdb) }

    /** Para lo que sigue vivo mientras el programa está abierto (la vinculación de Trakt o de SIMKL). */
    val ambito = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        // El nombre visible de cada fuente (el suyo o el que le puso el usuario), al día para enlaces y subtítulos.
        ambito.launch {
            kotlinx.coroutines.flow.combine(cuenta.fuentes, cuenta.servicios, cuenta.nombres, subtitulos.lista) { f, s, n, sub ->
                app.balootv.cerebro.fuentes.NombresPropios.mapa(f, s, n, sub)
            }.collect { app.balootv.cerebro.fuentes.NombresPropios.actual = it }
        }
        // Al vincular Trakt se leen las que tenga apartadas; al desvincularla (o al pasar a otra cuenta) se suelta lo suyo.
        ambito.launch { sesionTrakt.sesion.map { it?.usuario }.distinctUntilChanged().drop(1).collectLatest { sinSeguir.repasar(ya = true) } }
        // Las fichas de los carteles con estilo, del disco, para pintarlos a la primera.
        ambito.launch { RegionEnUso.flujo.collect { datosCarteles.fichas?.cargar() } }
        // La clave de MDBList guardada y las notas que ya trajo.
        ambito.launch { runCatching { mdblist.cargar() } }
        // El nombre de cada fuente se pide a su manifiesto una vez, y otra si cambian las fuentes o los servicios.
        ambito.launch {
            val pedir = app.balootv.cerebro.reproduccion.FuentesSubtitulos.pedirCon(http, AGENTE)
            kotlinx.coroutines.flow.combine(cuenta.fuentes, cuenta.servicios) { _, _ -> }.collect { cuenta.pedirNombres(pedir) }
        }
    }

    private val seguimientoTrakt by lazy { SeguimientoTrakt(trakt, SeguimientoLocal(puntos, vistos), puntos, carpeta) }
    private val seguimientoSimkl by lazy { SeguimientoSimkl(simkl, SeguimientoLocal(puntos, vistos), puntos, carpeta, sinContarSimkl) }
    open val seguimiento: Seguimiento by lazy { SeguimientoDeCuenta(seguimientoTrakt, seguimientoSimkl) { sesionSimkl.conCuenta } }

    /** Los episodios marcados o desmarcados desde su menú, en la ficha de la serie. */
    val episodiosAMano by lazy {
        app.balootv.escritorio.ficha.EpisodiosAMano(carpeta, trakt, simkl, vistos, puntos, olvidarPendientes = { tmdb, episodios ->
            seguimientoTrakt.olvidarPendientes(tmdb, episodios)
            seguimientoSimkl.olvidarPendientes(tmdb, episodios)
        }, sinContar = sinContarSimkl)
    }

    /** Todo lo visto en Trakt, para la pantalla de Historial. Lo que se quita de allí deja de estar visto también en este PC. */
    val historial by lazy {
        app.balootv.escritorio.historial.RepositorioHistorial(carpeta, trakt, trasQuitar = { ultimas ->
            for (e in ultimas) {
                val tmdb = e.titulo.ids.tmdb
                val episodio = e.episodio
                // Se ha vuelto a ver después y Trakt aún no lo sabe: sigue visto, y subirá.
                val desde = e.vistoEn.plus(app.balootv.escritorio.historial.RepositorioHistorial.MISMA_VEZ)
                if (tmdb != null && (seguimientoTrakt.quedaPorSubir(tmdb, episodio?.temporada, episodio?.numero, desde) ||
                        episodio != null && episodiosAMano.quedaPorSubir(tmdb, episodio.temporada, episodio.numero, desde))) continue
                if (episodio != null) tmdb?.let { episodiosAMano.olvidar(it, setOf(episodio.temporada to episodio.numero)) }
                else {
                    tmdb?.let { vistos.quitarPelicula(it); seguimientoTrakt.olvidarPendientes(it, setOf(null to null)) }
                    inicio.olvidarVista(e.titulo.ids)
                }
            }
            if (ultimas.isNotEmpty()) vistosCartel.caducar()
        }, alSubir = { vistosCartel.caducar() })
    }

    /** El número de la ficha de lo que Trakt numera de otra manera. */
    val numeroEnLaFicha by lazy { app.balootv.escritorio.episodios.NumeroEnLaFicha(trakt::temporadas, cinemeta::episodios) }
    val fichasHistorial by lazy { app.balootv.escritorio.historial.FichasDelHistorial(carpeta, fichasTmdb) }

    init {
        // Lo del Historial es de una cuenta: al desvincularla o pasar a otra, fuera.
        ambito.launch { sesionTrakt.sesion.map { it?.usuario }.distinctUntilChanged().drop(1).collectLatest { historial.olvidarOtraCuenta() } }
    }

    /** El episodio que ofrece marcar el menú del cartel de una serie. */
    val episodioDelMenu by lazy {
        app.balootv.escritorio.ficha.EpisodioDelMenu(
            imdb = { fichasTmdb.imdb(app.balootv.escritorio.inicio.Tipo.SERIE, it) },
            episodios = cinemeta::episodios,
            enCuenta = { tmdb, imdb ->
                when {
                    simkl.conCuenta -> historialSimkl.guardado()?.let { app.balootv.escritorio.simkl.HistorialEnSimkl.episodiosVistos(it.vistos, tmdb, imdb) }
                    trakt.conCuenta -> trakt.preguntarProgreso(imdb).takeIf { it.fallo == null }?.let { p ->
                        app.balootv.escritorio.inicio.DeTrakt.episodiosVistos(p.progreso)
                            .mapNotNullTo(HashSet()) { (t, n) -> t?.let { te -> n?.let { te to it } } }
                    }
                    else -> emptySet()
                }
            },
            conLoDeAqui = episodiosAMano::vistosDe,
        )
    }
    open val buscadorSiguiente: BuscadorSiguiente by lazy { BuscadorSiguienteCinemeta(cinemeta) }
    /** Los nombres de los episodios en castellano y el logo, para la pantalla de carga y los controles del vídeo. */
    open val completarPeticion: app.balootv.escritorio.reproductor.CompletarPeticion by lazy {
        app.balootv.escritorio.inicio.CompletarConTmdb(fichasTmdb) { imdb -> cinemeta.episodios(imdb)?.map { it.temporada to it.numero } }
    }
    open val datosFuentes: DatosFuentes by lazy { DatosFuentesTmdb(http, Construccion.TMDB_API_KEY) }

    companion object {
        val AGENTE = "BalooTV-escritorio/${Construccion.VERSION}"
    }
}
