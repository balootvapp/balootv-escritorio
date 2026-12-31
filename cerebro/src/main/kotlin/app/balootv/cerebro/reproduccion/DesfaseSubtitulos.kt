package app.balootv.cerebro.reproduccion

import app.balootv.cerebro.textos.Frases
import kotlin.math.roundToLong

/**
 * Los subtítulos a mano, igual en el móvil y en Windows: cuadrarlos con el audio en pasos de 0,25 s mientras se ve
 * un vídeo. El desfase va en milisegundos: positivo, los subtítulos salen más tarde («retrasados»); negativo, antes
 * («adelantados»). Vale para esos subtítulos en ese vídeo y se recuerda ([RetrasosDeSubtitulos]): otro episodio, otro enlace u otros
 * subtítulos empiezan en 0.
 */
object DesfaseSubtitulos {
    const val PASO_MS = 250L

    /** Hasta un minuto a cada lado: más es otro vídeo, no un desfase. */
    const val MAXIMO_MS = 60_000L

    val TITULO: String get() = Frases.reproductor.sincronizarSubtitulos
    val ADELANTAR: String get() = Frases.reproductor.adelantar
    val RETRASAR: String get() = Frases.reproductor.retrasar
    val RESTABLECER: String get() = Frases.ajustes.restablecer
    val AYUDA: String get() = Frases.reproductor.ayudaSincronizar

    fun adelantar(ms: Long): Long = (ms - PASO_MS).coerceIn(-MAXIMO_MS, MAXIMO_MS)

    fun retrasar(ms: Long): Long = (ms + PASO_MS).coerceIn(-MAXIMO_MS, MAXIMO_MS)

    /**
     * El desfase que toca con otra [correccion] para que las líneas de alrededor de [posicionMs] sigan donde se dejaron a mano: lo que ya
     * hace la corrección no se hace dos veces. Sin nada puesto a mano, manda ella. Como en Android TV (`RetrasoSubtitulos.trasCorregir`).
     */
    fun trasCorregir(puesto: RetrasoPuesto?, correccion: CorreccionSubtitulos?, posicionMs: () -> Long): Long {
        if (puesto == null || puesto.ms == 0L) return 0
        val antes = puesto.correccion ?: SIN_CORREGIR
        val ahora = correccion ?: SIN_CORREGIR
        if (antes == ahora) return puesto.ms.coerceIn(-MAXIMO_MS, MAXIMO_MS)
        val posicion = posicionMs()
        val enElFichero = (posicion - antes.desplazamientoMs) / antes.ritmo
        val cambia = enElFichero * ahora.ritmo + ahora.desplazamientoMs - posicion
        return (((puesto.ms - cambia) / PASO_MS).roundToLong() * PASO_MS).coerceIn(-MAXIMO_MS, MAXIMO_MS)
    }

    private val SIN_CORREGIR = CorreccionSubtitulos(1.0, 0)

    /** «Sin ajustar», «Adelantados 0,25 s» o «Retrasados 1,50 s». */
    fun texto(ms: Long): String = when {
        ms == 0L -> Frases.reproductor.sinAjustar
        ms < 0 -> Frases.reproductor.adelantados(segundos(-ms))
        else -> Frases.reproductor.retrasados(segundos(ms))
    }

    private fun segundos(ms: Long): String = Frases.formatos.segundos(ms / 1000.0)
}
