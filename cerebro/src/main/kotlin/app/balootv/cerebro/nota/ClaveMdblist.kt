package app.balootv.cerebro.nota

/**
 * Dónde guarda cada app la clave de MDBList de la persona: cifrada, con el cifrado que ya usa para sus claves. No sale en
 * registros ni en los diseños guardados. [leer] da null si no hay o no se puede leer (hay que volver a escribirla).
 */
interface AlmacenClaveMdblist {
    suspend fun leer(): String?
    suspend fun guardar(clave: String)
    suspend fun quitar()
}

object TextosMdblist {
    const val WEB = "mdblist.com"
    const val NO_VALIDA = "La clave no es válida. Cópiala completa."
    const val SIN_COMPROBAR = "No se ha podido comprobar la clave. Vuelve a intentarlo."
    const val SIN_GUARDAR = "No se ha podido guardar la clave. Vuelve a intentarlo."
}

/** La clave se comprueba antes de guardarla. Como en la app de Android TV, sin su página para el móvil. */
object ClaveMdblist {
    /** Lo escrito o pegado, sin espacios; null si no puede ser una clave. */
    fun limpiar(escrito: String): String? = escrito.filterNot(Char::isWhitespace).takeIf { t -> t.length in 8..128 && t.all { it.isLetterOrDigit() || it in "-_" } }

    /**
     * Comprueba lo [escrito] con [comprobar] ([ClienteMdblist.comprobar]) y lo guarda en [almacen]; devuelve por qué no
     * vale, o null si ha quedado guardada.
     */
    suspend fun probar(escrito: String, comprobar: suspend (String) -> RespuestaMdblist, almacen: AlmacenClaveMdblist): String? {
        val clave = limpiar(escrito) ?: return TextosMdblist.NO_VALIDA
        return when (comprobar(clave)) {
            RespuestaMdblist.ClaveMala -> TextosMdblist.NO_VALIDA
            RespuestaMdblist.Fallo -> TextosMdblist.SIN_COMPROBAR
            // Sin cupo también vale: la clave es buena y mañana vuelve a haber.
            is RespuestaMdblist.Notas, is RespuestaMdblist.Agotado -> runCatching { almacen.guardar(clave) }.fold({ null }, { TextosMdblist.SIN_GUARDAR })
        }
    }
}
