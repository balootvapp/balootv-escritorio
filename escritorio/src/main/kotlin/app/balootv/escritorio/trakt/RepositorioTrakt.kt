package app.balootv.escritorio.trakt

import app.balootv.cerebro.inicio.PaginasOcultas
import app.balootv.cerebro.inicio.RespuestaApartar
import app.balootv.escritorio.trakt.ClienteTrakt.Companion.q
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Una escritura en Trakt: hecha, sin red, rechazada por el límite de la cuenta (420) o por otro error. */
enum class Escritura { HECHA, SIN_RED, LIMITE, ERROR }

/** Una página de `sync/history`. [veces] null si no ha llegado; [codigo], con el que ha contestado Trakt, null si no ha contestado. */
class PaginaHistorial(val veces: List<TraktVez>?, val paginas: Int, val codigo: Int?)

/** Lo que contesta Trakt del progreso de una serie ([RepositorioTrakt.preguntarProgreso]). */
class ProgresoDicho(val progreso: TraktProgreso? = null, val fallo: Escritura? = null)

/**
 * Las llamadas a Trakt que usa el programa, ya leídas. Las lecturas devuelven null si no hay red o Trakt falla: quien
 * llama decide (el Inicio, por ejemplo, se queda con lo que tenía).
 */
class RepositorioTrakt(val cliente: ClienteTrakt) {
    private val json = Json { ignoreUnknownKeys = true }

    val conCuenta: Boolean get() = cliente.conCuenta

    /** El usuario de la cuenta vinculada; null sin cuenta. */
    val usuario: String? get() = cliente.sesion.sesion.value?.usuario

    /** Todas las páginas de `sync/watched/{movies|shows}`; null si alguna falla (sin lo visto, las filas no valen). */
    suspend fun vistos(series: Boolean): List<TraktVisto>? {
        val todo = mutableListOf<TraktVisto>()
        for (pagina in 1..MAXIMO_PAGINAS) {
            val r = cliente.get(
                "sync/watched/${if (series) "shows" else "movies"}",
                buildMap {
                    put("page", "$pagina"); put("limit", "$POR_PAGINA")
                    if (series) put("extended", "full,noseasons")
                },
            )?.takeIf { it.bien } ?: return null
            val items = leer(r.cuerpo, ListSerializer(TraktVisto.serializer())) ?: return null
            todo += items
            val total = r.paginas
            if (items.isEmpty() || total == null || pagina >= total) return todo
        }
        return todo
    }

    /**
     * Las series vistas con lo emitido de cada una y lo visto por temporadas (`extended=full,progress`, de 100 en 100),
     * para la marca de «visto» de los carteles; null si alguna página falla.
     */
    suspend fun seriesVistasConProgreso(): List<TraktSerieVista>? {
        val todo = mutableListOf<TraktSerieVista>()
        for (pagina in 1..MAXIMO_PAGINAS) {
            val r = cliente.get("sync/watched/shows", mapOf("page" to "$pagina", "limit" to "100", "extended" to "full,progress"))
                ?.takeIf { it.bien } ?: return null
            val items = leer(r.cuerpo, ListSerializer(TraktSerieVista.serializer())) ?: return null
            todo += items
            val total = r.paginas
            if (items.isEmpty() || total == null || pagina >= total) return todo
        }
        return todo
    }

    /** Lo que cambia cuando cambia lo visto de la cuenta (`sync/last_activities`); null si no contesta. */
    suspend fun marcaDeVistos(): String? {
        val r = cliente.get("sync/last_activities")?.takeIf { it.bien } ?: return null
        val a = leer(r.cuerpo, TraktActividades.serializer()) ?: return null
        return "trakt:${a.movies?.watchedAt}|${a.episodes?.watchedAt}"
    }

    suspend fun peliculasRecomendadas() = lista("recommendations/movies", TraktPelicula.serializer(), RECOMENDADAS)
    suspend fun seriesRecomendadas() = lista("recommendations/shows", TraktSerie.serializer(), RECOMENDADAS)

    suspend fun peliculasRelacionadas(traktId: Int) = lista("movies/$traktId/related", TraktPelicula.serializer(), RELACIONADAS)
    suspend fun seriesRelacionadas(traktId: Int) = lista("shows/$traktId/related", TraktSerie.serializer(), RELACIONADAS)

    /** Lo más visto de [periodo] (`weekly` o `monthly`): público, sin sesión. */
    suspend fun masVisto(series: Boolean, periodo: String): List<TraktMasVisto>? =
        lista("${if (series) "shows" else "movies"}/watched/$periodo", TraktMasVisto.serializer(), mapOf("limit" to "30"), conSesion = false)

    suspend fun progreso(traktId: Int): TraktProgreso? = progreso(traktId.toString())

    /** [id]: el de Trakt o el de IMDb (Trakt acepta los dos en la ruta). */
    suspend fun progreso(id: String): TraktProgreso? =
        cliente.get("shows/$id/progress/watched")?.takeIf { it.bien }?.let { leer(it.cuerpo, TraktProgreso.serializer()) }

    /**
     * Lo mismo que [progreso], para quien va a escribir según lo que diga. [fallo]: por qué no se sabe, que puede ser no tener red o
     * sesión ([Escritura.SIN_RED]), el límite o un error de Trakt. Sin fallo y sin progreso, Trakt no conoce [id].
     * Con los especiales, que Trakt no da si no se piden: sin ellos, uno ya visto se apuntaría otra vez.
     */
    suspend fun preguntarProgreso(id: String): ProgresoDicho {
        val r = cliente.get("shows/$id/progress/watched", mapOf("specials" to "true")) ?: return ProgresoDicho(fallo = Escritura.SIN_RED)
        return when {
            // Un sí que no se entiende no es de Trakt (la página de entrada de un wifi).
            r.bien -> leer(r.cuerpo, TraktProgreso.serializer())?.let { ProgresoDicho(it) } ?: ProgresoDicho(fallo = Escritura.SIN_RED)
            r.limite -> ProgresoDicho(fallo = Escritura.LIMITE)
            RespuestaApartar.diceQueNo(r.codigo) -> ProgresoDicho()
            r.codigo >= 500 -> ProgresoDicho(fallo = Escritura.ERROR)
            else -> ProgresoDicho(fallo = Escritura.SIN_RED)
        }
    }

    /** Las temporadas de la serie [id] (el de IMDb vale) con sus episodios, como las numera Trakt. */
    suspend fun temporadas(id: String): List<TraktTemporada>? = lista("shows/$id/seasons", TraktTemporada.serializer(), mapOf("extended" to "episodes"))

    suspend fun playback(): List<TraktPlayback>? = lista("sync/playback", TraktPlayback.serializer())

    /** Mi lista: la watchlist de películas y series, lo último apuntado primero. */
    suspend fun miLista(): List<TraktApuntado>? = lista("sync/watchlist", TraktApuntado.serializer(), mapOf("sort_by" to "added", "sort_how" to "desc"))

    /** Las listas propias del usuario (no la de seguimiento). Solo se leen. */
    suspend fun misListas(): List<TraktListaPropia>? = lista("users/me/lists", TraktListaPropia.serializer())

    /** Las películas y series de la lista propia [id] (el de Trakt), en su orden. */
    suspend fun elementosLista(id: Int): List<TraktApuntado>? = lista("users/me/lists/$id/items/movie,show", TraktApuntado.serializer())

    suspend fun apuntar(serie: Boolean, ids: TraktIds): Escritura = escribir("sync/watchlist", cuerpoIds(serie, ids))
    suspend fun desapuntar(serie: Boolean, ids: TraktIds): Escritura = escribir("sync/watchlist/remove", cuerpoIds(serie, ids))

    /** Marca como vista una película (o un episodio de la serie [ids]) en [vistoEn] (ISO 8601, UTC). */
    suspend fun marcarVisto(ids: TraktIds, temporada: Int?, episodio: Int?, vistoEn: String): Escritura {
        val cuerpo = if (temporada != null && episodio != null) {
            """{"shows":[{"ids":${idsJson(ids)},"seasons":[{"number":$temporada,"episodes":[{"number":$episodio,"watched_at":${q(vistoEn)}}]}]}]}"""
        } else {
            """{"movies":[{"ids":${idsJson(ids)},"watched_at":${q(vistoEn)}}]}"""
        }
        return escribir("sync/history", cuerpo)
    }

    /** Varios [episodios] (temporada y número) de la serie [ids] vistos en [vistoEn], en una sola petición. */
    suspend fun marcarVistos(ids: TraktIds, episodios: List<Pair<Int, Int>>, vistoEn: String): Escritura =
        escribir("sync/history", cuerpoEpisodios(ids, episodios, vistoEn))

    /** Esos [episodios] dejan de estar vistos: se borran todas sus fechas del historial. */
    suspend fun quitarVistos(ids: TraktIds, episodios: List<Pair<Int, Int>>): Escritura {
        // Sin temporadas, Trakt borraría la serie entera del historial.
        if (episodios.isEmpty()) return Escritura.HECHA
        return escribir("sync/history/remove", cuerpoEpisodios(ids, episodios, null))
    }

    /** Una página de todo lo visto, cada vez con su fecha; [desde] (ISO 8601, incluido), solo lo de después. */
    suspend fun historial(pagina: Int, desde: String?): PaginaHistorial {
        val parametros = buildMap { put("page", "$pagina"); put("limit", "$VECES_POR_PAGINA"); desde?.let { put("start_at", it) } }
        val r = cliente.get("sync/history", parametros) ?: return PaginaHistorial(null, 0, null)
        if (!r.bien) return PaginaHistorial(null, 0, r.codigo)
        // Un sí que no se entiende no es de Trakt (la página de entrada de un wifi).
        return PaginaHistorial(leer(r.cuerpo, ListSerializer(TraktVez.serializer())), r.paginas ?: 1, null)
    }

    /** Quita del historial esas veces, por sus ids; las demás veces que se vio lo mismo se quedan. [Escritura.ERROR] solo si dice que no ([AHORA_NO]). */
    suspend fun quitarVeces(ids: List<Long>): Escritura {
        if (ids.isEmpty()) return Escritura.HECHA
        val r = cliente.post("sync/history/remove", """{"ids":[${ids.joinToString(",")}]}""") ?: return Escritura.SIN_RED
        return when {
            r.bien -> Escritura.HECHA
            r.limite -> Escritura.LIMITE
            r.codigo in AHORA_NO || r.codigo >= 500 -> Escritura.SIN_RED
            else -> Escritura.ERROR
        }
    }

    private fun cuerpoEpisodios(ids: TraktIds, episodios: List<Pair<Int, Int>>, vistoEn: String?): String {
        val cuando = vistoEn?.let { ",\"watched_at\":${q(it)}" }.orEmpty()
        val temporadas = episodios.groupBy({ it.first }, { it.second }).entries.joinToString(",") { (t, numeros) ->
            """{"number":$t,"episodes":[${numeros.joinToString(",") { """{"number":$it$cuando}""" }}]}"""
        }
        return """{"shows":[{"ids":${idsJson(ids)},"seasons":[$temporadas]}]}"""
    }

    /**
     * `scrobble/{start|pause|stop}`. [progreso] en %. 409 (ya apuntado hace un momento) cuenta como hecho. Con
     * [temporada] y [episodio], el episodio de la serie [ids].
     */
    suspend fun scrobble(accion: String, ids: TraktIds, temporada: Int?, episodio: Int?, progreso: Double): Escritura {
        val p = "%.2f".format(java.util.Locale.ROOT, progreso.coerceIn(0.0, 100.0))
        val cuerpo = if (temporada != null && episodio != null) {
            """{"show":{"ids":${idsJson(ids)}},"episode":{"season":$temporada,"number":$episodio},"progress":$p}"""
        } else {
            """{"movie":{"ids":${idsJson(ids)}},"progress":$p}"""
        }
        val r = cliente.post("scrobble/$accion", cuerpo) ?: return Escritura.SIN_RED
        return when {
            r.bien || r.codigo == 409 -> Escritura.HECHA
            r.limite -> Escritura.LIMITE
            else -> Escritura.ERROR
        }
    }

    /** Borra lo empezado [id] de `sync/playback` (Seguir viendo). Uno que ya no existe (404) cuenta como hecho. */
    suspend fun borrarPlayback(id: Long): Escritura {
        val r = cliente.delete("sync/playback/$id") ?: return Escritura.SIN_RED
        return when {
            r.bien || r.codigo == 404 -> Escritura.HECHA
            r.limite -> Escritura.LIMITE
            else -> Escritura.ERROR
        }
    }

    /**
     * Oculta la serie [ids] de lo que se está viendo (`users/hidden/progress_watched`), como «Quitar de Seguir viendo» en
     * la tele y el móvil: así su siguiente episodio no vuelve a salir allí.
     */
    suspend fun ocultarProgreso(ids: TraktIds): Escritura = escribir("users/hidden/progress_watched", cuerpoIds(serie = true, ids))

    /** Las series ocultas de [seccion] (`calendar`, `dropped`), todas; null si alguna página falla o no es una lista. */
    suspend fun ocultas(seccion: String): List<TraktSerie>? = PaginasOcultas.todas { pagina ->
        val r = cliente.get("users/hidden/$seccion", mapOf("type" to "show", "page" to "$pagina", "limit" to "${PaginasOcultas.POR_PAGINA}"))
        r?.takeIf { it.bien }?.let { leer(it.cuerpo, ListSerializer(TraktOculta.serializer())) }?.let { it to r.paginas }
    }?.mapNotNull { it.show }

    /** Quita del calendario de Trakt la serie [tmdb], o la devuelve ([mostrar]). */
    suspend fun enElCalendario(tmdb: Int, mostrar: Boolean): RespuestaApartar {
        val ruta = "users/hidden/${PaginasOcultas.SECCION}" + if (mostrar) "/remove" else ""
        val r = cliente.post(ruta, cuerpoIds(serie = true, TraktIds(tmdb = tmdb))) ?: return RespuestaApartar.SIN_RESPUESTA
        val dicho = leer(r.cuerpo, TraktOcultar.serializer())
        // Un sí que no se entiende no es de Trakt (la página de entrada de un wifi).
        if (r.bien && dicho == null) return RespuestaApartar.SIN_RESPUESTA
        return RespuestaApartar.deTrakt(r.codigo, dicho?.noEstan?.shows.orEmpty().size)
    }

    private suspend fun escribir(ruta: String, cuerpo: String): Escritura {
        val r = cliente.post(ruta, cuerpo) ?: return Escritura.SIN_RED
        return when {
            r.bien -> Escritura.HECHA
            r.limite -> Escritura.LIMITE
            else -> Escritura.ERROR
        }
    }

    private suspend fun <T> lista(ruta: String, s: KSerializer<T>, parametros: Map<String, String> = emptyMap(), conSesion: Boolean = true): List<T>? =
        cliente.get(ruta, parametros, conSesion)?.takeIf { it.bien }?.let { leer(it.cuerpo, ListSerializer(s)) }

    private fun <T> leer(cuerpo: String?, s: KSerializer<T>): T? = cuerpo?.let { runCatching { json.decodeFromString(s, it) }.getOrNull() }

    private fun cuerpoIds(serie: Boolean, ids: TraktIds) = """{"${if (serie) "shows" else "movies"}":[{"ids":${idsJson(ids)}}]}"""

    private fun idsJson(ids: TraktIds): String = listOfNotNull(
        ids.trakt?.let { "\"trakt\":$it" },
        ids.tmdb?.let { "\"tmdb\":$it" },
        ids.imdb?.takeIf { it.startsWith("tt") }?.let { "\"imdb\":${q(it)}" },
    ).joinToString(",", "{", "}")

    private companion object {
        /** Con estos Trakt no dice que no, solo que ahora no: sesión por renovar, espera agotada, ocupado y demasiadas peticiones. */
        val AHORA_NO = setOf(401, 408, 423, 429)

        const val POR_PAGINA = 250
        const val MAXIMO_PAGINAS = 20
        /** Las de cada página del historial, como en Android. */
        const val VECES_POR_PAGINA = 100
        /** Trakt da 10 si no se le pide más: con lo ya visto fuera, la fila no llegaría a 20. */
        val RELACIONADAS = mapOf("extended" to "min", "limit" to "30")
        val RECOMENDADAS = mapOf("limit" to "30", "ignore_collected" to "true", "ignore_watchlisted" to "true")
    }
}
