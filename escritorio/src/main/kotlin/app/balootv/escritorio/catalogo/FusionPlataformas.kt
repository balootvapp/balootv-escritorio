package app.balootv.escritorio.catalogo

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/** Un título tal como lo da TMDB en `discover` o `search` (rutas de imagen sin tamaño). */
data class Titulo(
    val tmdbId: Int,
    val tipo: TipoFila,
    val nombre: String,
    val poster: String?,
    val fondo: String?,
    val sinopsis: String?,
    val fecha: String?,
    val nota: Double?,
    val votos: Int?,
    val popularidad: Double?,
    val generos: List<Int> = emptyList(),
    val idiomaOriginal: String? = null,
)

data class TituloEnPlataforma(val titulo: Titulo, val plataforma: Plataforma)

/**
 * Mezcla las respuestas de una fila pedida plataforma a plataforma. Así cada título sabe dónde está sin
 * pedir sus proveedores uno a uno; si está en varias, se queda con la primera de la lista de preferencia.
 */
object FusionPlataformas {

    fun fusionar(porPlataforma: List<Pair<Plataforma, List<Titulo>>>, orden: Orden, maximo: Int = 40): List<TituloEnPlataforma> {
        val vistos = LinkedHashMap<Int, TituloEnPlataforma>()
        porPlataforma.forEach { (plataforma, titulos) ->
            titulos.forEach { t -> vistos.putIfAbsent(t.tmdbId, TituloEnPlataforma(t, plataforma)) }
        }
        val criterio: Comparator<TituloEnPlataforma> = when (orden) {
            Orden.POPULARIDAD -> compareByDescending { it.titulo.popularidad ?: 0.0 }
            Orden.FECHA -> compareByDescending { it.titulo.fecha.orEmpty() }
            Orden.VALORACION -> compareByDescending { it.titulo.nota ?: 0.0 }
        }
        return vistos.values.sortedWith(criterio).take(maximo)
    }
}

/** Traduce las respuestas JSON de TMDB (`discover` y `search`) a [Titulo]. */
object TmdbCatalogoJson {

    fun titulos(cuerpo: String, tipo: TipoFila): List<Titulo> {
        val serie = tipo == TipoFila.SERIE
        val resultados = (Json.parseToJsonElement(cuerpo) as? JsonObject)?.get("results") as? JsonArray ?: return emptyList()
        return resultados.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val id = o.numero("id")?.toInt() ?: return@mapNotNull null
            val nombre = o.texto(if (serie) "name" else "title") ?: return@mapNotNull null
            Titulo(
                tmdbId = id,
                tipo = tipo,
                nombre = nombre,
                poster = o.texto("poster_path"),
                fondo = o.texto("backdrop_path"),
                sinopsis = o.texto("overview")?.takeIf { it.isNotBlank() },
                fecha = o.texto(if (serie) "first_air_date" else "release_date")?.takeIf { it.isNotBlank() },
                nota = o.numero("vote_average"),
                votos = o.numero("vote_count")?.toInt(),
                popularidad = o.numero("popularity"),
                generos = (o["genre_ids"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.intOrNull }.orEmpty(),
                idiomaOriginal = o.texto("original_language"),
            )
        }
    }

    private fun JsonObject.texto(campo: String): String? = (get(campo) as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.numero(campo: String): Double? = (get(campo) as? JsonPrimitive)?.takeUnless { it.isString }?.doubleOrNull
}
