package app.balootv.escritorio.reproductor

import app.balootv.cerebro.reproduccion.VistoDeVerdad

/**
 * Qué se avisa a la cuenta (Trakt o SIMKL) con cada estado de mpv, con la regla común de [VistoDeVerdad]: abrir un
 * vídeo y salir sin haber visto cinco segundos no avisa del «empezar» ni sube pausa ni punto, que dejarían el título
 * como recién visto en todos los aparatos. Es lo mismo que hace el reproductor del móvil.
 */
internal class AvisosDeVisto {
    enum class Aviso { EMPEZAR, PAUSAR }

    private var visto = VistoDeVerdad()
    private var arrancado = false

    /** Otro enlace del mismo título: lo visto sigue contando; dónde arranca se toma otra vez. */
    fun otroEnlace() {
        arrancado = false
    }

    /** Otro episodio: lo visto del anterior no cuenta para este. */
    fun otroTitulo() {
        visto = VistoDeVerdad()
        arrancado = false
    }

    /**
     * El vídeo ya está abierto, en [posicionS] y con o sin [pausa] ([pausaAntes], la del estado anterior). Devuelve lo
     * que hay que avisar ahora, o null. mpv da un cero antes de colocarse donde se reanuda: el arranque es la primera
     * posición que no es cero.
     */
    fun estado(posicionS: Double, pausa: Boolean, pausaAntes: Boolean): Aviso? {
        val ms = (posicionS * 1000).toLong()
        if (!arrancado) {
            if (ms <= 0) return null
            visto.arrancar(ms, sigue = true)
            arrancado = true
        }
        val empieza = visto.mirar(ms)
        if (empieza && !pausa) return Aviso.EMPEZAR
        // En pausa, el «empezar» que tocaba lo da la vuelta de la pausa.
        if (!visto.cuenta || pausa == pausaAntes) return null
        return if (pausa) Aviso.PAUSAR else Aviso.EMPEZAR
    }

    /** Al dejar el vídeo en [posicionS]: true si se ha visto algo y hay que subir el punto. */
    fun alSalir(posicionS: Double): Boolean {
        if (arrancado) visto.mirar((posicionS * 1000).toLong())
        return visto.cuenta
    }
}
