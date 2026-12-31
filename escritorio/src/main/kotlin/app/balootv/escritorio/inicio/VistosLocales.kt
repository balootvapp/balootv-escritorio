package app.balootv.escritorio.inicio

import app.balootv.escritorio.datos.FicheroJson
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.time.Instant

/** Una película o un episodio visto entero en este PC. */
@Serializable
data class RegistroVisto(
    val serie: Boolean,
    val tmdb: Int,
    val nombre: String,
    val vistoEnMs: Long,
    val temporada: Int? = null,
    val episodio: Int? = null,
    val imdb: String? = null,
)

/**
 * Lo visto en este PC (`vistos.json`), para el Inicio sin cuenta y para Seguir viendo sin Trakt. Con Trakt se apunta
 * igual (allí manda Trakt). Se guardan los [MAXIMO] últimos.
 */
class VistosLocales(carpeta: File) {
    private val f = FicheroJson(File(carpeta, "vistos.json"), ListSerializer(RegistroVisto.serializer())) { emptyList() }

    fun todos(): List<RegistroVisto> = f.leer()

    /** Cuándo se vio aquí cada episodio de la serie [tmdb]. */
    fun fechasDe(tmdb: Int): Map<Pair<Int, Int>, Instant> = todos().filter { it.serie && it.tmdb == tmdb }
        .mapNotNull { r -> r.temporada?.let { t -> r.episodio?.let { (t to it) to Instant.ofEpochMilli(r.vistoEnMs) } } }.toMap()

    fun apuntar(r: RegistroVisto) = apuntar(listOf(r))

    /** Varios a la vez (una temporada), en una sola escritura. */
    fun apuntar(nuevos: List<RegistroVisto>) {
        f.cambiar { lista ->
            val claves = nuevos.mapTo(HashSet()) { it.cual }
            (lista.filterNot { it.cual in claves } + nuevos).sortedBy { it.vistoEnMs }.takeLast(MAXIMO)
        }
    }

    /** Esos [episodios] de la serie [tmdb] dejan de estar vistos en este PC. */
    fun quitar(tmdb: Int, episodios: Set<Pair<Int, Int>>) {
        f.cambiar { lista -> lista.filterNot { it.serie && it.tmdb == tmdb && (it.temporada to it.episodio) in episodios } }
    }

    /** La película [tmdb] deja de estar vista en este PC. */
    fun quitarPelicula(tmdb: Int) {
        f.cambiar { lista -> lista.filterNot { !it.serie && it.tmdb == tmdb } }
    }

    private val RegistroVisto.cual get() = listOf(serie, tmdb, temporada, episodio)

    companion object {
        const val MAXIMO = 2_000
    }
}
