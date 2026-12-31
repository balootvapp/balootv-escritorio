package app.balootv.cerebro.textos.ingles

import app.balootv.cerebro.novedades.AppNovedades
import app.balootv.cerebro.novedades.CualNovedad
import app.balootv.cerebro.textos.FrasesNovedades

open class FrasesNovedadesIngles : FrasesNovedades() {
    override fun titulo(c: CualNovedad): String = when (c) {
        CualNovedad.PLATAFORMAS -> "Now available on iOS, Samsung, and LG"
        CualNovedad.IDIOMAS -> "Choose your languages"
        CualNovedad.PERSONAJE -> "The character each actor plays"
        CualNovedad.DEJAR -> "Unfollow a show"
        CualNovedad.SUBTITULOS -> "Subtitles that fix themselves"
        CualNovedad.HISTORIAL -> "History"
    }
    override fun linea(c: CualNovedad, app: AppNovedades): String = when (c) {
        CualNovedad.PLATAFORMAS -> "See how to install BalooTV on each one at balootv.com."
        CualNovedad.IDIOMAS -> "In Settings › Language, one for the app and another for the content."
        CualNovedad.PERSONAJE -> "On the details page, it appears under each name."
        CualNovedad.DEJAR ->
            if (app == AppNovedades.ANDROID) "Press and hold the show in “Episodes this week”, on Home."
            else "Right-click its poster in “Episodes this week”, on Home."
        CualNovedad.SUBTITULOS -> "External subtitles that run early or late are adjusted when playback starts."
        CualNovedad.HISTORIAL -> "Everything you’ve watched, by month, in My list › History. With your Trakt account."
    }
    override val todosLosCambios: String get() = "All the changes, on r/BalooTVes"
    override fun cabecera(version: String): String = "What’s new in BalooTV $version"
    override val entendido: String get() = "Got it"
}
