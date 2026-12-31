package app.balootv.cerebro.reproduccion

/** Cuándo empieza cada línea de unos subtítulos (SRT, VTT o ASS), en ms, y lo que dice. Lo que no se entiende se salta. */
object HorasSubtitulos {
    private const val HORA = """(?:(\d+):)?(\d{1,2}):(\d{2})[.,](\d{1,3})"""
    private val TIEMPOS = Regex("""^\s*$HORA\s*-->\s*$HORA""")
    private val ASS = Regex("""^Dialogue:\s*[^,]*,\s*$HORA\s*,\s*$HORA\s*,(?:[^,]*,){6}(.*)$""")
    private val DIBUJO = Regex("""\\p[1-9]""")
    private val ETIQUETA = Regex("""<[^>]+>|\{[^}]*\}""")
    private val VTT_APARTE = Regex("""^\s*(NOTE|STYLE|REGION)\b""")

    fun lineas(texto: String): List<Pair<Long, String>> {
        val limpio = texto.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
        return if (limpio.startsWith("Dialogue:") || "\nDialogue:" in limpio) deAss(limpio) else deBloques(limpio)
    }

    private fun deAss(texto: String) = texto.lineSequence().mapNotNull { l ->
        val g = ASS.find(l)?.groupValues ?: return@mapNotNull null
        val dicho = g[9]
        // Los dibujos de ASS («{\p1}m 0 0 l …») no son texto.
        if (DIBUJO.containsMatchIn(dicho)) null else linea(g, dicho.replace("\\N", "\n").replace("\\n", "\n").replace("\\h", " "))
    }.toList()

    private fun deBloques(texto: String) = texto.split(Regex("""\n\s*\n""")).mapNotNull { b ->
        if (VTT_APARTE.containsMatchIn(b)) return@mapNotNull null
        val lineas = b.lines()
        val donde = lineas.indexOfFirst { TIEMPOS.containsMatchIn(it) }
        if (donde < 0) null else linea(TIEMPOS.find(lineas[donde])!!.groupValues, lineas.drop(donde + 1).joinToString("\n"))
    }

    private fun linea(g: List<String>, dicho: String): Pair<Long, String>? {
        val texto = ETIQUETA.replace(dicho, "").trim()
        val desde = ms(g, 1)
        return if (texto.isEmpty() || ms(g, 5) <= desde) null else desde to texto
    }

    /** «5» son 500 ms; «05», 50 ms (las centésimas de ASS). */
    private fun ms(g: List<String>, i: Int): Long =
        (g[i].toLongOrNull() ?: 0) * 3_600_000 + g[i + 1].toLong() * 60_000 + g[i + 2].toLong() * 1_000 + g[i + 3].padEnd(3, '0').toLong()
}
