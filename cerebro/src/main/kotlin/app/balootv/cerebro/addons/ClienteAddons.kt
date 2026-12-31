package app.balootv.cerebro.addons

import app.balootv.cerebro.servicio.AutorizacionAllDebrid
import app.balootv.cerebro.servicio.Servicio
import app.balootv.cerebro.servicio.siglas
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
import java.util.concurrent.TimeUnit

/** Lo que responde una fuente al pedirle los enlaces de un título. */
sealed interface RespuestaFuente {
    val fuente: Fuente

    data class Enlaces(override val fuente: Fuente, val enlaces: List<Enlace>) : RespuestaFuente
    /**
     * No respondió o respondió mal; [causa] en llano, para «Cambiar enlace». [porAutorizar]: AllDebrid bloqueó la
     * clave hasta que el usuario autorice esta fuente desde su correo ([AutorizacionAllDebrid]).
     */
    data class Fallo(override val fuente: Fuente, val escrito: Escrito, val porAutorizar: Boolean = false) : RespuestaFuente {
        constructor(fuente: Fuente, causa: String, porAutorizar: Boolean = false) : this(fuente, Escrito.fijo(causa), porAutorizar)

        val causa: String get() = escrito.texto
    }
}

/** Lo que se dice cuando ninguna fuente ha dado enlaces. Si alguna espera la autorización de AllDebrid, solo eso. */
object FallosFuentes {
    fun texto(fallos: List<RespuestaFuente.Fallo>): String =
        fallos.firstOrNull { it.porAutorizar }?.causa
            ?: Frases.errores.fuentesNoRespondenPor(fallos.joinToString(", ") { it.causa })

    /** Sin la lista de causas (la cola de descargas). */
    fun corto(fallos: List<RespuestaFuente.Fallo>): String =
        fallos.firstOrNull { it.porAutorizar }?.causa ?: Frases.errores.fuentesNoResponden
}

/**
 * Pide los enlaces a un addon de Stremio (`/stream/<tipo>/<id>.json`) y los lee. Cada fuente tiene su tope ([topeMs]):
 * pasado, cuenta como caída en esta búsqueda y no frena a las demás. Un 429 no es «sin enlaces»: se repite una vez al
 * cabo de [esperaTras429Ms], dentro del mismo tope (regla común, sección «1 bis»).
 */
class ClienteAddons(
    private val http: OkHttpClient,
    private val agente: String = "BalooTV",
    private val topeMs: Long = TOPE_FUENTE_MS,
    private val esperaTras429Ms: Long = ESPERA_TRAS_429_MS,
) {

    suspend fun enlaces(fuente: Fuente, imdb: String, temporada: Int? = null, episodio: Int? = null): RespuestaFuente {
        val inicio = System.nanoTime()
        val primera = pedir(fuente, imdb, temporada, episodio, topeMs)
        if (primera !is Pedido.Espera) return primera.respuesta
        val queda = topeMs - (System.nanoTime() - inicio) / 1_000_000 - esperaTras429Ms
        if (queda <= 0) return primera.respuesta
        delay(esperaTras429Ms)
        return pedir(fuente, imdb, temporada, episodio, queda).respuesta
    }

    /** Una petición con su tope; [Pedido.Espera] si la fuente contestó 429. */
    private suspend fun pedir(fuente: Fuente, imdb: String, temporada: Int?, episodio: Int?, tope: Long): Pedido =
        withContext(Dispatchers.IO) {
            val url = fuente.urlEnlaces(imdb, temporada, episodio)
            val peticion = Request.Builder().url(url).header("User-Agent", agente).build()
            try {
                // El tope cubre la petición entera (conectar, esperar y leer), no cada parte por separado.
                val llamada = http.newCall(peticion).apply { timeout().timeout(tope, TimeUnit.MILLISECONDS) }
                llamada.execute().use { r ->
                    val cuerpo = r.body?.string()
                    when {
                        r.code == 429 -> Pedido.Espera(RespuestaFuente.Fallo(fuente, Escrito { Frases.errores.fuentePideEsperar(fuente.nombre) }))
                        !r.isSuccessful && AutorizacionAllDebrid.enCuerpo(cuerpo) ->
                            Pedido.Hecho(RespuestaFuente.Fallo(fuente, Escrito { AutorizacionAllDebrid.TEXTO }, porAutorizar = true))
                        !r.isSuccessful || cuerpo == null -> Pedido.Hecho(RespuestaFuente.Fallo(fuente, Escrito { Frases.errores.respondio(fuente.nombre, r.code) }))
                        // Una fuente sin servicio en su dirección (guarda la clave en su servidor): el de la marca de cada enlace.
                        else -> Pedido.Hecho(
                            RespuestaFuente.Enlaces(fuente, leer(cuerpo, fuente.nombre).map { it.copy(servicio = fuente.servicio ?: servicioDeMarca(it)) }),
                        )
                    }
                }
            } catch (e: IOException) {
                Pedido.Hecho(RespuestaFuente.Fallo(fuente, Escrito { Frases.errores.noResponde(fuente.nombre) }))
            }
        }

    private sealed interface Pedido {
        val respuesta: RespuestaFuente

        data class Hecho(override val respuesta: RespuestaFuente) : Pedido
        data class Espera(override val respuesta: RespuestaFuente) : Pedido
    }

    companion object {
        /**
         * El tope de cada fuente, igual que el total: por encima de lo más lento medido desde el PC (8,6 s en frío, una
         * vez). Es el mismo para las dos apps.
         */
        const val TOPE_FUENTE_MS = 10_000L

        /** Lo que se espera antes de repetir una petición que la fuente frenó con un 429. */
        const val ESPERA_TRAS_429_MS = 1_000L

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

        // «[AD+]», «[RD download]», «[TB⚡]», «[PM]»: las siglas del servicio entre corchetes, al principio de la marca.
        private val MARCA_SERVICIO = Regex("""\[(TB|RD|PM|AD)(?=[+\s⚡\]])""")

        // «AD ⚡ 4K HDR10», «TB ⚡ 1080p»: las siglas sueltas al principio del nombre (solo ahí, para no confundirlas).
        private val MARCA_SUELTA = Regex("""^\s*(TB|RD|PM|AD)(?=[+\s⚡])""")

        /** El servicio que nombra la marca de [e] (en `name` o `title`); null si no lleva ninguna conocida. */
        fun servicioDeMarca(e: Enlace): Servicio? {
            val siglas = MARCA_SERVICIO.find(listOfNotNull(e.name, e.title).joinToString("\n"))?.groupValues?.get(1)
                ?: e.name?.let { MARCA_SUELTA.find(it) }?.groupValues?.get(1)
                ?: return null
            return Servicio.entries.firstOrNull { it.siglas == siglas }
        }

        private fun JsonObject.texto(clave: String): String? =
            (this[clave] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() }
    }
}
