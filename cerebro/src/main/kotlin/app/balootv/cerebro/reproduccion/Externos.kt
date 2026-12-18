package app.balootv.cerebro.reproduccion

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

private val json = Json { ignoreUnknownKeys = true; isLenient = true }

private fun OkHttpClient.leer(url: String, agente: String): String? = runCatching {
    newCall(Request.Builder().url(url).header("User-Agent", agente).build()).execute().use { r ->
        if (r.isSuccessful) r.body?.string() else null
    }
}.getOrNull()

private fun JsonObject.texto(clave: String): String? = (this[clave] as? JsonPrimitive)?.contentOrNull

/**
 * Subtítulos de OpenSubtitles por el addon v3 de Stremio, como la tele: solo los de idioma español, en el orden en que
 * los da; [SubtitulosDeFuera] los ordena y los lee, y [SubtitulosCastellano] decide cuál ofrecer. Cualquier fallo es
 * «no hay». Con [fichero] (el nombre del vídeo) y [tamano] se pregunta como un reproductor: el proveedor puede marcar
 * los que casan con la copia. La huella no se manda: el proveedor no la usa.
 */
class ClienteOpenSubtitles(
    private val http: OkHttpClient,
    private val base: String = "https://opensubtitles-v3.strem.io",
    private val agente: String = "BalooTV",
) {
    suspend fun buscar(
        imdb: String,
        temporada: Int? = null,
        episodio: Int? = null,
        fichero: String? = null,
        tamano: Long? = null,
    ): List<SubtituloExterno> =
        withContext(Dispatchers.IO) {
            leer(http.leer(url(imdb, temporada, episodio, fichero, tamano), agente) ?: return@withContext emptyList())
        }

    /** El texto de un subtítulo (el proveedor ya lo da en UTF-8). Null si falla. */
    suspend fun texto(url: String): String? = withContext(Dispatchers.IO) { http.leer(url, agente) }

    fun url(imdb: String, temporada: Int?, episodio: Int?, fichero: String?, tamano: Long?): String {
        val ruta = if (temporada != null && episodio != null) "series/$imdb:$temporada:$episodio" else "movie/$imdb"
        val extra = listOfNotNull(
            tamano?.takeIf { it > 0 }?.let { "videoSize=$it" },
            fichero?.takeIf { it.isNotBlank() }?.let { "filename=" + java.net.URLEncoder.encode(it, "UTF-8").replace("+", "%20") },
        ).joinToString("&")
        return "$base/subtitles/$ruta${if (extra.isEmpty()) "" else "/$extra"}.json"
    }

    companion object {
        private val ESPANOL = setOf("spa", "spn", "es", "esp", "es-es")
        // Si el proveedor marca la traducción automática o por inteligencia artificial (la API de OpenSubtitles lo
        // hace con estos campos; el addon v3 no los manda hoy), se respeta.
        private val MARCAS_AUTOMATICA = listOf("machine_translated", "ai_translated", "machineTranslated", "aiTranslated")

        fun leer(cuerpo: String): List<SubtituloExterno> {
            val raiz = runCatching { json.parseToJsonElement(cuerpo) }.getOrNull() as? JsonObject ?: return emptyList()
            val lista = raiz["subtitles"] as? JsonArray ?: return emptyList()
            return lista.mapNotNull { e ->
                val o = e as? JsonObject ?: return@mapNotNull null
                val url = o.texto("url") ?: return@mapNotNull null
                val idioma = o.texto("lang") ?: return@mapNotNull null
                if (idioma.lowercase() !in ESPANOL) return@mapNotNull null
                val automatica = MARCAS_AUTOMATICA.any { o.texto(it)?.lowercase() in setOf("true", "1") }
                SubtituloExterno(
                    id = o.texto("id") ?: url, url = url, idioma = idioma,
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
