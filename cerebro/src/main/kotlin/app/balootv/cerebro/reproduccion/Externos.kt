package app.balootv.cerebro.reproduccion

import app.balootv.cerebro.idioma.IdiomaContenido
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReferenceArray

private val json = Json { ignoreUnknownKeys = true; isLenient = true }

private fun OkHttpClient.leer(url: String, agente: String): String? = runCatching {
    newCall(Request.Builder().url(url).header("User-Agent", agente).build()).execute().use { r ->
        if (r.isSuccessful) r.body?.string() else null
    }
}.getOrNull()

/** Hay fuentes de subtítulos que dicen «no tengo» con un 404. */
private const val SIN_NINGUNO = """{"subtitles":[]}"""

/**
 * Como [leer], pero se puede dejar a medias: al cancelar la corrutina se cancela la petición (cortar el hilo no
 * despierta una lectura de OkHttp, y quien espera se quedaba hasta que la fuente contestara o se agotara su tiempo).
 */
private suspend fun OkHttpClient.leerCancelable(url: String, agente: String): String? = suspendCancellableCoroutine { sigue ->
    val llamada = runCatching { newCall(Request.Builder().url(url).header("User-Agent", agente).build()) }.getOrNull()
    if (llamada == null) {
        sigue.resumeWith(Result.success(null))
        return@suspendCancellableCoroutine
    }
    sigue.invokeOnCancellation { llamada.cancel() }
    llamada.enqueue(object : Callback {
        override fun onFailure(call: Call, e: java.io.IOException) = sigue.resumeWith(Result.success(null))
        override fun onResponse(call: Call, response: Response) {
            val texto = runCatching { response.use { if (it.isSuccessful) it.body?.string() else if (it.code == 404) SIN_NINGUNO else null } }.getOrNull()
            sigue.resumeWith(Result.success(texto))
        }
    })
}

private fun JsonObject.texto(clave: String): String? = (this[clave] as? JsonPrimitive)?.contentOrNull

/** De dónde lee [ClienteSubtitulos] las fuentes de subtítulos instaladas (cada app las guarda a su manera). */
fun interface FuentesInstaladas {
    suspend fun actuales(): List<FuenteSubtitulos>
}

/** Cómo pide [ClienteSubtitulos] la respuesta de una dirección (null si falla). */
fun interface PedirSubtitulos {
    suspend fun pedir(url: String): String?
}

/**
 * Los subtítulos de las fuentes de subtítulos instaladas ([FuentesSubtitulos]), por el addon v3 de Stremio, como la
 * tele: los del idioma que se busca y, de la misma respuesta, los de otro que se pueden ofrecer a mano. Se pregunta a todas a la vez, cada una con [limiteMs] como mucho: una que falla o
 * tarda no bloquea a las demás. En cuanto una trae algo, a las que faltan se les da [graciaMs] más y no se espera a
 * ninguna otra (el reproductor solo espera unos segundos, y una lenta dejaba sin nada a las rápidas). Lo que llega se junta en el orden de la lista (y dentro, en el de cada fuente) y lo
 * repetido sale una vez; [SubtitulosDeFuera] los ordena y los lee, y [SubtitulosCastellano] decide cuál ofrecer.
 * Cualquier fallo es «no hay». Con [fichero] (el nombre del vídeo) y [tamano] se pregunta como un reproductor: la
 * fuente puede marcar los que casan con la copia. La huella no se manda. Con solo la de serie, lo mismo que cuando
 * la dirección iba fija aquí.
 */
class ClienteSubtitulos(
    private val http: OkHttpClient,
    private val agente: String = "BalooTV",
    private val limiteMs: Long = LIMITE_MS,
    /** Las fuentes instaladas en este momento (se leen en cada búsqueda). */
    private val fuentes: FuentesInstaladas = FuentesInstaladas { FuentesSubtitulos.DE_FABRICA },
    /** Cómo se pide cada dirección; las pruebas ponen el suyo (null: con [http]). */
    pedir: PedirSubtitulos? = null,
    private val graciaMs: Long = GRACIA_MS,
) {
    // La petición entera se corta de verdad a [limiteMs], y antes si ya no hace falta (ver [leerCancelable]).
    private val pedir: PedirSubtitulos = pedir ?: http.newBuilder().callTimeout(limiteMs, TimeUnit.MILLISECONDS).build().let { corto ->
        PedirSubtitulos { url -> corto.leerCancelable(url, agente) }
    }

    suspend fun buscar(
        idiomas: IdiomasDelVideo,
        imdb: String,
        temporada: Int? = null,
        episodio: Int? = null,
        fichero: String? = null,
        tamano: Long? = null,
        /** Sin prisa (las descargas: lo que se guarda no se vuelve a pedir), se espera a todas hasta su límite. */
        sinPrisa: Boolean = false,
        /** Al acabar, si alguna fuente ha contestado, aunque sea que no tiene. Si no, no se puede decir que no los hay. */
        alSaberSiContestan: (Boolean) -> Unit = {},
    ): List<SubtituloExterno> = coroutineScope {
        val lista = FuentesSubtitulos.reponer(
            try {
                fuentes.actuales()
            } catch (c: kotlinx.coroutines.CancellationException) {
                throw c
            } catch (_: Exception) {
                emptyList()
            },
        )
        val llegados = AtomicReferenceArray<List<SubtituloExterno>>(lista.size)
        val alguna = CompletableDeferred<Unit>()
        val contestan = java.util.concurrent.atomic.AtomicBoolean(false)
        val consultas = lista.mapIndexed { i, f ->
            async {
                val cuerpo = try {
                    withTimeoutOrNull(limiteMs) { pedir.pedir(url(f.direccion, imdb, temporada, episodio, fichero, tamano)) }
                } catch (c: kotlinx.coroutines.CancellationException) {
                    throw c
                } catch (_: Exception) {
                    null
                }
                if (cuerpo != null && entiende(cuerpo)) contestan.set(true)
                val subs = cuerpo?.let { leer(it, idiomas, prefijo(f)) }.orEmpty().map { it.copy(fuente = f.nombre) }
                llegados.set(i, subs)
                // Los de otro idioma no cuentan: aún pueden llegar los que se buscan.
                if (subs.any { seBusca(it.idioma, idiomas) }) alguna.complete(Unit)
            }
        }
        val todas = async { consultas.awaitAll() }
        // Todas, o la primera con algo y un poco más para las que faltan; lo que no ha llegado se deja.
        val conAlgo = !sinPrisa && select { todas.onAwait { false }; alguna.onAwait { true } }
        if (sinPrisa) todas.await()
        if (conAlgo) withTimeoutOrNull(graciaMs) { todas.await() }
        todas.cancel()
        consultas.forEach { it.cancel() }
        alSaberSiContestan(contestan.get())
        List(lista.size) { llegados.get(it).orEmpty() }.flatten().distinctBy { it.url }
    }

    /** El texto de un subtítulo (las fuentes ya lo dan en UTF-8). Null si falla. */
    suspend fun texto(url: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            http.newCall(Request.Builder().url(url).header("User-Agent", agente).build()).execute().use { r ->
                if (r.isSuccessful) r.body?.bytes()?.let(LetrasSubtitulo::de) else null
            }
        }.getOrNull()
    }

    companion object {
        /** Lo más que se espera a cada fuente (el cliente de fuentes corta a los 20 s; esto es por fuente). */
        const val LIMITE_MS = 12_000L

        /** Lo que se espera a las demás fuentes cuando una ya ha traído subtítulos. */
        const val GRACIA_MS = 1_500L

        private val ESPANOL = setOf("spa", "spn", "es", "esp", "es-es")
        // Si la fuente marca la traducción automática o por inteligencia artificial (la API de OpenSubtitles lo
        // hace con estos campos; el addon v3 no los manda hoy), se respeta.
        private val MARCAS_AUTOMATICA = listOf("machine_translated", "ai_translated", "machineTranslated", "aiTranslated")

        fun url(base: String, imdb: String, temporada: Int?, episodio: Int?, fichero: String?, tamano: Long?): String {
            val ruta = if (temporada != null && episodio != null) "series/$imdb:$temporada:$episodio" else "movie/$imdb"
            val extra = listOfNotNull(
                tamano?.takeIf { it > 0 }?.let { "videoSize=$it" },
                fichero?.takeIf { it.isNotBlank() }?.let { "filename=" + java.net.URLEncoder.encode(it, "UTF-8").replace("+", "%20") },
            ).joinToString("&")
            return "$base/subtitles/$ruta${if (extra.isEmpty()) "" else "/$extra"}.json"
        }

        /**
         * Lo que se pone delante del identificador de cada subtítulo para que dos fuentes no choquen (se guarda en el
         * aparato como `<id>.srt`). La de serie, sin nada: sus identificadores siguen siendo los de siempre.
         */
        fun prefijo(f: FuenteSubtitulos): String =
            if (f.deSerie) "" else "f" + Integer.toHexString(FuentesSubtitulos.base(f.direccion).hashCode()) + "-"

        /** Si unos en [idioma] son de los que se buscan. Viendo en castellano, solo los códigos del español sin región o de España. */
        internal fun seBusca(idioma: String, idiomas: IdiomasDelVideo): Boolean =
            if (idiomas.contenido == IdiomaContenido.CASTELLANO) idioma.lowercase() in ESPANOL else ReglasSubtitulos.de(idiomas).esDelIdioma(idioma)

        private fun subtitulosDe(cuerpo: String): JsonArray? =
            (runCatching { json.parseToJsonElement(cuerpo) }.getOrNull() as? JsonObject)?.get("subtitles") as? JsonArray

        /** Si la respuesta trae la lista, aunque sea vacía. */
        private fun entiende(cuerpo: String): Boolean = subtitulosDe(cuerpo) != null

        /**
         * Los que se buscan, los de otro idioma que se pueden ofrecer a mano y los españoles que no valen (los latinos viendo en castellano),
         * que no se ofrecen y solo sirven para decir por qué no hay ([SubtitulosPorContenido.porQueNoHay]).
         */
        fun leer(cuerpo: String, idiomas: IdiomasDelVideo, prefijo: String = ""): List<SubtituloExterno> {
            val lista = subtitulosDe(cuerpo) ?: return emptyList()
            return lista.mapNotNull { e ->
                val o = e as? JsonObject ?: return@mapNotNull null
                val url = o.texto("url") ?: return@mapNotNull null
                val idioma = o.texto("lang") ?: return@mapNotNull null
                if (!seBusca(idioma, idiomas) && !SubtitulosAMano.sirve(idioma, idiomas) && !(idiomas.contenido == IdiomaContenido.CASTELLANO && SubtitulosPorContenido.esEspanol(idioma))) return@mapNotNull null
                val automatica = MARCAS_AUTOMATICA.any { o.texto(it)?.lowercase() in setOf("true", "1") }
                SubtituloExterno(
                    id = prefijo + (o.texto("id") ?: url), url = url, idioma = idioma,
                    publicacion = o.texto("movieReleaseName") ?: o.texto("subtitleFileName"),
                    casaHuella = o.texto("m") == "h",
                    automaticaProveedor = automatica,
                )
            }
        }
    }
}

/** Un tramo del vídeo, en milisegundos. */
data class Tramo(val desdeMs: Long, val hastaMs: Long) {
    operator fun contains(ms: Long) = ms in desdeMs until hastaMs
}

/** Lo que IntroDB sabe de un episodio o película: la intro, el resumen, los créditos y la escena tras ellos. */
data class Saltos(
    val intro: Tramo? = null,
    val resumen: Tramo? = null,
    val creditos: Tramo? = null,
    val escena: Tramo? = null,
)

/** IntroDB (`/segments`), como el «Saltar intro» de la tele. Cualquier fallo es «no se sabe». */
class ClienteIntroDb(
    private val http: OkHttpClient,
    private val base: String = "https://api.introdb.app",
    private val agente: String = "BalooTV",
) {
    suspend fun saltos(imdb: String, temporada: Int? = null, episodio: Int? = null): Saltos = withContext(Dispatchers.IO) {
        val url = buildString {
            append("$base/segments?imdb_id=$imdb")
            if (temporada != null && episodio != null) append("&season=$temporada&episode=$episodio") else append("&is_movie=true")
        }
        leer(http.leer(url, agente) ?: return@withContext Saltos())
    }

    companion object {
        fun leer(cuerpo: String): Saltos {
            val raiz = runCatching { json.parseToJsonElement(cuerpo) }.getOrNull() as? JsonObject ?: return Saltos()
            fun tramo(clave: String): Tramo? {
                val o = raiz[clave] as? JsonObject ?: return null
                val desde = (o["start_ms"] as? JsonPrimitive)?.longOrNull
                    ?: (o["start_sec"] as? JsonPrimitive)?.doubleOrNull?.let { (it * 1000).toLong() } ?: return null
                val hasta = (o["end_ms"] as? JsonPrimitive)?.longOrNull
                    ?: (o["end_sec"] as? JsonPrimitive)?.doubleOrNull?.let { (it * 1000).toLong() } ?: return null
                return if (hasta > desde) Tramo(desde, hasta) else null
            }
            return Saltos(
                intro = tramo("intro"), resumen = tramo("recap"), creditos = tramo("outro"), escena = tramo("post_credits"),
            )
        }
    }
}
