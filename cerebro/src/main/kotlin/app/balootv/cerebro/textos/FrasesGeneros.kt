package app.balootv.cerebro.textos

/** Los nombres de los géneros. */
open class FrasesGeneros {
    /** El [genero] como se pinta. Dentro de la aplicación se guardan y se comparan en castellano, y uno desconocido va tal cual. */
    open fun de(genero: String): String = genero
    /** La forma corta para los carteles; el que no la tiene, entero. */
    open fun abreviado(genero: String): String = when (genero) {
        "Ciencia ficción", "Ciencia ficción y fantasía" -> "Sci-Fi"
        "Documental" -> "Docu"
        "Historia" -> "Hist"
        "Biografía" -> "Bio"
        "Película de TV" -> "TV"
        "Acción y aventura" -> "Acción"
        "Bélica y política" -> "Bélica"
        else -> de(genero)
    }
    /** La fila del género [clave] del catálogo, que en las series a veces se llama de otra forma. */
    open fun fila(clave: String, serie: Boolean): String = when (clave) {
        "accion" -> if (serie) "Acción y aventura" else "Acción"
        "animacion" -> "Animación"
        "aventura" -> "Aventura"
        "belica" -> if (serie) "Bélica y política" else "Bélica"
        "ciencia-ficcion" -> if (serie) "Ciencia ficción y fantasía" else "Ciencia ficción"
        "comedia" -> "Comedia"
        "crimen" -> "Crimen"
        "documental" -> "Documentales"
        "drama" -> "Drama"
        "familia" -> "Familia"
        "fantasia" -> "Fantasía"
        "historia" -> "Historia"
        "infantil" -> "Infantil"
        "misterio" -> "Misterio"
        "musica" -> "Música"
        "romance" -> "Romance"
        "terror" -> "Terror"
        "thriller" -> "Thriller"
        "western" -> "Western"
        else -> clave
    }
}
