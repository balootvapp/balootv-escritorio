package app.balootv.cerebro.fuentes

import app.balootv.cerebro.idioma.IdiomaContenido

/**
 * Lo que se lee en un enlace de anime para verlo en español latino: si trae doblaje latino y si trae subtítulos que valgan.
 * Va aparte de [ClasificadorAnime] para que el castellano no prepare nada de esto.
 *
 * En anime muchas fuentes ponen en una sola lista las banderas del audio y las de los subtítulos, así que una 🇲🇽 suelta no
 * promete doblaje: hace falta la palabra, la lista de audios (🎙) o que sea el único idioma de la publicación (🌐).
 */
internal object AnimeLatino {

    private const val MEXICO = "🇲🇽"
    private const val ESPANA = "🇪🇸"

    /** Desde que se habla de subtítulos hasta el final del trozo, los idiomas son los suyos («Multi-Subs [LAT]», «VOSE Latino»). */
    private val TRAS_LOS_SUBTITULOS = Regex("""\b(?:multi(?:ple)?[ ._-]?sub(?:s|bed|titles?)?|subtitulad[oa]s?|vose)\b(?:\W{0,3}[(\[][^)\]\n]*)?[^\n/|]*""", RegexOption.IGNORE_CASE)

    private val LATINO_SUBTITULADO = Regex(MarcasLatino.LATINO_SUBTITULADO.pattern, RegexOption.IGNORE_CASE)

    /** Dicho así es del audio, esté donde esté. */
    private val AUDIO_DICHO = Regex("""\b(?:dual|audio)\W{0,3}lat(?:ino|am)?\b(?!\W?subs?\b)|\bduallat\b""")
    private val DUAL = Regex("""\bdual\b""")

    private val SUBS_ESPANOL = Regex("""\b(vose|subtitulado|subs? esp(anol)?|sub spa|subs? castellano)\b""")
    private val VARIOS_SUBS = Regex("""\b(multiple subtitles?|multi subs?|multisubs?)\b""")
    /** «SPA-LA», como distinguen las listas de subtítulos el latino. */
    private val DE_LATINOAMERICA = Regex("""\b(?:spa|esp|es)[-_]la\b""")
    private val ESPANOL = Regex("""\b(spa|esp|spanish|espanol|castellano)\b""")

    /** Como [ClasificadorAnime.audio], salvo que un «Dual» que solo dice español tras 🌐 es japonés y ese doblaje. */
    fun audio(c: Candidato): AudioAnime {
        val audio = ClasificadorAnime.audio(c, IdiomaContenido.LATINO)
        if (audio != AudioAnime.SOLO_DOBLAJE || ClasificadorAnime.pistasMarcadas(c) != null || !DUAL.containsMatchIn(c.normalizado)) return audio
        val origen = ClasificadorAnime.origenMarcado(c)
        return if (origen.isNotEmpty() && origen.all { it == MEXICO || it == ESPANA }) AudioAnime.DUAL else audio
    }

    /** ¿Trae doblaje latino? Ante la duda, no. Ni el letón, ni una web .lat, ni unos subtítulos latinos cuentan. */
    fun doblaje(c: Candidato): Boolean {
        if (!MarcasLatino.PISTA.containsMatchIn(c.normalizado)) return false
        ClasificadorAnime.pistasMarcadas(c)?.let { pistas ->
            // Una publicación «Dual-Lat» marca con 🇪🇸 el latino.
            if (ClasificadorAnime.banderas(pistas).isNotEmpty()) return MEXICO in pistas || (ESPANA in pistas && loDice(c))
        }
        val origen = ClasificadorAnime.origenMarcado(c)
        return (origen.isNotEmpty() && origen.all { it == MEXICO }) || loDice(c)
    }

    private fun loDice(c: Candidato): Boolean {
        if (AUDIO_DICHO.containsMatchIn(c.normalizado)) return true
        val sinSubtitulos = c.copy(texto = c.texto.replace(LATINO_SUBTITULADO, " ").replace(TRAS_LOS_SUBTITULOS, " "))
        return SenalesEnlace(sinSubtitulos, TitulosTmdb(), IdiomaContenido.LATINO).enLatino.let { it.palabra || it.otraForma }
    }

    /** Los subtítulos en español que trae dentro: 2 si son latinos, 1 si solo se sabe que son españoles y 0 si no se sabe. */
    fun subtitulos(c: Candidato): Int {
        val latina = doblaje(c)
        ClasificadorAnime.subtitulosMarcados(c)?.let { subs ->
            return if (MEXICO in subs || (ESPANA in subs && latina)) 2 else if (ESPANA in subs) 1 else 0
        }
        if (MarcasLatino.SUBTITULOS_LATINOS.containsMatchIn(c.normalizado)) return 2
        val t = ClasificadorIdioma.palabras(c.texto, IdiomaContenido.LATINO)
        val varios = VARIOS_SUBS.containsMatchIn(t)
        val nombre = c.normalizado.replace(MarcasLatino.NO_DICE_IDIOMA, " ")
        val diceLatino = latina || DE_LATINOAMERICA.containsMatchIn(nombre) ||
            (MarcasLatino.PALABRA.containsMatchIn(nombre) && !MarcasLatino.LETON.containsMatchIn(nombre))
        val enEspanol = SUBS_ESPANOL.containsMatchIn(t)
        return when {
            diceLatino && (varios || enEspanol) -> 2
            enEspanol || (varios && ESPANOL.containsMatchIn(t)) -> 1
            else -> 0
        }
    }

    /**
     * El idioma del enlace según su nombre, para sus pistas: LATINO si promete el doblaje, lo que diga la tabla si es
     * castellano y, si no, DUDOSO, porque en anime que el nombre no diga nada es lo normal.
     */
    fun idioma(c: Candidato, titulos: TitulosTmdb): Idioma =
        when (val idioma = ClasificadorIdioma.clasificar(c, titulos, IdiomaContenido.LATINO)) {
            Idioma.LATINO -> if (doblaje(c)) idioma else Idioma.DUDOSO
            Idioma.CASTELLANO_SEGURO, Idioma.CASTELLANO_PROBABLE -> idioma
            else -> Idioma.DUDOSO
        }

    /**
     * Cuánto conviene que una pista suene al empezar. Con el doblaje pedido, la que se dice latina o, en un enlace que lo
     * promete, la «spa» sin más; nunca la castellana. Si no hay japonesa ([sinJapones]) es que se puso un doblaje a mano,
     * y entonces su español, el que sea, va antes que el inglés.
     */
    fun puestoDoblaje(idioma: String?, nombre: String?, textoFuente: String?, pedido: Boolean, sinJapones: Boolean): Int {
        if (!pedido && !sinJapones) return 0
        return when (AudioLatino.que(idioma, nombre)) {
            QueEspanol.LATINO -> 4
            QueEspanol.SIN_DECIR_CUAL -> if (textoFuente != null && idioma(enlace(textoFuente), TitulosTmdb()) == Idioma.LATINO) 3 else if (sinJapones) 2 else 0
            QueEspanol.CASTELLANO -> if (sinJapones) 1 else 0
            QueEspanol.SIN_IDIOMA, QueEspanol.NINGUNO -> 0
        }
    }

    fun enlace(texto: String) = Candidato(texto, "", true, null, null, null, null)
}
