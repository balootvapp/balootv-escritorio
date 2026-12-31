package app.balootv.cerebro.textos

/** Créditos y licencias. Llevan las palabras que pide cada uno. */
open class FrasesLegales {
    open val licencia: String get() = "BalooTV se basa en NuvioTV (GPL-3.0)."
    open val letrasCarteles: String get() = "Letras de los carteles: Inter (rsms.me/inter) y Oswald (The Oswald Project Authors), con licencia SIL Open Font License 1.1."
    open val tmdb: String get() = "Este producto usa la API de TMDB, pero no está respaldado ni certificado por TMDB."
    open val trakt: String get() = "BalooTV usa Trakt, pero no está avalada ni certificada por Trakt."
    /** Las palabras que pide Trakt, siempre en inglés. */
    open val traktEnIngles: String get() = "BalooTV uses Trakt but is not endorsed or certified by Trakt."
    open val simkl: String get() = "Con SIMKL vinculado, lo visto y tu lista vienen de SIMKL (simkl.com), que no respalda ni certifica BalooTV."
    open val anilist: String get() = "Las filas de Anime salen de AniList (anilist.co), que no respalda ni certifica BalooTV."
    open val mdblist: String get() = "Las notas de Rotten Tomatoes, Metacritic, Trakt y Letterboxd en los carteles son datos de MDBList (mdblist.com) y se piden con la clave de cada persona. Los nombres y logotipos de las webs son de sus dueños. Ninguna respalda ni certifica BalooTV."
    open val introdb: String get() = "Los saltos de intro y de créditos salen de IntroDB (introdb.app), que no respalda ni certifica BalooTV."
    open val aniskip: String get() = "En el anime, los saltos salen de AniSkip (aniskip.com), con las correspondencias de episodios de ARM (arm.haglund.dev) y AniList; ninguno respalda ni certifica BalooTV."
    open val theintrodb: String get() = "Si ninguna de las dos tiene un episodio de anime, se pregunta a TheIntroDB (theintrodb.org), que tampoco respalda ni certifica BalooTV."
    open val cinemeta: String get() = "La nota de IMDb y los episodios de las series llegan por Cinemeta, el catálogo público de Stremio (stremio.com), que no respalda ni certifica BalooTV."
    open val opensubtitles: String get() = "La fuente de subtítulos que viene de serie es OpenSubtitles (opensubtitles.com), por el servicio público de Stremio; ninguno respalda ni certifica BalooTV."
}
