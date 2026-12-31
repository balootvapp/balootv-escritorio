package app.balootv.cerebro.fuentes

import app.balootv.cerebro.idioma.IdiomaContenido

/**
 * Lo que se lee en el nombre de un enlace para saber su idioma, una señal por propiedad. Las filas de [TablaIdioma]
 * preguntan por ellas en orden y cada una se calcula solo si alguien la pide, porque hay cientos de
 * enlaces y casi todos se deciden en las primeras filas. Es de un solo uso y de un solo hilo: sin cerrojos.
 */
internal class SenalesEnlace(private val c: Candidato, private val titulos: TitulosTmdb, contenido: IdiomaContenido) {

    private fun <T> alPedirla(calcular: () -> T): Lazy<T> = lazy(LazyThreadSafetyMode.NONE, calcular)

    /** El nombre normalizado, sin las listas de subtítulos y con «español latino» dicho «latino». */
    private val t: String = ClasificadorIdioma.textoDelAudio(c, contenido)

    /** Alguna marca de latino. */
    val latino by alPedirla { ClasificadorIdioma.LATINO.containsMatchIn(t) }

    /** «Castellano», «Cast» o «Esp», las palabras de las publicaciones de España. */
    val castellano by alPedirla { ClasificadorIdioma.CASTELLANO.containsMatchIn(t) }

    /** «Castellano» o «Cast», también detrás de «Dream». */
    val castellanoExplicito by alPedirla { ClasificadorIdioma.CASTELLANO_EXPLICITO.containsMatchIn(t) }

    /** «Spanish», «Español» o «Spa»: español, sin decir de dónde. */
    val spanish by alPedirla { ClasificadorIdioma.ESPANOL.containsMatchIn(t) }

    val palabras by alPedirla { comoPalabras(c.texto) }
    private val titulosEnPalabras by alPedirla { ClasificadorIdioma.titulosDistintos(titulos) }

    /** Lleva el título de España, y no es el mismo que el de México. */
    val tituloDeEspana by alPedirla { titulosEnPalabras.first?.let { ClasificadorIdioma.contiene(palabras, it) } ?: false }

    /** Lleva el título de México, y no es el mismo que el de España. */
    val tituloDeMexico by alPedirla { titulosEnPalabras.second?.let { ClasificadorIdioma.contiene(palabras, it) } ?: false }

    /** Viene de una web o de un grupo de España. */
    val origenEspanol by alPedirla { ClasificadorIdioma.origenEspanol(t) }

    /** La fuente dice qué pistas lleva (🎙) y ninguna es española. */
    val pistasSinEspanol by alPedirla { ClasificadorIdioma.pistasSinEspanol(t) }

    /** Otros idiomas junto a una marca de copia de plataforma. */
    val variosEnPlataforma by alPedirla { ClasificadorIdioma.OTRAS_LENGUAS.containsMatchIn(t) && ClasificadorIdioma.PLATAFORMA.containsMatchIn(t) }

    /** Dos idiomas o más escritos en inglés («English French German»). */
    val listaEnIngles by alPedirla { ClasificadorIdioma.LENGUAS_EN_INGLES.findAll(t).map { it.value }.toSet().size >= 2 }

    /** «Español», «Castilian», «Spain» o «es-ES». */
    val diceEspana by alPedirla { ClasificadorIdioma.ESPANA.containsMatchIn(t) }

    /** «ES» en mayúsculas como código de idioma. */
    val codigoEs by alPedirla { ClasificadorIdioma.diceEs(c, titulos) }

    val dual by alPedirla { ClasificadorIdioma.DUAL.containsMatchIn(t) }

    /** Lleva 🇪🇸 y ninguna otra bandera salvo la del Reino Unido. */
    val soloBanderaEspana by alPedirla { ClasificadorIdioma.soloBanderaEspana(t) }

    /** Esa 🇪🇸 no es solo la de la lista de pistas (🎙). */
    val banderaFueraDePistas by alPedirla { ClasificadorIdioma.banderaFueraDePistas(t) }

    /**
     * Lleva 🇲🇽 en cualquier sitio. Solo se pregunta cuando el latino no ha salido ya en el texto sin subtítulos: ahí la
     * bandera de México es de la lista de subtítulos.
     */
    val subtitulosDeMexico by alPedirla { ClasificadorIdioma.BANDERA_MEXICO in c.normalizado }

    /** Las que solo hacen falta para ver el contenido en español latino. */
    val enLatino by alPedirla { SenalesLatino(c, titulos, t, this) }

    /** Las que solo hacen falta para ver el contenido en versión original. */
    val enOriginal by alPedirla { SenalesOriginal(c, titulos, this) }
}
