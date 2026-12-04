package app.balootv.cerebro.addons

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** Lo que responde una fuente al pedirle los enlaces de un título. */
sealed interface RespuestaFuente {
    val fuente: Fuente

    data class Enlaces(override val fuente: Fuente, val enlaces: List<Enlace>) : RespuestaFuente
    /** No respondió o respondió mal; [causa] en llano, para «Cambiar fuente». */
    data class Fallo(override val fuente: Fuente, val causa: String) : RespuestaFuente
}

/** Pide los enlaces a un addon de Stremio (`/stream/<tipo>/<id>.json`) y los lee. */
class ClienteAddons(private val http: OkHttpClient, private val agente: String = "BalooTV") {

    suspend fun enlaces(fuente: Fuente, imdb: String, temporada: Int? = null, episodio: Int? = null): RespuestaFuente =
        withContext(Dispatchers.IO) {
            val url = fuente.urlEnlaces(imdb, temporada, episodio)
            val peticion = Request.Builder().url(url).header("User-Agent", agente).build()
            try {
                http.newCall(peticion).execute().use { r ->
                    val cuerpo = r.body?.string()
                    when {
                        r.code == 429 -> RespuestaFuente.Fallo(fuente, "${fuente.nombre} pide esperar un poco")
                        !r.isSuccessful || cuerpo == null -> RespuestaFuente.Fallo(fuente, "${fuente.nombre} respondió ${r.code}")
                        else -> RespuestaFuente.Enlaces(fuente, leer(cuerpo, fuente.nombre).map { it.copy(servicio = fuente.servicio) })
                    }
                }
            } catch (e: IOException) {
                RespuestaFuente.Fallo(fuente, "${fuente.nombre} no responde")
            }
        }

    companion object {
        private val json = Json { ignoreUnknownKeys = true; isLenient = true }

        /** Lee la respuesta de un addon; lo que no se entiende se salta, nunca falla entera por un enlace raro. */
        fun leer(cuerpo: String, addon: String): List<Enlace> {
            val raiz = runCatching { json.parseToJsonElement(cuerpo) }.getOrNull() as? JsonObject ?: return emptyList()
            val lista = raiz["streams"] as? JsonArray ?: return emptyList()
            return lista.mapNotNull { (it as? JsonObject)?.let { o -> enlace(o, addon) } }
        }

        private fun enlace(o: JsonObject, addon: String): Enlace? {
            val pistas = o["behaviorHints"] as? JsonObject
            val url = o.texto("url")
            val hash = o.texto("infoHash")
            if (url == null && hash == null) return null
            return Enlace(
                addon = addon,
                name = o.texto("name"),
                title = o.texto("title"),
                description = o.texto("description"),
                url = url,
                infoHash = hash,
                fileIdx = (o["fileIdx"] as? JsonPrimitive)?.intOrNull,
                filename = pistas?.texto("filename"),
                videoSize = (pistas?.get("videoSize") as? JsonPrimitive)?.longOrNull,
                bingeGroup = pistas?.texto("bingeGroup"),
                enCache = (pistas?.get("cached") as? JsonPrimitive)?.booleanOrNull,
            )
        }

        private fun JsonObject.texto(clave: String): String? =
            (this[clave] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() }
    }
}
