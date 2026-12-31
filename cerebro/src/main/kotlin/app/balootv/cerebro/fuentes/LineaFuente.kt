package app.balootv.cerebro.fuentes

import app.balootv.cerebro.addons.Enlace
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.textos.Frases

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
            p.veredicto == Veredicto.EN_DUDA -> EtiquetaFuente.DUDOSA
            !p.candidato.enCache -> EtiquetaFuente.PREPARAR
            else -> EtiquetaFuente.LISTA
        }
        val formato = SelectorBalooTV.formato(p).let { f ->
            if (p.idioma == Idioma.JAPONES && p.contenido == IdiomaContenido.CASTELLANO && traeCastellano(p.candidato)) f.copy(idioma = JAPONES_Y_CASTELLANO) else f
        }
        return LineaFuente(p.candidato.enlace, formato.texto, detalle, etiqueta, formato, Frases.pistas.tipoCorto(tipoQueSeDice(p)))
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
     * addons por TorBox no dan infohash). De las repetidas queda la que suena, si es una de ellas, y si no la [recomendada], salvo en
     * castellano, que sigue como siempre y deja la primera. La misma en dos servicios no es repetida: sale una vez por servicio.
     */
    fun sinRepetir(lista: List<Puntuado>, urlActual: String?, recomendada: String? = null): List<Puntuado> =
        lista.groupBy { p -> p.candidato.servicio to (p.candidato.publicacion ?: loQueSeSabe(p)) }.values.map { grupo ->
            grupo.firstOrNull { esUrl(it, urlActual) } ?: grupo.firstOrNull { it.contenido != IdiomaContenido.CASTELLANO && esUrl(it, recomendada) } ?: grupo.first()
        }

    private fun esUrl(p: Puntuado, url: String?) = url != null && p.candidato.enlace?.url == url

    /** Sin infohash, lo que hace creer que dos enlaces son el mismo: lo que se ve, lo que se oye, el tamaño (en décimas de GB) y de dónde sale. */
    private fun loQueSeSabe(p: Puntuado): List<Any?> = with(p.calidad) {
        listOf(alto, hdr, SelectorBalooTV.nombre(p), SelectorBalooTV.codec(p), tipo, bytes?.let { Math.round(it / 1e8) }, SelectorBalooTV.origen(p.candidato))
    }

    /**
     * La [lista] que se enseña, con [otra] en ella. Se puede haber saltado a una copia que no se enseñaba porque otra fuente trae el
     * mismo fichero, y entonces ocupa el sitio de esa.
     */
    fun con(lista: List<Puntuado>, otra: Puntuado): List<Puntuado> {
        val url = otra.candidato.enlace?.url
        val publicacion = otra.candidato.publicacion
        if (publicacion == null || lista.any { esUrl(it, url) }) return lista
        val i = lista.indexOfFirst { it.candidato.publicacion == publicacion && it.candidato.servicio == otra.candidato.servicio }
        return if (i < 0) lista else lista.toMutableList().also { it[i] = otra }
    }

    /** La [lista] cuando el servicio contesta que no tiene preparada la de [url], aunque su fuente dijera que sí: su fila ya lo dice. */
    fun sinPreparar(lista: List<Puntuado>, url: String?): List<Puntuado> =
        conEnCache(lista, url, false)

    /** La [lista] cuando el servicio sí da el vídeo de [url]: su fila deja de decir que hay que prepararla. */
    fun preparada(lista: List<Puntuado>, url: String?): List<Puntuado> = conEnCache(lista, url, true)

    private fun conEnCache(lista: List<Puntuado>, url: String?, enCache: Boolean): List<Puntuado> =
        lista.map { if (esUrl(it, url)) it.copy(candidato = it.candidato.copy(enCache = enCache)) else it }

    /**
     * En anime suena el japonés; las publicaciones que además dicen traer audio en castellano lo avisan en su línea,
     * para quien quiera verlo doblado (se elige luego en el selector de audio).
     */
    val JAPONES_Y_CASTELLANO: String get() = Frases.pistas.japonesYCastellano

    /** El nombre del archivo que da la fuente o, si no lo da, la primera línea con texto de su título. */
    fun fichero(c: Candidato): String? {
        val e = c.enlace ?: return null
        return e.filename?.trim()?.takeIf { it.isNotEmpty() }
            ?: listOfNotNull(e.title, e.description).flatMap { it.lines() }.map { it.trim() }.firstOrNull { it.isNotEmpty() }
    }

    fun traeCastellano(c: Candidato): Boolean = ClasificadorIdioma.audioCastellanoExplicito(c)

    /**
     * La línea de la fuente con el audio de la pista que suena ([audio], «Castellano AC-3») en lugar del que dice el
     * nombre de la publicación: «Castellano DTS» a veces es AC-3 en castellano y DTS solo en inglés. En [anime] no se
     * toca, como su fila de «Cambiar enlace»: el audio que suena no tapa lo que se sabe del anime. Salvo que suene un idioma que
     * la línea no dice, como el inglés puesto a mano, porque seguiría diciendo «Japonés».
     */
    fun conAudio(p: Puntuado, audio: String?, anime: Boolean = false): String {
        val japones = p.idioma == Idioma.JAPONES || p.idioma == Idioma.JAPONES_CASTELLANO
        return SelectorBalooTV.linea(p, audio?.takeIf { it.isNotBlank() && (!anime && !japones || !diceElIdioma(p, it)) })
    }

    /** Si la línea de [p] ya nombra el idioma de [audio] («Inglés AAC»). Los subtítulos que anuncia no cuentan. */
    private fun diceElIdioma(p: Puntuado, audio: String): Boolean {
        val suena = ListasFuentes.sonido(p, SelectorBalooTV.formato(p)).orEmpty().substringBefore(" · ")
        return suena.contains(audio.trim().substringBefore(' '), ignoreCase = true)
    }

    /**
     * El tipo de copia que se enseña. Hay fuentes que rotulan «HDTV» lo que no saben qué es (un «SDR-RAW» de 143 GB de The
     * Matrix): si dan el nombre del archivo y no dice que sea de la tele, no se dice nada. Es solo el rótulo: el motor puntúa
     * y elige con [Calidad.tipo], como la tele.
     */
    fun tipoQueSeDice(p: Puntuado): Tipo {
        val nombre = p.candidato.enlace?.filename?.takeIf { it.isNotBlank() }
        return if (p.calidad.tipo == Tipo.HDTV && nombre != null && !DE_TELE.containsMatchIn(nombre)) Tipo.DESCONOCIDO else p.calidad.tipo
    }

    private val DE_TELE = Regex("""hd-?tv|tv-?rip|pdtv|dvb|dsr|sat-?rip""", RegexOption.IGNORE_CASE)
}
