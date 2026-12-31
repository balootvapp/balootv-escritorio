package app.balootv.cerebro.servicio

import app.balootv.cerebro.textos.Frases

/**
 * AllDebrid bloquea la clave (`AUTH_BLOCKED`) la primera vez que la usa el servidor de cada fuente y manda un correo
 * para autorizar ese acceso. Hasta que el usuario pulsa el enlace del correo, esa fuente responde 500 al pedirle la
 * lista (con `AUTH_BLOCKED` en el cuerpo) o, al abrir un enlace, redirige a un vídeo de aviso
 * (`blocked_access_v2.mp4`, `error_unexpected.mp4`). Comprobado con una cuenta real.
 */
object AutorizacionAllDebrid {
    val TEXTO: String get() = Frases.cuentas.autorizaAllDebrid

    /** Con `error_unexpected`: puede ser el bloqueo o un fallo de ese archivo; no se sabe cuál. */
    val TEXTO_ARCHIVO: String get() = Frases.cuentas.autorizaAllDebridArchivo

    /** Lo que se dice al guardar la clave, y que se recuerda con la clave ya funcionando. */
    val AL_GUARDAR: String get() = Frases.cuentas.avisoAllDebrid
    val RECORDATORIO: String get() = Frases.cuentas.recordatorioAllDebrid

    /** Si [cuerpo] (la respuesta de una fuente o de AllDebrid) es el bloqueo. */
    fun enCuerpo(cuerpo: String?): Boolean = cuerpo?.contains("AUTH_BLOCKED") == true
}
