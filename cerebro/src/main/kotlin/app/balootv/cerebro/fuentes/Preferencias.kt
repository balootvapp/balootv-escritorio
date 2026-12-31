package app.balootv.cerebro.fuentes

import app.balootv.cerebro.idioma.IdiomaAplicacion
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.reproduccion.IdiomasDelVideo
import app.balootv.cerebro.textos.Frases

/**
 * El ajuste «Calidad automática» (regla común con la tele, sección 1).
 * [EQUILIBRADA] mantiene el tope de peso del aparato; [MAXIMA] lo quita (siguen los techos de resolución y de Dolby
 * Vision, y el modo prudente tras un fallo del decodificador) y, a igual resolución, elige antes un remux, después un
 * Blu-ray entero y después lo demás ([Preferencias.puestoDeCopia]); a puntos iguales, la copia de más tamaño.
 */
enum class CalidadAutomatica {
    EQUILIBRADA,
    MAXIMA,
    ;

    val nombre: String get() = Frases.fuentes.calidad(this)
    val ayuda: String get() = Frases.fuentes.ayudaCalidad(this)

    companion object {
        val TITULO: String get() = Frases.ajustes.calidadAutomatica

        /** Lo guardado ([name]); lo que no se entiende vuelve a [EQUILIBRADA], la de fábrica. */
        fun de(guardado: String?): CalidadAutomatica = entries.firstOrNull { it.name == guardado } ?: EQUILIBRADA
    }
}

/**
 * El ajuste «Audio del anime» (regla común, sección 3). Con [JAPONES], como siempre. Con [CASTELLANO], la fuente que
 * se elige sola es una que trae audio castellano (doblaje o japonés y castellano) si alguna vale con las reglas de
 * siempre, y al empezar suena la pista castellana si el vídeo la trae; si no, japonés con subtítulos.
 */
enum class AudioDelAnime {
    JAPONES,
    CASTELLANO,
    ;

    /** El doblaje se llama como el del [contenido] que se ve. */
    fun nombre(contenido: IdiomaContenido): String = Frases.contenido(contenido).audioDelAnime(this)
    fun ayuda(contenido: IdiomaContenido): String = Frases.contenido(contenido).ayudaAudioDelAnime(this)

    companion object {
        val TITULO: String get() = Frases.ajustes.audioDelAnime

        /** En versión original cada título suena en su idioma y no hay nada que elegir. Lo elegido se conserva. */
        fun seOfrece(contenido: IdiomaContenido): Boolean = contenido != IdiomaContenido.VERSION_ORIGINAL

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
    /** El sonido sin pérdida que el aparato reproduce entero. Solo cuenta en Máxima, y lo pone [con]. */
    val audioSinPerdida: Set<Audio> = emptySet(),
    val audioAnime: AudioDelAnime = AudioDelAnime.JAPONES,
    /** En qué idioma se quiere ver el contenido. Viaja siempre aquí: el motor no lo lee de ningún otro sitio. */
    val contenido: IdiomaContenido = IdiomaContenido.CASTELLANO,
    /** El de los textos de la app. En versión original es también el de los subtítulos. */
    val aplicacion: IdiomaAplicacion = IdiomaAplicacion.CASTELLANO,
) {
    /** Las reglas de lo que dice cada enlace, según [contenido] y [aplicacion]. */
    val reglas: ReglasContenido get() = ReglasContenido.de(contenido, aplicacion)

    /**
     * Las mismas con el ajuste «Calidad automática» en [c]. En la tele el sonido sin pérdida depende de la barra; aquí lo
     * decodifica siempre la app (ffmpeg en Android, mpv en Windows), así que en Máxima cuenta en todos los aparatos.
     */
    fun con(c: CalidadAutomatica): Preferencias =
        copy(calidad = c, audioSinPerdida = if (c == CalidadAutomatica.MAXIMA) setOf(Audio.TRUEHD, Audio.DTSHD) else emptySet())

    /** Las mismas viendo en [i]. Los dos idiomas van siempre juntos, porque en versión original los subtítulos son los de la aplicación. */
    fun con(i: IdiomasDelVideo): Preferencias = copy(contenido = i.contenido, aplicacion = i.aplicacion)

    /** Las mismas con el ajuste «Audio del anime» en [a]. */
    fun con(a: AudioDelAnime): Preferencias = copy(audioAnime = a)

    private val maxima: Boolean get() = calidad == CalidadAutomatica.MAXIMA

    /**
     * En Máxima, a igual resolución y antes que los puntos, el remux (2) va por delante del Blu-ray entero (1), que pesa más por lo
     * que no se ve, y los dos por delante de cualquier copia vuelta a comprimir (0), sea cual sea su imagen, su sonido o su origen.
     * En Equilibrada no hay puestos, siempre 0.
     */
    fun puestoDeCopia(q: Calidad, minutos: Int?): Int = when {
        !maxima || !sinRecomprimir(q, minutos) -> 0
        q.tipo == Tipo.REMUX -> 2
        else -> 1
    }

    /**
     * Si [q] es un remux o un Blu-ray entero. «BluRay» lo dicen también las copias vueltas a comprimir y el entero se conoce por lo que
     * pesa por minuto, así que sin tamaño o sin saber los [minutos] que dura no se da por entero, ni si dice con qué se volvió a
     * comprimir. Un remux se cree, salvo que pese tan poco que no pueda serlo.
     */
    private fun sinRecomprimir(q: Calidad, minutos: Int?): Boolean {
        val mbps = mbpsMedios(q.bytes, minutos)
        val en4k = (q.alto ?: 0) >= 2160
        return when (q.tipo) {
            Tipo.REMUX -> mbps == null || mbps >= if (en4k) MBPS_REMUX_4K else MBPS_REMUX
            Tipo.BLURAY -> !q.recodificada && mbps != null && mbps >= if (en4k) MBPS_DISCO_4K else MBPS_DISCO
            else -> false
        }
    }

    /**
     * Lo que suma el sonido [audio] en una copia de tipo [tipo]. En Máxima, el que va sin pérdida pasa delante si está en
     * [audioSinPerdida]. Un remux que no dice su sonido cuenta como uno sin pérdida que no se admite, para que callarlo no dé
     * ventaja sobre decirlo, y el TrueHD de un WEB-DL es un «Atmos» a secas, que ahí va en E-AC-3.
     */
    fun puntosDeSonido(audio: Audio?, tipo: Tipo): Int = when {
        !maxima -> puntosAudio[audio] ?: 0
        audio == Audio.TRUEHD && tipo == Tipo.WEBDL -> puntosAudio[Audio.EAC3] ?: 0
        audio in audioSinPerdida -> SIN_PERDIDA_EN_MAXIMA
        audio == null && tipo == Tipo.REMUX -> puntosAudio[Audio.TRUEHD] ?: 0
        else -> puntosAudio[audio] ?: 0
    }

    private companion object {
        // Lo que pesa de media un disco sin tocar; una copia vuelta a comprimir se queda bastante por debajo.
        const val MBPS_DISCO_4K = 50.0
        const val MBPS_DISCO = 25.0
        // Por debajo no hay remux, los que lo dicen con menos son falsos o están vueltos a comprimir.
        const val MBPS_REMUX_4K = 15.0
        const val MBPS_REMUX = 8.0
        const val SIN_PERDIDA_EN_MAXIMA = 34
    }
}

/** Bitrate medio estimado en Mbps, o null si falta el tamaño o la duración. */
internal fun mbpsMedios(bytes: Long?, minutos: Int?): Double? {
    if (bytes == null || minutos == null || minutos <= 0) return null
    return bytes * 8.0 / (minutos * 60.0) / 1e6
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
