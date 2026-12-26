package app.balootv.cerebro.nota

// Como en la app de Android TV.

/** El premio grande que ha ganado un título, para su etiqueta en el cartel. */
enum class Premio { OSCAR, EMMY }

/**
 * Qué premio se ha ganado, según la frase de Cinemeta: «Won 4 Oscars. 42 wins & 52 nominations total». Empieza siempre por
 * lo más importante, y las nominaciones («Nominated for 7 Oscars») no cuentan. MDBList también trae una frase, pero solo
 * nombra un premio y muchas veces es un Globo de Oro: de «Breaking Bad» no dice que tenga ningún Emmy.
 */
object ReglaPremios {
    private val GANADO = Regex("\\bWon (?:an? |\\d+ )(?:Primetime |Daytime |International )?(Oscar|Emmy)s?\\b", RegexOption.IGNORE_CASE)

    fun de(texto: String?): Premio? = texto?.let(GANADO::find)?.let { if (it.groupValues[1].equals("Oscar", ignoreCase = true)) Premio.OSCAR else Premio.EMMY }
}
