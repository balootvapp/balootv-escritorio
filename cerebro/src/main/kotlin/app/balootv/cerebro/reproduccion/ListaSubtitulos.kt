package app.balootv.cerebro.reproduccion

/**
 * Una fila de la lista de subtítulos del reproductor: a qué se refiere, qué es ([texto]), de dónde sale ([origen], una
 * palabra que cada pantalla pone apagada en la misma fila) y si va apartada al final.
 */
data class FilaSubtitulo(
    /** La pista del vídeo; null en un descargado. */
    val pista: Pista? = null,
    /** El descargado; null en una pista del vídeo. */
    val externo: SubtituloExterno? = null,
    val texto: String,
    /** «Vídeo» o el servicio del que se bajó ([ListaSubtitulos.VIDEO], [ListaSubtitulos.OPENSUBTITLES]). */
    val origen: String,
    /** Traducción automática: va al final, separada. */
    val apartada: Boolean = false,
)

/**
 * La lista de subtítulos del reproductor, la misma en el móvil, la tablet y Windows (regla común, punto 4):
 * cada fila dice qué es y, en una palabra, de dónde sale; lo automático va al final, apartado, y lo
 * latino no sale. Sin «Sin subtítulos»: cada pantalla lo pone arriba a su manera.
 */
object ListaSubtitulos {
    const val FORZADOS = "Forzados en castellano"
    const val CASTELLANO = "Castellano"
    const val AUTOMATICA = "Traducción automática"
    /** Lo trae el propio fichero. */
    const val VIDEO = "Vídeo"
    /**
     * Lo de fuera sale siempre del mismo servicio ([ClienteOpenSubtitles]); el `castellano.srt` de una descarga también
     * se bajó de ahí.
     */
    const val OPENSUBTITLES = "OpenSubtitles"

    fun filas(o: OpcionesSubtitulos): List<FilaSubtitulo> = buildList {
        o.forzados?.let { add(FilaSubtitulo(pista = it, texto = FORZADOS, origen = VIDEO)) }
        (listOfNotNull(o.completoInterno) + o.otrosInternos).forEachIndexed { n, p ->
            add(FilaSubtitulo(pista = p, texto = numerado(CASTELLANO, n), origen = VIDEO))
        }
        (listOfNotNull(o.completoExterno) + o.otrosExternos).forEachIndexed { n, e ->
            add(FilaSubtitulo(externo = e, texto = numerado(CASTELLANO, n), origen = OPENSUBTITLES))
        }
        val vistos = mutableMapOf<String, Int>()
        o.apartados.forEach { a ->
            val origen = if (a.pista != null) VIDEO else OPENSUBTITLES
            val n = vistos[origen] ?: 0
            vistos[origen] = n + 1
            add(FilaSubtitulo(pista = a.pista, externo = a.externo, texto = numerado(AUTOMATICA, n), origen = origen, apartada = true))
        }
    }

    /** «Castellano», «Castellano 2»…: el primero de cada origen sin número. */
    private fun numerado(texto: String, n: Int) = if (n == 0) texto else "$texto ${n + 1}"
}

/**
 * Lo que el reproductor va enseñando de las pistas del vídeo, para leer su texto (las de texto; las de imagen no dan
 * líneas). Se le pasa cada línea que sale en pantalla con la clave de su pista ([SubtitulosCastellano.clave]) y, en
 * cuanto hay bastante para decidir, [lecturas] dice qué es. Así una pista «Castellano» que resulta latina o automática
 * deja de contar como castellana sin bajar nada. Hueco de la regla: se decide con lo visto, como mucho [TOPE] bloques.
 */
class LecturaEnVivo {
    private val bloques = mutableMapOf<String, MutableList<List<String>>>()
    private val decididas = mutableMapOf<String, Lectura>()

    /** Apunta un bloque de la pista [clave]; true si con él cambia lo que se sabe de alguna pista. */
    fun apuntar(clave: String, lineas: List<String>): Boolean {
        if (clave in decididas) return false
        val limpias = lineas.map { it.trim() }.filter { it.isNotEmpty() }
        if (limpias.isEmpty()) return false
        val lista = bloques.getOrPut(clave) { mutableListOf() }
        if (lista.lastOrNull() == limpias) return false
        lista += limpias
        if (lista.size % CADA != 0 && lista.size < TOPE) return false
        val l = LecturaSubtitulos.leerBloques(lista)
        // Castellano se da por bueno solo con bastante texto: con poco aún no se ve si es una traducción automática.
        val decidido = l.automatica || l.variante == Variante.LATINO || lista.size >= TOPE ||
            l.variante == Variante.CASTELLANO && lista.size >= BASTANTE
        if (!decidido) return false
        decididas[clave] = l
        bloques.remove(clave)
        return l.automatica || l.variante == Variante.LATINO
    }

    val lecturas: Map<String, Lectura> get() = decididas.toMap()

    fun olvidar() {
        bloques.clear()
        decididas.clear()
    }

    companion object {
        const val CADA = 20
        const val BASTANTE = 160
        const val TOPE = 300
    }
}
