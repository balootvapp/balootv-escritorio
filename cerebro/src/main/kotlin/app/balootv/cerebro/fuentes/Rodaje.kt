package app.balootv.cerebro.fuentes

import app.balootv.cerebro.idioma.IdiomaPista

/**
 * En qué idiomas se rodó una obra de España que mezcla varios, para la versión original. TMDB da un solo idioma original, y con «As
 * bestas» es el francés, aunque se habla en gallego y en español. Los ficheros rotulan esa mezcla como «spa», y mirando
 * solo el idioma original se daba por un doblaje.
 */
object Rodaje {

    private val DE_ESPANA = setOf("gl", "ca", "eu")

    /**
     * Los del rodaje, separados por comas y el principal delante, o null si basta con el [original] de TMDB. [hablados] y [paises], los
     * que da de la obra. [tituloDeEspana]: null si no hay traducción de España y vacío si TMDB la tiene sin título, que es que no cambia.
     *
     * - Rodada en gallego, catalán o euskera, el español cuenta si también se habla, o si no se sabe qué se habla. Si no, es un doblaje.
     * - Con otro idioma original no se le cree si la obra es de España, se habla en español y en una de esas lenguas, y en España lleva
     *   su título original. El inglés sí se cree, porque en España se rueda en inglés y ahí el español sería el doblaje.
     */
    fun de(original: String?, hablados: List<String>, paises: List<String>, tituloDeEspana: String?, tituloOriginal: String?): String? {
        val suyo = IdiomaPista.grupo(original) ?: return null
        val seHabla = hablados.mapNotNull(IdiomaPista::grupo)
        val espanol = "es" in seHabla
        if (suyo in DE_ESPANA) return if (espanol || seHabla.isEmpty()) "$suyo,es" else null
        if (suyo == "es" || suyo == "en" || !espanol || "ES" !in paises) return null
        val mismoTitulo = tituloDeEspana != null &&
            (tituloDeEspana.isBlank() || comoPalabras(tituloDeEspana) == comoPalabras(tituloOriginal.orEmpty()))
        return seHabla.firstOrNull { it in DE_ESPANA }?.takeIf { mismoTitulo }?.let { "$it,es" }
    }
}
