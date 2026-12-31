package app.balootv.escritorio.ui.cabecera

import app.balootv.escritorio.modelo.Tarjeta
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withTimeoutOrNull

/** Cuánto se trae por adelantado. Con las cantidades a cero no se trae nada, y la cabecera sigue igual de bien. */
data class CuantoPrecargar(
    /** Los siguientes en el sentido de la marcha. */
    val delante: Int = 3,
    val detras: Int = 1,
    /** Los primeros de la fila de abajo. */
    val abajo: Int = 1,
    /** Los primeros de la primera fila del Inicio, antes de bajar a ella. */
    val alAbrirInicio: Int = 2,
    /** Con el foco quieto este rato; algo más que el umbral de ráfaga de `AmortiguadorFoco`. */
    val pausaMs: Long = 200,
    val aLaVez: Int = 2,
    /** Un título que tarda más deja su turno a otro. */
    val turnoMs: Long = 5_000,
)

/** Los títulos cercanos al del foco ([indice] de [fila]), del que más falta hará al que menos. [sentido]: 1 o -1. */
fun vecinos(fila: List<Tarjeta>, indice: Int, sentido: Int, abajo: List<Tarjeta>, cuanto: CuantoPrecargar): List<Tarjeta> =
    ((1..cuanto.delante).map { fila.getOrNull(indice + it * sentido) } +
        abajo.take(cuanto.abajo) +
        (1..cuanto.detras).map { fila.getOrNull(indice - it * sentido) })
        .filterNotNull().distinctBy { it.claveTitulo }

/**
 * Trae por adelantado los logotipos de los carteles cercanos al del foco, para que al llegar a ellos ya estén. Al moverse el
 * foco se deja lo que estaba en cola; lo empezado termina. El del cartel enfocado no pasa por aquí ni espera turno
 * ([SeguimientoTitulo]). Como en la app de Android TV.
 */
class PrecargaLogos(
    private val ambito: CoroutineScope,
    private val buscador: BuscadorLogo,
    private val cuanto: CuantoPrecargar = CuantoPrecargar(),
) {
    private val turnos = Semaphore(cuanto.aLaVez)
    private var cola: Job? = null
    private var filaAnterior: String? = null
    private var indiceAnterior = 0
    private var sentido = 1

    /** El foco está en el cartel [indice] de la fila [clave]; [abajo], los carteles de la fila siguiente. */
    @Synchronized
    fun parada(clave: String, fila: List<Tarjeta>, indice: Int, abajo: List<Tarjeta>) {
        sentido = when {
            // Desde el primero solo se puede ir hacia la derecha.
            clave != filaAnterior || indice == 0 -> 1
            indice == indiceAnterior -> sentido
            else -> if (indice > indiceAnterior) 1 else -1
        }
        filaAnterior = clave
        indiceAnterior = indice
        val marcha = sentido
        encolar { vecinos(fila, indice, marcha, abajo, cuanto) }
    }

    /** El Inicio, antes de bajar a las filas: los primeros de la primera. */
    @Synchronized
    fun alAbrirInicio(fila: List<Tarjeta>) = encolar { fila.take(cuanto.alAbrirInicio) }

    /** Se sale de la pantalla: lo que está en cola ya no hace falta. */
    @Synchronized
    fun vaciar() {
        cola?.cancel()
        cola = null
    }

    private fun encolar(titulos: () -> List<Tarjeta>) {
        cola?.cancel()
        cola = ambito.launch {
            delay(cuanto.pausaMs)
            for (t in titulos()) {
                if (buscador.listo(t)) continue
                turnos.acquire()
                // Aparte de la cola: al cancelarla, lo que ya está en marcha termina.
                ambito.launch {
                    try {
                        withTimeoutOrNull(cuanto.turnoMs) { buscador.traer(t) }
                    } finally {
                        turnos.release()
                    }
                }
            }
        }
    }
}
