package app.balootv.cerebro.catalogo

import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Con «Ocultar lo ya visto», al arrancar: lo visto llega a trozos (lo guardado y, después, la cuenta) y unas filas
 * cargadas antes se quedaron con títulos que el ajuste quita. Quien las enseña espera aquí y, si llega, las carga otra
 * vez, una sola, y solo si la persona no ha bajado todavía. Como en la app de Android TV (`CatalogoBalooTV.esperarVistosEn`).
 */
object EsperaVistos {
    /** Lo que lo visto tiene que llevar quieto para darlo por llegado. */
    const val REPOSO_MS = 1_000L

    /** Lo que se espera como mucho: lo que se vea más tarde ya no es del arranque. */
    const val TOPE_MS = 20_000L

    /**
     * Espera a que lo visto de [vistos] lleve [reposoMs] quieto y [hayAlguno] diga que en las filas que se enseñan hay
     * algo ya visto. Falso si en [topeMs] no ha pasado.
     */
    @OptIn(FlowPreview::class)
    suspend fun <T> enFilas(vistos: Flow<T>, reposoMs: Long = REPOSO_MS, topeMs: Long = TOPE_MS, hayAlguno: (T) -> Boolean): Boolean =
        withTimeoutOrNull(topeMs) { vistos.debounce(reposoMs).first { hayAlguno(it) } } != null
}

/**
 * Hace la foto de lo visto ([Visto]) con las claves de cada app ([clave]: la de un título por su tipo y su id de TMDB).
 * Mientras las claves sean el mismo conjunto devuelve la misma foto; sin nada visto, null.
 */
class FotoVistos(private val clave: (TipoFila, Int) -> String) {
    private var ultima: Pair<Set<String>, Visto?>? = null

    @Synchronized
    fun de(claves: Set<String>): Visto? {
        ultima?.takeIf { it.first === claves }?.let { return it.second }
        val foto: Visto? = if (claves.isEmpty()) null else { tipo, id -> clave(tipo, id) in claves }
        ultima = claves to foto
        return foto
    }
}
