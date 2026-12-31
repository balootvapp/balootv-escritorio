package app.balootv.cerebro.fuentes

import app.balootv.cerebro.idioma.IdiomaAplicacion
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.textos.Frases

data class Aviso(val cabecera: String, val titulo: String, val texto: String, val botonVO: String, val detalleVO: String)

/** Textos del aviso «No se ha encontrado en castellano» (antes «Aún no hay versión en castellano»), o en el idioma que se busque. */
object TextoSinCastellano {

    /** [reciente]: es un estreno ([Peticion.estrenoReciente]). En una película de 1952, esperar unas semanas no arregla nada. */
    fun de(
        cabecera: String,
        idiomaOriginal: String?,
        motivo: Motivo?,
        contenido: IdiomaContenido,
        reciente: Boolean,
        rodadaEnEspanol: Boolean = false,
        aplicacion: IdiomaAplicacion = IdiomaAplicacion.CASTELLANO,
    ): Aviso {
        val frases = Frases.contenido(contenido, rodadaEnEspanol)
        val soloElOtro = motivo == Motivo.SOLO_LATINO
        val idioma = idiomaOriginal?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            ?.let(Frases.formatos::idioma)
            ?.takeIf { it.isNotBlank() && !it.equals(idiomaOriginal.trim(), ignoreCase = true) }
        return Aviso(
            cabecera = cabecera,
            titulo = if (soloElOtro) frases.soloElOtro else frases.noEncontrado,
            texto = when {
                soloElOtro -> frases.soloElOtroTexto
                reciente -> "${frases.sinAudio} ${frases.trasElEstreno}"
                else -> frases.sinAudio
            },
            botonVO = frases.verEnVersionOriginal,
            detalleVO = Frases.pistas.run { originalConSubtitulos(idioma, subtitulosEn(contenido, aplicacion)) },
        )
    }
}
