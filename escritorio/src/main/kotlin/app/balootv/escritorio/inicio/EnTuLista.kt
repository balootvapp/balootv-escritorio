package app.balootv.escritorio.inicio

/**
 * Qué títulos están ya en Mi lista, para la marca de los carteles de Inicio, Películas, Series, Anime y Buscar
 * (como la tele).
 *
 * Se calcula una vez por cambio de Mi lista y cada cartel solo pregunta si su título está en el conjunto ([contiene]):
 * nunca una consulta por cartel. Cuenta Mi lista y las listas propias de la cuenta. Sin cuenta vinculada (Trakt o
 * SIMKL) no se marca nada, aunque haya una lista de este PC.
 */
object EnTuLista {

    fun claves(conCuenta: Boolean, titulos: List<Apuntado>, listas: List<ListaPropia>): Set<String> {
        if (!conCuenta) return emptySet()
        return (titulos + listas.flatMap { it.titulos }).flatMapTo(HashSet()) { a ->
            listOfNotNull(a.tmdb?.let { "tmdb:$it" }, a.imdb?.takeIf { it.isNotBlank() }).map { clave(a.serie, it) }
        }
    }

    /** ¿Está en [claves] el título de id [id] (`tmdb:N` o el de IMDb) o de IMDb [imdb]? La película y la serie con el mismo id son distintas. */
    fun contiene(claves: Set<String>, serie: Boolean, id: String, imdb: String?): Boolean {
        if (claves.isEmpty()) return false
        return clave(serie, id) in claves || imdb?.let { clave(serie, it) in claves } == true
    }

    /** La clave de un título por uno de sus ids (`tmdb:N` o el de IMDb); la usa también la marca de «visto» ([VistosCartel]). */
    fun clave(serie: Boolean, id: String) = (if (serie) "s:" else "p:") + id
}
