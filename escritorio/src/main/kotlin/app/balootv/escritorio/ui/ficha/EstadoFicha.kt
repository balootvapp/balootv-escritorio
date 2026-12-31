package app.balootv.escritorio.ui.ficha

import app.balootv.cerebro.idioma.RegionEnUso
import app.balootv.cerebro.inicio.SerieSinSeguir
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import app.balootv.escritorio.reproductor.CONTENIDO
import app.balootv.cerebro.addons.FallosFuentes
import app.balootv.cerebro.servicio.Conexion
import app.balootv.escritorio.reproductor.SinDirecciones
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import app.balootv.cerebro.catalogo.OpcionEpisodio
import app.balootv.cerebro.catalogo.NumeracionTmdb
import app.balootv.escritorio.Aplicacion
import app.balootv.escritorio.ficha.EpisodioVista
import app.balootv.escritorio.ficha.FichaCompleta
import app.balootv.escritorio.ficha.MenuDeEpisodio
import app.balootv.escritorio.ficha.Saga
import app.balootv.escritorio.ficha.SerieAMano
import app.balootv.escritorio.ficha.Toca
import app.balootv.escritorio.inicio.Apuntado
import app.balootv.escritorio.inicio.DeTrakt
import app.balootv.escritorio.reproductor.EpisodioReproducible
import app.balootv.escritorio.reproductor.PeticionReproduccion
import app.balootv.escritorio.simkl.HistorialEnSimkl
import app.balootv.escritorio.ui.Destino
import app.balootv.cerebro.fuentes.Eleccion
import app.balootv.cerebro.fuentes.LineasFuente
import app.balootv.cerebro.fuentes.mostrables
import app.balootv.cerebro.fuentes.Puntuado
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import app.balootv.cerebro.Hallazgo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

/** Lo de «Cambiar enlace» desde la ficha: buscando, la lista (vacía: nada que elegir) o por qué no hay. */
sealed interface EstadoFuentes {
    data object Cerrado : EstadoFuentes
    data object Buscando : EstadoFuentes
    /** [recomendada]: la dirección de la que eligió el motor (va arriba, en su recuadro); null si no eligió. */
    data class Lista(
        val fuentes: List<Puntuado>,
        val peticion: PeticionReproduccion,
        val recomendada: String? = null,
        val variosServicios: Boolean = false,
    ) : EstadoFuentes
    data class Fallo(val escrito: Escrito) : EstadoFuentes {
        val texto: String get() = escrito.texto
    }

    companion object {
        /** Lo que se enseña tras buscar [p]. [falta]: qué falta para poder buscar, en palabras; null si nada. */
        fun de(p: PeticionReproduccion, h: Hallazgo, variosServicios: Boolean, falta: String?): EstadoFuentes {
            val mejor = (h.eleccion as? Eleccion.Elegido)?.mejor?.candidato?.enlace?.url
            val lista = LineasFuente.sinRepetir(h.eleccion.mostrables, mejor)
            return when {
                lista.isNotEmpty() -> Lista(lista, p, mejor, variosServicios)
                falta != null -> Fallo(Escrito.fijo(falta))
                h.fallos.isNotEmpty() -> Fallo(Escrito { SinDirecciones.enTexto(FallosFuentes.texto(h.fallos)) })
                else -> Fallo(Escrito { Frases.ventana.ningunaFuente })
            }
        }

        /** No se ha podido ni preguntar a las fuentes. */
        fun sinPreguntar(t: Throwable): EstadoFuentes = Fallo(Escrito { SinDirecciones.enTexto(Frases.fuentes.sinPreguntar(t.message)) })

        /** [p] con el enlace de [f], para que el reproductor no busque otro. Null si la fuente no trae enlace. */
        fun conFuente(p: PeticionReproduccion, f: Puntuado): PeticionReproduccion? {
            val url = f.candidato.enlace?.url ?: return null
            return p.copy(urlAddon = url, textoFuente = f.candidato.texto, bingeGroup = f.candidato.bingeGroup)
        }
    }
}

/**
 * La ficha de una película o de una serie. Todo llega por partes: la ficha de TMDB primero; la nota, la saga, los
 * episodios y lo visto, después y cada uno por su lado (si uno falla, el resto sigue).
 */
class EstadoFicha(
    private val app: Aplicacion,
    private val ambito: CoroutineScope,
    val destino: Destino.Ficha,
    private val reproducir: (PeticionReproduccion) -> Unit,
    private val ahora: () -> Instant = Instant::now,
    /** Se ha marcado algo desde el menú de un episodio: lo que enseña Inicio ha cambiado. */
    private val alMarcar: () -> Unit = {},
) {
    /** El nombre del servicio en uso, para «TorBox tiene que prepararla». */
    val servicio: String get() = app.cuenta.enUso.servicio.nombre

    /** Qué falta para poder buscar (la clave, las fuentes o fuentes de este servicio), en palabras; null si nada. */
    private fun faltaPara(): String? =
        Conexion.falta(app.cuenta.servicios.value, app.cuenta.fuentes.value)?.let { "${it.titulo}. ${it.texto}" }

    var ficha by mutableStateOf<FichaCompleta?>(null)
        private set
    var fallo by mutableStateOf(false)
        private set
    var nota by mutableStateOf<Float?>(null)
        private set
    var saga by mutableStateOf<Saga?>(null)
        private set
    /** Lo visto de la película, en % (para «Seguir»); null si no se ha empezado. */
    var progreso by mutableStateOf<Double?>(null)
        private set

    // Series
    var episodios by mutableStateOf<List<EpisodioVista>>(emptyList())
        private set
    var falloEpisodios by mutableStateOf(false)
        private set
    var cargandoEpisodios by mutableStateOf(false)
        private set
    var temporada by mutableStateOf<Int?>(null)
        private set
    var vistos by mutableStateOf<Set<Pair<Int, Int>>>(emptySet())
        private set
    /** Lo visto que ha dicho la cuenta, y si ya lo ha dicho (o no hay): antes no se ofrece marcar la temporada. */
    private var enCuenta: Set<Pair<Int, Int>> = emptySet()
    private var fechasEnCuenta: Map<Pair<Int, Int>, Instant> = emptyMap()
    private var vistosSabidos = false

    /** El menú de un episodio, abierto en [donde]; con [pregunta], pidiendo confirmar lo de la temporada entera. */
    data class MenuAbierto(
        val episodio: EpisodioVista,
        val opciones: List<OpcionEpisodio>,
        val donde: Offset,
        val volver: (() -> Unit)?,
        val pregunta: OpcionEpisodio? = null,
    )

    var menu by mutableStateOf<MenuAbierto?>(null)
        private set
    val conCuenta: Boolean get() = app.episodiosAMano.conCuenta

    /** Lo visto de cada episodio empezado en este PC, en %. */
    var aMedias by mutableStateOf<Map<Pair<Int, Int>, Double>>(emptyMap())
        private set
    var toca by mutableStateOf<EpisodioVista?>(null)
        private set

    /** El episodio con el que se ha abierto la ficha («Episodios de esta semana») si aún no ha salido: se dice cuándo sale y [toca] es otro. */
    val anunciado: EpisodioVista?
        get() = destino.episodio?.let { p -> episodios.firstOrNull { it.temporada == p.temporada && it.numero == p.episodio } }?.takeIf { it.estreno(ahora()) != null }

    var fuentes by mutableStateOf<EstadoFuentes>(EstadoFuentes.Cerrado)
        private set
    var aviso by mutableStateOf<Escrito?>(null)
        private set

    /** Lo que se va a ver, arriba de la lista, si la ha abierto Reproducir. Null con «Cambiar enlace». */
    var tituloFuentes by mutableStateOf<String?>(null)
        private set
    /** El episodio de la lista abierta; null en una película. */
    var episodioFuentes by mutableStateOf<String?>(null)
        private set
    private var buscandoFuentes: Job? = null

    /** Cambia cuando se recuerda o se olvida un enlace elegido a mano. */
    val elegidos get() = app.enlacesElegidos.cambios
    private var autoReproducir = destino.reproducir
    private val tmdb: Int? = destino.tarjeta.tmdbId
    private val serie = destino.tarjeta.serie

    /** Lo que se está pidiendo: al cambiar de región se corta y no llega nada de la otra. */
    private var carga: Job? = null
    private val nombres = mutableListOf<Job>()

    /** Los episodios con los nombres de Cinemeta, para ponerles los de otra región. */
    private var sinTraducir: List<EpisodioVista> = emptyList()

    /** Es una serie que se ha dejado de seguir: la ficha ofrece volver a seguirla. */
    var noSigue by mutableStateOf(false)
        private set

    init {
        if (serie) ambito.launch { app.sinSeguir.numeros.collect { noSigue = tmdb in it } }
    }

    fun volverASeguir() {
        val id = tmdb ?: return
        val nombre = ficha?.tarjeta?.nombre ?: destino.tarjeta.nombre
        ambito.launch {
            val bien = app.sinSeguir.poner(SerieSinSeguir(id, nombre), seguir = true)
            aviso = Escrito { if (bien) Frases.acciones.laSiguesOtraVez(nombre) else Frases.acciones.noSeHaPodidoGuardar }
        }
    }

    val temporadas: List<Int> get() = episodios.map { it.temporada }.distinct()
    val deTemporada: List<EpisodioVista> get() = episodios.filter { it.temporada == temporada }

    fun cargar() {
        fallo = false
        val id = tmdb ?: run { fallo = true; return }
        carga?.cancel()
        carga = ambito.launch {
            val f = app.fichas.ficha(serie, id)
            if (f == null) { fallo = true; return@launch }
            ficha = f
            launch { nota = f.imdb?.let { app.cinemeta.nota(serie, it) } }
            if (serie) {
                if (episodios.isEmpty() || cargandoEpisodios) cargarEpisodios(f) else renombrar(f)
            } else {
                launch { progreso = runCatching { peticion(f, null)?.let { app.seguimiento.progresoGuardado(it) } }.getOrNull()?.takeIf { it > 0 } }
                f.coleccion?.let { c -> launch { saga = app.fichas.saga(c, hoy(), vistasLocales()) } }
                if (autoReproducir) { autoReproducir = false; reproducir() }
            }
        }
    }

    /** La misma ficha en la región nueva, con su saga y los nombres de sus episodios. La nota y lo visto no cambian. */
    fun otraRegion() {
        nombres.forEach { it.cancel() }
        nombres.clear()
        ficha = null
        saga = null
        cargar()
    }

    /** Los episodios son los mismos; cambian sus nombres. La temporada abierta y el que toca se quedan. */
    private fun renombrar(f: FichaCompleta) {
        episodios = sinTraducir
        toca = toca?.let { a -> episodios.firstOrNull { it.temporada == a.temporada && it.numero == a.numero } }
        enCastellano(f, temporada)
    }

    fun reintentarEpisodios() { ficha?.let { ambito.launch { cargarEpisodios(it) } } }

    private suspend fun cargarEpisodios(f: FichaCompleta) {
        cargandoEpisodios = true
        falloEpisodios = false
        // Los especiales, al final, como en la tele.
        val cinemeta = f.imdb?.let { app.cinemeta.episodios(it).orEmpty() + app.cinemeta.especiales(it) }
        if (cinemeta.isNullOrEmpty()) { falloEpisodios = true; cargandoEpisodios = false; return }
        sinTraducir = cinemeta.map { EpisodioVista(it.temporada, it.numero, it.nombre, emision = it.emision) }
        episodios = sinTraducir
        aMedias = empezadosAqui(f.tmdb)
        // Al volver del reproductor, lo que dijo la cuenta sigue valiendo hasta que conteste otra vez.
        vistos = app.episodiosAMano.vistosDe(f.tmdb, enCuenta)
        vistosSabidos = vistosSabidos || !app.episodiosAMano.conCuenta
        elegirToca()
        // Al volver de ver un especial se sigue en ellos.
        temporada = temporada?.takeIf { it == 0 } ?: anunciado?.temporada ?: toca?.temporada ?: temporadas.firstOrNull()
        cargandoEpisodios = false
        enCastellano(f, temporada)
        // Lo visto en Trakt llega aparte: la lista no lo espera.
        if (app.trakt.conCuenta) ambito.launch {
            runCatching { app.episodiosAMano.subir() }
            val p = app.trakt.progreso(f.imdb!!) ?: return@launch
            val deTrakt = p.seasons.orEmpty().filter { (it.number ?: -1) >= 0 }.flatMap { t ->
                t.episodes.orEmpty().filter { it.completed == true }.mapNotNull { e -> e.number?.let { t.number!! to it } }
            }
            enCuenta = deTrakt.toSet()
            fechasEnCuenta = DeTrakt.fechas(p)
            vistosSabidos = true
            vistos = app.episodiosAMano.vistosDe(f.tmdb, enCuenta)
            val antes = toca
            elegirToca()
            if (antes != toca && toca?.temporada != temporada && temporada != 0 && anunciado == null && !autoReproducir) { temporada = toca?.temporada; enCastellano(f, temporada) }
        }
        // Con SIMKL, de lo visto que ya guardó el Inicio, sin pedir nada (la cuota de SIMKL es corta).
        else if (app.simkl.conCuenta) ambito.launch {
            val guardado = runCatching { app.historialSimkl.guardado() }.getOrNull() ?: return@launch
            enCuenta = HistorialEnSimkl.episodiosVistos(guardado.vistos, f.tmdb, f.imdb)
            fechasEnCuenta = HistorialEnSimkl.fechas(guardado.vistos, f.tmdb, f.imdb)
            vistosSabidos = true
            vistos = app.episodiosAMano.vistosDe(f.tmdb, enCuenta)
            val antes = toca
            elegirToca()
            if (antes != toca && toca?.temporada != temporada && temporada != 0 && anunciado == null && !autoReproducir) { temporada = toca?.temporada; enCastellano(f, temporada) }
        }
        if (autoReproducir) { autoReproducir = false; reproducir() }
    }

    private fun empezadosAqui(tmdb: Int): Map<Pair<Int, Int>, Double> = app.puntos.todos().mapNotNull { (clave, p) ->
        val partes = clave.split(":")
        if (partes.size != 4 || partes[0] != tmdb.toString() || partes[1] != "serie") return@mapNotNull null
        val t = partes[2].toIntOrNull() ?: return@mapNotNull null
        val n = partes[3].toIntOrNull() ?: return@mapNotNull null
        (t to n) to p.progreso
    }.toMap()

    /** Lo que ofrece el menú de [e]; vacío si no hay nada que marcar (aún no se ha emitido). */
    fun opcionesDe(e: EpisodioVista): List<OpcionEpisodio> = menuDeEpisodio().opciones(e)

    private fun menuDeEpisodio() = MenuDeEpisodio(episodios, vistos, vistosSabidos, ahora())

    fun abrirMenu(e: EpisodioVista, donde: Offset, volver: (() -> Unit)?) {
        val opciones = opcionesDe(e)
        if (opciones.isNotEmpty()) menu = MenuAbierto(e, opciones, donde, volver)
    }

    /** false si no estaba abierto (para que Esc siga con lo demás). */
    fun cerrarMenu(): Boolean {
        val m = menu ?: return false
        menu = null
        m.volver?.invoke()
        return true
    }

    /** Una opción del menú: lo de la temporada entera se pregunta antes ([MenuAbierto.pregunta]); lo demás, al momento. */
    fun elegirEnMenu(m: MenuAbierto, opcion: OpcionEpisodio) {
        // Un segundo clic mientras el menú se desvanece no repite nada.
        if (menu !== m) return
        if (opcion.deTemporada && m.pregunta == null) {
            menu = m.copy(pregunta = opcion)
            return
        }
        cerrarMenu()
        marcar(m.episodio, opcion)
    }

    /** Se ve al momento; la cuenta se entera después y lo que no llegue queda por subir. */
    private fun marcar(e: EpisodioVista, opcion: OpcionEpisodio) {
        val f = ficha ?: return
        val cambian = menuDeEpisodio().cambia(e, opcion)
        if (cambian.isEmpty()) return
        val visto = opcion == OpcionEpisodio.MARCAR_VISTO || opcion == OpcionEpisodio.MARCAR_TEMPORADA
        app.episodiosAMano.apuntar(SerieAMano(f.tmdb, f.imdb, f.tarjeta.nombre), cambian, visto, vistosSabidos)
        aMedias = empezadosAqui(f.tmdb)
        vistos = app.episodiosAMano.vistosDe(f.tmdb, enCuenta)
        elegirToca()
        // En el ámbito del programa: sigue aunque se cierre la ficha.
        app.ambito.launch {
            runCatching { app.episodiosAMano.subir() }
            if (app.episodiosAMano.limite) aviso = if (app.simkl.conCuenta) Escrito { Frases.ventana.limiteDeSimkl } else Escrito { Frases.ventana.limiteDeTrakt }
            alMarcar()
        }
    }

    private fun elegirToca() {
        // Lo que no trae fecha no dice si se vio antes o después de una pausa, y no cuenta para apartarla.
        val dePc = tmdb?.let { app.vistos.fechasDe(it) }.orEmpty()
        val fechas = (fechasEnCuenta.keys + dePc.keys).filter { it in vistos }.associateWith { maxOf(fechasEnCuenta[it] ?: Instant.EPOCH, dePc[it] ?: Instant.EPOCH) }
        val masReciente = Toca.aMedias(aMedias, { (t, n) -> app.puntos.leer("${tmdb}:serie:$t:$n")?.enMs ?: 0 }, fechas)
        toca = Toca.episodio(episodios, vistos, masReciente, destino.episodio?.let { it.temporada to it.episodio }, ahora())
    }

    fun elegirTemporada(t: Int) {
        temporada = t
        ficha?.let { enCastellano(it, t) }
    }

    /** Pone los episodios de [t] en el idioma de la región con TMDB (nombre, sinopsis, imagen y duración), si casan. */
    private fun enCastellano(f: FichaCompleta, t: Int?) {
        t ?: return
        nombres.removeAll { it.isCompleted }
        nombres += ambito.launch {
            val mapa = NumeracionTmdb.enTmdb(episodios.map { it.temporada to it.numero }, f.temporadas)
            val deEsta = episodios.filter { it.temporada == t }
            val pedidas = deEsta.mapNotNull { mapa[it.temporada to it.numero]?.first }.distinct()
                .associateWith { s -> async { app.fichas.temporada(f.tmdb, s) } }.mapValues { it.value.await() }
            if (pedidas.values.all { it == null }) return@launch
            episodios = episodios.map { e ->
                if (e.temporada != t) return@map e
                val (s, n) = mapa[e.temporada to e.numero] ?: return@map e
                val es = pedidas[s]?.get(n) ?: return@map e
                e.copy(nombre = es.nombre ?: e.nombre, sinopsis = es.sinopsis, imagen = es.imagen, duracionMin = es.duracionMin)
            }
            toca = toca?.let { a -> episodios.firstOrNull { it.temporada == a.temporada && it.numero == a.numero } }
        }
    }

    /** «Al pulsar Reproducir» está en «Preguntar siempre». */
    private val preguntar: Boolean get() = app.ajustes.valor.value.preguntarSiempre

    /** Reproducir: la película o, en una serie, [e] (sin él, el que toca). Con «Preguntar siempre», se abren sus enlaces. */
    fun reproducir(e: EpisodioVista? = null) {
        val f = ficha ?: return
        val ep = if (f.serie) (e ?: toca ?: return) else null
        val p = peticion(f, ep) ?: run { aviso = Escrito { SIN_IMDB }; return }
        if (preguntar) abrirFuentes(p, titulo = p.subtitulo ?: p.titulo) else reproducir(p)
    }

    /** Si «Reproducir» va a poner el enlace que la persona eligió la otra vez para la película o el episodio que toca. */
    fun conElElegido(): Boolean {
        val f = ficha ?: return false
        if (preguntar || f.serie && toca == null) return false
        return peticion(f, if (f.serie) toca else null)?.conElegido(app.enlacesElegidos, CONTENIDO)?.recordado == true
    }

    fun abrirFuentes() {
        val f = ficha ?: return
        val p = peticion(f, if (f.serie) toca else null) ?: run { aviso = Escrito { SIN_IMDB }; return }
        abrirFuentes(p, titulo = null)
    }

    private fun abrirFuentes(p: PeticionReproduccion, titulo: String?) {
        buscandoFuentes?.cancel()
        tituloFuentes = titulo
        episodioFuentes = p.subtitulo
        fuentes = EstadoFuentes.Buscando
        buscandoFuentes = ambito.launch {
            val busqueda = runCatching { app.datosFuentes.busqueda(p, CONTENIDO) }.getOrElse { p.busqueda() }
            val h = runCatching { app.motor.buscar(busqueda, app.preferencias()) }.getOrElse {
                if (it is CancellationException) throw it
                fuentes = EstadoFuentes.sinPreguntar(it)
                return@launch
            }
            fuentes = EstadoFuentes.de(p, h, app.cuenta.servicios.value.orden.size > 1, faltaPara())
        }
    }

    fun elegirFuente(f: Puntuado) {
        val l = fuentes as? EstadoFuentes.Lista ?: return
        val p = EstadoFuentes.conFuente(l.peticion, f) ?: return
        cerrarFuentes()
        reproducir(p)
    }

    /** false si no estaba abierto (para que Esc vuelva atrás). */
    fun cerrarFuentes(): Boolean {
        if (fuentes == EstadoFuentes.Cerrado) return false
        buscandoFuentes?.cancel()
        fuentes = EstadoFuentes.Cerrado
        return true
    }

    fun enLista(): Boolean = tmdb != null && app.miLista.titulos.value.any { it.serie == serie && it.tmdb == tmdb }

    fun alternarLista() {
        val f = ficha ?: return
        ambito.launch {
            app.miLista.alternar(Apuntado(f.serie, f.tmdb, f.tarjeta.nombre, f.anio, f.imdb))
            if (app.miLista.limite) aviso = if (app.miLista.enSimkl) Escrito { Frases.ventana.limiteDeSimkl }
            else Escrito { Frases.ventana.limiteDeTrakt }
        }
    }

    fun quitarAviso() { aviso = null }

    fun avisar(texto: Escrito) { aviso = texto }

    /** Tras cerrar el reproductor: lo visto y lo empezado han cambiado. */
    fun alVolver() {
        val f = ficha ?: return
        ambito.launch {
            if (f.serie) cargarEpisodios(f)
            else progreso = runCatching { peticion(f, null)?.let { app.seguimiento.progresoGuardado(it) } }.getOrNull()?.takeIf { it > 0 }
        }
    }

    private fun vistasLocales(): Set<Int> = app.vistos.todos().filter { !it.serie }.mapTo(HashSet()) { it.tmdb }

    private fun hoy() = LocalDate.now(RegionEnUso.actual.zona)

    private fun peticion(f: FichaCompleta, ep: EpisodioVista?): PeticionReproduccion? {
        val imdb = f.imdb ?: return null
        val siguiente = ep?.let { Toca.despues(episodios, it, ahora()) }
        return PeticionReproduccion(
            tmdbId = f.tmdb, imdb = imdb, serie = f.serie, titulo = f.tarjeta.nombre, tituloEs = f.tarjeta.nombre,
            tituloMx = f.tituloMx, tituloOriginal = f.tituloOriginal, anio = f.anio,
            duracionMin = ep?.duracionMin ?: f.duracionMin, anime = f.anime,
            episodio = ep?.let { EpisodioReproducible(it.temporada, it.numero, it.nombre) },
            siguiente = siguiente?.let { EpisodioReproducible(it.temporada, it.numero, it.nombre) },
            fondo = f.tarjeta.fondo, logo = f.tarjeta.logo,
        )
    }

    companion object {
        val SIN_IMDB: String get() = Frases.ventana.sinImdb
    }
}
