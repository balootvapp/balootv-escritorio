package app.balootv.cerebro.reproduccion

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.CacheControl
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/** Un episodio en la numeración de MyAnimeList, que es la de AniSkip. */
data class EpisodioMal(val mal: Int, val episodio: Int)

/** Un episodio de Cinemeta: temporada, número y cuándo se emitió. */
data class EpisodioCinemetaAnime(val temporada: Int, val episodio: Int, val emision: Instant?)

/** Una fila de ARM: una entrada de MyAnimeList con su id de AniList y la temporada de TheTVDB (null si no tiene). */
data class FilaArm(val mal: Int, val anilist: Int, val temporada: Int?)

/** Una obra de AniList, con lo que hace falta para contar episodios. Fechas incompletas cuentan como sin fecha. */
data class ObraAniListSaltos(
    val id: Int,
    val mal: Int?,
    val estado: String?,
    val episodios: Int?,
    val inicio: LocalDate?,
    val fin: LocalDate?,
)

/** Una emisión de AniList: el episodio [episodio] de la obra [obra]. */
data class EmisionAniList(val obra: Int, val episodio: Int)

/**
 * El camino de un episodio de anime de la ficha (IMDb, temporada y episodio de Cinemeta) a su episodio de
 * MyAnimeList, y de AniSkip a los tramos de la regla común. Lógica pura: la regla común, sección «Anime».
 * Ante la duda, null: nunca se adivina un episodio.
 */
object CaminoAnime {

    /** Una entrada sin fechas puede caer hasta estos días fuera de su emisión (AniList va en hora de Japón). */
    private const val HOLGURA_DIAS = 2L

    const val CONSULTA = "query(\$ids:[Int],\$a:Int,\$b:Int){obras:Page(perPage:50){media(id_in:\$ids,type:ANIME){id idMal " +
        "format status episodes startDate{year month day} endDate{year month day}}} emisiones:Page(perPage:10){" +
        "airingSchedules(mediaId_in:\$ids,airingAt_greater:\$a,airingAt_lesser:\$b){mediaId episode airingAt}}}"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun leerJson(cuerpo: String): JsonElement? = runCatching { json.parseToJsonElement(cuerpo) }.getOrNull()
    private fun JsonObject.entero(clave: String): Int? = (this[clave] as? JsonPrimitive)?.intOrNull
    private fun JsonObject.texto(clave: String): String? = (this[clave] as? JsonPrimitive)?.contentOrNull

    /** Los episodios de una serie en Cinemeta (`meta/series/{imdb}.json`); null si no se entiende. */
    fun leerCinemeta(cuerpo: String): List<EpisodioCinemetaAnime>? {
        val meta = (leerJson(cuerpo) as? JsonObject)?.get("meta") as? JsonObject ?: return null
        val videos = meta["videos"] as? JsonArray ?: return emptyList()
        return videos.mapNotNull { v ->
            val o = v as? JsonObject ?: return@mapNotNull null
            val t = o.entero("season") ?: return@mapNotNull null
            val e = o.entero("episode") ?: o.entero("number") ?: return@mapNotNull null
            EpisodioCinemetaAnime(t, e, o.texto("released")?.let { runCatching { Instant.parse(it) }.getOrNull() })
        }.distinctBy { it.temporada to it.episodio }
    }

    /**
     * La lista de ARM sin películas, sin especiales (temporada 0) y sin las que no traen los dos ids. Solo valen las filas
     * de [imdb]: su caché ha llegado a dar la lista de otra serie. Si hay filas y ninguna es suya, es un fallo (null) y
     * no «no la conoce».
     */
    fun leerArm(cuerpo: String, imdb: String): List<FilaArm>? {
        val lista = (leerJson(cuerpo) as? JsonArray ?: return null).mapNotNull { it as? JsonObject }
        val suyas = lista.filter { it.texto("imdb") == imdb }
        if (lista.isNotEmpty() && suyas.isEmpty()) return null
        return suyas.mapNotNull { o ->
            if (o.texto("media") == "MOVIE") return@mapNotNull null
            val temporada = o.entero("thetvdb-season")
            if (temporada == 0) return@mapNotNull null
            FilaArm(o.entero("myanimelist") ?: return@mapNotNull null, o.entero("anilist") ?: return@mapNotNull null, temporada)
        }
    }

    /** El cuerpo de la petición a AniList: las obras de [ids] y sus emisiones de −36 h a +60 h de la medianoche de [dia]. */
    fun cuerpoAniList(ids: List<Int>, dia: LocalDate): String {
        val medianoche = dia.atStartOfDay().toEpochSecond(ZoneOffset.UTC)
        return buildJsonObject {
            put("query", CONSULTA)
            put("variables", buildJsonObject {
                putJsonArray("ids") { ids.forEach { add(JsonPrimitive(it)) } }
                put("a", medianoche - 36 * 3600)
                put("b", medianoche + 60 * 3600)
            })
        }.toString()
    }

    /** Las obras y las emisiones de la respuesta de AniList; null si es un error (un 429 llega con `data` vacío). */
    fun leerAniList(cuerpo: String): Pair<List<ObraAniListSaltos>, List<EmisionAniList>>? {
        val data = (leerJson(cuerpo) as? JsonObject)?.get("data") as? JsonObject ?: return null
        val media = ((data["obras"] as? JsonObject)?.get("media") as? JsonArray) ?: return null
        val emisiones = ((data["emisiones"] as? JsonObject)?.get("airingSchedules") as? JsonArray) ?: return null
        fun fecha(e: JsonElement?): LocalDate? {
            val o = e as? JsonObject ?: return null
            val a = o.entero("year") ?: return null
            val m = o.entero("month") ?: return null
            val d = o.entero("day") ?: return null
            return runCatching { LocalDate.of(a, m, d) }.getOrNull()
        }
        val obras = media.mapNotNull { m ->
            val o = m as? JsonObject ?: return@mapNotNull null
            ObraAniListSaltos(
                o.entero("id") ?: return@mapNotNull null, o.entero("idMal"), o.texto("status"), o.entero("episodes"),
                fecha(o["startDate"]), fecha(o["endDate"]),
            )
        }
        val lista = emisiones.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            EmisionAniList(o.entero("mediaId") ?: return@mapNotNull null, o.entero("episode") ?: return@mapNotNull null)
        }
        return obras to lista
    }

    /** Camino B: una sola emisión ese día. Con más de una, ninguna o un episodio imposible, null. */
    fun porFecha(obras: List<ObraAniListSaltos>, emisiones: List<EmisionAniList>): EpisodioMal? {
        val e = emisiones.singleOrNull() ?: return null
        val obra = obras.firstOrNull { it.id == e.obra } ?: return null
        val mal = obra.mal ?: return null
        if (obra.episodios != null && e.episodio > obra.episodios) return null
        if (e.episodio < 1) return null
        return EpisodioMal(mal, e.episodio)
    }

    /**
     * Camino A: las entradas de la temporada [temporada] en orden de emisión, restando episodios hasta caer en una.
     * [enTemporada]: los episodios de esa temporada en Cinemeta. Null si algo no cuadra.
     */
    fun porTemporada(
        filas: List<FilaArm>,
        obras: List<ObraAniListSaltos>,
        temporada: Int,
        episodio: Int,
        dia: LocalDate,
        enTemporada: Int,
    ): EpisodioMal? {
        val deLaTemporada = filas.filter { it.temporada == temporada }
        if (deLaTemporada.isEmpty() || episodio < 1) return null
        // Sin la obra de una entrada no se puede contar: no se adivina.
        val entradas = deLaTemporada.map { f -> obras.firstOrNull { it.id == f.anilist } ?: return null }
            .distinctBy { it.id }
            .sortedWith(compareBy(nullsLast()) { it.inicio })
        var resto = episodio
        var elegida: ObraAniListSaltos? = null
        for ((i, o) in entradas.withIndex()) {
            val n = o.episodios
            if (n == null) {
                // Sin número de episodios solo vale la última, y en emisión.
                if (i != entradas.lastIndex || o.estado != "RELEASING") return null
                elegida = o
                break
            }
            if (resto <= n) { elegida = o; break }
            resto -= n
        }
        val o = elegida ?: return null
        if (entradas.all { it.estado == "FINISHED" && it.episodios != null } && entradas.sumOf { it.episodios!! } != enTemporada) return null
        val inicio = o.inicio ?: return null
        if (dia < inicio.minusDays(HOLGURA_DIAS)) return null
        if (o.fin != null && dia > o.fin.plusDays(HOLGURA_DIAS)) return null
        return EpisodioMal(o.mal ?: return null, resto)
    }

    /** B y, si no da uno, A. */
    fun elegir(
        filas: List<FilaArm>,
        obras: List<ObraAniListSaltos>,
        emisiones: List<EmisionAniList>,
        temporada: Int,
        episodio: Int,
        dia: LocalDate,
        enTemporada: Int,
    ): EpisodioMal? = porFecha(obras, emisiones) ?: porTemporada(filas, obras, temporada, episodio, dia, enTemporada)

    /**
     * Los tramos de una respuesta de AniSkip: `op` (o `mixed-op`) es la intro, `recap` el resumen (fuera si se solapa
     * con la intro) y `ed` (o `mixed-ed`) los créditos. Sin escena poscréditos. Null si no se entiende.
     */
    fun leerAniSkip(cuerpo: String): Saltos? {
        val raiz = leerJson(cuerpo) as? JsonObject ?: return null
        val resultados = raiz["results"] as? JsonArray ?: return null
        val porTipo = LinkedHashMap<String, Tramo>()
        for (r in resultados) {
            val o = r as? JsonObject ?: continue
            val tipo = o.texto("skipType") ?: continue
            val intervalo = o["interval"] as? JsonObject ?: continue
            val desde = (intervalo["startTime"] as? JsonPrimitive)?.doubleOrNull ?: continue
            val hasta = (intervalo["endTime"] as? JsonPrimitive)?.doubleOrNull ?: continue
            if (desde < 0 || hasta <= desde) continue
            // Dos del mismo tipo: el primero.
            porTipo.putIfAbsent(tipo, Tramo((desde * 1000).toLong(), (hasta * 1000).toLong()))
        }
        val intro = porTipo["op"] ?: porTipo["mixed-op"]
        val resumen = porTipo["recap"]?.takeUnless { r -> intro != null && r.desdeMs < intro.hastaMs && intro.desdeMs < r.hastaMs }
        val creditos = porTipo["ed"] ?: porTipo["mixed-ed"]
        return Saltos(intro = intro, resumen = resumen, creditos = creditos)
    }

    /** Si los tramos de AniSkip dan algo que ofrecer con un vídeo de [duracionMs]; si no, se usa IntroDB. */
    fun util(saltos: Saltos, duracionMs: Long): Boolean =
        saltos.intro != null || saltos.resumen != null || Avance.creditosValidos(duracionMs, saltos) != null
}

/**
 * Los saltos de un episodio de anime con AniSkip, por el camino de [CaminoAnime]: Cinemeta (fecha del episodio y
 * cuántos tiene su temporada), ARM, AniList y AniSkip. Cada petición con 2,5 s de tope; caché en memoria mientras la
 * app está abierta. Un 404 se guarda como «no hay»; un error, un 429 o un tiempo agotado no se guardan.
 * Si ni AniSkip ni IntroDB tienen el episodio, TheIntroDB ([deTheIntroDb]).
 *
 * AniSkip (MIT), AniList (API pública) y ARM (`arm.haglund.dev`, AGPL-3.0): solo se llama a sus API; no se copia
 * nada suyo.
 */
class SaltosAnime(
    http: OkHttpClient,
    private val agente: String = "BalooTV",
    private val cinemeta: String = "https://v3-cinemeta.strem.io",
    private val arm: String = "https://arm.haglund.dev",
    private val aniList: String = "https://graphql.anilist.co",
    private val aniSkip: String = "https://api.aniskip.com",
    private val theIntroDb: String = "https://api.theintrodb.org",
    private val ahora: () -> Instant = Instant::now,
) {
    private val http = http.newBuilder().callTimeout(TOPE_MS, TimeUnit.MILLISECONDS).build()

    private class Respuesta(val codigo: Int, val cuerpo: String)

    /** Un resultado de la caché: el valor (que puede ser «no hay»). */
    private class Guardado<T>(val valor: T)

    private val cacheCinemeta = ConcurrentHashMap<String, List<EpisodioCinemetaAnime>>()
    private val cacheArm = ConcurrentHashMap<String, Guardado<List<FilaArm>>>()
    private val cacheEpisodio = ConcurrentHashMap<String, Guardado<EpisodioMal?>>()
    private val cacheSaltos = ConcurrentHashMap<String, Guardado<Saltos?>>()
    private val cacheTheIntroDb = ConcurrentHashMap<String, Saltos>()

    /**
     * Una petición que se corta de verdad al cancelarse: así el tope de 2,5 s desde la duración ([saltos]) no espera
     * a que acabe la que esté en marcha.
     */
    private suspend fun pedir(url: String, cuerpo: String? = null, agente: String = this.agente, soloEnMemoria: Boolean = false): Respuesta? {
        val peticion = Request.Builder().url(url).header("User-Agent", agente).apply {
            if (soloEnMemoria) cacheControl(CacheControl.Builder().noStore().build())
            if (cuerpo != null) {
                header("Accept", "application/json")
                post(cuerpo.toRequestBody("application/json".toMediaType()))
            }
        }.build()
        val llamada = http.newCall(peticion)
        return suspendCancellableCoroutine { seguir ->
            seguir.invokeOnCancellation { llamada.cancel() }
            llamada.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = seguir.resume(null)
                override fun onResponse(call: Call, response: Response) = seguir.resume(
                    runCatching { response.use { r -> Respuesta(r.code, r.body?.string().orEmpty()) } }.getOrNull(),
                )
            })
        }
    }

    /** Null: no se pudo saber (fallo de red o respuesta rara); no se guarda. */
    private suspend fun episodiosCinemeta(imdb: String): List<EpisodioCinemetaAnime>? {
        cacheCinemeta[imdb]?.let { return it }
        val r = pedir("$cinemeta/meta/series/$imdb.json") ?: return null
        if (r.codigo != 200) return null
        return CaminoAnime.leerCinemeta(r.cuerpo)?.also { cacheCinemeta[imdb] = it }
    }

    private suspend fun filasArm(imdb: String): Guardado<List<FilaArm>>? {
        cacheArm[imdb]?.let { return it }
        val r = pedir("$arm/api/v2/imdb?id=$imdb") ?: return null
        val filas = when (r.codigo) {
            200 -> CaminoAnime.leerArm(r.cuerpo, imdb) ?: return null
            404 -> emptyList()
            else -> return null
        }
        return Guardado(filas).also { cacheArm[imdb] = it }
    }

    /**
     * El episodio de MyAnimeList del episodio [episodio] de la temporada [temporada] de la serie [imdb], o null si no
     * se sabe con seguridad.
     */
    suspend fun episodio(imdb: String, temporada: Int, episodio: Int): EpisodioMal? {
        val clave = "$imdb:$temporada:$episodio"
        cacheEpisodio[clave]?.let { return it.valor }
        val r = buscar(imdb, temporada, episodio) ?: return null
        cacheEpisodio[clave] = r
        return r.valor
    }

    /** Null: algo falló por el camino y no se guarda. Guardado(null): se sabe que no hay. */
    private suspend fun buscar(imdb: String, temporada: Int, episodio: Int): Guardado<EpisodioMal?>? {
        val no = Guardado<EpisodioMal?>(null)
        val episodios = episodiosCinemeta(imdb) ?: return null
        val este = episodios.firstOrNull { it.temporada == temporada && it.episodio == episodio } ?: return no
        val emision = este.emision ?: return no
        // Un episodio aún sin emitir no se pide: AniSkip ya puede tener tramos sospechosos para él. Mañana puede
        // haberse emitido, así que no se guarda.
        if (emision.isAfter(ahora())) return null
        val filas = filasArm(imdb)?.valor ?: return null
        if (filas.isEmpty()) return no
        val dia = emision.atZone(ZoneOffset.UTC).toLocalDate()
        val ids = filas.map { it.anilist }.distinct()
        val r = pedir(aniList, CaminoAnime.cuerpoAniList(ids, dia)) ?: return null
        if (r.codigo != 200) return null
        val (obras, emisiones) = CaminoAnime.leerAniList(r.cuerpo) ?: return null
        val enTemporada = episodios.count { it.temporada == temporada }
        return Guardado(CaminoAnime.elegir(filas, obras, emisiones, temporada, episodio, dia, enTemporada))
    }

    /** Los tramos de AniSkip para [ep] con un vídeo de [duracionMs]; null si AniSkip no sabe o no da nada útil. */
    suspend fun tramos(ep: EpisodioMal, duracionMs: Long): Saltos? {
        if (duracionMs <= 0) return null
        val segundos = duracionMs / 1000.0
        val clave = "${ep.mal}:${ep.episodio}:${duracionMs / 1000}"
        cacheSaltos[clave]?.let { return it.valor }
        val url = "$aniSkip/v2/skip-times/${ep.mal}/${ep.episodio}?types=op&types=ed&types=mixed-op&types=mixed-ed" +
            "&types=recap&episodeLength=$segundos"
        val r = pedir(url) ?: return null
        val saltos = when (r.codigo) {
            200 -> CaminoAnime.leerAniSkip(r.cuerpo) ?: return null
            404 -> { cacheSaltos[clave] = Guardado(null); return null }
            else -> return null
        }
        val util = saltos.takeIf { CaminoAnime.util(it, duracionMs) }
        cacheSaltos[clave] = Guardado(util)
        return util
    }

    /**
     * Lo que vale de AniSkip para un vídeo de [duracionMs], con [episodio] ya pedido al abrir el reproductor. Todo lo
     * que no llega en 2,5 s desde que se sabe la duración se ignora. Null: se usa IntroDB.
     */
    suspend fun saltos(episodio: Deferred<EpisodioMal?>, duracionMs: Long): Saltos? =
        withTimeoutOrNull(TOPE_MS) { episodio.await()?.let { tramos(it, duracionMs) } }

    /**
     * Los saltos de TheIntroDB para un episodio de anime cuando [deIntroDb] no da nada que sirva con esa duración. Si sirve,
     * no se pide nada. Null si no hay que cambiar lo que ya había. Se le mandan el id de IMDb, los números del episodio y la
     * duración, con el nombre de la app a secas; la respuesta no se guarda en disco.
     */
    suspend fun deTheIntroDb(deIntroDb: Saltos, imdb: String, temporada: Int, episodio: Int, duracionMs: Long): Saltos? {
        if (duracionMs < Avance.DURACION_MINIMA_MS || ReglaTheIntroDb.sirve(deIntroDb, duracionMs)) return null
        val clave = "$imdb:$temporada:$episodio:${duracionMs / 1000}"
        val encontrados = cacheTheIntroDb[clave] ?: run {
            val r = pedir(theIntroDb + ReglaTheIntroDb.ruta(imdb, temporada, episodio, duracionMs), agente = "BalooTV", soloEnMemoria = true)
            when {
                r == null -> null
                r.codigo == 200 -> ReglaTheIntroDb.tramos(r.cuerpo, duracionMs)
                ReglaTheIntroDb.noLoTiene(r.codigo, r.cuerpo) -> Saltos()
                else -> null
            }?.also { cacheTheIntroDb[clave] = it }
        }
        return encontrados?.takeIf { it != Saltos() }
    }

    companion object {
        const val TOPE_MS = 2_500L

        /**
         * Si una petición de reproducción va por AniSkip: series de anime con su episodio (las películas, no).
         * Los especiales (temporada 0) tampoco: buscando por su fecha se podría caer en un episodio normal emitido
         * esos días (regla común, «Cuándo es anime»).
         */
        fun aplica(anime: Boolean, temporada: Int?, episodio: Int?): Boolean =
            anime && temporada != null && temporada >= 1 && episodio != null && episodio >= 1
    }
}

/**
 * Los saltos del vídeo que suena, igual en el móvil y en Windows: los de IntroDB y, en series de anime, los de
 * AniSkip en cuanto se sabe la duración real. Si AniSkip da algún tramo útil se usa solo AniSkip; si no sabe, IntroDB, y
 * si tampoco da nada que sirva, TheIntroDB en cuanto conteste.
 * Mientras AniSkip decide (2,5 s como mucho) no hay botón y el final va por la duración. Uno por reproductor:
 * [empezar] con cada vídeo (otro episodio u otra fuente).
 */
class SaltosDelVideo(private val anime: SaltosAnime?) {
    /** Lo que da IntroDB, que puede llegar después de que AniSkip conteste. */
    @Volatile private var introDb = CompletableDeferred<Saltos>()
    @Volatile private var deAniSkip: Saltos? = null
    @Volatile private var deTheIntroDb: Saltos? = null
    private var pedido: Pedido? = null
    @Volatile private var decidido = true
    @Volatile private var episodio: Deferred<EpisodioMal?>? = null
    private var decision: Job? = null

    private class Pedido(val imdb: String, val temporada: Int, val episodio: Int)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val deIntroDb: Saltos get() = introDb.let { if (it.isCompleted && !it.isCancelled) it.getCompleted() else Saltos() }

    /** Lo que vale ahora para [Avance]. */
    val actuales: Saltos
        get() = when {
            !decidido -> Saltos()
            else -> deAniSkip ?: deTheIntroDb ?: deIntroDb
        }

    /** De dónde salen [actuales], para el registro: «AniSkip», «IntroDB», «TheIntroDB» o «esperando a AniSkip». */
    val origen: String
        get() = when {
            !decidido -> "esperando a AniSkip"
            deAniSkip != null -> "AniSkip"
            deTheIntroDb != null -> "TheIntroDB"
            else -> "IntroDB"
        }

    /**
     * Un vídeo nuevo: si es un episodio de anime, se busca ya su episodio de MyAnimeList (sin esperar a nada, y fuera
     * del hilo de la pantalla: la ficha de Cinemeta de una serie larga pesa). [ambito] debe vivir lo que el
     * reproductor, no lo que la carga de una fuente: renovar el enlace no corta la búsqueda.
     */
    fun empezar(ambito: CoroutineScope, anime: Boolean, imdb: String, temporada: Int?, episodio: Int?) {
        decision?.cancel()
        decision = null
        this.episodio?.cancel()
        limpiar()
        val cliente = this.anime
        val aplica = cliente != null && SaltosAnime.aplica(anime, temporada, episodio)
        decidido = !aplica
        pedido = if (aplica) Pedido(imdb, temporada!!, episodio!!) else null
        this.episodio = if (aplica) ambito.async(Dispatchers.Default) { runCatching { cliente!!.episodio(imdb, temporada!!, episodio!!) }.getOrNull() } else null
    }

    /** Lo que dio IntroDB (pedido a la vez, como siempre). */
    fun introDb(saltos: Saltos) {
        if (!introDb.complete(saltos)) introDb = CompletableDeferred(saltos)
    }

    /**
     * La duración real del vídeo, en cuanto se sabe: con ella se pide a AniSkip y, si hace falta, a TheIntroDB. Solo cuenta
     * la primera vez.
     */
    fun duracion(ambito: CoroutineScope, duracionMs: Long) {
        val ep = episodio ?: return
        if (decidido || decision != null || duracionMs <= 0) return
        decision = ambito.launch {
            val s = runCatching { anime!!.saltos(ep, duracionMs) }.getOrNull()
            if (episodio !== ep) return@launch
            deAniSkip = s
            decidido = true
            val p = pedido
            if (s != null || p == null) return@launch
            val otros = runCatching { anime!!.deTheIntroDb(introDb.await(), p.imdb, p.temporada, p.episodio, duracionMs) }.getOrNull()
            if (episodio === ep) deTheIntroDb = otros
        }
    }

    /** Sin vídeo: nada que ofrecer. */
    fun parar() {
        decision?.cancel()
        decision = null
        episodio?.cancel()
        episodio = null
        limpiar()
        decidido = true
    }

    private fun limpiar() {
        introDb = CompletableDeferred()
        deAniSkip = null
        deTheIntroDb = null
        pedido = null
    }
}
