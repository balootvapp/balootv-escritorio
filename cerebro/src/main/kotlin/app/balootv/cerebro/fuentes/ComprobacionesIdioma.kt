package app.balootv.cerebro.fuentes

import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.idioma.IdiomaAplicacion
import app.balootv.cerebro.reproduccion.Pista
import java.io.File
import java.text.Normalizer

/**
 * Lo que dijeron las pistas de audio de un enlace al reproducirlo (regla común, sección 4, «Lo comprobado se
 * recuerda»). [CASTELLANO]: una pista que se dice de España («Castellano», «España», `es-ES`); [SPA]: una pista
 * española sin decir de dónde (no cambia nada: una `spa` a secas puede ser latina); [LATINO]: lo español que trae es
 * latino; [SIN_ESPANOL]: ninguna pista española. Buscando la versión original solo se apunta si la trae ([CON_ORIGINAL]) o
 * no ([SIN_ORIGINAL]).
 */
enum class Comprobado {
    CASTELLANO, SPA, LATINO, SIN_ESPANOL, CON_ORIGINAL, SIN_ORIGINAL;

    /**
     * El idioma que tiene, buscando [contenido], un enlace del que se sabe esto; null si no cambia nada. [enEspanol]: la obra se rodó en
     * español, y entonces en latino vale cualquier audio español.
     */
    fun idioma(contenido: IdiomaContenido, enEspanol: Boolean): Idioma? = when (contenido) {
        IdiomaContenido.CASTELLANO -> when (this) {
            CASTELLANO -> Idioma.CASTELLANO_SEGURO
            LATINO -> Idioma.LATINO
            SIN_ESPANOL -> Idioma.SIN_ESPANOL
            SPA, CON_ORIGINAL, SIN_ORIGINAL -> null
        }
        IdiomaContenido.LATINO -> when (this) {
            LATINO -> Idioma.LATINO
            CASTELLANO -> if (enEspanol) Idioma.LATINO else Idioma.CASTELLANO_SEGURO
            SPA -> if (enEspanol) Idioma.LATINO else null
            SIN_ESPANOL -> Idioma.SIN_ESPANOL
            CON_ORIGINAL, SIN_ORIGINAL -> null
        }
        // Aquí los nombres solo llevan el veredicto (ver [ReglasOriginal]): bueno y fuera.
        IdiomaContenido.VERSION_ORIGINAL -> when (this) {
            CON_ORIGINAL -> Idioma.SIN_ESPANOL
            SIN_ORIGINAL -> Idioma.LATINO
            CASTELLANO, SPA, LATINO, SIN_ESPANOL -> null
        }
    }

    /** Sus pistas dicen que no trae el idioma que se busca. */
    fun desmiente(contenido: IdiomaContenido, enEspanol: Boolean = false): Boolean =
        idioma(contenido, enEspanol)?.let { ReglasContenido.de(contenido, IdiomaAplicacion.CASTELLANO).veredicto(it) != Veredicto.BUENO } ?: false
}

/** Dónde guarda cada aparato lo comprobado: un fichero pequeño en sus datos. */
interface AlmacenComprobaciones {
    fun leer(huella: String): Comprobado?
    fun guardar(huella: String, c: Comprobado)
}

/**
 * Lo comprobado al reproducir, por la huella del enlace (infohash y fichero; sin infohash, el nombre del fichero y el
 * tamaño). El selector lo lee: un enlace que resultó latino o sin español deja de contar como castellano, y uno que
 * trae la pista de España cuenta como seguro. Cada app fija su almacén al arrancar ([fijar]); sin él, no recuerda nada.
 *
 * Cada idioma del contenido tiene el suyo. Lo que se apunta viendo en castellano no decide nada buscando latino, ni al revés.
 */
object ComprobacionesIdioma {

    @Volatile
    private var almacenes: Map<IdiomaContenido, AlmacenComprobaciones> = emptyMap()

    /** Uno por idioma ([AlmacenComprobacionesFichero.deCarpeta]). Del que no esté no se recuerda nada. */
    fun fijar(a: Map<IdiomaContenido, AlmacenComprobaciones>) {
        almacenes = a
    }

    /** La huella de un enlace, o null si no hay con qué reconocerlo otra vez. */
    fun huella(c: Candidato): String? {
        val hash = c.infoHash?.lowercase()?.takeIf { it.isNotBlank() }
        if (hash != null) return "$hash#${c.enlace?.fileIdx ?: 0}"
        val fichero = c.enlace?.filename?.takeIf { it.isNotBlank() } ?: return null
        return "${fichero.trim().lowercase()}#${c.bytes ?: c.enlace?.videoSize ?: 0}"
    }

    fun de(c: Candidato, contenido: IdiomaContenido): Comprobado? {
        val almacen = almacenes[contenido] ?: return null
        return huella(c)?.let(almacen::leer)
    }

    fun guardar(c: Candidato, comprobado: Comprobado, contenido: IdiomaContenido) {
        val h = huella(c) ?: return
        almacenes[contenido]?.guardar(h, comprobado)
    }

    /** El idioma que manda lo comprobado sobre el que dice el texto; null si no cambia nada. [enEspanol]: la obra se rodó en español. */
    fun idioma(c: Candidato, contenido: IdiomaContenido, enEspanol: Boolean): Idioma? = de(c, contenido)?.idioma(contenido, enEspanol)

    /**
     * La lista de «Cambiar enlace» cuando las pistas de la fuente que suena ([c]) dicen que no trae el idioma que se busca
     * ([comprobado]). Si la eligió la app ([automatica]), sale de la lista: se salta a otra o se avisa. Si la
     * eligió la persona, se respeta y se queda, con el idioma que dicen sus pistas en vez de «Castellano». Con otro
     * [comprobado], la lista no cambia.
     */
    fun corregirLista(fuentes: List<Puntuado>, c: Candidato, comprobado: Comprobado, automatica: Boolean, contenido: IdiomaContenido, enEspanol: Boolean = false): List<Puntuado> {
        if (!comprobado.desmiente(contenido, enEspanol)) return fuentes
        // En versión original, puesta a mano, es un enlace en otro idioma como los demás de la lista.
        val idioma = if (contenido == IdiomaContenido.VERSION_ORIGINAL) Idioma.CASTELLANO_SEGURO else comprobado.idioma(contenido, enEspanol) ?: return fuentes
        if (automatica) return fuentes.filter { it.candidato != c }
        return fuentes.map { p ->
            if (p.candidato != c) p else p.copy(idioma = idioma, excesos = p.excesos intersect setOf(Exceso.DOLBY_VISION))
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

    companion object {
        /**
         * La regla con la que se dice si un enlace trae la versión original. Sube cuando la de antes se equivocaba, y lo apuntado con ella se
         * olvida. Va con la de Android TV, donde la 2 sabe que una obra de España puede mezclar idiomas.
         */
        const val CRITERIO_ORIGINAL = 2

        /** El de cada idioma, en [carpeta]. El castellano sigue en el fichero de siempre y el de otro no existe hasta que hay algo que apuntar. */
        fun deCarpeta(carpeta: File): Map<IdiomaContenido, AlmacenComprobaciones> = IdiomaContenido.entries.associateWith { contenido ->
            AlmacenComprobacionesFichero(
                File(
                    carpeta,
                    when (contenido) {
                        IdiomaContenido.CASTELLANO -> "comprobaciones-idioma.txt"
                        IdiomaContenido.LATINO -> "comprobaciones-idioma-latino.txt"
                        IdiomaContenido.VERSION_ORIGINAL -> "comprobaciones-idioma-version-original-$CRITERIO_ORIGINAL.txt"
                    },
                ),
            )
        }
    }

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
