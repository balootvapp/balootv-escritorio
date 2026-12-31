package app.balootv.cerebro.reproduccion

import app.balootv.cerebro.fuentes.normalizar
import app.balootv.cerebro.idioma.IdiomaPista

/**
 * Las pistas del propio vídeo que sirven para medir unos subtítulos de fuera, de mejor a peor: primero la castellana, luego la inglesa y
 * después las demás, que al traducir se mantiene cuándo se habla. Las de imagen, solo si no sirve ninguna de texto. Como
 * `relojesDelVideo` de `balootv-web`.
 */
object RelojesDelVideo {
    class Reloj(val idioma: String?, val deImagen: Boolean, val reloj: RelojSubtitulos)

    private const val MAXIMO = 2
    /** Por debajo de esta parte de la que más líneas tiene, son unos forzados. */
    private const val PARTE_ESCASA = 0.3
    /** Con menos líneas por minuto no pueden ser los completos, aunque no haya otra con la que comparar. */
    private const val LINEAS_POR_MINUTO = 1
    /** Desde estas hay diálogo de principio a fin, y solo se compara con las de su idioma: otra puede llevar muchas más por los carteles. */
    private const val LINEAS_DE_DIALOGO_POR_MINUTO = 6

    private val COMENTARIOS = Regex("coment|comment")
    private val PARA_SORDOS = Regex("""\bsdh\b|\bcc\b|hearing|sordos""")
    private val LATINO = Regex("latin|419|mexic")

    fun de(pistas: List<PistaDelMkv>, duracionMs: Long): List<Reloj> =
        entre(pistas.filterNot { it.deImagen }, duracionMs).ifEmpty { entre(pistas.filter { it.deImagen }, duracionMs) }

    private fun entre(pistas: List<PistaDelMkv>, duracionMs: Long): List<Reloj> {
        // En los discos es corriente una pista con lo que comenta el director, que habla a otras horas.
        val habladas = pistas.filterNot { COMENTARIOS.containsMatchIn(normalizar(it.nombre.orEmpty())) }
        return habladas.filter { it.horas.size >= RelojesSubtitulos.LINEAS && !escasa(it, habladas, duracionMs / 60_000.0) }
            .sortedBy(::puesto).take(MAXIMO).map { Reloj(grupo(it), it.deImagen, RelojSubtitulos(casa = true, horas = it.horas)) }
    }

    private fun grupo(p: PistaDelMkv) = IdiomaPista.grupo(p.idioma)

    private fun escasa(p: PistaDelMkv, todas: List<PistaDelMkv>, minutos: Double): Boolean {
        val n = p.horas.size
        if (n < minutos * LINEAS_POR_MINUTO) return true
        val conQuien = if (minutos > 0 && n >= minutos * LINEAS_DE_DIALOGO_POR_MINUTO) todas.filter { grupo(it) == grupo(p) } else todas
        return n < conQuien.maxOf { it.horas.size } * PARTE_ESCASA
    }

    private fun puesto(p: PistaDelMkv): Int {
        val nombre = normalizar(p.nombre.orEmpty())
        val latino = LATINO.containsMatchIn(nombre) || LATINO.containsMatchIn(p.idioma.orEmpty().lowercase())
        val deIdioma = when (grupo(p)) {
            "es" -> if (latino) 4 else 0
            "en" -> 2
            else -> 6
        }
        return deIdioma + if (PARA_SORDOS.containsMatchIn(nombre)) 1 else 0
    }
}
