package app.balootv.cerebro.reproduccion

import app.balootv.cerebro.fuentes.AudioLatino
import app.balootv.cerebro.fuentes.QueEspanol
import app.balootv.cerebro.idioma.IdiomaAplicacion
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.idioma.IdiomaPista
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** Una pista elegida a mano, con lo que hace falta para reconocerla en otro episodio. [clave], la de [SubtitulosCastellano.clave]. */
@Serializable
data class PistaRecordada(val idioma: String? = null, val nombre: String? = null, val clave: String? = null, val forzada: Boolean = false) {
    companion object {
        fun de(p: Pista) = PistaRecordada(p.idioma, p.nombre, SubtitulosCastellano.clave(p), SubtitulosCastellano.esForzada(p))
    }
}

/** Los subtítulos elegidos a mano. */
@Serializable
sealed interface SubtitulosRecordados {
    /** «Sin subtítulos». */
    @Serializable
    @SerialName("ninguno")
    data object Ninguno : SubtitulosRecordados

    @Serializable
    @SerialName("video")
    data class DelVideo(val pista: PistaRecordada) : SubtitulosRecordados

    /**
     * Unos de fuera. Su dirección no se guarda, que puede llevar una clave. El [id] cambia en cada episodio y solo sirve para el mismo
     * vídeo; en los demás se reconocen por su [idioma], su [fuente], qué español son ([variante]) y si son para sordos.
     */
    @Serializable
    @SerialName("fuera")
    data class DeFuera(
        val fuente: String?, val id: String? = null, val idioma: String, val variante: Variante = Variante.NO_SE_SABE, val paraSordos: Boolean = false,
    ) : SubtitulosRecordados {
        /** Alguna fuente pone la dirección como identificador, y las direcciones no se guardan. */
        fun sinDirecciones() = copy(fuente = fuente?.takeIf { "://" !in it }, id = id?.takeIf { "://" !in it })
    }
}

/** Lo elegido a mano en una serie o en una película. Lo que no se ha tocado es null y lo deciden las reglas de siempre. */
@Serializable
data class PistasRecordadas(val audio: PistaRecordada? = null, val subtitulos: SubtitulosRecordados? = null)

/** Encontrar en un vídeo la pista que se eligió en otro (Android TV, `PlayerRuntimeControllerTracks.kt`). */
object EmparejarPista {

    /**
     * La de [pistas] que corresponde a [r]. Primero la misma, por su sitio en el fichero y su nombre; después una que se llame igual y,
     * si no, una del mismo idioma, mejor de la misma región. Unos forzados solo se cambian por otros forzados. Null si no hay ninguna.
     */
    fun de(pistas: List<Pista>, r: PistaRecordada): Pista? {
        val nombre = r.nombre.limpio()
        val idioma = codigo(r.idioma)
        fun suIdioma(p: Pista) = idioma == null || codigo(p.idioma) == idioma
        fun loContiene(p: Pista) = nombre != null && p.nombre.limpio()?.contains(nombre) == true

        pistas.firstOrNull { SubtitulosCastellano.clave(it) == r.clave && suIdioma(it) && (nombre == null || loContiene(it)) }?.let { return it }
        pistas.firstOrNull { nombre != null && it.nombre.limpio() == nombre && suIdioma(it) }?.let { return it }
        pistas.firstOrNull { loContiene(it) && suIdioma(it) }?.let { return it }

        if (idioma == null) return null
        val valen = pistas.filter { p ->
            val suyo = codigo(p.idioma)
            (suyo == idioma || suyo?.startsWith("$idioma-") == true) && (!r.forzada || SubtitulosCastellano.esForzada(p))
        }
        val region = region(r.idioma, r.nombre)
        return valen.firstOrNull { region(it.idioma, it.nombre) == region && !it.esComentario }
            ?: valen.firstOrNull { !it.esComentario } ?: valen.firstOrNull()
    }

    private fun String?.limpio(): String? = this?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }

    /** «spa» y «es» son lo mismo; «es-419» es más concreto que «es». Null si no dice idioma. */
    private fun codigo(idioma: String?): String? {
        val grupo = IdiomaPista.grupo(idioma) ?: return null
        val resto = idioma!!.trim().lowercase().replace('_', '-').substringAfter('-', "")
        return if (resto.isEmpty()) grupo else "$grupo-$resto"
    }

    /** De qué región es una pista de un idioma que distingue entre varias, por su código y su nombre. */
    private fun region(idioma: String?, nombre: String?): String? = when (val grupo = IdiomaPista.grupo(idioma)) {
        "es" -> AudioLatino.que(idioma, nombre).name
        "pt" -> if (BRASIL.containsMatchIn("$idioma $nombre".lowercase())) "pt-br" else "pt"
        else -> grupo
    }

    private val BRASIL = Regex("""pt[-_]br|\bpob\b|bra[sz]il|\bbr\b""")
}

/** Lo que se está viendo: el [titulo] entero (la serie, no el episodio), este [video] y los idiomas con que se abrió. */
data class LoQueSeVe(val titulo: String, val video: String, val idiomas: IdiomasDelVideo) {
    companion object {
        fun de(tmdbId: Int, serie: Boolean, video: String, idiomas: IdiomasDelVideo) =
            LoQueSeVe("$tmdbId:${if (serie) "serie" else "peli"}", video, idiomas)
    }
}

/**
 * El audio y los subtítulos elegidos a mano se quedan puestos en toda la serie, como en Android TV. Manda sobre las reglas de cada idioma
 * y sobre la de la pista original, y si un episodio no trae lo elegido, deciden ellas. Uno por reproductor. Sin [almacen] no recuerda
 * nada (en las pruebas).
 *
 * Los subtítulos de otro idioma y los de traducción automática, que se ofrecen plegados, no se guardan: valen para ese vídeo, también al
 * cambiarle el enlace.
 */
class EleccionAMano(private val almacen: AlmacenPistas?) {

    private var soloDeEsteVideo: Pair<String, SubtitulosRecordados>? = null

    fun audio(v: LoQueSeVe, p: Pista) {
        almacen?.cambiar(v.titulo, v.idiomas.contenido) { it.copy(audio = PistaRecordada.de(p)) }
    }

    fun sinSubtitulos(v: LoQueSeVe) = subtitulos(v, false, SubtitulosRecordados.Ninguno)

    /** [automatica]: se sabe que es una traducción automática ([PistasDelVideo.esAutomatica]). */
    fun subtitulos(v: LoQueSeVe, p: Pista, automatica: Boolean = false) {
        subtitulos(v, automatica || deOtroIdioma(p.idioma, v.idiomas), SubtitulosRecordados.DelVideo(PistaRecordada.de(p)))
        pistaAutomatica = v.video.takeIf { automatica }
    }

    fun subtitulos(v: LoQueSeVe, e: SubtituloExterno) = subtitulos(v, SubtitulosAMano.automatico(e, v.idiomas) || deOtroIdioma(e.idioma, v.idiomas), deFuera(e))

    /** El vídeo en que se ha elegido a mano una pista sabiendo que es una traducción automática. */
    private var pistaAutomatica: String? = null

    /** Si es así en este, para no quitarla al volver a leerla. */
    fun quiereLaAutomatica(v: LoQueSeVe): Boolean = pistaAutomatica == v.video

    private fun deFuera(e: SubtituloExterno) =
        SubtitulosRecordados.DeFuera(e.fuente, e.id, e.idioma, SubtitulosPorContenido.variante(e), SubtitulosPorContenido.paraSordos(e))

    private fun subtitulos(v: LoQueSeVe, deEste: Boolean, s: SubtitulosRecordados) {
        pistaAutomatica = null
        if (almacen == null) return
        val guardado = if (s is SubtitulosRecordados.DeFuera) s.sinDirecciones() else s
        // Lo que no se puede guardar entero vale así mientras se ve este vídeo.
        soloDeEsteVideo = if (deEste || guardado != s) v.video to s else null
        if (!deEste) almacen.cambiar(v.titulo, v.idiomas.contenido) { it.copy(subtitulos = guardado) }
    }

    private fun deOtroIdioma(idioma: String?, idiomas: IdiomasDelVideo) =
        SubtitulosAMano.plegados(idiomas) && IdiomaPista.grupo(idioma) != null && !ReglasSubtitulos.de(idiomas).esDelIdioma(idioma)

    /**
     * El audio elegido en esta serie, si el vídeo lo trae. Null: el de las reglas. El castellano no se cambia nunca por el latino, ni al
     * revés, aunque sea el único español que haya. Android TV sí lo cambia si no hay otro.
     */
    fun audioRecordado(v: LoQueSeVe, audios: List<Pista>): Pista? {
        val r = almacen?.de(v.titulo, v.idiomas.contenido)?.audio ?: return null
        val elContrario = when (AudioLatino.que(r.idioma, r.nombre)) {
            QueEspanol.CASTELLANO -> QueEspanol.LATINO
            QueEspanol.LATINO -> QueEspanol.CASTELLANO
            // Si la elegida no decía cuál era, se tiene por la del idioma en que se ve.
            else -> if (enLatino(v.idiomas)) QueEspanol.CASTELLANO else QueEspanol.LATINO
        }
        return EmparejarPista.de(audios.filter { AudioLatino.que(it.idioma, it.nombre) != elContrario }, r)
    }

    private fun enLatino(i: IdiomasDelVideo) = i.contenido == IdiomaContenido.LATINO ||
        i.contenido == IdiomaContenido.VERSION_ORIGINAL && i.aplicacion == IdiomaAplicacion.LATINO

    /** Con qué subtítulos se empieza. */
    sealed interface Subtitulos {
        /** Nada elegido, o este vídeo no lo trae: deciden las reglas. */
        data object SegunLasReglas : Subtitulos
        data object Ninguno : Subtitulos
        data class DelVideo(val pista: Pista) : Subtitulos
        data class DeFuera(val externo: SubtituloExterno) : Subtitulos
    }

    /**
     * Los subtítulos elegidos en esta serie, entre los que trae el vídeo ([textos]) y los de fuera ([externos]). Si eran del vídeo, del
     * idioma que se busca, y este episodio no los trae, los mejores de fuera.
     */
    fun subtitulosRecordados(
        v: LoQueSeVe, video: PistasDelVideo, textos: List<Pista>, externos: List<SubtituloExterno>, opciones: OpcionesSubtitulos,
    ): Subtitulos {
        val s = soloDeEsteVideo?.takeIf { it.first == v.video }?.second ?: almacen?.de(v.titulo, v.idiomas.contenido)?.subtitulos
        return when (s) {
            null -> Subtitulos.SegunLasReglas
            SubtitulosRecordados.Ninguno -> Subtitulos.Ninguno
            is SubtitulosRecordados.DelVideo -> {
                val buscados = ReglasSubtitulos.de(v.idiomas).esDelIdioma(s.pista.idioma)
                // Buscando castellano no se cambia por unos latinos: ni se ofrecen ni saldrían marcados en la lista.
                val igual = EmparejarPista.de(if (buscados) textos.filter(video::esDelIdioma) else textos, s.pista)
                val fuera = opciones.completoExterno.takeIf { buscados && !s.pista.forzada }
                when {
                    igual != null -> Subtitulos.DelVideo(igual)
                    fuera != null -> Subtitulos.DeFuera(fuera)
                    else -> Subtitulos.SegunLasReglas
                }
            }
            is SubtitulosRecordados.DeFuera -> {
                val igual = externos.firstOrNull { it.id == s.id && it.fuente == s.fuente }
                    ?: parecido(s, video.lista(opciones, textos, externos, null, null).filas.mapNotNull { it.externo })
                igual?.let { Subtitulos.DeFuera(it) } ?: Subtitulos.SegunLasReglas
            }
        }
    }

    /**
     * De los que se [ofrecen], del mejor al peor, el que más se parece a los elegidos en otro episodio. Tiene que ser de su idioma, y el
     * castellano no se cambia por el latino ni al revés. Antes los de su fuente y, si no trae, los de otra, como en Samsung.
     */
    private fun parecido(s: SubtitulosRecordados.DeFuera, ofrecen: List<SubtituloExterno>): SubtituloExterno? {
        val contraria = when (s.variante) {
            Variante.CASTELLANO -> Variante.LATINO
            Variante.LATINO -> Variante.CASTELLANO
            Variante.NO_SE_SABE -> null
        }
        return ofrecen.filter { mismoIdioma(it.idioma, s.idioma) && (contraria == null || SubtitulosPorContenido.variante(it) != contraria) }
            .minWithOrNull(compareBy({ it.fuente != s.fuente }, { SubtitulosPorContenido.paraSordos(it) != s.paraSordos }))
    }

    private fun mismoIdioma(a: String, b: String): Boolean =
        if (SubtitulosPorContenido.esEspanol(a)) SubtitulosPorContenido.esEspanol(b)
        else a.equals(b, ignoreCase = true) || IdiomaPista.grupo(a).let { it != null && it == IdiomaPista.grupo(b) }
}

/**
 * Guarda en un fichero de [carpeta] lo elegido a mano en cada título, aparte para cada idioma del contenido. El móvil la pone en sus
 * datos y Windows en `%APPDATA%`. Se quedan los [MAXIMO] últimos.
 */
class AlmacenPistas(private val carpeta: File) {

    private val fichero = File(carpeta, "pistas-recordadas.json")
    private val json = Json { ignoreUnknownKeys = true }

    /** Lo último que se ha tocado, al final. */
    private val todas: LinkedHashMap<String, PistasRecordadas> by lazy {
        runCatching { json.decodeFromString<Map<String, PistasRecordadas>>(fichero.readText()) }.getOrNull().orEmpty().let { LinkedHashMap(it) }
    }

    private fun clave(titulo: String, contenido: IdiomaContenido) = "$titulo:${contenido.name}"

    @Synchronized
    fun de(titulo: String, contenido: IdiomaContenido): PistasRecordadas? = todas[clave(titulo, contenido)]

    @Synchronized
    fun cambiar(titulo: String, contenido: IdiomaContenido, como: (PistasRecordadas) -> PistasRecordadas) {
        val clave = clave(titulo, contenido)
        val antes = todas.remove(clave) ?: PistasRecordadas()
        todas[clave] = como(antes)
        while (todas.size > MAXIMO) todas.remove(todas.keys.first())
        runCatching {
            carpeta.mkdirs()
            fichero.writeText(json.encodeToString<Map<String, PistasRecordadas>>(todas))
        }
    }

    private companion object {
        const val MAXIMO = 500
    }
}
