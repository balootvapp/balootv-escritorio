package app.balootv.cerebro.fuentes

/** Cuándo dice cada enlace de qué servicio es (TorBox, AllDebrid…). */
enum class MostrarServicio(val nombre: String) {
    SI_VARIOS("Solo con varios"),
    SIEMPRE("Siempre"),
    NUNCA("Nunca");

    companion object {
        /** Lo guardado; sin nada (o un valor que ya no existe), el de serie. */
        fun de(guardado: String?): MostrarServicio = entries.firstOrNull { it.name == guardado } ?: SI_VARIOS
    }
}

/**
 * Ajustes › Fuentes › «Cómo mostrar los enlaces»: lo que se puede encender y apagar de cada fila de la lista de enlaces
 * (en el reproductor y antes de reproducir). Lo demás (calidad, tipo, tamaño, idioma, si está preparada) se ve siempre.
 * De serie, la fuente que lo trae sí, el servicio solo con varios y el nombre del archivo no.
 * Como en la app de Android TV (`VistaEnlaces.kt`).
 */
data class VistaEnlaces(
    /** Quién lo trae: el nombre de la fuente ([NombreFuente.corto]). */
    val fuente: Boolean = true,
    val servicio: MostrarServicio = MostrarServicio.SI_VARIOS,
    /** El título original del enlace, en una línea cortada. */
    val fichero: Boolean = false,
) {
    companion object {
        const val TITULO = "Cómo mostrar los enlaces"
        const val FUENTE = "Fuente"
        const val SERVICIO = "Servicio"
        const val FICHERO = "Nombre del archivo"
        const val NOTA = "La calidad, el tipo, el tamaño, el idioma y si está preparado se muestran siempre."
    }
}

/**
 * La vista en uso, al día con lo guardado (la pone cada app al arrancar y al cambiar el ajuste). Global porque la lista
 * se redacta desde varios sitios (la ficha y el reproductor) que no comparten estado.
 */
object VistaEnlacesAparato {
    @Volatile var actual: VistaEnlaces = VistaEnlaces()
}
