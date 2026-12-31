package app.balootv.cerebro.fuentes

enum class Hdr { DV, HDR10_PLUS, HDR10, SDR }

/** Formato de audio. La barra (ARC) solo recibe directos AC3 y DTS; el resto se transcodifica a AC-3. */
enum class Audio { AC3, DTS, EAC3, TRUEHD, DTSHD, AAC, OTRO }

enum class Tipo { REMUX, WEBDL, BLURAY, RIP, MICRO, HDTV, DESCONOCIDO }

data class Calidad(
    val alto: Int?,
    val hdr: Hdr,
    val codec: String?,
    val audio: Audio?,
    val tipo: Tipo,
    val bytes: Long?,
    val camara: Boolean,
    /** Dice x265 o x264, los programas con los que se vuelve a comprimir. HEVC, H.265 o AVC los dice también un disco sin tocar. */
    val recodificada: Boolean = false,
)

/** Lee del texto del enlace la resolución, el HDR, el códec, el audio de la pista castellana, el tipo y el tamaño. */
object ClasificadorCalidad {

    private val ALTOS = listOf(
        2160 to Regex("""\b(2160p|4k|uhd)"""),
        1080 to Regex("""\b1080[pi]\b"""),
        720 to Regex("""\b720p\b"""),
        576 to Regex("""\b576p\b"""),
        480 to Regex("""\b480p\b"""),
    )
    private val HDRS = listOf(
        Hdr.DV to Regex("""\b(dv|dovi|dolby ?vision)\b"""),
        Hdr.HDR10_PLUS to Regex("""hdr10(\+|plus)"""),
        Hdr.HDR10 to Regex("""\bhdr(10)?\b"""),
    )
    private val CODECS = listOf(
        "HEVC" to Regex("""\b(x265|h\.?265|hevc)\b"""),
        "AV1" to Regex("""\bav1\b"""),
        "AVC" to Regex("""\b(x264|h\.?264|avc)\b"""),
    )
    // El orden importa cuando dos coinciden en la misma posición: DTS-HD antes que DTS.
    private val AUDIOS = listOf(
        Audio.DTSHD to Regex("""dts[- ]?(hd|x)|dts[- ]?ma\b"""),
        Audio.TRUEHD to Regex("""truehd|atmos"""),
        Audio.EAC3 to Regex("""e-?ac-?3|\bddp|\bdd\+"""),
        Audio.AC3 to Regex("""(?<![a-z-])ac-?3|\bdd5|\bdd 5"""),
        Audio.DTS to Regex("""\bdts\b"""),
        Audio.AAC to Regex("""\baac\b"""),
    )
    private val TIPOS = listOf(
        Tipo.REMUX to Regex("""remux"""),
        Tipo.MICRO to Regex("""micro"""),
        Tipo.WEBDL to Regex("""web[- ]?dl"""),
        Tipo.HDTV to Regex("""\bhdtv\b"""),
        Tipo.RIP to Regex("""rip\b"""),
        Tipo.BLURAY to Regex("""blu-?ray"""),
    )
    private val CAMARA = Regex("""\b(cam|hdcam|ts|telesync|hdts|tc|telecine)\b""")
    private val RECODIFICADA = Regex("""\bx26[45]\b""")
    private val TAMANO = Regex("""(\d+(?:[.,]\d+)?)\s*(tb|gb|mb)\b""")

    fun clasificar(c: Candidato): Calidad {
        val t = c.normalizado
        return Calidad(
            alto = ALTOS.firstOrNull { it.second.containsMatchIn(t) }?.first,
            hdr = HDRS.firstOrNull { it.second.containsMatchIn(t) }?.first ?: Hdr.SDR,
            codec = CODECS.firstOrNull { it.second.containsMatchIn(t) }?.first,
            audio = audioCastellano(t),
            tipo = TIPOS.firstOrNull { it.second.containsMatchIn(t) }?.first ?: Tipo.DESCONOCIDO,
            bytes = c.bytes ?: tamanoDelTexto(t),
            camara = CAMARA.containsMatchIn(t),
            recodificada = RECODIFICADA.containsMatchIn(t),
        )
    }

    /** El primer formato citado tras "castellano"; si no se nombra la pista, el primero del texto. */
    private fun audioCastellano(t: String): Audio? {
        val i = t.indexOf("castellano")
        val ventana = if (i >= 0) t.substring(i, minOf(t.length, i + 30)) else t
        return primerAudio(ventana) ?: if (i >= 0) primerAudio(t) else null
    }

    /**
     * El códec que la etiqueta une al castellano («Castellano AC-3»), o null. Solo cuando el nombre lo atribuye sin
     * ambigüedad a la pista en castellano: un único códec de audio en todo el texto y, si el texto nombra otro idioma
     * (inglés, «dual», «multi», otra bandera…), pegado a la marca del castellano («castellano ac3 5.1», «ac3 [castellano]»).
     * Con varios códecs, o sin saber de qué pista es, null y la etiqueta dice solo «Castellano»: mejor no decirlo que
     * decirlo mal («Castellano DTS» cuando el castellano era AC-3 y el DTS el inglés). Es solo el texto que se
     * enseña: el orden y la elección siguen con [Calidad.audio]. Regla común, sección 4 ter.
     */
    fun audioEtiqueta(c: Candidato): Audio? = audioEtiqueta(c.normalizado, ::otroIdioma, CASTELLANO_PISTA)

    /**
     * Lo mismo con el códec de la pista latina. Ahí el otro idioma puede ser el castellano, y si el códec queda entre los dos
     * («[Castellano AC3][Latino]») no se dice.
     */
    fun audioEtiquetaLatino(c: Candidato): Audio? =
        audioEtiqueta(c.normalizado, { t -> OTRO_QUE_LATINO.containsMatchIn(t) || BANDERA.findAll(t).any { it.value != MEXICO } }, LATINO_PISTA, CASTELLANO_DICHO)

    private fun audioEtiqueta(t: String, otroIdioma: (String) -> Boolean, pista: Regex, salvo: Regex? = null): Audio? {
        val citas = citasAudio(t)
        val audio = citas.map { it.second }.distinct().singleOrNull() ?: return null
        if (!otroIdioma(t)) return audio
        return audio.takeIf { citas.any { (rango, _) -> pegadoALaPista(t, rango, pista) && (salvo == null || !pegadoALaPista(t, rango, salvo)) } }
    }

    /** Todas las citas de un códec de audio, sin solapes («dts-hd» no es también «dts»). «Atmos» no es un códec. */
    private fun citasAudio(t: String): List<Pair<IntRange, Audio>> {
        val todas = AUDIOS_ETIQUETA.withIndex().flatMap { (orden, par) ->
            par.second.findAll(t).map { Triple(it.range, orden, par.first) }.toList()
        }.sortedWith(compareBy({ it.first.first }, { it.second }))
        val citas = mutableListOf<Pair<IntRange, Audio>>()
        for ((rango, _, audio) in todas) {
            if (citas.none { (r, _) -> rango.first <= r.last && r.first <= rango.last }) citas += rango to audio
        }
        return citas
    }

    private val AUDIOS_ETIQUETA = AUDIOS.map { (audio, rx) -> if (audio == Audio.TRUEHD) audio to Regex("""truehd""") else audio to rx }

    /** Otro idioma de audio (o de subtítulos: tampoco se sabe entonces de qué pista es el códec). */
    private const val OTROS =
        """ingles|english|eng|vose|vos|vo|dual|multi|japones|japanese|jap|jpn|frances|french|fre|fra|""" +
            """italiano|italian|ita|aleman|german|ger|deu|catalan|cat|euskera|portugues|portuguese|ruso|russian|rus|""" +
            """coreano|korean|kor|chino|chinese"""
    private val OTRO_IDIOMA = Regex("""\b(?:latino|lat|$OTROS)\b""")
    private val OTRO_QUE_LATINO by lazy { Regex("""\b(?:castellano|cast|esp|spa|$OTROS)\b""") }
    private val BANDERA = Regex("""[\x{1F1E6}-\x{1F1FF}]{2}""")
    private const val ESPANA = "\uD83C\uDDEA\uD83C\uDDF8"
    private val CASTELLANO_PISTA = Regex("""castellano|\bespanol\b|\bspanish\b|\bspa\b|\besp\b|$ESPANA""")
    private const val MEXICO = "\uD83C\uDDF2\uD83C\uDDFD"
    private val LATINO_PISTA by lazy { Regex("""${MarcasLatino.PALABRA.pattern}|$MEXICO""") }
    private val CASTELLANO_DICHO by lazy { Regex("""\b(?:castellano|cast|esp|spa)\b|$ESPANA""") }
    private val SIN_LETRAS = Regex("""[^a-z]{0,15}""")

    private fun otroIdioma(t: String): Boolean =
        OTRO_IDIOMA.containsMatchIn(t) || BANDERA.findAll(t).any { it.value != ESPANA }

    /** El códec en [rango] va junto a una marca de la [pista], sin palabras entre medias. */
    private fun pegadoALaPista(t: String, rango: IntRange, pista: Regex): Boolean = pista.findAll(t).any { m ->
        val entre = when {
            m.range.last < rango.first -> t.substring(m.range.last + 1, rango.first)
            rango.last < m.range.first -> t.substring(rango.last + 1, m.range.first)
            else -> return@any false
        }
        SIN_LETRAS.matches(entre)
    }

    private fun primerAudio(texto: String): Audio? =
        AUDIOS.mapNotNull { (audio, rx) -> rx.find(texto)?.let { it.range.first to audio } }
            .minByOrNull { it.first }?.second

    private fun tamanoDelTexto(t: String): Long? {
        val m = TAMANO.findAll(t).lastOrNull() ?: return null
        val n = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        val factor = when (m.groupValues[2]) { "tb" -> 1e12; "gb" -> 1e9; else -> 1e6 }
        return Math.round(n * factor)
    }
}
