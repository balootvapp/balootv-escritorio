package app.balootv.cerebro.inicio

import java.time.Instant

/**
 * Un episodio a medias deja de mandar cuando después se ha visto ese mismo o uno posterior, como en Android TV: con el 1 al 6 % de
 * hace semanas y del 4 al 7 vistos luego, toca el 8. Si se deja a medias uno anterior después de haber visto los otros (se está
 * volviendo a ver), manda él.
 */
object PausaSuperada {
    private val POR_ORDEN = compareBy<Pair<Int, Int>>({ it.first }, { it.second })

    /** [vistoHasta]: el episodio visto del que sale el siguiente, y [vistoEn], cuándo se vio. */
    fun es(pausa: Pair<Int, Int>, pausadoEn: Instant, vistoHasta: Pair<Int, Int>, vistoEn: Instant): Boolean =
        vistoEn.isAfter(pausadoEn) && POR_ORDEN.compare(vistoHasta, pausa) >= 0

    /** De los [vistos] de una serie con su fecha, el más avanzado, que es el que decide. Los especiales no cuentan. */
    fun elQueDecide(vistos: Map<Pair<Int, Int>, Instant>): Map.Entry<Pair<Int, Int>, Instant>? =
        vistos.entries.filter { it.key.first > 0 }.maxWithOrNull(compareBy(POR_ORDEN) { it.key })
}
