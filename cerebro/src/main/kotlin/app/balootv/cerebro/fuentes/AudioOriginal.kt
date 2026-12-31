package app.balootv.cerebro.fuentes

import app.balootv.cerebro.idioma.IdiomaAplicacion
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.idioma.IdiomaPista
import app.balootv.cerebro.reproduccion.Pista

/**
 * Las pistas de audio para ver el contenido en versión original (Android TV, `AudioOriginal.kt`, d5cc04fe). «Originales» son
 * siempre grupos de [IdiomaPista], el principal delante, y ninguno si no se sabe en qué se rodó. Entonces ninguna pista vale más
 * que otra y suena la que el fichero trae por defecto.
 */
internal object AudioOriginal {

    private val COMENTARIO = Regex(
        """comment|comentar|audio ?descri|audiodescri|descriptive|visually impaired|\bdescripci""",
        RegexOption.IGNORE_CASE,
    )

    /** Los comentarios del director o la audiodescripción, si lo dice el nombre de la pista. */
    fun comenta(nombre: String?): Boolean = nombre != null && COMENTARIO.containsMatchIn(nombre)

    /**
     * Qué pista suena al empezar: la que se dice en el idioma original y no es un comentario ni una audiodescripción. Si ninguna
     * lo dice, la que no declara idioma en un enlace que prometía el original. Rodada en varios, primero el principal.
     */
    fun puesto(idioma: String?, nombre: String?, originales: List<String>, idiomaFuente: Idioma?): Int {
        if (originales.isEmpty() || comenta(nombre)) return 0
        return when (IdiomaPista.grupo(idioma)) {
            originales.first() -> 3
            in originales -> 2
            null -> if (idiomaFuente?.let(REGLAS::veredicto) == Veredicto.BUENO) 1 else 0
            else -> 0
        }
    }

    /** Si ninguna se sabe que sea la original, la pista que el fichero trae por defecto o la primera, que no sea de comentarios. */
    fun porDefecto(pistas: List<Pista>): Pista? {
        val valen = pistas.filterNot { it.esComentario || comenta(it.nombre) }
        return valen.firstOrNull { it.porDefecto } ?: valen.firstOrNull()
    }

    /**
     * Lo que dicen todas las pistas juntas: true si está la original, false si todas dicen su idioma y ninguna lo es, y null si
     * queda alguna que no lo dice, si solo la hay de comentarios o si no se sabe el original. [sinDeclarar]: el inglés que dicen
     * puede ser solo que el fichero no dice ninguno.
     */
    fun veredicto(pistas: List<Pista>, originales: List<String>, sinDeclarar: Boolean): Boolean? {
        if (originales.isEmpty() || pistas.isEmpty() || sinDeclarar) return null
        val grupos = pistas.map { IdiomaPista.grupo(it.idioma) }
        return when {
            pistas.indices.any { grupos[it] in originales && !pistas[it].esComentario && !comenta(pistas[it].nombre) } -> true
            grupos.any { it == null || it in originales } -> null
            else -> false
        }
    }

    /** El idioma de la aplicación no cambia lo que se hace con un enlace. */
    private val REGLAS = ReglasContenido.de(IdiomaContenido.VERSION_ORIGINAL, IdiomaAplicacion.CASTELLANO)
}
