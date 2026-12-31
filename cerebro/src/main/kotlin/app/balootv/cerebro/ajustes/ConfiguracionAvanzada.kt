package app.balootv.cerebro.ajustes

import app.balootv.cerebro.fuentes.AudioDelAnime
import app.balootv.cerebro.fuentes.CalidadAutomatica
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.reproduccion.FuenteSubtitulos
import app.balootv.cerebro.textos.Frases

/**
 * Ajustes › Configuración avanzada (regla común en `docs/ajustes-comunes.md` de la raíz): lo que no hace
 * falta tocar para ver, junto y en grupos. No es un modo: la fila está siempre, la penúltima, y nada se esconde. Los
 * nombres de cada ajuste no cambian (vienen de [CalidadAutomatica], [AudioDelAnime] y
 * `catalogo.OpcionesAvanzadas`); aquí, los grupos y los textos nuevos, los mismos en el móvil y en Windows.
 */
object ConfiguracionAvanzada {

    /** Los grupos, en el orden acordado con la tele. En el móvil y Windows no hay «Buscador». */
    enum class Grupo {
        SUBTITULOS,
        REPRODUCCION,
        CATALOGO,
        MANTENIMIENTO,
        COPIA;

    val titulo: String get() = Frases.ajustes.grupoAvanzado(this)
}

    val EXPLICACION: String get() = Frases.ajustes.explicacionAvanzada

    val FUENTES_SUBTITULOS: String get() = Frases.ajustes.fuentesDeSubtitulos

    /** Qué es y cómo se añade, sin nombrar ningún proveedor ni web. */
    val EXPLICACION_SUBTITULOS: String get() = Frases.ajustes.explicacionSubtitulos

    val CAMPO: String get() = Frases.ajustes.direccionDeSubtitulos
    val AVISO_CAMPO: String get() = Frases.ajustes.avisoDireccionDeSubtitulos
    val SUGERENCIA: String get() = Frases.fuentes.ejemploDireccion
    val ANADIR: String get() = Frases.ajustes.anadir
    val COMPROBANDO: String get() = Frases.ajustes.comprobandoDireccion

    /** «Al pulsar Reproducir», lo primero de Reproducción: Automático de fábrica o Preguntar siempre, que abre la lista de enlaces cada vez. */
    val AL_PULSAR: String get() = Frases.ajustes.alPulsarReproducir
    fun ayudaAlPulsar(contenido: IdiomaContenido): String = Frases.contenido(contenido).alPulsar

    /** Las dos opciones, en su orden; la segunda es la de preguntar. */
    val OPCIONES_AL_PULSAR: List<String> get() = listOf(Frases.ajustes.modoAutomatico, Frases.ajustes.modoPreguntar)

    /** «Siguiente episodio automático», detrás de «Audio del anime». «Saltar intro», resumen y créditos van siempre a mano. */
    val SIGUIENTE_AUTOMATICO: String get() = Frases.ajustes.siguienteAutomatico
    fun ayudaSiguienteAutomatico(tactil: Boolean): String = Frases.ajustes.ayudaSiguienteAutomatico(tactil)

    val REPETIR_PASOS: String get() = Frases.ajustes.repetirPasos
    val AYUDA_REPETIR_PASOS: String get() = Frases.ajustes.ayudaRepetirPasos

    val RESTABLECER_DESCARTADOS: String get() = Frases.ajustes.restablecerEnlaces
    fun ayudaRestablecerDescartados(contenido: IdiomaContenido): String = Frases.contenido(contenido).ayudaRestablecerDescartados
    val SIN_DESCARTADOS: String get() = Frases.ajustes.noHayEnlacesDescartados
    val DESCARTADOS_RESTABLECIDOS: String get() = Frases.ajustes.enlacesRestablecidos

    /** Lo que se dice al pulsar «Restablecer enlaces descartados». [habia]: si quedaba alguno que restablecer. */
    fun avisoRestablecer(habia: Boolean): String = if (habia) DESCARTADOS_RESTABLECIDOS else SIN_DESCARTADOS

    /** La copia de seguridad ([CopiaDeAjustes]): qué lleva y qué no, y que lo cargado sustituye a lo de aquí. */
    val GUARDAR_COPIA: String get() = Frases.ajustes.guardarCopia
    val AYUDA_GUARDAR_COPIA: String get() = Frases.ajustes.ayudaGuardarCopia
    val CARGAR_COPIA: String get() = Frases.ajustes.cargarCopia
    val AYUDA_CARGAR_COPIA: String get() = Frases.ajustes.ayudaCargarCopia

    /** Lo que hay dentro, para el resumen de la fila. [fuentesSubtitulos]: cuántas hay guardadas. */
    data class Valores(
        val fuentesSubtitulos: Int,
        val calidad: CalidadAutomatica,
        val audioAnime: AudioDelAnime,
        val soloEstrenoDigital: Boolean,
        val ocultarVistos: Boolean = false,
        val difuminarSinVer: Boolean = true,
        val contenido: IdiomaContenido = IdiomaContenido.CASTELLANO,
        val siguienteAutomatico: Boolean = true,
        val preguntarSiempre: Boolean = false,
    ) {
        /** Lo cambiado respecto a lo de fábrica, en el orden de la pantalla. */
        val cambios: List<String> get() = listOfNotNull(
            Frases.ajustes.modoPreguntar.takeIf { preguntarSiempre },
            Frases.ajustes.cambioCalidadMaxima.takeIf { calidad == CalidadAutomatica.MAXIMA },
            Frases.contenido(contenido).cambioAnimeDoblado.takeIf { audioAnime == AudioDelAnime.CASTELLANO && AudioDelAnime.seOfrece(contenido) },
            Frases.ajustes.cambioSinSiguiente.takeIf { !siguienteAutomatico },
            Frases.ajustes.cambioEstrenoDigital.takeIf { soloEstrenoDigital },
            Frases.ajustes.cambioSinVisto.takeIf { ocultarVistos },
            Frases.ajustes.cambioSinDifuminar.takeIf { !difuminarSinVer },
        )

        val deFabrica: Boolean get() = cambios.isEmpty()
    }

    /** La fila «Fuentes de subtítulos»: «La de serie» si solo está esa; si no, cuántas. */
    fun resumenFuentesSubtitulos(lista: List<FuenteSubtitulos>): String =
        if (lista.isEmpty() || lista.size == 1 && lista.single().deSerie) Frases.ajustes.laDeSerie else Frases.ajustes.fuentes(lista.size)
}
