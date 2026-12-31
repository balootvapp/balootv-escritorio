package app.balootv.cerebro.carteles

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import java.io.File

/* Lo que guardan los carteles se lee campo a campo: lo que falte o no se entienda queda como viene de fábrica. */

/** El objeto de [texto], o null si no es un objeto JSON. */
internal fun objetoJson(texto: String): JsonObject? = runCatching { Json.parseToJsonElement(texto) }.getOrNull() as? JsonObject

internal fun JsonElement?.texto(): String? = (this as? JsonPrimitive)?.contentOrNull

internal fun JsonObject.texto(campo: String): String? = get(campo).texto()

internal fun JsonObject.si(campo: String): Boolean? = (get(campo) as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull

internal fun JsonObject.entero(campo: String): Long? = (get(campo) as? JsonPrimitive)?.let { it.longOrNull ?: it.doubleOrNull?.toLong() }

internal fun JsonObject.decimal(campo: String): Double? = (get(campo) as? JsonPrimitive)?.doubleOrNull

internal fun JsonObject.objeto(campo: String): JsonObject? = get(campo) as? JsonObject

internal fun JsonObject.lista(campo: String): JsonArray? = get(campo) as? JsonArray

internal object Ficheros {
    /** Escribe [texto] en [f] sin dejarlo nunca a medias: primero en uno temporal y después lo cambia por él. */
    fun reemplazar(f: File, texto: String) {
        val temporal = File(f.parentFile, "${f.name}.tmp")
        temporal.writeText(texto)
        // En Android `renameTo` sustituye; en Windows no, y hay que quitar el viejo antes.
        if (!temporal.renameTo(f)) { f.delete(); temporal.renameTo(f) }
    }
}
