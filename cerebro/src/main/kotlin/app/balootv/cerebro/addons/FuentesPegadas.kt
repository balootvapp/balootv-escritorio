package app.balootv.cerebro.addons

import app.balootv.cerebro.fuentes.NombreFuente
import app.balootv.cerebro.fuentes.NombresPropios
import app.balootv.cerebro.reproduccion.RespuestaManifiesto
import app.balootv.cerebro.servicio.ServiciosEnUso
import app.balootv.cerebro.textos.Frases
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.time.LocalDate

/**
 * Lo que se sabe del nombre de una fuente pegada: el de su manifiesto ([origen]) y el que le puso el usuario ([propio]).
 * [intento]: el día (AAAA-MM-DD) en que se pidió su manifiesto y no dio nombre, para no insistir en cada arranque.
 */
data class NombreGuardado(val origen: String = "", val propio: String = "", val intento: String = "")

/**
 * Una fila de Ajustes › Fuentes: una por dirección pegada, valga para un servicio o para varios. [plantilla] es la
 * dirección tal como se pegó (para quitarla o cambiarle el nombre; nunca se enseña, porque puede llevar una clave).
 * [nombreOriginal] es el de la fuente, sin el que le haya puesto el usuario.
 */
data class FilaFuentePegada(
    val plantilla: String,
    val nombre: String,
    val nombreOriginal: String,
    val papel: String,
    val enUso: Boolean,
)

/**
 * Las fuentes que pega el usuario, como lista: una fila por dirección, añadir, quitar y sus nombres. La regla de las
 * filas viene de la tele (`ResumenAddons.filas`); aquí no hay addons instalados,
 * así que la fila sale de la dirección pegada y el nombre del manifiesto se pide una vez y se guarda con ella.
 */
object FuentesPegadas {

    val ANADIR: String get() = Frases.ajustes.anadir
    val QUITAR: String get() = Frases.ajustes.quitar

    /** Qué pegar, junto al campo de añadir. Los mismos textos que Android TV. */
    val AYUDA_ANADIR: String get() = Frases.fuentes.ayudaAnadir

    fun filas(
        plantillas: List<String>,
        servicios: ServiciosEnUso,
        nombres: Map<String, NombreGuardado> = emptyMap(),
    ): List<FilaFuentePegada> = plantillas.mapIndexed { i, p ->
        val guardado = nombres[p]
        val original = NombreFuente.corto(guardado?.origen).ifBlank { Frases.fuentes.numerada(i + 1) }
        val pide = PlantillaFuente.pide(p)
        val valen = if (pide == null) emptyList() else servicios.orden.filter { PlantillaFuente.valePara(p, it) }
        val (papel, enUso) = when {
            !PlantillaFuente.pareceDireccion(p) -> Frases.fuentes.noPareceDireccion to false
            pide == null -> Frases.fuentes.fuente to true
            valen.isEmpty() -> Frases.fuentes.sinUsarPide(pide.nombre) to false
            servicios.orden.size > 1 -> Frases.fuentes.fuenteCon(enLlano(valen.map { it.nombre })) to true
            else -> Frases.fuentes.fuente to true
        }
        FilaFuentePegada(p, guardado?.propio?.takeIf { it.isNotBlank() } ?: original, original, papel, enUso)
    }

    /** «TorBox», «TorBox y AllDebrid», «TorBox, Premiumize y AllDebrid». */
    fun enLlano(nombres: List<String>): String = Frases.formatos.lista(nombres)

    /** Las direcciones de un [texto] pegado, con las partidas recompuestas ([PlantillaFuente.leerPegado]). Lo que no es una dirección no sale. */
    fun direcciones(texto: String): List<String> =
        PlantillaFuente.leerPegado(texto).map(PlantillaFuente::enWeb).filter(PlantillaFuente::pareceDireccion).distinct()

    /**
     * Los números de las líneas de un [texto] pegado de las que no se usa nada. No cuentan las vacías, los comentarios ni las que
     * llevan una dirección o un trozo de una.
     */
    fun lineasSinDireccion(texto: String): List<Int> {
        val (buenas, malas) = PlantillaFuente.pegado(texto).partition { PlantillaFuente.pareceDireccion(PlantillaFuente.enWeb(it.texto)) }
        return malas.map { it.lineas.first }.filter { l -> buenas.none { l in it.lineas } }.distinct().map { it + 1 }
    }

    /** [plantillas] con las direcciones de [texto] al final; lo que no es una dirección y lo repetido no entra. */
    fun anadir(plantillas: List<String>, texto: String): List<String> = (plantillas + direcciones(texto)).distinct()

    /** Si en [texto] hay alguna dirección que añadir a [plantillas]. */
    fun hayQueAnadir(plantillas: List<String>, texto: String): Boolean = anadir(plantillas, texto).size > plantillas.size

    fun quitar(plantillas: List<String>, plantilla: String): List<String> = plantillas - plantilla

    /** Lo guardado como texto: una dirección por línea. */
    fun texto(plantillas: List<String>): String = plantillas.joinToString("\n")

    // Los nombres, guardados junto a las direcciones (cifrados como ellas: la clave de cada uno es la dirección).

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun codificarNombres(nombres: Map<String, NombreGuardado>): String = buildJsonObject {
        nombres.forEach { (plantilla, n) ->
            put(plantilla, buildJsonObject {
                put("origen", n.origen); put("propio", n.propio)
                if (n.intento.isNotBlank()) put("intento", n.intento)
            })
        }
    }.toString()

    /** Los nombres guardados; sin nada o estropeado, ninguno (se vuelven a pedir). */
    fun leerNombres(guardado: String?): Map<String, NombreGuardado> {
        if (guardado.isNullOrBlank()) return emptyMap()
        val raiz = runCatching { json.parseToJsonElement(guardado) }.getOrNull() as? JsonObject ?: return emptyMap()
        return raiz.mapNotNull { (plantilla, v) ->
            val o = v as? JsonObject ?: return@mapNotNull null
            plantilla to NombreGuardado(o.texto("origen").orEmpty(), o.texto("propio").orEmpty(), o.texto("intento").orEmpty())
        }.toMap()
    }

    /** Solo los de las direcciones que siguen pegadas: al quitar una fuente se olvida su nombre. */
    fun soloDe(nombres: Map<String, NombreGuardado>, plantillas: List<String>): Map<String, NombreGuardado> =
        nombres.filterKeys { it in plantillas }

    fun conOrigen(nombres: Map<String, NombreGuardado>, plantilla: String, origen: String): Map<String, NombreGuardado> =
        nombres + (plantilla to (nombres[plantilla] ?: NombreGuardado()).copy(origen = origen.trim(), intento = ""))

    /** Con el intento de [dia] apuntado: la fuente respondió, pero sin un nombre que guardar. */
    fun conIntento(nombres: Map<String, NombreGuardado>, plantilla: String, dia: LocalDate = LocalDate.now()): Map<String, NombreGuardado> =
        nombres + (plantilla to (nombres[plantilla] ?: NombreGuardado()).copy(intento = dia.toString()))

    /**
     * Lo que se hace con la [respuesta] al manifiesto de [plantilla]: guardar su nombre o, si respondió sin él (un
     * error, otra cosa, sin nombre), apuntar el intento. Sin respuesta (sin red) no se apunta nada: se pide otra vez.
     */
    fun trasPedir(nombres: Map<String, NombreGuardado>, plantilla: String, respuesta: RespuestaManifiesto?, dia: LocalDate = LocalDate.now()): Map<String, NombreGuardado> =
        when (respuesta) {
            is RespuestaManifiesto.Cuerpo -> nombreDe(respuesta.texto)?.let { conOrigen(nombres, plantilla, it) } ?: conIntento(nombres, plantilla, dia)
            is RespuestaManifiesto.Error -> conIntento(nombres, plantilla, dia)
            RespuestaManifiesto.SinRespuesta, null -> nombres
        }

    /** Con lo [escrito] como nombre de [plantilla]; vacío o igual que el [original], vuelve al suyo. */
    fun conPropio(nombres: Map<String, NombreGuardado>, plantilla: String, escrito: String, original: String): Map<String, NombreGuardado> {
        val nuevo = (nombres[plantilla] ?: NombreGuardado()).copy(propio = NombresPropios.propio(escrito, original))
        return if (nuevo == NombreGuardado()) nombres - plantilla else nombres + (plantilla to nuevo)
    }

    /**
     * De qué direcciones falta saber el nombre y dónde se pide: la dirección pegada y la de su manifiesto, ya con la
     * clave del primer servicio que le valga. Las que piden un servicio que no está no se pueden preguntar todavía, y
     * a las que respondieron sin nombre hace menos de [DIAS_ENTRE_INTENTOS] días no se les vuelve a preguntar.
     */
    fun porPedir(
        plantillas: List<String>, servicios: ServiciosEnUso, nombres: Map<String, NombreGuardado>, hoy: LocalDate = LocalDate.now(),
    ): List<Pair<String, String>> =
        plantillas.filter { nombres[it]?.origen.isNullOrBlank() && !intentadaHacePoco(nombres[it], hoy) }.mapNotNull { p ->
            FuentesUsuario.para(listOf(p), servicios).firstOrNull()?.let { p to "${it.base}/manifest.json" }
        }

    const val DIAS_ENTRE_INTENTOS = 7L

    private fun intentadaHacePoco(n: NombreGuardado?, hoy: LocalDate): Boolean {
        val dia = n?.intento?.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return false
        return dia.plusDays(DIAS_ENTRE_INTENTOS).isAfter(hoy)
    }

    /** El nombre que dice un manifiesto; null si no lo es o no trae nombre. */
    fun nombreDe(manifiesto: String): String? {
        val m = runCatching { json.parseToJsonElement(manifiesto) }.getOrNull() as? JsonObject ?: return null
        if (m.texto("id").isNullOrBlank()) return null
        return m.texto("name")?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun JsonObject.texto(clave: String): String? = (this[clave] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
}

/**
 * Si alguna fuente funciona sin vincular ningún servicio: su dirección no lleva marcador, así que o ya trae dentro el
 * servicio (se configuró en su web) o no lo necesita. Aquí no se pide el manifiesto para saber si da enlaces, así que
 * cuenta cualquier dirección pegada en Fuentes. La regla es de la tele (`ServicioIncluido.kt`).
 */
object ServicioIncluido {
    val INCLUIDO: String get() = Frases.ajustes.incluidoEnTusFuentes
    val SIN_VINCULAR: String get() = Frases.ajustes.sinVincular
    /** En el paso del servicio de la bienvenida: aquí «Saltar» cierra la bienvenida entera, así que se pasa con «Siguiente». */
    val EN_BIENVENIDA: String get() = Frases.bienvenida.siYaIncluyeServicio
    val NO_HACE_FALTA: String get() = Frases.fuentes.noHaceFalta

    fun hay(plantillas: List<String>): Boolean =
        plantillas.any { PlantillaFuente.pareceDireccion(it) && PlantillaFuente.pide(it) == null }
}
