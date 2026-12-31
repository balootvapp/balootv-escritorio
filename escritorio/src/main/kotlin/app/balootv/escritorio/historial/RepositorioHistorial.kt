package app.balootv.escritorio.historial

import app.balootv.escritorio.datos.FicheroJson
import app.balootv.escritorio.inicio.DeTrakt
import app.balootv.escritorio.inicio.Tipo
import app.balootv.escritorio.inicio.Titulo
import app.balootv.escritorio.trakt.Escritura
import app.balootv.escritorio.trakt.RepositorioTrakt
import app.balootv.escritorio.trakt.TraktVez
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.nullable
import java.io.File
import java.time.Duration
import java.time.Instant

/** Por qué no se ha podido leer el historial. [codigo]: con el que ha contestado Trakt; null si no ha contestado. */
class FalloHistorial(val codigo: Int?) : Exception(codigo?.toString())

/** Un episodio visto, con los números de Trakt. */
data class EpisodioVisto(val temporada: Int, val numero: Int)

/** Una vez que se vio algo; [id] es el de Trakt para esa vez. [episodio] es null en las películas. */
data class EntradaHistorial(val id: Long, val titulo: Titulo, val episodio: EpisodioVisto?, val vistoEn: Instant) {
    /** Qué se vio, sin contar cuándo. */
    val que: Pair<String, EpisodioVisto?> get() = titulo.clave to episodio
}

/** Una vez, como se guarda. [titulo]: la clave del suyo en [HistorialGuardado.titulos], que en una serie larga es el mismo cientos de veces. */
@Serializable
data class VezGuardada(val id: Long, val titulo: String, val vistoEnMs: Long, val temporada: Int? = null, val numero: Int? = null)

/** Veces quitadas aquí que Trakt aún no sabe, de [cuenta]. [que]: ellas mismas, para devolverlas a su sitio si Trakt dice que no. */
@Serializable
data class PorQuitar(val cuenta: String, val ids: Set<Long>, val que: HistorialGuardado? = null)

/** El historial de [cuenta] que hay en este PC. [enteroMs]: cuándo se bajó entero por última vez. */
@Serializable
data class HistorialGuardado(val cuenta: String, val enteroMs: Long, val titulos: Map<String, Titulo>, val veces: List<VezGuardada>) {
    val entradas: List<EntradaHistorial> by lazy {
        veces.mapNotNull { v ->
            val titulo = titulos[v.titulo] ?: return@mapNotNull null
            val episodio = if (v.temporada != null && v.numero != null) EpisodioVisto(v.temporada, v.numero) else null
            EntradaHistorial(v.id, titulo, episodio, Instant.ofEpochMilli(v.vistoEnMs))
        }
    }

    /** Solo esas veces, con sus títulos. */
    fun solo(ids: Set<Long>): HistorialGuardado = copy(veces = veces.filter { it.id in ids }).limpio()

    /** Con las de [otro] que no estén ya. */
    fun mas(otro: HistorialGuardado): HistorialGuardado {
        val hay = veces.mapTo(HashSet()) { it.id }
        return copy(titulos = otro.titulos + titulos, veces = veces + otro.veces.filter { it.id !in hay }).limpio()
    }

    fun sin(ids: Set<Long>): HistorialGuardado = copy(veces = veces.filterNot { it.id in ids }).limpio()

    /** Con lo que ha dado Trakt [desdeMs] ese momento, que manda: lo que ya no venga se ha quitado en otro aparato. */
    fun con(items: List<TraktVez>, desdeMs: Long): HistorialGuardado {
        val nuevas = de(cuenta, enteroMs, items)
        val ids = nuevas.veces.mapTo(HashSet()) { it.id }
        return copy(titulos = titulos + nuevas.titulos, veces = nuevas.veces + veces.filter { it.vistoEnMs < desdeMs && it.id !in ids }).limpio()
    }

    private fun limpio(): HistorialGuardado {
        val usados = veces.mapTo(HashSet()) { it.titulo }
        return copy(titulos = titulos.filterKeys(usados::contains))
    }

    companion object {
        fun de(cuenta: String, enteroMs: Long, items: List<TraktVez>): HistorialGuardado {
            val titulos = HashMap<String, Titulo>()
            val veces = items.mapNotNull { v ->
                val id = v.id ?: return@mapNotNull null
                val visto = DeTrakt.instante(v.watchedAt) ?: return@mapNotNull null
                val titulo = DeTrakt.serie(v.show) ?: DeTrakt.pelicula(v.movie) ?: return@mapNotNull null
                val episodio = v.episode
                if (titulo.tipo == Tipo.SERIE && (episodio?.season == null || episodio.number == null)) return@mapNotNull null
                titulos[titulo.clave] = titulo
                VezGuardada(id, titulo.clave, visto.toEpochMilli(), episodio?.season, episodio?.number)
            }.distinctBy { it.id }
            return HistorialGuardado(cuenta, enteroMs, titulos, veces)
        }
    }
}

/**
 * Todo lo que consta visto en Trakt, cada vez con su fecha, con las reglas de Android TV. Guardado en este PC (`historial-trakt.json`)
 * para enseñarlo al momento y sin conexión.
 */
class RepositorioHistorial(
    carpeta: File,
    private val trakt: RepositorioTrakt,
    /** Las que ya no constan vistas ninguna otra vez, una por película o episodio y con su última fecha: también dejan de estarlo en este PC. */
    private val trasQuitar: suspend (ultimas: List<EntradaHistorial>) -> Unit = {},
    private val ahora: () -> Instant = Instant::now,
    /** Trakt ya ha contestado a las que se quedaron pendientes ([subirQuitadas]). */
    private val alSubir: suspend () -> Unit = {},
) {
    private val pendientes = FicheroJson(File(carpeta, "historial-por-quitar.json"), ListSerializer(PorQuitar.serializer())) { emptyList() }
    private val fichero = FicheroJson(File(carpeta, "historial-trakt.json"), HistorialGuardado.serializer().nullable) { null }
    private val _guardado = MutableStateFlow<HistorialGuardado?>(null)

    /** Lo guardado de la cuenta de ahora; null si no hay nada o aún no se ha leído. */
    val guardado: StateFlow<HistorialGuardado?> = _guardado.asStateFlow()
    private val turno = Mutex()
    private val _rechazadas = Channel<List<EntradaHistorial>>(Channel.UNLIMITED)

    /** Las que Trakt no ha querido quitar, al momento o más tarde: siguen en [guardado]. Cada una se dice una vez, y espera a que haya quien la diga. */
    val rechazadas: Flow<List<EntradaHistorial>> = _rechazadas.receiveAsFlow()

    private fun cuenta(): String? = trakt.usuario?.takeIf { trakt.conCuenta }

    /**
     * Enseña lo guardado y pide a Trakt lo nuevo: lo de los últimos [MARGEN] antes de lo más reciente, y una vez al día todo, para que
     * se vaya lo que se quitó en otro aparato. Si falla, lanza [FalloHistorial] y lo guardado se queda.
     */
    suspend fun actualizar() = turno.withLock {
        val cuenta = cuenta() ?: return@withLock
        _guardado.value = delDisco(cuenta)
        // Las que siguen pendientes aún salen en Trakt, y no vuelven aquí.
        val fuera = subirLasDe(cuenta)
        val hay = _guardado.value
        val reciente = hay?.veces?.maxOfOrNull { it.vistoEnMs }
        val momento = ahora()
        val vale = hay != null && Duration.between(Instant.ofEpochMilli(hay.enteroMs), momento).let { !it.isNegative && it < UN_DIA }
        val nuevo = if (hay == null || reciente == null || !vale) HistorialGuardado.de(cuenta, momento.toEpochMilli(), pedir(null))
        else {
            val desde = Instant.ofEpochMilli(reciente).minus(MARGEN)
            hay.con(pedir(desde.toString()), desde.toEpochMilli())
        }
        // Si entretanto se ha cambiado de cuenta, esto ya no es suyo.
        if (cuenta() == cuenta) poner(if (fuera.isEmpty()) nuevo else nuevo.sin(fuera))
    }

    /** Manda a Trakt lo que se quitó sin conexión. Al abrir el programa y al entrar en el Historial. */
    suspend fun subirQuitadas() = turno.withLock { cuenta()?.let { subirLasDe(it) }; Unit }

    private suspend fun delDisco(cuenta: String): HistorialGuardado? =
        (_guardado.value ?: withContext(Dispatchers.IO) { fichero.leer() })?.takeIf { it.cuenta == cuenta }

    /** Las de [cuenta] que siguen pendientes tras intentarlo. Si Trakt dice que no, vuelven al historial y salen en [rechazadas]. */
    private suspend fun subirLasDe(cuenta: String): Set<Long> = withContext(NonCancellable) {
        val suyas = withContext(Dispatchers.IO) { pendientes.leer() }.firstOrNull { it.cuenta == cuenta }
        val ids = suyas?.ids.orEmpty()
        if (ids.isEmpty()) return@withContext ids
        val dicho = trakt.quitarVeces(ids.toList())
        if (dicho != Escritura.HECHA && dicho != Escritura.ERROR) return@withContext ids
        withContext(Dispatchers.IO) { pendientes.cambiar { l -> l.filterNot { it.cuenta == cuenta } } }
        if (dicho == Escritura.ERROR) suyas?.que?.let { que ->
            delDisco(cuenta)?.let { poner(it.mas(que)) }
            _rechazadas.trySend(que.entradas)
        }
        runCatching { alSubir() }
        emptySet()
    }

    private suspend fun dejarPendientes(estas: HistorialGuardado) = withContext(Dispatchers.IO) {
        pendientes.cambiar { l ->
            val (suyas, otras) = l.partition { it.cuenta == estas.cuenta }
            val antes = suyas.firstOrNull()
            otras + PorQuitar(estas.cuenta, antes?.ids.orEmpty() + estas.veces.map { it.id }, antes?.que?.mas(estas) ?: estas)
        }
    }

    /**
     * Quita esas veces de Trakt y de aquí, todas en una petición. Sin conexión, o si Trakt no puede ahora, se quitan de aquí y se le mandan
     * luego, como en Android. Si Trakt contesta que no, no cambia nada y salen en [rechazadas].
     */
    suspend fun quitar(ids: List<Long>) = withContext(NonCancellable) {
        turno.withLock {
            val hay = _guardado.value ?: return@withLock
            val fuera = hay.entradas.filter { it.id in ids }
            if (fuera.isEmpty()) return@withLock
            val suyas = fuera.mapTo(HashSet()) { it.id }
            when (trakt.quitarVeces(suyas.toList())) {
                Escritura.HECHA -> Unit
                Escritura.SIN_RED, Escritura.LIMITE -> dejarPendientes(hay.solo(suyas))
                Escritura.ERROR -> return@withLock Unit.also { _rechazadas.trySend(fuera) }
            }
            val queda = hay.sin(suyas)
            poner(queda)
            val siguen = queda.entradas.mapTo(HashSet()) { it.que }
            runCatching { trasQuitar(fuera.sortedByDescending { it.vistoEn }.distinctBy { it.que }.filterNot { it.que in siguen }) }
        }
        Unit
    }

    /** Al desvincular Trakt, o al pasar a otra cuenta, lo guardado se borra. */
    suspend fun olvidarOtraCuenta() = turno.withLock {
        val suya = trakt.usuario
        if (_guardado.value?.cuenta != suya) _guardado.value = null
        withContext(Dispatchers.IO) { if (fichero.leer().let { it != null && it.cuenta != suya }) fichero.cambiar { null } }
    }

    private suspend fun poner(nuevo: HistorialGuardado) {
        _guardado.value = nuevo
        withContext(Dispatchers.IO) { runCatching { fichero.cambiar { nuevo } } }
    }

    private suspend fun pedir(desde: String?): List<TraktVez> = buildList {
        var n = 1
        do {
            val p = trakt.historial(n, desde)
            addAll(p.veces ?: throw FalloHistorial(p.codigo))
            n++
        } while (n <= p.paginas)
    }

    companion object {
        /** Lo que se vio sin conexión, o en otro aparato, llega con su fecha de entonces. */
        val MARGEN: Duration = Duration.ofDays(14)
        /**
         * Lo pendiente de subir de hasta este rato después de una vez es ella misma: Trakt la apuntó y se perdió su respuesta, o se
         * siguió viendo el final.
         */
        val MISMA_VEZ: Duration = Duration.ofHours(1)
        private val UN_DIA: Duration = Duration.ofDays(1)
    }
}
