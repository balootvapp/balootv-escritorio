package app.balootv.cerebro.textos

import app.balootv.cerebro.idioma.IdiomaAplicacion
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Una frase que se guarda sin escribir. Se pide cada vez que se lee, así que un aviso o un fallo que ya estaba puesto pasa al idioma
 * de la aplicación en cuanto se cambia. Dentro se piden [Frases] y se llevan los datos (el número, el servicio), nunca la frase
 * hecha. Dos son iguales si ahora dicen lo mismo. Como en la app de Android TV.
 */
class Escrito(private val pedir: () -> String) {
    val texto: String get() = pedir()

    /** Para guardarla en el disco. Se escribe en todos los idiomas, y así dice lo mismo cuando se lee en otro. */
    fun guardar(): String {
        val porIdioma = IdiomaAplicacion.entries.associateWith { Frases.en(it, pedir) }
        val frase = porIdioma.getValue(IdiomaAplicacion.CASTELLANO)
        if (porIdioma.values.all { it == frase } && !frase.startsWith(GUARDADA)) return frase
        return GUARDADA + JsonObject(porIdioma.entries.associate { (idioma, dice) -> idioma.name to JsonPrimitive(dice) })
    }

    override fun equals(other: Any?): Boolean = this === other || (other is Escrito && texto == other.texto)
    override fun hashCode(): Int = texto.hashCode()
    override fun toString(): String = texto

    companion object {
        /** Lo que no escribe la app (el motivo que da un servicio, un nombre), que no cambia con el idioma. */
        fun fijo(texto: String) = Escrito { texto }

        private const val GUARDADA = "frase:"

        /** La que se guardó con [guardar]. Lo que estuviera guardado de antes, ya escrito, se queda como está. */
        fun leer(guardada: String): Escrito {
            if (!guardada.startsWith(GUARDADA)) return fijo(guardada)
            val porIdioma = runCatching {
                Json.parseToJsonElement(guardada.removePrefix(GUARDADA)).jsonObject.mapValues { it.value.jsonPrimitive.content }
            }.getOrNull() ?: return fijo(guardada)
            return Escrito { porIdioma[Frases.idioma.name] ?: porIdioma[IdiomaAplicacion.CASTELLANO.name].orEmpty() }
        }
    }
}
