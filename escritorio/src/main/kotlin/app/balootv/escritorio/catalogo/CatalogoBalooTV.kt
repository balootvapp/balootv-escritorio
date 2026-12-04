package app.balootv.escritorio.catalogo

import app.balootv.escritorio.modelo.InsigniaPlataforma
import app.balootv.escritorio.modelo.Tarjeta
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.time.LocalDate

/** Una página de una fila del catálogo o de una búsqueda. [siguiente]: el `skip` de la página que va detrás. */
data class PaginaCatalogo(
    val id: String,
    val titulo: String,
    val serie: Boolean,
    val tarjetas: List<Tarjeta>,
    val hayMas: Boolean,
    val siguiente: Int,
)

/**
 * El catálogo de BalooTV, el de la tele (`CatalogoBalooTV.kt`, sin el addon de Nuvio): filas por intención que mezclan
 * las plataformas de España y búsqueda en castellano, todo desde TMDB. Los títulos llevan id `tmdb:<id>`.
 */
class CatalogoBalooTV(
    private val tmdb: FuenteTmdb,
    private val hoy: () -> LocalDate = LocalDate::now,
    private val plataformas: () -> List<Plataforma> = { ConfigCatalogo.plataformas },
) {

    /**
     * Una página de una fila ([catalogId] de [ConfigCatalogo.filas]) o de una búsqueda ([BUSCAR_PELICULAS],
     * [BUSCAR_SERIES], con el texto en `extra["search"]`). `extra["plataforma"]`: el id de una sola plataforma. Si TMDB
     * no responde, la fila sale vacía y sin más páginas.
     */
    suspend fun fila(catalogId: String, skip: Int, extra: Map<String, String> = emptyMap()): PaginaCatalogo {
        if (catalogId == BUSCAR_PELICULAS || catalogId == BUSCAR_SERIES) return buscar(catalogId, skip, extra["search"].orEmpty())
        val fila = ConfigCatalogo.filas.firstOrNull { it.id == catalogId }
            ?: return PaginaCatalogo(catalogId, catalogId, false, emptyList(), false, skip)
        val pagina = skip / POR_PAGINA + 1
        val elegida = extra["plataforma"]?.toIntOrNull()?.let { id -> ConfigCatalogo.plataformas.firstOrNull { it.id == id } }
        val consultadas: List<Plataforma?> = when {
            fila.sinPlataformas -> listOf(null)
            elegida != null -> listOf(elegida)
            else -> plataformas()
        }
        val respuestas = coroutineScope {
            consultadas.map { p ->
                async { p to tmdb.descubrir(fila.tipo, ConfigCatalogo.parametros(fila, p, pagina, hoy())) }
            }.awaitAll()
        }
        val titulos: List<Pair<Titulo, Plataforma?>> = if (fila.sinPlataformas) {
            sinJapones(fila, pagina, respuestas.single().second.orEmpty().take(POR_PAGINA)).map { it to null }
        } else {
            FusionPlataformas.fusionar(respuestas.map { (p, r) -> p!! to r.orEmpty() }, fila.orden, POR_PAGINA)
                .map { it.titulo to it.plataforma }
        }
        return PaginaCatalogo(
            id = fila.id,
            titulo = fila.titulo,
            serie = fila.tipo == TipoFila.SERIE,
            tarjetas = titulos.map { (t, p) -> tarjeta(t, p) },
            hayMas = respuestas.any { (_, r) -> (r?.size ?: 0) >= TMDB_POR_PAGINA },
            siguiente = pagina * POR_PAGINA,
        )
    }

    /**
     * Anime sin traducción española: TMDB devuelve el título japonés. Se pide la misma página en inglés (una
     * consulta más, con la misma caché) y se usa ese título solo para los que vienen en japonés.
     */
    private suspend fun sinJapones(fila: Fila, pagina: Int, titulos: List<Titulo>): List<Titulo> {
        if (titulos.none { TituloEspanol.esJapones(it.nombre) }) return titulos
        val parametros = ConfigCatalogo.parametros(fila, null, pagina, hoy()) + ("language" to "en-US")
        val enIngles = tmdb.descubrir(fila.tipo, parametros).orEmpty().associate { it.tmdbId to it.nombre }
        return titulos.map { t -> t.copy(nombre = TituloEspanol.elegir(t.nombre, enIngles[t.tmdbId])) }
    }

    private suspend fun buscar(catalogId: String, skip: Int, texto: String): PaginaCatalogo {
        val tipo = if (catalogId == BUSCAR_SERIES) TipoFila.SERIE else TipoFila.PELICULA
        val pagina = skip / TMDB_POR_PAGINA + 1
        val encontrados = tmdb.buscar(tipo, texto, pagina).orEmpty()
        // TMDB ordena por parecido del título; lo útil es lo conocido primero, y sin cartel no sirve.
        val titulos = encontrados.filter { it.poster != null }.sortedByDescending { it.popularidad ?: 0.0 }
        return PaginaCatalogo(
            id = catalogId,
            titulo = if (tipo == TipoFila.SERIE) "Series" else "Películas",
            serie = tipo == TipoFila.SERIE,
            tarjetas = titulos.map { tarjeta(it, null) },
            hayMas = encontrados.size >= TMDB_POR_PAGINA,
            siguiente = pagina * TMDB_POR_PAGINA,
        )
    }

    private fun tarjeta(t: Titulo, plataforma: Plataforma?) = Tarjeta(
        id = "tmdb:${t.tmdbId}",
        serie = t.tipo == TipoFila.SERIE,
        nombre = t.nombre,
        cartel = t.poster?.let { "$IMAGENES/w342$it" },
        fondo = t.fondo?.let { "$IMAGENES/w1280$it" },
        sinopsis = t.sinopsis,
        detalle = t.fecha?.take(4),
        // Solo se marca la animación (género 16 de TMDB): con el idioma original basta para separar el anime.
        generos = if (16 in t.generos) listOf("Animación") else emptyList(),
        idiomaOriginal = t.idiomaOriginal,
        plataforma = plataforma?.let { InsigniaPlataforma(it.nombre, "$IMAGENES/w92${it.logo}") },
    )

    companion object {
        const val BUSCAR_PELICULAS = "buscar-peliculas"
        const val BUSCAR_SERIES = "buscar-series"
        private const val POR_PAGINA = 40
        private const val TMDB_POR_PAGINA = 20
        private const val IMAGENES = "https://image.tmdb.org/t/p"
    }
}
