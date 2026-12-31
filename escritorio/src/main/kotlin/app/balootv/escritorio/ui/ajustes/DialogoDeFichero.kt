package app.balootv.escritorio.ui.ajustes

import app.balootv.cerebro.ajustes.ConfiguracionAvanzada
import java.awt.FileDialog
import java.awt.Frame
import java.awt.KeyboardFocusManager
import java.io.File

/** Pregunta por un fichero; null si se cancela. */
interface PedirFichero {
    fun guardar(nombre: String): File?
    fun abrir(): File?
}

/** Las ventanas de guardar y de abrir de Windows, que preguntan ellas antes de escribir encima de otro. */
object DialogoDeFichero : PedirFichero {
    override fun guardar(nombre: String): File? = pedir(ConfiguracionAvanzada.GUARDAR_COPIA, FileDialog.SAVE, nombre)?.let { f ->
        // Sin extensión no saldría luego al buscarla. Si con ella ya hay otro, por ese no se ha preguntado, y se deja lo escrito.
        if (f.extension.isEmpty()) File(f.path + ".json").takeUnless { it.exists() } ?: f else f
    }

    override fun abrir(): File? = pedir(ConfiguracionAvanzada.CARGAR_COPIA, FileDialog.LOAD, "*.json")

    private fun pedir(titulo: String, modo: Int, nombre: String): File? {
        val ventana = KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow as? Frame
        val dialogo = FileDialog(ventana, titulo, modo).apply { file = nombre }
        try {
            dialogo.isVisible = true
            return dialogo.files.firstOrNull()
        } finally {
            dialogo.dispose()
        }
    }
}
