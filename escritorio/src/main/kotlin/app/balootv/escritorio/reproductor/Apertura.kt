package app.balootv.escritorio.reproductor

/**
 * Lo que se va abriendo, con cómo deshacer cada cosa. Si algo falla por el camino se deshace todo, de lo último a lo primero, y el
 * fallo sigue su camino. Así un fallo al abrir el vídeo nunca deja escondida la ventana del programa.
 */
internal class Apertura private constructor() {
    private val deshacer = ArrayDeque<() -> Unit>()

    /** Apunta [que] para el caso de que falle algo de lo que viene. Si [que] falla, se sigue con lo demás. */
    fun siFalla(que: () -> Unit) = deshacer.addFirst(que)

    companion object {
        fun <T> intentar(abrir: Apertura.() -> T): T {
            val apertura = Apertura()
            return try {
                apertura.abrir()
            } catch (t: Throwable) {
                apertura.deshacer.forEach { runCatching(it) }
                throw t
            }
        }
    }
}
