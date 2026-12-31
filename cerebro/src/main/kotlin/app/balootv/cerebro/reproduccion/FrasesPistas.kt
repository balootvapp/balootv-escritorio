package app.balootv.cerebro.reproduccion

import app.balootv.cerebro.textos.Frases

/**
 * Lo que dice el reproductor de las pistas de audio y de los subtítulos, según los idiomas del vídeo. Las frases
 * están en [Frases]. Es solo para enseñar y nadie decide leyéndolo.
 */
object FrasesPistas {
    val VER_OTROS: String get() = Frases.reproductor.verOtrosIdiomas
    val OCULTAR_OTROS: String get() = Frases.reproductor.ocultarOtrosIdiomas
    val POR_CONFIRMAR: String get() = Frases.pistas.idiomaPorConfirmar
    val VERSION_ORIGINAL: String get() = Frases.pistas.versionOriginal
    val ESPANOL: String get() = Frases.pistas.espanol
    val LATINO: String get() = Frases.pistas.latino
    val CASTELLANO: String get() = Frases.pistas.castellano
    val AUTOMATICA: String get() = Frases.pistas.traduccionAutomatica

    /** «Español», «Español 2»… El primero va sin número. */
    fun numerado(nombre: String, n: Int): String = Frases.pistas.numerado(nombre, n)

    /** Una pista sin idioma conocido, que va con el nombre que le da el fichero. */
    fun nombreNumerado(nombre: String, n: Int): String = Frases.pistas.nombreNumerado(nombre, n)

    fun sinNombre(puesto: Int): String = Frases.pistas.sinNombre(puesto)

    /** «Coreano», de un grupo de [app.balootv.cerebro.idioma.IdiomaPista]. */
    fun idioma(grupo: String): String = Frases.formatos.idioma(grupo)

    fun forzados(idiomas: IdiomasDelVideo): String = Frases.pistas.forzadosEn(subtitulosEn(idiomas))

    /** El aviso que sale una vez cuando el audio está en otro idioma y no hay con qué seguirlo. */
    fun faltanSubtitulos(idiomas: IdiomasDelVideo): String = Frases.pistas.noHaySubtitulosEn(subtitulosEn(idiomas))

    /** Lo mismo cuando sí hay forzados. */
    fun sinCompletos(idiomas: IdiomasDelVideo): String = Frases.pistas.noHaySubtitulosCompletosEn(subtitulosEn(idiomas))

    /** Debajo de «Ver en versión original», con qué subtítulos se vería. */
    fun conSubtitulos(idiomas: IdiomasDelVideo): String = Frases.pistas.originalConSubtitulos(null, subtitulosEn(idiomas))

    /** Lo que dice la lista cuando no hay ninguno que ofrecer. */
    fun listaVacia(idiomas: IdiomasDelVideo): String =
        Frases.pistas.enlaceSinSubtitulosEn(subtitulosEn(idiomas))

    private fun subtitulosEn(idiomas: IdiomasDelVideo) = Frases.pistas.subtitulosEn(idiomas.contenido, idiomas.aplicacion)
}
