package app.balootv.cerebro.idioma

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/**
 * La [RegionContenido] con la que se está viendo todo. La pone cada app al arrancar y al cambiar el idioma en Ajustes. Quien pide datos la
 * mira una vez, al empezar, y con ella pide y guarda; las pantallas miran [flujo] para volver a pedir lo suyo cuando cambia.
 */
object RegionEnUso {
    private val puesta = MutableStateFlow(RegionContenido.CASTELLANO)

    val flujo: StateFlow<RegionContenido> = puesta

    val actual: RegionContenido get() = puesta.value

    fun fijar(contenido: IdiomaContenido, aplicacion: IdiomaAplicacion) {
        puesta.value = RegionContenido.de(contenido, aplicacion)
    }
}

/** La región con la que empezó un trabajo largo. La heredan todas las corrutinas que salgan de él. */
private class EnRegion(val region: RegionContenido) : AbstractCoroutineContextElement(EnRegion) {
    companion object Clave : CoroutineContext.Key<EnRegion>
}

/** La región con la que pedir y guardar ahora. Dentro de [enUnaRegion], la que había al empezar. */
suspend fun regionDeAhora(): RegionContenido = currentCoroutineContext()[EnRegion]?.region ?: RegionEnUso.actual

/** [bloque] entero con una sola región, aunque la de la app cambie a medias. Así nada pedido en una se guarda como si fuera de otra. */
suspend fun <T> enUnaRegion(bloque: suspend () -> T): T = enUnaRegion(regionDeAhora(), bloque)

/** [bloque] entero con esa [region]. */
suspend fun <T> enUnaRegion(region: RegionContenido, bloque: suspend () -> T): T = withContext(EnRegion(region)) { bloque() }

/** Lo que dé [leer] para la región de la app, y lo de la nueva en cuanto cambie. Dentro de [enUnaRegion], solo lo de la suya. */
@OptIn(ExperimentalCoroutinesApi::class)
fun <T> segunRegion(leer: (RegionContenido) -> Flow<T>): Flow<T> = flow {
    val fija = currentCoroutineContext()[EnRegion]?.region
    emitAll(if (fija != null) leer(fija) else RegionEnUso.flujo.flatMapLatest(leer))
}
