package app.balootv.cerebro.idioma

import java.util.Locale

/**
 * Idioma de una pista o de una ficha reducido a un grupo comparable: `eng`, `en-US` y `en` son `en`; `fre`/`fra` son
 * `fr`; `baq`/`eus` son `eu`; el chino (`zh`, `chi`, `zho`, `cmn`, `yue` y el `cn` de TMDB) es `zh`. Nulo si no dice
 * nada (`und`, vacío, `xx`…).
 */
object IdiomaPista {

    private val SIN_IDIOMA = setOf("", "und", "unknown", "mul", "zxx", "mis", "xx", "qaa", "none")

    /** ISO 639-2 bibliográficos y otros alias que `Locale` no traduce. */
    private val ALIAS = mapOf(
        "alb" to "sq", "arm" to "hy", "baq" to "eu", "bur" to "my", "chi" to "zh", "cze" to "cs", "dut" to "nl",
        "fre" to "fr", "geo" to "ka", "ger" to "de", "gre" to "el", "ice" to "is", "mac" to "mk", "mao" to "mi",
        "may" to "ms", "per" to "fa", "rum" to "ro", "slo" to "sk", "tib" to "bo", "wel" to "cy", "scc" to "sr",
        "scr" to "hr", "iw" to "he", "in" to "id", "ji" to "yi", "jw" to "jv", "mo" to "ro",
        // Chino: TMDB llama `cn` al cantonés y `zh` al mandarín; en una pista da igual, es el mismo grupo.
        "cn" to "zh", "zho" to "zh", "cmn" to "zh", "yue" to "zh", "zhs" to "zh", "zht" to "zh",
        "nb" to "no", "nn" to "no", "nob" to "no", "nno" to "no", "nor" to "no",
        "fil" to "tl", "tgl" to "tl",
    )

    /** ISO 639-2/T (tres letras) a 639-1, sacado de la tabla de Java. */
    private val TRES_LETRAS: Map<String, String> by lazy {
        Locale.getISOLanguages().mapNotNull { dos ->
            runCatching { Locale(dos).isO3Language }.getOrNull()?.takeIf { it.length == 3 }?.let { it to dos }
        }.toMap()
    }

    /**
     * Cómo se llama cada idioma en inglés, en español y en el suyo. Sin el español, que tiene sus propias reglas, ni el latín,
     * porque una pista que se llama «Latin» es español de América.
     */
    private val POR_NOMBRE: Map<String, String> by lazy {
        val nombres = HashMap<String, String>()
        for (dos in Locale.getISOLanguages()) {
            val idioma = Locale.forLanguageTag(dos)
            val g = grupo(dos)?.takeIf { it != "es" && it != "la" } ?: continue
            for (en in listOf(Locale.ENGLISH, Locale.forLanguageTag("es-ES"), idioma)) {
                val nombre = idioma.getDisplayLanguage(en).lowercase()
                if (nombre.length > 3) nombres.putIfAbsent(nombre, g)
            }
        }
        nombres
    }

    /** El grupo de una pista que no dice su código pero se llama como un idioma («French», «Portuguese (Brazil)»). */
    fun porNombre(nombre: String?): String? = nombre?.substringBefore('(')?.trim()?.lowercase()?.let(POR_NOMBRE::get)

    /** Los de una lista separada por comas, como la del rodaje («ca,es»), en su orden. Vacía si no se sabe ninguno. */
    fun grupos(codigos: String?): List<String> = codigos?.split(',')?.mapNotNull(::grupo)?.distinct().orEmpty()

    /** De una lista («ca,es»), el primero, que es el principal. */
    fun grupo(codigo: String?): String? {
        val c = codigo?.substringBefore(',')?.trim()?.lowercase()?.replace('_', '-')?.substringBefore('-').orEmpty()
        if (c in SIN_IDIOMA || !c.all { it in 'a'..'z' }) return null
        ALIAS[c]?.let { return it }
        val dos = when (c.length) {
            2 -> c
            3 -> TRES_LETRAS[c] ?: c
            else -> c
        }
        return ALIAS[dos] ?: dos
    }
}
