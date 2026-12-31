package app.balootv.cerebro.reproduccion

import app.balootv.cerebro.idioma.IdiomaPista
import java.text.Normalizer

/** El enlace que suena: el nombre de su [fichero] y todo el [texto] que da de él su fuente, que es donde a veces dice de dónde sale. */
data class CopiaQueSuena(val fichero: String?, val texto: String?)

/** De dónde sale un vídeo: cada origen empieza y corta a su manera. */
enum class OrigenDeVideo { DISCO, DVD, WEB, TELE, CINE }

/**
 * Sin una pista del propio vídeo ([RelojesDelVideo]), qué subtítulos en inglés sirven de reloj para medir si otros van a compás con la copia que suena ([AlineacionSubtitulos]). Es el
 * de Android TV (`RelojesSubtitulos.kt`, 4435d87e).
 */
object RelojesSubtitulos {

    /** Los relojes que se bajan como mucho. */
    const val MAXIMO = 2

    /** Con menos líneas son unos forzados, y no dicen cuándo se habla. */
    const val LINEAS = 100

    private val DE_CINE = Regex("""\b(?:telesync|telecine|hd ?(?:ts|tc|cam)|cam ?rip|ts ?rip|pre ?dvd(?: ?rip)?|pdvd)\b""")
    private val DE_DISCO = Regex("""\b(?:blu ?ray|bd ?rip|br ?rip|bd ?remux|remux|hd ?dvd)\b""")
    private val DE_DVD = Regex("""\bdvd(?: ?rip| ?[59])?\b""")
    private val DE_WEB = Regex("""\b(?:web ?dl|web ?rip|web ?hd)\b""")
    private val DE_TELE = Regex("""\b(?:hdtv|pdtv|tv ?rip|dsr)\b""")

    // Tan cortas que en un título dicen otra cosa: solo valen tras el año, el episodio o la resolución.
    private val CORTA_DE_CINE = Regex("""\b(?:cam|ts|tc)\b""")
    private val CORTA_DE_WEB = Regex("""\b(?:web|amzn|nf|dsnp|hmax|atvp)\b""")
    private val TRAS_EL_TITULO = Regex("""\b(?:(?:19|20)\d\d|s\d{1,2} ?e\d{1,3}|\d{3,4}p|4k)\b(.*)$""")

    private val EXTENSION = Regex("""\.(?:mkv|mp4|avi|m4v|webm|ts|srt|vtt)$""")
    private val GRUPO = Regex("""-([a-z0-9]+)$""")

    /** El origen que dice un nombre de publicación o de fichero; null si no lo dice. */
    fun origen(nombre: String?): OrigenDeVideo? {
        val t = plano(limpio(nombre ?: return null))
        return when {
            DE_CINE.containsMatchIn(t) -> OrigenDeVideo.CINE
            DE_DISCO.containsMatchIn(t) -> OrigenDeVideo.DISCO
            DE_WEB.containsMatchIn(t) -> OrigenDeVideo.WEB
            DE_DVD.containsMatchIn(t) -> OrigenDeVideo.DVD
            DE_TELE.containsMatchIn(t) -> OrigenDeVideo.TELE
            else -> {
                // Un formato a secas no trae título con el que confundirse.
                val cola = if (' ' !in t) t else TRAS_EL_TITULO.find(t)?.groupValues?.get(1).orEmpty()
                when {
                    CORTA_DE_CINE.containsMatchIn(cola) -> OrigenDeVideo.CINE
                    CORTA_DE_WEB.containsMatchIn(cola) -> OrigenDeVideo.WEB
                    else -> null
                }
            }
        }
    }

    /**
     * De los de fuera, los que sirven de reloj, del mejor al peor: los de la misma copia y luego los hechos para un vídeo del mismo
     * origen. Si no se sabe el origen de la copia, solo los primeros: con un reloj de otro montaje se descolocarían los buenos.
     */
    fun escoger(externos: List<SubtituloExterno>, copia: CopiaQueSuena): List<SubtituloExterno> {
        val suyo = origen(copia.fichero) ?: origen(copia.texto)
        return externos
            .filter { IdiomaPista.grupo(it.idioma) == "en" && !SubtitulosPorContenido.automaticaSinLeer(it) && !SubtitulosAMano.esForzadoDeFuera(it) }
            .distinctBy { it.url }
            .filter { it.casaCopia || suyo != null && origen(it.publicacion) == suyo }
            .sortedByDescending { it.casaCopia }
    }

    /** De qué publicación son. Dos de la misma llevan el mismo montaje, así que uno no contrasta al otro. */
    fun publicacion(s: SubtituloExterno): String {
        val nombre = limpio(s.publicacion.orEmpty())
        return GRUPO.find(nombre)?.groupValues?.get(1) ?: plano(nombre)
    }

    private fun limpio(nombre: String) = normal(nombre.trim()).replace(EXTENSION, "")

    private fun plano(t: String) = t.replace(Regex("[^a-z0-9]+"), " ").trim()

    private fun normal(t: String) = Normalizer.normalize(t.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
}
