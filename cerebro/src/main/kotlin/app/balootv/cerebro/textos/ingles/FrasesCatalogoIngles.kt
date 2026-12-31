package app.balootv.cerebro.textos.ingles

import app.balootv.cerebro.textos.FrasesCatalogo

open class FrasesCatalogoIngles : FrasesCatalogo() {
    override fun tituloDeFila(id: String): String? = when (id) {
        "mas-visto-peliculas", "mas-visto-series" -> "Most watched this month"
        "estrenos-peliculas", "estrenos-series" -> "New releases"
        "cine-espanol" -> "Movies from Spain"
        "series-espanolas" -> "TV shows from Spain"
        "cine-latino" -> "Latin American movies"
        "series-latinas" -> "Latin American TV shows"
        "telenovelas" -> "Telenovelas"
        "imprescindibles-peliculas", "imprescindibles-series", "anime-imprescindibles" -> "Must-see"
        "anime-temporada" -> "This season"
        "anime-mas-visto" -> "Most watched now"
        "anime-peliculas" -> "Anime movies"
        "tema-navidad-peliculas", "tema-navidad-series" -> "Christmas"
        "tema-halloween-peliculas", "tema-halloween-series" -> "Halloween"
        "tema-familia-peliculas", "tema-familia-series" -> "Watch with the family"
        "tema-infantil-peliculas", "tema-infantil-series" -> "Kids"
        "tema-hechos-reales-peliculas", "tema-hechos-reales-series" -> "Based on true stories"
        "tema-superheroes-peliculas", "tema-superheroes-series" -> "Superheroes"
        "tema-clasicos-peliculas", "tema-clasicos-series" -> "Classics"
        "tema-atracos-peliculas" -> "Heists"
        "tema-viajes-tiempo-peliculas", "tema-viajes-tiempo-series" -> "Time travel"
        "tema-deportes-peliculas" -> "Sports"
        else -> null
    }
    override val series: String get() = "TV shows"
    override val peliculas: String get() = "Movies"
    override val sinCargar: String get() = "Couldn’t load the catalog. Check your connection and try again."
    override val anime: String get() = "Anime"
}
