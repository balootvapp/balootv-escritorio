package app.balootv.cerebro.ajustes

import app.balootv.cerebro.fuentes.AlmacenComprobacionesFichero.Companion.CRITERIO_ORIGINAL
import app.balootv.cerebro.fuentes.EnlacesDescartados
import app.balootv.cerebro.idioma.IdiomaAplicacion
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.idioma.IdiomasGuardados
import app.balootv.cerebro.textos.Frases
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * La copia de seguridad de los ajustes, un fichero JSON con el mismo formato en todas las apps de BalooTV (Android TV,
 * `CopiaSeguridad.kt`; Samsung, LG e iOS, `copia.ts`), para llevarlo de una a otra. Nunca lleva claves, fuentes, cuentas ni lo visto.
 *
 * El tamaño y la altura de los subtítulos y las plataformas no son ajustes en Android ni en Windows: ni se escriben ni se miran.
 *
 * Null, la copia no lo trae y se queda como está.
 */
data class CopiaDeAjustes(
    val preguntarSiempre: Boolean?,
    val aplicacion: IdiomaAplicacion?,
    val contenido: IdiomaContenido?,
    val enlaces: EnlacesDescartados,
) {
    companion object {
        /** La única que hay. Otra no se entiende y no se carga. */
        private const val VERSION = 1
        const val NOMBRE = "balootv-ajustes.json"

        /** Lo más que se lee de un fichero, para no meter en memoria uno enorme elegido por error. */
        const val TOPE_BYTES = 2_000_000

        private val json = Json

        fun escribir(preguntarSiempre: Boolean, idiomas: IdiomasGuardados, enlaces: EnlacesDescartados): String {
            val castellano = enlaces.de(IdiomaContenido.CASTELLANO)
            return buildJsonObject {
                put("version", VERSION)
                put("modoManual", preguntarSiempre)
                put("listaNegra", lista(castellano.descartados))
                put("apartados", lista(castellano.apartados))
                put("noEs", lista(enlaces.noEs))
                IdiomaAplicacion.entries.firstOrNull { it.name == idiomas.aplicacion }?.let { put("idiomaAplicacion", it.name) }
                IdiomaContenido.entries.firstOrNull { it.name == idiomas.contenido }?.let { put("contenido", it.name) }
                val otros = (IdiomaContenido.entries - IdiomaContenido.CASTELLANO).mapNotNull { c -> deOtro(c, enlaces.de(c))?.let { c.name to it } }
                if (otros.isNotEmpty()) putJsonObject("otrosIdiomas") { otros.forEach { (c, suyo) -> put(c, suyo) } }
            }.toString()
        }

        private fun deOtro(contenido: IdiomaContenido, suyos: EnlacesDescartados.DeUnIdioma): JsonObject? {
            val descartados = lista(suyos.descartados)
            val apartados = lista(suyos.apartados)
            return buildJsonObject {
                if (descartados.isNotEmpty()) put("descartados", descartados)
                if (apartados.isNotEmpty()) put("apartados", apartados)
                if (descartados.isNotEmpty() && contenido == IdiomaContenido.VERSION_ORIGINAL) put("criterio", CRITERIO_ORIGINAL)
            }.ifEmpty { null }
        }

        /** Un enlace que se reconoce por su dirección puede llevar dentro la clave del servicio: ese no sale del dispositivo. */
        private fun lista(huellas: Collection<String>) = JsonArray(huellas.filter { "://" !in it }.map(::JsonPrimitive))

        /** Null si el [texto] no es una copia de BalooTV. */
        fun leer(texto: String): CopiaDeAjustes? {
            // Algún editor de texto le pone delante la marca de orden de bytes.
            val o = runCatching { json.parseToJsonElement(texto.removePrefix("\uFEFF")) }.getOrNull() as? JsonObject ?: return null
            if ((o["version"] as? JsonPrimitive)?.takeUnless { it.isString }?.doubleOrNull != VERSION.toDouble()) return null
            val otros = o["otrosIdiomas"] as? JsonObject
            val porContenido = mapOf(IdiomaContenido.CASTELLANO to EnlacesDescartados.DeUnIdioma(textos(o["listaNegra"]), textos(o["apartados"]))) +
                (IdiomaContenido.entries - IdiomaContenido.CASTELLANO).mapNotNull { c ->
                    val suyo = otros?.get(c.name) as? JsonObject ?: return@mapNotNull null
                    // Los que la versión original apartó sola con otra regla ya no valen.
                    val valen = c != IdiomaContenido.VERSION_ORIGINAL || (suyo["criterio"] as? JsonPrimitive)?.doubleOrNull == CRITERIO_ORIGINAL.toDouble()
                    c to EnlacesDescartados.DeUnIdioma(if (valen) textos(suyo["descartados"]) else emptyList(), textos(suyo["apartados"]))
                }
            return CopiaDeAjustes(
                preguntarSiempre = (o["modoManual"] as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull,
                aplicacion = IdiomaAplicacion.entries.firstOrNull { it.name == texto(o["idiomaAplicacion"]) },
                contenido = IdiomaContenido.entries.firstOrNull { it.name == texto(o["contenido"]) },
                enlaces = EnlacesDescartados(textos(o["noEs"]), porContenido),
            )
        }

        private fun texto(e: JsonElement?): String? = (e as? JsonPrimitive)?.takeIf { it.isString }?.content
        private fun textos(e: JsonElement?): List<String> = (e as? JsonArray).orEmpty().mapNotNull(::texto).filter { it.isNotBlank() }
    }
}

/** Lo que pasó al guardar o cargar la copia, para decirlo debajo. */
enum class ResultadoDeCopia {
    GUARDADA, SIN_GUARDAR, CARGADA,

    /** Cargada, y ha cambiado el idioma por uno que las fuentes puestas pueden no tener ([IdiomasGuardados.puedeFaltarElAudio]). */
    CARGADA_SIN_ESE_AUDIO,
    NO_VALE, SIN_CARGAR;

    val texto: String
        get() = when (this) {
            GUARDADA -> Frases.ajustes.copiaGuardada
            SIN_GUARDAR -> Frases.ajustes.copiaSinGuardar
            CARGADA -> Frases.ajustes.copiaCargada
            CARGADA_SIN_ESE_AUDIO -> "${Frases.ajustes.copiaCargada}. ${Frases.ajustes.fuentesSinEseAudio}"
            NO_VALE -> Frases.ajustes.copiaNoVale
            SIN_CARGAR -> Frases.ajustes.copiaSinCargar
        }
}
