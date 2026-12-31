package app.balootv.escritorio.reproductor

import app.balootv.cerebro.reproduccion.EleccionPistas
import app.balootv.cerebro.reproduccion.FilaSubtitulo
import app.balootv.cerebro.reproduccion.Lectura
import app.balootv.cerebro.reproduccion.OpcionesSubtitulos
import app.balootv.cerebro.reproduccion.Pista
import app.balootv.cerebro.reproduccion.PistasDelVideo
import app.balootv.cerebro.reproduccion.SinSubtitulos
import app.balootv.cerebro.reproduccion.SubtituloExterno
import app.balootv.cerebro.reproduccion.Subtitulos
import app.balootv.cerebro.textos.Frases

/**
 * Una opción del panel «Audio y subtítulos». [id] es el de mpv; null en «Sin subtítulos». [origen]: de dónde sale un
 * subtítulo («Vídeo» o el nombre de su fuente). [externo]: uno de fuera en otro idioma que aún no está en mpv, porque
 * mpv lo baja al añadirlo y solo se añade si se elige.
 */
data class Opcion(val id: Int?, val texto: String, val elegida: Boolean, val origen: String? = null, val externo: String? = null)

/** Las filas de subtítulos del panel. [otros], los de otro idioma, que van plegados. [sinNinguno], lo que se dice si no hay completos. */
data class OpcionesDelPanel(val filas: List<Opcion>, val otros: List<Opcion>, val sinNinguno: SinSubtitulos? = null)

/**
 * Lo que se pone al empezar: el id de mpv del audio y de los subtítulos (null: sin subtítulos). [externo]: el id del
 * descargado que hay que poner ([app.balootv.cerebro.reproduccion.SubtituloExterno.id]), si aún no está en mpv.
 */
data class Puesta(val audio: Int?, val subtitulos: Int?, val externo: String? = null)

/**
 * El subtítulo de fuera elegido a mano que mpv aún está bajando. mpv lo añade sin ponerlo y se pone al salir en su lista
 * ([llegado]), así que lo que se elija mientras tanto manda sobre él.
 */
class SubtituloEsperado {
    private var id: String? = null

    fun pedir(id: String) { this.id = id }

    fun olvidar() { id = null }

    /** mpv no ha podido con [id]. true si era el que se esperaba, que se deja de esperar. */
    fun fallado(id: String): Boolean = (this.id == id).also { if (it) olvidar() }

    /** El id de mpv del que se esperaba, una sola vez, si ya está en [pistas]. */
    fun llegado(pistas: List<PistaMpv>): Int? = id?.let { PistasMpv.externo(pistas, it)?.id }?.also { olvidar() }
}

/**
 * Las reglas del `:cerebro` ([PistasDelVideo]) sobre las pistas que cuenta mpv: pasar sus pistas a [Pista], elegir
 * lo que suena al empezar y escribir las opciones del panel. Sin mpv ni ventanas: se prueba en JVM.
 */
object PistasMpv {
    /** El título con el que se añade cada descargado (con su id detrás): así se reconoce luego en la lista de mpv. */
    const val TITULO_EXTERNO = "Descargado "

    fun tituloExterno(id: String) = TITULO_EXTERNO + id

    fun pista(p: PistaMpv): Pista = Pista(
        grupo = if (p.tipo == "audio") 0 else 1,
        indice = p.id,
        idioma = p.idioma,
        nombre = p.titulo,
        codec = p.codec,
        canales = p.canales,
        forzada = p.forzada,
        porDefecto = p.porDefecto,
        esComentario = p.describe,
    )

    private fun audios(pistas: List<PistaMpv>) = pistas.filter { it.tipo == "audio" }

    /** Las pistas de audio como las entiende `:cerebro` (para apuntar qué idioma trae de verdad el enlace). */
    fun audiosComoPistas(pistas: List<PistaMpv>): List<Pista> = audios(pistas).map(::pista)
    private fun internos(pistas: List<PistaMpv>) = pistas.filter { it.tipo == "sub" && !esExterno(it) }
    private fun esExterno(p: PistaMpv) = p.externa && p.titulo?.startsWith(TITULO_EXTERNO) == true

    /** El descargado [id] ya añadido a mpv, si está. */
    fun externo(pistas: List<PistaMpv>, id: String): PistaMpv? =
        pistas.filter { it.tipo == "sub" && esExterno(it) && it.titulo == tituloExterno(id) }.let { l -> l.firstOrNull { it.elegida } ?: l.firstOrNull() }

    /** Los descargados que van al vídeo, en el orden de la lista: los que valen. Los de otro idioma no, que mpv los bajaría. */
    fun paraAnadir(video: PistasDelVideo, externos: List<SubtituloExterno>): List<SubtituloExterno> = video.propios(externos)

    /** [lecturas]: lo leído de las pistas de texto del vídeo mientras suenan ([app.balootv.cerebro.reproduccion.LecturaEnVivo]). */
    fun opciones(video: PistasDelVideo, pistas: List<PistaMpv>, externos: List<SubtituloExterno>, lecturas: Map<String, Lectura>): OpcionesSubtitulos =
        video.opciones(internos(pistas).map(::pista), externos, lecturas)

    /** Las pistas de subtítulos del vídeo, sin los descargados. */
    fun textosDelVideo(pistas: List<PistaMpv>): List<Pista> = internos(pistas).map(::pista)

    /** El descargado que es la pista de mpv [p]; null si es del vídeo. */
    fun externoDe(p: PistaMpv, externos: List<SubtituloExterno>): SubtituloExterno? =
        if (esExterno(p)) externos.firstOrNull { p.titulo == tituloExterno(it.id) } else null

    /** La pista de subtítulos del vídeo que suena ahora (la que se lee en vivo); null si no hay o es un descargado. */
    fun internaQueSuena(pistas: List<PistaMpv>): Pista? = internos(pistas).firstOrNull { it.elegida }?.let(::pista)

    /** La pista del vídeo que se está leyendo sin enseñarla (la segunda de mpv), si hay. */
    fun internaQueSeLee(pistas: List<PistaMpv>): Pista? = internos(pistas).firstOrNull { it.leyendo }?.let(::pista)

    /**
     * La pista que toca leer sin enseñarla: la primera de [PistasDelVideo.porLeer] que no sea la que
     * suena (esa ya se lee en pantalla); null si no queda ninguna.
     */
    fun aLeer(video: PistasDelVideo, pistas: List<PistaMpv>, lecturas: Map<String, Lectura>): Int? {
        val suena = internaQueSuena(pistas)
        return video.porLeer(opciones(video, pistas, emptyList(), lecturas), lecturas).firstOrNull { it != suena }?.indice
    }

    /** Qué poner al empezar, el audio y los subtítulos ([PistasDelVideo.alEmpezar]). */
    fun alEmpezar(video: PistasDelVideo, pistas: List<PistaMpv>, externos: List<SubtituloExterno>): Puesta {
        val inicial = video.alEmpezar(audiosComoPistas(pistas))
        return subtitulos(video, pistas, externos, inicial.castellano, emptyMap()).copy(audio = inicial.pista?.indice)
    }

    /**
     * Solo los subtítulos que se ponen solos (al empezar, o de nuevo si lo puesto resulta latino o automático al
     * leerlo): [bastanForzados] (el audio ya se entiende) decide forzados o completos.
     */
    fun subtitulos(video: PistasDelVideo, pistas: List<PistaMpv>, externos: List<SubtituloExterno>, bastanForzados: Boolean, lecturas: Map<String, Lectura>): Puesta {
        val opciones = opciones(video, pistas, externos, lecturas)
        return when (EleccionPistas.subtitulos(bastanForzados, opciones)) {
            Subtitulos.NINGUNO -> Puesta(null, null)
            Subtitulos.FORZADOS -> Puesta(null, opciones.forzados?.indice)
            Subtitulos.CASTELLANO_INTERNO -> Puesta(null, opciones.internoParaPoner?.indice)
            Subtitulos.CASTELLANO_EXTERNO -> {
                val e = opciones.completoExterno!!
                Puesta(null, externo(pistas, e.id)?.id, externo = e.id)
            }
        }
    }

    /** Las pistas de audio que se ofrecen, con su nombre ([PistasDelVideo.visibles] y [PistasDelVideo.etiquetas]). */
    fun opcionesAudio(video: PistasDelVideo, pistas: List<PistaMpv>): List<Opcion> {
        val todas = audiosComoPistas(pistas)
        val suena = suena(pistas)
        val visibles = video.visibles(todas, suena)
        val etiquetas = video.etiquetas(visibles, todas)
        return visibles.mapIndexed { i, p -> Opcion(p.indice, etiquetas[i], p == suena) }
    }

    /**
     * «Sin subtítulos» y la lista común ([PistasDelVideo.lista]): forzados, los del vídeo y los descargados del idioma que
     * se busca, con su fuente. Aparte, los de otro idioma. Uno del idioma que se busca sale cuando ya está en mpv; uno de
     * fuera en otro idioma sale antes, con [Opcion.externo], porque solo se baja si se elige.
     */
    fun opcionesSubtitulos(
        video: PistasDelVideo, pistas: List<PistaMpv>, externos: List<SubtituloExterno>, lecturas: Map<String, Lectura>,
        /** Ninguna fuente de subtítulos ha contestado. */
        sinRespuesta: Boolean = false,
    ): OpcionesDelPanel {
        val o = opciones(video, pistas, externos, lecturas)
        val elegida = pistas.firstOrNull { it.tipo == "sub" && it.elegida }?.id
        val externoPuesto = externos.firstOrNull { x -> externo(pistas, x.id)?.elegida == true }
        val lista = video.lista(o, internos(pistas).map(::pista), externos, internaQueSuena(pistas), externoPuesto, lecturas)
        val propios = paraAnadir(video, externos).mapTo(HashSet()) { it.id }
        fun opcion(f: FilaSubtitulo): Opcion? {
            val id = f.pista?.indice ?: f.externo?.let { externo(pistas, it.id)?.id }
            if (id == null && f.externo?.id.let { it == null || it in propios }) return null
            return Opcion(id, f.texto, id != null && elegida == id, f.origen, externo = f.externo?.id.takeIf { id == null })
        }
        return OpcionesDelPanel(
            listOf(Opcion(null, Frases.reproductor.sinSubtitulos, elegida == null)) + lista.filas.mapNotNull(::opcion), lista.otros.mapNotNull(::opcion),
            video.porQueNoHay(o, externos, sinRespuesta),
        )
    }

    /** La pista de audio que suena. Null mientras mpv no ha elegido ninguna. */
    fun suena(pistas: List<PistaMpv>): Pista? = audios(pistas).firstOrNull { it.elegida }?.let(::pista)

    /** «Castellano AC-3» del audio que suena, para la línea de la fuente. */
    fun audioQueSuena(video: PistasDelVideo, pistas: List<PistaMpv>): String? = suena(pistas)?.let { video.corta(it, audiosComoPistas(pistas)) }

    /** Suena en otro idioma, sin subtítulos en pantalla y sin ninguno que ofrecer del que se busca. */
    fun faltanSubtitulos(video: PistasDelVideo, pistas: List<PistaMpv>, externos: List<SubtituloExterno>, lecturas: Map<String, Lectura>): Boolean =
        pistas.none { it.tipo == "sub" && it.elegida } &&
            video.faltanSubtitulos(opciones(video, pistas, externos, lecturas), suena(pistas), audiosComoPistas(pistas))
}
