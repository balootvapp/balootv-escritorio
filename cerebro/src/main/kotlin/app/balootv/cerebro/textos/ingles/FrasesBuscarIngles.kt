package app.balootv.cerebro.textos.ingles

import app.balootv.cerebro.textos.FrasesBuscar

open class FrasesBuscarIngles : FrasesBuscar() {
    override val sinBuscar: String get() = "Couldn’t search TMDB. Check your connection."
    override val vacio: String get() = "Search for a movie or a TV show to watch, download, or save."
    override fun sinResultadosPrueba(texto: String): String = "No results for “$texto”. Try the original title."
    override val peliculaOSerie: String get() = "Movie or TV show"
    override val borrarElTexto: String get() = "Clear the text"
    override val borrar: String get() = "Delete"
}
