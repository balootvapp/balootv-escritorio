package app.balootv.cerebro.idioma

import java.time.ZoneId

/**
 * De dónde salen los datos de lo que se ve (fichas, carteles, plataformas, filas, dictado y día) según el idioma del contenido.
 * La versión original no tiene un idioma suyo, así que sus datos van en el de la aplicación. Es también la clave de lo que se guarda:
 * lo que se ve en castellano y en versión original con la app en castellano es lo mismo, y no se baja dos veces.
 * Lo que escribe la app no depende de esto, sino de [IdiomaAplicacion]. El castellano da exactamente lo de siempre, con los
 * mismos ficheros y las mismas claves.
 */
class RegionContenido private constructor(
    /** En qué idioma se le pide todo a TMDB. */
    val idiomaTmdb: String,
    /** En qué idiomas se vuelve a pedir, por orden, lo que [ReglaFalta] diga que falta. En castellano no se vuelve a pedir nada. */
    val vueltas: List<String>,
    /** El país de las plataformas, los estrenos y lo popular. */
    val pais: String,
    /** En qué idioma se dicta. */
    val idiomaDictado: String,
    /** Null si el día lo marca el reloj del aparato. */
    private val zonaFija: ZoneId?,
    /** De qué región se quiere al final una imagen en español, detrás de las demás; null si no se aparta ninguna. */
    private val regionUltima: String?,
    /** Lo que se añade a la clave de algo guardado. Vacío en castellano. */
    val enClave: String,
) {
    /** La hora que marca el día. Se mira cada vez, porque la del aparato puede cambiar con la app abierta. */
    val zona: ZoneId get() = zonaFija ?: ZoneId.systemDefault()

    /** [enClave] en un nombre de fichero, donde no cabe la barra. */
    val enFichero: String = enClave.replace('|', '_').lowercase(java.util.Locale.ROOT)

    /** [nombre] para lo de este contenido, con el sufijo delante de la extensión. En castellano, el mismo. */
    fun fichero(nombre: String): String {
        if (enFichero.isEmpty()) return nombre
        val punto = nombre.lastIndexOf('.')
        return if (punto <= 0) nombre + enFichero else nombre.substring(0, punto) + enFichero + nombre.substring(punto)
    }

    /**
     * El puesto de un logotipo o un cartel con letras por su idioma y su región, de menor a mayor: el país, el español sin
     * región, el de otra región, el inglés y la imagen sin idioma. En latino, el de España va detrás del resto del español.
     * En inglés, el inglés de cualquier sitio y la imagen sin idioma; el español, detrás. Un idioma que no es ninguno de esos, el último.
     */
    fun ordenImagen(idioma: String?, region: String?): Int = if (enIngles) when {
        idioma == "en" && region == pais -> 0
        idioma == "en" && region.isNullOrBlank() -> 1
        idioma == "en" -> 2
        idioma == null -> 3
        idioma == "es" -> 4
        else -> 5
    } else when {
        idioma == "es" && region == pais -> 0
        idioma == "es" && region.isNullOrBlank() -> 1
        idioma == "es" && region != regionUltima -> 2
        idioma == "es" -> 3
        idioma == "en" -> 4
        idioma == null -> 5
        else -> 6
    }

    /** Si una imagen lleva escrito el nombre de la región que se deja para el final. En latino, la de España; en castellano, ninguna. */
    fun apartada(idioma: String?, region: String?): Boolean = regionUltima != null && idioma == "es" && region == regionUltima

    val enIngles: Boolean get() = idiomaTmdb == ESTADOS_UNIDOS

    override fun toString(): String = idiomaTmdb

    companion object {
        const val ESPANA = "es-ES"
        private const val MEXICO = "es-MX"
        private const val ESTADOS_UNIDOS = "en-US"

        val CASTELLANO = RegionContenido(
            idiomaTmdb = ESPANA,
            vueltas = emptyList(),
            pais = "ES",
            idiomaDictado = ESPANA,
            zonaFija = ZoneId.of("Europe/Madrid"),
            regionUltima = null,
            enClave = IdiomaContenido.CASTELLANO.enClave,
        )

        /** México, para todos los países. */
        val LATINO = RegionContenido(
            idiomaTmdb = MEXICO,
            vueltas = listOf(ESPANA, ESTADOS_UNIDOS),
            pais = "MX",
            idiomaDictado = MEXICO,
            zonaFija = null,
            regionUltima = "ES",
            enClave = IdiomaContenido.LATINO.enClave,
        )

        /** Estados Unidos, solo en versión original y con la app en inglés. TMDB tiene casi todo en inglés: no se vuelve a pedir nada. */
        val INGLES = RegionContenido(
            idiomaTmdb = ESTADOS_UNIDOS,
            vueltas = emptyList(),
            pais = "US",
            idiomaDictado = ESTADOS_UNIDOS,
            zonaFija = null,
            regionUltima = null,
            enClave = "|INGLES",
        )

        val TODAS: List<RegionContenido> = listOf(CASTELLANO, LATINO, INGLES)

        /** El castellano y el latino traen la suya, esté la app como esté; la versión original, la del idioma de la [aplicacion]. */
        fun de(contenido: IdiomaContenido, aplicacion: IdiomaAplicacion): RegionContenido = when (contenido) {
            IdiomaContenido.CASTELLANO -> CASTELLANO
            IdiomaContenido.LATINO -> LATINO
            IdiomaContenido.VERSION_ORIGINAL -> when (aplicacion) {
                IdiomaAplicacion.CASTELLANO -> CASTELLANO
                IdiomaAplicacion.LATINO -> LATINO
                IdiomaAplicacion.INGLES -> INGLES
            }
        }

        /** La de quien solo sabe en qué [idioma] le pide las cosas a TMDB. Con cualquiera que no sea de otra, la de siempre. */
        fun deIdiomaTmdb(idioma: String): RegionContenido = TODAS.firstOrNull { it.idiomaTmdb == idioma } ?: CASTELLANO
    }
}

/** Lo que TMDB dice de un título en un idioma, en una ficha o en una fila. */
data class CamposTmdb(
    val titulo: String?,
    val tituloOriginal: String?,
    val idiomaOriginal: String?,
    val sinopsis: String?,
    val cartel: String?,
)

/**
 * Qué le falta a un título pedido en el idioma de la región, igual en la ficha y en las filas. TMDB no avisa de que no tiene
 * la traducción: deja la sinopsis vacía y pone el título original. Por eso un título igual que el original solo falta si
 * tampoco hay sinopsis; con ella es que allí se llama así (Avengers: Endgame).
 */
object ReglaFalta {

    fun titulo(c: CamposTmdb): Boolean =
        c.titulo.isNullOrBlank() ||
            (c.sinopsis.isNullOrBlank() && c.idiomaOriginal != "es" && c.titulo.trim() == c.tituloOriginal?.trim())

    /** Un episodio sin nombre en ese idioma: TMDB lo rellena con «Episodio 5» («Episode 5» en inglés). */
    fun nombreDeEpisodio(nombre: String?): Boolean = nombre.isNullOrBlank() || EPISODIO_SIN_NOMBRE.matches(nombre.trim())

    private val EPISODIO_SIN_NOMBRE = Regex("(?:episodio|episode) \\d+", RegexOption.IGNORE_CASE)

    /** Si hay que volver a pedirlo en el siguiente idioma. */
    fun algo(c: CamposTmdb): Boolean = c.sinopsis.isNullOrBlank() || c.cartel.isNullOrBlank() || titulo(c)

    /**
     * Un título con lo mejor de cada idioma, campo a campo: [porOrden] va del preferido a la última vuelta y son del mismo
     * título. Si a todos les falta el título, el primero que haya. Null si no hay ninguno.
     */
    fun juntar(porOrden: List<CamposTmdb>): CamposTmdb? {
        val primero = porOrden.firstOrNull() ?: return null
        return primero.copy(
            titulo = (porOrden.firstOrNull { !titulo(it) } ?: porOrden.firstOrNull { !it.titulo.isNullOrBlank() })?.titulo,
            sinopsis = porOrden.firstNotNullOfOrNull { c -> c.sinopsis?.takeIf { it.isNotBlank() } },
            cartel = porOrden.firstNotNullOfOrNull { c -> c.cartel?.takeIf { it.isNotBlank() } },
        )
    }
}
