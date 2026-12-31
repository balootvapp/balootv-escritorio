package app.balootv.cerebro.ajustes

import app.balootv.cerebro.textos.Frases

/**
 * «Créditos y licencias», iguales en el móvil, la tablet y Windows. Las frases de TMDB y Trakt son las
 * literales que piden; no se retocan. AniList, SIMKL y MDBList, con la misma frase que la tele; los demás servicios a los que
 * se conecta la app, con la suya. Lo mismo dicen `LEGAL.md` y `NOTICE.md` (los del móvil y los de Windows).
 */
object CreditosBalooTV {
    /** La misma que la tele (`about_gpl_attribution`). */
    val LICENCIA: String get() = Frases.legales.licencia

    /** Las letras de los carteles con estilo, las mismas que en la tele. */
    val LETRAS_CARTELES: String get() = Frases.legales.letrasCarteles

    /** TMDB pide su aviso en la app que usa su API; Trakt, el suyo (en inglés, la frase exacta). */
    val CREDITOS: List<String> get() = with(Frases.legales) {
        // El de Trakt va también en inglés, con las palabras que pide; con la aplicación en inglés sale una sola vez.
        listOf(tmdb, trakt, traktEnIngles, simkl, anilist, mdblist, introdb, aniskip, theintrodb, cinemeta, opensubtitles, letrasCarteles).distinct()
    }
}
