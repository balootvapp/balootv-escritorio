package app.balootv.cerebro.fuentes

import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.textos.Frases
import java.io.File

/**
 * Enlaces que el selector no vuelve a elegir ni a enseñar, en tres listas: los que la app dio por malos sola (y lo
 * marcado antes de que hubiera varias listas), los apartados a mano en el reproductor por el idioma («No está en castellano») y los
 * apartados porque son otra cosa («No es este título»). Los apartados a mano se pueden olvidar en Ajustes. La clave es el infohash y
 * el fichero (o la URL si no hay hash), para reconocerlos vengan de la fuente que vengan (tele, df6c30e y d5cc04fe).
 *
 * Cada idioma del contenido tiene las dos primeras, porque lo que no vale para verlo en castellano puede ser justo lo que busca quien lo
 * quiere en otro idioma. Lo que no es el título no lo es para nadie, y esa lista es común.
 */
object ListaNegraFuentes {

    private class Listas {
        val claves = LinkedHashSet<String>()

        /**
         * Los apartados a mano por el idioma. Se guardan y se olvidan aparte. En el castellano también está lo de «No es este título» de
         * antes de tener su lista, porque no se guardaba el motivo.
         */
        val apartadas = LinkedHashSet<String>()
    }

    private val porContenido = IdiomaContenido.entries.associateWith { Listas() }

    /** «No es este título», para todos los idiomas. */
    private val noEs = LinkedHashSet<String>()

    private inline fun <T> con(contenido: IdiomaContenido, hacer: Listas.() -> T): T =
        synchronized(porContenido) { porContenido.getValue(contenido).hacer() }

    fun clave(c: Candidato): String = HuellaEnlace.de(c)

    fun marcar(c: Candidato, contenido: IdiomaContenido) = marcar(clave(c), contenido)

    fun marcar(huella: String, contenido: IdiomaContenido) = con(contenido) { claves.alFinal(huella) }

    /** «No está en castellano», a mano, desde el reproductor. Se aparta la copia, no solo esa dirección ([HuellaEnlace.copia]). */
    fun apartar(huella: String, contenido: IdiomaContenido, temporada: Int? = null, episodio: Int? = null) =
        con(contenido) { apartadas.alFinal(HuellaEnlace.copia(huella, temporada, episodio)) }

    /** «No es este título», a mano, desde el reproductor. Se aparta la copia, como en [apartar]. */
    fun apartarNoEs(huella: String, temporada: Int? = null, episodio: Int? = null) =
        synchronized(porContenido) { noEs.alFinal(HuellaEnlace.copia(huella, temporada, episodio)) }

    /** Lo que toque según el [motivo]. Con [AlmacenListaNegra.apartar] además se guarda. */
    fun apartar(huella: String, motivo: MotivoDescarte, contenido: IdiomaContenido, temporada: Int? = null, episodio: Int? = null) = when (motivo) {
        MotivoDescarte.NO_ES -> apartarNoEs(huella, temporada, episodio)
        MotivoDescarte.NO_IDIOMA -> apartar(huella, contenido, temporada, episodio)
    }

    private fun LinkedHashSet<String>.alFinal(huella: String) {
        remove(huella)
        add(huella)
        while (size > MAXIMO) remove(first())
    }

    /** [temporada] y [episodio]: los que se buscan, si es una serie. */
    fun contiene(c: Candidato, contenido: IdiomaContenido, temporada: Int? = null, episodio: Int? = null): Boolean = con(contenido) {
        (claves.isNotEmpty() || apartadas.isNotEmpty() || noEs.isNotEmpty()) && contiene(clave(c), contenido, temporada, episodio)
    }

    fun contiene(huella: String, contenido: IdiomaContenido, temporada: Int? = null, episodio: Int? = null): Boolean = con(contenido) {
        huella in claves || (apartadas.isNotEmpty() || noEs.isNotEmpty()) &&
            HuellaEnlace.copia(huella, temporada, episodio).let { it in apartadas || it in noEs }
    }

    fun cargar(guardadas: Collection<String>, contenido: IdiomaContenido) = con(contenido) { claves += guardadas.filter { it.isNotBlank() } }

    fun claves(contenido: IdiomaContenido): Set<String> = con(contenido) { claves.toSet() }

    fun cargarApartadas(guardadas: Collection<String>, contenido: IdiomaContenido) = con(contenido) { apartadas += guardadas.filter { it.isNotBlank() } }

    fun apartadas(contenido: IdiomaContenido): Set<String> = con(contenido) { apartadas.toSet() }

    fun cargarNoEs(guardadas: Collection<String>) = synchronized(porContenido) { noEs += guardadas.filter { it.isNotBlank() } }

    fun noEs(): Set<String> = synchronized(porContenido) { noEs.toSet() }

    /** Cuántos hay apartados a mano, por el idioma o por no ser el título, sin contar dos veces el mismo. */
    fun cuantosApartados(contenido: IdiomaContenido): Int = con(contenido) { (apartadas + noEs).size }

    /** Los apartados a mano vuelven a salir, los dos motivos; lo que la app aprendió sola se queda. */
    fun olvidarApartadas(contenido: IdiomaContenido) = con(contenido) { apartadas.clear(); noEs.clear() }

    /** Todo lo de ahora, para la copia de seguridad. */
    fun todos(): EnlacesDescartados = synchronized(porContenido) {
        EnlacesDescartados(noEs.toList(), porContenido.mapValues { (_, l) -> EnlacesDescartados.DeUnIdioma(l.claves.toList(), l.apartadas.toList()) })
    }

    /**
     * Pone los de una copia en lugar de los de ahora. Los idiomas que no trae se quedan como están, y también los enlaces de aquí que se
     * reconocen por su dirección, que en la copia no van.
     */
    fun reemplazar(nuevos: EnlacesDescartados) = synchronized(porContenido) {
        nuevos.porContenido.forEach { (contenido, suyos) ->
            porContenido.getValue(contenido).run {
                claves.cambiarPor(suyos.descartados)
                apartadas.cambiarPor(suyos.apartados)
            }
        }
        noEs.cambiarPor(nuevos.noEs)
    }

    private fun MutableSet<String>.cambiarPor(deLaCopia: List<String>) {
        val conDireccion = filter { "://" in it }.toSet()
        clear()
        addAll((deLaCopia - conDireccion + conDireccion).takeLast(MAXIMO))
    }

    /** Vacía las listas de todos los idiomas y la común. */
    fun limpiar() = synchronized(porContenido) {
        porContenido.values.forEach { it.claves.clear(); it.apartadas.clear() }
        noEs.clear()
    }

    const val MAXIMO = 500
}

/** Los enlaces de [ListaNegraFuentes] fuera de ella: [noEs], la lista común, y las de cada idioma del contenido. */
data class EnlacesDescartados(val noEs: List<String>, val porContenido: Map<IdiomaContenido, DeUnIdioma>) {
    /** [descartados], los que la app dio por malos sola; [apartados], los de a mano. */
    data class DeUnIdioma(val descartados: List<String> = emptyList(), val apartados: List<String> = emptyList())

    fun de(contenido: IdiomaContenido): DeUnIdioma = porContenido[contenido] ?: DeUnIdioma()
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

/** Por qué se aparta a mano un enlace desde «Cambiar enlace». */
enum class MotivoDescarte {
    NO_ES, NO_IDIOMA;

    /** Lo que pone en el botón. */
    fun boton(contenido: IdiomaContenido, rodadaEnEspanol: Boolean = false): String =
        if (this == NO_ES) Frases.fuentes.noEsEsteTitulo else Frases.contenido(contenido, rodadaEnEspanol).noEsta

    /** Lo que se dice al hacerlo. */
    fun aviso(contenido: IdiomaContenido, rodadaEnEspanol: Boolean = false): String =
        if (this == NO_ES) Frases.reproductor.enlaceDescartado else Frases.contenido(contenido, rodadaEnEspanol).descartado

    /** Sin otro enlace al que saltar solo. */
    fun avisoSinSalto(contenido: IdiomaContenido, rodadaEnEspanol: Boolean = false): String = Frases.reproductor.eligeOtro(aviso(contenido, rodadaEnEspanol))
}

/**
 * Guarda las listas de [ListaNegraFuentes], cada una en su fichero de [carpeta] (una clave por línea) y por idioma del contenido. El
 * móvil la pone en sus datos y Windows en `%APPDATA%`. El castellano sigue en los ficheros de siempre, y el de otro idioma o el de «No es
 * este título» no existen hasta que hay algo que guardar en ellos. [alCambiar] se llama cada vez que cambia algo, para Ajustes.
 */
class AlmacenListaNegra(private val carpeta: File, private val alCambiar: () -> Unit = {}) {

    private fun fichero(nombre: String, contenido: IdiomaContenido) = File(
        carpeta,
        when (contenido) {
            IdiomaContenido.CASTELLANO -> "$nombre.txt"
            IdiomaContenido.LATINO -> "$nombre-latino.txt"
            IdiomaContenido.VERSION_ORIGINAL -> "$nombre-version-original.txt"
        },
    )

    private fun marcadas(contenido: IdiomaContenido) = fichero("lista-negra", contenido)
    private fun apartadas(contenido: IdiomaContenido) = fichero("enlaces-apartados", contenido)
    private val ficheroNoEs = File(carpeta, "enlaces-no-son.txt")

    fun cargar() {
        IdiomaContenido.entries.forEach { contenido ->
            leer(marcadas(contenido)) { ListaNegraFuentes.cargar(it, contenido) }
            leer(apartadas(contenido)) { ListaNegraFuentes.cargarApartadas(it, contenido) }
        }
        leer(ficheroNoEs, ListaNegraFuentes::cargarNoEs)
        alCambiar()
    }

    private fun leer(fichero: File, poner: (List<String>) -> Unit) {
        runCatching { if (fichero.exists()) poner(fichero.readLines()) }
    }

    /** A mano, desde «Cambiar enlace»: el enlace de esa huella no es, o no está en el idioma que se busca. */
    fun apartar(huella: String, motivo: MotivoDescarte, contenido: IdiomaContenido, temporada: Int? = null, episodio: Int? = null) {
        ListaNegraFuentes.apartar(huella, motivo, contenido, temporada, episodio)
        guardar(contenido)
    }

    /** Cuántos hay apartados a mano. */
    fun apartados(contenido: IdiomaContenido): Int = ListaNegraFuentes.cuantosApartados(contenido)

    /** Ajustes › «Restablecer enlaces descartados». false si no había ninguno. */
    fun olvidarApartadas(contenido: IdiomaContenido): Boolean {
        if (apartados(contenido) == 0) return false
        ListaNegraFuentes.olvidarApartadas(contenido)
        guardar(contenido)
        return true
    }

    fun marcar(huella: String, contenido: IdiomaContenido) {
        ListaNegraFuentes.marcar(huella, contenido)
        guardar(contenido)
    }

    /** Al cargar una copia de seguridad. */
    fun reemplazar(nuevos: EnlacesDescartados) {
        ListaNegraFuentes.reemplazar(nuevos)
        nuevos.porContenido.keys.forEach(::guardar)
    }

    private fun guardar(contenido: IdiomaContenido) {
        escribir(marcadas(contenido), ListaNegraFuentes.claves(contenido))
        escribir(apartadas(contenido), ListaNegraFuentes.apartadas(contenido))
        escribir(ficheroNoEs, ListaNegraFuentes.noEs())
        alCambiar()
    }

    private fun escribir(fichero: File, lineas: Set<String>) {
        if (lineas.isEmpty() && !fichero.exists()) return
        runCatching {
            carpeta.mkdirs()
            fichero.writeText(lineas.joinToString("\n"))
        }
    }
}
