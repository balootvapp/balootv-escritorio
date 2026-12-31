package app.balootv.cerebro.textos

/** Lo que falla al buscar, abrir o guardar algo. */
open class FrasesErrores {
    /** Ninguna fuente ha dado enlaces: qué le ha pasado a cada una. */
    open fun fuentesNoRespondenPor(causas: String): String = "Las fuentes no responden ($causas)."
    /** El enlace es bueno, pero el servicio todavía lo está preparando. */
    open fun aunNoListo(servicio: String): String = "$servicio aún no tiene listo este archivo. Vuelve a intentarlo en un rato o elige otro enlace."
    open val sinConexionCorto: String get() = "sin conexión"
    open val seCortoLaConexion: String get() = "se cortó la conexión"
    open val sinEnlace: String get() = "Este resultado no trae enlace"
    open val fuentesNoResponden: String get() = "Las fuentes no responden"
    open fun fuentePideEsperar(fuente: String): String = "$fuente pide esperar un poco"
    open fun respondio(quien: String, codigo: Int): String = "$quien respondió $codigo"
    open fun noResponde(quien: String): String = "$quien no responde"
    open val enlaceYaNoSirve: String get() = "El servicio ya no sirve este enlace"
    open fun elServicioRespondio(codigo: Int): String = "El servicio respondió $codigo"
    open val sinGuardarArchivo: String get() = "No se pudo guardar el archivo"
    open val enlaceFalla: String get() = "Este enlace no funciona. Elige otro."
    open val enlacesSinVideo: String get() = "El servicio responde, pero no envía el vídeo. Prueba más tarde o elige otro enlace."
    open val fuenteNoResponde: String get() = "La fuente no responde"
    open val fuenteSinDestino: String get() = "La fuente no dijo adónde ir"
    open val fuenteDireccionRara: String get() = "La fuente dio una dirección rara"
    open fun noAceptaLaClave(servicio: String): String = "$servicio no acepta la clave"
    open val fuenteSinArchivo: String get() = "La fuente ya no tiene este archivo"
    open val demasiadasPeticiones: String get() = "Demasiadas peticiones: prueba en un minuto"
    open fun fuenteRespondio(codigo: Int): String = "La fuente respondió $codigo"
    open val demasiadasRedirecciones: String get() = "Demasiadas redirecciones"
    open fun limiteDeDescargas(servicio: String): String = "$servicio ha llegado a su límite de descargas"
    open fun archivoRetirado(servicio: String): String = "$servicio ha retirado este archivo"
    open fun archivoGrande(servicio: String): String = "El archivo es demasiado grande para $servicio"
    open fun sinPreparar(servicio: String): String = "$servicio no pudo preparar este archivo"
    open val noPuedeConElVideo: String get() = "Este dispositivo no puede reproducir el vídeo"
}
