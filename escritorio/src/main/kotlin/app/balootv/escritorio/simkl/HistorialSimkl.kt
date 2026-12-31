package app.balootv.escritorio.simkl

import app.balootv.cerebro.inicio.EpisodioConFecha
import app.balootv.cerebro.inicio.LoVisto
import app.balootv.cerebro.inicio.TituloVisto
import app.balootv.cerebro.simkl.LoVistoSimkl
import app.balootv.cerebro.simkl.VistoResumido
import app.balootv.cerebro.simkl.VistoSimkl
import app.balootv.escritorio.datos.FicheroJson
import app.balootv.escritorio.inicio.Tipo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.nullable
import java.io.File
import java.time.Duration
import java.time.Instant

/** Un episodio visto en SIMKL (numeración de TMDB/TVDB, la que da SIMKL) y cuándo. */
@Serializable
data class EpisodioEnSimkl(override val temporada: Int, override val numero: Int, val vistoEnMs: Long) : EpisodioConFecha {
    override val vistoEn: Instant get() = Instant.ofEpochMilli(vistoEnMs)
}

/**
 * Un título visto en SIMKL, como lo guarda el móvil (`VistoCuenta`): su id de TMDB o, si SIMKL no lo da, el de IMDb; la
 * última vez que se vio, la mayor temporada con algo visto (series) y los episodios de la ventana de Seguir viendo
 * ([LoVisto.VENTANA]) cuando se bajó, de donde sale su siguiente episodio; su [estado] en SIMKL y, si está aparcado,
 * hasta cuándo sabe SIMKL de él. La lógica es la común de `:cerebro` ([LoVisto], [LoVistoSimkl]); aquí, solo cómo se
 * guarda.
 */
@Serializable
data class VistoEnSimkl(
    val tipo: Tipo,
    override val tmdb: Int? = null,
    override val imdb: String? = null,
    val nombre: String = "",
    val anio: Int? = null,
    val vistoEnMs: Long,
    override val ultimaTemporada: Int = 0,
    val recientes: List<EpisodioEnSimkl> = emptyList(),
    override val estado: String? = null,
    val estadoDesdeMs: Long? = null,
    /** Todos los episodios vistos, por temporada, para la marca de visto de la ficha (vacío en lo guardado antes de la 1.2.0). */
    val episodios: Map<Int, List<Int>> = emptyMap(),
) : TituloVisto {
    override val serie: Boolean get() = tipo == Tipo.SERIE
    override val estadoDesde: Instant? get() = estadoDesdeMs?.let(Instant::ofEpochMilli)
    val vistoEn: Instant get() = Instant.ofEpochMilli(vistoEnMs)

    companion object {
        fun de(v: VistoResumido) = VistoEnSimkl(
            tipo = if (v.pelicula) Tipo.PELICULA else Tipo.SERIE,
            tmdb = v.tmdb,
            imdb = v.imdb,
            nombre = v.nombre,
            anio = v.anio,
            vistoEnMs = v.vistoEn.toEpochMilli(),
            ultimaTemporada = v.ultimaTemporada,
            recientes = v.recientes.map { EpisodioEnSimkl(it.temporada, it.numero, it.vistoEn.toEpochMilli()) },
            estado = v.estado,
            estadoDesdeMs = v.estadoDesde?.toEpochMilli(),
            episodios = v.episodios,
        )
    }
}

/**
 * Lo visto en la cuenta [cuenta] de SIMKL, con la [marca] de `sync/activities` con que se bajó (`simkl-historial.json`).
 * [version], la de [LoVistoSimkl.VERSION] con que se guardó (1 en lo guardado sin ella).
 */
@Serializable
data class HistorialEnSimkl(val cuenta: String, val marca: String, val vistos: List<VistoEnSimkl>, val version: Int = 1) {

    /** Lo que, si cambia, obliga a rehacer las ideas ([LoVisto.huella], la misma que el móvil). */
    val huella: String get() = LoVisto.huella(vistos)

    companion object {
        /** Lo visto de SIMKL como se guarda (el resumen común de `:cerebro`, [LoVistoSimkl.resumir]). */
        fun de(cuenta: String, marca: String, vistos: List<VistoSimkl>, ahora: Instant): HistorialEnSimkl =
            HistorialEnSimkl(cuenta, marca, LoVistoSimkl.resumir(vistos, ahora).map(VistoEnSimkl::de), LoVistoSimkl.VERSION)

        /** Los episodios vistos de la serie [tmdb] (o [imdb]) en [vistos], para la marca de visto de su ficha. */
        fun episodiosVistos(vistos: List<VistoEnSimkl>, tmdb: Int?, imdb: String?): Set<Pair<Int, Int>> =
            vistos.filter { it.serie && ((tmdb != null && it.tmdb == tmdb) || (imdb != null && it.imdb == imdb)) }
                .flatMapTo(HashSet()) { LoVisto.episodiosVistos(it.episodios, it.recientes) }

        /** Cuándo se vio cada episodio reciente de esa serie. */
        fun fechas(vistos: List<VistoEnSimkl>, tmdb: Int?, imdb: String?): Map<Pair<Int, Int>, Instant> =
            vistos.filter { it.serie && ((tmdb != null && it.tmdb == tmdb) || (imdb != null && it.imdb == imdb)) }
                .flatMap { it.recientes }.associate { (it.temporada to it.numero) to it.vistoEn }

        /** De cada serie, el episodio de donde sale su siguiente ([LoVisto.enCurso]). La vista más recientemente primero. */
        fun vistoHasta(vistos: List<VistoEnSimkl>, ahora: Instant): List<Pair<VistoEnSimkl, EpisodioEnSimkl>> = LoVisto.enCurso(vistos, ahora, VistoEnSimkl::recientes)
    }
}

/**
 * Lo visto en SIMKL, guardado en `simkl-historial.json` para Seguir viendo y las ideas del Inicio, como el móvil
 * (`HistorialGuardado`): antes se mira `sync/activities` y lo visto solo se baja entero si cambió (la petición más
 * pesada; la cuota de SIMKL es de 500 al día). Seguir viendo y las ideas lo piden a la vez: se mira una vez cada
 * [MIRAR_CADA]. Nada en segundo plano: solo cuando se abre o se refresca el Inicio.
 */
class HistorialSimkl(carpeta: File, private val simkl: RepositorioSimkl, private val ahora: () -> Instant = Instant::now) {
    private val fichero = FicheroJson(File(carpeta, "simkl-historial.json"), HistorialEnSimkl.serializer().nullable) { null }
    private val cerrojo = Mutex()
    private var mirado: Pair<String, Instant>? = null

    /** Lo visto de la cuenta vinculada, al día si SIMKL contesta; si no, lo guardado. null sin SIMKL o sin nada aún. */
    suspend fun actual(): HistorialEnSimkl? = cerrojo.withLock {
        if (!simkl.conCuenta) return null
        val cuenta = simkl.cuenta ?: return null
        val guardado = withContext(Dispatchers.IO) { fichero.leer() }?.takeIf { it.cuenta == cuenta }
        val antes = mirado
        if (guardado != null && antes != null && antes.first == cuenta && Duration.between(antes.second, ahora()) < MIRAR_CADA) return guardado
        // Lo guardado con otro formato vale mientras tanto, pero se baja entero otra vez aunque nada haya cambiado.
        val (marca, vistos) = simkl.vistosSiCambio(guardado?.takeIf { it.version == LoVistoSimkl.VERSION }?.marca) ?: return guardado
        mirado = cuenta to ahora()
        if (vistos == null) return guardado
        val nuevo = HistorialEnSimkl.de(cuenta, marca, vistos, ahora())
        withContext(Dispatchers.IO) { runCatching { fichero.cambiar { nuevo } } }
        nuevo
    }

    /** Lo visto ya guardado de la cuenta vinculada, sin pedir nada a SIMKL (la ficha de una serie); null si no hay. */
    suspend fun guardado(): HistorialEnSimkl? {
        if (!simkl.conCuenta) return null
        val cuenta = simkl.cuenta ?: return null
        return withContext(Dispatchers.IO) { fichero.leer() }?.takeIf { it.cuenta == cuenta }
    }

    companion object {
        val MIRAR_CADA: Duration = Duration.ofSeconds(10)
    }
}
