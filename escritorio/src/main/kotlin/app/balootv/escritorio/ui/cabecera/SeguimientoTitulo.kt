package app.balootv.escritorio.ui.cabecera

import app.balootv.cerebro.cabecera.ReglaHueco
import app.balootv.cerebro.cabecera.SucesoLogo
import app.balootv.cerebro.cabecera.HuecoTitulo
import app.balootv.escritorio.modelo.Tarjeta
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * El sitio del título en la cabecera, del título que enseña ahora: aplica [ReglaHueco] a lo que va llegando. La misma para
 * el Inicio y las portadas. Como en la app de Android TV. [alCambiar] recibe la clave del título
 * ([claveTitulo]) y lo que toca enseñar.
 */
class SeguimientoTitulo(
    private val ambito: CoroutineScope,
    private val buscador: BuscadorLogo,
    private val reloj: () -> Long = { System.nanoTime() / 1_000_000 },
    /** Una vez por título enseñado: cómo salió y los ms desde que cambió la cabecera. */
    private val medir: (resultado: String, ms: Long) -> Unit = { _, _ -> },
    private val alCambiar: (clave: String, hueco: HuecoTitulo) -> Unit,
) {
    private var actual: String? = null
    private var trabajo: Job? = null
    private var desde = 0L
    private var sinApuntar = false

    /** Lo que toca enseñar ahora mismo. */
    var hueco: HuecoTitulo = HuecoTitulo.Vacio
        private set

    /**
     * La cabecera pasa a [item]; el mismo título no empieza de nuevo. Si su logotipo no está listo se pide tras [esperaMs],
     * para no pedir el de cada cartel por el que se pasa.
     */
    @Synchronized
    fun mostrar(item: Tarjeta, esperaMs: Long): HuecoTitulo {
        val clave = item.claveTitulo
        if (clave == actual) return hueco
        soltar()
        actual = clave
        desde = reloj()
        sinApuntar = true
        val logo = buscador.sabido(item)
        hueco = ReglaHueco.inicial(logo, buscador.enMemoria(logo))
        when (hueco) {
            is HuecoTitulo.Logotipo -> apuntar("memoria")
            HuecoTitulo.Texto -> apuntar("sin-logotipo")
            HuecoTitulo.Vacio -> Unit
        }
        if (hueco == HuecoTitulo.Vacio) trabajo = ambito.launch {
            val plazo = launch {
                delay(ReglaHueco.GRACIA_MS)
                pasa(clave, SucesoLogo.GraciaAgotada)
            }
            delay(esperaMs)
            // Sigue aunque se agote el plazo: la próxima vez que se enfoque ya estará.
            val suceso = buscador.traer(item)
            plazo.cancel()
            pasa(clave, suceso)
        }
        return hueco
    }

    /**
     * La memoria ha soltado la imagen que se iba a pintar (al volver de una ficha, por ejemplo): se trae otra vez, con el
     * mismo plazo. Cierto si ya se puede pintar; si no, sale el nombre.
     */
    suspend fun recuperar(url: String): Boolean {
        val lista = withTimeoutOrNull(ReglaHueco.GRACIA_MS) { buscador.recuperar(url) } == true
        if (!lista && hueco == HuecoTitulo.Logotipo(url)) actual?.let { pasa(it, SucesoLogo.Fallo) }
        return lista
    }

    /** La cabecera ya no enseña ningún título. */
    @Synchronized
    fun soltar() {
        trabajo?.cancel()
        trabajo = null
        apuntar("de-paso")
        actual = null
        hueco = HuecoTitulo.Vacio
    }

    @Synchronized
    private fun pasa(clave: String, suceso: SucesoLogo) {
        if (clave != actual) return
        val nuevo = ReglaHueco.tras(hueco, suceso)
        if (nuevo == hueco) return
        hueco = nuevo
        apuntar(
            when (suceso) {
                is SucesoLogo.ImagenLista -> "fundido"
                SucesoLogo.SinLogo -> "sin-logotipo"
                SucesoLogo.Fallo -> "fallo"
                SucesoLogo.GraciaAgotada -> "gracia"
            },
        )
        alCambiar(clave, nuevo)
    }

    /** Para medir cuántos salen al momento. Sin el nombre del título. */
    private fun apuntar(resultado: String) {
        if (!sinApuntar) return
        sinApuntar = false
        medir(resultado, reloj() - desde)
    }

    companion object {
        /** Al cruzar una fila con el ratón no se pide el de cada cartel por el que se pasa. */
        const val ESPERA_PEDIR_MS = 120L
    }
}
