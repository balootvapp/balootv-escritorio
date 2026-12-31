package app.balootv.cerebro.reproduccion

import app.balootv.cerebro.fuentes.NombreFuente
import app.balootv.cerebro.textos.Frases

/**
 * Una fila de la lista de subtítulos del reproductor: a qué se refiere, qué es ([texto]) y de dónde sale ([origen], que
 * cada pantalla pone apagado en la misma fila).
 */
data class FilaSubtitulo(
    /** La pista del vídeo; null en un descargado. */
    val pista: Pista? = null,
    /** El descargado; null en una pista del vídeo. */
    val externo: SubtituloExterno? = null,
    val texto: String,
    /** «Vídeo» o, en un descargado, el nombre en corto de su fuente ([ListaSubtitulos.VIDEO], [ListaSubtitulos.origen]). */
    val origen: String,
)

/**
 * La lista de subtítulos del reproductor, la misma en el móvil, la tablet y Windows (regla común, punto 4):
 * cada fila dice qué es y de dónde sale. Lo latino no sale, y la traducción automática solo a mano ([SubtitulosAMano]). Sin «Sin subtítulos»: cada
 * pantalla lo pone arriba a su manera.
 */
object ListaSubtitulos {
    val FORZADOS: String get() = Frases.pistas.forzadosEnCastellano
    val CASTELLANO: String get() = Frases.pistas.castellano
    /** Lo trae el propio fichero. */
    val VIDEO: String get() = Frases.pistas.delVideo
    /** Un descargado sin nombre de fuente (el `castellano.srt` de una descarga). */
    val DESCARGADO: String get() = Frases.pistas.descargado
    /** Cuántos descargados se enseñan como mucho, para probar otro sin salir del vídeo. */
    const val MAX_DESCARGADOS = 3

    /** De dónde sale un descargado: el nombre de su fuente como en Ajustes, en corto; sin nombre, [DESCARGADO]. */
    fun origen(e: SubtituloExterno): String = NombreFuente.visible(e.fuente).ifBlank { DESCARGADO }

    /**
     * Los descargados que salen en la lista (y los únicos que van al vídeo): los [MAX_DESCARGADOS] primeros que valen
     * como castellano, en su orden, que ya reparte los huecos entre fuentes ([SubtitulosDeFuera.repartir]).
     */
    fun descargados(o: OpcionesSubtitulos): List<SubtituloExterno> =
        (listOfNotNull(o.completoExterno) + o.otrosExternos).take(MAX_DESCARGADOS)

    fun filas(o: OpcionesSubtitulos): List<FilaSubtitulo> = buildList {
        o.forzados?.let { add(FilaSubtitulo(pista = it, texto = FORZADOS, origen = VIDEO)) }
        (listOfNotNull(o.completoInterno) + o.otrosInternos).forEachIndexed { n, p ->
            add(FilaSubtitulo(pista = p, texto = numerado(CASTELLANO, n), origen = VIDEO))
        }
        val deFuera = mutableMapOf<String, Int>()
        descargados(o).forEach { e ->
            val origen = origen(e)
            val n = deFuera[origen] ?: 0
            deFuera[origen] = n + 1
            add(FilaSubtitulo(externo = e, texto = numerado(CASTELLANO, n), origen = origen))
        }
    }

    /** «Castellano», «Castellano 2»…: el primero de cada origen sin número. */
    private fun numerado(texto: String, n: Int) = Frases.pistas.numerado(texto, n + 1)
}

/**
 * Lo que el reproductor va enseñando de las pistas del vídeo, para leer su texto (las de texto; las de imagen no dan
 * líneas). Se le pasa cada línea que sale en pantalla con la clave de su pista ([SubtitulosCastellano.clave]) y, en
 * cuanto hay bastante para decidir, [lecturas] dice qué es. Así una pista «Castellano» que resulta latina o automática
 * deja de contar como castellana sin bajar nada. Buscando otro idioma se aparta o se cambia según [ReglasSubtitulos]. Hueco de la regla: se decide con lo visto, como mucho [TOPE] bloques.
 */
class LecturaEnVivo {
    private val bloques = mutableMapOf<String, MutableList<List<String>>>()
    private val decididas = mutableMapOf<String, Lectura>()

    /** Apunta un bloque de la pista [clave]; true si con él resulta automática o del español que no se busca. */
    fun apuntar(clave: String, lineas: List<String>, idiomas: IdiomasDelVideo): Boolean {
        if (clave in decididas) return false
        val limpias = lineas.map { it.trim() }.filter { it.isNotEmpty() }
        if (limpias.isEmpty()) return false
        val lista = bloques.getOrPut(clave) { mutableListOf() }
        if (lista.lastOrNull() == limpias) return false
        lista += limpias
        if (lista.size % CADA != 0 && lista.size < TOPE) return false
        val reglas = ReglasSubtitulos.de(idiomas)
        val l = SubtitulosPorContenido.lectura(LecturaSubtitulos.leerBloques(lista), reglas)
        // La que se busca se da por buena solo con bastante texto: con poco aún no se ve si es una traducción automática. La latina, si no
        // es la que se busca, se sabe antes.
        val ajena = reglas.textoAjeno(l.variante) && (l.variante == Variante.LATINO || lista.size >= BASTANTE)
        val apartada = l.automatica || ajena
        val decidido = apartada || lista.size >= TOPE || reglas.textoConfirmado(l.variante) && lista.size >= BASTANTE
        if (!decidido) return false
        decididas[clave] = l
        bloques.remove(clave)
        return apartada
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
