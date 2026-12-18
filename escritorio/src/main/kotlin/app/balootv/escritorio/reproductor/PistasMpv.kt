package app.balootv.escritorio.reproductor

import app.balootv.cerebro.fuentes.AudioDelAnime
import app.balootv.cerebro.reproduccion.EleccionPistas
import app.balootv.cerebro.reproduccion.EtiquetaPista
import app.balootv.cerebro.reproduccion.Lectura
import app.balootv.cerebro.reproduccion.ListaSubtitulos
import app.balootv.cerebro.reproduccion.OpcionesSubtitulos
import app.balootv.cerebro.reproduccion.Pista
import app.balootv.cerebro.reproduccion.SubtituloExterno
import app.balootv.cerebro.reproduccion.Subtitulos
import app.balootv.cerebro.reproduccion.SubtitulosCastellano

/**
 * Una opción del panel «Audio y subtítulos». [id] es el de mpv; null en «Sin subtítulos». [apartada]: traducción
 * automática, al final y separada. [origen]: de dónde sale un subtítulo, en una palabra («Vídeo», «OpenSubtitles»).
 */
data class Opcion(val id: Int?, val texto: String, val elegida: Boolean, val apartada: Boolean = false, val origen: String? = null)

/**
 * Lo que se pone al empezar: el id de mpv del audio y de los subtítulos (null: sin subtítulos). [externo]: el id del
 * descargado que hay que poner ([app.balootv.cerebro.reproduccion.SubtituloExterno.id]), si aún no está en mpv.
 */
data class Puesta(val audio: Int?, val subtitulos: Int?, val externo: String? = null)

/**
 * Las reglas del `:cerebro` (castellano primero) sobre las pistas que cuenta mpv: pasar sus pistas a [Pista], elegir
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
    )

    private fun audios(pistas: List<PistaMpv>) = pistas.filter { it.tipo == "audio" }

    /** Las pistas de audio como las entiende `:cerebro` (para apuntar qué idioma trae de verdad el enlace). */
    fun audiosComoPistas(pistas: List<PistaMpv>): List<Pista> = audios(pistas).map(::pista)
    private fun internos(pistas: List<PistaMpv>) = pistas.filter { it.tipo == "sub" && !esExterno(it) }
    private fun esExterno(p: PistaMpv) = p.externa && p.titulo?.startsWith(TITULO_EXTERNO) == true

    /** El descargado [id] ya añadido a mpv, si está. */
    fun externo(pistas: List<PistaMpv>, id: String): PistaMpv? =
        pistas.firstOrNull { it.tipo == "sub" && esExterno(it) && it.titulo == tituloExterno(id) }

    /** Los descargados que van al vídeo, en el orden de la lista: los castellanos y, apartados, los automáticos. */
    fun paraAnadir(externos: List<SubtituloExterno>): List<SubtituloExterno> =
        SubtitulosCastellano.opciones(emptyList(), externos).let { o ->
            listOfNotNull(o.completoExterno) + o.otrosExternos + o.apartados.mapNotNull { it.externo }
        }

    /** [lecturas]: lo leído de las pistas de texto del vídeo mientras suenan ([app.balootv.cerebro.reproduccion.LecturaEnVivo]). */
    fun opciones(pistas: List<PistaMpv>, externos: List<SubtituloExterno>, lecturas: Map<String, Lectura> = emptyMap()): OpcionesSubtitulos =
        SubtitulosCastellano.opciones(internos(pistas).map(::pista), externos, lecturas)

    /** La pista de subtítulos del vídeo que suena ahora (la que se lee en vivo); null si no hay o es un descargado. */
    fun internaQueSuena(pistas: List<PistaMpv>): Pista? = internos(pistas).firstOrNull { it.elegida }?.let(::pista)

    /** La pista del vídeo que se está leyendo sin enseñarla (la segunda de mpv), si hay. */
    fun internaQueSeLee(pistas: List<PistaMpv>): Pista? = internos(pistas).firstOrNull { it.leyendo }?.let(::pista)

    /**
     * La pista que toca leer sin enseñarla: la primera de [SubtitulosCastellano.porLeer] que no sea la que
     * suena (esa ya se lee en pantalla); null si no queda ninguna.
     */
    fun aLeer(pistas: List<PistaMpv>, lecturas: Map<String, Lectura>): Int? {
        val suena = internaQueSuena(pistas)
        return SubtitulosCastellano.porLeer(internos(pistas).map(::pista), lecturas).firstOrNull { it != suena }?.indice
    }

    /**
     * Qué poner al empezar: audio en castellano (aunque mpv lo marque «und», lo dice el nombre o el [textoFuente]); con
     * él, forzados; sin él, subtítulos completos en castellano (los del vídeo y, si no, los de OpenSubtitles).
     */
    fun alEmpezar(
        pistas: List<PistaMpv>,
        textoFuente: String?,
        externos: List<SubtituloExterno>,
        anime: Boolean = false,
        audioAnime: AudioDelAnime = AudioDelAnime.JAPONES,
    ): Puesta {
        val inicial = EleccionPistas.alEmpezar(audios(pistas).map(::pista), textoFuente, anime, audioAnime = audioAnime)
        return subtitulos(pistas, externos, inicial.castellano, emptyMap()).copy(audio = inicial.pista?.indice)
    }

    /**
     * Solo los subtítulos que se ponen solos (al empezar, o de nuevo si lo puesto resulta latino o automático al
     * leerlo): [audioCastellano] decide forzados o completos.
     */
    fun subtitulos(pistas: List<PistaMpv>, externos: List<SubtituloExterno>, audioCastellano: Boolean, lecturas: Map<String, Lectura>): Puesta {
        val opciones = opciones(pistas, externos, lecturas)
        return when (EleccionPistas.subtitulos(audioCastellano, opciones)) {
            Subtitulos.NINGUNO -> Puesta(null, null)
            Subtitulos.FORZADOS -> Puesta(null, opciones.forzados?.indice)
            Subtitulos.CASTELLANO_INTERNO -> Puesta(null, opciones.completoInterno?.indice)
            Subtitulos.CASTELLANO_EXTERNO -> {
                val e = opciones.completoExterno!!
                Puesta(null, externo(pistas, e.id)?.id, externo = e.id)
            }
        }
    }

    /**
     * [anime]: con una sola pista sin idioma, es el japonés de la fuente (no «Pista 1»). Las pistas que se leerían igual
     * se distinguen por el nombre que da el vídeo o, si no, por un número ([EtiquetaPista.audios]).
     */
    fun opcionesAudio(pistas: List<PistaMpv>, textoFuente: String?, anime: Boolean = false): List<Opcion> {
        val audios = audios(pistas)
        val etiquetas = EtiquetaPista.audios(audios.map(::pista), textoFuente, anime && audios.size == 1)
        return audios.mapIndexed { i, p -> Opcion(p.id, etiquetas[i], p.elegida) }
    }

    /**
     * «Sin subtítulos» y la lista común ([ListaSubtitulos]): forzados, castellano del vídeo, descargados en castellano
     * y, apartado al final, lo automático; lo latino no sale. Un descargado sale cuando ya está en mpv.
     */
    fun opcionesSubtitulos(pistas: List<PistaMpv>, externos: List<SubtituloExterno>, lecturas: Map<String, Lectura> = emptyMap()): List<Opcion> {
        val o = opciones(pistas, externos, lecturas)
        val elegida = pistas.firstOrNull { it.tipo == "sub" && it.elegida }?.id
        return buildList {
            add(Opcion(null, "Sin subtítulos", elegida == null))
            ListaSubtitulos.filas(o).forEach { f ->
                val id = f.pista?.indice ?: f.externo?.let { externo(pistas, it.id)?.id } ?: return@forEach
                add(Opcion(id, f.texto, elegida == id, f.apartada, f.origen))
            }
        }
    }

    /** «Castellano AC-3» del audio que suena, para la línea de la fuente. */
    fun audioQueSuena(pistas: List<PistaMpv>, textoFuente: String?, anime: Boolean = false): String? =
        audios(pistas).firstOrNull { it.elegida }?.let { EtiquetaPista.corta(pista(it), textoFuente, anime && audios(pistas).size == 1) }
}
