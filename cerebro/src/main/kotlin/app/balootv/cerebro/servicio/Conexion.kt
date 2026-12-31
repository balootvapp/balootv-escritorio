package app.balootv.cerebro.servicio

import app.balootv.cerebro.addons.PlantillaFuente
import app.balootv.cerebro.textos.Frases

/**
 * Lo que falta para poder reproducir o descargar algo que no está bajado (móvil y Windows). Lo que dice se pide cada vez,
 * porque el idioma puede cambiar con la aplicación abierta.
 */
enum class Falta {
    CLAVE, FUENTES, LAS_DOS, OTRO_SERVICIO;

    val titulo: String get() = when (this) {
        CLAVE -> Frases.fuentes.faltaClave
        FUENTES -> Frases.fuentes.faltanFuentes
        LAS_DOS -> Frases.fuentes.faltanLasDos
        OTRO_SERVICIO -> Frases.fuentes.deOtroServicio
    }
    val texto: String get() = when (this) {
        CLAVE -> Frases.fuentes.faltaClaveTexto
        FUENTES -> Frases.fuentes.faltanFuentesTexto
        LAS_DOS -> Frases.fuentes.faltanLasDosTexto
        OTRO_SERVICIO -> Frases.fuentes.deOtroServicioTexto
    }
}

object Conexion {
    /**
     * Null si se puede buscar: hay al menos una fuente que vale (de un servicio activo o adaptable a uno;
     * o que no necesita ninguno). Si no, qué falta. Una dirección que no es http(s) no cuenta como fuente.
     */
    fun falta(servicios: ServiciosEnUso, plantillas: List<String>): Falta? {
        val validas = plantillas.filter { PlantillaFuente.pareceDireccion(it) }
        return when {
            validas.any { p -> PlantillaFuente.pide(p) == null || servicios.orden.any { PlantillaFuente.valePara(p, it) } } -> null
            validas.isNotEmpty() -> if (servicios.vinculado) Falta.OTRO_SERVICIO else Falta.CLAVE
            servicios.vinculado -> Falta.FUENTES
            else -> Falta.LAS_DOS
        }
    }

    /** Un solo servicio (lo de antes de admitir varios). */
    fun falta(enUso: ClaveEnUso, plantillas: List<String>): Falta? = falta(ServiciosEnUso.de(enUso), plantillas)
}
