package app.balootv.cerebro.idioma

import app.balootv.cerebro.fuentes.SelectorBalooTV
import app.balootv.cerebro.reproduccion.IdiomasDelVideo
import app.balootv.cerebro.textos.Frases
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lo que cada app guarda de Ajustes › Idioma, tal cual. Null si nunca se eligió. Un valor que falta o que esta versión no conoce se lee como
 * castellano, así que quien actualiza se queda como estaba. Las reglas son las de Android TV (`AlmacenIdioma`, d5cc04fe).
 */
data class IdiomasGuardados(
    val aplicacion: String? = null,
    val contenido: String? = null,
    /** Los contenidos con los que ya se han tenido fuentes puestas en este dispositivo. */
    val usados: Set<String> = emptySet(),
) {
    val deLaAplicacion: IdiomaAplicacion get() = IdiomaAplicacion.de(aplicacion)
    val delContenido: IdiomaContenido get() = IdiomaContenido.de(contenido)

    /** De dónde salen los datos con lo elegido. */
    val region: RegionContenido get() = RegionContenido.de(delContenido, deLaAplicacion)

    fun con(i: IdiomaAplicacion): IdiomasGuardados = copy(aplicacion = i.name)

    /** Con otro contenido. El que se deja cuenta como usado solo si había fuentes, porque sin ellas no se ha visto nada en ese idioma. */
    fun con(c: IdiomaContenido, conFuentes: Boolean): IdiomasGuardados =
        copy(contenido = c.name, usados = if (conFuentes) usados + delContenido.name else usados)

    /**
     * Recién elegido el contenido, si las fuentes puestas pueden no tener ese audio. Es así solo al pasar a un doblaje que no se había usado
     * con fuentes, porque se añadieron para otro. La versión original no depende de ellas, y al volver ya se sabe lo que hay.
     */
    fun puedeFaltarElAudio(conFuentes: Boolean): Boolean =
        conFuentes && delContenido != IdiomaContenido.VERSION_ORIGINAL && delContenido.name !in usados

    /**
     * El contenido que se señala en los primeros pasos, el elegido. Sin nada elegido y con la app [nueva], el que va con el de la aplicación
     * (en inglés, la versión original). Al repetirlos es el castellano, que es como se está viendo.
     */
    fun contenidoSenalado(nueva: Boolean): IdiomaContenido = when {
        contenido != null || !nueva -> delContenido
        else -> when (deLaAplicacion) {
            IdiomaAplicacion.CASTELLANO -> IdiomaContenido.CASTELLANO
            IdiomaAplicacion.LATINO -> IdiomaContenido.LATINO
            IdiomaAplicacion.INGLES -> IdiomaContenido.VERSION_ORIGINAL
        }
    }
}

/**
 * Los dos idiomas con los que va la app ahora. La app los pone al arrancar, antes de pintar nada, y cada vez que cambian en Ajustes. Lo que ya
 * está empezado (un vídeo abierto, una descarga) lleva los suyos y no mira aquí.
 */
object IdiomasEnUso {
    private val puestos = MutableStateFlow(IdiomasDelVideo(IdiomaContenido.CASTELLANO, IdiomaAplicacion.CASTELLANO))
    val flujo: StateFlow<IdiomasDelVideo> = puestos.asStateFlow()
    val actual: IdiomasDelVideo get() = puestos.value

    /** La región va la última, porque en cuanto cambia las pantallas abiertas vuelven a pedir lo suyo y tienen que encontrar ya lo demás. */
    @Synchronized
    fun poner(contenido: IdiomaContenido, aplicacion: IdiomaAplicacion) {
        val nuevos = IdiomasDelVideo(contenido, aplicacion)
        if (nuevos != puestos.value) SelectorBalooTV.limpiarMemoria()
        puestos.value = nuevos
        Frases.fijar(aplicacion)
        RegionEnUso.fijar(contenido, aplicacion)
    }

    fun poner(guardados: IdiomasGuardados) = poner(guardados.delContenido, guardados.deLaAplicacion)
}
