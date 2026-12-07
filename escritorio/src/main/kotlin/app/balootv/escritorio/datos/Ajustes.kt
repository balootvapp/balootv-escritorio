package app.balootv.escritorio.datos

import app.balootv.cerebro.catalogo.OpcionesCatalogo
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
    /** El modo avanzado de Ajustes; apagado, el catálogo de siempre aunque haya opciones guardadas. */
    val modoAvanzado: Boolean = false,
    val soloEstrenoDigital: Boolean = false,
    /** Las claves de los géneros con fila (`ConfigCatalogo.generos`); null: los de siempre. */
    val generosPeliculas: Set<String>? = null,
    val generosSeries: Set<String>? = null,
) {
    /** Lo que el catálogo tiene que saber del modo avanzado. */
    fun opcionesCatalogo(): OpcionesCatalogo =
        if (!modoAvanzado) OpcionesCatalogo() else OpcionesCatalogo(soloEstrenoDigital, generosPeliculas, generosSeries)
}

class Ajustes(carpeta: File) {
    private val f = FicheroJson(File(carpeta, "ajustes.json"), AjustesGuardados.serializer()) { AjustesGuardados() }
    private val _valor = MutableStateFlow(f.leer())
    val valor: StateFlow<AjustesGuardados> = _valor.asStateFlow()

    fun cambiar(cambio: (AjustesGuardados) -> AjustesGuardados) {
        _valor.value = f.cambiar(cambio)
    }
}
