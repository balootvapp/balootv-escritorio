package app.balootv.cerebro.fuentes

/**
 * Por qué BalooTV no ha empezado solo, para la cabecera de "Cambiar fuente" (nunca una lista sin
 * explicación). Con los nombres de la pantalla táctil del móvil, no los del mando. Sin castellano en absoluto se usa el aviso de `TextoSinCastellano`.
 */
object TextoSinEleccion {

    /** [servicio]: el nombre del servicio en uso («TorBox», «Real-Debrid», «Premiumize», «AllDebrid»). */
    fun de(motivo: Motivo?, servicio: String = "TorBox"): String? = when (motivo) {
        Motivo.SOLO_DUDOSO ->
            "$NO_ENCONTRADO, así que no he empezado solo. Debajo tienes lo demás por si quieres probar: lo que está " +
                "«En duda» puede ser castellano, latino o venir solo con subtítulos."
        Motivo.SOLO_NO_CACHEADO ->
            "Hay castellano a 1080p, pero $servicio aún no lo tiene listo, así que no he empezado solo. " +
                "Las que dicen «Aún no está en $servicio» tardan unos minutos en estar disponibles."
        Motivo.SIN_CALIDAD -> "Solo hay castellano por debajo de 1080p, así que no he empezado solo."
        Motivo.SOLO_SIN_CONFIRMAR ->
            "Hay castellano, pero el nombre de estos enlaces no deja claro que sean lo que has pedido, así que no he " +
                "empezado solo. Mira el título y el año antes de elegir uno."
        Motivo.AUN_EN_CINES ->
            "Esta película aún no ha salido en casa, solo en cines: estos enlaces pueden ser de otra película o una " +
                "grabación, así que no he empezado solo."
        Motivo.SIN_CASTELLANO, Motivo.SOLO_LATINO, null -> null
    }

    /**
     * Al final del aviso sin castellano (o sin ningún enlace): puede que lo que falte sea una fuente. Lo pidió un
     * usuario que no sabía qué fuente le faltaba ni dónde ponerla. Va con un botón a Ajustes › Fuentes.
     */
    const val PISTA_FUENTES = "Si te pasa con muchos títulos, puede que te falte una fuente con castellano. " +
        "Se añaden en Ajustes, en Fuentes."

    /** El aviso cuando no hay ningún castellano seguro (regla común, sección 4). */
    const val NO_ENCONTRADO = "No se ha encontrado en castellano"

    /** El texto del fallo y si lleva el botón «Ir a Fuentes». */
    data class Causa(val texto: String, val irAFuentes: Boolean)

    /**
     * Por qué no ha empezado solo, en el reproductor: lo de [de] si hay algo que elegir a mano; si no hay castellano (o
     * no hay nada), el aviso de `TextoSinCastellano` con [PISTA_FUENTES] y el botón a Fuentes.
     */
    fun causa(titulo: String, motivo: Motivo?, servicio: String = "TorBox"): Causa {
        de(motivo, servicio)?.let { return Causa(it, irAFuentes = false) }
        val a = TextoSinCastellano.de(titulo, null, motivo)
        return Causa("${a.titulo}. ${a.texto} $PISTA_FUENTES", irAFuentes = true)
    }

    /** El porqué en pocas palabras, bajo el botón Reproducir de la ficha cuando no hay fuente que arranque sola. */
    fun corto(motivo: Motivo, servicio: String = "TorBox"): String = when (motivo) {
        Motivo.AUN_EN_CINES -> "Aún en cines"
        Motivo.SOLO_LATINO -> "Solo en latino"
        Motivo.SIN_CASTELLANO -> "Sin castellano todavía"
        Motivo.SIN_CALIDAD -> "Castellano solo por debajo de 1080p"
        Motivo.SOLO_NO_CACHEADO -> "Castellano aún sin preparar en $servicio"
        Motivo.SOLO_DUDOSO -> NO_ENCONTRADO
        Motivo.SOLO_SIN_CONFIRMAR -> "Enlaces sin confirmar: elige a mano"
    }
}
