package app.balootv.cerebro.fuentes

import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.textos.Frases

/**
 * Por qué BalooTV no ha empezado solo, para la cabecera de "Cambiar enlace" (nunca una lista sin
 * explicación). Con los nombres de la pantalla táctil del móvil, no los del mando. Sin castellano en absoluto se usa el aviso de `TextoSinCastellano`.
 * «Castellano» es aquí el idioma que se busca ([IdiomaContenido]).
 */
object TextoSinEleccion {

    /** [servicio]: el nombre del servicio en uso («TorBox», «Real-Debrid», «Premiumize», «AllDebrid»). */
    fun de(motivo: Motivo?, contenido: IdiomaContenido, servicio: String = "TorBox", rodadaEnEspanol: Boolean = false): String? =
        motivo?.let { Frases.contenido(contenido, rodadaEnEspanol).porQueNoEmpieza(it, servicio) }

    /**
     * Al final del aviso sin castellano (o sin ningún enlace): puede que lo que falte sea una fuente. Lo pidió un
     * usuario que no sabía qué fuente le faltaba ni dónde ponerla. Va con un botón a Ajustes › Fuentes.
     */
    fun pistaFuentes(contenido: IdiomaContenido, rodadaEnEspanol: Boolean = false): String =
        Frases.contenido(contenido, rodadaEnEspanol).pistaFuentes

    /** El texto del fallo y si lleva el botón «Ir a Fuentes». */
    data class Causa(val texto: String, val irAFuentes: Boolean)

    /**
     * Por qué no ha empezado solo, en el reproductor: lo de [de] si hay algo que elegir a mano; si no hay castellano (o
     * no hay nada), el aviso de `TextoSinCastellano` con [pistaFuentes] y el botón a Fuentes. [reciente]: si es un estreno.
     */
    fun causa(
        titulo: String, motivo: Motivo?, contenido: IdiomaContenido, reciente: Boolean, servicio: String = "TorBox", rodadaEnEspanol: Boolean = false,
    ): Causa {
        de(motivo, contenido, servicio, rodadaEnEspanol)?.let { return Causa(it, irAFuentes = false) }
        val a = TextoSinCastellano.de(titulo, null, motivo, contenido, reciente, rodadaEnEspanol)
        return Causa("${a.titulo}. ${a.texto} ${pistaFuentes(contenido, rodadaEnEspanol)}", irAFuentes = true)
    }

    /** El porqué en pocas palabras, bajo el botón Reproducir de la ficha cuando no hay fuente que arranque sola. */
    fun corto(motivo: Motivo, contenido: IdiomaContenido, servicio: String = "TorBox", rodadaEnEspanol: Boolean = false): String =
        Frases.contenido(contenido, rodadaEnEspanol).porQueNoEmpiezaCorto(motivo, servicio)
}
