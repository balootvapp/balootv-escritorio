package app.balootv.cerebro.novedades

import app.balootv.cerebro.version.VersionUtils

// Como en la app de Android TV (novedades/Novedades.kt): la regla, sin los recursos de Android.

/** Una novedad: un título corto, una línea y, si la lleva, el nombre de su imagen (cada app la busca entre las suyas). */
data class Novedad(val titulo: String, val linea: String, val imagen: String? = null)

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
    const val MAXIMO = 5

    private val CARTELES_Y_FILAS = listOf(
        Novedad("Estilos y tamaños de cartel", "Diez estilos, tres tamaños, notas y etiquetas en Ajustes › Catálogo › Carteles.", "novedad_carteles"),
        Novedad("Filas que se ordenan", "En Ajustes › Catálogo se ordenan, se ocultan y se añaden filas temáticas.", "novedad_filas"),
        Novedad("Datos de los enlaces", "Cada enlace dice su fuente y su servicio. Se elige en Ajustes › Fuentes.", "novedad_enlaces"),
        Novedad("Episodios sin spoilers", "La imagen de los episodios que no has visto se difumina. Se cambia en Ajustes.", "novedad_episodios"),
        Novedad("Ajustes más ordenados", "Por grupos, con desplegables y con tamaño del texto en Ajustes › Catálogo.", "novedad_ajustes"),
    )

    /** Windows ya difuminaba los episodios sin ver: en su lugar va lo que estrena allí. */
    private val CARTELES_Y_FILAS_WINDOWS = CARTELES_Y_FILAS.map {
        if (it.titulo == "Episodios sin spoilers") {
            Novedad("Episodios de esta semana", "En Inicio, los episodios de los próximos 7 días de las series que sigues.", "novedad_semana")
        } else {
            it
        }
    }

    private val POR_VERSION: Map<AppNovedades, Map<String, List<Novedad>>> = mapOf(
        AppNovedades.ANDROID to mapOf("1.3.0" to CARTELES_Y_FILAS),
        AppNovedades.WINDOWS to mapOf("1.2.0" to CARTELES_Y_FILAS_WINDOWS),
    )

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
const val LISTA_COMPLETA = "Todos los cambios, en r/BalooTVes"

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
