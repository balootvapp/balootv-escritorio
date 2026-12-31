package app.balootv.cerebro.textos.latino

import app.balootv.cerebro.reproduccion.AjusteImagen
import app.balootv.cerebro.textos.FrasesReproductor

open class FrasesReproductorLatino : FrasesReproductor() {
    override fun noSirveElVideo(servicio: String, error: Int?): String = "$servicio no envía el video" + error?.let { " (error $it)" }.orEmpty() + "."
    override val sinImagenDescarga: String get() = "Este dispositivo no puede reproducir el video de esta descarga."
    override val sinImagenEligeOtro: String get() = "Este dispositivo no puede reproducir el video. Elige otro enlace."
    override val sinImagenNiOtro: String get() = "Este dispositivo no puede reproducir el video. No hay otro enlace para este título."
    override val sinListaDeFuentes: String get() = "No se pudo traer la lista de fuentes. Sigue sonando la que elegiste."
    override val subtitulosSinBajar: String get() = "No se pudieron descargar estos subtítulos"
    override val subtitulosSinPreguntar: String get() = "No se pudo preguntar por los subtítulos"
    override val subtitulosTarde: String get() = "Llegaron con el video ya empezado. Sal y vuelve a entrar para verlos."
    override val atrasarDiez: String get() = "Retroceder 10 segundos"
    override val preparandoVideo: String get() = "Preparando el video…"
    override fun conexionCortada(servicio: String): String = "Se cortó la conexión con $servicio."
    override val sinSonidoDelMovil: String get() = "No se pudo abrir el sonido del celular."
}
