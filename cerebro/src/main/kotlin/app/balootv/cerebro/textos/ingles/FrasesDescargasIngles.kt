package app.balootv.cerebro.textos.ingles

import app.balootv.cerebro.textos.Frases
import app.balootv.cerebro.textos.FrasesDescargas

open class FrasesDescargasIngles : FrasesDescargas() {
    override val descargas: String get() = "Downloads"
    override val descargada: String get() = "Downloaded"
    override val preparando: String get() = "Preparing…"
    override val enCola: String get() = "Queued"
    override val sinDescargar: String get() = "Couldn’t download it"
    override val esperandoConexion: String get() = "Waiting for a connection"
    override fun llevaDe(bajado: String, total: String): String = "$bajado of $total"
    override fun enPausa(porcentaje: Int?): String = "Paused" + porcentaje?.let { " · ${Frases.formatos.porcentaje(it)}" }.orEmpty()
    override fun espacio(ocupado: String?, libre: String): String = (if (ocupado == null) "No space used" else "$ocupado used") + " · $libre free"
    override fun faltan(tamano: String): String = "Not enough space. You need $tamano more. Delete something from Downloads"
    override fun aunNoEstaEn(servicio: String): String = "Not on $servicio yet. Choose another link"
    override val aunNoEstaEnTuServicio: String get() = "Not on your service yet. Choose another link"
    override val explicaCanal: String get() = "What’s being downloaded to watch offline"
    override val preparandoLaDescarga: String get() = "Preparing the download"
    override fun terminada(que: String): String = "Downloaded: $que"
    override val yaSePuedeVer: String get() = "Ready to watch offline"
    override val pausar: String get() = "Pause"
    override val cancelar: String get() = "Cancel"
    override fun yaDescargado(que: String): String = "Watch $que, downloaded"
    override fun descargando(que: String): String = "Downloading $que"
    override fun seguirCon(que: String): String = "Resume downloading $que"
    override fun reintentarCon(que: String): String = "Couldn’t download $que. Try again"
    override fun descargar(que: String): String = "Download $que"
    override val laPelicula: String get() = "the movie"
    override fun noCabe(ocupa: String, quedan: String): String = "Not enough space. It takes $ocupa and there’s $quedan left. Delete something from Downloads"
    override fun noCabeLaMenor(alto: Int, ocupa: String, quedan: String): String = "Not enough space. The smallest in ${alto}p takes $ocupa and there’s $quedan left. Delete something from Downloads"
    override fun sobreLimite(alto: Int): String = "Only available above ${alto}p. Choose “Best” in Settings to download it"
    override val sinConexionPruebaLuego: String get() = "No connection. Try when it’s back."
    override val noHayMasEnlaces: String get() = "There are no more links."
    override val vacio: String get() = "What you download from a title’s details (the Download button) appears here, and you can watch it offline."
    override val ver: String get() = "Watch"
    override val seguirDescargando: String get() = "Resume download"
    override val cancelarYBorrar: String get() = "Cancel and delete"
    override fun en(servicio: String): String = "On $servicio"
    override fun aunNoEn(servicio: String): String = "Not on $servicio yet"
    override val laTemporada: String get() = "Download the season"
}
