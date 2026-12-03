package app.balootv.escritorio.inicio

import app.balootv.escritorio.datos.FicheroJson
import app.balootv.escritorio.trakt.Escritura
import app.balootv.escritorio.trakt.RepositorioTrakt
import app.balootv.escritorio.trakt.TraktApuntado
import app.balootv.escritorio.trakt.TraktIds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import java.io.File
import java.time.Instant

/** Un título de Mi lista. [tmdb] puede faltar en lo que llega de Trakt. */
@Serializable
data class Apuntado(
    val serie: Boolean,
    val tmdb: Int?,
    val nombre: String,
    val anio: Int? = null,
    val imdb: String? = null,
    val trakt: Int? = null,
    val apuntadoEnMs: Long = 0,
) {
    val id: String get() = tmdb?.let { "tmdb:$it" } ?: imdb ?: "trakt:$trakt"
    fun mismo(o: Apuntado) = serie == o.serie && ((tmdb != null && tmdb == o.tmdb) || (trakt != null && trakt == o.trakt) || (imdb != null && imdb == o.imdb))
}

/** Un cambio de Mi lista que aún no ha llegado a Trakt. */
@Serializable
data class CambioLista(val apuntar: Boolean, val titulo: Apuntado)

@Serializable
data class ListaGuardada(val titulos: List<Apuntado> = emptyList(), val pendientes: List<CambioLista> = emptyList())

/**
 * Mi lista: la watchlist de Trakt o, sin cuenta, una lista de este PC (`mi-lista.json`). Lo de aquí manda: cada cambio
 * se guarda primero y después se sube; lo que no llega (sin red, 420) queda pendiente y se sube al refrescar, antes de
 * leer la de Trakt, para que no se pierda.
 */
class MiLista(carpeta: File, private val trakt: RepositorioTrakt, private val ahora: () -> Instant = Instant::now) {
    private val fichero = FicheroJson(File(carpeta, "mi-lista.json"), ListaGuardada.serializer()) { ListaGuardada() }
    private val cerrojo = Mutex()
    private val _titulos = MutableStateFlow(fichero.leer().titulos)
    val titulos: StateFlow<List<Apuntado>> = _titulos.asStateFlow()

    /** Lo que avisa Ajustes: el último cambio chocó con el límite de la cuenta de Trakt (420). */
    @Volatile var limite: Boolean = false
        private set

    fun contiene(serie: Boolean, tmdb: Int): Boolean = _titulos.value.any { it.serie == serie && it.tmdb == tmdb }

    /** Con Trakt: sube lo pendiente y trae la watchlist. Si Trakt no contesta, se queda la de aquí. */
    suspend fun refrescar() = cerrojo.withLock {
        if (!trakt.conCuenta) return@withLock
        subirPendientes()
        val remota = trakt.miLista() ?: return@withLock
        val pendientes = fichero.leer().pendientes
        val titulos = remota.mapNotNull(::deTrakt).let { lista ->
            // Lo que aún no subió manda sobre lo que dice Trakt.
            pendientes.fold(lista) { acc, c -> if (c.apuntar) listOf(c.titulo) + acc.filterNot { it.mismo(c.titulo) } else acc.filterNot { it.mismo(c.titulo) } }
        }
        guardar(ListaGuardada(titulos, pendientes))
    }

    /** Pone o quita [titulo]. Devuelve si ahora está. */
    suspend fun alternar(titulo: Apuntado): Boolean = cerrojo.withLock {
        val actual = fichero.leer()
        val esta = actual.titulos.any { it.mismo(titulo) }
        val nuevo = titulo.copy(apuntadoEnMs = ahora().toEpochMilli())
        val titulos = if (esta) actual.titulos.filterNot { it.mismo(titulo) } else listOf(nuevo) + actual.titulos
        val cambio = CambioLista(!esta, nuevo)
        val pendientes = if (trakt.conCuenta) actual.pendientes.filterNot { it.titulo.mismo(titulo) } + cambio else emptyList()
        guardar(ListaGuardada(titulos, pendientes))
        if (trakt.conCuenta) subirPendientes()
        !esta
    }

    private suspend fun subirPendientes() {
        val pendientes = fichero.leer().pendientes.takeIf { it.isNotEmpty() } ?: return
        val quedan = mutableListOf<CambioLista>()
        for (c in pendientes) {
            val ids = TraktIds(trakt = c.titulo.trakt, tmdb = c.titulo.tmdb, imdb = c.titulo.imdb)
            val r = if (c.apuntar) trakt.apuntar(c.titulo.serie, ids) else trakt.desapuntar(c.titulo.serie, ids)
            limite = r == Escritura.LIMITE
            // Un error de Trakt que no es de red ni de límite (un título que no conoce) no se reintenta en bucle.
            if (r == Escritura.SIN_RED || r == Escritura.LIMITE) quedan += c
        }
        guardar(fichero.leer().copy(pendientes = quedan))
    }

    private fun guardar(g: ListaGuardada) {
        fichero.cambiar { g }
        _titulos.value = g.titulos
    }

    private fun deTrakt(a: TraktApuntado): Apuntado? {
        val enMs = a.listedAt?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: 0
        a.movie?.let { m -> return Apuntado(false, m.ids?.tmdb, m.title.orEmpty(), m.year, m.ids?.imdb, m.ids?.trakt, enMs) }
        a.show?.let { s -> return Apuntado(true, s.ids?.tmdb, s.title.orEmpty(), s.year, s.ids?.imdb, s.ids?.trakt, enMs) }
        return null
    }
}
