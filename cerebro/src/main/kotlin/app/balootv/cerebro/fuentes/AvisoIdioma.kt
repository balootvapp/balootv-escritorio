package app.balootv.cerebro.fuentes

import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.textos.Frases

/**
 * El aviso del reproductor cuando la fuente que eligió la app resulta no traer el idioma que se busca al leer sus pistas y no queda
 * otra segura a la que saltar: sigue sonando, pero se dice, con «Cambiar enlace» a mano. Lo comparten el
 * móvil y Windows.
 */
object AvisoIdioma {

    /** null si [comprobado] no desmiente el [contenido] que se busca (no hay nada que avisar). */
    fun texto(comprobado: Comprobado, contenido: IdiomaContenido, rodadaEnEspanol: Boolean = false): String? {
        if (!comprobado.desmiente(contenido, rodadaEnEspanol)) return null
        val frases = Frases.contenido(contenido, rodadaEnEspanol)
        return if (comprobado == Comprobado.LATINO || comprobado == Comprobado.CASTELLANO) frases.otroEspanolSinSalto else frases.sinAudioSinSalto
    }

    /** Al saltar a otro enlace o al quedarse con el que eligió la persona. */
    fun sinAudio(contenido: IdiomaContenido, rodadaEnEspanol: Boolean = false): String = Frases.contenido(contenido, rodadaEnEspanol).sinAudioEnEnlace
}
