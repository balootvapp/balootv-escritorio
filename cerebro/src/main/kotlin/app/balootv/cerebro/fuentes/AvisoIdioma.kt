package app.balootv.cerebro.fuentes

/**
 * El aviso del reproductor cuando la fuente que eligió la app resulta no traer castellano al leer sus pistas y no queda
 * otra segura a la que saltar: sigue sonando, pero se dice, con «Cambiar enlace» a mano. Lo comparten el
 * móvil y Windows.
 */
object AvisoIdioma {

    /** null si [comprobado] es castellano (no hay nada que avisar). */
    fun texto(comprobado: Comprobado): String? = when (comprobado) {
        Comprobado.LATINO -> "Este enlace está en español latino y no queda otro en castellano."
        Comprobado.SIN_ESPANOL -> "Este enlace no trae audio en castellano y no queda otro seguro."
        Comprobado.CASTELLANO, Comprobado.SPA -> null
    }
}
