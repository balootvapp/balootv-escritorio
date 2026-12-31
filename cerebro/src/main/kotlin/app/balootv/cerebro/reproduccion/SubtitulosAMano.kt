package app.balootv.cerebro.reproduccion

import app.balootv.cerebro.idioma.IdiomaAplicacion
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.idioma.IdiomaPista

/**
 * Los subtítulos que solo se ponen a mano (Android TV, `FilasSubtitulos.kt`, c581f062). Se ofrecen si no hay completos del idioma que se
 * busca. Viendo en castellano o en latino son los de traducción automática a ese idioma, que lo dicen, los ingleses y después los del
 * idioma original, y van plegados tras «Ver otros idiomas». En versión original van a la vista. Nunca se ponen solos, no pasan al
 * episodio siguiente ni se guardan.
 */
internal object SubtitulosAMano {

    /** Un idioma de los que se ofrecen: cómo se llama y qué pistas y subtítulos de fuera son suyos. */
    private class Otro(
        val nombre: String,
        val esDelIdioma: (String?) -> Boolean,
        val delVideo: (Pista) -> Boolean,
        val deFuera: (SubtituloExterno) -> Boolean = { true },
    )

    fun plegados(idiomas: IdiomasDelVideo): Boolean = idiomas.contenido != IdiomaContenido.VERSION_ORIGINAL

    /**
     * [rodada]: los idiomas en que se rodó, si se saben. [puesta] y [externoPuesto]: la pista del vídeo o el de fuera que se ve ahora. Si
     * ya hay completos de los suyos solo sale el que esté puesto. En versión original sale además, la primera, la pista del vídeo que se
     * vea y no esté en otra fila, porque lo que hay en pantalla tiene que salir marcado.
     */
    fun de(
        opciones: OpcionesSubtitulos,
        internas: List<Pista>,
        externos: List<SubtituloExterno>,
        idiomas: IdiomasDelVideo,
        rodada: String?,
        puesta: Pista?,
        externoPuesto: SubtituloExterno?,
        fichero: String?,
        lecturas: Map<String, Lectura> = emptyMap(),
    ): List<FilaSubtitulo> {
        if (plegados(idiomas)) {
            val todos = filas(internas, externos, listOf(automaticos(idiomas, lecturas)) + otros(idiomas, rodada))
            return if (!opciones.hayCompletos) todos
            else todos.filter { it.pista != null && it.pista == puesta || it.externo != null && it.externo.url == externoPuesto?.url }
        }
        val otros = if (opciones.hayCompletos) emptyList() else filas(internas, externos, otros(idiomas, rodada))
        if (puesta == null || puesta == opciones.forzados || puesta == opciones.completoInterno || puesta in opciones.otrosInternos || otros.any { it.pista == puesta }) return otros
        return listOf(FilaSubtitulo(pista = puesta, texto = nombreDe(puesta, internas, fichero), origen = ListaSubtitulos.VIDEO)) + otros
    }

    private fun filas(internas: List<Pista>, externos: List<SubtituloExterno>, otros: List<Otro>): List<FilaSubtitulo> {
        val veces = mutableMapOf<String, Int>()
        return otros.flatMap { otro ->
            fun texto() = FrasesPistas.numerado(otro.nombre, veces.merge(otro.nombre, 1, Int::plus)!!)
            val delVideo = internas.filter { !ReglasSubtitulos.Ingles.forzada(it) && !it.esComentario && otro.delVideo(it) }
            // Se enseñan pocos: antes los hechos para la copia que suena.
            val deFuera = externos.filter { otro.esDelIdioma(it.idioma) && !esForzadoDeFuera(it) && otro.deFuera(it) }
                .distinctBy { it.url }.sortedBy { !it.casaCopia }.take(ListaSubtitulos.MAX_DESCARGADOS)
            delVideo.map { FilaSubtitulo(pista = it, texto = texto(), origen = ListaSubtitulos.VIDEO) } +
                deFuera.map { FilaSubtitulo(externo = it, texto = texto(), origen = ListaSubtitulos.origen(it)) }
        }
    }

    /** Si de unos del idioma que se busca se sabe que son una traducción automática. Viendo en castellano, las latinas no cuentan. */
    fun automatico(s: SubtituloExterno, idiomas: IdiomasDelVideo): Boolean = plegados(idiomas) && SubtitulosPorContenido.esEspanol(s.idioma) &&
        s.automatica && !(idiomas.contenido == IdiomaContenido.CASTELLANO && s.latino)

    /** Lo mismo de una pista del vídeo, según lo leído de ella. */
    fun automatica(p: Pista, lectura: Lectura?, idiomas: IdiomasDelVideo): Boolean = plegados(idiomas) && lectura?.automatica == true &&
        ReglasSubtitulos.de(idiomas).let { it.esSubtitulo(p.idioma, p.nombre) && !it.textoApartado(lectura.variante) }

    private fun automaticos(idiomas: IdiomasDelVideo, lecturas: Map<String, Lectura>) = Otro(
        FrasesPistas.AUTOMATICA, SubtitulosPorContenido::esEspanol,
        { !SubtitulosCastellano.esForzada(it) && !ReglasSubtitulos.Ingles.noEsElDialogo(it.nombre) && automatica(it, lecturas[SubtitulosCastellano.clave(it)], idiomas) },
        { automatico(it, idiomas) && it.lectura?.completa != false },
    )

    private fun otros(idiomas: IdiomasDelVideo, rodada: String?): List<Otro> {
        val ingles = ReglasSubtitulos.Ingles
        val nombreIngles = FrasesPistas.idioma("en")
        if (plegados(idiomas)) {
            // De otro idioma, lo que se sabe que es traducción automática no se ofrece.
            fun otro(nombre: String, suyo: (String?) -> Boolean) =
                Otro(nombre, suyo, { suyo(it.idioma) && !ingles.noEsElDialogo(it.nombre) }, { !SubtitulosPorContenido.automaticaSinLeer(it) })
            return listOf(otro(nombreIngles, ingles::esDelIdioma)) +
                IdiomaPista.grupos(rodada).filter { it != "es" && it != "en" }.map { g -> otro(FrasesPistas.idioma(g)) { IdiomaPista.grupo(it) == g } }
        }
        val losIngleses = Otro(nombreIngles, ingles::esDelIdioma, { ingles.esSubtitulo(it.idioma, it.nombre) })
        return when (idiomas.aplicacion) {
            // De los de fuera sin leer solo se ofrecen los que se dicen latinos.
            IdiomaAplicacion.CASTELLANO -> listOf(
                Otro(
                    FrasesPistas.LATINO, SubtitulosPorContenido::esEspanol,
                    { SubtitulosPorContenido.esEspanol(it.idioma) && !SubtitulosCastellano.esCastellano(it.idioma, it.nombre) },
                    { !SubtitulosCastellano.esCastellano(it.idioma, listOfNotNull(it.fuente, it.id, it.publicacion).joinToString(" ")) },
                ),
                losIngleses,
            )
            IdiomaAplicacion.LATINO -> listOf(losIngleses)
            IdiomaAplicacion.INGLES -> emptyList()
        }
    }

    /** Unos de fuera que son forzados, por su id, su dirección o su fuente. */
    fun esForzadoDeFuera(s: SubtituloExterno): Boolean =
        listOf(s.id, s.url, s.fuente.orEmpty()).any { it.contains("forced", ignoreCase = true) }

    private fun nombreDe(p: Pista, internas: List<Pista>, fichero: String?): String {
        val reglas = ReglasSubtitulos.Espanol.DE_ESPANA
        if (reglas.esSubtitulo(p.idioma, p.nombre)) return reglas.nombre(SubtitulosPorContenido.variante(p, null, fichero, internas, reglas))
        return IdiomaPista.grupo(p.idioma)?.let(FrasesPistas::idioma) ?: p.nombre?.takeIf { it.isNotBlank() } ?: FrasesPistas.POR_CONFIRMAR
    }

    /**
     * Si unos de fuera en [idioma] pueden acabar ofreciéndose a mano, para no tirarlos al recibirlos. Viendo en castellano o en latino
     * valen los de cualquiera, porque entonces aún no siempre se sabe en qué se rodó.
     */
    fun sirve(idioma: String?, idiomas: IdiomasDelVideo): Boolean =
        if (plegados(idiomas)) IdiomaPista.grupo(idioma) != null && !SubtitulosPorContenido.esEspanol(idioma)
        else otros(idiomas, null).any { it.esDelIdioma(idioma) }
}

/**
 * Cuándo decir que no hay subtítulos del idioma que se busca. A los [ESPERA_MS] de sonar en otro idioma sin ellos y una sola vez por
 * título, aunque se cambie de enlace.
 */
class AvisoSinSubtitulos {
    private var dicho: String? = null
    private var enCurso: String? = null
    private var desde = 0L

    /** Se llama cada poco mientras suena. True una vez, cuando toca decirlo. [clave]: la del título o el episodio. */
    fun mirar(clave: String, faltan: Boolean, ahoraMs: Long): Boolean {
        if (!faltan || dicho == clave) {
            enCurso = null
            return false
        }
        if (enCurso != clave) {
            enCurso = clave
            desde = ahoraMs
            return false
        }
        if (ahoraMs - desde < ESPERA_MS) return false
        dicho = clave
        return true
    }

    companion object {
        const val ESPERA_MS = 4_000L
    }
}
