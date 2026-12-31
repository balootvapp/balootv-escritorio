package app.balootv.cerebro.reproduccion

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

/** Las pistas de subtítulos del vídeo que suena ([SubtitulosDelMkv]), pidiendo a su servidor solo los trozos donde están. */
object TrozosDelVideo {

    /** Lo que se espera como mucho. */
    private const val ESPERA_MS = 15_000L

    /** Las del vídeo de [url]; null si no es un MKV, su servidor no da trozos o tarda de más. */
    suspend fun pistas(http: OkHttpClient, url: String, agente: String): List<PistaDelMkv>? = withTimeoutOrNull(ESPERA_MS) {
        withContext(Dispatchers.IO) { SubtitulosDelMkv.leer { desde, cuantos -> http.trozo(url, agente, desde, cuantos) } }
    }

    /** Las de un vídeo descargado. */
    suspend fun pistas(fichero: File): List<PistaDelMkv>? = withContext(Dispatchers.IO) {
        SubtitulosDelMkv.leer { desde, cuantos ->
            runCatching {
                RandomAccessFile(fichero, "r").use { f ->
                    val quedan = f.length() - desde
                    if (quedan <= 0) null else ByteArray(minOf(cuantos.toLong(), quedan).toInt()).also { f.seek(desde); f.readFully(it) }
                }
            }.getOrNull()
        }
    }

    /** Al cancelar la corrutina se cancela la petición: cortar el hilo no despierta una lectura de OkHttp. */
    private suspend fun OkHttpClient.trozo(url: String, agente: String, desde: Long, cuantos: Int): ByteArray? = suspendCancellableCoroutine { sigue ->
        val llamada = runCatching {
            newCall(Request.Builder().url(url).header("User-Agent", agente).header("Range", "bytes=$desde-${desde + cuantos - 1}").build())
        }.getOrNull()
        if (llamada == null) {
            sigue.resumeWith(Result.success(null))
            return@suspendCancellableCoroutine
        }
        sigue.invokeOnCancellation { llamada.cancel() }
        llamada.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = sigue.resumeWith(Result.success(null))
            override fun onResponse(call: Call, response: Response) {
                val trozo = runCatching {
                    response.use { r ->
                        // Un 200 es el vídeo entero desde el principio: no da trozos.
                        if (r.code != 206) null else r.body?.source()?.let { s ->
                            s.request(cuantos.toLong())
                            s.readByteArray(minOf(cuantos.toLong(), s.buffer.size))
                        }
                    }
                }.getOrNull()
                sigue.resumeWith(Result.success(trozo))
            }
        })
    }
}
