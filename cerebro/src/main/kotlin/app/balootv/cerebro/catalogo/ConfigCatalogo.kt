package app.balootv.cerebro.catalogo

import app.balootv.cerebro.idioma.RegionContenido
import app.balootv.cerebro.textos.Frases
import java.time.LocalDate

/** Plataforma de streaming del país de la región, con su id y la ruta de su logo en TMDB. */
data class Plataforma(val id: Int, val nombre: String, val logo: String)

enum class TipoFila { PELICULA, SERIE }

enum class Orden { POPULARIDAD, FECHA, VALORACION }

/** Un género de TMDB: su id en películas y en series (null si no existe ahí) y el nombre de su fila. */
data class Genero(val clave: String, val pelicula: Int?, val serie: Int?) {
    val nombre: String get() = Frases.generos.fila(clave, serie = false)
    val nombreSerie: String get() = Frases.generos.fila(clave, serie = true)

    fun id(tipo: TipoFila): Int? = if (tipo == TipoFila.PELICULA) pelicula else serie
}

/**
 * Lo que cambian las opciones del catálogo de Ajustes; por defecto, la app de siempre. [filas]: qué filas salen y en
 * qué orden en Películas y en Series, solo las pestañas que se han tocado. [ocultarVistos]: «Ocultar lo ya visto»,
 * que quita de las filas las películas vistas y las series terminadas (lo que diga el [Visto] del catálogo).
 */
data class OpcionesCatalogo(
    val soloEstrenoDigital: Boolean = false,
    val filas: Map<Portada, FilasElegidas> = emptyMap(),
    val ocultarVistos: Boolean = false,
) {
    fun de(portada: Portada): FilasElegidas = filas[portada] ?: FilasElegidas()

    fun con(portada: Portada, elegidas: FilasElegidas): OpcionesCatalogo =
        copy(filas = if (elegidas.deFabrica) filas - portada else filas + (portada to elegidas))
}

/**
 * Una foto de lo visto: si la película o la serie con ese id de TMDB está vista (la serie, terminada). Cada app la
 * hace con sus claves. Mientras lo visto no cambie tiene que ser el mismo objeto, porque el catálogo las distingue
 * por identidad para saber si lo que recuerda sigue valiendo.
 */
typealias Visto = (TipoFila, Int) -> Boolean

/** Pantallas que muestran filas del catálogo. */
enum class Portada { PELICULAS, SERIES, ANIME }

/**
 * De dónde sale una fila: `discover` de TMDB; lo más visto del mes de Trakt (con su ficha de TMDB); en Anime, lo más
 * visto del mes de Trakt solo de anime ([MAS_VISTO_ANIME]) o lo que se emite esta temporada ([ANIME_TEMPORADA]: lo
 * más visto de Trakt que está en emisión y, detrás, `discover`).
 */
enum class OrigenFila { TMDB, MAS_VISTO, MAS_VISTO_ANIME, ANIME_TEMPORADA }

/**
 * Una fila de catálogo. `estrenoDias`: solo lo estrenado por primera vez en esos últimos días (la película o el primer
 * episodio). `enTemporada`: solo series con algo emitido en la temporada de anime en curso ([Temporada]).
 * `extra`: parámetros de `discover` propios de la fila (género, país, votos mínimos…).
 * `votosConPlataforma`: el mínimo de votos cuando hay una plataforma elegida, si es otro que el de `extra`.
 * `portadas`: en qué pantallas sale, en el orden de [ConfigCatalogo.filas].
 * `sinPlataformas`: el anime, que nunca se filtra por plataforma.
 * `aniList`: en Anime, la lista de AniList de la que sale la fila ([FuenteAnime]); su `origen` es el respaldo.
 * `paginasTmdb`: páginas de `discover` (de 20) por página de la fila en Películas y Series.
 * `sinRepetir`: fila de arriba de su pestaña; no enseña lo que ya sale en las de arriba con esta marca.
 * `genero`: la fila es la de ese género ([Genero.clave]).
 * `encendida`: false en una fila que de fábrica no sale y se enciende en Ajustes › Catálogo › Filas.
 * `tematica`: es un tema ([Temas]); en Ajustes va en su propio grupo.
 * `temporada`: solo sale esos días del año, si está encendida.
 */
data class Fila(
    val id: String,
    val tipo: TipoFila,
    val orden: Orden,
    val extra: Map<String, String> = emptyMap(),
    val portadas: Set<Portada> = emptySet(),
    val sinPlataformas: Boolean = false,
    val estrenoDias: Int? = null,
    val origen: OrigenFila = OrigenFila.TMDB,
    val votosConPlataforma: Int? = null,
    val enTemporada: Boolean = false,
    val aniList: ListaAniList? = null,
    val paginasTmdb: Int = 2,
    val sinRepetir: Boolean = false,
    val genero: String? = null,
    val encendida: Boolean = true,
    val tematica: Boolean = false,
    val temporada: DiasDelAno? = null,
) {
    /** Lo que se lee encima. Las de género se llaman como su género. */
    val titulo: String get() = Frases.catalogo.tituloDeFila(id) ?: Frases.generos.fila(genero ?: id, tipo == TipoFila.SERIE)

    /** Si sale mientras no se toque ([FilasElegidas]). */
    val deFabrica: Boolean get() = encendida

    /** Si [dia] es de los suyos: siempre, menos en las de temporada. */
    fun toca(dia: LocalDate): Boolean = temporada?.contains(dia) != false
}

/**
 * La temporada de anime en curso: el trimestre natural (invierno enero–marzo, primavera abril–junio, verano
 * julio–septiembre, otoño octubre–diciembre), con sus días primero y último.
 */
data class Temporada(val inicio: LocalDate, val fin: LocalDate) {
    operator fun contains(dia: LocalDate): Boolean = !dia.isBefore(inicio) && !dia.isAfter(fin)

    companion object {
        fun de(hoy: LocalDate): Temporada {
            val inicio = LocalDate.of(hoy.year, (hoy.monthValue - 1) / 3 * 3 + 1, 1)
            return Temporada(inicio, inicio.plusMonths(3).minusDays(1))
        }

        /** Las series que nunca paran (más de estos años en emisión) hundían la fila: fuera. */
        const val ANIOS_MAXIMO = 15L
    }
}

/**
 * Catálogo de BalooTV como código (ARQUITECTURA §4): plataformas en orden de preferencia para el logo y
 * filas por intención, todas mezclando plataformas.
 *
 * Las filas y las plataformas dependen de la región del contenido. Sin decir cuál, las del castellano. En latino las plataformas son las
 * de México, en el sitio de lo español va lo latinoamericano, y las telenovelas tienen su fila y no salen en las demás. En inglés, las
 * plataformas son las de Estados Unidos y no hay filas de lo español. Las listas y sus logos son los de Android TV.
 */
object ConfigCatalogo {

    val plataformas = listOf(
        Plataforma(8, "Netflix", "/rK1KljqmbvO9HQa1PBFLILWah72.png"),
        Plataforma(119, "Prime Video", "/gMZdpavHmxFNnLpMHwVxfqeux2g.png"),
        Plataforma(337, "Disney+", "/5eZ872CghnHFLB1j8grszbrx0dx.png"),
        Plataforma(1899, "HBO Max", "/skypuy7SXuugIQeYg0IglmzoKaS.png"),
        Plataforma(350, "Apple TV+", "/9icYBfYFcwgCbky5VdGUIKJ4C5i.png"),
        Plataforma(2241, "Movistar Plus+", "/53JKjrhdG4z8DQ4pfdbHoAgPWeO.png"),
        Plataforma(1773, "SkyShowtime", "/ube1pVpP3FklRkeyQjlDkkC3tL2.png"),
        Plataforma(63, "Filmin", "/pQ3G3Ts5SWjy3Ds4Y6QZWoZFAKJ.png"),
    )

    /** Las de suscripción de México con más catálogo. */
    private val plataformasDeMexico = listOf(
        Plataforma(8, "Netflix", "/rK1KljqmbvO9HQa1PBFLILWah72.png"),
        Plataforma(119, "Prime Video", "/gMZdpavHmxFNnLpMHwVxfqeux2g.png"),
        Plataforma(337, "Disney+", "/5eZ872CghnHFLB1j8grszbrx0dx.png"),
        Plataforma(1899, "HBO Max", "/skypuy7SXuugIQeYg0IglmzoKaS.png"),
        Plataforma(531, "Paramount+", "/pkx3klJlwW5JdtaulvDx6hDNtch.png"),
        Plataforma(350, "Apple TV+", "/9icYBfYFcwgCbky5VdGUIKJ4C5i.png"),
        Plataforma(457, "ViX", "/ieJ55scAVrvboTpeJcZa3JlLIrS.png"),
        Plataforma(167, "Claro video", "/zTJg0WVErBkcJv4S9FkQRUyXjnq.png"),
    )

    /** Las de suscripción de Estados Unidos con más catálogo en TMDB. */
    private val plataformasDeEstadosUnidos = listOf(
        Plataforma(8, "Netflix", "/gkBLKY6aHLKHmlyUlZW21l6hW4X.png"),
        Plataforma(9, "Prime Video", "/hZcSuXWwGHuXFqlxbDa4Vg4ry3S.png"),
        Plataforma(337, "Disney+", "/iLCmLLMD70OxdD9URgc9pHUpwV.png"),
        Plataforma(1899, "HBO Max", "/726xnvmkuvv7jkz1byAdffROEX4.png"),
        Plataforma(15, "Hulu", "/liS0wrb71JJQaA3aAx1CqdXl04v.png"),
        Plataforma(350, "Apple TV+", "/aeDW7YrusPzEnc2KJIptzfdxR4F.png"),
        Plataforma(2303, "Paramount+", "/g4Y6n2mUMQbkhEVvZwMKBLLRRTU.png"),
        Plataforma(386, "Peacock", "/2ugN55zrPQldjWB3nATmI0Gq0Gx.png"),
    )

    /** Las que se ofrecen en esa [region], en su orden. */
    fun plataformas(region: RegionContenido): List<Plataforma> = when (region) {
        RegionContenido.LATINO -> plataformasDeMexico
        RegionContenido.INGLES -> plataformasDeEstadosUnidos
        else -> plataformas
    }

    private val conVotos = mapOf("vote_count.gte" to "200")
    private fun votos(n: Int) = mapOf("vote_count.gte" to n.toString())
    private val anime = mapOf("with_genres" to "16", "with_original_language" to "ja")
    private val P = Portada.PELICULAS
    private val S = Portada.SERIES
    private val A = Portada.ANIME

    /**
     * Los géneros que se pueden elegir en Ajustes, con su id de TMDB en películas y en series (null: no
     * existe ahí). El orden es el de las filas: alfabético, como en la tele.
     */
    val generos = listOf(
        Genero("accion", 28, 10759),
        Genero("animacion", 16, 16),
        Genero("aventura", 12, null),
        Genero("belica", 10752, 10768),
        Genero("ciencia-ficcion", 878, 10765),
        Genero("comedia", 35, 35),
        Genero("crimen", 80, 80),
        Genero("documental", 99, 99),
        Genero("drama", 18, 18),
        Genero("familia", 10751, 10751),
        Genero("fantasia", 14, null),
        Genero("historia", 36, null),
        Genero("infantil", null, 10762),
        Genero("misterio", 9648, 9648),
        Genero("musica", 10402, null),
        Genero("romance", 10749, null),
        Genero("terror", 27, null),
        Genero("thriller", 53, null),
        Genero("western", 37, 37),
    )

    /** Los géneros con fila sin elegir otros (la app de siempre). */
    val GENEROS_PELICULAS = listOf("thriller", "comedia", "animacion", "ciencia-ficcion")
    val GENEROS_SERIES = listOf("comedia", "crimen")

    /** Los géneros que se pueden elegir para [tipo]. */
    fun generos(tipo: TipoFila): List<Genero> = generos.filter { it.id(tipo) != null }

    /** Los que tienen fila para [tipo] con [elegidos] (null: los de siempre). */
    fun generosElegidos(tipo: TipoFila, elegidos: Set<String>?): Set<String> =
        elegidos ?: (if (tipo == TipoFila.PELICULA) GENEROS_PELICULAS else GENEROS_SERIES).toSet()

    /** El id de la fila del género [clave] en [tipo]. */
    fun idGenero(tipo: TipoFila, clave: String): String = if (tipo == TipoFila.PELICULA) clave else "series-$clave"

    private fun filaGenero(g: Genero, tipo: TipoFila): Fila = if (tipo == TipoFila.PELICULA)
        Fila(g.clave, tipo, Orden.POPULARIDAD, conVotos + ("with_genres" to g.pelicula.toString()), portadas = setOf(P),
            genero = g.clave, encendida = g.clave in GENEROS_PELICULAS)
    else
        Fila("series-${g.clave}", tipo, Orden.POPULARIDAD, conVotos + ("with_genres" to g.serie.toString()), portadas = setOf(S),
            genero = g.clave, encendida = g.clave in GENEROS_SERIES)

    /** Todos los géneros de [tipo], cada uno con su fila; de fábrica salen los de siempre. */
    private fun filasGenero(tipo: TipoFila): List<Fila> = generos(tipo).map { filaGenero(it, tipo) }

    private fun temas(lista: List<Fila>, portada: Portada) = lista.filter { portada in it.portadas }

    // Películas y Series: las mismas ideas en las dos pestañas, a todo el catálogo
    // (no solo a las ocho plataformas) y con los géneros al final. Los mínimos de votos, iguales que en la tele.
    private val estrenosPeliculas = Fila("estrenos-peliculas", TipoFila.PELICULA, Orden.POPULARIDAD, votos(20), estrenoDias = 90, portadas = setOf(P), sinRepetir = true)
    private val masVistoPeliculas = Fila("mas-visto-peliculas", TipoFila.PELICULA, Orden.POPULARIDAD, origen = OrigenFila.MAS_VISTO, portadas = setOf(P), sinRepetir = true)
    private val cineEspanol = Fila("cine-espanol", TipoFila.PELICULA, Orden.POPULARIDAD, mapOf("with_origin_country" to "ES") + votos(50), portadas = setOf(P))
    /** Lo latinoamericano, sin Estados Unidos y solo en español. Si no, una de cada cuatro era una producción en inglés rodada allí. */
    private val latinoamericano = mapOf(
        "with_origin_country" to "MX|AR|CO|CL|PE|VE|EC|UY|BO|PY|DO|GT|CR|PA|HN|SV|NI|PR|CU",
        "with_original_language" to "es",
    ) + votos(50)
    private val cineLatino = Fila("cine-latino", TipoFila.PELICULA, Orden.POPULARIDAD, latinoamericano, portadas = setOf(P))
    private val seriesLatinas = Fila("series-latinas", TipoFila.SERIE, Orden.POPULARIDAD, latinoamericano, portadas = setOf(S))
    private val telenovelas = Fila("telenovelas", TipoFila.SERIE, Orden.POPULARIDAD, latinoamericano + ("with_genres" to TELENOVELA), portadas = setOf(S))
    private val imprescindiblesPeliculas = Fila("imprescindibles-peliculas", TipoFila.PELICULA, Orden.VALORACION, votos(VOTOS_IMPRESCINDIBLES_PELICULAS), portadas = setOf(P))
    // Estrenos de series: los últimos 120 días con 50 votos y sin telenovelas, que con 20 votos y 90 días la fila se
    // llenaba de relleno a partir del puesto 15. Con una plataforma elegida, 20: la plataforma ya filtra y con 50
    // algunas se quedaban sin fila.
    private val estrenosSeries = Fila(
        "estrenos-series", TipoFila.SERIE, Orden.POPULARIDAD,
        votos(50) + ("without_genres" to SIN_PROGRAMAS_NI_TELENOVELAS), estrenoDias = 120, portadas = setOf(S), votosConPlataforma = 20,
        // Tres páginas de TMDB, como la tele: es la fila de arriba y lo que enseña no se repite en «Lo más visto».
        paginasTmdb = 3, sinRepetir = true,
    )
    private val masVistoSeries = Fila("mas-visto-series", TipoFila.SERIE, Orden.POPULARIDAD, origen = OrigenFila.MAS_VISTO, portadas = setOf(S), sinRepetir = true)
    private val seriesEspanolas = Fila("series-espanolas", TipoFila.SERIE, Orden.POPULARIDAD, mapOf("with_origin_country" to "ES") + votos(50), portadas = setOf(S))
    private val imprescindiblesSeries = Fila("imprescindibles-series", TipoFila.SERIE, Orden.VALORACION, votos(VOTOS_IMPRESCINDIBLES_SERIES), portadas = setOf(S))
    // Anime, en la línea de Películas y Series: lo de esta temporada, lo más visto ahora, los grandes de siempre y las
    // películas aparte. Sale de AniList; lo de TMDB y Trakt de cada fila es su respaldo si AniList no llega. Solo anime
    // japonés, sin lo infantil en las series y sin cortos ni especiales en las películas.
    private val animeSeries = anime + ("without_genres" to SIN_INFANTIL)
    private val filasAnime = listOf(
        Fila(
            "anime-temporada", TipoFila.SERIE, Orden.POPULARIDAD, animeSeries,
            portadas = setOf(A), sinPlataformas = true, origen = OrigenFila.ANIME_TEMPORADA, enTemporada = true,
            aniList = ListaAniList.TEMPORADA, sinRepetir = true,
        ),
        Fila(
            "anime-mas-visto", TipoFila.SERIE, Orden.POPULARIDAD, portadas = setOf(A), sinPlataformas = true,
            origen = OrigenFila.MAS_VISTO_ANIME, aniList = ListaAniList.TENDENCIAS, sinRepetir = true,
        ),
        Fila(
            "anime-imprescindibles", TipoFila.SERIE, Orden.VALORACION, animeSeries + votos(1000), portadas = setOf(A),
            sinPlataformas = true, aniList = ListaAniList.IMPRESCINDIBLES,
        ),
        Fila(
            "anime-peliculas", TipoFila.PELICULA, Orden.VALORACION, anime + votos(500) + ("with_runtime.gte" to "40"),
            portadas = setOf(A), sinPlataformas = true, aniList = ListaAniList.PELICULAS,
        ),
    )

    /** El listón de «Imprescindibles», el mismo en el Inicio y en las pestañas. */
    const val VOTOS_IMPRESCINDIBLES_PELICULAS = 5000
    const val VOTOS_IMPRESCINDIBLES_SERIES = 2000

    /**
     * Todas las filas de cada pestaña en el orden de fábrica, también las que de fábrica no salen: lo más visto, la de
     * temporada, Estrenos, lo español, Imprescindibles, los géneros y, al final, las temáticas.
     */
    private val porPortada: Map<Portada, List<Fila>> by lazy {
        mapOf(
            P to listOf(masVistoPeliculas) + temas(Temas.deTemporada, P) + listOf(estrenosPeliculas, cineEspanol, imprescindiblesPeliculas) +
                filasGenero(TipoFila.PELICULA) + temas(Temas.fijas, P),
            S to listOf(masVistoSeries) + temas(Temas.deTemporada, S) + listOf(estrenosSeries, seriesEspanolas, imprescindiblesSeries) +
                filasGenero(TipoFila.SERIE) + temas(Temas.fijas, S),
            A to filasAnime,
        )
    }

    /** Las de siempre, con lo latinoamericano en el sitio de lo español y las telenovelas detrás de sus series. */
    private val latinas: Map<Portada, List<Fila>> by lazy {
        porPortada.mapValues { (_, l) ->
            l.flatMap { if (it === cineEspanol) listOf(cineLatino) else if (it === seriesEspanolas) listOf(seriesLatinas, telenovelas) else listOf(it) }
        }
    }

    /** Las de siempre, sin las de lo español. */
    private val enIngles: Map<Portada, List<Fila>> by lazy {
        porPortada.mapValues { (_, l) -> l.filterNot { it === cineEspanol || it === seriesEspanolas } }
    }

    /** Todas las filas de [portada] en esa [region], en el orden de fábrica, también las que de fábrica no salen. */
    fun todas(portada: Portada, region: RegionContenido = RegionContenido.CASTELLANO): List<Fila> = when (region) {
        RegionContenido.LATINO -> latinas
        RegionContenido.INGLES -> enIngles
        else -> porPortada
    }.getValue(portada)

    /** Las filas de [portada] que salen el día [hoy], en el orden elegido en Ajustes › Catálogo ([opciones]). */
    fun filas(
        portada: Portada, hoy: LocalDate, opciones: OpcionesCatalogo = OpcionesCatalogo(), region: RegionContenido = RegionContenido.CASTELLANO,
    ): List<Fila> {
        val elegidas = opciones.de(portada)
        return elegidas.ordenadas(todas(portada, region)).filter { elegidas.visible(it) && it.toca(hoy) }
    }

    /**
     * Sin repetidos hacia abajo en las filas de arriba ([Fila.sinRepetir]): lo que enseñan las que van antes que la fila
     * [id] con esa marca, en el orden de ese día, no vuelve a salir en ella. Las demás no lo necesitan.
     */
    fun sinRepetirDe(
        id: String, hoy: LocalDate, opciones: OpcionesCatalogo = OpcionesCatalogo(), region: RegionContenido = RegionContenido.CASTELLANO,
    ): List<String> {
        val fila = fila(id)?.takeIf { it.sinRepetir } ?: return emptyList()
        val portada = fila.portadas.firstOrNull() ?: return emptyList()
        return filas(portada, hoy, opciones, region).takeWhile { it.id != id }.filter { it.sinRepetir }.map { it.id }
    }

    /** Todas las filas del castellano, de todas las portadas, también las que de fábrica no salen. */
    val filas: List<Fila> get() = Portada.entries.flatMap { todas(it) }

    private val porId: Map<String, Fila> by lazy { (filas + latinas.values.flatten()).associateBy { it.id } }

    /** La fila con [id], sea de la región que sea, también la de cualquier género o tema aunque no esté encendida; null si no existe. */
    fun fila(id: String): Fila? = porId[id]

    /** Animación japonesa: la que va en Anime y no en Series (el criterio de `fuentes/Anime.kt`). */
    fun esAnime(t: Titulo): Boolean = 16 in t.generos && t.idiomaOriginal == "ja"

    // Tertulias, noticias y realities: llenan las series populares de España y no son lo que se busca aquí.
    const val SIN_PROGRAMAS = "10763,10764,10767"

    /** Lo mismo y además las telenovelas (género 10766 de TMDB): para Estrenos de series. */
    private const val SIN_PROGRAMAS_NI_TELENOVELAS = "10763,10764,10766,10767"

    /** El género de las telenovelas, que en latino tienen su fila. */
    private const val TELENOVELA = "10766"

    /** Lo infantil (género Kids de TMDB): fuera de las filas de series de Anime. */
    const val INFANTIL = 10762
    private const val SIN_INFANTIL = "$INFANTIL"

    /** Los géneros de [SIN_PROGRAMAS], para quitarlos de lo que no llega por `discover` (lo más visto de Trakt). */
    val PROGRAMAS: Set<Int> = SIN_PROGRAMAS.split(',').map { it.toInt() }.toSet()

    /** Parámetros de `discover/<movie|tv>` para una fila, una plataforma (null = sin filtrar) y una página, en el idioma y el país de [region]. */
    fun parametros(
        fila: Fila, plataforma: Plataforma?, pagina: Int, hoy: LocalDate, opciones: OpcionesCatalogo = OpcionesCatalogo(),
        region: RegionContenido = RegionContenido.CASTELLANO,
    ): Map<String, String> {
        val pelicula = fila.tipo == TipoFila.PELICULA
        val p = linkedMapOf("language" to region.idiomaTmdb, "page" to pagina.toString())
        if (plataforma != null) {
            p["watch_region"] = region.pais
            p["with_watch_monetization_types"] = "flatrate"
            p["with_watch_providers"] = plataforma.id.toString()
        }
        p["sort_by"] = when (fila.orden) {
            Orden.POPULARIDAD -> "popularity.desc"
            Orden.VALORACION -> "vote_average.desc"
            Orden.FECHA -> if (pelicula) "primary_release_date.desc" else "first_air_date.desc"
        }
        if (fila.orden == Orden.FECHA) p[if (pelicula) "primary_release_date.lte" else "first_air_date.lte"] = hoy.toString()
        fila.estrenoDias?.let { dias ->
            p[if (pelicula) "primary_release_date.gte" else "first_air_date.gte"] = hoy.minusDays(dias.toLong()).toString()
            p[if (pelicula) "primary_release_date.lte" else "first_air_date.lte"] = hoy.toString()
        }
        if (fila.enTemporada && !pelicula) {
            val temporada = Temporada.de(hoy)
            p["air_date.gte"] = temporada.inicio.toString()
            p["air_date.lte"] = temporada.fin.toString()
            p["first_air_date.gte"] = hoy.minusYears(Temporada.ANIOS_MAXIMO).toString()
        }
        if (!pelicula && !fila.sinPlataformas) p["without_genres"] = SIN_PROGRAMAS
        // Estreno digital, físico o en tele (tipos 4, 5 y 6 de TMDB) en algún país, ya pasado.
        if (pelicula && opciones.soloEstrenoDigital) {
            p["with_release_type"] = "4|5|6"
            p["release_date.lte"] = hoy.toString()
        }
        p.putAll(fila.extra)
        // Las telenovelas, solo en su fila: fuera de las demás de Series, lleven o no sus propios géneros quitados.
        if (region == RegionContenido.LATINO && !pelicula && !fila.sinPlataformas && fila !== telenovelas) {
            p["without_genres"] = (p["without_genres"].orEmpty().split(',').filter { it.isNotEmpty() } + TELENOVELA).distinct().joinToString(",")
        }
        if (plataforma != null) fila.votosConPlataforma?.let { p["vote_count.gte"] = it.toString() }
        return p
    }
}
