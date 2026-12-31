package app.balootv.cerebro.textos.ingles

import app.balootv.cerebro.fuentes.AudioDelAnime
import app.balootv.cerebro.fuentes.Motivo
import app.balootv.cerebro.textos.FrasesContenido

private const val ESPANA = "Spanish (Spain)"
private const val LATINOAMERICA = "Spanish (Latin America)"
private const val LATAM = "Spanish (LatAm)"

/**
 * Con la aplicación en inglés, para ver en castellano. Lo que se dice igual para los demás contenidos salvo el idioma que se busca
 * sale de los nombres que recibe, y cada uno cambia lo suyo. En una frase va el nombre entero y, donde no cabe, el corto.
 */
open class FrasesContenidoCastellanoIngles(
    private val idioma: String = ESPANA,
    private val enCorto: String = ESPANA,
    private val otro: String = LATINOAMERICA,
    private val otroEnCorto: String = LATAM,
) : FrasesContenido() {
    override val nombre: String get() = idioma
    override val corto: String get() = enCorto
    override val noEncontrado: String get() = "Not found in $idioma"
    override val soloElOtro: String get() = "Only available in $otro"
    override val soloElOtroTexto: String get() = "Your sources only have a dub in $otro, not in $idioma."
    override val sinAudio: String get() = "Your sources have no audio in $idioma at 1080p or higher."
    override val trasElEstreno: String get() = "It’s usually available a few weeks after release."
    override val verEnVersionOriginal: String get() = "Watch in original version"
    override val dudas: String get() = "“Unconfirmed” links may be in $idioma, in $otro, or only have subtitles."
    override val sinNadaCorto: String get() = "No $enCorto audio for now"
    override val soloElOtroCorto: String get() = "Only in $otroEnCorto"
    override val sinAudioEnEnlace: String get() = "This link has no audio in $idioma."
    override val otroEspanolSinSalto: String get() = "This link is in $otro and there’s no other one in $idioma."
    override val sinAudioSinSalto: String get() = "This link has no audio in $idioma and there’s no other confirmed one."
    override val noEsta: String get() = "Not in $enCorto"
    override val descartado: String get() = "Hidden for not being in $enCorto"
    override val pistaFuentes: String get() = pista("a source with $idioma")
    override fun verPlegados(n: Int): String = "Show $n unconfirmed"
    override val ocultarPlegados: String get() = "Hide unconfirmed"
    override fun pista(falta: String): String =
        "If this happens with many titles, you may be missing $falta. You can add sources in Settings, under Sources."

    protected open val hayEnlaces: String get() = "There are links in $idioma"

    override fun porQueNoEmpieza(motivo: Motivo, servicio: String): String? = when (motivo) {
        Motivo.SOLO_DUDOSO -> "$noEncontrado. $dudas"
        Motivo.SOLO_NO_CACHEADO ->
            "$hayEnlaces at 1080p, but $servicio doesn’t have them ready yet. “Not on $servicio yet” links take a few minutes to become available."
        Motivo.SIN_CALIDAD -> "$hayEnlaces only below 1080p."
        Motivo.SOLO_SIN_CONFIRMAR ->
            "$hayEnlaces, but their names don’t confirm that they’re for this title. Check the title and year before choosing one."
        Motivo.AUN_EN_CINES -> "This movie is only in theaters. These links may be for another movie or a recording made in a theater."
        Motivo.SIN_CASTELLANO, Motivo.SOLO_LATINO -> null
    }

    override fun porQueNoEmpiezaCorto(motivo: Motivo, servicio: String): String = when (motivo) {
        Motivo.AUN_EN_CINES -> "Still in theaters"
        Motivo.SOLO_LATINO -> soloElOtroCorto
        Motivo.SIN_CASTELLANO -> sinNadaCorto
        Motivo.SIN_CALIDAD -> "$enCorto only below 1080p"
        Motivo.SOLO_NO_CACHEADO -> "$enCorto not ready yet on $servicio"
        Motivo.SOLO_DUDOSO -> noEncontrado
        Motivo.SOLO_SIN_CONFIRMAR -> "Unconfirmed links"
    }

    override fun porQueNoSeDescarga(motivo: Motivo?, servicio: String): String = when (motivo) {
        Motivo.SOLO_NO_CACHEADO -> "Not on $servicio yet. Try later or choose another link."
        Motivo.SOLO_DUDOSO -> "No confirmed links in $idioma. Choose one in “Change link”."
        Motivo.SIN_CALIDAD -> "$hayEnlaces only below 1080p. Choose one in “Change link”."
        Motivo.SOLO_SIN_CONFIRMAR -> "The links don’t confirm the title. Choose one yourself in “Change link”."
        Motivo.AUN_EN_CINES -> "It’s still in theaters and isn’t available at home yet."
        Motivo.SOLO_LATINO -> "$soloElOtro."
        Motivo.SIN_CASTELLANO, null -> "$noEncontrado."
    }
    override val buscandoElMejor: String get() = "Finding the best source in $idioma…"
    override val reproducirEligeSolo: String get() = "Play picks the best link in $idioma on its own. Here you can start with whichever you want."

    override val alPulsar: String get() = "Automatic plays the best link in $idioma and, if it fails, the next one. Always ask shows the links so you can choose."

    override fun ayudaAudioDelAnime(v: AudioDelAnime): String = when (v) {
        AudioDelAnime.JAPONES -> animeConSubtitulos
        AudioDelAnime.CASTELLANO -> "Dubbed if there’s a dub and, if not, in Japanese with subtitles"
    }
    override val animeConSubtitulos: String get() = "With $subtitulos subtitles"
    override val cambioAnimeDoblado: String get() = "Anime in $enCorto"
    override val ordenSubtitulos: String
        get() = "They’re checked in this order. Between two subtitles of the same quality, the one higher up is chosen. Subtitles in $primeros and those that match the video always come first."
    override val ayudaRestablecerDescartados: String
        get() = "Shows the links you hid with “Wrong title” or “$noEsta” again. Links hidden automatically or in earlier versions stay hidden."
    /** El idioma de los subtítulos, y cuáles van los primeros. */
    protected open val subtitulos: String get() = idioma
    protected open val primeros: String get() = idioma
}

/** Ver en español latino. */
open class FrasesContenidoLatinoIngles : FrasesContenidoCastellanoIngles(LATINOAMERICA, LATAM, ESPANA, ESPANA) {
    override val subtitulos: String get() = "Spanish"
}

/** Ver en español latino algo que se rodó en español, donde vale cualquier audio español. */
open class FrasesContenidoEspanolIngles : FrasesContenidoCastellanoIngles("Spanish", "Spanish", "another language", "other languages") {
    override val soloElOtro: String get() = noEncontrado
    override val soloElOtroTexto: String get() = sinAudio
    override val soloElOtroCorto: String get() = sinNadaCorto
    override val otroEspanolSinSalto: String get() = sinAudioSinSalto
}

/** Ver en versión original. */
open class FrasesContenidoOriginalIngles : FrasesContenidoCastellanoIngles("the original version", "Original version", "other languages", "other languages") {
    override val noEncontrado: String get() = "Not found in the original version"
    override val soloElOtroTexto: String get() = "Your sources only have dubs, not the original version."
    override val sinAudio: String get() = "Your sources don’t have the original version at 1080p or higher."
    override val dudas: String get() = "“Unconfirmed” links may be a dub."
    override val sinNadaCorto: String get() = "No original version for now"
    override val sinAudioEnEnlace: String get() = "This link doesn’t have the original version."
    override val otroEspanolSinSalto: String get() = sinAudioSinSalto
    override val sinAudioSinSalto: String get() = "This link doesn’t have the original version and there’s no other confirmed one."
    override val noEsta: String get() = "Not in original version"
    override val descartado: String get() = "Hidden for not being in original version"
    override fun verPlegados(n: Int): String =
        if (n == 1) "Show 1 more link, unconfirmed or in another language" else "Show $n more links, unconfirmed or in other languages"
    override val ocultarPlegados: String get() = "Hide links that are unconfirmed or in other languages"
    override val subtitulos: String get() = "English"
    override val primeros: String get() = "English"
}
