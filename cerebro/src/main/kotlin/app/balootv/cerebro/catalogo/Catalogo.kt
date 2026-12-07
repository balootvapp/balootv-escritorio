package app.balootv.cerebro.catalogo

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.time.LocalDate

/** Un título de una fila y la plataforma donde está (null en el anime y en las búsquedas). */
data class TituloEnFila(val titulo: Titulo, val plataforma: Plataforma?)

/**
 * Una página de una fila del catálogo o de una búsqueda. [siguiente]: el `skip` de la página que va detrás.
 * [fallida]: TMDB no respondió; [siguiente] es la misma página, para volver a pedirla.
 */
data class PaginaTitulos(
    val id: String,
    val titulo: String,
    val serie: Boolean,
    val titulos: List<TituloEnFila>,
    val hayMas: Boolean,
    val siguiente: Int,
    val fallida: Boolean = false,
)

/**
 * El catálogo de BalooTV, el de la tele (`CatalogoBalooTV.kt`, sin el addon de Nuvio): filas por intención que mezclan
 * las plataformas de España y búsqueda en castellano, todo desde TMDB. Lo usan el móvil y el programa de Windows.
 * [opciones]: las del modo avanzado de Ajustes, leídas en cada página.
 */
class Catalogo(
    private val tmdb: FuenteTmdb,
    private val hoy: () -> LocalDate = LocalDate::now,
    private val plataformas: () -> List<Plataforma> = { ConfigCatalogo.plataformas },
    private val opciones: () -> OpcionesCatalogo = { OpcionesCatalogo() },
) {

    /** Las filas de [portada] con las opciones de ahora. */
    fun filas(portada: Portada): List<Fila> = ConfigCatalogo.filas(portada, opciones())

    /**
     * Una página de la fila [id] ([ConfigCatalogo.fila]). [plataforma]: el id de una sola plataforma (null: todas).
     * Si TMDB no responde, la fila sale vacía y sin más páginas.
     */
    suspend fun fila(id: String, skip: Int, plataforma: Int? = null): PaginaTitulos {
        val fila = ConfigCatalogo.fila(id) ?: return PaginaTitulos(id, id, false, emptyList(), false, skip)
        val opciones = opciones()
        val pagina = skip / POR_PAGINA + 1
        val elegida = plataforma?.let { p -> ConfigCatalogo.plataformas.firstOrNull { it.id == p } }
        val consultadas: List<Plataforma?> = when {
            fila.sinPlataformas -> listOf(null)
            elegida != null -> listOf(elegida)
            else -> plataformas()
        }
        val respuestas = coroutineScope {
            consultadas.map { p ->
                async { p to tmdb.descubrir(fila.tipo, ConfigCatalogo.parametros(fila, p, pagina, hoy(), opciones)) }
            }.awaitAll()
        }
        // En Series, el anime va en su apartado: se quita siempre.
        val sinAnime = fila.tipo == TipoFila.SERIE && Portada.SERIES in fila.portadas
        val titulos: List<TituloEnFila> = if (fila.sinPlataformas) {
            sinJapones(fila, pagina, respuestas.single().second.orEmpty().take(POR_PAGINA), opciones).map { TituloEnFila(it, null) }
        } else {
            val porPlataforma = respuestas.map { (p, r) -> p!! to r.orEmpty().filterNot { sinAnime && ConfigCatalogo.esAnime(it) } }
            FusionPlataformas.fusionar(porPlataforma, fila.orden, POR_PAGINA).map { TituloEnFila(it.titulo, it.plataforma) }
        }
        // Sin ninguna respuesta, la página no se ha podido pedir: la fila se queda donde estaba y puede volver a
        // intentarlo (no es el final de la fila).
        val fallida = respuestas.all { (_, r) -> r == null }
        return PaginaTitulos(
            id = fila.id,
            titulo = fila.titulo,
            serie = fila.tipo == TipoFila.SERIE,
            titulos = titulos,
            hayMas = fallida || respuestas.any { (_, r) -> (r?.size ?: 0) >= TMDB_POR_PAGINA },
            siguiente = if (fallida) skip else pagina * POR_PAGINA,
            fallida = fallida,
        )
    }

    /**
     * Anime sin traducción española: TMDB devuelve el título japonés. Se pide la misma página en inglés (una
     * consulta más, con la misma caché) y se usa ese título solo para los que vienen en japonés.
     */
    private suspend fun sinJapones(fila: Fila, pagina: Int, titulos: List<Titulo>, opciones: OpcionesCatalogo): List<Titulo> {
        if (titulos.none { TituloEspanol.esJapones(it.nombre) }) return titulos
        val parametros = ConfigCatalogo.parametros(fila, null, pagina, hoy(), opciones) + ("language" to "en-US")
        val enIngles = tmdb.descubrir(fila.tipo, parametros).orEmpty().associate { it.tmdbId to it.nombre }
        return titulos.map { t -> t.copy(nombre = TituloEspanol.elegir(t.nombre, enIngles[t.tmdbId])) }
    }

    /** Una página de búsqueda de [tipo]: lo conocido primero y solo con cartel. */
    suspend fun buscar(tipo: TipoFila, texto: String, skip: Int): PaginaTitulos {
        val pagina = skip / TMDB_POR_PAGINA + 1
        val encontrados = tmdb.buscar(tipo, texto, pagina).orEmpty()
        // TMDB ordena por parecido del título; lo útil es lo conocido primero, y sin cartel no sirve.
        val titulos = encontrados.filter { it.poster != null }.sortedByDescending { it.popularidad ?: 0.0 }
        return PaginaTitulos(
            id = if (tipo == TipoFila.SERIE) BUSCAR_SERIES else BUSCAR_PELICULAS,
            titulo = if (tipo == TipoFila.SERIE) "Series" else "Películas",
            serie = tipo == TipoFila.SERIE,
            titulos = titulos.map { TituloEnFila(it, null) },
            hayMas = encontrados.size >= TMDB_POR_PAGINA,
            siguiente = pagina * TMDB_POR_PAGINA,
        )
    }

    companion object {
        const val BUSCAR_PELICULAS = "buscar-peliculas"
        const val BUSCAR_SERIES = "buscar-series"
        const val POR_PAGINA = 40
        private const val TMDB_POR_PAGINA = 20
        const val IMAGENES = "https://image.tmdb.org/t/p"
    }
}
