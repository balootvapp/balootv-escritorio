package app.balootv.cerebro.reproduccion

import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases

/** El botón que se ofrece sobre el vídeo según por dónde va. */
sealed interface Oferta {
    data object Ninguna : Oferta
    /** «Saltar intro», «Saltar resumen» o «Saltar créditos»: salta a [hastaMs]. */
    data class Saltar(val escrito: Escrito, val hastaMs: Long) : Oferta {
        constructor(texto: String, hastaMs: Long) : this(Escrito.fijo(texto), hastaMs)

        val texto: String get() = escrito.texto
    }
    /** «Siguiente episodio». [restanteS]: lo que falta para pasar solo; null, sin cuenta (cancelada, o apagada en Ajustes). */
    data class Siguiente(val restanteS: Int? = null) : Oferta

    /** «¿Sigues viendo?», en lugar de la pastilla ([SigoAhi]). [restanteS]: lo que queda para salir si nadie contesta. */
    data class SiguesViendo(val restanteS: Int) : Oferta
}

/**
 * Reglas de avance del reproductor, sin Android: qué botón se ofrece, cuándo se da por visto y dónde se retoma.
 *
 * Saltos y final siguen la regla común de las tres apps.
 * Idea del final por el último tramo de créditos tomada de NuvioTV (`PlayerNextEpisodeRules.kt`) y
 * Nuvio Arc; escrito aquí a mano, sin copiar código.
 */
object Avance {

    /** Trakt da por visto lo que pasa del 80 %; la app usa el mismo umbral para no contradecirle. */
    const val VISTO = 0.80

    /** Sin créditos de fiar, la cuenta del siguiente episodio empieza a 30 s del final. */
    const val CUENTA_SIN_CREDITOS_MS = 30_000L

    /** Lo que dura la cuenta, en segundos de reloj. */
    const val CUENTA_S = 10

    /** Con un vídeo más corto que esto (o sin duración) no se ofrece nada. */
    const val DURACION_MINIMA_MS = 120_000L

    /** Los créditos tienen que empezar a partir de este punto del vídeo para ser de fiar. */
    const val CREDITOS_DESDE = 0.80

    /** Lo menos que duran unos créditos de fiar. */
    const val CREDITOS_MINIMO_MS = 15_000L

    /** Si tras los créditos queda más que esto, hay algo detrás: valen para saltar, no para el final. */
    const val CREDITOS_HUECO_MS = 60_000L

    /**
     * Lo empezado sale de «Seguir viendo» al llegar a este porcentaje (D39, como la tele). Igual en el móvil y en
     * Windows, y lo que sale en la fila se retoma donde se dejó.
     */
    const val SEGUIR_HASTA = 90.0

    /** Por debajo de este porcentaje se abrió sin llegar a verlo: ni sale en «Seguir viendo» ni lo propone la ficha (C7, como la tele). */
    const val SEGUIR_DESDE = 2.0

    /** Si algo con este [progreso] (en %) está a medias. */
    fun aMedias(progreso: Double): Boolean = progreso >= SEGUIR_DESDE && progreso < SEGUIR_HASTA

    fun visto(posicionMs: Long, duracionMs: Long): Boolean = duracionMs > 0 && posicionMs.toDouble() / duracionMs >= VISTO

    fun progreso(posicionMs: Long, duracionMs: Long): Double =
        if (duracionMs <= 0) 0.0 else (posicionMs.toDouble() / duracionMs * 100).coerceIn(0.0, 100.0)

    /**
     * Dónde empezar con un [progreso] guardado (en %), también al pasar al episodio siguiente. Lo que está a medias ([aMedias], los
     * límites de Android TV), donde se dejó; lo apenas empezado o ya acabado, desde el principio.
     */
    fun retomarEn(progreso: Double?, duracionMs: Long): Long =
        if (progreso == null || duracionMs <= 0 || !aMedias(progreso)) 0 else (progreso / 100 * duracionMs).toLong()

    /**
     * Los créditos que pueden ser de verdad, recortados a la duración: empiezan en el último 20 % y duran al menos
     * 15 s. Si no, son de otra versión o un error y no se usan para nada.
     */
    internal fun creditosValidos(duracionMs: Long, saltos: Saltos): Tramo? {
        val c = saltos.creditos ?: return null
        if (c.desdeMs < duracionMs * CREDITOS_DESDE || c.desdeMs >= duracionMs) return null
        val recortado = Tramo(c.desdeMs, minOf(c.hastaMs, duracionMs))
        return recortado.takeIf { it.hastaMs - it.desdeMs >= CREDITOS_MINIMO_MS }
    }

    /** La escena tras los créditos, si IntroDB la da y cae dentro del vídeo. */
    private fun escena(duracionMs: Long, creditos: Tramo, saltos: Saltos): Tramo? =
        saltos.escena?.takeIf { it.desdeMs > creditos.desdeMs && it.desdeMs < duracionMs }

    /**
     * Los créditos de fiar para el final: válidos, que acaban a menos de un minuto del final y sin escena conocida
     * detrás. Solo entonces la cuenta de «Siguiente» empieza al empezar los créditos.
     */
    private fun creditosFinales(duracionMs: Long, saltos: Saltos): Tramo? {
        val c = creditosValidos(duracionMs, saltos) ?: return null
        if (duracionMs - c.hastaMs >= CREDITOS_HUECO_MS || escena(duracionMs, c, saltos) != null) return null
        return c
    }

    /**
     * El tramo de «Saltar créditos»: desde el inicio de los créditos hasta donde lleva el botón (la escena si se
     * conoce, y si no el fin de los créditos). Solo cuando hay vídeo detrás de los créditos o una escena conocida.
     */
    fun saltoCreditos(duracionMs: Long, saltos: Saltos): Tramo? {
        if (duracionMs < DURACION_MINIMA_MS) return null
        val c = creditosValidos(duracionMs, saltos) ?: return null
        val escena = escena(duracionMs, c, saltos)
        if (escena == null && duracionMs - c.hastaMs < CREDITOS_HUECO_MS) return null
        return Tramo(c.desdeMs, escena?.desdeMs ?: c.hastaMs)
    }

    /**
     * Dónde empieza la cuenta de «Siguiente»: al empezar unos créditos de fiar o 30 s antes del final. Con escena
     * poscréditos conocida, nunca antes de que acabe la escena; si la escena llega al final, no hay cuenta (null) y el
     * siguiente episodio entra al terminar el vídeo.
     */
    fun inicioSiguiente(duracionMs: Long, saltos: Saltos): Long? {
        if (duracionMs < DURACION_MINIMA_MS) return null
        val escena = creditosValidos(duracionMs, saltos)?.let { escena(duracionMs, it, saltos) }
        if (escena != null) return escena.hastaMs.takeIf { it < duracionMs }
        return creditosFinales(duracionMs, saltos)?.desdeMs ?: (duracionMs - CUENTA_SIN_CREDITOS_MS)
    }

    /**
     * El botón que toca en [posicionMs]. [haySiguiente]: es un episodio con otro detrás, ya estrenado. La cuenta del
     * siguiente la lleva [SiguienteDelVideo].
     */
    fun oferta(posicionMs: Long, duracionMs: Long, saltos: Saltos, haySiguiente: Boolean): Oferta {
        if (duracionMs < DURACION_MINIMA_MS) return Oferta.Ninguna
        // Una «intro» o un «resumen» que empiezan en los créditos son un error del dato (Iron Man, por ejemplo).
        val creditos = creditosValidos(duracionMs, saltos)
        fun plausible(t: Tramo) = creditos == null || t.desdeMs < creditos.desdeMs
        saltos.intro?.takeIf(::plausible)?.let { if (posicionMs in it) return Oferta.Saltar(Escrito { Frases.reproductor.saltarIntro }, it.hastaMs) }
        saltos.resumen?.takeIf(::plausible)?.let { if (posicionMs in it) return Oferta.Saltar(Escrito { Frases.reproductor.saltarResumen }, it.hastaMs) }
        saltoCreditos(duracionMs, saltos)?.let { if (posicionMs in it) return Oferta.Saltar(Escrito { Frases.reproductor.saltarCreditos }, it.hastaMs) }
        if (!haySiguiente) return Oferta.Ninguna
        val inicio = inicioSiguiente(duracionMs, saltos) ?: return Oferta.Ninguna
        return if (posicionMs < inicio) Oferta.Ninguna else Oferta.Siguiente()
    }
}

/**
 * Cuándo se ve el botón de saltar: 10 s desde que aparece su tramo, y después solo mientras se ven los controles.
 * «Siguiente episodio» no se esconde. Se le pasa la hora en cada llamada para poder probarlo sin reloj.
 */
class VisibilidadSalto {
    private var actual: Oferta.Saltar? = null
    private var desdeMs = 0L

    fun visible(oferta: Oferta, controles: Boolean, ahoraMs: Long): Boolean = when (oferta) {
        Oferta.Ninguna -> { actual = null; false }
        is Oferta.Siguiente, is Oferta.SiguesViendo -> { actual = null; true }
        is Oferta.Saltar -> {
            if (oferta != actual) { actual = oferta; desdeMs = ahoraMs }
            controles || ahoraMs - desdeMs < VISIBLE_MS
        }
    }

    companion object {
        const val VISIBLE_MS = 10_000L
    }
}
