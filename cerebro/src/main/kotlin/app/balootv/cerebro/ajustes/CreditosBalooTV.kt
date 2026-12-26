package app.balootv.cerebro.ajustes

/**
 * «Créditos y licencias», iguales en el móvil, la tablet y Windows. Las frases de TMDB y Trakt son las
 * literales que piden; no se retocan. AniList, SIMKL y MDBList, con la misma frase que la tele; los demás servicios a los que
 * se conecta la app, con la suya. Lo mismo dicen `LEGAL.md` y `NOTICE.md` (los del móvil y los de Windows).
 */
object CreditosBalooTV {
    /** La misma que la tele (`about_gpl_attribution`). */
    const val LICENCIA = "BalooTV se basa en NuvioTV (GPL-3.0)."

    /** Las letras de los carteles con estilo, las mismas que en la tele. */
    const val LETRAS_CARTELES = "Letras de los carteles: Inter (rsms.me/inter) y Oswald (The Oswald Project Authors), con licencia SIL Open Font License 1.1."

    /** TMDB pide su aviso en la app que usa su API; Trakt, el suyo (en inglés, la frase exacta). */
    val CREDITOS = listOf(
        "Este producto usa la API de TMDB, pero no está respaldado ni certificado por TMDB.",
        "BalooTV usa Trakt, pero no está avalada ni certificada por Trakt.",
        "BalooTV uses Trakt but is not endorsed or certified by Trakt.",
        "Con SIMKL vinculado, lo visto y tu lista vienen de SIMKL (simkl.com), que no respalda ni certifica BalooTV.",
"Las filas de Anime salen de AniList (anilist.co), que no respalda ni certifica BalooTV.",
        "Las notas de Rotten Tomatoes, Metacritic, Trakt y Letterboxd en los carteles son datos de MDBList (mdblist.com) y se piden con la clave de cada persona. Los nombres y logotipos de las webs son de sus dueños. Ninguna respalda ni certifica BalooTV.",
        "Los saltos de intro y de créditos salen de IntroDB (introdb.app), que no respalda ni certifica BalooTV.",
        "En el anime, los saltos salen de AniSkip (aniskip.com), con las correspondencias de episodios de ARM (arm.haglund.dev) y AniList; ninguno respalda ni certifica BalooTV.",
        "La nota de IMDb y los episodios de las series llegan por Cinemeta, el catálogo público de Stremio (stremio.com), que no respalda ni certifica BalooTV.",
        "La fuente de subtítulos que viene de serie es OpenSubtitles (opensubtitles.com), por el servicio público de Stremio; ninguno respalda ni certifica BalooTV.",
        LETRAS_CARTELES,
    )
}
