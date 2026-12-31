package app.balootv.cerebro.catalogo

import app.balootv.cerebro.idioma.RegionContenido
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * «Lo más visto del mes» de cada plataforma. Trakt no lo sabe por plataforma: se coge su lista del mes, más larga
 * ([CUANTOS]), y de cada título se mira dónde está en el país de [region] ([donde], lo mismo que el logo de los carteles) y su ficha.
 *
 * Son cientos de consultas, así que se hacen por detrás y una vez al día por tipo: de [A_LA_VEZ] en [A_LA_VEZ] y
 * aprovechando lo ya sabido (dónde está cada título, tres días en la caché de su cliente; su ficha, [DIAS_FICHA]).
 * Lo hecho se guarda en [fichero]; mientras se renueva, o si Trakt falla, vale lo anterior.
 * Como en la app de Android TV, la misma regla para el móvil y para Windows.
 */
class MasVistoPlataformas(
    /** Los ids de TMDB de una página (desde 1) de lo más visto del mes de Trakt, de [POR_PAGINA]; null si falla. */
    private val deTrakt: suspend (TipoFila, Int) -> List<Int?>?,
    /** Los ids de las plataformas de ese país donde está un título; null si no se sabe. */
    private val donde: suspend (TipoFila, Int) -> Set<Int>?,
    private val tmdb: FuenteTmdb,
    private val fichero: File?,
    private val ambito: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val hoy: () -> LocalDate = LocalDate::now,
    private val region: RegionContenido = RegionContenido.CASTELLANO,
    /** Cómo se hace la de otra región, con su fichero; null si no se sabe. */
    private val deOtra: ((RegionContenido) -> MasVistoPlataformas)? = null,
) {
    private val otras = ConcurrentHashMap<RegionContenido, MasVistoPlataformas>()
    private val nuestras = ConfigCatalogo.plataformas(region).map { it.id }.toSet()

    /** La de esa [region]. */
    fun en(region: RegionContenido): MasVistoPlataformas? =
        if (region == this.region) this else deOtra?.let { hacer -> otras.computeIfAbsent(region) { hacer(it) } }

    /** Un título de la lista con las plataformas de la app en las que está y el día en que se pidió su ficha. */
    private class Puesto(val titulo: Titulo, val plataformas: Set<Int>, val dia: LocalDate)
    private class Lista(val dia: LocalDate, val puestos: List<Puesto>)

    private val listas = ConcurrentHashMap<TipoFila, Lista>()
    /** Lo que se va sabiendo de la lista que se está haciendo, por su puesto; solo se enseña si no hay otra. */
    private val aMedias = ConcurrentHashMap<TipoFila, ConcurrentHashMap<Int, Puesto>>()
    private val trabajos = HashMap<TipoFila, Job>()
    private val disco = Mutex()
    @Volatile private var leido = false
    /** El último día en que se pidió lo de una plataforma; null, nunca. */
    @Volatile private var usado: LocalDate? = null

    /**
     * Pone en marcha por detrás la lista de hoy, si falta. Devuelve el trabajo solo si todavía no hay ninguna lista
     * completa que enseñar (ni de otro día): al acabar, lo que se haya enseñado se puede completar.
     */
    suspend fun preparar(tipo: TipoFila): Job? {
        leer()
        val trabajo = synchronized(trabajos) {
            trabajos[tipo]?.takeIf { it.isActive }
                ?: if (listas[tipo]?.dia == hoy()) null else ambito.launch { hacer(tipo) }.also { trabajos[tipo] = it }
        }
        return trabajo?.takeIf { !listas.containsKey(tipo) }
    }

    /**
     * Como [preparar], pero solo para quien ha visto lo de alguna plataforma en los últimos [DIAS_DE_USO] días: a los
     * demás no se les hace ninguna consulta hasta que eligen una.
     */
    suspend fun adelantar(tipo: TipoFila): Job? {
        leer()
        val ultimo = usado ?: return null
        return if (ultimo.plusDays(DIAS_DE_USO).isAfter(hoy())) preparar(tipo) else null
    }

    /** Si la lista de [tipo] está entera (de hoy o de otro día): lo que dé [de] ya no va a crecer en un rato. */
    fun entera(tipo: TipoFila): Boolean = listas.containsKey(tipo)

    /** Lo más visto del mes en la plataforma [plataforma], en el orden de Trakt; la primera vez, lo que dé tiempo en [ESPERA_MS]. */
    suspend fun de(tipo: TipoFila, plataforma: Int): List<Titulo> {
        leer()
        val dia = hoy()
        if (usado != dia) {
            usado = dia
            escribir()
        }
        val trabajo = preparar(tipo) ?: return listas[tipo]?.puestos.orEmpty().en(tipo, plataforma)
        withTimeoutOrNull(ESPERA_MS) {
            while (trabajo.isActive && sabidos(tipo).en(tipo, plataforma).size < BASTANTES) delay(100)
        }
        return (listas[tipo]?.puestos ?: sabidos(tipo)).en(tipo, plataforma)
    }

    private fun sabidos(tipo: TipoFila): List<Puesto> = aMedias[tipo]?.entries.orEmpty().sortedBy { it.key }.map { it.value }

    /**
     * Los de una plataforma, con las reglas de siempre: con cartel y sinopsis en castellano y, en series, sin anime ni
     * programas. Se quitan aquí y no al guardar, para no pedir su ficha cada día.
     */
    private fun List<Puesto>.en(tipo: TipoFila, plataforma: Int): List<Titulo> =
        filter { plataforma in it.plataformas }.map { it.titulo }
            .filter { t ->
                !t.poster.isNullOrBlank() && !t.sinopsis.isNullOrBlank() && t.nombre.isNotBlank() &&
                    (tipo == TipoFila.PELICULA || (!ConfigCatalogo.esAnime(t) && t.generos.none { it in ConfigCatalogo.PROGRAMAS }))
            }
            .distinctBy { it.tmdbId }

    private suspend fun hacer(tipo: TipoFila) {
        try {
            val dia = hoy()
            val ids = ranking(tipo) ?: return
            // Lo de la lista anterior y lo de un intento que no llegó a guardarse (se fue la red): sus fichas valen.
            val antes = (sabidos(tipo) + listas[tipo]?.puestos.orEmpty()).associateBy { it.titulo.tmdbId }
            val puestos = ConcurrentHashMap<Int, Puesto>()
            aMedias[tipo] = puestos
            val siguiente = AtomicInteger()
            val fallos = AtomicInteger()
            coroutineScope {
                repeat(A_LA_VEZ) {
                    launch {
                        while (true) {
                            val i = siguiente.getAndIncrement()
                            val id = ids.getOrNull(i) ?: break
                            val sitios = donde(tipo, id)
                            if (sitios == null) { fallos.incrementAndGet(); continue }
                            val suyas = sitios.intersect(nuestras)
                            if (suyas.isEmpty()) continue
                            val sabida = antes[id]?.takeIf { it.dia.plusDays(DIAS_FICHA).isAfter(dia) }
                            val titulo = sabida?.titulo ?: tmdb.ficha(tipo, id)
                            if (titulo == null) { fallos.incrementAndGet(); continue }
                            puestos[i] = Puesto(titulo, suyas, sabida?.dia ?: dia)
                        }
                    }
                }
            }
            // Con muchos huecos (se ha ido la red) no se da por hecha: en la próxima visita sigue, casi todo ya sabido.
            if (fallos.get() > ids.size / 10) return
            val lista = Lista(dia, sabidos(tipo))
            if (lista.puestos.isEmpty()) return
            listas[tipo] = lista
            aMedias.remove(tipo)
            escribir()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Sin lista nueva: vale la anterior y se vuelve a intentar en la próxima visita.
        }
    }

    /** Los [CUANTOS] primeros de Trakt, página a página; null si alguna falla o no hay ninguno. */
    private suspend fun ranking(tipo: TipoFila): List<Int>? {
        val ids = ArrayList<Int>()
        for (pagina in 1..PAGINAS) {
            val p = deTrakt(tipo, pagina) ?: return null
            ids += p.filterNotNull()
            if (p.size < POR_PAGINA) break
        }
        return ids.distinct().takeIf { it.isNotEmpty() }
    }

    private suspend fun leer() {
        if (leido) return
        disco.withLock {
            if (leido) return
            withContext(Dispatchers.IO) {
                val f = fichero?.takeIf { it.exists() } ?: return@withContext
                runCatching {
                    val o = Json.parseToJsonElement(f.readText()) as JsonObject
                    usado = (o[USADO] as? JsonPrimitive)?.content?.let(LocalDate::parse)
                    TipoFila.entries.forEach { tipo ->
                        val l = o[tipo.name] as? JsonObject ?: return@forEach
                        listas[tipo] = Lista(LocalDate.parse((l["dia"] as JsonPrimitive).content), (l["titulos"] as JsonArray).mapNotNull { e ->
                            val p = e as JsonObject
                            TmdbCatalogoJson.deGuardado(p)?.let { t ->
                                Puesto(
                                    t, (p["plataformas"] as JsonArray).mapNotNullTo(HashSet()) { (it as? JsonPrimitive)?.intOrNull },
                                    LocalDate.parse((p["ficha"] as JsonPrimitive).content),
                                )
                            }
                        })
                    }
                }
            }
            leido = true
        }
    }

    private suspend fun escribir() = disco.withLock {
        val f = fichero ?: return@withLock
        withContext(Dispatchers.IO) {
            runCatching {
                val o = buildJsonObject {
                    usado?.let { put(USADO, it.toString()) }
                    listas.forEach { (tipo, l) ->
                        put(tipo.name, buildJsonObject {
                            put("dia", l.dia.toString())
                            put("titulos", JsonArray(l.puestos.map { p ->
                                JsonObject(TmdbCatalogoJson.aGuardado(p.titulo) + mapOf(
                                    "plataformas" to JsonArray(p.plataformas.map(::JsonPrimitive)),
                                    "ficha" to JsonPrimitive(p.dia.toString()),
                                ))
                            }))
                        })
                    }
                }
                f.parentFile?.mkdirs()
                // Se escribe aparte y se cambia de golpe: un cierre a medias no deja el fichero roto.
                val temporal = File(f.parentFile, f.name + ".tmp")
                temporal.writeText(o.toString())
                Files.move(temporal.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            }
        }
    }

    companion object {
        const val FICHERO = "balootv_mas_visto_plataformas.json"
        /** Lo que se le pide a Trakt por página (admite hasta 250) y cuántas páginas. */
        const val POR_PAGINA = 150
        const val PAGINAS = 2
        const val CUANTOS = POR_PAGINA * PAGINAS
        const val A_LA_VEZ = 2
        /** Días que se sigue adelantando la lista a quien filtró por plataforma. */
        const val DIAS_DE_USO = 30L
        private const val USADO = "usado"
        /** Días que vale la ficha de un título (nombre, cartel, sinopsis): cambia poco. */
        const val DIAS_FICHA = 7L
        /** La primera vez, lo que la pestaña espera por esta fila, y los títulos con los que ya no espera más. */
        const val ESPERA_MS = 2_500L
        const val BASTANTES = 10
        /** Con una plataforma elegida, «Lo más visto del mes» y las temáticas con menos títulos que estos no salen. */
        const val MINIMO = 5

        /** La de la app: la lista del mes de [trakt], las plataformas de [plataformas] y lo hecho guardado en [carpeta]. */
        fun deLaApp(trakt: FuenteMasVisto, plataformas: FuentePlataformas, tmdb: FuenteTmdb, carpeta: File): MasVistoPlataformas {
            fun en(region: RegionContenido): MasVistoPlataformas = MasVistoPlataformas(
                deTrakt = { tipo, pagina -> trakt.masVistoPagina(tipo, pagina, POR_PAGINA) },
                donde = plataformas.en(region)::plataformas, tmdb = tmdb.en(region), fichero = File(carpeta, region.fichero(FICHERO)),
                region = region, deOtra = ::en,
            )
            return en(RegionContenido.CASTELLANO)
        }
    }
}
