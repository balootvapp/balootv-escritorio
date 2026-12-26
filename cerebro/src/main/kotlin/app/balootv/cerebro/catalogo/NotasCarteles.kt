package app.balootv.cerebro.catalogo

import app.balootv.cerebro.nota.Premio
import app.balootv.cerebro.nota.ReglaPremios
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.Cache
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * La nota de IMDb de un título, si se sabe: [valor] null es que IMDb aún no tiene nota. [premio]: el Óscar o el Emmy que ha
 * ganado, que viene en la misma respuesta.
 */
data class NotaSabida(val valor: Float?, val premio: Premio? = null)

/** La nota de IMDb de un título de TMDB; en las pruebas, una falsa. */
fun interface FuenteNotas {
    /** null si no se ha podido pedir (se vuelve a intentar la próxima vez). */
    suspend fun nota(tipo: TipoFila, id: Int): NotaSabida?
}

/**
 * La nota de IMDb en los carteles (ajuste «Nota de IMDb en los carteles», apagado de fábrica). Como
 * [LogosPlataforma]: se pide uno a uno cuando el cartel lleva un rato en pantalla, con pocas peticiones a la vez, y se
 * recuerda mientras dura la app (y días en la caché en disco del cliente). Con el ajuste apagado ([activa]) no se pide
 * nada ni se enseña nada. El premio tiene su propia puerta ([premios]): con solo «Premios» encendido también se pide, y
 * la nota no se enseña. Los carteles con estilo deciden por sus opciones y usan [sabido] y [saber], sin puertas.
 */
class NotasCarteles(
    private val fuente: FuenteNotas,
    private val activa: () -> Boolean,
    private val esperaMs: Long = LogosPlataforma.ESPERA_MS,
    private val premios: () -> Boolean = { false },
) {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val turnos = Semaphore(TURNOS)
    private val sabidas = ConcurrentHashMap<String, NotaSabida>()
    private val enCurso = ConcurrentHashMap<String, Deferred<NotaSabida?>>()

    /** Lo que ya se sabe, sin pedir nada (para pintar el cartel con su nota a la primera). */
    fun sabida(tipo: TipoFila, id: Int): Float? = if (!activa()) null else sabidas[clave(tipo, id)]?.valor

    /** El premio que ya se sabe, sin pedir nada. */
    fun premioSabido(tipo: TipoFila, id: Int): Premio? = if (!premios()) null else sabidas[clave(tipo, id)]?.premio

    /** Lo que ya se sabe del título, sin puertas y sin pedir nada; null si aún no se ha mirado. */
    fun sabido(tipo: TipoFila, id: Int): NotaSabida? = sabidas[clave(tipo, id)]

    /** La nota de un título; null si no tiene, si no se ha podido saber o si el ajuste está apagado. */
    suspend fun de(tipo: TipoFila, id: Int): Float? = if (!activa()) null else saber(tipo, id)?.valor

    /** El premio de un título; null si no tiene, si no se ha podido saber o si «Premios» está apagado. */
    suspend fun premio(tipo: TipoFila, id: Int): Premio? = if (!premios()) null else saber(tipo, id)?.premio

    /** La nota y el premio del título, en una sola petición y sin puertas; null si no se ha podido. */
    suspend fun saber(tipo: TipoFila, id: Int): NotaSabida? {
        val c = clave(tipo, id)
        sabidas[c]?.let { return it }
        if (esperaMs > 0 && enCurso[c] == null) delay(esperaMs)
        return sabidas[c] ?: enCurso.computeIfAbsent(c) { pedir(c, tipo, id) }.await()
    }

    private fun pedir(c: String, tipo: TipoFila, id: Int): Deferred<NotaSabida?> =
        ambito.async(start = CoroutineStart.LAZY) {
            try {
                turnos.withPermit { fuente.nota(tipo, id) }?.also {
                    if (sabidas.size >= MAXIMO) sabidas.keys.take(sabidas.size - MAXIMO + 1).forEach { k -> sabidas.remove(k) }
                    sabidas[c] = it
                }
            } finally {
                enCurso.remove(c)
            }
        }

    private fun clave(tipo: TipoFila, id: Int) = "${tipo.name}:$id"

    companion object {
        /** Cada cartel puede pedir dos cosas (TMDB y Cinemeta): pocas a la vez. */
        const val TURNOS = 2
        private const val MAXIMO = 3000

        /** «7,8»: con coma y un decimal, como la ficha. */
        fun texto(nota: Float): String = String.format(Locale.forLanguageTag("es-ES"), "%.1f", nota)
    }
}

/**
 * La nota de IMDb por Cinemeta, como la ficha: el id de IMDb sale de TMDB (`external_ids`) y la nota de Cinemeta
 * (`imdbRating`). La nota de TMDB no se hace pasar nunca por la de IMDb.
 */
class ClienteNotasImdb(
    private val http: OkHttpClient,
    private val apiKey: String,
    private val tmdb: String = "https://api.themoviedb.org/3",
    private val cinemeta: String = "https://v3-cinemeta.strem.io",
) : FuenteNotas {

    private suspend fun leer(url: String): Pair<Int, String>? = withContext(Dispatchers.IO) {
        runCatching {
            http.newCall(Request.Builder().url(url).header("User-Agent", "BalooTV").build()).execute().use { r ->
                r.code to r.body?.string().orEmpty()
            }
        }.getOrNull()
    }

    override suspend fun nota(tipo: TipoFila, id: Int): NotaSabida? {
        val serie = tipo == TipoFila.SERIE
        val url = "$tmdb/${if (serie) "tv" else "movie"}/$id/external_ids".toHttpUrl().newBuilder()
            .addQueryParameter("api_key", apiKey).build().toString()
        val (codigo, cuerpo) = leer(url) ?: return null
        if (codigo == 404) return NotaSabida(null)
        if (codigo != 200) return null
        val imdb = imdbDe(cuerpo) ?: return NotaSabida(null)
        val (c2, meta) = leer("$cinemeta/meta/${if (serie) "series" else "movie"}/$imdb.json") ?: return null
        if (c2 == 404) return NotaSabida(null)
        if (c2 != 200) return null
        return NotaSabida(notaDe(meta), premioDe(meta))
    }

    companion object {
        /** Lo que se guarda la nota en disco: cambia despacio. El id de IMDb no cambia: un mes. */
        const val HORAS_NOTA = 72
        const val HORAS_ID = 24 * 30

        private val json = Json { ignoreUnknownKeys = true; isLenient = true }

        fun imdbDe(cuerpo: String): String? =
            ((runCatching { json.parseToJsonElement(cuerpo) }.getOrNull() as? JsonObject)?.get("imdb_id") as? JsonPrimitive)
                ?.contentOrNull?.takeIf { it.startsWith("tt") }

        /** `imdbRating` de Cinemeta: texto con punto o coma; vacío o 0, sin nota. */
        fun notaDe(cuerpo: String): Float? {
            val meta = (runCatching { json.parseToJsonElement(cuerpo) }.getOrNull() as? JsonObject)?.get("meta") as? JsonObject
            val texto = (meta?.get("imdbRating") as? JsonPrimitive)?.contentOrNull ?: return null
            return texto.trim().replace(',', '.').toFloatOrNull()?.takeIf { it > 0f && it <= 10f }
        }

        /** `awards` de Cinemeta, en la misma respuesta que la nota: el Óscar o el Emmy ganado ([ReglaPremios]). */
        fun premioDe(cuerpo: String): Premio? {
            val meta = (runCatching { json.parseToJsonElement(cuerpo) }.getOrNull() as? JsonObject)?.get("meta") as? JsonObject
            return ReglaPremios.de((meta?.get("awards") as? JsonPrimitive)?.contentOrNull)
        }

        /**
         * Cliente de la app: caché propia en disco; cada respuesta buena se guarda [HORAS_NOTA] horas (Cinemeta) o
         * [HORAS_ID] (el id de TMDB). La de Cinemeta de una serie trae sus episodios: 40 MB dan para unos cientos.
         */
        fun deLaApp(
            base: OkHttpClient, cache: File, apiKey: String,
            tmdb: String = "https://api.themoviedb.org/3", cinemeta: String = "https://v3-cinemeta.strem.io",
        ): ClienteNotasImdb {
            val http = base.newBuilder()
                .cache(Cache(File(cache, "balootv_notas_imdb"), 40L * 1024 * 1024))
                .addNetworkInterceptor { cadena ->
                    val r = cadena.proceed(cadena.request())
                    val horas = if (cadena.request().url.encodedPath.endsWith("/external_ids")) HORAS_ID else HORAS_NOTA
                    if (!r.isSuccessful) r else r.newBuilder()
                        .removeHeader("Pragma")
                        .removeHeader("Vary")
                        .header("Cache-Control", "public, max-age=${horas * 3600}")
                        .build()
                }
                .callTimeout(8, TimeUnit.SECONDS)
                .build()
            return ClienteNotasImdb(http, apiKey, tmdb, cinemeta)
        }
    }
}
