package app.balootv.cerebro.reproduccion

import java.time.LocalTime

/**
 * El siguiente episodio pasa solo, con la regla común de todas las apps: la pastilla de los créditos lleva una línea que se
 * llena en 10 s y, al llenarse, empieza el siguiente. Atrás (Esc en Windows) o su aspa la cancelan y la pastilla se queda.
 *
 * Esta es la cuenta. Solo avanza mientras se ve el vídeo, o con el vídeo terminado, y se queda quieta si se está con otra
 * cosa. Mide el tiempo de verdad y no la posición, así que ni adelantar ni ir a otra velocidad la llenan antes.
 */
class CuentaSiguiente(private val duraMs: Long = Avance.CUENTA_S * 1_000L) {

    private var pasadoMs = 0L
    private var antesMs: Long? = null
    private var antesPosMs = 0L

    val llena: Boolean get() = pasadoMs >= duraMs

    /** Los segundos que quedan, redondeados hacia arriba: 10 al empezar y 0 solo cuando está llena. */
    val restanteS: Int get() = ((duraMs - pasadoMs + 999L) / 1_000L).toInt()

    /**
     * Un paso de la cuenta en el instante [ahoraMs], con el vídeo en [posMs]. [viendose]: el vídeo corre (ni en pausa ni
     * cargando). [terminado]: ya no queda vídeo. [quieta]: hay un panel o los controles delante. Un salto del vídeo, hacia
     * cualquier lado, vuelve a dar la cuenta entera; llena ya no se vacía.
     */
    fun paso(ahoraMs: Long, posMs: Long, viendose: Boolean, terminado: Boolean, quieta: Boolean) {
        val antes = antesMs
        antesMs = ahoraMs
        val movido = posMs - antesPosMs
        antesPosMs = posMs
        if (antes == null || llena) return
        val tiempo = (ahoraMs - antes).coerceIn(0L, PASO_MAXIMO_MS)
        if (movido < -SALTO_MS || movido > SALTO_MS + tiempo * VELOCIDAD_MAXIMA) {
            pasadoMs = 0L
            return
        }
        if (!quieta && (viendose || terminado)) pasadoMs = (pasadoMs + tiempo).coerceAtMost(duraMs)
    }

    private companion object {
        /** Si el sistema se queda parado, no cuenta más que esto de una vez. */
        const val PASO_MAXIMO_MS = 1_000L

        /** Lo que se mueve la posición sin que nadie salte (ajustes del reloj del vídeo). */
        const val SALTO_MS = 1_500L
        const val VELOCIDAD_MAXIMA = 4
    }
}

object SiguienteSolo {

    enum class AlTerminar {
        /** No hay siguiente episodio: se sale como siempre. */
        SALIR,

        /** Sale la pastilla con su cuenta y pasa solo. */
        PASAR,

        /** La pastilla se queda esperando a que la toquen. */
        ESPERAR,

        /** Van varios seguidos sin que nadie toque nada, y en vez de pasar se pregunta «¿Sigues viendo?». */
        PREGUNTAR,
    }

    /** Qué hacer cuando toca el siguiente o el vídeo termina. [preguntar]: ya van los seguidos de [SigoAhi.umbral]. */
    fun alTerminar(haySiguiente: Boolean, encendido: Boolean, cancelado: Boolean, preguntar: Boolean = false): AlTerminar = when {
        !haySiguiente -> AlTerminar.SALIR
        !encendido || cancelado -> AlTerminar.ESPERAR
        preguntar -> AlTerminar.PREGUNTAR
        else -> AlTerminar.PASAR
    }

    /**
     * Hasta dónde llega la línea cuando quedan [restanteS] segundos, de 0 a 1. Va un segundo por delante, que es lo que
     * tarda en llegar ahí, y así está llena justo cuando pasa.
     */
    fun avance(restanteS: Int): Float = ((Avance.CUENTA_S - restanteS + 1) / Avance.CUENTA_S.toFloat()).coerceIn(0f, 1f)
}

/**
 * El siguiente episodio de un vídeo, igual en Android y en Windows: qué botón toca y cuándo se pasa. Uno por reproductor;
 * [reiniciar] al cambiar de episodio o de enlace. Quien lo usa llama a [paso] unas cuantas veces por segundo y avisa con [sigoAhi] cada
 * vez que la persona toca algo. [hora], la del reloj de casa, para saber cuándo se pregunta «¿Sigues viendo?».
 */
class SiguienteDelVideo(private val hora: () -> LocalTime = LocalTime::now) {

    /** Lo que toca ahora: el botón (o la pregunta), si hay que pasar ya al siguiente y si hay que salir porque nadie contesta. */
    data class Paso(val oferta: Oferta, val pasar: Boolean = false, val salir: Boolean = false)

    private var cuenta: CuentaSiguiente? = null

    /** Lo que queda para contestar a «¿Sigues viendo?». Va con el reloj, porque el vídeo está en pausa. */
    private var pregunta: CuentaSiguiente? = null

    /** Los episodios que han pasado solos, uno detrás de otro, desde la última vez que alguien tocó algo. */
    private var seguidos = 0
    private var contado = false

    /** Se canceló la cuenta en estos créditos: ya no pasa solo, tampoco al terminar el vídeo. */
    var cancelado = false
        private set

    /** Otro vídeo, o el mismo desde antes de los créditos. Los que van seguidos se siguen contando. */
    fun reiniciar() {
        cuenta = null
        pregunta = null
        cancelado = false
        contado = false
    }

    /** La persona ha tocado algo (la pantalla, el ratón, una tecla, un botón), así que la cuenta de seguidos vuelve a cero. */
    fun sigoAhi() {
        seguidos = 0
    }

    /** Atrás, Esc o el aspa. false si no hay ninguna cuenta en marcha, y entonces la tecla hace lo de siempre. */
    fun cancelar(): Boolean {
        if (cuenta == null) return false
        cuenta = null
        cancelado = true
        sigoAhi()
        return true
    }

    /**
     * Con «Preguntar siempre», se abre la lista de enlaces del siguiente sobre lo que se ve. Se elija o no, este vídeo ya no pasa solo ni
     * vuelve a preguntar, y la pastilla se queda para tocarla.
     */
    fun eligiendo() {
        cuenta = null
        pregunta = null
        cancelado = true
        sigoAhi()
    }

    /**
     * Un paso en el instante [ahoraMs]. [encendido]: el ajuste «Siguiente episodio automático». [viendose], [terminado] y
     * [quieta], como en [CuentaSiguiente.paso].
     */
    fun paso(
        ahoraMs: Long, posMs: Long, durMs: Long, saltos: Saltos, haySiguiente: Boolean, encendido: Boolean,
        viendose: Boolean, terminado: Boolean, quieta: Boolean,
    ): Paso {
        // Preguntado, ya solo cuenta el reloj hasta que se conteste ([reiniciar], con el vídeo siguiente) o se acabe.
        pregunta?.let { return esperar(it, ahoraMs) }
        // Rebobinar por delante de los créditos lo empieza todo de nuevo, también lo cancelado.
        if (!terminado && posMs < (Avance.inicioSiguiente(durMs, saltos) ?: (durMs - FINAL_MS))) reiniciar()
        // Al terminar sale siempre, también si no se sabía dónde (una escena que llega al final).
        val oferta = if (terminado && haySiguiente) Oferta.Siguiente() else Avance.oferta(posMs, durMs, saltos, haySiguiente)
        if (oferta !is Oferta.Siguiente) return Paso(oferta)
        // Con la cuenta ya en marcha no se cambia a la pregunta porque den la una.
        val preguntar = cuenta == null && seguidos >= SigoAhi.umbral(hora())
        val toca = SiguienteSolo.alTerminar(haySiguiente, encendido, cancelado, preguntar)
        if (toca == SiguienteSolo.AlTerminar.PREGUNTAR && !quieta) {
            return esperar(CuentaSiguiente(SigoAhi.ESPERA_S * 1_000L).also { pregunta = it }, ahoraMs)
        }
        if (toca != SiguienteSolo.AlTerminar.PASAR) {
            cuenta = null
            return Paso(oferta)
        }
        val c = cuenta ?: CuentaSiguiente().also { cuenta = it }
        c.paso(ahoraMs, posMs, viendose, terminado, quieta)
        val pasar = c.llena && !quieta
        if (pasar && !contado) {
            contado = true
            seguidos++
        }
        return Paso(Oferta.Siguiente(c.restanteS), pasar = pasar)
    }

    private fun esperar(c: CuentaSiguiente, ahoraMs: Long): Paso {
        c.paso(ahoraMs, posMs = 0L, viendose = true, terminado = false, quieta = false)
        return Paso(Oferta.SiguesViendo(c.restanteS), salir = c.llena)
    }

    private companion object {
        /** Si no se sabe dónde sale la pastilla, por delante de esto ya no pinta nada lo cancelado. */
        const val FINAL_MS = 5_000L
    }
}
