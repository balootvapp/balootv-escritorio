package app.balootv.cerebro.catalogo

import app.balootv.cerebro.idioma.RegionContenido
import app.balootv.cerebro.idioma.RegionEnUso
import app.balootv.cerebro.textos.Frases
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

/**
 * Un título de una fila y la plataforma del filtro (solo con una elegida; sin ella, null). El logo del cartel lo
 * decide [CriterioLogo] con [LogosPlataforma], aparte, para no frenar la fila.
 */
data class TituloEnFila(val titulo: Titulo, val plataforma: Plataforma?)

/**
 * Una página de una fila del catálogo o de una búsqueda. [siguiente]: el `skip` de la página que va detrás.
 * [fallida]: TMDB no respondió; [siguiente] es la misma página, para volver a pedirla. [incompleta]: llegó solo una
 * parte (o la fila de arriba con la que no se repite falló); no se recuerda y [siguiente] vuelve a pedir esta página.
 * [deRespaldo]: una fila de AniList que ha salido de su respaldo porque AniList no llegó a tiempo; se recuerda poco.
 */
data class PaginaTitulos(
    val id: String,
    val titulo: String,
    val serie: Boolean,
    val titulos: List<TituloEnFila>,
    val hayMas: Boolean,
    val siguiente: Int,
    val fallida: Boolean = false,
    val incompleta: Boolean = false,
    internal val deRespaldo: Boolean = false,
)

/**
 * El catálogo de BalooTV, el de la tele (`CatalogoBalooTV.kt`, sin el addon de Nuvio): filas por intención y búsqueda
 * en castellano, desde TMDB, «Lo más visto del mes» desde Trakt y las filas de Anime desde AniList ([anime]), con TMDB
 * y Trakt de respaldo si AniList no llega. Lo usan el móvil y el programa de Windows.
 * Las filas de Películas y Series se piden a todo el catálogo (sin filtrar por las plataformas) salvo que
 * se elija una. [opciones]: las del catálogo en Ajustes, leídas en cada página. [masVisto]: null, sin esa fila.
 * [porPlataforma]: «Lo más visto del mes» con una plataforma elegida; null, entonces no sale.
 * [vistos]: la foto de lo visto de ahora, que solo se pide con «Ocultar lo ya visto» encendido (null, nada visto).
 * Lo visto se quita al cargar cada fila, con una sola foto por fila y sus filas de arriba; la búsqueda no cambia.
 * [region]: en qué idioma y de qué país. Se mira una vez por llamada, así que una fila sale entera de la misma aunque cambie a mitad, y lo
 * que se recuerda de una no sirve para otra.
 */
class Catalogo(
    private val tmdb: FuenteTmdb,
    private val hoy: () -> LocalDate = LocalDate::now,
    private val opciones: () -> OpcionesCatalogo = { OpcionesCatalogo() },
    private val masVisto: FuenteMasVisto? = null,
    private val anime: FuenteAnime? = null,
    private val vistos: () -> Visto? = { null },
    private val porPlataforma: MasVistoPlataformas? = null,
    private val region: () -> RegionContenido = { RegionEnUso.actual },
) {
    private val deCada = ConcurrentHashMap<RegionContenido, CatalogoDeRegion>()

    private fun suyo(): CatalogoDeRegion = deCada.computeIfAbsent(region()) {
        CatalogoDeRegion(it, tmdb.en(it), hoy, opciones, masVisto, anime?.en(it), vistos, porPlataforma?.en(it))
    }

    /** Ver [CatalogoDeRegion.filas]. */
    fun filas(portada: Portada, conPlataforma: Boolean = false): List<Fila> = suyo().filas(portada, conPlataforma)

    /** Ver [CatalogoDeRegion.prepararMasVisto]. */
    suspend fun prepararMasVisto(portada: Portada, conPlataforma: Boolean = false): Job? = suyo().prepararMasVisto(portada, conPlataforma)

    /** Ver [CatalogoDeRegion.deTemporada]. */
    suspend fun deTemporada(): PaginaTitulos? = suyo().deTemporada()

    /** Ver [CatalogoDeRegion.fila]. */
    suspend fun fila(id: String, skip: Int, plataforma: Int? = null): PaginaTitulos = suyo().fila(id, skip, plataforma)

    /** Una página de búsqueda de [tipo]: lo conocido primero y solo con cartel. */
    suspend fun buscar(tipo: TipoFila, texto: String, skip: Int): PaginaTitulos = suyo().buscar(tipo, texto, skip)

    companion object {
        const val BUSCAR_PELICULAS = "buscar-peliculas"
        const val BUSCAR_SERIES = "buscar-series"
        const val POR_PAGINA = 40
        const val IMAGENES = "https://image.tmdb.org/t/p"

        /** Cómo se llama en el Inicio la fila de temporada [id] («Películas de Navidad»), en el idioma de ahora. */
        fun tituloDeTemporada(id: String): String? = ConfigCatalogo.fila(id)?.let { Frases.inicio.peliculasDe(it.titulo) }
    }
}

/** El [Catalogo] de una sola [region]; las fuentes ya vienen en ella. */
internal class CatalogoDeRegion(
    private val region: RegionContenido,
    private val tmdb: FuenteTmdb,
    private val hoy: () -> LocalDate,
    private val opciones: () -> OpcionesCatalogo,
    private val masVisto: FuenteMasVisto?,
    private val anime: FuenteAnime?,
    private val vistos: () -> Visto?,
    private val porPlataforma: MasVistoPlataformas?,
) {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** [foto]: lo visto con lo que se quitó; otra foto es otra clave (se compara por identidad). */
    private data class Clave(val id: String, val plataforma: Int?, val opciones: OpcionesCatalogo, val hoy: LocalDate, val foto: Visto?)
    private class Recordada(val desde: Long, val pagina: Deferred<PaginaTitulos>) {
        @Volatile var dura: Long = RECORDAR_MS
    }

    /** Las primeras páginas, compartidas entre las filas que las piden a la vez (para no repetir de arriba abajo). */
    private val primeras = HashMap<Clave, Recordada>()

    /**
     * Las filas de [portada] de hoy, en el orden elegido en Ajustes. Con [conPlataforma], «Lo más visto del mes» es lo de
     * esa plataforma si hay de dónde sacarlo ([porPlataforma]) y, si no, no sale. Sin fuente de lo más visto, sin esas
     * filas («De esta temporada» sí sale: le basta TMDB; la de Anime, si hay AniList).
     */
    fun filas(portada: Portada, conPlataforma: Boolean = false): List<Fila> =
        ConfigCatalogo.filas(portada, hoy(), opciones(), region).filterNot {
            conPlataforma && porPlataforma == null && it.origen == OrigenFila.MAS_VISTO ||
                masVisto == null && (it.origen == OrigenFila.MAS_VISTO || it.origen == OrigenFila.MAS_VISTO_ANIME) &&
                (anime == null || it.aniList == null)
        }

    /**
     * Va preparando por detrás «Lo más visto del mes» por plataforma de [portada]. Sin plataforma elegida
     * ([conPlataforma] false) solo se adelanta para quien ha filtrado por plataforma hace poco: son cientos de
     * consultas. Devuelve el trabajo si todavía no hay ninguna lista entera que enseñar: al acabar, la fila se puede
     * completar.
     */
    suspend fun prepararMasVisto(portada: Portada, conPlataforma: Boolean = false): Job? {
        val fila = filas(portada, conPlataforma = true).firstOrNull { it.origen == OrigenFila.MAS_VISTO } ?: return null
        return if (conPlataforma) porPlataforma?.preparar(fila.tipo) else porPlataforma?.adelantar(fila.tipo)
    }

    /**
     * La fila de temporada de hoy para el Inicio: la de Películas («Películas de Navidad»), si no se ha escondido en
     * Ajustes. null si hoy no hay ninguna; vacía y [PaginaTitulos.fallida] si TMDB no responde.
     */
    suspend fun deTemporada(): PaginaTitulos? {
        val f = filas(Portada.PELICULAS).firstOrNull { it.temporada != null } ?: return null
        // El nombre se escribe ahora: la página puede venir de la memoria, con el del idioma de antes.
        return fila(f.id, 0).let { it.copy(titulo = Catalogo.tituloDeTemporada(f.id) ?: it.titulo) }
    }

    /**
     * Una página de la fila [id] ([ConfigCatalogo.fila]). [plataforma]: el id de una sola plataforma (null: todas).
     * Si TMDB no responde, la fila sale vacía y [PaginaTitulos.fallida]. Un id que ya no existe da una fila vacía.
     */
    suspend fun fila(id: String, skip: Int, plataforma: Int? = null): PaginaTitulos {
        val opciones = opciones()
        return fila(id, skip, plataforma, opciones, if (opciones.ocultarVistos) vistos() else null)
    }

    private suspend fun fila(id: String, skip: Int, plataforma: Int?, opciones: OpcionesCatalogo, foto: Visto?): PaginaTitulos {
        if (skip > 0) return pedir(id, skip, plataforma, foto)
        val clave = Clave(id, plataforma, opciones, hoy(), foto)
        val ahora = System.currentTimeMillis()
        val recordada = synchronized(primeras) {
            primeras[clave]?.takeIf { ahora - it.desde < it.dura }
                ?: Recordada(ahora, ambito.async { pedir(id, 0, plataforma, foto) }).also { primeras[clave] = it }
        }
        val p = runCatching { recordada.pagina.await() }.getOrElse { e -> olvidar(clave, recordada); throw e }
        if (p.fallida || p.incompleta) olvidar(clave, recordada)
        // El respaldo de una fila de AniList, poco: AniList sigue preparando la lista y la próxima vez puede estar.
        if (p.deRespaldo) recordada.dura = RECORDAR_RESPALDO_MS
        return p
    }

    private fun olvidar(clave: Clave, r: Recordada) = synchronized(primeras) { if (primeras[clave] === r) primeras.remove(clave) }

    private suspend fun pedir(id: String, skip: Int, plataforma: Int?, foto: Visto?): PaginaTitulos {
        val fila = ConfigCatalogo.fila(id) ?: return PaginaTitulos(id, id, false, emptyList(), false, skip)
        // El anime nunca se filtra por plataforma.
        val conPlataforma = plataforma.takeUnless { fila.sinPlataformas }
        val elegida = conPlataforma?.let { p -> ConfigCatalogo.plataformas(region).firstOrNull { it.id == p } }
        // Lo que ya enseñan las filas de arriba (su primera página) no sale aquí. Si alguna de ellas no ha llegado
        // entera, esta tampoco se recuerda: al volver a pedirla se quitan bien los repetidos.
        // La lista de AniList de esta fila se pide a la vez que las de arriba: no se suman las dos esperas.
        val (deArriba, conAniList) = coroutineScope {
            val opciones = opciones()
            val arriba = ConfigCatalogo.sinRepetirDe(id, hoy(), opciones, region).map { async { fila(it, 0, conPlataforma, opciones, foto) } }
            val propia = async { deAniList(fila, skip) }
            arriba.awaitAll() to propia.await()
        }
        val arriba = deArriba.flatMap { p -> p.titulos.map { it.titulo.tmdbId } }.toSet()
        val p = conAniList ?: when (fila.origen) {
            OrigenFila.MAS_VISTO -> masVisto(fila, skip, elegida)
            OrigenFila.MAS_VISTO_ANIME -> masVistoAnime(fila, skip)
            OrigenFila.ANIME_TEMPORADA -> temporada(fila, skip, foto)
            OrigenFila.TMDB -> if (fila.sinPlataformas) anime(fila, skip, foto) else descubrir(fila, skip, elegida, foto)
        }.let { r ->
            if (fila.aniList == null || anime == null) return@let r
            // El respaldo de Anime, con los carteles en castellano o en inglés que ya se sepan (sin esperar a los demás).
            val conCartel = anime.conCarteles(r.titulos.map { it.titulo })
            r.copy(titulos = r.titulos.zip(conCartel) { e, t -> e.copy(titulo = t) }, deRespaldo = skip == 0)
        }
        // Las listas cerradas (Trakt, AniList) se quedan más cortas sin lo visto; las de TMDB ya vienen rellenas.
        val sinRepetir = p.titulos.filterNot { it.titulo.tmdbId in arriba || foto.visto(it.titulo) }
        val deTrakt = fila.origen == OrigenFila.MAS_VISTO || fila.origen == OrigenFila.MAS_VISTO_ANIME
        // Lo más visto se corta después de quitar los repetidos, para que no se quede corta.
        val titulos = if (deTrakt) sinRepetir.take(POR_PAGINA) else sinRepetir
        val incompleta = p.incompleta || deArriba.any { it.fallida || it.incompleta }
        // Con una plataforma elegida, lo más visto y las temáticas con cuatro títulos no hacen fila: no salen.
        val corta = elegida != null && skip == 0 && (fila.origen == OrigenFila.MAS_VISTO || fila.tematica) &&
            !p.fallida && titulos.size < MasVistoPlataformas.MINIMO
        return if (corta) p.copy(titulos = emptyList(), hayMas = false, incompleta = incompleta) else p.copy(titulos = titulos, incompleta = incompleta)
    }

    /**
     * Una fila de Anime desde AniList: una sola página, con todo lo que da (sin más páginas). Null si la fila no es de
     * AniList, si no hay fuente, si es una página siguiente (la primera vino del respaldo) o si AniList no llega hoy:
     * entonces sale su respaldo de TMDB y Trakt.
     */
    private suspend fun deAniList(fila: Fila, skip: Int): PaginaTitulos? {
        val lista = fila.aniList ?: return null
        if (skip > 0) return null
        val titulos = anime?.lista(lista)?.takeIf { it.isNotEmpty() } ?: return null
        return PaginaTitulos(fila.id, fila.titulo, fila.tipo == TipoFila.SERIE, titulos.map { TituloEnFila(it, null) }, false, 0)
    }

    /**
     * Las filas de TMDB de Películas y Series: [Fila.paginasTmdb] páginas de TMDB por página de la fila (dos, o tres en
     * Estrenos de series), sin plataforma o con la elegida.
     */
    private suspend fun descubrir(fila: Fila, skip: Int, elegida: Plataforma?, foto: Visto?): PaginaTitulos {
        val opciones = opciones()
        // El `skip` cuenta páginas de TMDB ya pedidas, de 20 en 20: al rellenar lo visto se avanza de una en una.
        val primera = skip / TMDB_POR_PAGINA + 1
        val paginasTmdb = primera until primera + fila.paginasTmdb
        val respuestas = coroutineScope {
            paginasTmdb.map { n -> async { tmdb.descubrir(fila.tipo, ConfigCatalogo.parametros(fila, elegida, n, hoy(), opciones, region)) } }.awaitAll()
        }
        val titulos = respuestas.flatMap { it.orEmpty() }.distinctBy { it.tmdbId }.filter { valeEn(fila, it) }
        val fallida = respuestas.all { it == null }
        // Si una de las páginas de TMDB falla, la fila no se acaba: la próxima vez se vuelve a pedir esta.
        val incompleta = !fallida && respuestas.any { it == null }
        val p = PaginaTitulos(
            id = fila.id,
            titulo = fila.titulo,
            serie = fila.tipo == TipoFila.SERIE,
            titulos = titulos.map { TituloEnFila(it, elegida) },
            hayMas = fallida || incompleta || (respuestas.last()?.size ?: 0) >= TMDB_POR_PAGINA,
            siguiente = if (fallida || incompleta) skip else paginasTmdb.last * TMDB_POR_PAGINA,
            fallida = fallida,
            incompleta = incompleta,
        )
        return sinVistos(p, foto, TMDB_POR_PAGINA, elegida) { n ->
            tmdb.descubrir(fila.tipo, ConfigCatalogo.parametros(fila, elegida, n, hoy(), opciones, region))?.let { r -> r.filter { valeEn(fila, it) } to (r.size >= TMDB_POR_PAGINA) }
        }
    }

    private fun Visto?.visto(t: Titulo): Boolean = this != null && this(t.tipo, t.tmdbId)

    /**
     * [p] sin lo visto según [foto]. Si la fila sigue en TMDB, se piden sus páginas siguientes, de una en una y como
     * mucho [PAGINAS_DE_MAS], hasta tener los títulos que había, y [PaginaTitulos.siguiente] avanza con ellas.
     * [unidad]: lo que vale una página de TMDB en el `skip` de la fila. [pagina]: los títulos que valen de una página
     * de TMDB y si detrás hay más; null si TMDB falla (la fila sale con lo que hay y se sigue por esa página).
     * Sin foto, o sin nada visto en la página, [p] tal cual y ninguna petición.
     */
    private suspend fun sinVistos(
        p: PaginaTitulos, foto: Visto?, unidad: Int, elegida: Plataforma?, pagina: suspend (Int) -> Pair<List<Titulo>, Boolean>?,
    ): PaginaTitulos {
        foto ?: return p
        val quedan = p.titulos.filterNot { foto.visto(it.titulo) }
        if (quedan.size == p.titulos.size) return p
        if (p.fallida || p.incompleta) return p.copy(titulos = quedan)
        val titulos = quedan.toMutableList()
        val ids = titulos.mapTo(HashSet()) { it.titulo.tmdbId }
        var siguiente = p.siguiente / unidad + 1
        var hayMas = p.hayMas
        var pedidas = 0
        while (hayMas && titulos.size < p.titulos.size && pedidas < PAGINAS_DE_MAS) {
            val (nuevos, mas) = pagina(siguiente) ?: break
            pedidas++
            nuevos.forEach { t -> if (!foto.visto(t) && ids.add(t.tmdbId)) titulos += TituloEnFila(t, elegida) }
            hayMas = mas
            siguiente++
        }
        return p.copy(titulos = titulos, hayMas = hayMas, siguiente = (siguiente - 1) * unidad)
    }

    /**
     * «Lo más visto del mes»: lo de Trakt con su ficha en castellano de TMDB, de una vez (sin más páginas). Con una
     * plataforma elegida, lo que está en ella de la lista larga de Trakt ([porPlataforma]); mientras esa lista se está
     * haciendo sale lo que haya y no se recuerda. Lo que ya está en una plataforma se puede ver en casa, así que ahí
     * «sin estreno digital» no quita nada. Si Trakt no da nada, o TMDB falla en más de la mitad de las fichas, cuenta
     * como fallida: no se recuerda y se vuelve a pedir.
     */
    private suspend fun masVisto(fila: Fila, skip: Int, elegida: Plataforma?): PaginaTitulos {
        val vacia = PaginaTitulos(fila.id, fila.titulo, fila.tipo == TipoFila.SERIE, emptyList(), false, skip)
        val fuente = masVisto ?: return vacia
        if (skip > 0) return vacia
        if (elegida != null) {
            val lista = porPlataforma ?: return vacia
            val titulos = lista.de(fila.tipo, elegida.id)
            return vacia.copy(titulos = titulos.map { TituloEnFila(it, elegida) }, incompleta = !lista.entera(fila.tipo))
        }
        val fallida = vacia.copy(hayMas = true, fallida = true)
        val ids = fuente.masVisto(fila.tipo)?.takeIf { it.isNotEmpty() } ?: return fallida
        val pedidas = coroutineScope { ids.map { id -> async { tmdb.ficha(fila.tipo, id) } }.awaitAll() }
        val fichas = pedidas.filterNotNull()
        if (fichas.size * 2 < ids.size) return fallida
        val opciones = opciones()
        val titulos = fichas.filter { t ->
            valeEn(fila, t) && (fila.tipo == TipoFila.SERIE || !opciones.soloEstrenoDigital || t.estrenoDigital == true)
        }
        return vacia.copy(titulos = titulos.map { TituloEnFila(it, null) })
    }

    /**
     * Si un título puede salir en una fila de Películas o Series: con cartel y ficha en castellano (sinopsis en
     * castellano), y en Series sin anime (va en su apartado) ni tertulias, noticias o realities.
     */
    private fun valeEn(fila: Fila, t: Titulo): Boolean {
        if (t.poster == null || t.sinopsis == null) return false
        if (fila.tipo == TipoFila.PELICULA) return true
        return !ConfigCatalogo.esAnime(t) && t.generos.none { it in ConfigCatalogo.PROGRAMAS }
    }

    /**
     * Las filas de Anime que son solo `discover` (Imprescindibles, Películas de anime): una página de TMDB por página
     * de la fila, sin plataformas y solo con cartel y sinopsis en castellano.
     */
    private suspend fun anime(fila: Fila, skip: Int, foto: Visto?): PaginaTitulos {
        val opciones = opciones()
        val pagina = skip / POR_PAGINA + 1
        val respuesta = tmdb.descubrir(fila.tipo, ConfigCatalogo.parametros(fila, null, pagina, hoy(), opciones, region))
        val titulos = conNombre(respuesta.orEmpty().filter(::valeAnime)).map { TituloEnFila(it, null) }
        val fallida = respuesta == null
        val p = PaginaTitulos(
            id = fila.id,
            titulo = fila.titulo,
            serie = fila.tipo == TipoFila.SERIE,
            titulos = titulos,
            hayMas = fallida || respuesta!!.size >= TMDB_POR_PAGINA,
            siguiente = if (fallida) skip else pagina * POR_PAGINA,
            fallida = fallida,
        )
        return sinVistos(p, foto, POR_PAGINA, null) { n -> paginaAnime(fila, n, hoy(), opciones) }
    }

    /** Una página de `discover` de anime para rellenar lo visto: lo que vale, con su nombre, y si detrás hay más. */
    private suspend fun paginaAnime(fila: Fila, n: Int, dia: LocalDate, opciones: OpcionesCatalogo): Pair<List<Titulo>, Boolean>? =
        tmdb.descubrir(fila.tipo, ConfigCatalogo.parametros(fila, null, n, dia, opciones, region))?.let { r -> conNombre(r.filter(::valeAnime)) to (r.size >= TMDB_POR_PAGINA) }

    /**
     * «De esta temporada»: primero, en el orden de Trakt, lo más visto del mes de anime que se emite este trimestre
     * (y no lleva más de [Temporada.ANIOS_MAXIMO] años); detrás, sin repetir, `discover` de la temporada por
     * popularidad, de [TMDB_TEMPORADA] páginas en [TMDB_TEMPORADA] páginas. Si Trakt falla o tarda, solo lo segundo.
     */
    private suspend fun temporada(fila: Fila, skip: Int, foto: Visto?): PaginaTitulos {
        val opciones = opciones()
        val dia = hoy()
        // El `skip` cuenta páginas de TMDB, como en las demás filas: tras rellenar lo visto se sigue por la que toca.
        val primera = skip / TMDB_POR_PAGINA + 1
        val paginasTmdb = primera until primera + TMDB_TEMPORADA
        val (respuestas, deTrakt) = coroutineScope {
            val trakt = async { if (skip == 0) animeDeTrakt().orEmpty().filter { enTemporada(it, dia) } else emptyList() }
            val tmdbPaginas = paginasTmdb.map { n -> async { tmdb.descubrir(fila.tipo, ConfigCatalogo.parametros(fila, null, n, dia, opciones, region)) } }
            tmdbPaginas.awaitAll() to trakt.await()
        }
        val descubiertos = conNombre(respuestas.flatMap { it.orEmpty() }.filter(::valeAnime))
        val titulos = (deTrakt + descubiertos).distinctBy { it.tmdbId }
        val fallida = respuestas.all { it == null } && deTrakt.isEmpty()
        val incompleta = !fallida && respuestas.any { it == null }
        val p = PaginaTitulos(
            id = fila.id,
            titulo = fila.titulo,
            serie = true,
            titulos = titulos.map { TituloEnFila(it, null) },
            hayMas = respuestas.all { it == null } || incompleta || (respuestas.last()?.size ?: 0) >= TMDB_POR_PAGINA,
            siguiente = if (respuestas.all { it == null } || incompleta) skip else paginasTmdb.last * TMDB_POR_PAGINA,
            fallida = fallida,
            incompleta = incompleta,
        )
        // Si TMDB no dio nada no hay por dónde seguir: sale lo de Trakt sin lo visto, que quita quien la pide.
        if (respuestas.any { it == null }) return p
        return sinVistos(p, foto, TMDB_POR_PAGINA, null) { n -> paginaAnime(fila, n, dia, opciones) }
    }

    /**
     * «Lo más visto ahora» de Anime sin AniList: lo más visto del mes de Trakt solo de anime, en su orden, de una vez (sin más páginas). Si
     * Trakt no da nada, fallida (no se recuerda); lo que ya sale en «De esta temporada» lo quita [pedir].
     */
    private suspend fun masVistoAnime(fila: Fila, skip: Int): PaginaTitulos {
        val vacia = PaginaTitulos(fila.id, fila.titulo, true, emptyList(), false, skip)
        if (skip > 0 || masVisto == null) return vacia
        val titulos = animeDeTrakt() ?: return vacia.copy(hayMas = true, fallida = true)
        return vacia.copy(titulos = titulos.map { TituloEnFila(it, null) })
    }

    private class AnimeRecordado(val desde: Long, val dia: LocalDate, val lista: Deferred<List<Titulo>?>)

    private var animeRecordado: AnimeRecordado? = null

    /**
     * Lo más visto del mes de anime de Trakt con su ficha en castellano de TMDB, en el orden de Trakt y solo lo que
     * vale ([valeAnime]); null si Trakt no da nada o TMDB falla en más de la mitad de las fichas. Una sola vez para las
     * dos filas que lo usan.
     */
    private suspend fun animeDeTrakt(): List<Titulo>? {
        val fuente = masVisto ?: return null
        val ahora = System.currentTimeMillis()
        val dia = hoy()
        val r = synchronized(this) {
            animeRecordado?.takeIf { ahora - it.desde < RECORDAR_MS && it.dia == dia }
                ?: AnimeRecordado(ahora, dia, ambito.async { fichasAnime(fuente) }).also { animeRecordado = it }
        }
        val lista = runCatching { r.lista.await() }.getOrNull()
        if (lista == null) synchronized(this) { if (animeRecordado === r) animeRecordado = null }
        return lista
    }

    private suspend fun fichasAnime(fuente: FuenteMasVisto): List<Titulo>? {
        val ids = fuente.masVistoAnime()?.takeIf { it.isNotEmpty() } ?: return null
        val pedidas = coroutineScope { ids.map { id -> async { tmdb.ficha(TipoFila.SERIE, id) } }.awaitAll() }
        val fichas = pedidas.filterNotNull()
        if (fichas.size * 2 < ids.size) return null
        return conNombre(fichas.filter(::valeAnime))
    }

    /**
     * Si un título puede salir en Anime: animación japonesa, sin lo infantil, con cartel y con ficha en castellano
     * (sinopsis en castellano).
     */
    private fun valeAnime(t: Titulo): Boolean =
        t.poster != null && t.sinopsis != null && ConfigCatalogo.esAnime(t) && ConfigCatalogo.INFANTIL !in t.generos

    /** Si una serie de lo más visto se emite esta temporada: algo emitido o por emitir en el trimestre, y no muy vieja. */
    private fun enTemporada(t: Titulo, hoy: LocalDate): Boolean {
        val temporada = Temporada.de(hoy)
        val dias = listOfNotNull(t.ultimaEmision, t.proximaEmision).mapNotNull(::fecha)
        val desde = fecha(t.fecha) ?: return false
        return dias.any { it in temporada } && !desde.isBefore(hoy.minusYears(Temporada.ANIOS_MAXIMO))
    }

    private fun fecha(texto: String?): LocalDate? = texto?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    /**
     * Anime sin traducción española: TMDB devuelve el título japonés. Para esos (pocos, que casi todos sin traducción
     * tampoco tienen sinopsis y no salen) se pide el nombre en inglés.
     */
    private suspend fun conNombre(titulos: List<Titulo>): List<Titulo> {
        if (titulos.none { TituloEspanol.esJapones(it.nombre) }) return titulos
        return coroutineScope {
            titulos.map { t ->
                async {
                    if (!TituloEspanol.esJapones(t.nombre)) t
                    else t.copy(nombre = TituloEspanol.elegir(t.nombre, tmdb.nombreEnIngles(t.tipo, t.tmdbId)))
                }
            }.awaitAll()
        }
    }

    /** Una página de búsqueda de [tipo]: lo conocido primero y solo con cartel. */
    suspend fun buscar(tipo: TipoFila, texto: String, skip: Int): PaginaTitulos {
        val pagina = skip / TMDB_POR_PAGINA + 1
        val encontrados = tmdb.buscar(tipo, texto, pagina).orEmpty()
        // TMDB ordena por parecido del título; lo útil es lo conocido primero, y sin cartel no sirve.
        val titulos = encontrados.filter { it.poster != null }.sortedByDescending { it.popularidad ?: 0.0 }
        return PaginaTitulos(
            id = if (tipo == TipoFila.SERIE) BUSCAR_SERIES else BUSCAR_PELICULAS,
            titulo = if (tipo == TipoFila.SERIE) Frases.catalogo.series else Frases.catalogo.peliculas,
            serie = tipo == TipoFila.SERIE,
            titulos = titulos.map { TituloEnFila(it, null) },
            hayMas = encontrados.size >= TMDB_POR_PAGINA,
            siguiente = pagina * TMDB_POR_PAGINA,
        )
    }

    private companion object {
        const val BUSCAR_PELICULAS = Catalogo.BUSCAR_PELICULAS
        const val BUSCAR_SERIES = Catalogo.BUSCAR_SERIES
        const val POR_PAGINA = Catalogo.POR_PAGINA
        private const val TMDB_POR_PAGINA = 20

        /** Con «Ocultar lo ya visto», las páginas de TMDB que se piden de más, como mucho, para rellenar una fila. */
        private const val PAGINAS_DE_MAS = 5

        /** «De esta temporada» pide tres páginas de TMDB de una vez: lo de Trakt va delante y no debe quedarse corta. */
        private const val TMDB_TEMPORADA = 3

        /** Lo que se recuerda una primera página (para no repetir de arriba abajo sin pedirla otra vez). */
        private const val RECORDAR_MS = 10 * 60 * 1000L

        /** El respaldo de una fila de AniList se recuerda solo esto: luego se vuelve a mirar si AniList ya está. */
        private const val RECORDAR_RESPALDO_MS = 60 * 1000L
    }
}
