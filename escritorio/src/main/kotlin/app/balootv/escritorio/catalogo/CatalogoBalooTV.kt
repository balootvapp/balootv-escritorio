package app.balootv.escritorio.catalogo

import app.balootv.cerebro.catalogo.Catalogo
import app.balootv.cerebro.catalogo.ConfigCatalogo
import app.balootv.cerebro.catalogo.FotoVistos
import app.balootv.cerebro.catalogo.FuenteAnime
import app.balootv.escritorio.inicio.EnTuLista
import app.balootv.cerebro.catalogo.FuenteMasVisto
import app.balootv.cerebro.catalogo.FuenteTmdb
import app.balootv.cerebro.catalogo.MasVistoPlataformas
import app.balootv.cerebro.catalogo.OpcionesCatalogo
import app.balootv.cerebro.catalogo.PaginaTitulos
import app.balootv.cerebro.catalogo.Portada
import app.balootv.cerebro.catalogo.TipoFila
import app.balootv.cerebro.catalogo.TituloEnFila
import app.balootv.escritorio.modelo.InsigniaPlataforma
import app.balootv.escritorio.modelo.Tarjeta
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
 * El catálogo de `:cerebro` ([Catalogo]) en las tarjetas del programa. Los títulos llevan id `tmdb:<id>`.
 */
class CatalogoBalooTV(
    tmdb: FuenteTmdb,
    hoy: () -> LocalDate = LocalDate::now,
    opciones: () -> OpcionesCatalogo = { OpcionesCatalogo() },
    masVisto: FuenteMasVisto? = null,
    anime: FuenteAnime? = null,
    vistos: () -> Set<String> = { emptySet() },
    porPlataforma: MasVistoPlataformas? = null,
) {
    /** Lo visto para «Ocultar lo ya visto»: las claves de `VistosCartel`, que llevan el id de TMDB de cada título. */
    private val fotos = FotoVistos { tipo, id -> EnTuLista.clave(tipo == TipoFila.SERIE, "tmdb:$id") }
    private val catalogo = Catalogo(tmdb, hoy, opciones, masVisto, anime, vistos = { fotos.de(vistos()) }, porPlataforma = porPlataforma)

    /**
     * Las filas de [portada] de hoy, en el orden elegido en Ajustes; con [conPlataforma], «Lo más visto del mes» es lo
     * de esa plataforma (sin de dónde sacarlo, no sale).
     */
    fun filas(portada: Portada, conPlataforma: Boolean = false) = catalogo.filas(portada, conPlataforma)

    /**
     * Va preparando por detrás «Lo más visto del mes» por plataforma de [portada]; sin plataforma elegida, solo para
     * quien ha filtrado hace poco. Devuelve el trabajo si aún no hay lista entera que enseñar.
     */
    suspend fun prepararMasVisto(portada: Portada, conPlataforma: Boolean = false) = catalogo.prepararMasVisto(portada, conPlataforma)

    /** La fila de temporada de hoy para el Inicio («Películas de Navidad»); null si hoy no hay o está oculta. */
    suspend fun deTemporada(): PaginaCatalogo? = catalogo.deTemporada()?.let(::pagina)

    /**
     * Una página de una fila ([catalogId] de [ConfigCatalogo.filas]) o de una búsqueda ([BUSCAR_PELICULAS],
     * [BUSCAR_SERIES], con el texto en `extra["search"]`). `extra["plataforma"]`: el id de una sola plataforma. Si TMDB
     * no responde, la fila sale vacía y sin más páginas.
     */
    suspend fun fila(catalogId: String, skip: Int, extra: Map<String, String> = emptyMap()): PaginaCatalogo {
        val p = when (catalogId) {
            BUSCAR_PELICULAS -> catalogo.buscar(TipoFila.PELICULA, extra["search"].orEmpty(), skip)
            BUSCAR_SERIES -> catalogo.buscar(TipoFila.SERIE, extra["search"].orEmpty(), skip)
            else -> catalogo.fila(catalogId, skip, extra["plataforma"]?.toIntOrNull())
        }
        return pagina(p)
    }

    private fun pagina(p: PaginaTitulos) =
        PaginaCatalogo(p.id, p.titulo, p.serie, p.titulos.map { tarjeta(it) }, p.hayMas, p.siguiente)

    private fun tarjeta(e: TituloEnFila): Tarjeta {
        val t = e.titulo
        return Tarjeta(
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
            plataforma = e.plataforma?.let { InsigniaPlataforma(it.nombre, "$IMAGENES/w92${it.logo}") },
        )
    }

    companion object {
        const val BUSCAR_PELICULAS = Catalogo.BUSCAR_PELICULAS
        const val BUSCAR_SERIES = Catalogo.BUSCAR_SERIES
        private const val IMAGENES = Catalogo.IMAGENES
    }
}
