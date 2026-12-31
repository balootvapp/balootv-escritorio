package app.balootv.cerebro.fuentes

import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.idioma.enClave

/**
 * Idioma que el motor asignó a cada enlace, por URL y por nombre de fichero, para que el reproductor lo
 * consulte: el nombre del fichero no siempre dice "Castellano" (lo decía el título del enlace). Lo que se decide buscando un idioma no
 * vale para otro, así que cada uno tiene lo suyo.
 */
object RegistroIdioma {

    private val idiomas = object : LinkedHashMap<String, Idioma>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Idioma>?) = size > 4000
    }

    fun recordar(claves: List<String?>, idioma: Idioma, contenido: IdiomaContenido) = synchronized(idiomas) {
        claves.filterNotNull().filter { it.isNotBlank() }.forEach { idiomas[it.trim() + contenido.enClave] = idioma }
    }

    fun idioma(contenido: IdiomaContenido, vararg claves: String?): Idioma? = synchronized(idiomas) {
        claves.filterNotNull().firstNotNullOfOrNull { idiomas[it.trim() + contenido.enClave] }
    }
}
