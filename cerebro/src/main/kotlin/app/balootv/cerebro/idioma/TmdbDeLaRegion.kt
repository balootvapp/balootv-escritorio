package app.balootv.cerebro.idioma

import app.balootv.cerebro.carteles.GenerosTmdb
import app.balootv.cerebro.catalogo.Reparto
import app.balootv.cerebro.catalogo.TipoFila
import app.balootv.cerebro.catalogo.TituloEspanol
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

/**
 * Deja las respuestas de TMDB como se leen en una [RegionContenido], para que quien las entiende no tenga que saber de idiomas. Cada
 * petición dice de qué región es con una etiqueta (`Request.tag`), que no sale a la red. Sin etiqueta, o en castellano, la petición y la
 * respuesta pasan tal cual.
 *
 * En las demás:
 * - lo que falte ([ReglaFalta]) se vuelve a pedir en los idiomas de [RegionContenido.vueltas], por orden, y se junta campo a campo;
 * - los nombres del reparto que no se leen ([legible]) se buscan igual;
 * - el cartel y el logotipo son los de la región ([RegionContenido.ordenImagen], [ReglaEspana]);
 * - los géneros llevan su nombre en castellano, que es la clave con la que se guardan y se traducen al enseñarlos.
 *
 * Si una vuelta que hacía falta no contesta, la respuesta sale con lo que haya y con [INCOMPLETA], para que nadie la guarde como buena.
 */
class TmdbDeLaRegion(
    private val hoy: (RegionContenido) -> LocalDate = { LocalDate.now(it.zona) },
    private val reloj: () -> Long = System::currentTimeMillis,
) : Interceptor {

    /** El cartel que va en vez del que trae la lista, ya mirado. */
    private val carteles = ConcurrentHashMap<String, String>()

    private enum class Clase { FICHA, SAGA, LISTA, BUSQUEDA, CREDITOS, TEMPORADA, EPISODIO }

    override fun intercept(chain: Interceptor.Chain): Response {
        val peticion = chain.request()
        val region = peticion.tag(RegionContenido::class.java) ?: return chain.proceed(peticion)
        if (region == RegionContenido.CASTELLANO) return chain.proceed(peticion)
        val clase = clase(peticion.url.encodedPath) ?: return chain.proceed(peticion)
        val respuesta = chain.proceed(if (clase == Clase.FICHA && region.vueltas.isNotEmpty()) conImagenes(peticion) else peticion)
        if (!respuesta.isSuccessful) return respuesta
        val tipo = respuesta.body?.contentType()
        val cuerpo = respuesta.body?.string().orEmpty()
        val salida = (leer(cuerpo))?.let { Peticion(chain, peticion, region).hacer(clase, it).toString() } ?: cuerpo
        return respuesta.newBuilder().removeHeader("Content-Length").body(salida.toResponseBody(tipo)).build()
    }

    /** Lo de una sola petición: su región, y con qué se piden las vueltas. */
    private inner class Peticion(private val cadena: Interceptor.Chain, private val peticion: Request, private val region: RegionContenido) {
        /** Null si una vuelta que hacía falta no ha contestado. */
        private var completa = true
        private var enEspana: JsonObject? = null

        fun hacer(clase: Clase, primero: JsonObject): JsonObject {
            val listo = when (clase) {
                Clase.FICHA -> ficha(primero)
                Clase.TEMPORADA -> temporada(primero)
                Clase.EPISODIO -> juntar(primero, ::faltaEpisodio, ::episodio)
                else -> lista(clase, primero)
            }
            return if (completa) listo else JsonObject(listo + (INCOMPLETA to JsonPrimitive(true)))
        }

        /** [primero] y lo mismo en los idiomas de vuelta mientras a lo juntado le [falta] algo. */
        private fun juntar(primero: JsonObject, falta: (JsonObject) -> Boolean, une: (List<JsonObject>) -> JsonObject): JsonObject {
            val porOrden = mutableListOf(primero)
            var junto = une(porOrden)
            for (idioma in region.vueltas) {
                if (!falta(junto)) break
                val vuelta = pedir(idioma)
                if (idioma == RegionContenido.ESPANA) enEspana = vuelta
                if (vuelta == null) completa = false else { porOrden += vuelta; junto = une(porOrden) }
            }
            return junto
        }

        private fun ficha(primero: JsonObject): JsonObject {
            val tipo = if ("/tv/" in peticion.url.encodedPath) TipoFila.SERIE else TipoFila.PELICULA
            val junto = juntar(
                primero,
                { o -> ReglaFalta.algo(campos(o)) || recomendadas(o).any(::sinTitulo) || Reparto.deFicha(o, tipo).orEmpty().any { legible(it.nombre) == null } },
                { l -> conReparto(conRecomendadas(titulo(l), l), l, tipo) },
            )
            val imagenes = primero["images"] as? JsonObject
            val logos = imagenes(imagenes?.get("logos"))
            val suyos = imagenes(imagenes?.get("posters"))
            val aqui = campos(primero)
            val actual = junto.texto("poster_path")
            // Sin saber cómo se llama en España no se sabe si su imagen dice otra cosa. Va la que haya y no se da por buena.
            val otroNombre = ReglaEspana.hayQueMirar(aqui, logos, actual, suyos, region) && nombreEnEspana().let { (sabido, nombre) ->
                if (!sabido) completa = false
                sabido && ReglaEspana.otroNombre(aqui, nombre)
            }
            val cambios = LinkedHashMap<String, JsonElement>()
            ReglaEspana.cartel(actual, suyos, region, otroNombre)?.takeIf { it != actual }?.let { cambios["poster_path"] = JsonPrimitive(it) }
            if (imagenes != null) {
                val logo = ReglaEspana.mejor(logos.filter { it.idioma in CON_LETRAS }, region, otroNombre)
                val elegido = (imagenes["logos"] as? JsonArray).orEmpty().filter { (it as? JsonObject)?.texto("file_path") == logo && logo != null }.take(1)
                cambios["images"] = JsonObject(imagenes + ("logos" to JsonArray(elegido)))
            }
            (junto["genres"] as? JsonArray)?.let { cambios["genres"] = enClave(it) }
            return JsonObject(junto + cambios)
        }

        /** Si se sabe, su título en España, que puede venir vacío. */
        private fun nombreEnEspana(): Pair<Boolean, String?> {
            val alli = enEspana ?: pedir(RegionContenido.ESPANA, entera = false) ?: return false to null
            return true to alli.texto(claveTitulo(alli))
        }

        /** Los géneros de TMDB con su nombre en castellano; el que no se conoce, como venga. */
        private fun enClave(generos: JsonArray) = JsonArray(generos.map { g ->
            val o = g as? JsonObject ?: return@map g
            GenerosTmdb.deIds(listOfNotNull(o.entero("id")))?.let { JsonObject(o + ("name" to JsonPrimitive(it))) } ?: o
        })

        private fun lista(clase: Clase, primero: JsonObject): JsonObject {
            val exigente = clase == Clase.LISTA || clase == Clase.SAGA
            fun falta(o: JsonObject): Boolean {
                if (clase == Clase.SAGA && (o.texto("overview").isNullOrBlank() || legible(o.texto("name")).isNullOrBlank())) return true
                return LISTAS.any { l -> elementos(o, l).any { if (exigente) !persona(it) && ReglaFalta.algo(campos(it)) else sinTitulo(it) } }
            }
            val junto = juntar(primero, ::falta) { l -> conListas(if (clase == Clase.SAGA) titulo(l) else l.first(), l) }
            return if (exigente && region.vueltas.isNotEmpty()) sinCartelesDeEspana(primero, junto) else junto
        }

        /**
         * [junto] con los carteles que llevan escrito el nombre de España cambiados por el de aquí o el inglés. Se sospecha de los que TMDB da
         * iguales en los dos sitios a títulos que se llaman distinto, que son uno de cada doce, y solo de esos se miran las imágenes. Lo que no
         * quepa en [PLAZO_MS] se queda como está hasta la próxima vez.
         */
        private fun sinCartelesDeEspana(primero: JsonObject, junto: JsonObject): JsonObject {
            if (LISTAS.none { l -> elementos(primero, l).any { !persona(it) && !it.texto("poster_path").isNullOrBlank() && !ReglaFalta.titulo(campos(it)) } }) return junto
            val alli = enEspana ?: pedir(RegionContenido.ESPANA) ?: return junto
            val limite = reloj() + PLAZO_MS
            val cambios = LISTAS.filter { junto[it] is JsonArray }.associateWith { l ->
                val suyos = elementos(alli, l).associateBy(::clave)
                val aqui = elementos(primero, l).associateBy(::clave)
                JsonArray((junto[l] as JsonArray).map { e ->
                    val o = e as? JsonObject ?: return@map e
                    val mio = aqui[clave(o)]?.takeUnless(::persona) ?: return@map o
                    val suyo = suyos[clave(o)] ?: return@map o
                    val cartel = o.texto("poster_path")?.takeIf { it == suyo.texto("poster_path") } ?: return@map o
                    if (!ReglaEspana.otroNombre(campos(mio), suyo.texto(claveTitulo(suyo)))) return@map o
                    val bueno = carteles[clave(o) + cartel] ?: elegirCartel(o, cartel, limite) ?: return@map o
                    if (bueno == cartel) o else JsonObject(o + ("poster_path" to JsonPrimitive(bueno)))
                })
            }
            return JsonObject(junto + cambios)
        }

        /** Null si no da tiempo o TMDB no contesta. */
        private fun elegirCartel(o: JsonObject, cartel: String, limite: Long): String? {
            val id = o.entero("id") ?: return null
            if (reloj() >= limite) return null
            val url = peticion.url.newBuilder().encodedPath(raiz(peticion.url) + (if (serie(o)) "/tv/" else "/movie/") + id + "/images")
                .query(null)
                .addQueryParameter("api_key", peticion.url.queryParameter("api_key"))
                .addQueryParameter("include_image_language", "es,en")
                .build()
            val suyos = imagenes(pedir(url)?.get("posters") ?: return null)
            return (ReglaEspana.cartel(cartel, suyos, region, otroNombre = true) ?: cartel).also {
                if (carteles.size >= MAXIMO) carteles.clear()
                carteles[clave(o) + cartel] = it
            }
        }

        private fun temporada(primero: JsonObject): JsonObject = juntar(
            primero,
            { o -> elementos(o, "episodes").any(::faltaEpisodio) },
            { l ->
                val mapas = l.map { o -> elementos(o, "episodes").associateBy { it.entero("episode_number") } }
                val episodios = elementos(l.first(), "episodes").map { e -> episodio(mapas.mapNotNull { it[e.entero("episode_number")] }) }
                val sinopsis = l.firstNotNullOfOrNull { o -> o.texto("overview")?.takeIf(String::isNotBlank) }
                JsonObject(l.first() + listOfNotNull(
                    if (l.first()["episodes"] is JsonArray) "episodes" to JsonArray(episodios) else null,
                    sinopsis?.let { "overview" to JsonPrimitive(it) },
                ))
            },
        )

        /** Solo de lo ya emitido, que lo demás no tiene nombre ni sinopsis en ningún idioma. */
        private fun faltaEpisodio(e: JsonObject): Boolean {
            val dia = e.texto("air_date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return false
            if (dia.isAfter(hoy(region))) return false
            return ReglaFalta.nombreDeEpisodio(legible(e.texto("name"))) || e.texto("overview").isNullOrBlank()
        }

        private fun episodio(l: List<JsonObject>): JsonObject {
            val nombre = l.map { legible(it.texto("name")) }.firstOrNull { !ReglaFalta.nombreDeEpisodio(it) }
            val sinopsis = l.firstNotNullOfOrNull { o -> o.texto("overview")?.takeIf(String::isNotBlank) }
            return JsonObject(l.first() + listOfNotNull(
                nombre?.let { "name" to JsonPrimitive(it) }, sinopsis?.let { "overview" to JsonPrimitive(it) },
            ))
        }

        /** La misma petición en otro [idioma]. Sin [entera], solo la ficha pelada. */
        private fun pedir(idioma: String, entera: Boolean = true): JsonObject? = pedir(
            peticion.url.newBuilder().setQueryParameter("language", idioma).apply {
                val anexos = peticion.url.queryParameter(ANEXOS)?.split(',')?.filter { entera && it != "images" }.orEmpty()
                removeAllQueryParameters(ANEXOS)
                removeAllQueryParameters(IDIOMA_IMAGENES)
                if (anexos.isNotEmpty()) addQueryParameter(ANEXOS, anexos.joinToString(","))
            }.build(),
        )

        private fun pedir(url: HttpUrl): JsonObject? = try {
            cadena.proceed(peticion.newBuilder().url(url).build()).use { r -> if (r.isSuccessful) r.body?.string()?.let(::leer) else null }
        } catch (e: IOException) {
            if (cadena.call().isCanceled()) throw e
            null
        }
    }

    companion object {
        /** El campo que llevan las respuestas a las que les ha faltado una vuelta. */
        const val INCOMPLETA = "balootv_incompleta"

        /** Lo que una lista espera, como mucho, a que se le miren los carteles de España. */
        private const val PLAZO_MS = 2_500L
        private const val MAXIMO = 3_000
        private const val ANEXOS = "append_to_response"
        private const val IDIOMA_IMAGENES = "include_image_language"
        private val CON_LETRAS = setOf("es", "en", null)
        private val LISTAS = listOf("results", "parts", "cast", "crew")

        private val FICHA = Regex("/(?:movie|tv)/\\d+$")
        private val SAGA = Regex("/collection/\\d+$")
        private val LISTA = Regex("/discover/|/trending/|/(?:movie|tv)/[a-z_]+$|/(?:movie|tv)/\\d+/(?:recommendations|similar)$")
        private val CREDITOS = Regex("/person/\\d+/combined_credits$")
        private val TEMPORADA = Regex("/season/\\d+$")
        private val EPISODIO = Regex("/season/\\d+/episode/\\d+$")
        private val RAIZ = Regex("^(.*?)/(?:movie|tv|collection|discover|trending|search|person)/.*$")

        private fun clase(ruta: String): Clase? = when {
            FICHA.containsMatchIn(ruta) -> Clase.FICHA
            EPISODIO.containsMatchIn(ruta) -> Clase.EPISODIO
            TEMPORADA.containsMatchIn(ruta) -> Clase.TEMPORADA
            CREDITOS.containsMatchIn(ruta) -> Clase.CREDITOS
            SAGA.containsMatchIn(ruta) -> Clase.SAGA
            "/search/" in ruta -> Clase.BUSQUEDA
            LISTA.containsMatchIn(ruta) -> Clase.LISTA
            else -> null
        }

        private fun raiz(url: HttpUrl) = RAIZ.find(url.encodedPath)?.groupValues?.get(1).orEmpty()

        private fun conImagenes(p: Request): Request {
            val anexos = p.url.queryParameter(ANEXOS)?.split(',').orEmpty().filter { it.isNotEmpty() }
            if ("images" in anexos) return p
            return p.newBuilder().url(
                p.url.newBuilder().setQueryParameter(ANEXOS, (anexos + "images").joinToString(",")).setQueryParameter(IDIOMA_IMAGENES, "es,en").build(),
            ).build()
        }

        private fun leer(cuerpo: String): JsonObject? = runCatching { Json.parseToJsonElement(cuerpo) as? JsonObject }.getOrNull()

        /** Un título en japonés, chino o coreano no se lee. Cuenta como que falta y se sigue con el siguiente idioma. */
        internal fun legible(titulo: String?): String? = titulo?.takeUnless { TituloEspanol.esJapones(it) || COREANO.containsMatchIn(it) }

        // Sin \p{Is…}, que el ICU de Android 9 no lo acepta (ver TituloEspanol).
        private val COREANO = Regex("[\\u1100-\\u11FF\\u3130-\\u318F\\uAC00-\\uD7AF]")

        private fun claveTitulo(o: JsonObject) = if ("title" in o) "title" else "name"

        internal fun campos(o: JsonObject) = CamposTmdb(
            titulo = legible(o.texto(claveTitulo(o))),
            tituloOriginal = o.texto("original_title") ?: o.texto("original_name"),
            idiomaOriginal = o.texto("original_language"),
            sinopsis = o.texto("overview"),
            cartel = o.texto("poster_path"),
        )

        /** El mismo título en varios idiomas, con lo mejor de cada uno. */
        private fun titulo(porOrden: List<JsonObject>): JsonObject {
            val primero = porOrden.first()
            if (porOrden.size == 1) return primero
            val c = ReglaFalta.juntar(porOrden.map(::campos)) ?: return primero
            return JsonObject(primero + listOfNotNull(
                c.titulo?.let { claveTitulo(primero) to JsonPrimitive(it) },
                c.sinopsis?.let { "overview" to JsonPrimitive(it) },
                c.cartel?.let { "poster_path" to JsonPrimitive(it) },
            ))
        }

        private fun conListas(o: JsonObject, porOrden: List<JsonObject>): JsonObject {
            if (porOrden.size == 1) return o
            return JsonObject(o + LISTAS.filter { porOrden.first()[it] is JsonArray }.associateWith { l ->
                val mapas = porOrden.map { x -> elementos(x, l).associateBy(::clave) }
                JsonArray((porOrden.first()[l] as JsonArray).map { e ->
                    val x = e as? JsonObject
                    // Lo suyo por delante: en los créditos un mismo título sale una vez por papel.
                    if (x == null || persona(x)) e else titulo(listOf(x) + mapas.drop(1).mapNotNull { it[clave(x)] })
                })
            })
        }

        private fun recomendadas(o: JsonObject) = (o["recommendations"] as? JsonObject)?.let { elementos(it, "results") }.orEmpty()

        private fun conRecomendadas(o: JsonObject, porOrden: List<JsonObject>): JsonObject {
            if (porOrden.size == 1 || porOrden.first()["recommendations"] !is JsonObject) return o
            val l = porOrden.mapNotNull { it["recommendations"] as? JsonObject }
            return JsonObject(o + ("recommendations" to conListas(l.first(), l)))
        }

        /**
         * [o] con los nombres de la fila «Dirección y reparto» en letras latinas (Android TV, `Reparto.conNombres`). TMDB da algunos en
         * caracteres japoneses, chinos o coreanos: esos salen del primer idioma de vuelta que los tenga en letras latinas, y si no hay
         * ninguno se quedan como están. El personaje que falte sale también de las vueltas, pero por él no se pide ninguna.
         */
        private fun conReparto(o: JsonObject, porOrden: List<JsonObject>, tipo: TipoFila): JsonObject {
            if (porOrden.size == 1) return o
            val fila = Reparto.deFicha(porOrden.first(), tipo).orEmpty()
            val otras = porOrden.drop(1).map { l -> Reparto.deFicha(l, tipo).orEmpty().associateBy { it.id } }
            val cambios = fila.associate { p ->
                val nombre = if (legible(p.nombre) != null) null else otras.firstNotNullOfOrNull { legible(it[p.id]?.nombre) }
                val personaje = if (p.segundaLinea != null) null else otras.firstNotNullOfOrNull { it[p.id]?.personaje }
                p.id to listOfNotNull(
                    nombre?.let { "name" to JsonPrimitive(it) },
                    personaje?.let {
                        val suyo = "character" to JsonPrimitive(it)
                        if (tipo == TipoFila.SERIE) "roles" to JsonArray(listOf(JsonObject(mapOf(suyo, "episode_count" to JsonPrimitive(1))))) else suyo
                    },
                )
            }.filterValues { it.isNotEmpty() }
            if (cambios.isEmpty()) return o
            fun JsonObject.puestos(lista: String): JsonObject {
                val l = get(lista) as? JsonArray ?: return this
                return JsonObject(this + (lista to JsonArray(l.map { e -> (e as? JsonObject)?.let { x -> cambios[x.entero("id")]?.let { JsonObject(x + it) } } ?: e })))
            }
            val anexo = Reparto.anexo(tipo)
            val creditos = o[anexo] as? JsonObject ?: return o
            return JsonObject(o.puestos("created_by") + (anexo to creditos.puestos("cast").puestos("crew")))
        }

        private fun elementos(o: JsonObject, lista: String): List<JsonObject> = (o[lista] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

        private fun persona(o: JsonObject) = o.texto("media_type") == "person"

        private fun serie(o: JsonObject) = o.texto("media_type")?.let { it == "tv" } ?: ("title" !in o)

        private fun clave(o: JsonObject) = "${if (serie(o)) "tv" else "movie"}:${o.entero("id")}:"

        /** Donde hay de todo solo cuenta el título, y de lo que se vaya a enseñar, que es lo que tiene cartel. */
        private fun sinTitulo(o: JsonObject) = !persona(o) && !o.texto("poster_path").isNullOrBlank() && ReglaFalta.titulo(campos(o))

        private fun imagenes(l: JsonElement?): List<ImagenConLetras> = (l as? JsonArray).orEmpty().mapNotNull { e ->
            (e as? JsonObject)?.let { ImagenConLetras(it.texto("file_path"), it.texto("iso_639_1"), it.texto("iso_3166_1")) }
        }

        private fun JsonObject.texto(campo: String): String? = (get(campo) as? JsonPrimitive)?.takeIf { it.isString }?.content

        private fun JsonObject.entero(campo: String): Int? = (get(campo) as? JsonPrimitive)?.intOrNull
    }
}
