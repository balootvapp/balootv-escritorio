package app.balootv.escritorio.inicio

import app.balootv.cerebro.catalogo.NumeracionTmdb
import app.balootv.cerebro.catalogo.TituloEspanol
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * El nombre de un episodio en castellano. Trakt da los nombres en inglés; TMDB en `es-ES` da el de
 * aquí o, si nadie lo ha traducido, uno genérico («Episodio 6»). El genérico no se enseña (ya dice «T3 · E6»), y el
 * inglés de Trakt tampoco.
 */
object NombreEpisodio {
    private val json = Json { ignoreUnknownKeys = true }
    private val GENERICO = Regex("""^(episodio|episode|cap[ií]tulo|chapter|ep\.?)\s*[0-9]+$""", RegexOption.IGNORE_CASE)

    /** El `name` de una respuesta de `tv/{id}/season/{t}/episode/{e}`, sin limpiar. */
    fun de(cuerpo: String): String? = runCatching {
        (json.parseToJsonElement(cuerpo) as JsonObject)["name"]?.jsonPrimitive?.contentOrNull
    }.getOrNull()

    /** [nombre] si dice algo; null si está vacío o es genérico. */
    fun limpio(nombre: String?): String? = nombre?.trim()?.takeIf { it.isNotEmpty() && !GENERICO.matches(it) }
}

/**
 * Una tarjeta de Seguir viendo con los nombres de TMDB en castellano: el del título (si TMDB lo deja en japonés, el de
 * Trakt) y el del episodio (si no hay uno de verdad, ninguno). Si TMDB no responde, el título se queda con el que había
 * y el episodio sin nombre. Devuelve también la ficha, para las imágenes.
 *
 * [episodiosCinemeta]: la lista (temporada, número) de la serie en Cinemeta, la numeración de Trakt y del reproductor;
 * si TMDB reparte los episodios de otra forma (DAN DA DAN), el número se pasa al de TMDB con [NumeracionTmdb], como en la
 * ficha, y si no casa, sin nombre.
 */
suspend fun enCastellano(
    e: EnSeguir,
    fichas: FuenteFichas,
    episodiosCinemeta: suspend (imdb: String) -> List<Pair<Int, Int>>? = { null },
): Pair<EnSeguir, FichaTmdb?> {
    val tmdb = e.tmdb ?: return e.copy(tituloEpisodio = null) to null
    val ficha = fichas.ficha(if (e.serie) Tipo.SERIE else Tipo.PELICULA, tmdb)
    val nombre = ficha?.titulo?.titulo?.takeIf { it.isNotBlank() }?.let { TituloEspanol.elegir(it, e.nombre) } ?: e.nombre
    val episodio = if (e.serie && e.temporada != null && e.episodio != null && ficha != null) {
        enTmdb(e.temporada to e.episodio, ficha.episodiosPorTemporada, e.imdb?.let { episodiosCinemeta(it) })
            ?.let { (t, n) -> NombreEpisodio.limpio(fichas.nombreEpisodio(tmdb, t, n)) }
    } else null
    return e.copy(nombre = nombre, tituloEpisodio = episodio) to ficha
}

/**
 * La petición del reproductor con los nombres de TMDB en castellano, con la regla de Seguir viendo ([enCastellano]): el
 * del episodio que se va a ver y el del siguiente (si no hay uno de verdad, ninguno: mejor sin nombre que en inglés) y
 * el logo del título si no lo trae. Si TMDB no tiene la ficha (o no contesta), se queda como venía.
 */
class CompletarConTmdb(
    private val fichas: FuenteFichas,
    private val episodiosCinemeta: suspend (imdb: String) -> List<Pair<Int, Int>>? = { null },
) : app.balootv.escritorio.reproductor.CompletarPeticion {
    override suspend fun completar(p: app.balootv.escritorio.reproductor.PeticionReproduccion): app.balootv.escritorio.reproductor.PeticionReproduccion {
        val ficha = fichas.ficha(if (p.serie) Tipo.SERIE else Tipo.PELICULA, p.tmdbId) ?: return p
        val conLogo = if (p.logo == null) p.copy(logo = ficha.titulo.logo) else p
        if (!p.serie || (p.episodio == null && p.siguiente == null)) return conLogo
        val lista = p.imdb.takeIf { it.startsWith("tt") }?.let { episodiosCinemeta(it) }
        suspend fun nombre(e: app.balootv.escritorio.reproductor.EpisodioReproducible) =
            e.copy(titulo = enTmdb(e.temporada to e.episodio, ficha.episodiosPorTemporada, lista)
                ?.let { (t, n) -> NombreEpisodio.limpio(fichas.nombreEpisodio(p.tmdbId, t, n)) })
        return conLogo.copy(episodio = p.episodio?.let { nombre(it) }, siguiente = p.siguiente?.let { nombre(it) })
    }
}

/**
 * El episodio [ep] (numeración de Cinemeta y Trakt) en la de TMDB: igual si las temporadas cuadran o no se sabe cómo
 * las reparte cada uno; si no cuadran, el que le toca por [NumeracionTmdb]; null si no casa con ninguno.
 */
internal fun enTmdb(ep: Pair<Int, Int>, estructura: Map<Int, Int>, cinemeta: List<Pair<Int, Int>>?): Pair<Int, Int>? {
    if (cinemeta.isNullOrEmpty() || estructura.isEmpty()) return ep
    return NumeracionTmdb.enTmdb(cinemeta, estructura)[ep]
}
