package app.balootv.cerebro.reproduccion

/**
 * El panel abierto sobre el vídeo (en Windows «Audio y subtítulos» o «Cambiar fuente»; en el móvil, sus hojas), atado
 * al episodio en que se abrió. [episodio] es la cuenta de cambios de episodio del reproductor, no el número del
 * capítulo: al pasar al siguiente la cuenta sube y el panel se da por cerrado, porque lo que enseñaba era del anterior
 * («Cambiar fuente» se quedaba abierto y vacío).
 */
data class PanelAbierto<T : Any>(val panel: T? = null, val episodio: Int = 0) {
    /** El panel que se ve con el reproductor en [episodioActual]: ninguno si se abrió en otro episodio. */
    fun en(episodioActual: Int): T? = panel.takeIf { episodio == episodioActual }

    fun abrir(p: T, episodioActual: Int): PanelAbierto<T> = PanelAbierto(p, episodioActual)

    fun cerrar(): PanelAbierto<T> = PanelAbierto(null, episodio)

    /** La tecla o el botón de un panel: lo abre, o lo cierra si ya estaba abierto en este episodio. */
    fun alternar(p: T, episodioActual: Int): PanelAbierto<T> =
        if (en(episodioActual) == p) PanelAbierto(null, episodioActual) else abrir(p, episodioActual)
}
