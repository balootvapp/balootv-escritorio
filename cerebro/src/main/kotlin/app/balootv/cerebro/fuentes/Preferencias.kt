package app.balootv.cerebro.fuentes

/**
 * El ajuste «Calidad automática» (regla común con la tele, sección 1).
 * [EQUILIBRADA] mantiene el tope de peso del aparato; [MAXIMA] lo quita (siguen los techos de resolución y de Dolby
 * Vision, y el modo prudente tras un fallo del decodificador) y, a puntos iguales, gana la copia de más tamaño.
 */
enum class CalidadAutomatica(val nombre: String, val ayuda: String) {
    EQUILIBRADA("Equilibrada", "Buena calidad sin copias enormes"),
    MAXIMA("Máxima", "La mejor copia que admita el aparato, pese lo que pese. Necesita buena conexión"),
    ;

    companion object {
        const val TITULO = "Calidad automática"

        /** Lo guardado ([name]); lo que no se entiende vuelve a [EQUILIBRADA], la de fábrica. */
        fun de(guardado: String?): CalidadAutomatica = entries.firstOrNull { it.name == guardado } ?: EQUILIBRADA
    }
}

/**
 * El ajuste «Audio del anime» (regla común, sección 3). Con [JAPONES], como siempre. Con [CASTELLANO], la fuente que
 * se elige sola es una que trae audio castellano (doblaje o japonés y castellano) si alguna vale con las reglas de
 * siempre, y al empezar suena la pista castellana si el vídeo la trae; si no, japonés con subtítulos.
 */
enum class AudioDelAnime(val nombre: String, val ayuda: String) {
    JAPONES("Japonés", "Con subtítulos en castellano"),
    CASTELLANO("Castellano", "Doblado si hay doblaje; si no, en japonés con subtítulos"),
    ;

    companion object {
        const val TITULO = "Audio del anime"

        /** Lo guardado ([name]); lo que no se entiende vuelve a [JAPONES], el de fábrica. */
        fun de(guardado: String?): AudioDelAnime = entries.firstOrNull { it.name == guardado } ?: JAPONES
    }
}

/**
 * Reglas y pesos del selector, los mismos que en la tele (regla común), y la regla de no bajar de
 * 1080p. Lo que el aparato decodifica lo ajusta `CapacidadesAparato` en el móvil.
 */
data class Preferencias(
    val altoMinimo: Int = 1080,
    /**
     * Lo que el aparato decodifica: por encima de [altoMaximo], o en Dolby Vision sin [dolbyVision], el enlace
     * no se elige solo mientras haya otro en castellano que sí pueda; si no lo hay, se intenta igual.
     */
    val altoMaximo: Int = 2160,
    val dolbyVision: Boolean = true,
    /**
     * Tope de peso medio (tamaño ÷ duración) con [CalidadAutomatica.EQUILIBRADA]; por encima no se elige solo. 80 Mbps
     * en el móvil, en Windows (que usa estas mismas preferencias) y en la tele.
     */
    val mbpsMaximo: Double = 80.0,
    /** Sitios de confianza, en minúsculas; null: los de [Origenes.actual]. */
    val origenesConfianza: Set<String>? = null,
    val puntosAlto: Map<Int, Int> = mapOf(2160 to 400, 1080 to 200),
    // Dolby Vision a 30 de HDR10: una diferencia de sonido sola (25 como mucho) ya no le da la vuelta.
    val puntosHdr: Map<Hdr, Int> = mapOf(Hdr.DV to 80, Hdr.HDR10_PLUS to 60, Hdr.HDR10 to 50, Hdr.SDR to 0),
    /**
     * El multicanal gana a lo estéreo, sin dar ventaja a un formato por una barra de sonido concreta, y lo más pesado
     * (TrueHD, DTS-HD) algo menos, porque no todos los aparatos lo pasan. Los de la tele.
     */
    val puntosAudio: Map<Audio?, Int> = mapOf(
        Audio.AC3 to 30, Audio.DTS to 30, Audio.EAC3 to 30, Audio.TRUEHD to 20, Audio.DTSHD to 20,
        Audio.AAC to 10, Audio.OTRO to 5, null to 15,
    ),
    val puntosTipo: Map<Tipo, Int> = mapOf(
        Tipo.WEBDL to 25, Tipo.REMUX to 20, Tipo.BLURAY to 20, Tipo.MICRO to 10, Tipo.RIP to 5,
        Tipo.HDTV to 0, Tipo.DESCONOCIDO to 5,
    ),
    // Mayor que cualquier diferencia de HDR + audio + tipo (máx. 135) y menor que la de resolución (200):
    // a igual resolución manda la certeza del castellano; un 4K probable sigue ganando a un 1080p seguro.
    val puntosCastellanoSeguro: Int = 150,
    val puntosOrigenConfianza: Int = 15,
    val calidad: CalidadAutomatica = CalidadAutomatica.EQUILIBRADA,
    val audioAnime: AudioDelAnime = AudioDelAnime.JAPONES,
) {
    /** Las mismas con el ajuste «Calidad automática» en [c]. */
    fun con(c: CalidadAutomatica): Preferencias = copy(calidad = c)

    /** Las mismas con el ajuste «Audio del anime» en [a]. */
    fun con(a: AudioDelAnime): Preferencias = copy(audioAnime = a)
}

/**
 * Las preferencias del aparato en el que corre la app. Por defecto, las de la tele (4K y Dolby Vision); al
 * arrancar, `CapacidadesAparato` las ajusta a lo que decodifica de verdad.
 */
object PreferenciasAparato {
    @Volatile
    var actual: Preferencias = Preferencias()
        private set

    /** Un aparato de 1080p, como un Fire TV Stick HD, va con un techo de bitrate más bajo: su Wi-Fi da menos. */
    fun para(altoMaximo: Int, dolbyVision: Boolean): Preferencias = if (altoMaximo >= 2160 && dolbyVision) {
        Preferencias()
    } else {
        Preferencias(altoMaximo = altoMaximo, dolbyVision = dolbyVision, mbpsMaximo = if (altoMaximo >= 2160) 80.0 else 30.0)
    }

    fun fijar(p: Preferencias) {
        actual = p
    }
}
