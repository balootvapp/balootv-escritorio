package app.balootv.cerebro.inicio

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * El día en que un episodio sale aquí. TMDB da el del país de emisión, así que una serie estadounidense de los jueves decía
 * «Jueves» y se puede ver el viernes. La lista de episodios de la ficha (Cinemeta) da el instante, y ese es el que manda
 * en la ficha y en el Inicio, para que digan lo mismo. Como en la app de Android TV.
 */
object DiaDeEmision {
    /** El día de [emision] en [zona]. A medianoche en punto de UTC no hay hora, solo un día, y vale tal cual. */
    fun de(emision: Instant, zona: ZoneId): LocalDate {
        val utc = emision.atOffset(ZoneOffset.UTC)
        return if (utc.toLocalTime() < SIN_HORA) utc.toLocalDate() else emision.atZone(zona).toLocalDate()
    }

    /**
     * De los días que la ficha da a un episodio que en su país sale el [fecha], el suyo: como mucho se aparta uno. Más lejos es de
     * otro episodio, porque los dos catálogos no siempre reparten igual las temporadas, y no vale.
     */
    fun elSuyo(fecha: LocalDate, enLaFicha: List<LocalDate>): LocalDate? = enLaFicha.firstOrNull { it in fecha.minusDays(1)..fecha.plusDays(1) }

    /**
     * El próximo episodio de una serie con el día que dice su ficha ([enLaFicha]: temporada y episodio de TMDB; los días de los que
     * pueden ser él, el más probable primero, y si no se sabe el suyo ([elSuyo]) vale el de TMDB). Solo pregunta por los que pueden caer en la semana. [ultimo] es el último emitido según
     * TMDB: el de ayer allí puede ser el de hoy aquí, y TMDB ya anuncia el siguiente.
     */
    suspend fun proximo(proximo: ProximoEpisodio?, ultimo: ProximoEpisodio?, hoy: LocalDate, enLaFicha: suspend (Int, Int) -> List<LocalDate>): ProximoEpisodio? {
        if (ultimo != null && ultimo.fecha == hoy.minusDays(1)) {
            elSuyo(ultimo.fecha, enLaFicha(ultimo.temporada, ultimo.episodio))?.takeIf { it >= hoy }?.let { return ultimo.copy(fecha = it) }
        }
        if (proximo == null || proximo.fecha !in hoy.minusDays(1)..hoy.plusDays(EpisodiosSemana.DIAS + 1)) return proximo
        return elSuyo(proximo.fecha, enLaFicha(proximo.temporada, proximo.episodio))?.let { proximo.copy(fecha = it) } ?: proximo
    }

    /** Las fechas de estreno de las temporadas, con la de [proximo] si es el primero de una: «Temporada nueva» no la da por salida antes de tiempo. */
    fun estrenos(estrenos: Map<Int, LocalDate>, proximo: ProximoEpisodio?): Map<Int, LocalDate> =
        if (proximo?.episodio == 1) estrenos + (proximo.temporada to proximo.fecha) else estrenos

    /** Cinemeta pone a veces unos segundos de más sobre la medianoche. */
    private val SIN_HORA: LocalTime = LocalTime.of(0, 1)
}
