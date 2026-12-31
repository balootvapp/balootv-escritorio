package app.balootv.cerebro.textos

/** El catálogo y los títulos de sus filas. */
open class FrasesCatalogo {
    /** El título de la fila [id] de `ConfigCatalogo` y de `Temas`; null si no tiene uno propio (las de género). */
    open fun tituloDeFila(id: String): String? = when (id) {
        "mas-visto-peliculas", "mas-visto-series" -> "Lo más visto del mes"
        "estrenos-peliculas", "estrenos-series" -> "Estrenos"
        "cine-espanol" -> "Cine español"
        "series-espanolas" -> "Series españolas"
        "cine-latino" -> "Cine latinoamericano"
        "series-latinas" -> "Series latinoamericanas"
        "telenovelas" -> "Telenovelas"
        "imprescindibles-peliculas", "imprescindibles-series", "anime-imprescindibles" -> "Imprescindibles"
        "anime-temporada" -> "De esta temporada"
        "anime-mas-visto" -> "Lo más visto ahora"
        "anime-peliculas" -> "Películas de anime"
        "tema-navidad-peliculas", "tema-navidad-series" -> "Navidad"
        "tema-halloween-peliculas", "tema-halloween-series" -> "Halloween"
        "tema-familia-peliculas", "tema-familia-series" -> "Para ver en familia"
        "tema-infantil-peliculas", "tema-infantil-series" -> "Infantil"
        "tema-hechos-reales-peliculas", "tema-hechos-reales-series" -> "Basadas en hechos reales"
        "tema-superheroes-peliculas", "tema-superheroes-series" -> "Superhéroes"
        "tema-clasicos-peliculas", "tema-clasicos-series" -> "Clásicos"
        "tema-atracos-peliculas" -> "Robos y atracos"
        "tema-viajes-tiempo-peliculas", "tema-viajes-tiempo-series" -> "Viajes en el tiempo"
        "tema-deportes-peliculas" -> "Deportes"
        else -> null
    }
    open val series: String get() = "Series"
    open val peliculas: String get() = "Películas"
    open val sinCargar: String get() = "No se ha podido cargar el catálogo. Mira la conexión y vuelve a intentarlo."
    open val anime: String get() = "Anime"
}
