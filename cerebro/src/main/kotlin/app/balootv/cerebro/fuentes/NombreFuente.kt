package app.balootv.cerebro.fuentes

import app.balootv.cerebro.servicio.Servicio
import app.balootv.cerebro.servicio.siglas

/**
 * El nombre de una fuente en corto, para enseñarlo en una fila: el que trae su manifiesto (el que instaló el usuario,
 * leído en el aparato; nunca uno escrito en el código), sin lo que solo dice el servicio o repite la app. Se quitan
 * las marcas entre corchetes («[TB+]», «[RD]»), el «(2)» de los nombres repetidos, y el nombre o la sigla de un
 * servicio al final («· TorBox», «| AllDebrid», «RD»). Lo que se corta por largo lo hace la fila.
 * Como en la app de Android TV (`NombreFuente.kt`).
 */
object NombreFuente {

    private val CORCHETES = Regex("""\s*\[[^\]]*]\s*""")
    private val REPETIDO = Regex("""\s*\(\d+\)\s*$""")
    private val SEPARADOR_FINAL = Regex("""[\s·|:\-–—+]+$""")
    private val SEPARADOR_INICIAL = Regex("""^[\s·|:\-–—+]+""")

    // El servicio al final, entre paréntesis o tras un separador: «Fuente (TorBox)», «Fuente · TB».
    private val SERVICIO_FINAL: List<Regex> = Servicio.entries.flatMap { s ->
        listOf(s.nombre, s.nombre.replace("-", ""), s.nombre.replace("-", " "), s.siglas).distinct().map { marca ->
            Regex("""(^|[\s·|:\-–—(])\(?${Regex.escape(marca)}\)?\+?$""", RegexOption.IGNORE_CASE)
        }
    }

    /** Como se enseña: con el nombre que le puso el usuario o el de su manifiesto ([NombresPropios]) o, sin ellos, el suyo [corto]. */
    fun visible(nombre: String?): String = NombresPropios.actual[nombre] ?: corto(nombre)

    fun corto(nombre: String?): String {
        val original = nombre?.trim().orEmpty()
        var t = original.replace(CORCHETES, " ").replace(REPETIDO, "").trim()
        var cambio = true
        while (cambio) {
            cambio = false
            for (r in SERVICIO_FINAL) {
                val m = r.find(t) ?: continue
                val resto = t.substring(0, m.range.first + m.groupValues[1].length).replace(SEPARADOR_FINAL, "").trim()
                if (resto.isNotEmpty()) { t = resto; cambio = true }
            }
        }
        t = t.replace(SEPARADOR_FINAL, "").replace(SEPARADOR_INICIAL, "").replace(Regex("""\s+"""), " ").trim()
        return t.ifEmpty { original }
    }
}
