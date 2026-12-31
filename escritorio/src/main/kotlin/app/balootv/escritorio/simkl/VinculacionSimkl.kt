package app.balootv.escritorio.simkl

import app.balootv.cerebro.simkl.FalloVinculo
import app.balootv.cerebro.simkl.SesionSimkl
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import app.balootv.escritorio.trakt.EstadoVinculacion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant

/** Pide el código y espera a que se apruebe ([app.balootv.cerebro.simkl.VinculoSimkl.vincular]). */
typealias VincularSimkl = suspend (alCodigo: suspend (codigo: String, url: String, urlCompleta: String?, caducaEn: Instant) -> Unit) -> SesionSimkl

/**
 * Vincular SIMKL con un código, como Trakt: se escribe en simkl.com/pin. Con los mismos estados que la de Trakt para
 * que Ajustes los pinte igual. Una cuenta a la vez: al vincular SIMKL, [alVincular] desvincula Trakt en este PC.
 */
class VinculacionSimkl(
    private val almacen: AlmacenSimkl,
    /** Si este programa trae el identificador de SIMKL (se pone al compilar). */
    val disponible: Boolean,
    private val vincular: VincularSimkl,
    private val scope: CoroutineScope,
    private val alVincular: () -> Unit = {},
) {
    private val _estado = MutableStateFlow(enReposo())
    val estado: StateFlow<EstadoVinculacion> = _estado.asStateFlow()

    private var trabajo: Job? = null

    fun empezar(): Job? {
        trabajo?.cancel()
        if (!disponible) {
            _estado.value = EstadoVinculacion.Error(Escrito { NO_DISPONIBLE })
            return null
        }
        return scope.launch {
            try {
                val sesion = vincular { codigo, url, urlCompleta, caducaEn ->
                    _estado.value = EstadoVinculacion.Esperando(codigo, sinEsquema(url), caducaEn, 0, urlCompleta ?: url)
                }
                alVincular()
                almacen.guardarYa(sesion)
                _estado.value = EstadoVinculacion.Vinculada(sesion.usuario)
            } catch (e: CancellationException) {
                throw e
            } catch (e: FalloVinculo) {
                _estado.value = EstadoVinculacion.Error(Escrito { e.message ?: OTRO })
            } catch (e: Exception) {
                _estado.value = EstadoVinculacion.Error(Escrito { OTRO })
            }
        }.also { trabajo = it }
    }

    fun cancelar() {
        trabajo?.cancel()
        trabajo = null
        _estado.value = enReposo()
    }

    /** Solo en este PC: la cuenta de SIMKL sigue igual. */
    fun desvincular() {
        trabajo?.cancel()
        trabajo = null
        almacen.borrar()
        _estado.value = EstadoVinculacion.Inactiva
    }

    private fun enReposo(): EstadoVinculacion = when {
        almacen.caducada -> EstadoVinculacion.Error(Escrito { CADUCADA })
        else -> almacen.sesion.value?.let { EstadoVinculacion.Vinculada(it.usuario) } ?: EstadoVinculacion.Inactiva
    }

    private fun sinEsquema(url: String) = url.removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/')

    companion object {
        val NO_DISPONIBLE: String get() = Frases.cuentas.simklNoDisponible
        val OTRO: String get() = Frases.cuentas.simklSinVincularse
        val CADUCADA: String get() = Frases.ventana.sesionDeSimklCerrada
    }
}
