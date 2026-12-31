package app.balootv.cerebro.servicio

import app.balootv.cerebro.reproduccion.SondeoEnlace
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** Lo que sale de convertir el enlace de un addon en algo que el reproductor puede abrir. */
sealed interface Resolucion {
    /** [url] es la del servidor del servicio: se reproduce o se descarga tal cual. */
    data class Lista(val url: String, val bytes: Long?) : Resolucion
    /** El servicio no lo tiene aún: el addon manda su vídeo de «descargando». */
    data object NoEnCache : Resolucion
    /**
     * Cualquier otra cosa, con la causa en llano. [alcance]: de qué es el fallo; [general] si no es de este archivo,
     * así que probar otra fuente del mismo servicio no arregla nada.
     */
    data class Fallo(
        val escrito: Escrito,
        val alcance: Alcance = Alcance.ARCHIVO,
        val porAutorizar: Boolean = false,
        /** El enlace contestó, pero con algo que no es el vídeo (`SondeoEnlace`). */
        val sinVideo: Boolean = false,
    ) : Resolucion {
        constructor(causa: String, alcance: Alcance = Alcance.ARCHIVO, porAutorizar: Boolean = false, sinVideo: Boolean = false) :
            this(Escrito.fijo(causa), alcance, porAutorizar, sinVideo)

        val causa: String get() = escrito.texto
        val general: Boolean get() = alcance != Alcance.ARCHIVO
    }

    companion object {
        /** El vídeo de error de un enlace que el servicio aún no tiene listo («Failed to Download»). */
        fun noListo(servicio: String) =
            Frases.errores.aunNoListo(servicio)
    }

    /**
     * ARCHIVO: de este enlace (otra fuente puede ir). CUENTA: del servicio (clave rechazada, caducada, límite, 429):
     * con varios servicios se salta al siguiente. RED: no hay conexión; saltar no ayudaría.
     */
    enum class Alcance { ARCHIVO, CUENTA, RED }
}

/**
 * Convierte la URL de un addon con un servicio (una dirección de resolución: `…/resolve/<servicio>/…`) en la del
 * servidor de TorBox, Real-Debrid, Premiumize o AllDebrid: todos funcionan igual, el addon redirige al enlace del servicio.
 * Sigue las redirecciones a mano para reconocer los vídeos de aviso que mandan los addons cuando algo no va
 * («descargando», «fallo», «límite»). Los enlaces de los servicios caducan a las horas: [sigueVivo] lo dice y, si no,
 * se vuelve a [resolver] la URL del addon, que pide uno nuevo.
 */
class Resolutor(
    http: OkHttpClient,
    private val agente: String = "BalooTV",
    /** El nombre del servicio en uso, para los textos de fallo; cambia si el usuario cambia de servicio. */
    private val servicio: () -> String = { "TorBox" },
) {

    private val http = http.newBuilder().followRedirects(false).followSslRedirects(false).build()

    /** [nombre]: el servicio de este enlace, para los textos (con varios servicios, el del candidato). */
    suspend fun resolver(urlAddon: String, nombre: String? = null): Resolucion = withContext(Dispatchers.IO) {
        val servicio = { nombre ?: servicio() }
        var url = urlAddon
        repeat(MAX_SALTOS) {
            aviso(url, servicio())?.let { return@withContext it }
            val r = try {
                http.newCall(peticion(url)).execute()
            } catch (e: IOException) {
                return@withContext Resolucion.Fallo(Escrito { Frases.errores.fuenteNoResponde }, Resolucion.Alcance.RED)
            }
            r.use {
                when {
                    it.isRedirect -> {
                        val destino = it.header("Location")
                            ?: return@withContext Resolucion.Fallo(Escrito { Frases.errores.fuenteSinDestino })
                        url = it.request.url.resolve(destino)?.toString()
                            ?: return@withContext Resolucion.Fallo(Escrito { Frases.errores.fuenteDireccionRara })
                    }
                    it.code == 200 || it.code == 206 -> {
                        val bytes = total(it)
                        // Unos pocos KB o una página de texto no son ningún vídeo, ni el pedido ni uno de aviso.
                        val final = url
                        val sinVideo = SondeoEnlace.noEsVideo(
                            SondeoEnlace.tamanoTotal(it.code, it.header("Content-Range"), it.header("Content-Length")),
                            it.header("Content-Type"), null, listOf(urlAddon, final),
                        ) { principio(final) }
                        if (sinVideo) return@withContext Resolucion.Fallo(SondeoEnlace.ENLACES_SIN_VIDEO, sinVideo = true)
                        // Unos cientos de KB no son una película ni un episodio: es el vídeo corto de error que
                        // mandan los servicios cuando el enlace aún no está listo, con otro nombre o sin él.
                        // Una lista de reproducción por partes (HLS) pesa poco y no es un aviso.
                        if (bytes != null && bytes < MINIMO_BYTES && !esListaHls(url, it.header("Content-Type"))) return@withContext Resolucion.Fallo(Resolucion.noListo(servicio()))
                        return@withContext Resolucion.Lista(url, bytes)
                    }
                    // El bloqueo es de cada fuente, no de la cuenta: se salta a otro enlace y, si no queda ninguno,
                    // se dice lo del correo (IntentosFuente.textoFinal).
                    AutorizacionAllDebrid.enCuerpo(runCatching { it.peekBody(4096).string() }.getOrNull()) ->
                        return@withContext Resolucion.Fallo(Escrito { AutorizacionAllDebrid.TEXTO }, porAutorizar = true)
                    it.code == 401 || it.code == 403 -> return@withContext Resolucion.Fallo(Escrito { Frases.errores.noAceptaLaClave(servicio()) }, Resolucion.Alcance.CUENTA)
                    it.code == 404 || it.code == 410 -> return@withContext Resolucion.Fallo(Escrito { Frases.errores.fuenteSinArchivo })
                    it.code == 429 -> return@withContext Resolucion.Fallo(Escrito { Frases.errores.demasiadasPeticiones }, Resolucion.Alcance.CUENTA)
                    else -> return@withContext Resolucion.Fallo(Escrito { Frases.errores.fuenteRespondio(it.code) })
                }
            }
        }
        Resolucion.Fallo(Escrito { Frases.errores.demasiadasRedirecciones })
    }

    /** ¿Sigue sirviendo [urlFinal]? false si caducó (403/404/410) o no responde. */
    suspend fun sigueVivo(urlFinal: String): Boolean = withContext(Dispatchers.IO) {
        runCatching { http.newCall(peticion(urlFinal)).execute().use { it.code == 200 || it.code == 206 } }.getOrDefault(false)
    }

    // Un byte basta: lo que importa es la respuesta, no el vídeo. Muchas resoluciones no aceptan HEAD.
    private fun peticion(url: String) = Request.Builder().url(url)
        .header("User-Agent", agente)
        .header("Range", "bytes=0-0")
        .build()

    /** Los primeros bytes de [url] como texto, para ver si es una página de error; null si no se pueden leer. */
    private fun principio(url: String): String? = runCatching {
        val p = Request.Builder().url(url).header("User-Agent", agente).header("Range", "bytes=0-${SondeoEnlace.PRINCIPIO_BYTES - 1}").build()
        http.newCall(p).execute().use { r -> if (r.isSuccessful) r.peekBody(SondeoEnlace.PRINCIPIO_BYTES).string() else null }
    }.getOrNull()

    private fun total(r: okhttp3.Response): Long? =
        r.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull()
            ?: r.header("Content-Length")?.toLongOrNull()?.takeIf { r.code == 200 }

    companion object {
        private const val MAX_SALTOS = 6

        internal fun esListaHls(url: String, tipo: String?): Boolean =
            url.substringBefore('?').endsWith(".m3u8", ignoreCase = true) || tipo?.contains("mpegurl", ignoreCase = true) == true

        /** Por debajo de esto, lo que llega no es el vídeo pedido sino un aviso (los de los servicios pesan < 2 MB). */
        const val MINIMO_BYTES = 20_000_000L

        /**
         * El nombre de un vídeo de aviso fuera de `/videos/`: empieza por `failed_` o `error_` (con guion bajo o
         * normal; una película lleva puntos, `Una.Serie.S01E01.mp4`).
         */
        private val NOMBRE_AVISO = Regex("""^(failed|error)[_-][^/]*\.mp4$""")

        /**
         * Los vídeos de aviso de los addons y los servicios (`/videos/downloading_v2.mp4`, `/videos/failed_…`; en
         * algunos, `…/static/…`; en cualquier ruta, `failed_download.mp4`). null si [url] no es uno.
         */
        fun aviso(url: String, servicio: String = "TorBox"): Resolucion? {
            val ruta = url.toHttpUrlOrNull()?.encodedPath?.lowercase() ?: return null
            val nombre = ruta.substringAfterLast('/')
            val esAviso = (ruta.contains("/videos/") || ruta.contains("/static/")) && nombre.endsWith(".mp4") ||
                NOMBRE_AVISO.matches(nombre)
            if (!esAviso) return null
            val allDebrid = servicio == Servicio.ALLDEBRID.nombre
            return when {
                "download" in nombre && "fail" !in nombre -> Resolucion.NoEnCache
                // AllDebrid bloquea la clave hasta que se autoriza la fuente desde su correo (AutorizacionAllDebrid).
                // Es de cada fuente: se salta al enlace siguiente, y el correo se dice si fallan todos.
                allDebrid && "blocked" in nombre -> Resolucion.Fallo(Escrito { AutorizacionAllDebrid.TEXTO }, porAutorizar = true)
                allDebrid && "unexpected" in nombre -> Resolucion.Fallo(Escrito { AutorizacionAllDebrid.TEXTO_ARCHIVO })
                "limit" in nombre -> Resolucion.Fallo(Escrito { Frases.errores.limiteDeDescargas(servicio) }, Resolucion.Alcance.CUENTA)
                "access" in nombre || "unauthorized" in nombre || "expired" in nombre -> Resolucion.Fallo(Escrito { Frases.errores.noAceptaLaClave(servicio) }, Resolucion.Alcance.CUENTA)
                "infringement" in nombre -> Resolucion.Fallo(Escrito { Frases.errores.archivoRetirado(servicio) })
                "too_big" in nombre || "too-big" in nombre -> Resolucion.Fallo(Escrito { Frases.errores.archivoGrande(servicio) })
                "fail" in nombre && "download" in nombre -> Resolucion.Fallo(Escrito { Resolucion.noListo(servicio) })
                else -> Resolucion.Fallo(Escrito { Frases.errores.sinPreparar(servicio) })
            }
        }
    }
}
