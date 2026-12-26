package app.balootv.cerebro.inicio

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.LocalDate

/** Un episodio por salir, con la numeración de TMDB (`next_episode_to_air`) y su fecha de emisión original. */
@Serializable
data class ProximoEpisodio(val temporada: Int, val episodio: Int, @Serializable(with = FechaTexto::class) val fecha: LocalDate)

/** `LocalDate` como texto ISO (`2026-10-31`), igual que las fechas de TMDB. */
object FechaTexto : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("FechaTexto", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}

/**
 * Una serie vista, para saber si se sigue. [titulo] es el de cada app; [clave], lo que lo distingue de otra serie.
 * [ultimaTemporadaVista]: la mayor con algún episodio visto; 0 si ninguna.
 */
data class SerieSeguida<T>(val titulo: T, val clave: String, val ultimaTemporadaVista: Int, val proximo: ProximoEpisodio?)

/** El próximo episodio de una serie seguida, para «Episodios de esta semana». */
data class EpisodioSemana<T>(val titulo: T, val clave: String, val proximo: ProximoEpisodio)

/**
 * «Episodios de esta semana»: los que salen de hoy a dentro de [DIAS] días, uno por serie, el más cercano primero y
 * [MAXIMO] como mucho. Solo de la última temporada vista o de la siguiente: una serie que se dejó hace años no se
 * está siguiendo. Como en la app de Android TV, la misma regla para el móvil y para Windows.
 */
object EpisodiosSemana {
    const val DIAS = 7L
    const val MAXIMO = 10

    private val DIAS_SEMANA = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")
    private val MESES = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")

    /** [hoy] es el día de Madrid. */
    fun <T> calcular(series: List<SerieSeguida<T>>, hoy: LocalDate): List<EpisodioSemana<T>> = series.mapNotNull { serie ->
        val p = serie.proximo ?: return@mapNotNull null
        val ultima = serie.ultimaTemporadaVista
        if (ultima <= 0 || p.temporada !in ultima..ultima + 1 || p.fecha !in hoy..hoy.plusDays(DIAS)) return@mapNotNull null
        EpisodioSemana(serie.titulo, serie.clave, p)
    }.sortedBy { it.proximo.fecha }.distinctBy { it.clave }.take(MAXIMO)

    /** Un episodio 1 que ya está en la fila de temporada nueva ([nuevas]: clave de la serie y temporada) no se repite. */
    fun <T> sinTemporadaNueva(semana: List<EpisodioSemana<T>>, nuevas: Set<Pair<String, Int>>): List<EpisodioSemana<T>> =
        semana.filterNot { it.proximo.episodio == 1 && (it.clave to it.proximo.temporada) in nuevas }

    /** El día de algo que sale en la próxima semana: «Hoy», «Mañana», «Jueves»; a los siete días, «30 dic», que con el nombre parecería hoy. */
    fun dia(fecha: LocalDate, hoy: LocalDate): String = when (fecha.toEpochDay() - hoy.toEpochDay()) {
        0L -> "Hoy"
        1L -> "Mañana"
        in 2L..6L -> DIAS_SEMANA[fecha.dayOfWeek.value - 1]
        else -> "${fecha.dayOfMonth} ${MESES[fecha.monthValue - 1]}"
    }

    /** Lo que dice la cabecera del cartel: «Sábado · T2 E13». */
    fun rotulo(fecha: LocalDate, hoy: LocalDate, temporada: Int, episodio: Int): String = "${dia(fecha, hoy)} · T$temporada E$episodio"

    /** El año que hay en el detalle de un cartel, si lo es: «Temporada 2» o «Sábado · T2 E13» no lo son. */
    fun anio(detalle: String?): Int? = detalle?.trim()?.toIntOrNull()?.takeIf { it in 1900..2099 }
}
