package app.balootv.cerebro.inicio

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant

/**
 * Las ideas del Inicio sin Trakt (con SIMKL o sin cuenta), comunes al móvil y a Windows, como la tele (`SinCuenta` y
 * `RepositorioInicio.rehacerSinCuenta`): lo visto, las recomendaciones de TMDB y lo
 * más visto de Trakt (llamadas públicas; si fallan, TMDB). Cada app pone su tipo de título ([T]) y su red.
 */
object IdeasDeLoVisto {

    /** Los títulos vistos más recientes que cuentan (y que se pasan a TMDB si solo traen IMDb). */
    const val A_RESOLVER = 30

    /** Los títulos vistos (además de las semillas) de cuyas recomendaciones sale «Para ti». */
    const val FUENTES_PARA_TI = 6

    /** Lo que se espera a Trakt antes de tirar de TMDB (8 s, como la tele). */
    const val ESPERA_TRAKT_MS = 8_000L

    /**
     * Votos que pide una recomendación de TMDB para salir (los mismos que la tele): lo bastante conocida como para tenerla
     * en castellano. Con 200, las de un estreno de 2026 seguían trayendo películas de los años cincuenta; las series tienen
     * menos votos que las películas.
     */
    fun votosRecomendacion(pelicula: Boolean): Int = if (pelicula) 1000 else 300

    /**
     * Los [A_RESOLVER] títulos de [vistos] vistos más recientemente, pasados por [resolver] a la vez (lo que solo trae
     * IMDb se busca en TMDB); lo que no se resuelve, fuera.
     */
    suspend fun <V, R> resolverRecientes(vistos: List<V>, vistoEn: (V) -> Instant, resolver: suspend (V) -> R?): List<R> =
        coroutineScope {
            vistos.sortedByDescending(vistoEn).take(A_RESOLVER).map { v -> async { resolver(v) } }.awaitAll().filterNotNull()
        }

    /** Los títulos vistos de cuyas recomendaciones sale «Para ti»: los más recientes que no son semilla de hoy. */
    fun <V, T> fuentesParaTi(vistos: List<V>, semillas: List<T>, titulo: (V) -> T, vistoEn: (V) -> Instant, clave: (T) -> String): List<T> {
        val deHoy = semillas.mapTo(HashSet(), clave)
        return vistos.sortedByDescending(vistoEn).map(titulo).filter { clave(it) !in deHoy }
            .distinctBy(clave).take(FUENTES_PARA_TI)
    }

    /**
     * «Para ti»: las recomendaciones de TMDB de [deFuentes] intercaladas (la primera de cada una, luego la segunda…) y,
     * detrás, las de las semillas a partir de la [porFila] + 1 (la que ya no cabe en «Porque viste»), para no quitarle
     * títulos a esa fila. Cada parte en el orden del día ([delDia], por id de TMDB, como el de Trakt).
     */
    fun <T> paraTi(deFuentes: List<List<T>>, deSemillas: List<List<T>>, porFila: Int, clave: (T) -> String, delDia: (List<T>) -> List<T>): List<T> {
        val primero = delDia(intercalar(deFuentes).distinctBy(clave))
        val resto = intercalar(deSemillas.map { it.drop(porFila) }).distinctBy(clave)
        return (primero + delDia(resto)).distinctBy(clave)
    }

    /**
     * «Lo que se está viendo esta semana» y «Lo más visto del mes»: lo de Trakt (llamadas públicas, también sin cuenta);
     * si falla, tarda más de [esperaMs] o no da nada, lo de TMDB, para que la fila no se vacíe.
     */
    suspend fun <T> masVisto(deTrakt: suspend () -> List<T>, deTmdb: suspend () -> List<T>, esperaMs: Long = ESPERA_TRAKT_MS): List<T> =
        runCatching { withTimeoutOrNull(esperaMs) { deTrakt() } }.getOrNull().orEmpty().ifEmpty { deTmdb() }

    private fun <T> intercalar(listas: List<List<T>>): List<T> {
        val n = listas.maxOfOrNull { it.size } ?: 0
        return (0 until n).flatMap { i -> listas.mapNotNull { it.getOrNull(i) } }
    }
}
