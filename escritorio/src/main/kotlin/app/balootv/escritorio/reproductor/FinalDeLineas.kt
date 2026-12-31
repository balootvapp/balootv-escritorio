package app.balootv.escritorio.reproductor

import app.balootv.cerebro.reproduccion.LineasSinFinal

/**
 * Quita a tiempo los subtítulos de un MP4 que no dice cuándo se quita cada línea ([LineasSinFinal]). mpv las alarga hasta la
 * siguiente y no deja cambiarles la duración, así que se esconden pasado lo que se tarda en leerlas. En cuanto una acaba antes de que
 * empiece otra, el fichero sí lo dice y ya no se toca nada. Se usa solo desde el hilo de eventos de mpv.
 */
internal class FinalDeLineas {
    private var pista: Int? = null
    private var mp4 = false
    private var diceElFinal = false
    private var empieza: Double? = null
    private var acaba: Double? = null
    private var leida = 0.0

    /** Dónde se quedó sin línea al llegar al final de la última, a falta de ver si llega otra enseguida. */
    private var vacioDesde: Double? = null

    /** La pista de subtítulos elegida, o null. */
    fun pista(p: PistaMpv?) {
        if (p?.id == pista) return
        pista = p?.id
        mp4 = p?.codec == "mov_text"
        diceElFinal = false
        empieza = null
        acaba = null
        vacioDesde = null
    }

    /** La línea que hay ahora en pantalla (vacía: ninguna), de [inicio] a [fin] segundos según mpv, con el vídeo en [posicion]. */
    fun linea(texto: String, inicio: Double?, fin: Double?, posicion: Double) {
        if (!mp4) return
        if (texto.isBlank()) {
            // Puede haberse ido sola al llegar a su final, y no porque se haya saltado a otra parte.
            vacioDesde = posicion.takeIf { p -> acaba?.let { p in it - MARGEN_S..it + MARGEN_S } == true }
            empieza = null
            acaba = null
        } else {
            vacioDesde = null
            empieza = inicio
            acaba = fin
            leida = LineasSinFinal.duracionMs(texto.length) / 1_000.0
        }
    }

    /** Si en [posicion] tiene que verse la línea que da mpv. */
    fun seVe(posicion: Double): Boolean {
        // Al saltar, mpv se queda un instante sin línea: solo cuenta si el vídeo sigue y no llega otra.
        vacioDesde?.let { if (posicion - it in HUECO_S..MARGEN_S * 2) diceElFinal = true }
        val desde = empieza ?: return true
        return !mp4 || diceElFinal || posicion < desde + leida
    }

    private companion object {
        const val MARGEN_S = 1.0
        const val HUECO_S = 0.25
    }
}
