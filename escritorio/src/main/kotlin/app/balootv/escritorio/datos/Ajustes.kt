package app.balootv.escritorio.datos

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import java.io.File

/** Lo que el programa recuerda de sí mismo (`ajustes.json`): si ya se vio la bienvenida y qué versión se aplazó. */
@Serializable
data class AjustesGuardados(
    val bienvenidaHecha: Boolean = false,
    val aplazadaVersion: String? = null,
    val aplazadaDesde: Long? = null,
    /** Cómo quedó la ventana al cerrar; sin nada, se abre maximizada. */
    val ventana: app.balootv.escritorio.ventana.VentanaGuardada? = null,
)

class Ajustes(carpeta: File) {
    private val f = FicheroJson(File(carpeta, "ajustes.json"), AjustesGuardados.serializer()) { AjustesGuardados() }
    private val _valor = MutableStateFlow(f.leer())
    val valor: StateFlow<AjustesGuardados> = _valor.asStateFlow()

    fun cambiar(cambio: (AjustesGuardados) -> AjustesGuardados) {
        _valor.value = f.cambiar(cambio)
    }
}
