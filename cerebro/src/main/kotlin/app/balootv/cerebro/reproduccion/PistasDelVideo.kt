package app.balootv.cerebro.reproduccion

import app.balootv.cerebro.fuentes.AnimeLatino
import app.balootv.cerebro.fuentes.AnimeOriginal
import app.balootv.cerebro.fuentes.AudioAnime
import app.balootv.cerebro.fuentes.AudioCastellano
import app.balootv.cerebro.fuentes.AudioDelAnime
import app.balootv.cerebro.fuentes.AudioLatino
import app.balootv.cerebro.fuentes.AudioOriginal
import app.balootv.cerebro.fuentes.Comprobado
import app.balootv.cerebro.fuentes.ComprobacionesIdioma
import app.balootv.cerebro.fuentes.Idioma
import app.balootv.cerebro.fuentes.QueEspanol
import app.balootv.cerebro.fuentes.ReglasContenido
import app.balootv.cerebro.fuentes.TitulosTmdb
import app.balootv.cerebro.fuentes.Veredicto
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.idioma.IdiomaPista

/** Las filas de subtítulos del reproductor. [otros], los de otro idioma que van plegados al final. */
data class ListaDeSubtitulos(val filas: List<FilaSubtitulo>, val otros: List<FilaSubtitulo>)

/**
 * Todo lo que se decide con las pistas de un vídeo según el idioma en que se ve (Android TV, `PistasAudio.kt`, `EtiquetaPista.kt`,
 * `PistaAnime.kt` y `ComprobarAudio.kt`, d5cc04fe). El móvil y Windows preguntan aquí con lo que saben de lo que suena. Viendo en
 * castellano contestan [EleccionPistas], [EtiquetaPista] y [SubtitulosCastellano], que no han cambiado.
 */
data class PistasDelVideo(
    val idiomas: IdiomasDelVideo,
    val anime: Boolean,
    val audioAnime: AudioDelAnime,
    /** El nombre de la publicación, que decide las pistas que no dicen su idioma. */
    val textoFuente: String?,
    /** Lo que el motor decidió del enlace ([app.balootv.cerebro.fuentes.RegistroIdioma]). Manda sobre su nombre. */
    val idiomaFuente: Idioma?,
    val titulos: TitulosTmdb,
    /** El nombre del fichero que suena. */
    val fichero: String?,
) {
    private val contenido get() = idiomas.contenido
    private val enCastellano get() = contenido == IdiomaContenido.CASTELLANO
    private val enOriginal get() = contenido == IdiomaContenido.VERSION_ORIGINAL
    private val reglas by lazy { ReglasContenido.de(contenido, idiomas.aplicacion) }

    /** Rodada en español, en latino vale cualquier audio español. */
    private val rodadaEnEspanol get() = titulos.idiomaOriginal == "es"
    private val originales by lazy { if (anime) listOf("ja") else IdiomaPista.grupos(titulos.rodada) }

    /** El idioma de las pistas que se quieren entender sin subtítulos. */
    private val delLector get() = if (idiomas.enIngles) "en" else "es"

    // ── Audio ───────────────────────────────────────────────────────────────────────────────────────────────────

    /** El idioma del enlace para poner nombre y puesto a sus pistas. Un anime no se apunta y se lee de su nombre, salvo que alguna pista calle. */
    private fun delEnlace(audios: List<Pista>): Idioma? = when {
        !anime -> idiomaFuente
        audios.any { IdiomaPista.grupo(it.idioma) == null } -> Idioma.DUDOSO
        else -> delNombreEnAnime()
    }

    private fun delNombreEnAnime(): Idioma? = textoFuente?.let(AnimeLatino::enlace)?.let { c ->
        when {
            !enOriginal -> AnimeLatino.idioma(c, TitulosTmdb())
            AnimeOriginal.audio(c) == AudioAnime.SOLO_DOBLAJE -> Idioma.CASTELLANO_SEGURO
            else -> Idioma.JAPONES
        }
    }

    private fun puesto(p: Pista, audios: List<Pista>): Int = when {
        enOriginal -> if (p.esComentario) 0 else AudioOriginal.puesto(p.idioma, p.nombre, originales, delEnlace(audios))
        IdiomaPista.grupo(p.idioma).let { it == null || it == "es" } -> AudioLatino.puesto(p.idioma, p.nombre, textoFuente, delEnlace(audios), rodadaEnEspanol)
        else -> 0
    }

    /** La mejor por idioma y, a igualdad, la de más canales y la primera. Null si no hay ninguna que se sepa que vale. */
    internal fun mejor(audios: List<Pista>): Pista? =
        audios.filter { puesto(it, audios) > 0 }.maxWithOrNull(compareBy({ puesto(it, audios) }, { it.canales ?: 0 }))?.let { m -> if (enOriginal) entreIguales(audios, m) else m }

    /**
     * Entre las que son iguales que [mejor] en idioma, sonido y nombre, la que el fichero marca para ponerse sola o, si no marca ninguna o
     * las marca todas, la primera.
     */
    private fun entreIguales(audios: List<Pista>, mejor: Pista): Pista {
        val iguales = audios.filter {
            !it.esComentario && IdiomaPista.grupo(it.idioma) == IdiomaPista.grupo(mejor.idioma) && it.codec == mejor.codec &&
                it.canales == mejor.canales && it.nombre == mejor.nombre
        }
        return iguales.singleOrNull { it.porDefecto } ?: iguales.firstOrNull() ?: mejor
    }

    /**
     * El audio con el que se empieza. Viendo en castellano, [EleccionPistas.alEmpezar]. En latino, la que se dice latina y si no la que
     * encaje con el enlace. En versión original, la del idioma en que se rodó y, sin ninguna que se sepa, la que el fichero pone por
     * defecto. Un anime suena en japonés salvo en latino con el doblaje pedido. [AudioInicial.castellano] dice si con lo que suena
     * bastan los subtítulos forzados.
     */
    fun alEmpezar(audios: List<Pista>): AudioInicial {
        if (enCastellano) return EleccionPistas.alEmpezar(audios, textoFuente, anime, audioAnime = audioAnime)
        if (anime && !enOriginal) {
            doblajeLatino(audios)?.let { return AudioInicial(it, castellano = true) }
            return AudioInicial(audios.filter(EleccionPistas::esJapones).maxByOrNull { it.canales ?: 0 }, castellano = false)
        }
        val pista = mejor(audios) ?: if (enOriginal) AudioOriginal.porDefecto(audios) else null
        return AudioInicial(pista, castellano = pista != null && bastanForzados(pista, audios))
    }

    /** Si ya se sabe en qué se rodó, que es lo que necesita [laOriginal]. */
    val seSabeLaOriginal: Boolean get() = titulos.rodada != null

    /**
     * Viendo en castellano o en latino, la pista que hay que poner en lugar de la que [suena] si el vídeo no trae ninguna de las que se
     * buscan, porque la que suena puede ser otro doblaje (Android TV, `AudioInicial.laOriginal`, 0bdb199c). Primero el español que se
     * ofrece a falta del que se busca, que en un enlace de versión original viendo en castellano no hay, y luego la del idioma original.
     * Null si vale la que suena, si no la hay, si no se sabe en qué se rodó o si es anime. La que suena se queda si ya es la original o
     * ese español, y también si no dice su idioma, salvo que el enlace sea de versión original.
     */
    fun laOriginal(audios: List<Pista>, suena: Pista?): Pista? {
        if (enOriginal || anime) return null
        val hayDelIdioma = if (enCastellano) EleccionPistas.audio(audios, textoFuente, idiomaFuente) != null else mejor(audios) != null
        if (hayDelIdioma) return null
        if (suena != null) {
            val puedeSerEspanola = IdiomaPista.grupo(suena.idioma).let { it == null || it == "es" }
            if (puedeSerEspanola && idiomaFuente != Idioma.SIN_ESPANOL || reservaDelLatino(suena)) return null
        }
        if (originales.isEmpty()) return null
        fun puesto(p: Pista) = if (p.esComentario) 0 else AudioOriginal.puesto(p.idioma, p.nombre, originales, null)
        // Con el aparato en español ya lo ha puesto el reproductor; con él en otro idioma, no.
        if (suena == null || puesto(suena) == 0) {
            audios.filter {
                !it.esComentario && !AudioOriginal.comenta(it.nombre) &&
                    (reservaDelLatino(it) || enCastellano && idiomaFuente != Idioma.SIN_ESPANOL && IdiomaPista.grupo(it.idioma) == "es")
            }.maxByOrNull { it.canales ?: 0 }?.let { return it }
        }
        // A igualdad, la primera.
        val original = audios.maxWithOrNull(compareBy({ puesto(it) }, { it.canales ?: 0 })) ?: return null
        return original.takeIf { puesto(it) > (suena?.let(::puesto) ?: 0) }
    }

    /** En latino, el español que se ofrece si no hay latino: el castellano o el que no dice cuál es. */
    private fun reservaDelLatino(p: Pista): Boolean = contenido == IdiomaContenido.LATINO &&
        AudioLatino.que(p.idioma, p.nombre).let { it == QueEspanol.CASTELLANO || it == QueEspanol.SIN_DECIR_CUAL }

    private fun doblajeLatino(audios: List<Pista>): Pista? {
        val sinJapones = audios.none { p -> IdiomaPista.grupo(p.idioma).let { it == null || it == "ja" } }
        fun puesto(p: Pista) = if (IdiomaPista.grupo(p.idioma) != "es" || p.esComentario || AudioOriginal.comenta(p.nombre)) 0
        else AnimeLatino.puestoDoblaje(p.idioma, p.nombre, textoFuente, pedido = audioAnime == AudioDelAnime.CASTELLANO, sinJapones = sinJapones)
        return audios.filter { puesto(it) > 0 }.maxByOrNull(::puesto)
    }

    /** Si con [p] sonando bastan los subtítulos forzados, porque ya se entiende. */
    fun bastanForzados(p: Pista, audios: List<Pista>): Boolean = when {
        enCastellano -> AudioCastellano.esCastellano(p.idioma, p.nombre, textoFuente)
        enOriginal -> {
            val suena = IdiomaPista.grupo(p.idioma) ?: originales.firstOrNull().takeIf { promete(delEnlace(audios)) }
            suena == delLector
        }
        else -> puesto(p, audios) > 0
    }

    private fun promete(idioma: Idioma?): Boolean = idioma?.let(reglas::veredicto) == Veredicto.BUENO

    /**
     * Las que salen en la lista de audio. Viendo en castellano, todas. En latino, las que valen y la original. En versión original, la
     * original y las del idioma de la aplicación. Sin nada que reconocer, todas. La que suena ([elegida]) sale siempre.
     */
    fun visibles(audios: List<Pista>, elegida: Pista?): List<Pista> {
        if (enCastellano || audios.size <= 1) return audios
        val grupos = audios.map { IdiomaPista.grupo(it.idioma) }
        fun sinComentarios(puestos: List<Int>) =
            puestos.filterNot { audios[it].esComentario || AudioOriginal.comenta(audios[it].nombre) }.ifEmpty { puestos }
        if (enOriginal) {
            if (originales.isEmpty()) return audios
            val valen = (originales + delLector).distinct().flatMap { g -> sinComentarios(audios.indices.filter { grupos[it] == g }) }.toSet()
            return if (valen.isEmpty()) audios else audios.filterIndexed { i, p -> i in valen || grupos[i] == null || p == elegida }
        }
        fun espanolas(vale: (Pista) -> Boolean) = audios.indices.filter { (grupos[it] == null || grupos[it] == "es") && vale(audios[it]) }
        val espanol = espanolas { puesto(it, audios) > 0 }.ifEmpty {
            // Lo castellano es la reserva: sin latino se tiene que poder poner.
            espanolas(::reservaDelLatino)
        }.toSet()
        val original = if (anime) "ja" else IdiomaPista.grupo(titulos.idiomaOriginal)
        val enSuIdioma = audios.indices.filter { it !in espanol && original != null && grupos[it] == original }
        if (espanol.isEmpty() && enSuIdioma.isEmpty()) return audios
        val laOriginal = sinComentarios(enSuIdioma).toSet()
        return audios.filterIndexed { i, p -> i in espanol || i in laOriginal || grupos[i] == null || p == elegida }
    }

    /**
     * La única que puede ser la que promete el enlace. Si ya hay otra que lo dice, era por ella, y si hay varias que callan no se sabe
     * por cuál era.
     */
    private fun laDelEnlace(audios: List<Pista>): Pista? {
        fun calla(p: Pista) = !p.esComentario && !AudioOriginal.comenta(p.nombre)
        if (enOriginal) {
            if (originales.isEmpty() || audios.any { IdiomaPista.grupo(it.idioma) in originales }) return null
            return audios.filter { IdiomaPista.grupo(it.idioma) == null && calla(it) }.singleOrNull()
        }
        if (audios.any { AudioLatino.que(it.idioma, it.nombre) == QueEspanol.LATINO }) return null
        fun que(q: QueEspanol) = audios.filter { AudioLatino.que(it.idioma, it.nombre) == q && calla(it) }
        return que(QueEspanol.SIN_DECIR_CUAL).ifEmpty { que(QueEspanol.SIN_IDIOMA) }.singleOrNull()
    }

    /**
     * El idioma de una pista en una palabra, o null si no se sabe. Una «spa» que no dice de dónde es nunca se llama «Castellano», y se
     * llama «Latino» solo si lo prometía el enlace y no puede ser otra. No vale viendo en castellano ([EtiquetaPista]).
     */
    internal fun idiomaDe(p: Pista, audios: List<Pista>): String? {
        val enlace = if (p == laDelEnlace(audios)) delEnlace(audios) else Idioma.DUDOSO
        val que = AudioLatino.que(p.idioma, p.nombre)
        val grupo = IdiomaPista.grupo(p.idioma)
        val otro = grupo?.let(FrasesPistas::idioma)?.takeIf { !it.equals(grupo, ignoreCase = true) }
        if (enOriginal) return when {
            grupo == "es" -> when {
                rodadaEnEspanol || que == QueEspanol.SIN_DECIR_CUAL -> FrasesPistas.ESPANOL
                que == QueEspanol.LATINO -> FrasesPistas.LATINO
                else -> FrasesPistas.CASTELLANO
            }
            grupo != null -> otro
            else -> FrasesPistas.VERSION_ORIGINAL.takeIf { AudioOriginal.puesto(p.idioma, p.nombre, originales, enlace) > 0 }
        }
        fun dudosa() = if (!rodadaEnEspanol && AudioLatino.vale(p.idioma, p.nombre, textoFuente, enlace, originalEnEspanol = false)) FrasesPistas.LATINO else FrasesPistas.ESPANOL
        return when (que) {
            QueEspanol.LATINO -> FrasesPistas.LATINO
            QueEspanol.CASTELLANO -> if (rodadaEnEspanol) FrasesPistas.ESPANOL else FrasesPistas.CASTELLANO
            QueEspanol.SIN_DECIR_CUAL -> dudosa()
            QueEspanol.SIN_IDIOMA -> if (AudioLatino.vale(p.idioma, p.nombre, textoFuente, enlace, rodadaEnEspanol)) dudosa() else null
            QueEspanol.NINGUNO -> otro
        }
    }

    /** Los nombres de [visibles] en la lista de audio, sabiendo [todas] las que trae el vídeo. Las que se leerían igual llevan número. */
    fun etiquetas(visibles: List<Pista>, todas: List<Pista>): List<String> {
        if (enCastellano) return EtiquetaPista.audios(visibles, textoFuente, anime && todas.size == 1)
        val veces = mutableMapOf<String, Int>()
        return visibles.map { p ->
            val idioma = idiomaDe(p, todas) ?: japonesDe(p, todas)
            val formato = EtiquetaPista.formato(p)
            val texto = listOfNotNull(idioma ?: p.nombre?.takeIf { it.isNotBlank() } ?: FrasesPistas.sinNombre(todas.indexOf(p) + 1), formato.takeIf { it.isNotEmpty() && idioma != null })
            val etiqueta = texto.joinToString(" · ")
            val n = veces.merge(etiqueta, 1, Int::plus)!!
            when {
                n == 1 -> etiqueta
                idioma == null -> FrasesPistas.nombreNumerado(etiqueta, n)
                else -> FrasesPistas.numerado(idioma, n) + etiqueta.removePrefix(idioma)
            }
        }
    }

    /** En un anime con una sola pista sin idioma ni nombre es el japonés que dice la fuente. */
    private fun japonesDe(p: Pista, todas: List<Pista>): String? =
        FrasesPistas.idioma("ja").takeIf { anime && todas.size == 1 && IdiomaPista.grupo(p.idioma) == null && p.nombre.isNullOrBlank() }

    /**
     * «Latino AC-3» de la que suena, para la línea del enlace. Si no se sabe cuál es y el enlace prometía el idioma que se busca, «Idioma por
     * confirmar», para no afirmarlo. Null deja lo que dice el enlace.
     */
    fun corta(p: Pista, todas: List<Pista>): String? {
        if (enCastellano) return EtiquetaPista.corta(p, textoFuente, anime && todas.size == 1)
        val idioma = idiomaDe(p, todas) ?: japonesDe(p, todas) ?: return FrasesPistas.POR_CONFIRMAR.takeIf { !anime && promete(idiomaFuente) }
        return listOfNotNull(idioma, EtiquetaPista.codec(p)).joinToString(" ")
    }

    // ── Lo que se comprueba ─────────────────────────────────────────────────────────────────────────────────────

    /** Lo que prometía el enlace. Un anime, viendo en versión original, promete el japonés si no dice que solo trae doblaje. */
    private fun prometido(): Veredicto? = when {
        !anime -> idiomaFuente?.let(reglas::veredicto)
        !enOriginal -> null
        else -> if (delNombreEnAnime() == Idioma.JAPONES) Veredicto.BUENO else null
    }

    /**
     * Si el enlace decía traer lo que se busca. Solo entonces hay algo que avisar a quien lo eligió cuando sus pistas dicen que no. En
     * castellano también con uno en duda, porque al oírlo ya se sabe.
     */
    fun prometia(): Boolean = prometido().let { it == Veredicto.BUENO || enCastellano && it == Veredicto.EN_DUDA }

    /** El fichero puede no decir ningún idioma, y en un MKV eso se lee como inglés. */
    private fun sinDeclarar(audios: List<Pista>): Boolean = (fichero ?: textoFuente).orEmpty().trim().endsWith(".mkv", ignoreCase = true) &&
        audios.isNotEmpty() && audios.all { IdiomaPista.grupo(it.idioma) == "en" } && audios.any { it.nombre.isNullOrBlank() }

    /** Si las pistas traen lo que se busca, con la obra y el fichero que son. Null si no se puede saber. No vale en castellano. */
    internal fun veredicto(audios: List<Pista>): Boolean? =
        if (enOriginal) AudioOriginal.veredicto(audios, originales, sinDeclarar(audios))
        else AudioLatino.veredicto(audios.map { it.idioma to it.nombre }, rodadaEnEspanol, sinDeclarar(audios))

    /**
     * Lo que hay que apuntar del enlace por sus pistas ([ComprobacionesIdioma]). Null si no aclaran nada o si no toca mirarlo. Una «spa» a
     * secas no prueba nada. En latino y en versión original, un «no» solo cuenta si el enlace prometía otra cosa.
     */
    fun comprobado(audios: List<Pista>): Comprobado? {
        if (enCastellano) return if (anime) null else ComprobacionesIdioma.de(audios)
        val prometido = prometido()
        if (prometido == null || prometido == Veredicto.FUERA) return null
        val esta = veredicto(audios) ?: return null
        if (!esta && prometido != Veredicto.BUENO) return null
        return when {
            enOriginal -> if (esta) Comprobado.CON_ORIGINAL else Comprobado.SIN_ORIGINAL
            esta -> Comprobado.LATINO
            audios.any { AudioLatino.que(it.idioma, it.nombre) == QueEspanol.CASTELLANO } -> Comprobado.CASTELLANO
            else -> Comprobado.SIN_ESPANOL
        }
    }

    // ── Subtítulos ──────────────────────────────────────────────────────────────────────────────────────────────

    /** Si una pista de subtítulos del vídeo es del idioma que se busca. Solo de esas dice algo su texto. */
    fun esDelIdioma(p: Pista): Boolean = ReglasSubtitulos.de(idiomas).esSubtitulo(p.idioma, p.nombre)

    fun opciones(textos: List<Pista>, externos: List<SubtituloExterno>, lecturas: Map<String, Lectura>): OpcionesSubtitulos =
        SubtitulosPorContenido.opciones(textos, externos, lecturas, idiomas, fichero)

    fun porLeer(opciones: OpcionesSubtitulos, lecturas: Map<String, Lectura>): List<Pista> =
        SubtitulosPorContenido.internasPorLeer(opciones, lecturas, idiomas)

    /** Si lo leído de una pista la quita de la lista, también si la puso la persona. */
    fun seRetira(lectura: Lectura?): Boolean = lectura != null && (lectura.automatica || ReglasSubtitulos.de(idiomas).textoApartado(lectura.variante))

    /** Si [p] es una traducción automática de las que se ofrecen a mano, según lo leído de ella. */
    fun esAutomatica(p: Pista, lectura: Lectura?): Boolean = SubtitulosAMano.automatica(p, lectura, idiomas)

    /** La lista entera. [puesta] y [externoPuesto], lo que se ve ahora. [lecturas], lo leído de las pistas del vídeo. */
    fun lista(
        opciones: OpcionesSubtitulos, textos: List<Pista>, externos: List<SubtituloExterno>, puesta: Pista?, externoPuesto: SubtituloExterno?,
        lecturas: Map<String, Lectura> = emptyMap(),
    ): ListaDeSubtitulos {
        val filas = SubtitulosPorContenido.filas(opciones, idiomas)
        val otros = SubtitulosAMano.de(opciones, textos, externos, idiomas, if (anime) "ja" else titulos.rodada, puesta, externoPuesto, fichero, lecturas)
        return if (SubtitulosAMano.plegados(idiomas)) ListaDeSubtitulos(filas, otros) else ListaDeSubtitulos(filas + otros, emptyList())
    }

    /** Los de fuera que pueden salir en la lista, los que valen y los de otro idioma, para tenerlos a mano antes de saber qué trae el vídeo. */
    fun deFuera(externos: List<SubtituloExterno>): List<SubtituloExterno> =
        lista(opciones(emptyList(), externos, emptyMap()), emptyList(), externos, null, null).let { it.filas + it.otros }.mapNotNull { it.externo }

    /** De [deFuera], los del idioma que se busca. Los demás solo se bajan si se eligen. */
    fun propios(externos: List<SubtituloExterno>): List<SubtituloExterno> =
        SubtitulosPorContenido.filas(opciones(emptyList(), externos, emptyMap()), idiomas).mapNotNull { it.externo }

    /** Lo que dice la lista si no hay completos del idioma que se busca. Null si los hay. */
    fun porQueNoHay(opciones: OpcionesSubtitulos, externos: List<SubtituloExterno>, sinRespuesta: Boolean, tarde: List<SubtituloExterno> = emptyList()): SinSubtitulos? =
        SubtitulosPorContenido.porQueNoHay(opciones, externos, sinRespuesta, idiomas, tarde)

    /**
     * Los de fuera sin leer que aún pueden valer, para tenerlos ya puestos en un reproductor que no deja añadirlos después. No los baja
     * hasta que se eligen.
     */
    fun porSiValen(externos: List<SubtituloExterno>): List<SubtituloExterno> = ReglasSubtitulos.de(idiomas).let { reglas ->
        SubtitulosPorContenido.sinLeer(externos, reglas).take(SubtitulosPorContenido.maximo(reglas))
    }

    /** Si el audio que suena está en otro idioma y no hay subtítulos para seguirlo. En anime no se dice. */
    fun faltanSubtitulos(opciones: OpcionesSubtitulos, suena: Pista?, audios: List<Pista>): Boolean {
        if (anime || suena == null || opciones.hayCompletos) return false
        if (enOriginal) return (IdiomaPista.grupo(suena.idioma) != null || promete(idiomaFuente)) && !bastanForzados(suena, audios)
        return IdiomaPista.grupo(suena.idioma).let { it != null && it != "es" } && !bastanForzados(suena, audios)
    }
}
