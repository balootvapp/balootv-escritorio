package app.balootv.cerebro.fuentes

import app.balootv.cerebro.addons.FuentesUsuario
import app.balootv.cerebro.addons.NombreGuardado
import app.balootv.cerebro.reproduccion.FuenteSubtitulos
import app.balootv.cerebro.servicio.ServiciosEnUso
import app.balootv.cerebro.textos.Frases

/**
 * El nombre con el que se enseña cada fuente: el que le pone el usuario (Ajustes › Fuentes › «Cambiar nombre») o, sin
 * él, el de su manifiesto. Se guarda junto a su dirección, así que vale para todos sus servicios.
 *
 * Solo cambia lo que se enseña: por dentro la fuente se sigue conociendo por el nombre con el que llegan sus enlaces y
 * sus subtítulos, que es con el que casan los servicios, los subtítulos elegidos y los enlaces agrupados.
 * Como en la app de Android TV (`NombresPropios.kt`); aquí [mapa] sale de las direcciones
 * pegadas, porque no hay addons instalados.
 */
object NombresPropios {

    /** Lo que cabe en la fila de un enlace sin empujar los demás datos. */
    const val MAXIMO = 24

    val CAMBIAR: String get() = Frases.fuentes.cambiarNombre
    val GUARDAR: String get() = Frases.ajustes.guardar

    /** El nombre visible de cada fuente, por el nombre con el que llegan sus enlaces y sus subtítulos. Lo pone al día cada app. */
    @Volatile var actual: Map<String, String> = emptyMap()

    /** Lo escrito, sin saltos ni espacios de más y sin pasar de [MAXIMO]. Vacío: vuelve el de origen. */
    fun limpiar(escrito: String): String {
        val limpio = escrito.replace(ESPACIOS, " ").trim()
        if (limpio.length <= MAXIMO) return limpio
        // Sin partir un emoji por la mitad.
        val corte = if (limpio[MAXIMO - 1].isHighSurrogate()) MAXIMO - 1 else MAXIMO
        return limpio.take(corte).trim()
    }

    /** Lo que se guarda de lo [escrito]. Vacío si es el nombre [original], aunque ese pase de [MAXIMO]. */
    fun propio(escrito: String, original: String): String =
        if (escrito.trim() == original.trim()) "" else limpiar(escrito).takeIf { it != original.trim() }.orEmpty()

    /** Lo que dice el botón del cuadro de «Cambiar nombre»: guardar lo escrito o volver al de la fuente. */
    fun boton(escrito: String, original: String): String =
        if (propio(escrito, original).isEmpty()) Frases.fuentes.volverA(original) else GUARDAR

    /**
     * [actual] a partir de las direcciones pegadas, sus nombres guardados y las fuentes de subtítulos. Cada dirección
     * se conoce por dentro por el nombre de sus [FuentesUsuario]; si dos comparten ese nombre, manda la de más arriba.
     */
    fun mapa(
        plantillas: List<String>,
        servicios: ServiciosEnUso,
        nombres: Map<String, NombreGuardado>,
        subtitulos: List<FuenteSubtitulos> = emptyList(),
    ): Map<String, String> = buildMap {
        for (p in plantillas) {
            val n = nombres[p] ?: continue
            val visible = n.propio.ifBlank { NombreFuente.corto(n.origen) }
            if (visible.isBlank()) continue
            FuentesUsuario.para(listOf(p), servicios).forEach { putIfAbsent(it.nombre, visible) }
        }
        subtitulos.filter { it.propio.isNotBlank() }.forEach { putIfAbsent(it.nombre, it.propio) }
    }

    private val ESPACIOS = Regex("""[\s\p{Cntrl}]+""")
}
