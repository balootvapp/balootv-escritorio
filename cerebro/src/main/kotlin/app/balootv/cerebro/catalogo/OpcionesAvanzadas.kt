package app.balootv.cerebro.catalogo

import app.balootv.cerebro.textos.Frases

/**
 * Los textos de las opciones del catálogo (estreno digital, lo visto y la nota de IMDb), iguales en el móvil y en
 * Windows. Viven repartidas entre Catálogo y Configuración avanzada de Ajustes.
 */
object OpcionesAvanzadas {
    val ESTRENO: String get() = Frases.ajustes.ocultarSinEstreno
    val AYUDA_ESTRENO: String get() = Frases.ajustes.soloLasDeCasa
    val OCULTAR_VISTOS: String get() = Frases.ajustes.ocultarLoVisto
    val AYUDA_OCULTAR_VISTOS: String get() = Frases.ajustes.ocultarVistos
    val DIFUMINAR_SIN_VER: String get() = Frases.ajustes.difuminarEpisodios
    val AYUDA_DIFUMINAR_SIN_VER: String get() = Frases.ajustes.difuminarSinVer
}

/**
 * Ajustes › Catálogo › «Filas de Películas» y «Filas de Series»: los textos, iguales en el móvil y en Windows salvo el
 * verbo ([tactil]: «Toca» en el móvil y la tablet, «Pulsa» con ratón).
 */
object TextosFilas {
    val PELICULAS: String get() = Frases.ajustes.filasDePeliculas
    val SERIES: String get() = Frases.ajustes.filasDeSeries
    val TEMATICAS: String get() = Frases.ajustes.tematicas
    val SUBIR: String get() = Frases.ajustes.subir
    val BAJAR: String get() = Frases.ajustes.bajar
    val RESTABLECER: String get() = Frases.ajustes.restablecer
    val AYUDA_RESTABLECER: String get() = Frases.ajustes.restablecerFilas
    val ULTIMA: String get() = Frases.ajustes.ultimaFila
    val ULTIMA_CON_TEMPORADA: String get() = Frases.ajustes.ultimaConTemporada
    val RESTABLECIDAS: String get() = Frases.ajustes.filasRestablecidas

    fun titulo(portada: Portada): String = if (portada == Portada.SERIES) SERIES else PELICULAS

    fun ayuda(tactil: Boolean): String =
        Frases.ajustes.ayudaFilas(tactil)

    fun confirmar(tactil: Boolean): String = Frases.ajustes.otraVezParaRestablecer(tactil)

    /** Lo que se dice del grupo «Temáticas». */
    fun tematicas(tactil: Boolean): String =
        Frases.ajustes.ayudaTematicas(tactil)

    /** «1 fila», «8 filas»: las que aparecen hoy. */
    fun cuantas(n: Int): String = Frases.ajustes.filas(n)

    /** El aviso al tocar la fila [id] si es la última que queda; null si se puede esconder. */
    fun avisoUltima(elegidas: FilasElegidas, todas: List<Fila>, id: String, hoy: java.time.LocalDate): String? = when {
        !elegidas.esLaUltima(todas, id) -> null
        todas.any { it.temporada != null && it.toca(hoy) && elegidas.visible(it) } -> ULTIMA_CON_TEMPORADA
        else -> ULTIMA
    }
}
