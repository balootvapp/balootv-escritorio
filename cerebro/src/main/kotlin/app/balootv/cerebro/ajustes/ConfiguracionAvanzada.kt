package app.balootv.cerebro.ajustes

import app.balootv.cerebro.fuentes.AudioDelAnime
import app.balootv.cerebro.fuentes.CalidadAutomatica
import app.balootv.cerebro.reproduccion.FuenteSubtitulos

/**
 * Ajustes › Configuración avanzada (regla común en `docs/ajustes-comunes.md` de la raíz): lo que no hace
 * falta tocar para ver, junto y en grupos. No es un modo: la fila está siempre, la penúltima, y nada se esconde. Los
 * nombres de cada ajuste no cambian (vienen de [CalidadAutomatica], [AudioDelAnime] y
 * `catalogo.OpcionesAvanzadas`); aquí, los grupos y los textos nuevos, los mismos en el móvil y en Windows.
 */
object ConfiguracionAvanzada {

    /** Los grupos, en el orden acordado con la tele. En el móvil y Windows no hay «Buscador». */
    enum class Grupo(val titulo: String) {
        SUBTITULOS("Subtítulos"),
        REPRODUCCION("Reproducción"),
        CATALOGO("Catálogo"),
        MANTENIMIENTO("Mantenimiento"),
    }

    const val EXPLICACION = "Lo que no hace falta tocar para ver. Todo viene ya ajustado; cámbialo solo si sabes lo que buscas."

    const val FUENTES_SUBTITULOS = "Fuentes de subtítulos"

    /** Qué es y cómo se añade, sin nombrar ningún proveedor ni web. */
    const val EXPLICACION_SUBTITULOS = "BalooTV trae una fuente de subtítulos de serie. Puedes añadir otras pegando su " +
        "dirección, la que da la página de cada una; algunas piden antes una clave gratuita que pone cada persona. " +
        "Se pregunta a todas a la vez y de ellas solo se usan los subtítulos."

    const val CAMPO = "Dirección de la fuente de subtítulos"
    const val AVISO_CAMPO = "Pega la dirección entera, tal cual te la da su página. Antes de añadirla se comprueba que dé subtítulos."
    const val SUGERENCIA = "https://…/manifest.json"
    const val ANADIR = "Añadir"
    const val COMPROBANDO = "Comprobando la dirección…"

    const val REPETIR_PASOS = "Repetir los primeros pasos"
    const val AYUDA_REPETIR_PASOS = "El servicio, las fuentes y la cuenta, como el primer día"

    const val RESTABLECER_DESCARTADOS = "Restablecer enlaces descartados"
    const val AYUDA_RESTABLECER_DESCARTADOS = "Vuelve a mostrar los que descartaste con «No es este título» o «No está en " +
        "castellano». Los descartados automáticamente o en versiones anteriores siguen ocultos."
    const val SIN_DESCARTADOS = "No hay enlaces descartados"
    const val DESCARTADOS_RESTABLECIDOS = "Enlaces descartados restablecidos"

    /** Lo que se dice al pulsar «Restablecer enlaces descartados». [habia]: si quedaba alguno que restablecer. */
    fun avisoRestablecer(habia: Boolean): String = if (habia) DESCARTADOS_RESTABLECIDOS else SIN_DESCARTADOS

    /** Lo que hay dentro, para el resumen de la fila. [fuentesSubtitulos]: cuántas hay guardadas. */
    data class Valores(
        val fuentesSubtitulos: Int,
        val calidad: CalidadAutomatica,
        val audioAnime: AudioDelAnime,
        val soloEstrenoDigital: Boolean,
        val ocultarVistos: Boolean = false,
        val difuminarSinVer: Boolean = true,
    ) {
        /** Lo cambiado respecto a lo de fábrica, en el orden de la pantalla. */
        val cambios: List<String> get() = listOfNotNull(
            "Calidad máxima".takeIf { calidad == CalidadAutomatica.MAXIMA },
            "Anime en castellano".takeIf { audioAnime == AudioDelAnime.CASTELLANO },
            "Solo con estreno digital".takeIf { soloEstrenoDigital },
            "Sin lo ya visto".takeIf { ocultarVistos },
            "Episodios sin difuminar".takeIf { !difuminarSinVer },
        )

        val deFabrica: Boolean get() = cambios.isEmpty()
    }

    /** La fila «Fuentes de subtítulos»: «La de serie» si solo está esa; si no, cuántas. */
    fun resumenFuentesSubtitulos(lista: List<FuenteSubtitulos>): String = when {
        lista.isEmpty() || lista.size == 1 && lista.single().deSerie -> "La de serie"
        lista.size == 1 -> "1 fuente"
        else -> "${lista.size} fuentes"
    }
}
