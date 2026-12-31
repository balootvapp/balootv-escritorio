package app.balootv.cerebro.fuentes

import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.idioma.IdiomaPista

/** Lo que dice de sí misma una pista de audio. */
internal enum class QueEspanol { LATINO, CASTELLANO, SIN_DECIR_CUAL, SIN_IDIOMA, NINGUNO }

/** Las pistas de audio para ver el contenido en español latino. Ante la duda no se dice latino (Android TV, `AudioLatino.kt`, d5cc04fe). */
internal object AudioLatino {

    private val LATINO = Regex("""\blat\b|\blatin|\blatam\b|mexic|\bamerica|\bhispano""")

    /** Sin código de idioma, «Latin» puede ser latín, «LAT» letón y «America» el inglés: hace falta algo más claro. */
    private val LATINO_CLARO = Regex("""\blatino|\blatam\b|\blatin\W{0,2}americ|\bhispano|\b(?:spanish|espanol)\W{0,3}(?:latin|mexic)|\blatin\W{1,2}(?:spanish|espanol)""")
    private val ESPANA = Regex("""castellano|castilian|espana|\bspain\b|european|europeo|spagna|espagne|spanien""")
    private val NOMBRE_ESPANOL = Regex("""\blatino\b|\bespanol\b|\bcastellano\b""")
    private val REGION = Regex("""^(?:es|spa)-(\w+)""")
    private val REGIONES_DE_ESPANA = setOf("es", "ic", "ea")

    /** Los países de América, el código de toda la región y «es-LA», que se usa por él. */
    private val REGIONES_LATINAS = setOf(
        "419", "la", "mx", "ar", "bo", "cl", "co", "cr", "cu", "do", "ec", "gt", "hn", "ni", "pa", "pe", "pr", "py", "sv", "us", "uy", "ve",
    )

    fun que(idioma: String?, nombre: String?): QueEspanol {
        val codigo = idioma?.trim()?.lowercase()?.replace('_', '-').orEmpty()
        val n = nombre?.let(::normalizar).orEmpty()
        val grupo = IdiomaPista.grupo(codigo)
        if (grupo != null && grupo != "es") return QueEspanol.NINGUNO
        val region = REGION.find(codigo)?.groupValues?.get(1)
        val latina = region in REGIONES_LATINAS || (if (grupo == null) LATINO_CLARO else LATINO).containsMatchIn(n)
        val espanola = region in REGIONES_DE_ESPANA || ESPANA.containsMatchIn(n)
        return when {
            latina && !espanola -> QueEspanol.LATINO
            espanola && !latina -> QueEspanol.CASTELLANO
            grupo == null && !latina -> QueEspanol.SIN_IDIOMA
            else -> QueEspanol.SIN_DECIR_CUAL
        }
    }

    /**
     * Si la pista vale para ver el contenido en latino. Si no dice cuál es, vale lo que se decidió del enlace ([idiomaFuente])
     * o, sin eso, lo que dice su nombre. En una obra rodada en español ([originalEnEspanol]) vale cualquier español.
     */
    fun vale(idioma: String?, nombre: String?, textoFuente: String?, idiomaFuente: Idioma?, originalEnEspanol: Boolean): Boolean =
        when (que(idioma, nombre)) {
            QueEspanol.LATINO -> true
            QueEspanol.CASTELLANO -> originalEnEspanol
            QueEspanol.NINGUNO -> false
            QueEspanol.SIN_DECIR_CUAL -> originalEnEspanol || delEnlace(textoFuente, idiomaFuente) == Veredicto.BUENO
            QueEspanol.SIN_IDIOMA -> delEnlace(textoFuente, idiomaFuente) == Veredicto.BUENO
        }

    /**
     * Qué pista suena al empezar. Primero la que se dice latina. Si no la hay, la que encaje con lo que se sabe del enlace: en
     * uno latino, la que no dice cuál es; en uno castellano o en duda, que solo se pone a mano, su español antes que el inglés.
     */
    fun puesto(idioma: String?, nombre: String?, textoFuente: String?, idiomaFuente: Idioma?, originalEnEspanol: Boolean): Int {
        val que = que(idioma, nombre)
        if (que == QueEspanol.LATINO) return 5
        if (que == QueEspanol.NINGUNO) return 0
        if (originalEnEspanol && que != QueEspanol.SIN_IDIOMA) return 4
        return when (delEnlace(textoFuente, idiomaFuente)) {
            Veredicto.BUENO -> when (que) { QueEspanol.SIN_DECIR_CUAL -> 4; QueEspanol.SIN_IDIOMA -> 3; else -> 0 }
            Veredicto.RESERVA -> when (que) { QueEspanol.CASTELLANO -> 3; QueEspanol.SIN_DECIR_CUAL -> 2; else -> 1 }
            Veredicto.EN_DUDA -> when (que) { QueEspanol.SIN_DECIR_CUAL -> 2; QueEspanol.CASTELLANO -> 1; else -> 0 }
            Veredicto.FUERA, null -> 0
        }
    }

    private fun delEnlace(texto: String?, idioma: Idioma?): Veredicto? = (idioma ?: delNombre(texto))?.let(ReglasLatino::veredicto)

    private fun delNombre(texto: String?): Idioma? = texto?.takeIf { it.isNotBlank() }?.let {
        ClasificadorIdioma.clasificar(Candidato(it, "", true, null, null, null, null), TitulosTmdb(), IdiomaContenido.LATINO)
    }

    /**
     * Lo que dicen todas las pistas juntas: true si alguna se dice latina, false si todas dicen lo suyo y ninguna puede serlo,
     * y null si queda alguna que no aclara cuál es. En una obra rodada en español basta con que alguna sea española.
     *
     * Un fichero puede no decir el idioma y leerse entonces como inglés. Si puede ser eso ([sinDeclarar]), o si una pista
     * inglesa se llama «Latino» o «Español», no se da por hecho que no haya latino.
     */
    fun veredicto(pistas: List<Pair<String?, String?>>, originalEnEspanol: Boolean, sinDeclarar: Boolean): Boolean? {
        val dicen = pistas.map { (idioma, nombre) -> que(idioma, nombre) }
        return when {
            QueEspanol.LATINO in dicen -> true
            originalEnEspanol && (QueEspanol.CASTELLANO in dicen || QueEspanol.SIN_DECIR_CUAL in dicen) -> true
            dicen.isEmpty() || QueEspanol.SIN_DECIR_CUAL in dicen || QueEspanol.SIN_IDIOMA in dicen -> null
            sinDeclarar || pistas.any(::inglesaConNombreEspanol) -> null
            else -> false
        }
    }

    private fun inglesaConNombreEspanol(pista: Pair<String?, String?>): Boolean =
        IdiomaPista.grupo(pista.first) == "en" && NOMBRE_ESPANOL.containsMatchIn(pista.second?.let(::normalizar).orEmpty())
}
