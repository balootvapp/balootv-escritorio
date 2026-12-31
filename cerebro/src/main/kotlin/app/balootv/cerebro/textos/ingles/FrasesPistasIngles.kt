package app.balootv.cerebro.textos.ingles

import app.balootv.cerebro.fuentes.Tipo
import app.balootv.cerebro.idioma.IdiomaAplicacion
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.reproduccion.DescarteSubtitulos
import app.balootv.cerebro.textos.FrasesPistas

open class FrasesPistasIngles : FrasesPistas() {
    override fun tipoCorto(t: Tipo): String? = when (t) {
        Tipo.MICRO -> "Micro"
        Tipo.REMUX -> "Remux"
        Tipo.WEBDL -> "WEB"
        Tipo.BLURAY -> "Blu-ray"
        Tipo.RIP -> "Rip"
        Tipo.HDTV -> "HDTV"
        Tipo.DESCONOCIDO -> null
    }
    override val japonesYCastellano: String get() = "Japanese and Spanish (Spain)"
    override val japonesYLatino: String get() = "Japanese and Spanish (LatAm)"
    override val otrosIdiomas: String get() = "Other languages"
    override fun numerado(nombre: String, n: Int): String = if (n <= 1) nombre else "$nombre $n"
    override fun nombreNumerado(nombre: String, n: Int): String = "$nombre · $n"
    override fun subtitulosEn(contenido: IdiomaContenido, aplicacion: IdiomaAplicacion): String = when {
        contenido == IdiomaContenido.LATINO -> "Spanish"
        contenido == IdiomaContenido.CASTELLANO || aplicacion == IdiomaAplicacion.CASTELLANO -> "Spanish (Spain)"
        aplicacion == IdiomaAplicacion.INGLES -> "English"
        else -> "Spanish"
    }
    override fun forzadosEn(idioma: String): String = "Forced in $idioma"
    override fun noHaySubtitulosEn(idioma: String): String = "No $idioma subtitles"
    override fun noHaySubtitulosCompletosEn(idioma: String): String = "No full $idioma subtitles"
    override fun enlaceSinSubtitulosEn(idioma: String): String = "This link has no $idioma subtitles, and none were found to download."
    override fun japonesConSubtitulos(idioma: String): String = "Japanese · $idioma subtitles"
    override fun originalConSubtitulos(original: String?, idioma: String): String = if (original != null) "$original · $idioma subtitles" else "$idioma subtitles"
    override val japones: String get() = "Japanese"
    override val espanol: String get() = "Spanish"
    override val idiomaPorConfirmar: String get() = "Language unconfirmed"
    override val versionOriginal: String get() = "Original version"
    override val latino: String get() = "Spanish (LatAm)"
    override val castellano: String get() = "Spanish (Spain)"
    override val forzadosEnCastellano: String get() = "Forced in Spanish (Spain)"
    override val delVideo: String get() = "Video"
    override val descargado: String get() = "Downloaded"
    override val traduccionAutomatica: String get() = "Machine translation"
    override fun hayPeroNoValen(n: Int, enIngles: Boolean, pero: String): String =
        "${if (n == 1) "There’s 1" else "There are $n"} in ${if (enIngles) "English" else "Spanish"}, but $pero"
    override fun noValen(d: DescarteSubtitulos, uno: Boolean, todos: Boolean): String {
        val como = when (d) {
            DescarteSubtitulos.LATINOS -> "Latin American"
            DescarteSubtitulos.AUTOMATICOS -> "machine-translated"
            DescarteSubtitulos.INCOMPLETOS -> "incomplete"
            DescarteSubtitulos.LATINOS_AUTOMATICOS -> "Latin American or machine-translated"
            DescarteSubtitulos.LATINOS_INCOMPLETOS -> "Latin American or incomplete"
            DescarteSubtitulos.AUTOMATICOS_INCOMPLETOS -> "machine-translated or incomplete"
            DescarteSubtitulos.TODO -> "Latin American, machine-translated, or incomplete"
        }
        return if (todos) (if (uno) "it’s $como" else "they’re $como") else "${mirados(uno)} ${if (uno) "is" else "are"} $como"
    }
    override fun mirados(uno: Boolean): String = if (uno) "the only one that could be checked" else "the ones that could be checked"
    override fun sinPoderLeer(uno: Boolean): String = if (uno) "it couldn’t be read" else "they couldn’t be read"
    override fun sinNombre(puesto: Int): String = "Track $puesto"
    override val estereo: String get() = "stereo"
    override fun canales(n: Int): String = "$n channels"
    override val mono: String get() = "mono"
}
