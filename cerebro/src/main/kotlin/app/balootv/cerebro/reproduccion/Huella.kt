package app.balootv.cerebro.reproduccion

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * La huella de OpenSubtitles de un vídeo (la que mandan los reproductores para pedir los subtítulos de esa copia): el
 * tamaño más la suma, en bloques de 8 bytes little-endian, de los primeros y los últimos 64 KiB, en 16 cifras
 * hexadecimales. Con ella el proveedor marca los subtítulos que casan con la copia (regla común, punto 5).
 */
object HuellaOpenSubtitles {
    const val TROZO = 65536

    fun calcular(tamano: Long, principio: ByteArray, final: ByteArray): String? {
        if (tamano < TROZO || principio.size < TROZO || final.size < TROZO) return null
        var suma = tamano
        suma += sumar(principio)
        suma += sumar(final)
        return "%016x".format(suma)
    }

    private fun sumar(b: ByteArray): Long {
        var s = 0L
        for (i in 0 until TROZO step 8) {
            var v = 0L
            for (j in 7 downTo 0) v = (v shl 8) or (b[i + j].toLong() and 0xff)
            s += v
        }
        return s
    }

    /**
     * La huella de un vídeo por la red, con dos peticiones de rango (64 KiB cada una). Null si el servidor no da rangos,
     * no se sabe el tamaño o falla algo: se pregunta entonces sin huella.
     */
    suspend fun deUrl(http: OkHttpClient, url: String, tamano: Long?): Pair<String, Long>? = withContext(Dispatchers.IO) {
        runCatching {
            val (principio, total) = rango(http, url, "bytes=0-${TROZO - 1}") ?: return@runCatching null
            val t = tamano?.takeIf { it > 0 } ?: total ?: return@runCatching null
            val (final, _) = rango(http, url, "bytes=${t - TROZO}-${t - 1}") ?: return@runCatching null
            calcular(t, principio, final)?.let { it to t }
        }.getOrNull()
    }

    private fun rango(http: OkHttpClient, url: String, rango: String): Pair<ByteArray, Long?>? =
        http.newCall(Request.Builder().url(url).header("Range", rango).build()).execute().use { r ->
            if (r.code != 206) return null
            val total = r.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull()
            val cuerpo = r.body?.byteStream()?.use { it.readNBytes(TROZO) } ?: return null
            cuerpo to total
        }
}
