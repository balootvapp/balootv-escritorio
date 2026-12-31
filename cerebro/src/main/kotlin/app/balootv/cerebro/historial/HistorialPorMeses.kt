package app.balootv.cerebro.historial

import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * El historial de lo visto por meses, el mismo en Android y en Windows: los episodios de una serie vistos el mismo día van en una
 * fila. Puro. [E] es una vez que se vio algo, como la tenga cada app.
 */
object HistorialPorMeses {
    /** Lo que hace falta saber de una vez. [titulo]: con qué se reconoce el título. [episodio]: es de una serie, y no una película. */
    class Vez(val id: Long, val titulo: String, val nombre: String, val serie: Boolean, val episodio: Boolean, val vistoEn: Instant)

    /** Una película vista una vez, o los episodios de una serie vistos el mismo [dia], del más reciente al más antiguo. */
    class Fila<E>(val dia: LocalDate, val episodios: Boolean, val veces: List<E>)

    class Mes<E>(val mes: YearMonth, val filas: List<Fila<E>>)

    /** [series]: solo las series o solo las películas; null, todo. */
    fun <E> agrupar(veces: List<E>, de: (E) -> Vez, series: Boolean?, busqueda: String, zona: ZoneId): List<Mes<E>> {
        val buscada = normalizar(busqueda)
        class Haciendo(val dia: LocalDate, val episodios: Boolean, val suyas: MutableList<E>)
        val filas = mutableListOf<Haciendo>()
        // La fila de cada serie y día va donde su episodio más reciente, aunque entre medias se viera otra cosa.
        val deSerie = HashMap<Pair<String, LocalDate>, Haciendo>()
        veces.map { it to de(it) }
            .filter { (_, v) -> (series == null || v.serie == series) && (buscada.isEmpty() || buscada in normalizar(v.nombre)) }
            .sortedWith(compareByDescending<Pair<E, Vez>> { it.second.vistoEn }.thenByDescending { it.second.id })
            .forEach { (e, v) ->
                val dia = v.vistoEn.atZone(zona).toLocalDate()
                val hecha = if (v.episodio) deSerie[v.titulo to dia] else null
                if (hecha != null) hecha.suyas += e
                else Haciendo(dia, v.episodio, mutableListOf(e)).let { filas += it; if (v.episodio) deSerie[v.titulo to dia] = it }
            }
        return filas.groupBy { YearMonth.from(it.dia) }.map { (mes, suyas) -> Mes(mes, suyas.map { Fila(it.dia, it.episodios, it.suyas.toList()) }) }
    }

    /** Sin mayúsculas ni tildes, para buscar «pelicula» y encontrar «Película». */
    private fun normalizar(texto: String): String =
        Normalizer.normalize(texto.trim().lowercase(), Normalizer.Form.NFD).replace(MARCAS, "")

    private val MARCAS = Regex("\\p{M}+")
}
