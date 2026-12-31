package app.balootv.cerebro.textos.latino

import app.balootv.cerebro.textos.FrasesErrores

open class FrasesErroresLatino : FrasesErrores() {
    override val enlacesSinVideo: String get() = "El servicio responde, pero no envía el video. Prueba más tarde o elige otro enlace."
    override fun limiteDeDescargas(servicio: String): String = "$servicio llegó a su límite de descargas"
    override fun archivoRetirado(servicio: String): String = "$servicio retiró este archivo"
    override val noPuedeConElVideo: String get() = "Este dispositivo no puede reproducir el video"
}
