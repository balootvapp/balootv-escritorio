package app.balootv.escritorio.inicio

import app.balootv.cerebro.inicio.EpisodiosSemana
import app.balootv.cerebro.inicio.SerieSeguida
import app.balootv.cerebro.textos.Frases
import app.balootv.escritorio.modelo.Tarjeta
import app.balootv.escritorio.trakt.TraktEpisodioProgreso
import app.balootv.escritorio.trakt.TraktIds
import app.balootv.escritorio.trakt.TraktPelicula
import app.balootv.escritorio.trakt.TraktProgreso
import app.balootv.escritorio.trakt.TraktSerie
import app.balootv.escritorio.trakt.TraktVisto
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import app.balootv.cerebro.idioma.RegionContenido
import java.time.Instant
import java.time.LocalDate

/** Un episodio de la ficha: con el que empieza una temporada nueva o el que sale esta semana. */
@Serializable
data class EpisodioFicha(val temporada: Int, val episodio: Int)

/**
 * Lo que el Inicio guarda en disco y rehace una vez al día de Madrid (el de la tele). [entrada] va sin
 * [EntradaIdeas.enLista]: Mi lista y Seguir viendo cambian a cada rato y se cruzan al dibujar.
 */
@Serializable
data class InicioGuardado(
    val refrescadaEn: Long,
    /** El formato de lo guardado: si es de otro, se rehace aunque sea de hoy. */
    val version: Int = 0,
    val entrada: EntradaIdeas,
    val series: List<SerieEstrenos>,
    /** Qué episodio de la ficha es cada uno que TMDB numera de otra manera, por [claveEpisodio]. */
    val enLaFicha: Map<String, EpisodioFicha> = emptyMap(),
    /** La cuenta de Trakt con la que se hizo; null, sin cuenta: con lo visto en este PC y TMDB. */
    val cuenta: String? = null,
    /** Sin cuenta, la [SinCuenta.huella] de lo visto en este PC: si cambia, se rehace. */
    val huella: String? = null,
    /** Alguna petición falló al hacerlo (sin red): faltan filas, no vale para todo el día y se vuelve a intentar. */
    val incompleta: Boolean = false,
    /** De qué región es. No se escribe, porque cada una tiene su fichero. */
    @Transient val region: RegionContenido = RegionContenido.CASTELLANO,
) {
    companion object {
        /**
         * 2: filas de [FilasInicio.POR_FILA] títulos, con su ficha de TMDB. 3: sabe si quedó a medias (lo guardado antes
         * pudo hacerse sin red y darse por bueno) y trae el próximo episodio de cada serie. 4: sin las series abandonadas
         * en la cuenta ni lo visto antes de ponerlas a cero. 5: el próximo episodio lleva el día de aquí, el de la ficha.
         * 6: y su número en ella.
         */
        const val VERSION = 6
        /** El de lo publicado hasta ahora se lee igual (lo nuevo tiene valor por defecto): vale hasta que se rehace. */
        const val VERSION_ANTERIOR = 3

        /** El episodio [temporada]x[episodio] de TMDB en [enLaFicha]. */
        fun claveEpisodio(titulo: Titulo, temporada: Int, episodio: Int) = "${titulo.clave}|$temporada|$episodio"
    }
}

/** Una fila del Inicio lista para dibujar. [temporadas]: por id de tarjeta, dónde abrir la ficha (la temporada nueva o el episodio de esta semana). */
data class FilaInicio(
    val clave: String,
    val titulo: String,
    val tarjetas: List<Tarjeta>,
    val temporadas: Map<String, EpisodioFicha> = emptyMap(),
)

/** Un título de Seguir viendo: su id (el de la ficha: `tmdb:N` o `tt…`) y si es una serie. */
data class EnCurso(val id: String, val serie: Boolean)

/** Lo que llega de Trakt, en los tipos del Inicio. */
object DeTrakt {
    private val TERMINADAS = setOf("ended", "canceled")

    fun ids(d: TraktIds?): Ids? = d?.takeIf { it.tmdb != null || it.trakt != null }?.let { Ids(it.tmdb, it.imdb, it.trakt) }

    fun pelicula(m: TraktPelicula?): Titulo? =
        m?.let { ids(it.ids) }?.let { Titulo.minimo(Tipo.PELICULA, it, m.title.orEmpty(), m.year) }

    fun serie(s: TraktSerie?): Titulo? =
        s?.let { ids(it.ids) }?.let { Titulo.minimo(Tipo.SERIE, it, s.title.orEmpty(), s.year) }

    fun instante(texto: String?): Instant? = texto?.let { runCatching { Instant.parse(it) }.getOrNull() }

    /** Si la serie puede estrenar temporada: ni terminada ni cancelada, y con ids de Trakt y de TMDB. */
    fun puedeEstrenar(s: TraktSerie?): Boolean =
        s?.status?.lowercase() !in TERMINADAS && s?.ids?.trakt != null && s.ids.tmdb != null

    /**
     * Si la serie vista [v] se sigue: no está entre las [abandonadas] (ids de Trakt) y, si se puso a cero, se ha visto algo
     * después.
     */
    fun seSigue(v: TraktVisto, abandonadas: Set<Int>): Boolean {
        if (v.show?.ids?.trakt in abandonadas) return false
        val cero = instante(v.resetAt) ?: return true
        return instante(v.lastWatchedAt)?.isBefore(cero) == false
    }

    /**
     * La mayor temporada con algún episodio completado (`progress/watched`); 0 si ninguna. Si la serie se puso a cero, solo
     * cuentan los vistos desde entonces.
     */
    fun ultimaTemporadaVista(p: TraktProgreso?): Int {
        val cero = instante(p?.resetAt)
        return p?.seasons.orEmpty().filter { t ->
            t.episodes.orEmpty().any { visto(it, cero) }
        }.maxOfOrNull { it.number ?: 0 } ?: 0
    }

    /** Cuándo se vio cada episodio de los vistos; los que no traen fecha, fuera. */
    fun fechas(p: TraktProgreso?): Map<Pair<Int, Int>, Instant> {
        val cero = instante(p?.resetAt)
        return p?.seasons.orEmpty().flatMap { t ->
            t.episodes.orEmpty().filter { visto(it, cero) }.mapNotNull { e -> ((t.number ?: return@mapNotNull null) to (e.number ?: return@mapNotNull null)) to (instante(e.lastWatchedAt) ?: return@mapNotNull null) }
        }.toMap()
    }

    /** Los episodios vistos (temporada y número). Si la serie se puso a cero, solo los vistos desde entonces. */
    fun episodiosVistos(p: TraktProgreso?): Set<Pair<Int?, Int?>> {
        val cero = instante(p?.resetAt)
        return p?.seasons.orEmpty().flatMapTo(HashSet()) { t -> t.episodes.orEmpty().filter { visto(it, cero) }.map { t.number to it.number } }
    }

    private fun visto(e: TraktEpisodioProgreso, cero: Instant?) =
        e.completed == true && (cero == null || instante(e.lastWatchedAt)?.isBefore(cero) == false)
}

/** Las filas del Inicio a partir de lo guardado y de lo que está en Mi lista o en Seguir viendo ahora. */
object FilasInicio {
    /**
     * Títulos por fila en el escritorio: 20, como las de Películas, para que lleguen al borde de una
     * ventana maximizada. El contrato del móvil y la tele sigue en [Ideas.MAXIMO_POR_FILA].
     */
    const val POR_FILA = 20

    /**
     * [enLista] ya no quita nada de las filas; Seguir viendo cuenta como visto. [sinSeguir]: los números de TMDB de las series
     * que se han dejado de seguir, que no salen en los estrenos ([deEstrenos]).
     */
    fun de(
        todo: InicioGuardado, @Suppress("UNUSED_PARAMETER") enLista: List<Marca>, enCurso: List<EnCurso>, hoy: LocalDate,
        sinSeguir: Set<Int> = emptySet(),
    ): List<FilaInicio> {
        val guardado = if (sinSeguir.isEmpty()) todo else todo.copy(series = todo.series.filterNot { it.titulo.ids.tmdb in sinSeguir })
        val porImdb = indiceImdb(guardado)
        val deSeguir = enCurso.mapNotNull { marca(if (it.serie) Tipo.SERIE else Tipo.PELICULA, it.id, null, null, porImdb) }
        val nueva = TemporadaNueva.calcular(guardado.series, hoy)
        val filas = Ideas.componer(guardado.entrada.copy(vistos = guardado.entrada.vistos + deSeguir), FiltroIdeas.Todo, POR_FILA, nueva)
        val deIdeas = filas.mapNotNull { fila ->
            val clase = fila.clase
            val temporadas = (clase as? ClaseFila.TemporadaNueva)?.temporadas.orEmpty()
            val enFicha = HashMap<String, EpisodioFicha>()
            val tarjetas = fila.titulos.mapNotNull { t ->
                val temporada = temporadas[t.clave] ?: return@mapNotNull tarjeta(t)
                val episodio = guardado.enLaFicha[InicioGuardado.claveEpisodio(t, temporada, 1)] ?: EpisodioFicha(temporada, 1)
                tarjeta(t, Frases.ficha.temporadaNumero(episodio.temporada))?.also { enFicha[it.id] = episodio }
            }
            tarjetas.takeIf { it.isNotEmpty() }?.let { FilaInicio(clave(clase), nombre(clase), it, enFicha) }
        }
        val semana = episodiosSemana(guardado, nueva, hoy) ?: return deIdeas
        val delante = deIdeas.takeWhile { it.clave == TEMPORADA }
        return delante + semana + deIdeas.drop(delante.size)
    }

    /**
     * «Episodios de esta semana», detrás de la temporada nueva: el día y el episodio donde los demás carteles llevan el
     * año. No es de [Ideas] porque ese es el contrato con el móvil, que tiene la suya. La ficha se abre en ese episodio,
     * con el número que lleva en ella.
     */
    private fun episodiosSemana(guardado: InicioGuardado, nueva: List<Estreno>, hoy: LocalDate): FilaInicio? {
        val seguidas = guardado.series.map { SerieSeguida(it.titulo, it.titulo.clave, it.ultimaTemporadaVista, it.proximo) }
        val enFicha = HashMap<String, EpisodioFicha>()
        val tarjetas = EpisodiosSemana.sinTemporadaNueva(EpisodiosSemana.calcular(seguidas, hoy), nueva.mapTo(HashSet()) { it.titulo.clave to it.temporada })
            .mapNotNull { e ->
                val p = e.proximo
                // El día va también sobre el cartel, para verlo sin pasar por él; el episodio, solo en la cabecera.
                val enElla = guardado.enLaFicha[InicioGuardado.claveEpisodio(e.titulo, p.temporada, p.episodio)] ?: EpisodioFicha(p.temporada, p.episodio)
                tarjeta(e.titulo, EpisodiosSemana.rotulo(p.fecha, hoy, enElla.temporada, enElla.episodio))?.copy(rotulo = EpisodiosSemana.dia(p.fecha, hoy))?.also { enFicha[it.id] = enElla }
            }
        return tarjetas.takeIf { it.isNotEmpty() }?.let { FilaInicio(EPISODIOS, Frases.inicio.episodiosDeLaSemana, it, enFicha) }
    }

    const val TEMPORADA = "ideas:temporada"
    const val EPISODIOS = "ideas:episodios"

    /** Las dos filas con los estrenos de las series que se siguen: solo en ellas se ofrece «Dejar de seguir». */
    fun deEstrenos(clave: String): Boolean = clave == TEMPORADA || clave == EPISODIOS

    /**
     * Un título de Mi lista o de Seguir viendo como [Marca]. La ficha lo nombra con `tmdb:N`, `trakt:N` o el id de
     * IMDb; las ideas, con TMDB o Trakt: un `tt…` sin más se busca entre los títulos del Inicio por su id de IMDb.
     */
    fun marca(tipo: Tipo, id: String, tmdb: Int?, trakt: Int?, porImdb: Map<Pair<Tipo, String?>, Titulo>): Marca? {
        val deTmdb = tmdb ?: id.removePrefix("tmdb:").takeIf { id.startsWith("tmdb:") }?.toIntOrNull()
        val deTrakt = trakt ?: id.removePrefix("trakt:").takeIf { id.startsWith("trakt:") }?.toIntOrNull()
        if (deTmdb != null || deTrakt != null) return Marca(tipo, Ids(deTmdb, null, deTrakt))
        return porImdb[tipo to id]?.let { Marca(tipo, it.ids) }
    }

    fun indiceImdb(guardado: InicioGuardado): Map<Pair<Tipo, String?>, Titulo> =
        todos(guardado.entrada).filter { it.ids.imdb != null }.associateBy { it.tipo to it.ids.imdb }

    fun tarjeta(t: Titulo, detalle: String? = null): Tarjeta? {
        val id = t.ids.tmdb?.let { "tmdb:$it" } ?: t.ids.imdb ?: return null
        return Tarjeta(
            id = id,
            serie = t.tipo == Tipo.SERIE,
            nombre = t.titulo,
            cartel = t.cartel,
            fondo = t.fondo,
            logo = t.logo,
            sinopsis = t.sinopsis,
            detalle = detalle ?: t.anio?.toString(),
            generos = t.generos,
            imdb = t.ids.imdb,
            anio = t.anio,
        )
    }

    private fun todos(e: EntradaIdeas): List<Titulo> =
        e.paraTi + e.porqueViste.flatMap { it.relacionados } + e.estaSemana + e.esteMes + e.imprescindibles

    private fun clave(c: ClaseFila): String = when (c) {
        is ClaseFila.TemporadaNueva -> TEMPORADA
        ClaseFila.ParaTi -> "ideas:para-ti"
        is ClaseFila.PorqueViste -> "ideas:porque:${c.titulo.clave}"
        ClaseFila.EstaSemana -> "ideas:semana"
        ClaseFila.EsteMes -> "ideas:mes"
        ClaseFila.Imprescindibles -> "ideas:imprescindibles"
    }

    private fun nombre(c: ClaseFila): String = when (c) {
        is ClaseFila.TemporadaNueva -> Frases.inicio.temporadaNueva
        ClaseFila.ParaTi -> Frases.carteles.paraTi
        is ClaseFila.PorqueViste -> Frases.inicio.porqueViste(c.titulo.titulo)
        ClaseFila.EstaSemana -> Frases.inicio.estaSemana
        ClaseFila.EsteMes -> Frases.inicio.masVistoMes
        ClaseFila.Imprescindibles -> Frases.inicio.imprescindibles
    }
}
