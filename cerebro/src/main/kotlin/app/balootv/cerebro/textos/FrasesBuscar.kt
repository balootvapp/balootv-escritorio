package app.balootv.cerebro.textos

/** Buscar. */
open class FrasesBuscar {
    open val sinBuscar: String get() = "No se ha podido buscar en TMDB. Comprueba la conexión."
    open val vacio: String get() = "Busca una película o una serie para verla, descargarla o apuntarla."
    open fun sinResultadosPrueba(texto: String): String = "Sin resultados para «$texto». Prueba con el título original."
    open val peliculaOSerie: String get() = "Película o serie"
    open val borrarElTexto: String get() = "Borrar el texto"
    open val borrar: String get() = "Borrar"
}
