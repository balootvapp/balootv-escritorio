package app.balootv.cerebro.catalogo

/** Dónde está la fila del cartel que se marca como visto. */
enum class DondeVisto {
    /** Las filas de ideas del Inicio: lo visto no es una idea. */
    IDEAS,
    /** Películas, Series, Anime y la fila de temporada del Inicio: según «Ocultar lo ya visto». */
    PESTANA,
    /** «Temporada nueva disponible», «Episodios de esta semana», Buscar, Mi lista y la persona: ahí lo visto se muestra. */
    NUNCA,
}

/**
 * Al marcar un título como visto, su cartel se quita de las filas que no muestran lo visto, sin esperar a la siguiente
 * carga, y vuelve si la marca falla o se quita. Como en la app de Android TV (`QuitarVisto`), para el móvil y Windows.
 */
object QuitarLoVisto {
    /** [terminada]: en una serie, si con lo que se marca ya no le queda ningún episodio. */
    fun seQuita(donde: DondeVisto, esSerie: Boolean, terminada: Boolean, ocultarVistos: Boolean): Boolean = when (donde) {
        DondeVisto.IDEAS -> true
        DondeVisto.PESTANA -> ocultarVistos && (!esSerie || terminada)
        DondeVisto.NUNCA -> false
    }

    /** [items] sin los que tienen alguna de sus [claves] en [vistas]. Sin nada que quitar, la misma lista. */
    fun <T> sin(items: List<T>, vistas: Set<String>, claves: (T) -> Collection<String>): List<T> {
        if (vistas.isEmpty()) return items
        fun queda(t: T) = claves(t).none { it in vistas }
        return if (items.all(::queda)) items else items.filter(::queda)
    }

    /** Lo recién visto tras unos [cambios] (por clave: true, marcado; false, desmarcado). Sin cambios, el mismo conjunto. */
    fun conCambios(recien: Set<String>, cambios: Map<String, Boolean>): Set<String> {
        val entran = cambios.filterValues { it }.keys - recien
        val salen = cambios.filterValues { !it }.keys.filterTo(HashSet()) { it in recien }
        return if (entran.isEmpty() && salen.isEmpty()) recien else recien - salen + entran
    }
}
