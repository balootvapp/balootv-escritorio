package app.balootv.cerebro.reproduccion

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

/**
 * Un retraso puesto a mano. [subtitulo]: para cuáles ([RetrasosDeSubtitulos.clave]). [copia]: el fichero que sonaba; null, no se sabe.
 * [correccion]: la que ya llevaban al ponerlo ([Acompasador]); null, ninguna.
 */
@Serializable
data class RetrasoPuesto(val ms: Long, val subtitulo: String, val copia: String? = null, val correccion: CorreccionSubtitulos? = null)

/**
 * Los retrasos puestos a mano, por película o episodio. Cada uno es de unos subtítulos y de una copia, porque lo que arregla unos
 * desajusta los demás. Como en Android TV (`RetrasosDeVideo.kt`, 8f651319). Se guardan en un fichero de [carpeta]; sin ella, solo
 * valen mientras dure el reproductor.
 */
class RetrasosDeSubtitulos(carpeta: File? = null) {
    private val fichero = carpeta?.let { File(it, "retrasos-subtitulos.json") }
    private val json = Json { ignoreUnknownKeys = true }

    /** Lo último que se ha tocado, al final. */
    private val todos: LinkedHashMap<String, List<RetrasoPuesto>> by lazy {
        LinkedHashMap(runCatching { fichero?.takeIf { it.isFile }?.let { json.decodeFromString<Map<String, List<RetrasoPuesto>>>(it.readText()) } }.getOrNull().orEmpty())
    }

    /** El de esos [subtitulos] ([clave]) en esa [copia]. [video], la clave de lo que se ve. */
    @Synchronized
    fun de(video: String, subtitulos: String, copia: String?): RetrasoPuesto? =
        todos[video]?.lastOrNull { it.subtitulo == subtitulos && mismaCopia(it.copia, copia) }

    /** Lo que se acaba de poner a mano. Con 0, no queda ninguno. */
    @Synchronized
    fun poner(video: String, puesto: RetrasoPuesto) {
        val otros = todos.remove(video).orEmpty().filterNot { it.subtitulo == puesto.subtitulo && mismaCopia(it.copia, puesto.copia) }
        val quedan = (if (puesto.ms == 0L) otros else otros + puesto).takeLast(MAXIMO)
        if (quedan.isNotEmpty()) todos[video] = quedan
        while (todos.size > MAXIMO_VIDEOS) todos.remove(todos.keys.first())
        val f = fichero ?: return
        runCatching {
            f.parentFile?.mkdirs()
            f.writeText(json.encodeToString<Map<String, List<RetrasoPuesto>>>(todos))
        }
    }

    private fun mismaCopia(una: String?, otra: String?) = una == null || otra == null || una.equals(otra, ignoreCase = true)

    companion object {
        private const val MAXIMO = 20
        private const val MAXIMO_VIDEOS = 200

        /** Los que van dentro del vídeo. */
        const val DENTRO = "dentro"

        /** De cuáles es el retraso; null, los de dentro. Una dirección puede llevar una clave: de ella solo se guarda la huella. */
        fun clave(externo: SubtituloExterno?): String =
            externo?.let { e -> listOf(e.fuente.orEmpty(), e.idioma, e.id).joinToString("|") { if ("://" in it) huella(it) else it } } ?: DENTRO

        private fun huella(t: String) =
            MessageDigest.getInstance("SHA-256").digest(t.toByteArray()).take(8).joinToString("") { "%02x".format(it) }
    }
}
