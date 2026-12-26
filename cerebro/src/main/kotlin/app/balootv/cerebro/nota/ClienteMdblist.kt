package app.balootv.cerebro.nota

import java.io.Reader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/** Los títulos de una petición: todos del mismo tipo y con el mismo id (números de TMDB, o «tt…» de IMDb). */
data class LoteNotas(val serie: Boolean, val deImdb: Boolean, val ids: List<String>)

/** Las notas de un título, de 0 a 100, con sus dos ids (para no volver a pedirlo si sale con el otro). */
data class NotasDeTitulo(val tmdb: String?, val imdb: String?, val notas: Map<WebNota, Float>)

sealed interface RespuestaMdblist {
    /** [restantes]: las peticiones que quedan hoy; [reinicio]: cuándo vuelven a ser todas (ms). Lo que MDBList no conoce no viene. */
    data class Notas(val titulos: List<NotasDeTitulo>, val restantes: Int?, val reinicio: Long?) : RespuestaMdblist
    /** Sin cupo hasta [hasta] (ms). */
    data class Agotado(val hasta: Long) : RespuestaMdblist
    data object ClaveMala : RespuestaMdblist
    /** Sin red o error del servidor. */
    data object Fallo : RespuestaMdblist
}

/**
 * MDBList (api.mdblist.com/docs): las notas de varias webs, con la clave gratuita de cada persona. El plan gratuito da
 * 1.000 peticiones al día (se reinicia a las 00:00 UTC), y una petición admite hasta 200 títulos y cuenta como una. La
 * clave va en la dirección, así que aquí no se registra ninguna dirección ni ningún error. Como en la app de Android TV.
 */
class ClienteMdblist(
    http: OkHttpClient,
    private val base: String = "https://api.mdblist.com",
    private val ahora: () -> Long = System::currentTimeMillis,
) {
    // Sin seguir redirecciones: la clave no sale de este servidor.
    private val http = http.newBuilder().followRedirects(false).build()

    suspend fun leer(clave: String, lote: LoteNotas): RespuestaMdblist = withContext(Dispatchers.IO) {
        try {
            val url = "$base/${if (lote.deImdb) "imdb" else "tmdb"}/${if (lote.serie) "show" else "movie"}/".toHttpUrl()
                .newBuilder().addQueryParameter("apikey", clave).build()
            val ids = lote.ids.joinToString(",") { if (lote.deImdb) "\"$it\"" else it }
            http.newCall(Request.Builder().url(url).post("{\"ids\":[$ids]}".toRequestBody(JSON)).build()).execute().use(::entender)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            RespuestaMdblist.Fallo
        }
    }

    /** Si [clave] funciona, preguntando por un título. */
    suspend fun comprobar(clave: String): RespuestaMdblist = leer(clave, LoteNotas(serie = false, deImdb = false, ids = listOf("550")))

    private fun entender(r: Response): RespuestaMdblist = when {
        r.code == 401 || r.code == 403 -> RespuestaMdblist.ClaveMala
        r.code == 429 -> {
            val espera = r.header("Retry-After")?.trim()?.toLongOrNull()?.coerceIn(MINIMO_S, MAXIMO_S) ?: SIN_DATO_S
            RespuestaMdblist.Agotado(ahora() + espera * 1000)
        }
        !r.isSuccessful -> RespuestaMdblist.Fallo
        else -> leer(r.body!!.string())
            ?.let { RespuestaMdblist.Notas(it, r.header("X-RateLimit-Remaining")?.toIntOrNull(), r.header("X-RateLimit-Reset")?.toLongOrNull()?.times(1000)) }
            ?: RespuestaMdblist.Fallo
    }

    companion object {
        private val JSON = "application/json".toMediaType()
        private const val MINIMO_S = 30L
        private const val MAXIMO_S = 24 * 3600L
        private const val SIN_DATO_S = 15 * 60L

        private val FUENTES = mapOf(
            "imdb" to WebNota.IMDB, "tomatoes" to WebNota.TOMATOES, "tmdb" to WebNota.TMDB, "metacritic" to WebNota.METACRITIC,
            "trakt" to WebNota.TRAKT, "letterboxd" to WebNota.LETTERBOXD,
        )

        /**
         * La lista de títulos: de cada uno solo interesan sus ids y sus notas. Se usa `score`, que MDBList da siempre de 0 a
         * 100 (`value` va en la escala de cada web, y no siempre en la que se espera). Null si no se entiende.
         */
        fun leer(entrada: Reader): List<NotasDeTitulo>? = leer(entrada.readText())

        fun leer(texto: String): List<NotasDeTitulo>? {
            val lista = runCatching { Json.parseToJsonElement(texto) }.getOrNull() as? JsonArray ?: return null
            return lista.mapNotNull { e ->
                val o = e as? JsonObject ?: return@mapNotNull null
                val ids = o["ids"] as? JsonObject
                val tmdb = (ids?.get("tmdb") as? JsonPrimitive)?.takeUnless { it.isString }?.let { it.longOrNull ?: it.doubleOrNull?.toLong() }?.toString()
                val imdb = (ids?.get("imdb") as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.startsWith("tt") }
                val notas = LinkedHashMap<WebNota, Float>()
                (o["ratings"] as? JsonArray).orEmpty().forEach { r ->
                    val n = r as? JsonObject ?: return@forEach
                    val web = (n["source"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.let(FUENTES::get) ?: return@forEach
                    val puntos = (n["score"] as? JsonPrimitive)?.takeUnless { it.isString }?.doubleOrNull?.toFloat()?.takeIf { it > 0f && it <= 100f } ?: return@forEach
                    notas[web] = puntos
                }
                if (tmdb != null || imdb != null) NotasDeTitulo(tmdb, imdb, notas) else null
            }
        }
    }
}
