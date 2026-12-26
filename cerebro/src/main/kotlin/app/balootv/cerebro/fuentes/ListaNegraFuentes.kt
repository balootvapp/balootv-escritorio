package app.balootv.cerebro.fuentes

import java.io.File

/**
 * Enlaces que el selector no vuelve a elegir ni a enseñar, en dos listas: los que la app dio por malos sola (y lo
 * marcado antes de que hubiera dos listas) y los apartados a mano en el reproductor («No es este título» y «No está en
 * castellano»), que se pueden olvidar en Ajustes. La clave es el infohash y el fichero (o la URL si no hay hash), para
 * reconocerlos vengan de la fuente que vengan (tele, df6c30e).
 */
object ListaNegraFuentes {

    private val claves = LinkedHashSet<String>()

    /** Los apartados a mano. Se guardan y se olvidan aparte. */
    private val apartadas = LinkedHashSet<String>()

    fun clave(c: Candidato): String = HuellaEnlace.de(c)

    fun marcar(c: Candidato) = marcar(clave(c))

    fun marcar(huella: String) = synchronized(claves) { claves.alFinal(huella) }

    /** A mano, desde el reproductor. Se aparta la copia, no solo esa dirección ([HuellaEnlace.copia]). */
    fun apartar(huella: String, temporada: Int? = null, episodio: Int? = null) =
        synchronized(claves) { apartadas.alFinal(HuellaEnlace.copia(huella, temporada, episodio)) }

    private fun LinkedHashSet<String>.alFinal(huella: String) {
        remove(huella)
        add(huella)
        while (size > MAXIMO) remove(first())
    }

    /** [temporada] y [episodio]: los que se buscan, si es una serie. */
    fun contiene(c: Candidato, temporada: Int? = null, episodio: Int? = null): Boolean = synchronized(claves) {
        (claves.isNotEmpty() || apartadas.isNotEmpty()) && contiene(clave(c), temporada, episodio)
    }

    fun contiene(huella: String, temporada: Int? = null, episodio: Int? = null): Boolean = synchronized(claves) {
        huella in claves || (apartadas.isNotEmpty() && HuellaEnlace.copia(huella, temporada, episodio) in apartadas)
    }

    fun cargar(guardadas: Collection<String>) = synchronized(claves) { claves += guardadas.filter { it.isNotBlank() } }

    fun claves(): Set<String> = synchronized(claves) { claves.toSet() }

    fun cargarApartadas(guardadas: Collection<String>) = synchronized(claves) { apartadas += guardadas.filter { it.isNotBlank() } }

    fun apartadas(): Set<String> = synchronized(claves) { apartadas.toSet() }

    /** Los apartados a mano vuelven a salir; lo que la app aprendió sola se queda. */
    fun olvidarApartadas() = synchronized(claves) { apartadas.clear() }

    fun limpiar() = synchronized(claves) { claves.clear(); apartadas.clear() }

    const val MAXIMO = 500
}

/**
 * La huella de un enlace para [ListaNegraFuentes]: el infohash y el fichero, o la URL si no hay hash. Reconoce la
 * misma publicación venga de la fuente que venga.
 */
object HuellaEnlace {

    fun de(infoHash: String?, fileIdx: Int?, url: String?): String? =
        infoHash?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.let { "$it#${fileIdx ?: ""}" } ?: url?.takeIf { it.isNotBlank() }

    fun de(c: Candidato): String = de(c.infoHash, c.enlace?.fileIdx, c.enlace?.url) ?: c.texto

    /**
     * La copia que hay detrás de una [huella], para apartar solo ese fichero y no la temporada entera.
     * - Si es una dirección, el hash que lleva dentro y el fichero que va detrás de él. Así se reconoce la
     *   misma copia por otro servicio (cambia el principio de la dirección, donde va la clave). Si no lleva hash, o lo
     *   que le sigue no es el nombre de un vídeo, la dirección tal cual.
     * - Si es un hash sin fichero (una temporada entera), se le añade el episodio que se veía.
     */
    fun copia(huella: String, temporada: Int? = null, episodio: Int? = null): String = when {
        huella.startsWith("http") ->
            COPIA_EN_URL.find(huella)?.let { it.groupValues[1].lowercase() + it.groupValues[2] } ?: huella
        huella.endsWith("#") && episodio != null -> "$huella${temporada ?: ""}x$episodio"
        else -> huella
    }

    /** El último hash de 40 cifras de la ruta y lo que le sigue, si acaba en el nombre de un vídeo y no hay consulta. */
    private val COPIA_EN_URL =
        Regex("""^[^?#]*/([0-9a-fA-F]{40})(/[^?#]+\.(?:mkv|mp4|m4v|avi|ts|m2ts|mov|webm))$""", RegexOption.IGNORE_CASE)
}

/** Por qué se aparta a mano un enlace desde «Cambiar enlace», con lo que se dice al hacerlo. */
enum class MotivoDescarte(val boton: String, val aviso: String) {
    NO_ES("No es este título", "Enlace descartado"),
    NO_CASTELLANO("No está en castellano", "Descartado por no estar en castellano"),
    ;

    /** Sin otro enlace al que saltar solo. */
    val avisoSinSalto: String get() = "$aviso. Elige otro"
}

/**
 * Guarda las dos listas de [ListaNegraFuentes], cada una en su fichero de [carpeta] (una clave por línea). El móvil la
 * pone en sus datos y Windows en `%APPDATA%`. [alCambiar] se llama cada vez que cambia algo, para Ajustes.
 */
class AlmacenListaNegra(carpeta: File, private val alCambiar: () -> Unit = {}) {

    private val fichero = File(carpeta, "lista-negra.txt")
    private val ficheroApartadas = File(carpeta, "enlaces-apartados.txt")

    fun cargar() {
        runCatching { if (fichero.exists()) ListaNegraFuentes.cargar(fichero.readLines()) }
        runCatching { if (ficheroApartadas.exists()) ListaNegraFuentes.cargarApartadas(ficheroApartadas.readLines()) }
        alCambiar()
    }

    /** A mano, desde «Cambiar enlace»: el enlace de esa huella no es, o no está en castellano. */
    fun apartar(huella: String, temporada: Int? = null, episodio: Int? = null) {
        ListaNegraFuentes.apartar(huella, temporada, episodio)
        guardar()
    }

    /** Cuántos hay apartados a mano. */
    fun apartados(): Int = ListaNegraFuentes.apartadas().size

    /** Ajustes › «Restablecer enlaces descartados». false si no había ninguno. */
    fun olvidarApartadas(): Boolean {
        if (ListaNegraFuentes.apartadas().isEmpty()) return false
        ListaNegraFuentes.olvidarApartadas()
        guardar()
        return true
    }

    fun marcar(huella: String) {
        ListaNegraFuentes.marcar(huella)
        guardar()
    }

    private fun guardar() {
        runCatching {
            fichero.parentFile?.mkdirs()
            fichero.writeText(ListaNegraFuentes.claves().joinToString("\n"))
            ficheroApartadas.writeText(ListaNegraFuentes.apartadas().joinToString("\n"))
        }
        alCambiar()
    }
}
