package app.balootv.cerebro.fuentes

import app.balootv.cerebro.addons.Enlace

enum class EtiquetaFuente { REPRODUCIENDO, LISTA, DUDOSA, PREPARAR }

/**
 * Una fila de "Cambiar enlace": lo que se ve y se oye arriba ([formato]; [principal] es lo mismo en texto), abajo el
 * [tipo] de copia en su insignia y de dónde sale ([detalle]), y su estado.
 */
data class LineaFuente(
    val enlace: Enlace?,
    val principal: String,
    val detalle: String,
    val etiqueta: EtiquetaFuente,
    val formato: Formato,
    val tipo: String? = null,
)

object LineasFuente {

    fun de(p: Puntuado, actual: Boolean = false): LineaFuente {
        val q = p.calidad
        val detalle = listOfNotNull(q.bytes?.let(SelectorBalooTV::tamano), SelectorBalooTV.origen(p.candidato)).joinToString(" · ")
        val etiqueta = when {
            actual -> EtiquetaFuente.REPRODUCIENDO
            p.idioma == Idioma.DUDOSO -> EtiquetaFuente.DUDOSA
            !p.candidato.enCache -> EtiquetaFuente.PREPARAR
            else -> EtiquetaFuente.LISTA
        }
        val formato = SelectorBalooTV.formato(p.idioma, q, p.candidato).let { f ->
            if (p.idioma == Idioma.JAPONES && traeCastellano(p.candidato)) f.copy(idioma = JAPONES_Y_CASTELLANO) else f
        }
        return LineaFuente(p.candidato.enlace, formato.texto, detalle, etiqueta, formato, tipo(q))
    }

    /**
     * La lista del motor (o la versión original si no hay castellano), marcando la que suena. La misma publicación
     * llega a veces de dos addons (o dos configuraciones del mismo): sale una vez, en el sitio de la primera.
     */
    fun de(e: Eleccion, urlActual: String?): List<LineaFuente> {
        val mostrados = e.mostrables
        return sinRepetir(mostrados, urlActual).map { de(it, actual = urlActual != null && it.candidato.enlace?.url == urlActual) }
    }

    /**
     * Una por publicación, en el sitio de la primera: la misma llega a veces de dos addons con URL distinta (algunos
     * addons por TorBox no dan infohash). De las repetidas queda la que suena, si es una de ellas. La misma en dos
     * servicios no es repetida: sale una vez por servicio.
     */
    fun sinRepetir(lista: List<Puntuado>, urlActual: String?): List<Puntuado> =
        lista
            .groupBy { p -> p.candidato.servicio to (p.candidato.infoHash?.lowercase()?.let { "$it#${p.candidato.enlace?.fileIdx}" } ?: de(p).let { "${SelectorBalooTV.formato(p.idioma, p.calidad).texto}|${it.tipo}|${it.detalle}" }) }
            .values
            .map { grupo -> grupo.firstOrNull { urlActual != null && it.candidato.enlace?.url == urlActual } ?: grupo.first() }

    /**
     * En anime suena el japonés; las publicaciones que además dicen traer audio en castellano lo avisan en su línea,
     * para quien quiera verlo doblado (se elige luego en el selector de audio).
     */
    const val JAPONES_Y_CASTELLANO = "Japonés y castellano"

    /** El nombre del archivo que da la fuente o, si no lo da, la primera línea con texto de su título. */
    fun fichero(c: Candidato): String? {
        val e = c.enlace ?: return null
        return e.filename?.trim()?.takeIf { it.isNotEmpty() }
            ?: listOfNotNull(e.title, e.description).flatMap { it.lines() }.map { it.trim() }.firstOrNull { it.isNotEmpty() }
    }

    fun traeCastellano(c: Candidato): Boolean = ClasificadorIdioma.audioCastellanoExplicito(c)

    private val IDIOMAS = listOf("Castellano", JAPONES_Y_CASTELLANO, "Japonés", "Versión original", "Latino", ListasFuentes.ESPANOL, "Idioma por confirmar")

    /**
     * La línea de la fuente con el audio de la pista que suena ([audio], «Castellano AC-3») en lugar del que dice el
     * nombre de la publicación: «Castellano DTS» a veces es AC-3 en castellano y DTS solo en inglés. En [anime] no se
     * toca, como su fila de «Cambiar enlace»: el audio que suena no tapa lo que se sabe del anime.
     */
    fun conAudio(linea: String, audio: String?, anime: Boolean = false): String {
        if (audio.isNullOrBlank() || anime) return linea
        val partes = linea.split(" · ")
        if (partes.any { it == ListasFuentes.JAPONES || it == JAPONES_Y_CASTELLANO }) return linea
        val i = partes.indexOfFirst { parte -> IDIOMAS.any { parte == it || parte.startsWith("$it ") } }
        if (i < 0) return linea
        return partes.toMutableList().also { it[i] = audio }.joinToString(" · ")
    }


    /** El tipo de copia, corto: la resolución ya va en su insignia, así que UHDmicro y MicroHD son los dos «Micro». */
    private fun tipo(q: Calidad): String? = when (q.tipo) {
        Tipo.MICRO -> "Micro"
        Tipo.REMUX -> "Remux"
        Tipo.WEBDL -> "WEB"
        Tipo.BLURAY -> "Blu-ray"
        Tipo.RIP -> "Rip"
        Tipo.HDTV -> "HDTV"
        Tipo.DESCONOCIDO -> null
    }
}
