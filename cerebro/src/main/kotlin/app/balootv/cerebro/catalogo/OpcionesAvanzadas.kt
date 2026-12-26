package app.balootv.cerebro.catalogo

/**
 * Los textos de las opciones del catálogo (estreno digital, lo visto y la nota de IMDb), iguales en el móvil y en
 * Windows. Viven repartidas entre Catálogo y Configuración avanzada de Ajustes.
 */
object OpcionesAvanzadas {
    const val ESTRENO = "Ocultar películas sin estreno digital"
    const val AYUDA_ESTRENO = "Solo salen las que ya se pueden ver en casa."
    const val OCULTAR_VISTOS = "Ocultar lo ya visto"
    const val AYUDA_OCULTAR_VISTOS = "Las películas vistas y las series terminadas no aparecen en Películas, Series y Anime. Buscar y Mi lista no cambian."
    const val DIFUMINAR_SIN_VER = "Difuminar los episodios sin ver"
    const val AYUDA_DIFUMINAR_SIN_VER = "Difumina la imagen de los episodios que no has visto para evitar spoilers."
}

/**
 * Ajustes › Catálogo › «Filas de Películas» y «Filas de Series»: los textos, iguales en el móvil y en Windows salvo el
 * verbo ([tactil]: «Toca» en el móvil y la tablet, «Pulsa» con ratón).
 */
object TextosFilas {
    const val PELICULAS = "Filas de Películas"
    const val SERIES = "Filas de Series"
    const val TEMATICAS = "Temáticas"
    const val SUBIR = "Subir"
    const val BAJAR = "Bajar"
    const val RESTABLECER = "Restablecer"
    const val AYUDA_RESTABLECER = "Vuelve al orden y a las filas por defecto."
    const val ULTIMA = "Tiene que quedar al menos una fila"
    const val ULTIMA_CON_TEMPORADA = "Tiene que quedar al menos una fila que no sea de temporada"
    const val RESTABLECIDAS = "Filas restablecidas"

    fun titulo(portada: Portada): String = if (portada == Portada.SERIES) SERIES else PELICULAS

    private fun verbo(tactil: Boolean) = if (tactil) "Toca" else "Pulsa"

    fun ayuda(tactil: Boolean): String =
        "Qué filas aparecen y en qué orden. ${verbo(tactil)} una fila para mostrarla u ocultarla, y los botones de su derecha para cambiarla de sitio."

    fun confirmar(tactil: Boolean): String = "${verbo(tactil)} otra vez para restablecer"

    /** Lo que se dice del grupo «Temáticas». */
    fun tematicas(tactil: Boolean): String =
        "${verbo(tactil)} para mostrar u ocultar la fila. Al mostrarla aparece también en la lista superior, donde se cambia de sitio."

    /** «1 fila», «8 filas»: las que aparecen hoy. */
    fun cuantas(n: Int): String = if (n == 1) "1 fila" else "$n filas"

    /** El aviso al tocar la fila [id] si es la última que queda; null si se puede esconder. */
    fun avisoUltima(elegidas: FilasElegidas, todas: List<Fila>, id: String, hoy: java.time.LocalDate): String? = when {
        !elegidas.esLaUltima(todas, id) -> null
        todas.any { it.temporada != null && it.toca(hoy) && elegidas.visible(it) } -> ULTIMA_CON_TEMPORADA
        else -> ULTIMA
    }
}
