package app.balootv.cerebro.carteles

import app.balootv.cerebro.catalogo.NotasCarteles
import app.balootv.cerebro.idioma.RegionContenido
import app.balootv.cerebro.idioma.RegionEnUso
import app.balootv.cerebro.nota.NotasWebs
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/*
 * BalooTV: lo que a un cartel le falta (cartel sin letras, logotipo, género, año, nota de TMDB) sale de TMDB, título a
 * título, con una sola petición. Como las notas de IMDb (NotasCarteles): solo lo que está en pantalla, con una pausa
 * por si se pasa de largo, de dos en dos, y guardado en disco. Con el cartel de siempre aquí no se entra.
 * Como en la app de Android TV.
 */

/** Una ficha sabida y el día (época Unix) en que se supo. */
data class FichaGuardada(val ficha: FichaCartel, val dia: Long)

object ReglaFichas {
    /** Los carteles y el género casi no cambian. */
    const val DIAS = 30L

    /** Sin cartel sin letras o sin logotipo, antes: a un estreno se los ponen a los pocos días. */
    const val DIAS_A_MEDIAS = 4L

    /** Para las etiquetas, menos: a una serie le ponen temporada y a un estreno le cambian el día. */
    const val DIAS_FECHAS = 7L

    /** Si las fechas de una ficha vigente aún sirven. */
    fun conFechas(g: FichaGuardada, hoy: Long): Boolean =
        g.ficha.conFechas && (hoy - g.dia < DIAS_FECHAS || ReglaEtiquetas.cerrada(g.ficha, LocalDate.ofEpochDay(hoy)))

    /** Más de esto en disco y se quitan las más viejas (unos 200 bytes cada una). */
    const val MAXIMO = 2_000

    fun vigente(g: FichaGuardada, hoy: Long): Boolean =
        // Y a lo que está por salir le cambian la fecha.
        hoy - g.dia in 0 until (if (g.ficha.limpio != null && g.ficha.logo != null && !ReglaEtiquetas.sinSalir(g.ficha, LocalDate.ofEpochDay(hoy))) DIAS else DIAS_A_MEDIAS)

    /** La clave de un título: su tipo y su id de IMDb si lo trae, o el suyo. La misma con la que se busca después. */
    fun clave(id: String, imdbId: String?, tipo: String): String =
        "${if (esSerie(tipo)) "series" else "movie"}|${imdbId?.takeIf { it.startsWith("tt") } ?: id}"

    fun esSerie(tipo: String): Boolean = tipo.equals("series", ignoreCase = true) || tipo.equals("tv", ignoreCase = true)

    /** Peticiones a la vez, como mucho. */
    const val A_LA_VEZ = 2

    fun leer(json: String): Map<String, FichaGuardada> {
        val fichas = objetoJson(json)?.objeto("fichas") ?: return emptyMap()
        return fichas.entries.mapNotNull { (k, v) ->
            val o = v as? JsonObject ?: return@mapNotNull null
            val dia = o.entero("d") ?: return@mapNotNull null
            fun t(c: String) = o.texto(c)
            k to FichaGuardada(
                FichaCartel(t("g"), t("a"), t("n")?.toFloatOrNull(), t("c"), t("l"), conImagenes = true, imdbId = t("i"),
                    t("e"), t("h"), t("t")?.split(',').orEmpty(), conFechas = t("f") != null), dia,
            )
        }.toMap()
    }

    fun leerLuces(json: String): Map<String, LuzCartel> {
        val o = objetoJson(json)?.objeto("luces") ?: return emptyMap()
        return o.entries.mapNotNull { (k, v) -> v.texto()?.let(LuzCartel::deTexto)?.let { k to it } }.toMap()
    }

    /** Las vigentes, y como mucho [MAXIMO] (las más nuevas), con la luz de sus imágenes. */
    fun escribir(fichas: Map<String, FichaGuardada>, luces: Map<String, LuzCartel>, hoy: Long): String = buildJsonObject {
        put("fichas", buildJsonObject {
            fichas.entries.filter { vigente(it.value, hoy) }.sortedByDescending { it.value.dia }.take(MAXIMO).forEach { (clave, g) ->
                put(clave, buildJsonObject {
                    val f = g.ficha
                    listOf("g" to f.genero, "a" to f.ano, "n" to f.nota?.toString(), "c" to f.limpio, "l" to f.logo, "i" to f.imdbId, "e" to f.estreno, "h" to f.enCasa,
                        "t" to f.temporadas.joinToString(",").ifEmpty { null }, "f" to "1".takeIf { f.conFechas })
                        .forEach { (c, v) -> v?.let { put(c, it) } }
                    put("d", g.dia)
                })
            }
        })
        put("luces", buildJsonObject { luces.entries.take(MAXIMO).forEach { (k, v) -> put(k, v.aTexto()) } })
    }.toString()
}

/**
 * Las fichas de los carteles: en memoria, en disco ([fichero]) y, si no, pedidas a [fuente] (un fallo no se guarda y
 * se vuelve a pedir la próxima vez).
 */
class FichasCarteles(
    private val fuente: suspend (id: String, tipo: String) -> Result<FichaCartel>,
    private val fichero: File?,
    private val hoy: () -> Long = { System.currentTimeMillis() / 86_400_000L },
    private val ambito: CoroutineScope,
    private val escritura: CoroutineDispatcher = Dispatchers.IO,
) {
    private val memoria = ConcurrentHashMap<String, FichaGuardada>()
    private val luces = ConcurrentHashMap<String, LuzCartel>()
    private val turno = Semaphore(ReglaFichas.A_LA_VEZ)
    private val disco = Mutex()
    @Volatile private var leido = false
    private var guardado: Job? = null

    /** Lo ya sabido, sin pedir nada: para pintar al momento lo que está en memoria. [fechas]: solo si se le miraron. */
    fun sabida(id: String, imdbId: String?, tipo: String, fechas: Boolean = false): FichaCartel? =
        memoria[ReglaFichas.clave(id, imdbId, tipo)]?.takeIf { ReglaFichas.vigente(it, hoy()) && (!fechas || ReglaFichas.conFechas(it, hoy())) }?.ficha

    /** La ficha del título; la pide si no se sabe. Null si no se ha podido. Se cancela si el cartel sale de la pantalla. */
    suspend fun ficha(id: String, imdbId: String?, tipo: String, fechas: Boolean = false): FichaCartel? {
        cargar()
        sabida(id, imdbId, tipo, fechas)?.let { return it }
        return turno.withPermit {
            sabida(id, imdbId, tipo, fechas)?.let { return@withPermit it }
            // Mejor con su id de TMDB, que ahorra buscar la pareja del de IMDb.
            val usado = if (id.startsWith("tmdb:")) id else imdbId?.takeIf { it.startsWith("tt") } ?: id
            val f = fuente(usado, tipo).getOrElse { return@withPermit null }
            if (!f.entera) return@withPermit f
            memoria[ReglaFichas.clave(id, imdbId, tipo)] = FichaGuardada(f, hoy())
            guardarLuego()
            f
        }
    }

    /** La luz y el color de la imagen [ruta]: se calculan una vez y se guardan. */
    fun luz(ruta: String, calcular: () -> LuzCartel): LuzCartel = luces[ruta] ?: calcular().also { luces[ruta] = it; guardarLuego() }

    /** Lee el disco una vez (fuera del hilo de la interfaz). La aplicación la llama antes de cambiar de estilo. */
    suspend fun cargar() {
        if (leido) return
        disco.withLock {
            if (leido) return
            fichero?.let { f ->
                withContext(Dispatchers.IO) {
                    runCatching { f.takeIf { it.exists() }?.readText() }.getOrNull()?.let { t ->
                        ReglaFichas.leer(t).forEach { (k, v) -> memoria.putIfAbsent(k, v) }
                        ReglaFichas.leerLuces(t).forEach { (k, v) -> luces.putIfAbsent(k, v) }
                    }
                }
            }
            leido = true
        }
    }

    /** Se escribe una vez cada pocos segundos, no con cada ficha. */
    private fun guardarLuego() {
        val f = fichero ?: return
        synchronized(this) {
            if (guardado?.isActive == true) return
            guardado = ambito.launch(escritura) {
                delay(10_000)
                // Sin haber leído el disco no se escribe: se perdería lo de antes.
                cargar()
                disco.withLock { runCatching { Ficheros.reemplazar(f, ReglaFichas.escribir(memoria, luces, hoy())) } }
            }
        }
    }
}

/**
 * Pide la ficha de un cartel a TMDB. [tmdbDe]: el id de TMDB de uno de IMDb. Con una petición basta en cualquier [region], porque de aquí
 * no salen ni el título ni la sinopsis y las imágenes llegan en todos los idiomas. Solo si el logotipo que toca es el de España y la región
 * lo aparta se pide además cómo se llama allí ([app.balootv.cerebro.idioma.ReglaEspana]). Si solo falla eso, llega con [FichaCartel.entera] a false.
 */
class ClienteFichas(
    private val http: OkHttpClient,
    private val clave: String,
    private val tmdbDe: suspend (id: String, tipo: String) -> String?,
    private val base: String = "https://api.themoviedb.org/3",
    private val region: RegionContenido = RegionContenido.CASTELLANO,
) {
    suspend fun leer(id: String, tipo: String): Result<FichaCartel> = withContext(Dispatchers.IO) {
        runCatching {
            val serie = ReglaFichas.esSerie(tipo)
            val numero = id.removePrefix("tmdb:").takeIf { id.startsWith("tmdb:") }?.substringBefore(':') ?: tmdbDe(id, tipo) ?: pareja(id, serie)
                // Sin pareja en TMDB (kitsu, un id raro): no hay nada más que saber de él.
                ?: return@runCatching NADA
            val url = "$base/${if (serie) "tv" else "movie"}/$numero?api_key=$clave&language=${region.idiomaTmdb}" +
                "&append_to_response=images,external_ids${if (serie) "" else ",release_dates"}&include_image_language=es,en,null"
            val leida = http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                when {
                    r.code == 404 -> null
                    !r.isSuccessful -> throw java.io.IOException("HTTP ${r.code}")
                    else -> r.body?.charStream()?.let { LectorFichaCartel.leer(it, region) } ?: throw java.io.IOException("sin cuerpo")
                }
            } ?: return@runCatching NADA
            if (!leida.mirar) return@runCatching leida.ficha
            runCatching { enEspana(numero, serie) }.fold(leida::sabiendo) { leida.ficha.copy(entera = false) }
        }
    }

    /** Cómo se llama en España, vacío si TMDB no lo dice. */
    private fun enEspana(numero: String, serie: Boolean): String? {
        val url = "$base/${if (serie) "tv" else "movie"}/$numero?api_key=$clave&language=${RegionContenido.ESPANA}"
        return http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw java.io.IOException("HTTP ${r.code}")
            val o = objetoJson(r.body?.string() ?: throw java.io.IOException("sin cuerpo")) ?: throw java.io.IOException("sin sentido")
            o.texto("title") ?: o.texto("name")
        }
    }

    private companion object {
        /** Lo de un título que TMDB no tiene. */
        val NADA = FichaCartel(conImagenes = true, conFechas = true)
    }

    /**
     * El id de TMDB de uno de IMDb que [tmdbDe] no ha sabido decir: él contesta lo mismo sin pareja que sin red, y aquí
     * un fallo tiene que ser un fallo, o el título se quedaría días sin sus imágenes.
     */
    private fun pareja(id: String, serie: Boolean): String? {
        if (!id.startsWith("tt")) return null
        val url = "$base/find/${id.substringBefore(':')}?api_key=$clave&external_source=imdb_id"
        return http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            when {
                r.code == 404 -> null
                !r.isSuccessful -> throw java.io.IOException("HTTP ${r.code}")
                else -> (objetoJson(r.body?.string() ?: throw java.io.IOException("sin cuerpo")) ?: throw java.io.IOException("sin sentido"))
                    .lista(if (serie) "tv_results" else "movie_results")?.firstOrNull()?.let { (it as? JsonObject)?.entero("id")?.toString() }
            }
        }
    }
}

/**
 * Lo que usan los carteles para componerse. Lo crea cada app al arrancar y se lo pasa a [LoSabido]. [conClave]: si hay
 * clave de MDBList puesta; con ella, las webs que la piden cuentan. [fichas]: las del castellano. [fichasDe]: cómo se hacen las de otra
 * región, que no comparten ni memoria ni fichero; las que ya se han hecho siguen en memoria.
 */
class DatosCarteles(
    fichas: FichasCarteles? = null,
    val notas: NotasCarteles? = null,
    val webs: NotasWebs? = null,
    val conClave: () -> Boolean = { false },
    private val fichasDe: ((RegionContenido) -> FichasCarteles)? = null,
    private val region: () -> RegionContenido = { RegionEnUso.actual },
) {
    private val delCastellano = fichas
    private val otras = ConcurrentHashMap<RegionContenido, FichasCarteles>()

    /** Las de la región en que se ve ahora el contenido. Quien pide algo la mira una vez y se queda con ella. */
    val fichas: FichasCarteles?
        get() {
            val ahora = region()
            if (ahora == RegionContenido.CASTELLANO || fichasDe == null) return delCastellano
            return otras.computeIfAbsent(ahora) { fichasDe.invoke(it) }
        }
}
