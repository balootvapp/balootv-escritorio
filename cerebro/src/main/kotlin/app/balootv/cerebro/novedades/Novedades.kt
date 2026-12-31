package app.balootv.cerebro.novedades

import app.balootv.cerebro.idioma.IdiomaAplicacion
import app.balootv.cerebro.textos.Frases
import app.balootv.cerebro.version.VersionUtils

// Como en la app de Android TV (novedades/Novedades.kt): la regla, sin los recursos de Android.

/** Cuál es, con el nombre de su imagen (cada app la busca entre las suyas). Lo que dice está en `FrasesNovedades`. */
enum class CualNovedad(val imagen: String) {
    PLATAFORMAS("novedad_plataformas"),
    IDIOMAS("novedad_idiomas"),
    PERSONAJE("novedad_personaje"),
    DEJAR("novedad_dejar"),
    SUBTITULOS("novedad_subtitulos"),
    HISTORIAL("novedad_historial"),
}

/** Una novedad: un título corto, una línea y su imagen. */
data class Novedad(val cual: CualNovedad, val app: AppNovedades) {
    val titulo: String get() = Frases.novedades.titulo(cual)
    val linea: String get() = Frases.novedades.linea(cual, app)
    val imagen: String get() = cual.imagen

    /**
     * Los nombres de su imagen por orden: la hecha en el idioma de la aplicación y la castellana. Solo hay una propia si no queda igual
     * que la castellana.
     */
    val imagenes: List<String> get() = listOf(imagen + apellidoDeImagen(Frases.idioma), imagen).distinct()
}

/** Lo que lleva detrás el nombre de una imagen según el idioma de sus textos. */
fun apellidoDeImagen(idioma: IdiomaAplicacion): String = if (idioma == IdiomaAplicacion.CASTELLANO) "" else "_" + idioma.name.lowercase()

/** De qué app son las novedades: cada una lleva su número de versión. */
enum class AppNovedades { ANDROID, WINDOWS }

/**
 * Lo que se muestra una vez al abrir la app recién actualizada. Se escribe a mano en cada versión: solo lo que se nota al
 * usarla, lo más llamativo primero, [MAXIMO] como mucho. Una versión sin nada aquí no muestra nada. Solo se guardan las
 * de la versión que se publica.
 *
 * Cada título, de 40 letras como mucho, y cada línea, de 85. Cada una lleva su imagen, que enseña la función como es en
 * esa app: van dentro de la app y las ve todo el mundo, así que sin carteles ni títulos
 * reales y sin nombres ni direcciones de fuentes o servicios.
 */
object Novedades {
    const val MAXIMO = 6

    /** Las mismas que en Android TV, y en su orden. */
    private val DE_LA_1_4_0 = listOf(
        CualNovedad.PLATAFORMAS, CualNovedad.IDIOMAS, CualNovedad.PERSONAJE, CualNovedad.DEJAR, CualNovedad.SUBTITULOS, CualNovedad.HISTORIAL,
    )

    /** Al publicar con otro número, se cambia aquí: solo salen si es justo el de la app instalada. */
    private val POR_VERSION: Map<AppNovedades, Map<String, List<Novedad>>> = mapOf(
        // Android ya tenía el Historial.
        AppNovedades.ANDROID to mapOf("1.4.0" to (DE_LA_1_4_0 - CualNovedad.HISTORIAL).map { Novedad(it, AppNovedades.ANDROID) }),
        AppNovedades.WINDOWS to mapOf("1.4.0" to DE_LA_1_4_0.map { Novedad(it, AppNovedades.WINDOWS) }),
    )

    /** La versión para la que están escritas, para las imágenes y las pruebas: la de ahora o la siguiente. */
    fun escritas(app: AppNovedades): String = POR_VERSION.getValue(app).keys.single()

    fun de(app: AppNovedades, version: String): List<Novedad> =
        POR_VERSION.getValue(app)[VersionUtils.normalize(version)].orEmpty().take(MAXIMO)

    /** Las versiones que tienen algo que mostrar, para las pruebas. */
    fun versiones(app: AppNovedades): Set<String> = POR_VERSION.getValue(app).keys
}

/** Qué hacer al abrir la app. */
enum class AlAbrir { MOSTRAR, GUARDAR, NADA }

object ReglaNovedades {
    /**
     * [vista]: la última versión cuyas novedades se cerraron; null si no hay (viene de una versión sin esta pantalla) o
     * no se entiende. En una instalación nueva ([primerArranque]) se apunta la versión sin mostrar nada: para quien
     * empieza todo es nuevo. Volver a una versión anterior no hace nada, para no repetirlas al actualizar otra vez.
     */
    fun alAbrir(instalada: String, vista: String?, primerArranque: Boolean, hayNovedades: Boolean): AlAbrir = when {
        primerArranque -> AlAbrir.GUARDAR
        VersionUtils.parse(vista) != null && !VersionUtils.isRemoteNewer(instalada, vista) -> AlAbrir.NADA
        hayNovedades -> AlAbrir.MOSTRAR
        else -> AlAbrir.GUARDAR
    }
}

/** El subreddit de la app: ahí va el anuncio de cada versión, con todo lo que trae. */
val LISTA_COMPLETA: String get() = Frases.novedades.todosLosCambios

private const val MAX_LINEAS_NOTAS = 3
private val PUNTO_DE_LISTA = Regex("""^[-*]\s+""")

// Como en la app de Android TV (actualizador/AvisoActualizacion.kt).
/**
 * Las tres primeras cosas de las notas de GitHub, que vienen en Markdown: los puntos de la lista (sin los que cuelgan
 * de otro) o, si no hay lista, la primera línea con texto que no sea un título. Sin las marcas de código (`` ` ``) ni
 * de negrita, que en pantalla saldrían tal cual. El párrafo de qué instalador descargar, que va detrás, no cuenta.
 */
fun lineasDeNotas(notas: String): List<String> {
    val lineas = notas.lines()
    val puntos = lineas.filter { PUNTO_DE_LISTA.containsMatchIn(it) }.map { limpiarMarcas(it.replace(PUNTO_DE_LISTA, "")) }.filter { it.isNotBlank() }
    if (puntos.isNotEmpty()) return puntos.take(MAX_LINEAS_NOTAS)
    return lineas.filterNot { it.trim().startsWith("#") }.map(::limpiarMarcas).filter { it.isNotBlank() }.take(1)
}

private fun limpiarMarcas(linea: String): String = linea.replace("`", "").replace("**", "").replace("__", "").trim()
