package app.balootv.cerebro.fuentes

import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.idioma.IdiomaContenido.CASTELLANO
import app.balootv.cerebro.idioma.IdiomaContenido.LATINO
import app.balootv.cerebro.idioma.IdiomaContenido.VERSION_ORIGINAL

/**
 * Las reglas del idioma, en una tabla con una columna por idioma del contenido. Se baja en orden y manda la primera fila
 * cuya señal está en el enlace y que tiene casilla en esa columna; sin casilla, sigue en la de abajo. Los números son los
 * de la tabla medida con enlaces reales. Dos juntos («6-7») son varias
 * reglas que el castellano no distingue; las del latino van justo detrás, cada una con el suyo.
 *
 * En latino, [Idioma.LATINO] es lo que se busca, [Idioma.CASTELLANO_SEGURO] la reserva, [Idioma.DUDOSO] en duda y
 * [Idioma.SIN_ESPANOL] fuera (`ReglasLatino`). Solo es bueno lo que una regla asegura.
 *
 * En versión original, [Idioma.SIN_ESPANOL] es lo que se busca, [Idioma.CASTELLANO_SEGURO] la reserva (solo nombra otro
 * idioma), [Idioma.DUDOSO] en duda y [Idioma.LATINO] fuera (`ReglasOriginal`). Ahí esos nombres solo llevan el veredicto.
 *
 * El orden es la regla: mover una fila cambia lo que se elige. Lo vigilan `OroCastellanoTest`,
 * `OroLatinoTest` y `OroOriginalTest`, enlace a enlace.
 */
internal object TablaIdioma {

    /** [casillas]: por idioma del contenido, qué idioma se le pone al enlace. */
    class Regla(val id: String, val senal: (SenalesEnlace) -> Boolean, val casillas: Map<IdiomaContenido, (SenalesEnlace) -> Idioma>)

    /** Una fila tal como la ve un idioma del contenido. */
    class Fila(val id: String, val senal: (SenalesEnlace) -> Boolean, val idioma: (SenalesEnlace) -> Idioma)

    /** La señal de la última fila, que decide siempre. */
    val SIEMPRE: (SenalesEnlace) -> Boolean = { true }

    private fun siempre(idioma: Idioma): (SenalesEnlace) -> Idioma = { idioma }

    /** Con el título de España en el nombre, seguro; si no, probable. */
    private val SEGUN_EL_TITULO: (SenalesEnlace) -> Idioma =
        { if (it.tituloDeEspana) Idioma.CASTELLANO_SEGURO else Idioma.CASTELLANO_PROBABLE }

    private val BUENO_EN_ORIGINAL = mapOf(VERSION_ORIGINAL to siempre(Idioma.SIN_ESPANOL))
    private val EN_DUDA_EN_ORIGINAL = mapOf(VERSION_ORIGINAL to siempre(Idioma.DUDOSO))

    val REGLAS: List<Regla> = listOf(
        // La versión original se decide entera aquí y en la última fila: ninguna de las otras tiene su casilla.
        Regla("1", { it.enOriginal.pistasConOriginal }, BUENO_EN_ORIGINAL),
        Regla("2", { it.enOriginal.pistasSinOriginal }, mapOf(VERSION_ORIGINAL to siempre(Idioma.LATINO))),
        Regla("3", { it.enOriginal.diceElOriginal }, BUENO_EN_ORIGINAL),
        // La fuente solo le pone la bandera de España: es lo que buscando castellano decide la 33. Aquí da igual de qué español sea.
        Regla("3e", { it.enOriginal.soloBanderaDeEspana }, BUENO_EN_ORIGINAL),
        // Rodada en español, «Dual» suele ser el doblaje inglés junto al español, pero no siempre.
        Regla("4e", { it.enOriginal.rodadaEnEspanol && it.enOriginal.varios }, EN_DUDA_EN_ORIGINAL),
        Regla("4", { it.enOriginal.varios }, BUENO_EN_ORIGINAL),
        // TMDB no dice en qué idioma se rodó: el que nombra el enlace puede ser el original o un doblaje.
        Regla("5d", { it.enOriginal.diceAlgunoSinSaber }, EN_DUDA_EN_ORIGINAL),
        Regla("5", { it.enOriginal.diceAlguno }, mapOf(VERSION_ORIGINAL to siempre(Idioma.CASTELLANO_SEGURO))),
        // Una obra española sin ninguna marca puede ser la copia de fuera, doblada.
        Regla("34e", { it.enOriginal.rodadaEnEspanol }, EN_DUDA_EN_ORIGINAL),
        // Con el título de España o de México, o de una web de España, lo normal es que el audio sea el doblaje, aunque no lo diga.
        Regla("34c", { it.enOriginal.copiaEspanola }, EN_DUDA_EN_ORIGINAL),
        // «Castellano-Ingles-Español Latinoamericano», «Lat-Cast-Ing»: trae las dos pistas y el reproductor pone la
        // castellana. Con solo «Spa» o «Esp» junto al latino no se sabe. En duda (plegado): con señales mezcladas.
        Regla("6-7", { it.latino && (it.castellanoExplicito || it.castellano || it.spanish) }, mapOf(CASTELLANO to siempre(Idioma.DUDOSO))),
        // En latino basta con que el latino sea del audio: trae las dos pistas y el reproductor pone la suya.
        Regla("6", { it.latino && it.castellanoExplicito && it.enLatino.enElAudio }, mapOf(LATINO to siempre(Idioma.LATINO))),
        Regla("7", { it.latino && (it.castellano || it.spanish) && it.enLatino.enElAudio }, mapOf(LATINO to siempre(Idioma.LATINO))),
        Regla("8-11", { it.latino }, mapOf(CASTELLANO to siempre(Idioma.LATINO))),
        // Si el latino es de los subtítulos, de una web acabada en .lat o letón, no decide y se sigue bajando.
        Regla("9", { it.latino && it.enLatino.palabra }, mapOf(LATINO to siempre(Idioma.LATINO))),
        // Hay fuentes que ponen 🇲🇽 a la pista latina sin que el nombre lo diga.
        Regla("10", { it.latino && it.enLatino.banderaEnPistas }, mapOf(LATINO to siempre(Idioma.LATINO))),
        Regla("11", { it.latino && it.enLatino.banderaEnOtraLista }, mapOf(LATINO to siempre(Idioma.LATINO))),
        Regla("12", { it.enLatino.otraForma }, mapOf(LATINO to siempre(Idioma.LATINO))),
        Regla("13-14", { it.tituloDeMexico && !it.tituloDeEspana }, mapOf(CASTELLANO to siempre(Idioma.LATINO))),
        // Cine y series rodados en español: el audio español que diga el enlace es el suyo, también el de España.
        Regla("15", { it.enLatino.originalEnEspanol }, mapOf(LATINO to siempre(Idioma.LATINO))),
        Regla("16", { it.origenEspanol }, mapOf(CASTELLANO to siempre(Idioma.CASTELLANO_SEGURO), LATINO to siempre(Idioma.CASTELLANO_SEGURO))),
        // Si el addon dice qué pistas lleva y ninguna es de España, el «Esp» del nombre son subtítulos.
        Regla("17", { it.pistasSinEspanol }, mapOf(CASTELLANO to siempre(Idioma.SIN_ESPANOL), LATINO to siempre(Idioma.SIN_ESPANOL))),
        Regla("18-20", { it.castellano }, mapOf(CASTELLANO to SEGUN_EL_TITULO)),
        Regla("18", { it.castellano && it.castellanoExplicito }, mapOf(LATINO to siempre(Idioma.CASTELLANO_SEGURO))),
        // «Multi Subs / 🇬🇧 / 🇪🇸», «MultiSub.Eng.Spa»: esos idiomas son los de los subtítulos.
        Regla("19", { it.enLatino.espanolSoloEnMultisubs }, mapOf(LATINO to siempre(Idioma.SIN_ESPANOL))),
        Regla("20", { it.castellano }, mapOf(LATINO to siempre(Idioma.CASTELLANO_SEGURO))),
        // El título de México solo no asegura el doblaje: va después de lo que diga el nombre y se queda en duda.
        Regla("20b", { it.enLatino.tituloPropioDeMexico }, mapOf(LATINO to siempre(Idioma.DUDOSO))),
        // «Latino Subtitulado» y un «lat» que puede ser polaco: no aclaran si el audio es latino.
        Regla("20c", { it.enLatino.quizaLatino }, mapOf(LATINO to siempre(Idioma.DUDOSO))),
        Regla("21", { it.spanish && it.variosEnPlataforma }, mapOf(CASTELLANO to siempre(Idioma.DUDOSO), LATINO to siempre(Idioma.DUDOSO))),
        // «English French German Italian Spanish» (grupos internacionales): el «Spanish» de los discos de fuera suele
        // ser latino o no estar en el fichero (un estreno que así lo decía solo traía inglés).
        Regla("22", { it.spanish && it.listaEnIngles }, mapOf(CASTELLANO to siempre(Idioma.DUDOSO), LATINO to siempre(Idioma.DUDOSO))),
        Regla("23", { it.spanish && it.tituloDeEspana }, mapOf(CASTELLANO to siempre(Idioma.CASTELLANO_SEGURO), LATINO to siempre(Idioma.DUDOSO))),
        // «Spanish»/«Spa» a secas, sin nada más de España: en duda, que también lo ponen copias en latino (27).
        // «Español», «Castilian», «Spain», «es-ES», un «ES» propio o la bandera de España lo dejan en probable.
        Regla("24", { it.spanish && (it.diceEspana || it.codigoEs) }, mapOf(CASTELLANO to siempre(Idioma.CASTELLANO_PROBABLE), LATINO to siempre(Idioma.DUDOSO))),
        Regla("25", { it.spanish && it.soloBanderaEspana && it.subtitulosDeMexico }, mapOf(CASTELLANO to siempre(Idioma.DUDOSO), LATINO to siempre(Idioma.DUDOSO))),
        Regla("26", { it.spanish && it.soloBanderaEspana && it.banderaFueraDePistas }, mapOf(CASTELLANO to siempre(Idioma.CASTELLANO_PROBABLE), LATINO to siempre(Idioma.DUDOSO))),
        Regla("27", { it.spanish }, mapOf(CASTELLANO to siempre(Idioma.DUDOSO), LATINO to siempre(Idioma.DUDOSO))),
        // «ES» en mayúsculas como código de idioma: lo mismo que «esp».
        Regla("28", { it.codigoEs }, mapOf(CASTELLANO to SEGUN_EL_TITULO, LATINO to siempre(Idioma.CASTELLANO_SEGURO))),
        // La 🇪🇸 de esa lista es la etiqueta «spa», que también llevan las latinas.
        Regla("29", { it.enLatino.espanaEntreLasPistas }, mapOf(LATINO to siempre(Idioma.DUDOSO))),
        Regla("29b", { it.enLatino.firma }, mapOf(LATINO to siempre(Idioma.DUDOSO))),
        Regla("30", { it.dual }, mapOf(CASTELLANO to siempre(Idioma.DUDOSO), LATINO to siempre(Idioma.SIN_ESPANOL))),
        // La bandera 🇪🇸 sin más idiomas que el inglés: probable (33). Alguna fuente la pone a ficheros solo en inglés:
        // lo corrige la comprobación de pistas al reproducir. Con más banderas (las listas de las publicaciones
        // internacionales) suele ser latino o subtítulos, y no cuenta. Va al final, para que «dual» o una lista de
        // idiomas en inglés sigan en duda.
        // Con 🇲🇽 entre los subtítulos, en duda: hay addons que ponen 🇪🇸 a cualquier pista «spa», también a la latina,
        // y la publicación que trae subtítulos de México suele traer el audio latino.
        Regla("31", { it.soloBanderaEspana && it.subtitulosDeMexico }, mapOf(CASTELLANO to siempre(Idioma.DUDOSO), LATINO to siempre(Idioma.DUDOSO))),
        // Si la única 🇪🇸 es la de esas pistas, en duda: es la etiqueta «spa», que también llevan las latinas. Con el
        // título de España en el nombre («La jungla de cristal»), probable.
        Regla("32", { it.soloBanderaEspana && !it.banderaFueraDePistas && !it.tituloDeEspana }, mapOf(CASTELLANO to siempre(Idioma.DUDOSO), LATINO to siempre(Idioma.DUDOSO))),
        Regla("33", { it.soloBanderaEspana }, mapOf(CASTELLANO to siempre(Idioma.CASTELLANO_PROBABLE), LATINO to siempre(Idioma.DUDOSO))),
        Regla("34", SIEMPRE, IdiomaContenido.entries.associateWith { siempre(Idioma.SIN_ESPANOL) }),
    )

    /** La columna de cada idioma, ya sin las filas que no le dicen nada: se prepara una vez, no por enlace. */
    private val columnas: Map<IdiomaContenido, List<Fila>> = IdiomaContenido.entries.associateWith { contenido ->
        REGLAS.mapNotNull { r -> r.casillas[contenido]?.let { Fila(r.id, r.senal, it) } }
    }

    fun columna(contenido: IdiomaContenido): List<Fila> = columnas.getValue(contenido)

    private val puestos: Map<String, Int> = REGLAS.withIndex().associate { (i, r) -> r.id to i }

    /** La fila de lo que vale en latino por ser una obra original en español: su audio se llama «Español». */
    const val ORIGINAL_EN_ESPANOL = "15"

    /** En qué puesto de la tabla está una fila. Si dos fuentes dicen cosas distintas del mismo fichero, manda la de antes. */
    fun puesto(regla: String): Int = puestos.getValue(regla)

    /**
     * En qué orden sale lo que está en duda, por la fila que lo decidió: primero las que más veces traían el idioma al medirlas
     * con enlaces reales, después las que menos o sin casos claros, y al final las que nunca. El castellano no distingue.
     */
    val ORDEN_EN_DUDA: Map<IdiomaContenido, List<Set<String>>> = mapOf(
        LATINO to listOf(
            setOf("23", "27", "29", "31", "29b"),
            setOf("21", "24", "25", "26", "32", "33"),
            setOf("20b", "20c", "22"),
        ),
        VERSION_ORIGINAL to listOf(setOf("4e", "5d"), setOf("34e", "34c")),
    )

    /** El puesto de [ORDEN_EN_DUDA], desde 0. También 0 si ese idioma no los ordena o la fila no es de duda. */
    fun puestoEnDuda(regla: String, contenido: IdiomaContenido): Int =
        ORDEN_EN_DUDA[contenido]?.indexOfFirst { regla in it }?.coerceAtLeast(0) ?: 0

    /** La fila que decide para un enlace con estas [senales]. */
    fun decide(senales: SenalesEnlace, contenido: IdiomaContenido): Fila = columna(contenido).first { it.senal(senales) }
}
