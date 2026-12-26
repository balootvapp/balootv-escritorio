package app.balootv.cerebro.nota

import java.util.Locale
import kotlin.math.roundToInt

/**
 * Las webs con nota de los carteles, en el orden en que salen. Las notas van siempre de 0 a 100 y cada una se escribe
 * en su escala. [conClave]: llega por MDBList, con la clave de la persona. [color]: el de su anillo. Como en la app de Android TV.
 */
enum class WebNota(val nombre: String, val conClave: Boolean, val color: Int, internal val letra: String) {
    IMDB("IMDb", false, 0xFFF5C518.toInt(), "i"),
    TOMATOES("Rotten Tomatoes", true, 0xFFFA320A.toInt(), "r"),
    TMDB("TMDB", false, 0xFF01B4E4.toInt(), "t"),
    METACRITIC("Metacritic", true, 0xFF66CC33.toInt(), "m"),
    TRAKT("Trakt", true, 0xFFED1C24.toInt(), "k"),
    LETTERBOXD("Letterboxd", true, 0xFF00E054.toInt(), "l");

    /** La nota [puntos] (de 0 a 100) como la escribe esta web, o sobre 10. */
    fun texto(puntos: Float, sobre10: Boolean): String = when {
        sobre10 -> decimal(puntos / 10)
        this == TOMATOES || this == TRAKT -> "${puntos.roundToInt()}%"
        this == METACRITIC -> "${puntos.roundToInt()}"
        this == LETTERBOXD -> decimal(puntos / 20)
        else -> decimal(puntos / 10)
    }

    companion object {
        fun decimal(n: Float): String = String.format(Locale.forLanguageTag("es-ES"), "%.1f", n)
    }
}
