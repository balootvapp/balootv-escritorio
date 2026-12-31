package app.balootv.cerebro.idioma

/**
 * En qué idioma están los textos de la aplicación. No dice nada de lo que se ve: eso es [IdiomaContenido], y cada uno se
 * elige por su lado.
 */
enum class IdiomaAplicacion(
    /** Con qué idioma y país se escriben los textos y las fechas. */
    val etiqueta: String,
) {
    CASTELLANO("es-ES"), LATINO("es-MX"), INGLES("en-US");

    companion object {
        /** Lo guardado; sin nada o con algo desconocido, castellano. */
        fun de(nombre: String?): IdiomaAplicacion = entries.firstOrNull { it.name == nombre } ?: CASTELLANO
    }
}

/**
 * Cómo se quiere ver el contenido: el idioma del audio que buscan el clasificador de enlaces, el selector y el
 * reproductor. [VERSION_ORIGINAL] es el idioma original de cada título, sea cual sea.
 */
enum class IdiomaContenido {
    CASTELLANO, LATINO, VERSION_ORIGINAL;

    companion object {
        /** Lo guardado; sin nada o con algo desconocido, castellano. */
        fun de(nombre: String?): IdiomaContenido = entries.firstOrNull { it.name == nombre } ?: CASTELLANO
    }
}

/** Lo que se añade a la clave de algo que lleva escritos textos de la aplicación. Vacío en castellano y distinto del del contenido. */
internal val IdiomaAplicacion.enClave: String get() = if (this == IdiomaAplicacion.CASTELLANO) "" else "|app:$name"

/** Lo que se añade a la clave de algo guardado por idioma del contenido. El castellano usa las claves de siempre. */
internal val IdiomaContenido.enClave: String get() = if (this == IdiomaContenido.CASTELLANO) "" else "|$name"
