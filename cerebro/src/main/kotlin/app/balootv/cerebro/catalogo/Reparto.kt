package app.balootv.cerebro.catalogo

import app.balootv.cerebro.idioma.TmdbDeLaRegion
import app.balootv.cerebro.textos.Frases
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/** Por qué sale una persona en la fila «Dirección y reparto» de la ficha. */
enum class Papel {
    DIRECCION,
    CREACION,
    REPARTO;

    /** Lo que se lee bajo su nombre; el reparto lleva su personaje ([Persona.segundaLinea]). */
    val etiqueta: String? get() = Frases.ficha.papel(this)
}

/**
 * Una persona de la fila «Dirección y reparto»: su id de TMDB, su nombre, la ruta de su foto en TMDB (sin tamaño; null:
 * sin foto) y por qué sale. [personaje]: a quién hace un intérprete, ya listo para enseñar; null si TMDB no lo dice.
 */
data class Persona(val id: Int, val nombre: String, val foto: String?, val papel: Papel, val personaje: String? = null) {
    /** La línea de debajo del nombre: «Dirección», «Creación» o el personaje; null si no hay nada que decir. */
    val segundaLinea: String? get() = papel.etiqueta ?: personaje

    /** Lo que sale en el círculo si no hay foto: la inicial del nombre y la del apellido («Christopher Nolan»: «CN»). */
    val iniciales: String
        get() = nombre.split(' ', '-').filter { it.isNotBlank() }.let { p ->
            listOfNotNull(p.firstOrNull(), p.drop(1).lastOrNull()).joinToString("") { it.first().uppercase() }
        }
}

/**
 * Un crédito de TMDB tal como llega, para quien ya tiene la respuesta descodificada (el móvil, con Moshi). [personaje]: el
 * `character` de una película o el que da [Reparto.personajePrincipal] en una serie.
 */
data class CreditoTmdb(val id: Int, val nombre: String?, val foto: String?, val personaje: String? = null)

/** Uno de los papeles de alguien en una serie (`roles` de `aggregate_credits`). */
data class PapelDeSerie(val personaje: String?, val episodios: Int?)

/**
 * La fila «Dirección y reparto» y la filmografía de una persona, con la regla común de las cuatro apps:
 * primero la dirección (películas) o la creación (series), hasta 2, y después hasta 10
 * intérpretes con foto en el orden de TMDB. Al pulsar a alguien, lo que ha dirigido o creado, o donde actúa, de más a
 * menos conocido, solo con cartel y sin programas de entrevistas ni apariciones como él mismo.
 */
object Reparto {
    const val MAX_DIRECCION = 2
    const val MAX_REPARTO = 10

    /** Lo más que enseña la rejilla de una persona. */
    const val MAX_FILMOGRAFIA = 60

    /** Lo que se añade a `append_to_response` de la ficha para tener el reparto: el de toda la serie en las series. */
    fun anexo(tipo: TipoFila): String = if (tipo == TipoFila.SERIE) "aggregate_credits" else "credits"

    /**
     * La fila de una ficha de `movie/{id}` (con `credits`) o `tv/{id}` (con `aggregate_credits`). null si la respuesta no
     * trae los créditos (se pidió sin ellos); una lista vacía si los trae y no hay nadie que enseñar.
     */
    fun deFicha(cuerpo: String, tipo: TipoFila): List<Persona>? =
        runCatching { Json.parseToJsonElement(cuerpo) as? JsonObject }.getOrNull()?.let { deFicha(it, tipo) }

    internal fun deFicha(o: JsonObject, tipo: TipoFila): List<Persona>? {
        val creditos = o[anexo(tipo)] as? JsonObject ?: return null
        val direccion = if (tipo == TipoFila.SERIE) {
            (o["created_by"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.credito() }
        } else {
            (creditos["crew"] as? JsonArray).orEmpty().mapNotNull { e ->
                (e as? JsonObject)?.takeIf { it.texto("job") == "Director" }?.credito()
            }
        }
        val reparto = (creditos["cast"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.credito() }
        return elegir(direccion, reparto, tipo)
    }

    /**
     * La fila a partir de los créditos ya leídos: [direccion] es la dirección de la película o la creación de la serie;
     * [reparto], los intérpretes en el orden de TMDB. Nadie sale dos veces (quien dirige y actúa, como dirección).
     */
    fun elegir(direccion: List<CreditoTmdb>, reparto: List<CreditoTmdb>, tipo: TipoFila): List<Persona> {
        val papel = if (tipo == TipoFila.SERIE) Papel.CREACION else Papel.DIRECCION
        val vistos = mutableSetOf<Int>()
        val primeros = direccion.mapNotNull { c ->
            val nombre = c.nombre?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            if (!vistos.add(c.id)) return@mapNotNull null
            Persona(c.id, nombre, c.foto.limpia(), papel)
        }.take(MAX_DIRECCION)
        vistos.clear()
        vistos.addAll(primeros.map { it.id })
        val actores = reparto.mapNotNull { c ->
            val nombre = c.nombre?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            // Un intérprete sin foto no sale (un director sí, con sus iniciales).
            val foto = c.foto.limpia() ?: return@mapNotNull null
            if (!vistos.add(c.id)) return@mapNotNull null
            Persona(c.id, nombre, foto, Papel.REPARTO, personaje(c.personaje))
        }.take(MAX_REPARTO)
        return primeros + actores
    }

    /** De los papeles de una serie, el de más episodios que diga quién es; a igualdad, el primero. */
    fun personajePrincipal(papeles: List<PapelDeSerie>): String? =
        papeles.filter { personaje(it.personaje) != null }.maxByOrNull { it.episodios ?: 0 }?.personaje

    /** El personaje como se enseña: sin notas, y null si está vacío, si sale como él mismo («Self») o si no se puede leer. */
    internal fun personaje(deTmdb: String?): String? =
        TmdbDeLaRegion.legible(deTmdb?.replace(NOTAS, "").limpia()?.takeUnless { esElMismo(it) })

    /**
     * Las películas y series de `person/{id}/combined_credits` para quien se pulsó como [papel]: de la dirección o la
     * creación, lo que ha dirigido (películas) o creado (series); de un intérprete, donde actúa. Sin repetidos, solo con
     * cartel, sin programas de entrevistas, noticias ni telerrealidad, sin apariciones como él mismo y sin series en las
     * que sale menos de [MIN_EPISODIOS] episodios, de más a menos
     * conocido (votos en TMDB). null si la respuesta no se entiende.
     */
    fun filmografia(cuerpo: String, papel: Papel): List<Titulo>? {
        val o = runCatching { Json.parseToJsonElement(cuerpo) as? JsonObject }.getOrNull() ?: return null
        val entradas = if (papel == Papel.REPARTO) {
            val reparto = (o["cast"] as? JsonArray ?: return null).mapNotNull { e ->
                (e as? JsonObject)?.takeUnless { esElMismo(it.texto("character")) }
            }
            // En una serie, un cameo de uno o dos episodios (una voz invitada en Los Simpson) no es «donde actúa»:
            // cuentan los episodios de todos sus papeles en esa serie. Sin el dato, entra.
            val episodios = reparto.filter { it.texto("media_type") == "tv" }
                .groupBy { it.entero("id") }
                .mapValues { (_, l) -> if (l.any { it.entero("episode_count") == null }) null else l.sumOf { it.entero("episode_count")!! } }
            reparto.filter { c ->
                c.texto("media_type") != "tv" || (episodios[c.entero("id")] ?: MIN_EPISODIOS) >= MIN_EPISODIOS
            }
        } else {
            (o["crew"] as? JsonArray ?: return null).mapNotNull { e ->
                val c = e as? JsonObject ?: return@mapNotNull null
                val trabajo = c.texto("job")
                c.takeIf {
                    when (c.texto("media_type")) {
                        "movie" -> trabajo == "Director"
                        "tv" -> trabajo == "Creator"
                        else -> false
                    }
                }
            }
        }
        val vistos = mutableSetOf<String>()
        return entradas.mapNotNull { c ->
            val tipo = when (c.texto("media_type")) {
                "movie" -> TipoFila.PELICULA
                "tv" -> TipoFila.SERIE
                else -> return@mapNotNull null
            }
            if ((c["adult"] as? JsonPrimitive)?.booleanOrNull == true) return@mapNotNull null
            val generos = (c["genre_ids"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.intOrNull }
            if (generos.any { it in SIN_FICCION }) return@mapNotNull null
            val titulo = TmdbCatalogoJson.titulo(c, tipo) ?: return@mapNotNull null
            if (titulo.poster.limpia() == null) return@mapNotNull null
            if (!vistos.add("${tipo.name}:${titulo.tmdbId}")) return@mapNotNull null
            titulo
        }
            .sortedWith(compareByDescending<Titulo> { it.votos ?: 0 }.thenByDescending { it.popularidad ?: 0.0 })
            .take(MAX_FILMOGRAFIA)
    }

    /** «Self», «Self - Host», «Himself», «Sí mismo», «Él mismo»…: aparece como él mismo, no actúa. */
    fun esElMismo(personaje: String?): Boolean {
        val p = personaje?.trim()?.lowercase() ?: return false
        return MISMO.any { p == it || p.startsWith("$it ") || p.startsWith("$it -") || p.startsWith("$it /") || p.startsWith("$it (") }
    }

    /** Los episodios que hay que tener en una serie para que cuente como «donde actúa». */
    const val MIN_EPISODIOS = 3

    /** Programas de entrevistas (10767), noticias (10763) y telerrealidad (10764). */
    private val SIN_FICCION = setOf(10767, 10763, 10764)

    private val MISMO = listOf("self", "himself", "herself", "themselves", "sí mismo", "si mismo", "él mismo", "el mismo", "ella misma", "sí misma")

    // Lo que TMDB apunta detrás del personaje y no es su nombre: «(voice)», «(uncredited)», «(archive footage)»…
    private val NOTAS = Regex("""\s*\([^()]*\b(voice|voz|uncredited|sin acreditar|archive|archivo)\b[^()]*\)""", RegexOption.IGNORE_CASE)

    private fun JsonObject.credito(): CreditoTmdb? {
        val id = (get("id") as? JsonPrimitive)?.takeUnless { it.isString }?.doubleOrNull?.toInt() ?: return null
        val papeles = (get("roles") as? JsonArray)?.mapNotNull { it as? JsonObject }?.map { PapelDeSerie(it.texto("character"), it.entero("episode_count")) }
        return CreditoTmdb(id, texto("name"), texto("profile_path"), if (papeles != null) personajePrincipal(papeles) else texto("character"))
    }

    private fun JsonObject.entero(campo: String): Int? = (get(campo) as? JsonPrimitive)?.takeUnless { it.isString }?.doubleOrNull?.toInt()

    private fun String?.limpia(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

    private fun JsonObject.texto(campo: String): String? = (get(campo) as? JsonPrimitive)?.takeIf { it.isString }?.content
}
