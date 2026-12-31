package app.balootv.escritorio.ficha

import app.balootv.cerebro.catalogo.LoVistoDeTemporada
import app.balootv.cerebro.catalogo.OpcionEpisodio
import app.balootv.cerebro.simkl.EpisodioSimkl
import app.balootv.cerebro.simkl.MedioSimkl
import app.balootv.cerebro.simkl.TituloSimkl
import app.balootv.escritorio.datos.FicheroJson
import app.balootv.escritorio.datos.PuntosLocales
import app.balootv.escritorio.inicio.DeTrakt
import app.balootv.escritorio.inicio.RegistroVisto
import app.balootv.escritorio.inicio.VistosLocales
import app.balootv.escritorio.simkl.RepositorioSimkl
import app.balootv.escritorio.simkl.SinContarSimkl
import app.balootv.escritorio.trakt.Escritura
import app.balootv.escritorio.trakt.RepositorioTrakt
import app.balootv.escritorio.trakt.TraktIds
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

/** Una serie, con lo que hace falta para escribir sus episodios aquí y en la cuenta. */
data class SerieAMano(val tmdb: Int, val imdb: String?, val nombre: String)

/** Un episodio marcado a mano como visto o no visto, para la cuenta [cuenta]. [porSubir]: ella aún no lo sabe. */
@Serializable
data class MarcaEpisodio(
    val tmdb: Int,
    val imdb: String?,
    val nombre: String,
    val temporada: Int,
    val episodio: Int,
    val visto: Boolean,
    val enMs: Long,
    val cuenta: String,
    val porSubir: Boolean = true,
    /** Se marcó visto sin que la cuenta hubiera dicho lo que ya tenía: antes de subirlo se le pregunta, que otra vez contaría doble. */
    val porMirar: Boolean = false,
)

/**
 * Lo del menú de un episodio en la ficha: marcarlo, desmarcarlo o hacerlo con su temporada. Primero se apunta en este PC
 * y después en la cuenta; lo que no llegue queda en `marcas-episodios.json` y se sube otro rato. Mientras la cuenta no lo
 * sepa, y durante [VENTANA] después (lo guardado de SIMKL va por detrás), la marca manda sobre lo que ella diga. Sin
 * cuenta basta con lo visto en este PC. Los episodios van con los números de Cinemeta, como los apunta el reproductor.
 */
class EpisodiosAMano(
    carpeta: File,
    private val trakt: RepositorioTrakt,
    private val simkl: RepositorioSimkl,
    private val vistos: VistosLocales,
    private val puntos: PuntosLocales,
    /** Quita de lo pendiente del reproductor los vistos de unos episodios: si no, subirían después de desmarcarlos. */
    private val olvidarPendientes: (tmdb: Int, episodios: Set<Pair<Int, Int>>) -> Unit = { _, _ -> },
    /** Los episodios marcados vistos que no han llegado a SIMKL, para que su serie se siga igual. */
    private val sinContar: SinContarSimkl? = null,
    private val ahora: () -> Instant = Instant::now,
) {
    private val fichero = FicheroJson(File(carpeta, "marcas-episodios.json"), ListSerializer(MarcaEpisodio.serializer())) { emptyList() }
    private val turno = Mutex()

    /** La última escritura chocó con el límite diario de la cuenta: queda pendiente. */
    @Volatile var limite: Boolean = false
        private set

    private fun cuenta(): String? = when {
        simkl.conCuenta -> "simkl:${simkl.cuenta}"
        trakt.conCuenta -> "trakt:${trakt.usuario}"
        else -> null
    }

    val conCuenta: Boolean get() = cuenta() != null

    /**
     * Apunta en este PC [episodios] como vistos o no vistos, al momento. Lo de la cuenta lo lleva [subir]. [sabido]: la cuenta
     * ya había dicho lo visto de la serie.
     */
    fun apuntar(serie: SerieAMano, episodios: Collection<Pair<Int, Int>>, visto: Boolean, sabido: Boolean = true) {
        val estos = episodios.toSet()
        if (estos.isEmpty()) return
        val en = ahora().truncatedTo(ChronoUnit.SECONDS).toEpochMilli()
        if (visto) {
            vistos.apuntar(estos.map { (t, e) -> RegistroVisto(true, serie.tmdb, serie.nombre, en, t, e, serie.imdb) })
            estos.forEach { (t, e) -> puntos.borrar("${serie.tmdb}:serie:$t:$e") }
        } else {
            vistos.quitar(serie.tmdb, estos)
            olvidarPendientes(serie.tmdb, estos)
        }
        val cuenta = cuenta() ?: return
        fichero.cambiar { antes ->
            // Desmarcado hace un momento y sin subir: la cuenta lo sigue teniendo, y apuntarlo sin preguntarle lo contaría dos veces.
            val porQuitar = antes.filter { it.tmdb == serie.tmdb && it.cuenta == cuenta && it.porSubir && !it.visto }.mapTo(HashSet()) { it.temporada to it.episodio }
            antes.filterNot { it.tmdb == serie.tmdb && it.temporada to it.episodio in estos || !it.porSubir && !it.reciente() } +
                estos.map { (t, e) -> MarcaEpisodio(serie.tmdb, serie.imdb, serie.nombre, t, e, visto, en, cuenta, porMirar = visto && (!sabido || t to e in porQuitar)) }
        }
    }

    /**
     * Esos [episodios] se han quitado ya de la cuenta por otro lado (el Historial): se olvidan aquí sin escribir nada en ella, también
     * lo que se marcó a mano o quedaba por subir.
     */
    fun olvidar(tmdb: Int, episodios: Set<Pair<Int, Int>>) {
        vistos.quitar(tmdb, episodios)
        olvidarPendientes(tmdb, episodios)
        fichero.cambiar { todas -> todas.filterNot { it.tmdb == tmdb && it.temporada to it.episodio in episodios } }
    }

    /** Si ese episodio se marcó visto a mano después de [desde] y la cuenta de ahora aún no lo sabe. */
    fun quedaPorSubir(tmdb: Int, temporada: Int, episodio: Int, desde: Instant): Boolean {
        val cuenta = cuenta()
        return fichero.leer().any {
            it.tmdb == tmdb && it.temporada == temporada && it.episodio == episodio && it.visto && it.porSubir && it.cuenta == cuenta &&
                Instant.ofEpochMilli(it.enMs).isAfter(desde)
        }
    }

    /** Sube lo que falte de la cuenta de ahora, en una petición por serie y por tanda. Lo que no llegue se queda para otra vez. */
    suspend fun subir() = turno.withLock {
        limite = false
        val cuenta = cuenta() ?: return@withLock
        // Un «no visto» de un episodio que después se ha vuelto a ver aquí ya no se sube: quitaría de la cuenta también lo recién
        // visto. Al desmarcarlo se borró de lo visto en este PC, así que si está es de después.
        fichero.cambiar { todas ->
            val aqui = vistosAqui(todas.mapTo(HashSet()) { it.tmdb })
            todas.filterNot { it.porSubir && !it.visto && it.cuenta == cuenta && Triple(it.tmdb, it.temporada, it.episodio) in aqui }
        }
        val tandas = fichero.leer().filter { it.porSubir && it.cuenta == cuenta }.groupBy { Triple(it.tmdb, it.visto, it.enMs) }.values.toList()
        for ((i, tanda) in tandas.withIndex()) {
            val r = if (simkl.conCuenta) aSimkl(tanda) else aTrakt(tanda)
            // Si se para aquí, las de detrás tampoco han llegado.
            if (simkl.conCuenta && r != Escritura.HECHA) (if (r == Escritura.ERROR) listOf(tanda) else tandas.drop(i)).forEach(::apuntarSinContar)
            if (simkl.conCuenta && r == Escritura.HECHA && tanda.first().visto) sinContar?.haLlegado(tanda.first().tmdb, tanda.mapTo(HashSet()) { it.temporada to it.episodio })
            if (r == Escritura.LIMITE) limite = true
            if (r == Escritura.LIMITE || r == Escritura.SIN_RED) return@withLock
            // Lo que SIMKL rechaza no se intenta en bucle. En Trakt un fallo puede ser suyo y pasajero: se insiste un día.
            if (r == Escritura.ERROR && !simkl.conCuenta && !tanda.first().esDeAntes()) continue
            val subidas = tanda.toSet()
            fichero.cambiar { todas -> todas.map { if (it in subidas) it.copy(porSubir = false) else it } }
        }
    }

    /**
     * Lo visto de la serie [tmdb]: lo de la cuenta ([deCuenta]) con lo marcado aquí encima, y lo de este PC. Lo que se haya
     * visto aquí después de desmarcarlo vuelve a contar.
     */
    fun vistosDe(tmdb: Int, deCuenta: Set<Pair<Int, Int>>): Set<Pair<Int, Int>> {
        val cuenta = cuenta()
        val marcas = fichero.leer().filter { it.tmdb == tmdb && it.cuenta == cuenta && (it.porSubir || it.reciente()) }
        val (si, no) = marcas.partition { it.visto }
        val aqui = vistosAqui(setOf(tmdb)).map { (_, t, e) -> t to e }
        return deCuenta + si.map { it.temporada to it.episodio } - no.mapTo(HashSet()) { it.temporada to it.episodio } + aqui
    }

    /** Los episodios de [series] vistos en este PC (serie, temporada y número). */
    private fun vistosAqui(series: Set<Int>): Set<Triple<Int, Int, Int>> = vistos.todos().filter { it.serie && it.tmdb in series }
        .mapNotNullTo(HashSet()) { r -> r.temporada?.let { t -> r.episodio?.let { Triple(r.tmdb, t, it) } } }

    private fun MarcaEpisodio.reciente() = Duration.between(Instant.ofEpochMilli(enMs), ahora()) <= VENTANA

    private fun MarcaEpisodio.esDeAntes() = Duration.between(Instant.ofEpochMilli(enMs), ahora()) > Duration.ofDays(1)

    private fun apuntarSinContar(tanda: List<MarcaEpisodio>) {
        val una = tanda.first()
        if (una.visto) sinContar?.apuntar(una.tmdb, una.imdb, una.nombre, tanda.map { it.temporada to it.episodio }, Instant.ofEpochMilli(una.enMs))
    }

    private suspend fun aTrakt(tanda: List<MarcaEpisodio>): Escritura {
        val una = tanda.first()
        val ids = TraktIds(tmdb = una.tmdb, imdb = una.imdb?.takeIf { it.startsWith("tt") })
        val episodios = tanda.map { it.temporada to it.episodio }
        if (!una.visto) return trakt.quitarVistos(ids, episodios)
        val faltan = if (tanda.none { it.porMirar } || ids.imdb == null) episodios else {
            val dicho = trakt.preguntarProgreso(ids.imdb)
            // Sin respuesta no se sabe: se queda para otra vez. Si Trakt falla con esta serie un día entero, se sube sin saberlo.
            if (dicho.fallo != null && !(dicho.fallo == Escritura.ERROR && una.esDeAntes())) return dicho.fallo
            // Si no la conoce por su IMDb, se le manda igual: puede conocerla por el de TMDB.
            val ya = DeTrakt.episodiosVistos(dicho.progreso)
            episodios.filter { it !in ya }
        }
        val r = if (faltan.isEmpty()) Escritura.HECHA else trakt.marcarVistos(ids, faltan, Instant.ofEpochMilli(una.enMs).toString())
        // Si estaba a medias, su pausa lo dejaría en Seguir viendo.
        if (r == Escritura.HECHA) trakt.playback().orEmpty()
            .filter { p -> (p.show?.ids?.tmdb == una.tmdb || (una.imdb != null && p.show?.ids?.imdb == una.imdb)) && (p.episode?.season to p.episode?.number) in episodios }
            .mapNotNull { it.id }.forEach { trakt.borrarPlayback(it) }
        return r
    }

    private suspend fun aSimkl(tanda: List<MarcaEpisodio>): Escritura {
        val una = tanda.first()
        val titulo = TituloSimkl(MedioSimkl.SERIE, una.tmdb, una.imdb?.takeIf { it.startsWith("tt") }, una.nombre.ifBlank { null })
        val episodios = tanda.map { EpisodioSimkl(it.temporada, it.episodio) }
        if (!una.visto) return simkl.quitarVistos(titulo, episodios)
        val r = simkl.marcarVistos(titulo, episodios, Instant.ofEpochMilli(una.enMs))
        if (r == Escritura.HECHA) simkl.pausados().orEmpty()
            .filter { p -> (p.titulo.tmdb == una.tmdb || (una.imdb != null && p.titulo.imdb == una.imdb)) && p.episodio in episodios }
            .forEach { simkl.borrarPausado(it.id) }
        return r
    }

    companion object {
        /** Lo que tarda como mucho en ponerse al día lo guardado de la cuenta, como en Android. */
        val VENTANA: Duration = Duration.ofHours(3)
    }
}

/** Lo que ofrece el menú de un episodio de la lista [episodios] y lo que cambia cada opción, con lo [vistos] de la serie. */
class MenuDeEpisodio(private val episodios: List<EpisodioVista>, private val vistos: Set<Pair<Int, Int>>, private val sabido: Boolean, private val ahora: Instant) {
    private fun vistosDe(t: Int) = vistos.filter { it.first == t }.mapTo(HashSet()) { it.second }
    private fun emitidosDe(t: Int) = episodios.filter { it.temporada == t && it.emision?.isAfter(ahora) == false }.map { it.numero }

    /** Vacío si aún no se ha emitido: no hay nada que marcar. */
    fun opciones(e: EpisodioVista): List<OpcionEpisodio> {
        val visto = e.temporada to e.numero in vistos
        if (!visto && e.emision?.isAfter(ahora) == true) return emptyList()
        return LoVistoDeTemporada.opciones(visto, emitidosDe(e.temporada), vistosDe(e.temporada), sabido)
    }

    fun cambia(e: EpisodioVista, opcion: OpcionEpisodio): List<Pair<Int, Int>> = when (opcion) {
        // La cuenta ha podido contestar con el menú abierto: si ya está como se pide, no se repite.
        OpcionEpisodio.MARCAR_VISTO -> listOf(e.numero).filter { it !in vistosDe(e.temporada) }
        OpcionEpisodio.MARCAR_NO_VISTO -> listOf(e.numero)
        OpcionEpisodio.MARCAR_TEMPORADA -> LoVistoDeTemporada.porMarcar(emitidosDe(e.temporada), vistosDe(e.temporada))
        OpcionEpisodio.DESMARCAR_TEMPORADA -> LoVistoDeTemporada.porQuitar(vistosDe(e.temporada))
    }.map { e.temporada to it }
}
