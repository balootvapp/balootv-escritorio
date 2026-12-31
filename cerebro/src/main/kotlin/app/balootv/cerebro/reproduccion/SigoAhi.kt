package app.balootv.cerebro.reproduccion

import java.time.LocalTime

/**
 * «¿Sigues viendo?»: cuántos episodios seguidos pueden pasar solos, sin que nadie toque nada, antes de preguntarlo. Las cifras son las
 * de Android TV (`SigoAhi.kt`).
 */
object SigoAhi {

    /** Lo que espera la respuesta, en segundos de reloj. Sin ella, se sale. */
    const val ESPERA_S = 60

    private const val DE_DIA = 3

    /** De madrugada es fácil haberse dormido, así que se pregunta tras uno solo. */
    private const val DE_MADRUGADA = 1

    private val DESDE = LocalTime.of(1, 0)
    private val HASTA = LocalTime.of(6, 0)

    /** Con estos episodios seguidos pasados solos, a esta [hora] ya toca preguntar. */
    fun umbral(hora: LocalTime): Int = if (hora >= DESDE && hora < HASTA) DE_MADRUGADA else DE_DIA
}
