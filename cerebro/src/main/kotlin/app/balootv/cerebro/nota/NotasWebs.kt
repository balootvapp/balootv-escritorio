package app.balootv.cerebro.nota

import app.balootv.cerebro.carteles.Ficheros
import app.balootv.cerebro.carteles.decimal
import app.balootv.cerebro.carteles.entero
import app.balootv.cerebro.carteles.objeto
import app.balootv.cerebro.carteles.objetoJson
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/*
 * BalooTV: las notas de otras webs en los carteles. Como las de IMDb, solo de lo que está en pantalla, y guardadas
 * en disco una semana (lo más que permite MDBList). Aquí van además en lotes: lo que piden los carteles que se ven a la
 * vez sale en una sola petición, que es lo que cuenta para el cupo diario. Como en la app de Android TV.
 */

/** Las notas sabidas de un título (ninguna: MDBList no lo conoce) y el día (época Unix) en que se supieron. */
data class NotasGuardadas(val notas: Map<WebNota, Float>, val dia: Long)

/** Cómo va la clave de MDBList, para Ajustes. */
enum class EstadoMdblist { SIN_CLAVE, FUNCIONA, AGOTADA, CLAVE_MALA }

object ReglaNotasWebs {
    const val DIAS = 7L

    /** Sin ninguna nota, antes: a un estreno se las ponen a los pocos días. */
    const val DIAS_SIN_NOTAS = 2L

    /** Lo que se espera a que los demás carteles de la pantalla pidan lo suyo. */
    const val JUNTAR_MS = 300L

    /** Entre una petición y la siguiente. */
    const val ENTRE_LOTES_MS = 1_000L

    /** Títulos por petición (MDBList admite 200): de sobra para una pantalla y sin una respuesta enorme. */
    const val POR_LOTE = 40

    /** Peticiones del día que no se gastan: la clave puede estar también en otras aplicaciones de la persona. */
    const val RESERVA = 50

    /** Tras un fallo de red, lo que se espera antes de volver a pedir nada; se dobla con cada fallo seguido. */
    const val PAUSA_FALLO_MS = 60_000L
    const val PAUSA_FALLO_MAXIMA_MS = 15 * 60_000L

    const val MAXIMO = 4_000

    fun vigente(g: NotasGuardadas, hoy: Long): Boolean = hoy - g.dia in 0 until (if (g.notas.isEmpty()) DIAS_SIN_NOTAS else DIAS)

    /** Lo guardado: hasta cuándo no queda cupo (0, sí queda) y los títulos. */
    fun leer(json: String): Pair<Long, Map<String, NotasGuardadas>> {
        val raiz = objetoJson(json) ?: return 0L to emptyMap()
        val pausa = raiz.entero("sin_cupo_hasta") ?: 0L
        val titulos = raiz.objeto("titulos") ?: return pausa to emptyMap()
        return pausa to titulos.entries.mapNotNull { (clave, v) ->
            val o = v as? JsonObject ?: return@mapNotNull null
            val dia = o.entero("d") ?: return@mapNotNull null
            clave to NotasGuardadas(WebNota.entries.mapNotNull { w -> o.decimal(w.letra)?.let { w to it.toFloat() } }.toMap(), dia)
        }.toMap()
    }

    /** Las vigentes, y como mucho [MAXIMO] (las más nuevas). */
    fun escribir(titulos: Map<String, NotasGuardadas>, sinCupoHasta: Long, hoy: Long): String = buildJsonObject {
        if (sinCupoHasta > 0) put("sin_cupo_hasta", sinCupoHasta)
        put("titulos", buildJsonObject {
            titulos.entries.filter { vigente(it.value, hoy) }.sortedByDescending { it.value.dia }.take(MAXIMO).forEach { (clave, g) ->
                put(clave, buildJsonObject {
                    g.notas.forEach { (w, n) -> put(w.letra, n) }
                    put("d", g.dia)
                })
            }
        })
    }.toString()
}

/**
 * Las notas de MDBList: en memoria, en disco ([fichero]) y, si no, pedidas a [cliente] con la clave de la persona
 * ([ponerClave]). Sin clave, sin cupo o con la clave mala no se pide nada y el cartel se queda con IMDb y TMDB.
 */
class NotasWebs(
    private val cliente: suspend (clave: String, lote: LoteNotas) -> RespuestaMdblist,
    private val fichero: File?,
    private val ahora: () -> Long = System::currentTimeMillis,
    private val ambito: CoroutineScope,
    private val escritura: CoroutineDispatcher = Dispatchers.IO,
) {
    /** Un título por pedir y cuántos carteles lo esperan. */
    private class Espera(val lote: Pair<Boolean, Boolean>, val id: String) {
        var esperan = 0
        val llegada = CompletableDeferred<Map<WebNota, Float>?>()
    }

    private val memoria = ConcurrentHashMap<String, NotasGuardadas>()
    private val disco = Mutex()
    @Volatile private var leido = false
    private var guardado: Job? = null

    private val cerrojo = Any()
    private val pendientes = LinkedHashMap<String, Espera>()
    private var pidiendo = false

    @Volatile private var clave: String? = null
    @Volatile private var claveMala = false
    @Volatile private var sinCupoHasta = 0L
    @Volatile private var enPausaHasta = 0L
    private var fallosSeguidos = 0

    private val _estado = MutableStateFlow(EstadoMdblist.SIN_CLAVE)
    val estado: StateFlow<EstadoMdblist> = _estado.asStateFlow()

    private fun hoy() = ahora() / 86_400_000L

    /** La clave en uso, o null si la persona no la ha puesto. */
    fun ponerClave(nueva: String?) {
        // La misma, puesta otra vez tras darse por mala: vale la pena volver a probarla.
        if (nueva == clave && !claveMala) return
        // El cupo agotado era el de la clave anterior. Al arrancar no la hay, y vale lo leído del disco.
        if (clave != null) { sinCupoHasta = 0; guardarLuego() }
        clave = nueva
        claveMala = false
        enPausaHasta = 0
        fallosSeguidos = 0
        revisarEstado()
    }

    private fun revisarEstado() {
        _estado.value = when {
            clave == null -> EstadoMdblist.SIN_CLAVE
            claveMala -> EstadoMdblist.CLAVE_MALA
            ahora() < sinCupoHasta -> EstadoMdblist.AGOTADA
            else -> EstadoMdblist.FUNCIONA
        }
    }

    /** Si ahora se puede preguntar algo a MDBList. */
    fun puedePedir(): Boolean {
        val si = clave != null && !claveMala && ahora() >= sinCupoHasta && ahora() >= enPausaHasta
        if (si && _estado.value != EstadoMdblist.FUNCIONA) revisarEstado()
        return si
    }

    /** Lo ya sabido, sin pedir nada; null si no se sabe. */
    fun sabidas(id: String, imdbId: String?, tipo: String): Map<WebNota, Float>? =
        referencias(id, imdbId, esSerie(tipo)).firstNotNullOfOrNull { memoria[it]?.takeIf { g -> ReglaNotasWebs.vigente(g, hoy()) } }?.notas

    /** Si hay algo que pedir de este título: no se sabe, tiene un id que MDBList entiende y ahora se puede. */
    fun falta(id: String, imdbId: String?, tipo: String): Boolean =
        sabidas(id, imdbId, tipo) == null && entiende(id, imdbId, tipo) && puedePedir()

    /** Si el título tiene un id que MDBList entiende. */
    fun entiende(id: String, imdbId: String?, tipo: String): Boolean = referencias(id, imdbId, esSerie(tipo)).isNotEmpty()

    /** Las notas del título; las pide si no se saben. Null si no se ha podido. Se cancela si el cartel sale de la pantalla. */
    suspend fun notas(id: String, imdbId: String?, tipo: String): Map<WebNota, Float>? {
        cargar()
        sabidas(id, imdbId, tipo)?.let { return it }
        val serie = esSerie(tipo)
        val ref = referencias(id, imdbId, serie).firstOrNull() ?: return null
        if (!puedePedir()) return null
        val espera = synchronized(cerrojo) {
            val e = pendientes.getOrPut(ref) { ref.substringAfter('|').let { Espera(serie to it.startsWith("tt"), it.removePrefix("tmdb:")) } }
            e.esperan++
            if (!pidiendo) { pidiendo = true; ambito.launch { pedirPendientes() } }
            e
        }
        try {
            return espera.llegada.await()
        } finally {
            // Nadie lo espera ya y aún no se ha pedido: no se gasta en él.
            synchronized(cerrojo) { if (--espera.esperan == 0 && pendientes[ref] === espera) pendientes.remove(ref) }
        }
    }

    private suspend fun pedirPendientes() {
        delay(ReglaNotasWebs.JUNTAR_MS)
        while (true) {
            val tomados = synchronized(cerrojo) {
                // Lo que ha llegado en el lote anterior, pedido otra vez mientras iba.
                pendientes.entries.removeAll { (ref, e) ->
                    memoria[ref]?.takeIf { ReglaNotasWebs.vigente(it, hoy()) }?.let { e.llegada.complete(it.notas) } != null
                }
                val primero = pendientes.values.firstOrNull()
                if (primero == null || !puedePedir()) {
                    // Sin poder pedir, los que esperan se quedan con lo que hay.
                    pendientes.values.forEach { it.llegada.complete(null) }
                    pendientes.clear()
                    pidiendo = false
                    return
                }
                pendientes.entries.filter { it.value.lote == primero.lote }.take(ReglaNotasWebs.POR_LOTE)
                    .map { it.key to it.value }.onEach { pendientes.remove(it.first) }
            }
            val usada = clave
            val (serie, deImdb) = tomados.first().second.lote
            val r = if (usada == null) RespuestaMdblist.Fallo
                else runCatching { cliente(usada, LoteNotas(serie, deImdb, tomados.map { it.second.id })) }.getOrDefault(RespuestaMdblist.Fallo)
            // Con la clave cambiada a mitad, la respuesta de la anterior no dice nada de la nueva.
            if (usada == clave) apuntar(r)
            if (r is RespuestaMdblist.Notas) {
                val dia = hoy()
                val llegados = r.titulos.flatMap { t ->
                    val g = NotasGuardadas(t.notas, dia)
                    listOfNotNull(t.tmdb?.let { "tmdb:$it" }, t.imdb).map { referencia(serie, it) to g }
                }.toMap()
                memoria.putAll(llegados)
                // Lo que no viene es que MDBList no lo conoce.
                tomados.forEach { (ref, _) -> if (ref !in llegados) memoria[ref] = NotasGuardadas(emptyMap(), dia) }
                guardarLuego()
            }
            tomados.forEach { (ref, e) -> e.llegada.complete(memoria[ref]?.takeIf { r is RespuestaMdblist.Notas }?.notas) }
            delay(ReglaNotasWebs.ENTRE_LOTES_MS)
        }
    }

    private fun apuntar(r: RespuestaMdblist) {
        when (r) {
            is RespuestaMdblist.Notas -> {
                fallosSeguidos = 0
                if (r.restantes != null && r.restantes <= ReglaNotasWebs.RESERVA && r.reinicio != null) sinCupoHasta = r.reinicio
            }
            is RespuestaMdblist.Agotado -> { sinCupoHasta = r.hasta; guardarLuego() }
            RespuestaMdblist.ClaveMala -> claveMala = true
            RespuestaMdblist.Fallo -> {
                val pausa = ReglaNotasWebs.PAUSA_FALLO_MS shl fallosSeguidos.coerceAtMost(4)
                enPausaHasta = ahora() + pausa.coerceAtMost(ReglaNotasWebs.PAUSA_FALLO_MAXIMA_MS)
                fallosSeguidos++
            }
        }
        revisarEstado()
    }

    /** Lee el disco una vez (fuera del hilo de la interfaz). */
    suspend fun cargar() {
        if (leido) return
        disco.withLock {
            if (leido) return
            fichero?.let { f ->
                withContext(Dispatchers.IO) { runCatching { f.takeIf { it.exists() }?.readText() }.getOrNull() }?.let {
                    val (pausa, titulos) = ReglaNotasWebs.leer(it)
                    // Nunca más de un día: con el reloj mal puesto se quedaría parado.
                    sinCupoHasta = maxOf(sinCupoHasta, pausa.takeIf { p -> p <= ahora() + 86_400_000L } ?: 0L)
                    titulos.forEach { (k, v) -> memoria.putIfAbsent(k, v) }
                }
            }
            leido = true
        }
        revisarEstado()
    }

    /** Se escribe una vez cada pocos segundos, no con cada lote. */
    private fun guardarLuego() {
        val f = fichero ?: return
        synchronized(cerrojo) {
            if (guardado?.isActive == true) return
            guardado = ambito.launch(escritura) {
                delay(5_000)
                // Sin haber leído el disco no se escribe: se perdería lo de antes.
                cargar()
                disco.withLock { runCatching { Ficheros.reemplazar(f, ReglaNotasWebs.escribir(memoria, sinCupoHasta.takeIf { it > ahora() } ?: 0L, hoy())) } }
            }
        }
    }

    private companion object {
        val NUMERO = Regex("\\d{1,9}")
        val IMDB = Regex("tt\\d{5,10}")

        fun esSerie(tipo: String) = tipo.equals("series", ignoreCase = true) || tipo.equals("tv", ignoreCase = true)

        fun referencia(serie: Boolean, id: String) = "${if (serie) "series" else "movie"}|$id"

        /** Con qué ids se busca un título, el de TMDB primero; ninguno si MDBList no lo entendería (kitsu…). */
        fun referencias(id: String, imdbId: String?, serie: Boolean): List<String> = listOfNotNull(
            id.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:")?.substringBefore(':')?.takeIf(NUMERO::matches)?.let { "tmdb:$it" },
            (imdbId?.takeIf { it.startsWith("tt") } ?: id).substringBefore(':').takeIf(IMDB::matches),
        ).map { referencia(serie, it) }
    }
}
