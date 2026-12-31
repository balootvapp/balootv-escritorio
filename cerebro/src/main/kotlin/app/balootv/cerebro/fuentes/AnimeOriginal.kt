package app.balootv.cerebro.fuentes

import app.balootv.cerebro.idioma.IdiomaContenido

/**
 * El anime en versión original: siempre en japonés, diga lo que diga «Audio del anime». Lo que solo trae un doblaje no entra,
 * tampoco el inglés, que [ClasificadorAnime] deja pasar porque buscando castellano no estorba.
 */
internal object AnimeOriginal {

    internal val DOBLADO = Regex("""\b(?:dub|dubs|dubbed|doblad[oa]|doublage|vf)\b""")

    fun audio(c: Candidato): AudioAnime {
        val audio = ClasificadorAnime.audio(c, IdiomaContenido.VERSION_ORIGINAL)
        if (audio == AudioAnime.SOLO_DOBLAJE || ClasificadorAnime.pistasMarcadas(c)?.let(ClasificadorAnime::banderas)?.isNotEmpty() == true) return audio
        val nombre = IdiomasDelNombre.leer(c.texto, TitulosTmdb())
        return when {
            nombre.varios -> AudioAnime.DUAL
            "ja" in nombre.idiomas -> if (nombre.idiomas.size > 1) AudioAnime.DUAL else AudioAnime.JAPONES
            DOBLADO.containsMatchIn(c.normalizado) -> AudioAnime.SOLO_DOBLAJE
            audio != AudioAnime.SIN_DATOS -> audio
            nombre.idiomas.isNotEmpty() -> AudioAnime.SOLO_DOBLAJE
            else -> audio
        }
    }

    private const val REINO_UNIDO = "🇬🇧"
    private const val ESTADOS_UNIDOS = "🇺🇸"
    internal val SUBS_INGLES = Regex("""\b(?:eng(?:lish)?[ ._-]?sub(?:s|bed|titles?)?|sub(?:s|bed|titles?)?[ ._-]?eng(?:lish)?|subbed)\b""")
    internal val VARIOS_SUBS = Regex("""\bmulti(?:ple)?[ ._-]?sub(?:s|bed|titles?)?\b""")
    private val INGLES = Regex("""\b(?:eng|english)\b""")

    /** Los subtítulos ingleses que trae dentro: 1 si los dice y 0 si no. */
    fun subtitulosIngleses(c: Candidato): Int {
        ClasificadorAnime.subtitulosMarcados(c)?.let { return if (REINO_UNIDO in it || ESTADOS_UNIDOS in it) 1 else 0 }
        val t = c.normalizado
        return if (SUBS_INGLES.containsMatchIn(t) || VARIOS_SUBS.containsMatchIn(t) && INGLES.containsMatchIn(t)) 1 else 0
    }
}
