package app.balootv.cerebro.reproduccion

/**
 * Lo que dice la primera respuesta de un enlace sobre si trae el vídeo (tele, df6c30e): un fichero de unos pocos KB,
 * uno ridículo frente al tamaño anunciado, o una página o un texto de error no pueden ser la película. Lógica pura; la
 * petición la hace quien resuelve el enlace (`servicio.Resolutor`), que ya pide un solo byte y sabe qué hacer con un
 * enlace muerto o sin red.
 */
object SondeoEnlace {

    /** Lo que se dice al final cuando todo lo probado contestó con algo que no es el vídeo. */
    const val ENLACES_SIN_VIDEO = "El servicio responde, pero no envía el vídeo. Prueba más tarde o elige otro enlace."

    /** Por debajo de esto ningún fichero es una película ni un episodio, diga lo que diga su tipo. */
    const val MINIMO_BYTES = 100L * 1024

    /** Un vídeo corto de aviso no llega a esto; por encima no se descarta nada por tamaño. */
    const val MAXIMO_AVISO_BYTES = 5L * 1024 * 1024

    /** Con menos de una centésima parte de lo anunciado (y por debajo de [MAXIMO_AVISO_BYTES]) no es ese vídeo. */
    private const val PARTE_DE_LO_ANUNCIADO = 100L

    /** Cuánto se lee del principio de algo sospechoso para ver si es un texto. */
    const val PRINCIPIO_BYTES = 1024L

    private val TIPO_LISTA = Regex("mpegurl|dash\\+xml|sstr\\+xml", RegexOption.IGNORE_CASE)
    private val CAMINO_LISTA = Regex("""\.(m3u8?|mpd|ism|isml)(/|$)""", RegexOption.IGNORE_CASE)
    private val TIPO_TEXTO = Regex("""^\s*(text/|application/(problem\+)?(json|xml)\b)""", RegexOption.IGNORE_CASE)
    private val CONTENIDO_LISTA = Regex("#EXTM3U|<MPD|<SmoothStreamingMedia")

    /**
     * Si lo que ha contestado el enlace no puede ser el vídeo. [total]: tamaño real del fichero, null si no lo dice;
     * [tipo]: su `Content-Type`; [anunciado]: el tamaño que dijo la fuente; [caminos]: la dirección pedida y la final.
     * Una lista de emisión (HLS, DASH, Smooth) es un texto de pocos KB y sí se reproduce: nunca se descarta por aquí; si
     * el tipo o el nombre no lo dicen, lo dice [principio], los primeros bytes. Sin tamaño ni tipo que lo digan, no se
     * sabe: false.
     */
    fun noEsVideo(total: Long?, tipo: String?, anunciado: Long?, caminos: List<String>, principio: () -> String?): Boolean {
        if (tipo != null && TIPO_LISTA.containsMatchIn(tipo)) return false
        if (caminos.any { CAMINO_LISTA.containsMatchIn(it.substringBefore('?').substringBefore('#')) }) return false
        val diminuto = total != null && total < MINIMO_BYTES
        val muyPorDebajo = total != null && total < MAXIMO_AVISO_BYTES &&
            anunciado != null && total < anunciado / PARTE_DE_LO_ANUNCIADO
        // Un vídeo grande servido con un tipo de texto por un servidor mal puesto se deja pasar.
        val texto = tipo != null && TIPO_TEXTO.containsMatchIn(tipo) && (total == null || total < MAXIMO_AVISO_BYTES)
        if (!diminuto && !muyPorDebajo && !texto) return false
        val inicio = principio()
        // Sin tamaño, el texto de error se confirma leyéndolo: si no se pudo leer, no se descarta nada.
        if (inicio == null) return total != null
        // Y que sea texto de verdad: un vídeo sin tamaño servido como texto por un servidor mal puesto se deja pasar.
        if (total == null && inicio.any { (it < ' ' && it !in "\t\n\r") || it == '\uFFFD' }) return false
        return !CONTENIDO_LISTA.containsMatchIn(inicio)
    }

    /**
     * El tamaño entero del fichero: el de detrás de la barra de `Content-Range`, o `Content-Length` si llega entero
     * (200). Un 200 de un solo byte es el trozo pedido, de un servidor que contesta mal: no se sabe.
     */
    fun tamanoTotal(codigo: Int, contentRange: String?, contentLength: String?): Long? =
        if (codigo == 206) contentRange?.substringAfterLast('/', "")?.trim()?.toLongOrNull()
        else contentLength?.trim()?.toLongOrNull()?.takeIf { it > 1 }

    /**
     * Si solo se dice que no traen el vídeo: ha pasado con el que sonaba ([actual]) y con todos los que fallaron antes
     * ([fallidas]). [sinVideo]: los que contestaron con algo que no es el vídeo.
     */
    fun todosSinVideo(actual: String, fallidas: Set<String>, sinVideo: Set<String>): Boolean =
        actual in sinVideo && fallidas.all { it in sinVideo }
}
