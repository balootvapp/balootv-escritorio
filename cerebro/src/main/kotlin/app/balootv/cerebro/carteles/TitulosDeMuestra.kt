package app.balootv.cerebro.carteles

import app.balootv.cerebro.catalogo.TipoFila
import app.balootv.cerebro.nota.Premio

/** Un título de la muestra: de qué tipo es, su id de TMDB y, si lo ha ganado de verdad, su premio. Lo demás se pide a TMDB. */
data class TituloDeMuestra(val tipo: TipoFila, val tmdb: Int, val premio: Premio? = null) {
    val id: String get() = "tmdb:$tmdb"
}

/**
 * Los títulos con que se muestran los carteles en Ajustes › Catálogo › Carteles y en su Inicio de ejemplo: reales, siempre
 * los mismos y en el mismo orden. Aquí no va ninguna imagen ni ningún nombre de fichero; sus datos y sus carteles llegan de
 * TMDB como los de cualquier título; cada app los pide con su cliente y los guarda. Como en la app de Android TV.
 */
object TitulosDeMuestra {
    /** Sube al cambiar la lista: lo guardado de otra versión no vale. */
    const val VERSION = 1

    private fun p(tmdb: Int, premio: Premio? = null) = TituloDeMuestra(TipoFila.PELICULA, tmdb, premio)
    private fun s(tmdb: Int, premio: Premio? = null) = TituloDeMuestra(TipoFila.SERIE, tmdb, premio)

    /** «Seguir viendo»: una película a medias, una serie a medias y un episodio siguiente. */
    val SEGUIR = listOf(
        p(438631), // Dune
        s(136315), // The Bear
        s(95396), // Separación
    )

    /**
     * «Para ti». Los [DEL_CARTEL] primeros son los del cartel grande: entre ellos hay una película, una serie, un género corto,
     * uno largo que se abrevia y una ganadora del Óscar.
     */
    val PARA_TI = listOf(
        p(872585, Premio.OSCAR), // Oppenheimer
        s(1396), // Breaking Bad
        p(335984), // Blade Runner 2049
        p(157336), // Interstellar
        s(66732), // Stranger Things
        p(354912), // Coco
        p(27205), // Origen
        s(94605), // Arcane
    )

    /** «Lo más visto de la semana». */
    val MAS_VISTO = listOf(
        s(100088), // The Last of Us
        s(71446), // La casa de papel
        p(76341), // Mad Max: Furia en la carretera
        s(76331), // Succession
        p(324857), // Spider-Man: Un nuevo universo
        p(150540), // Del revés
        s(82856), // The Mandalorian
        p(105), // Regreso al futuro
    )

    /** «Imprescindibles», con el premio de las que lo han ganado. */
    val IMPRESCINDIBLES = listOf(
        p(496243, Premio.OSCAR), // Parásitos
        s(1399, Premio.EMMY), // Juego de tronos
        p(122, Premio.OSCAR), // El Señor de los Anillos: El retorno del Rey
        s(87108, Premio.EMMY), // Chernobyl
        p(129, Premio.OSCAR), // El viaje de Chihiro
        p(98, Premio.OSCAR), // Gladiator
        p(155, Premio.OSCAR), // El caballero oscuro
        p(313369, Premio.OSCAR), // La La Land
    )

    const val DEL_CARTEL = 5

    /** Todos, en el orden en que se piden: primero los del cartel grande. */
    val TODOS: List<TituloDeMuestra> = PARA_TI + SEGUIR + MAS_VISTO + IMPRESCINDIBLES
}
