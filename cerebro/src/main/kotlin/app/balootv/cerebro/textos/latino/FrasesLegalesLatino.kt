package app.balootv.cerebro.textos.latino

import app.balootv.cerebro.textos.FrasesLegales

open class FrasesLegalesLatino : FrasesLegales() {
    override val letrasCarteles: String get() = "Letras de los pósteres: Inter (rsms.me/inter) y Oswald (The Oswald Project Authors), con licencia SIL Open Font License 1.1."
    override val mdblist: String get() = "Las calificaciones de Rotten Tomatoes, Metacritic, Trakt y Letterboxd en los pósteres son datos de MDBList (mdblist.com) y se piden con la clave de cada persona. Los nombres y logotipos de los sitios son de sus dueños. Ninguno respalda ni certifica BalooTV."
    override val cinemeta: String get() = "La calificación de IMDb y los episodios de las series llegan por Cinemeta, el catálogo público de Stremio (stremio.com), que no respalda ni certifica BalooTV."
}
