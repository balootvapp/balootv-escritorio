package app.balootv.cerebro.fuentes

import app.balootv.cerebro.reproduccion.Pista
import java.io.File
import java.text.Normalizer

/**
 * Lo que dijeron las pistas de audio de un enlace al reproducirlo (regla común, sección 4, «Lo comprobado se
 * recuerda»). [CASTELLANO]: una pista que se dice de España («Castellano», «España», `es-ES`); [SPA]: una pista
 * española sin decir de dónde (no cambia nada: una `spa` a secas puede ser latina); [LATINO]: lo español que trae es
 * latino; [SIN_ESPANOL]: ninguna pista española.
 */
enum class Comprobado { CASTELLANO, SPA, LATINO, SIN_ESPANOL }

/** Dónde guarda cada aparato lo comprobado: un fichero pequeño en sus datos. */
interface AlmacenComprobaciones {
    fun leer(huella: String): Comprobado?
    fun guardar(huella: String, c: Comprobado)
}

/**
 * Lo comprobado al reproducir, por la huella del enlace (infohash y fichero; sin infohash, el nombre del fichero y el
 * tamaño). El selector lo lee: un enlace que resultó latino o sin español deja de contar como castellano, y uno que
 * trae la pista de España cuenta como seguro. Cada app fija su almacén al arrancar ([fijar]); sin él, no recuerda nada.
 */
object ComprobacionesIdioma {

    @Volatile
    private var almacen: AlmacenComprobaciones? = null

    fun fijar(a: AlmacenComprobaciones?) {
        almacen = a
    }

    /** La huella de un enlace, o null si no hay con qué reconocerlo otra vez. */
    fun huella(c: Candidato): String? {
        val hash = c.infoHash?.lowercase()?.takeIf { it.isNotBlank() }
        if (hash != null) return "$hash#${c.enlace?.fileIdx ?: 0}"
        val fichero = c.enlace?.filename?.takeIf { it.isNotBlank() } ?: return null
        return "${fichero.trim().lowercase()}#${c.bytes ?: c.enlace?.videoSize ?: 0}"
    }

    fun de(c: Candidato): Comprobado? = huella(c)?.let { h -> almacen?.leer(h) }

    fun guardar(c: Candidato, comprobado: Comprobado) {
        val h = huella(c) ?: return
        almacen?.guardar(h, comprobado)
    }

    /** El idioma que manda lo comprobado sobre el que dice el texto; null si no cambia nada. */
    fun idioma(c: Candidato): Idioma? = when (de(c)) {
        Comprobado.CASTELLANO -> Idioma.CASTELLANO_SEGURO
        Comprobado.LATINO -> Idioma.LATINO
        Comprobado.SIN_ESPANOL -> Idioma.SIN_ESPANOL
        Comprobado.SPA, null -> null
    }

    /**
     * La lista de «Cambiar enlace» cuando las pistas de la fuente que suena ([c]) dicen que es latina o que no trae
     * español ([comprobado]). Si la eligió la app ([automatica]), sale de la lista: se salta a otra o se avisa. Si la
     * eligió la persona, se respeta y se queda, con el idioma que dicen sus pistas en vez de «Castellano». Con otro
     * [comprobado], la lista no cambia.
     */
    fun corregirLista(fuentes: List<Puntuado>, c: Candidato, comprobado: Comprobado, automatica: Boolean): List<Puntuado> {
        val idioma = when (comprobado) {
            Comprobado.LATINO -> Idioma.LATINO
            Comprobado.SIN_ESPANOL -> Idioma.SIN_ESPANOL
            else -> return fuentes
        }
        if (automatica) return fuentes.filter { it.candidato != c }
        return fuentes.map { p ->
            if (p.candidato != c) p else p.copy(idioma = idioma, linea = SelectorBalooTV.linea(idioma, p.calidad, p.candidato), excesos = p.excesos intersect setOf(Exceso.DOLBY_VISION))
        }
    }

    private val LATINO = Regex("""latin|\blat\b|mexic|america|419""")
    private val DE_ESPANA = Regex("""castellano|espana|\bspain\b|\bcast\b|european""")
    private val ESPANOL = setOf("es", "spa", "esp")
    private val LATINA_POR_NOMBRE = Regex("""\blatino\b|\blatam\b""")
    private val SIN_IDIOMA = setOf("", "und", "unknown", "mul", "zxx")

    /**
     * Qué dicen las pistas de audio de un vídeo. null si no se puede saber (ninguna dice su idioma): entonces no se
     * apunta nada.
     */
    fun de(audios: List<Pista>): Comprobado? {
        if (audios.isEmpty()) return null
        var espana = false
        var latino = false
        var spa = false
        // Regla común (sección 4): solo cuenta como «no trae castellano» si todas las pistas dicen su idioma o se
        // llaman «Latino»; muchas de España dejan la castellana sin idioma.
        var todasDicen = true
        for (p in audios) {
            val codigo = p.idioma?.trim()?.lowercase().orEmpty()
            val nombre = Normalizer.normalize(p.nombre.orEmpty().lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
            val sinCodigo = codigo in SIN_IDIOMA
            val latinaPorNombre = sinCodigo && LATINA_POR_NOMBRE.containsMatchIn(nombre)
            if (sinCodigo && !latinaPorNombre) todasDicen = false
            val base = codigo.substringBefore('-')
            val espanola = base in ESPANOL || "espanol" in nombre || "spanish" in nombre || "castellano" in nombre || latinaPorNombre
            if (!espanola) continue
            when {
                codigo.endsWith("419") || codigo.endsWith("-mx") || LATINO.containsMatchIn(nombre) -> latino = true
                codigo == "es-es" || DE_ESPANA.containsMatchIn(nombre) -> espana = true
                else -> spa = true
            }
        }
        return when {
            espana -> Comprobado.CASTELLANO
            spa -> Comprobado.SPA
            !todasDicen -> null
            latino -> Comprobado.LATINO
            else -> Comprobado.SIN_ESPANOL
        }
    }
}

/**
 * El almacén en un fichero de texto (una línea «huella\tcomprobado»), con tope: al pasar de [tope] se quedan los
 * últimos. Lo usan el móvil (en sus datos) y Windows (en `%APPDATA%`). Si no se puede leer, no se escribe encima.
 */
class AlmacenComprobacionesFichero(private val fichero: File, private val tope: Int = 3000) : AlmacenComprobaciones {

    private var datos: LinkedHashMap<String, Comprobado>? = null
    private var ilegible = false

    @Synchronized
    private fun cargar(): LinkedHashMap<String, Comprobado> {
        datos?.let { return it }
        val leidos = LinkedHashMap<String, Comprobado>()
        if (fichero.exists()) {
            runCatching {
                fichero.readLines().forEach { l ->
                    val partes = l.split('\t')
                    val c = partes.getOrNull(1)?.let { n -> Comprobado.entries.firstOrNull { it.name == n } }
                    if (partes.size == 2 && c != null) leidos[partes[0]] = c
                }
            }.onFailure { ilegible = true }
        }
        datos = leidos
        return leidos
    }

    @Synchronized
    override fun leer(huella: String): Comprobado? = cargar()[huella]

    @Synchronized
    override fun guardar(huella: String, c: Comprobado) {
        val d = cargar()
        if (d[huella] == c) return
        d.remove(huella)
        d[huella] = c
        while (d.size > tope) d.remove(d.keys.first())
        if (ilegible) return
        runCatching {
            fichero.parentFile?.mkdirs()
            val tmp = File(fichero.parentFile, fichero.name + ".tmp")
            tmp.writeText(d.entries.joinToString("\n") { "${it.key}\t${it.value.name}" })
            if (!tmp.renameTo(fichero)) {
                fichero.delete()
                tmp.renameTo(fichero)
            }
        }
    }
}
