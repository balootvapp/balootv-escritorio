package app.balootv.cerebro.textos.ingles

import app.balootv.cerebro.textos.FrasesLegales

open class FrasesLegalesIngles : FrasesLegales() {
    override val licencia: String get() = "BalooTV is based on NuvioTV (GPL-3.0)."
    override val letrasCarteles: String get() = "Poster fonts: Inter (rsms.me/inter) and Oswald (The Oswald Project Authors), under the SIL Open Font License 1.1."
    override val tmdb: String get() = "This product uses the TMDB API but is not endorsed or certified by TMDB."
    override val trakt: String get() = traktEnIngles
    override val simkl: String get() = "With SIMKL connected, what you’ve watched and your list come from SIMKL (simkl.com), which doesn’t endorse or certify BalooTV."
    override val anilist: String get() = "The Anime rows come from AniList (anilist.co), which doesn’t endorse or certify BalooTV."
    override val mdblist: String get() = "The Rotten Tomatoes, Metacritic, Trakt, and Letterboxd ratings on the posters are MDBList data (mdblist.com) and are requested with each person’s key. The sites’ names and logos belong to their owners. None of them endorses or certifies BalooTV."
    override val introdb: String get() = "Intro and credits skips come from IntroDB (introdb.app), which doesn’t endorse or certify BalooTV."
    override val aniskip: String get() = "For anime, skips come from AniSkip (aniskip.com), with episode matches from ARM (arm.haglund.dev) and AniList. None of them endorses or certifies BalooTV."
    override val theintrodb: String get() = "When neither has an anime episode, BalooTV asks TheIntroDB (theintrodb.org), which doesn’t endorse or certify BalooTV either."
    override val cinemeta: String get() = "The IMDb rating and the TV show episodes come through Cinemeta, Stremio’s public catalog (stremio.com), which doesn’t endorse or certify BalooTV."
    override val opensubtitles: String get() = "The included subtitle source is OpenSubtitles (opensubtitles.com), through Stremio’s public service. Neither endorses or certifies BalooTV."
}
