package app.balootv.cerebro.textos

/** Lo que se puede hacer con un título. */
open class FrasesAcciones {
    open fun marcarEpisodio(episodio: String): String = "Marcar episodio $episodio visto"
    open val marcarSerie: String get() = "Marcar serie entera vista"
    open val marcarSerieNoVista: String get() = "Marcar serie como no vista"
    open val quitarSerieDeLoVisto: String get() = "¿Quitar toda la serie de lo visto?"
    open val quitarSerieDeLoVistoTexto: String get() = "Se borra de tu cuenta lo visto de todos sus episodios, con sus fechas. No se puede deshacer."
    open val marcarSerieVista: String get() = "¿Marcar toda la serie como vista?"
    open val marcarSerieVistaTexto: String get() = "Se marcan vistos en tu cuenta todos sus episodios emitidos."
    open val marcar: String get() = "Marcar"
    open val anadirAMiLista: String get() = "Añadir a Mi lista"
    open val marcarComoVista: String get() = "Marcar como vista"
    open val marcarComoNoVista: String get() = "Marcar como no vista"
    open val quitarDeSeguirViendo: String get() = "Quitar de Seguir viendo"
    open val soloDeTmdb: String get() = "Solo se apuntan títulos de TMDB"
    open val marcarComoNoVisto: String get() = "Marcar como no visto"
    open val quitarDeMiLista: String get() = "Quitar de Mi lista"
    // El menú de un episodio.
    open fun opcionesDeEpisodio(episodio: String): String = "Marcar o desmarcar $episodio"
    open val marcarComoVisto: String get() = "Marcar como visto"
    open val marcarLaTemporada: String get() = "Marcar la temporada como vista"
    open val desmarcarLaTemporada: String get() = "Marcar la temporada como no vista"
    open fun marcarTemporadaVista(t: Int): String = if (t > 0) "¿Marcar la temporada $t como vista?" else "¿Marcar la temporada de especiales como vista?"
    /** Con cuenta, se escribe allí. */
    open fun seMarcanSusEpisodios(conCuenta: Boolean): String =
        if (conCuenta) "Se marcan vistos en tu cuenta todos sus episodios emitidos." else "Se marcan vistos todos sus episodios emitidos."
    open fun quitarTemporadaDeLoVisto(t: Int): String = if (t > 0) "¿Quitar la temporada $t de lo visto?" else "¿Quitar la temporada de especiales de lo visto?"
    open fun seBorraLoVistoDeLaTemporada(conCuenta: Boolean): String =
        if (conCuenta) "Se borra de tu cuenta y de aquí lo visto de todos sus episodios, con sus fechas. No se puede deshacer."
        else "Se borra lo visto de todos sus episodios, con sus fechas. No se puede deshacer."
    // Dejar de seguir una serie: que no salga en los estrenos de Inicio.
    open val dejarDeSeguir: String get() = "Dejar de seguir"
    open val volverASeguir: String get() = "Volver a seguir"
    /** Sin el nombre: Android corta los avisos a dos renglones y no se leía dónde se cambia. */
    open val yaNoLaSigues: String get() = "Ya no la sigues. Se cambia en Ajustes › Catálogo"
    open fun laSiguesOtraVez(nombre: String): String = "$nombre: la sigues otra vez"
    open val noSeHaPodidoGuardar: String get() = "No se ha podido guardar. Vuelve a intentarlo."
}
