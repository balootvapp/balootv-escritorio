package app.balootv.cerebro.textos.ingles

import app.balootv.cerebro.textos.FrasesErrores

open class FrasesErroresIngles : FrasesErrores() {
    override fun fuentesNoRespondenPor(causas: String): String = "Sources aren’t responding ($causas)."
    override fun aunNoListo(servicio: String): String = "$servicio doesn’t have this file ready yet. Try again in a while or choose another link."
    override val sinConexionCorto: String get() = "no connection"
    override val seCortoLaConexion: String get() = "the connection was lost"
    override val sinEnlace: String get() = "This result has no link"
    override val fuentesNoResponden: String get() = "Sources aren’t responding"
    override fun fuentePideEsperar(fuente: String): String = "$fuente asks you to wait a moment"
    override fun respondio(quien: String, codigo: Int): String = "$quien returned $codigo"
    override fun noResponde(quien: String): String = "$quien isn’t responding"
    override val enlaceYaNoSirve: String get() = "The service no longer offers this link"
    override fun elServicioRespondio(codigo: Int): String = "The service returned $codigo"
    override val sinGuardarArchivo: String get() = "Couldn’t save the file"
    override val enlaceFalla: String get() = "This link doesn’t work. Choose another."
    override val enlacesSinVideo: String get() = "The service responds but isn’t sending the video. Try later or choose another link."
    override val fuenteNoResponde: String get() = "The source isn’t responding"
    override val fuenteSinDestino: String get() = "The source didn’t say where to go"
    override val fuenteDireccionRara: String get() = "The source gave an invalid address"
    override fun noAceptaLaClave(servicio: String): String = "$servicio doesn’t accept the key"
    override val fuenteSinArchivo: String get() = "The source no longer has this file"
    override val demasiadasPeticiones: String get() = "Too many requests. Try again in a minute"
    override fun fuenteRespondio(codigo: Int): String = "The source returned $codigo"
    override val demasiadasRedirecciones: String get() = "Too many redirects"
    override fun limiteDeDescargas(servicio: String): String = "$servicio has reached its download limit"
    override fun archivoRetirado(servicio: String): String = "$servicio has removed this file"
    override fun archivoGrande(servicio: String): String = "The file is too large for $servicio"
    override fun sinPreparar(servicio: String): String = "$servicio couldn’t prepare this file"
    override val noPuedeConElVideo: String get() = "This device can’t play the video"
}
