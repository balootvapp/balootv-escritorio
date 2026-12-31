package app.balootv.cerebro.fuentes

import app.balootv.cerebro.idioma.IdiomaContenido

/**
 * ¿La pista de audio que suena es castellano? Sirve al reproductor para poner solo subtítulos forzados
 * cuando el audio ya está en castellano. Muchas publicaciones españolas no etiquetan el idioma de la pista
 * ("und"): entonces decide el nombre del fichero, con el mismo clasificador que eligió la fuente.
 */
object AudioCastellano {

    // «Spanish [Latinoamericano]», «Latin American», «Español (México)», «Mexicano», «Hispano»: la latina se llama de
    // muchas formas.
    private val LATINO = Regex("""\blat\b|\blatin|\blatam\b|mexic|\bamerica|\bhispano""")
    private val DE_ESPANA = Regex("""castellano|espana|\bspain\b|european|europeo|castilian""")
    private val CASTELLANO = Regex("""castellano|castilian|espana|\bespanol\b|\bspanish\b""")
    internal val SIN_IDIOMA = setOf("", "und", "unknown", "mul", "zxx")

    /** `idiomaFuente`: lo que el motor decidió de este enlace (RegistroIdioma), si lo sabe; manda sobre el nombre. */
    fun esCastellano(idiomaPista: String?, nombrePista: String?, textoFuente: String?, idiomaFuente: Idioma? = null): Boolean {
        val idioma = idiomaPista?.trim()?.lowercase()?.replace('_', '-').orEmpty()
        val nombre = nombrePista?.let(::normalizar).orEmpty()
        if (LATINO.containsMatchIn(nombre) || idioma.endsWith("419") || idioma.endsWith("-mx")) return false
        if (idioma == "es" || idioma == "spa" || idioma == "es-es" || idioma == "spa-es") return true
        if (CASTELLANO.containsMatchIn(nombre)) return true
        if (idioma !in SIN_IDIOMA) return false
        if (idiomaFuente != null) return idiomaFuente == Idioma.CASTELLANO_SEGURO || idiomaFuente == Idioma.CASTELLANO_PROBABLE
        if (textoFuente.isNullOrBlank()) return false
        val fuente = Candidato(textoFuente, "", true, null, null, null, null)
        return ClasificadorIdioma.clasificar(fuente, TitulosTmdb(), IdiomaContenido.CASTELLANO) in setOf(Idioma.CASTELLANO_SEGURO, Idioma.CASTELLANO_PROBABLE)
    }

    /**
     * La pista se dice de España por su idioma (`es-ES`) o su nombre («Castellano», «España», «Spain», «European»,
     * «Castilian»). Entre varias en español, esta gana a una «spa» sin nombre, que puede ser la latina.
     */
    fun deEspana(idiomaPista: String?, nombrePista: String?): Boolean {
        val idioma = idiomaPista?.trim()?.lowercase()?.replace('_', '-').orEmpty()
        return idioma == "es-es" || idioma == "spa-es" || DE_ESPANA.containsMatchIn(nombrePista?.let(::normalizar).orEmpty())
    }
}
