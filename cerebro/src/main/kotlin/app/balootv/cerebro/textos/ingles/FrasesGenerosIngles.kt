package app.balootv.cerebro.textos.ingles

import app.balootv.cerebro.textos.FrasesGeneros

open class FrasesGenerosIngles : FrasesGeneros() {
    override fun de(genero: String): String = when (genero) {
        "Acción" -> "Action"
        "Aventura" -> "Adventure"
        "Animación" -> "Animation"
        "Comedia" -> "Comedy"
        "Crimen" -> "Crime"
        "Documental" -> "Documentary"
        "Drama" -> "Drama"
        "Familia" -> "Family"
        "Fantasía" -> "Fantasy"
        "Historia" -> "History"
        "Terror" -> "Horror"
        "Música" -> "Music"
        "Misterio" -> "Mystery"
        "Romance" -> "Romance"
        "Ciencia ficción" -> "Science fiction"
        "Película de TV" -> "TV movie"
        "Suspense" -> "Thriller"
        "Bélica" -> "War"
        "Western" -> "Western"
        "Acción y aventura" -> "Action & adventure"
        "Infantil" -> "Kids"
        "Noticias" -> "News"
        "Reality" -> "Reality"
        "Ciencia ficción y fantasía" -> "Sci-fi & fantasy"
        "Telenovela" -> "Soap"
        "Entrevistas" -> "Talk show"
        "Bélica y política" -> "War & politics"
        "Biografía" -> "Biography"
        else -> genero
    }
    override fun abreviado(genero: String): String = when (genero) {
        "Ciencia ficción", "Ciencia ficción y fantasía" -> "Sci-fi"
        "Documental" -> "Doc"
        "Historia" -> "Hist"
        "Biografía" -> "Bio"
        "Película de TV" -> "TV"
        "Acción y aventura" -> "Action"
        "Bélica y política" -> "War"
        else -> de(genero)
    }
    override fun fila(clave: String, serie: Boolean): String = when (clave) {
        "accion" -> if (serie) "Action & adventure" else "Action"
        "animacion" -> "Animation"
        "aventura" -> "Adventure"
        "belica" -> if (serie) "War & politics" else "War"
        "ciencia-ficcion" -> if (serie) "Sci-fi & fantasy" else "Science fiction"
        "comedia" -> "Comedy"
        "crimen" -> "Crime"
        "documental" -> "Documentaries"
        "drama" -> "Drama"
        "familia" -> "Family"
        "fantasia" -> "Fantasy"
        "historia" -> "History"
        "infantil" -> "Kids"
        "misterio" -> "Mystery"
        "musica" -> "Music"
        "romance" -> "Romance"
        "terror" -> "Horror"
        "thriller" -> "Thriller"
        "western" -> "Western"
        else -> clave
    }
}
