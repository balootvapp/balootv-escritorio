package app.balootv.escritorio.reproductor

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * Los avisos a la cuenta (empezar, pausar, parar), de uno en uno y por orden de llegada: un «empezar» lento no llega
 * después del «pausar» que vino detrás. Corren en [ambito], fuera del ciclo de la ventana, para que cerrarla no corte
 * la subida. Si un aviso falla, los siguientes van igual.
 */
class AvisosEnOrden(ambito: CoroutineScope) {
    private val cola = Channel<Pair<suspend () -> Unit, CompletableDeferred<Unit>>>(Channel.UNLIMITED)

    init {
        ambito.launch {
            for ((aviso, hecho) in cola) {
                runCatching { aviso() }
                hecho.complete(Unit)
            }
        }
    }

    /** Pone [aviso] a la cola; lo devuelto se completa cuando ha terminado (bien o mal). */
    fun avisar(aviso: suspend () -> Unit): Deferred<Unit> {
        val hecho = CompletableDeferred<Unit>()
        cola.trySend(aviso to hecho)
        return hecho
    }
}
