package app.balootv.cerebro.reproduccion

import kotlin.math.abs

/**
 * Si de un vídeo abierto se ha visto algo de verdad. Abrir el reproductor y salir antes de que se vea nada no debe
 * contar a la cuenta (Trakt o SIMKL) ni un «empezar» ni una pausa: el punto sería el mismo, pero con la fecha de
 * ahora, y el título saldría como recién visto en todos los aparatos. Cuenta cuando el punto se ha movido
 * [MINIMO_MS] desde donde arrancó, viendo o saltando a mano.
 */
class VistoDeVerdad {
    private var desde: Long? = null
    private var porAvisar = false

    /** Ya se ha visto algo: las pausas y el punto al salir se cuentan. */
    var cuenta = false
        private set

    /**
     * El vídeo ya está listo en [posicionMs]. Con [sigue] es el mismo título con otro enlace: lo que ya contaba sigue
     * contando y solo queda avisar otra vez del «empezar».
     */
    fun arrancar(posicionMs: Long, sigue: Boolean = false) {
        desde = posicionMs
        cuenta = sigue && cuenta
        porAvisar = cuenta
    }

    /** true una sola vez por arranque, cuando empieza a contar: es el momento de avisar del «empezar». */
    fun mirar(posicionMs: Long): Boolean {
        val d = desde ?: return false
        if (!cuenta && abs(posicionMs - d) >= MINIMO_MS) {
            cuenta = true
            porAvisar = true
        }
        return porAvisar.also { porAvisar = false }
    }

    companion object {
        const val MINIMO_MS = 5_000L
    }
}
