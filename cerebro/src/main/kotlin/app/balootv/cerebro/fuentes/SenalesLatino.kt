package app.balootv.cerebro.fuentes

/**
 * Lo que solo se pregunta para ver el contenido en español latino. Va aparte de [SenalesEnlace] para que el castellano no
 * pague nada por ello: ni estas señales ni sus expresiones se preparan si nadie las pide. Es de un solo uso y de un solo
 * hilo, como las otras.
 *
 * [t] es el texto del audio: normalizado, sin las listas de subtítulos y con «español latino» dicho «latino».
 */
internal class SenalesLatino(private val c: Candidato, private val titulos: TitulosTmdb, private val t: String, private val otras: SenalesEnlace) {

    private fun <T> alPedirla(calcular: () -> T): Lazy<T> = lazy(LazyThreadSafetyMode.NONE, calcular)

    /** El texto del audio sin direcciones web acabadas en .lat, sin la línea del buscador y sin el latino de los subtítulos ni el de un título. */
    private val limpio by alPedirla { ClasificadorIdioma.textoDelAudioSinOtroLatino(c) }

    /**
     * Ese «Lat» es letón: va con el lituano o el estonio, tras «Eng» y con las pistas contadas, o la fuente pone 🇱🇻 y ninguna
     * bandera de español. Y nada más dice español.
     */
    private val leton by alPedirla {
        (MarcasLatino.LETON.containsMatchIn(limpio) || (LETONIA in t && ClasificadorIdioma.BANDERA_MEXICO !in t && !ClasificadorIdioma.banderaDeEspana(t))) &&
            !MarcasLatino.PALABRA_CLARA.containsMatchIn(limpio) && !otras.castellano && !otras.spanish
    }

    /** Ese «lat» puede ser «años» en polaco: el nombre lleva marcas polacas y nada más dice español. */
    private val polaco by alPedirla {
        MarcasLatino.POLACO.containsMatchIn(limpio) && MarcasLatino.PALABRA.containsMatchIn(limpio) &&
            !MarcasLatino.PALABRA_CLARA.containsMatchIn(limpio) && !MarcasLatino.LAT_EN_UNA_LISTA.containsMatchIn(limpio) &&
            !otras.castellano && !otras.spanish
    }

    /** La palabra («Latino», «LAT», «es-419»…), sin contar la bandera de México. */
    val palabra by alPedirla { MarcasLatino.PALABRA.containsMatchIn(limpio) && !leton && !polaco }

    /**
     * Dice latino de una forma que no aclara si lo es el audio: «Latino Subtitulado», o un «lat» que puede ser polaco. Se pregunta
     * cuando ya se sabe que nada lo asegura.
     */
    val quizaLatino by alPedirla {
        "lat" in c.normalizado && !leton && (polaco || MarcasLatino.LATINO_SUBTITULADO.containsMatchIn(sinLosSubtitulosLatinos) || MarcasLatino.LAT_DEL_TITULO.containsMatchIn(c.texto))
    }

    private val sinLosSubtitulosLatinos by alPedirla {
        c.normalizado.replace(MarcasLatino.NO_DICE_IDIOMA, " ").replace(MarcasLatino.SUBTITULOS_LATINOS, " ")
    }

    /** Lo que la fuente pone tras 🎙, o null si no dice qué pistas lleva. */
    private val pistas by alPedirla { ClasificadorIdioma.pistasDichas(t) }

    /** 🇲🇽 en la lista de pistas (🎙). */
    val banderaEnPistas by alPedirla { pistas?.contains(ClasificadorIdioma.BANDERA_MEXICO) ?: false }

    /** Habla de varios subtítulos («Multi Subs», «MultiSub»). */
    private val multisubs by alPedirla { MarcasLatino.MULTISUBS.containsMatchIn(c.normalizado) }

    /** El nombre solo dice latino de los subtítulos («LAT-SUB», «Subs Latino»). */
    private val soloEnSubtitulos by alPedirla {
        MarcasLatino.SUBTITULOS_LATINOS.containsMatchIn(c.normalizado) && !MarcasLatino.PALABRA.containsMatchIn(limpio)
    }

    /**
     * 🇲🇽 en otra lista de idiomas, que no es la de unos multisubs. Muchas fuentes sacan esa lista del nombre: si ahí el «Lat» es
     * letón, de los subtítulos o no se sabe de qué, la bandera también.
     */
    val banderaEnOtraLista by alPedirla {
        ClasificadorIdioma.BANDERA_MEXICO in t && !banderaEnPistas && !multisubs && !soloEnSubtitulos && !leton && !(quizaLatino && !palabra)
    }

    /** El latino es del audio, dicho con la palabra o con la bandera. */
    val enElAudio by alPedirla { palabra || banderaEnPistas || banderaEnOtraLista }

    /** «Latin Spanish», «Castellano y Latin», «SpaLat», «DualLat». */
    val otraForma by alPedirla { "lat" in c.normalizado && MarcasLatino.OTRAS_FORMAS.containsMatchIn(limpio) }

    /** Algo dice español, del que sea. */
    private val algunEspanol by alPedirla { otras.castellano || otras.spanish || otras.codigoEs }

    /** La obra se rodó en español y el enlace dice español: el que lleva es el suyo. */
    val originalEnEspanol by alPedirla { titulos.idiomaOriginal == "es" && (otras.origenEspanol || algunEspanol) }

    /** El español solo está en la lista de unos multisubs. Dicho antes, en la misma línea («ENG-SPA Multisub»), es del audio. */
    val espanolSoloEnMultisubs by alPedirla {
        multisubs && (algunEspanol || otras.soloBanderaEspana) && c.normalizado.lineSequence().none { linea ->
            MarcasLatino.MULTISUBS.find(linea)?.let { MarcasLatino.ESPANOL_DICHO.containsMatchIn(linea.substring(0, it.range.first)) } ?: false
        }
    }

    /**
     * Lleva el título de México y no el de España, y ese título no es de nadie más: tiene varias palabras y no es el original
     * ni el inglés.
     */
    val tituloPropioDeMexico by alPedirla {
        val mexico = titulos.mx?.let(::comoPalabras).orEmpty()
        otras.tituloDeMexico && !otras.tituloDeEspana && ' ' in mexico &&
            listOfNotNull(titulos.original, titulos.en).none { comoPalabras(it) == mexico }
    }

    /** 🇪🇸 en la lista de pistas (🎙), junto a otras. No dice cuál de los dos españoles es. */
    val espanaEntreLasPistas by alPedirla { !otras.soloBanderaEspana && pistas?.let(ClasificadorIdioma::banderaDeEspana) ?: false }

    /** El nombre acaba con la firma de un grupo latino ([Origenes.firmasLatinas], que en la app va vacía). */
    val firma by alPedirla { Origenes.actual.patronFirmasLatinas?.containsMatchIn(c.normalizado) ?: false }

    private companion object {
        const val LETONIA = "🇱🇻"
    }
}

/** Las expresiones del latino. Se preparan la primera vez que hacen falta. */
internal object MarcasLatino {

    private const val PALABRAS_CLARAS =
        """latino|latam|latinoamerica|latinoamerican[oa]s?|hispano|hispanoamerican[oa]s?|es-419|es[-_]mx|latin\W{0,2}americ(?:a|an)"""

    val PALABRA = Regex("""\b(?:lat|$PALABRAS_CLARAS)\b""")

    /** Sin «lat» suelto, que también es letón. */
    val PALABRA_CLARA = Regex("""\b(?:$PALABRAS_CLARAS|dual\W{0,2}lat)\b""")

    // «Lit Lat Est», «Eng Lat 2x», «DXLat».
    val LETON = Regex("""\blat\W{1,3}(?:lit|ltu|est)\b|\b(?:lit|ltu|est)\W{1,3}lat\b|\beng\W{1,3}lat\W{1,3}\dx\b|\bdxlat\b""")

    // Una web acabada en «.lat» y el nombre del buscador que añade la fuente (🔎) no dicen el idioma.
    val NO_DICE_IDIOMA = Regex("""(?:https?://|\bwww\.)[\w.-]+\.lat\b|(?:🔎|🔍)[^\n]*""")

    /** Cualquier manera de decir latino, para reconocerlo en los subtítulos. */
    private const val LATINO_DICHO = """(?:lat|$PALABRAS_CLARAS|(?:spa|esp)lat|latin(?:\W{1,2}(?:spanish|espanol))?)"""

    /** Lo que puede ir entre «Subs» y «Lat»: otros idiomas de la lista y las palabras que los unen. */
    private const val EN_LA_LISTA = """y|e|and|en|in|forzados|forced|completos|full""" +
        """|eng|ing|esp|spa|cast|rus|fra|fre|ger|deu|ita|por|ukr|pol|chi|jpn|jap|kor|ara|heb|tur|dut|nld|cze|hun|swe|nor|dan|fin|gre|rum|bul|hrv|srp|tha|vie|ind|hin""" +
        """|es|fr|it|de|pt|ru|ja|jp|ko|zh|ar|nl|pl""" +
        """|ingles|english|castellano|espanol|spanish|frances|french|aleman|german|italiano|italian|portugues|portuguese|japones|japanese|ruso|russian|coreano|korean|chino|chinese"""

    // «LAT-SUB», «Sub Lat», «Subs Esp Lat», «MultiSub Eng Spa Lat», «Subtitulos Ingles y Latino», «VOSE Latino». Con dos
    // espacios, «Latin American Subs» ya dicho «latino».
    val SUBTITULOS_LATINOS = Regex(
        """\b$LATINO_DICHO(?: {1,2}|[._-])?sub(?:s|titles?|titled|bed)?\b""" +
            """|\b(?:(?:multi(?:ple)?[ ._-]?)?sub(?:s|ts?|titles?|titled|bed|titulos|titulad[oa]s?)?|vose?)\W{0,3}(?:(?:$EN_LA_LISTA)\W{1,3}){0,12}$LATINO_DICHO\b"""
    )

    // «Latino Subtitulado» puede ser doblaje con subtítulos o solo subtítulos. «Audio Latino Subtitulado» sí lo aclara.
    val LATINO_SUBTITULADO = Regex("""(?<!\baudio\W)(?<!\bdual\W)\b$LATINO_DICHO(?: {1,2}|[._-])(?:subt|subtitulos|subtitulad[oa]s?|vose?)\b""")

    private const val CODIGOS_DE_TRES = """eng|ing|esp|spa|cas|cast|rus|fra|fre|ger|deu|ita|por|ukr|jpn|jap|kor|chi|hin"""

    // «Lat» también es «años» en polaco («Siedem lat w domu»). Con estas marcas no se sabe cuál es.
    val POLACO = Regex("""\b(?:pl|pol|polish|polski|polskie|lektor|dubbing|napisy|plsub|pldub)\b""")

    /** Junto a otro idioma, en una lista («LAT.CAS.FRE.PL»), sí es latino aunque la lista lleve también el polaco. */
    val LAT_EN_UNA_LISTA = Regex(
        """\blat\W{1,3}(?:$CODIGOS_DE_TRES)\b|\b(?:$CODIGOS_DE_TRES)\W{1,3}lat\b"""
    )

    /** Sobre el texto original: un «lat» en minúsculas antes del año o del episodio, que es donde va el título. No es el de una web. */
    val LAT_DEL_TITULO = Regex("""(?<![\p{L}\p{N}])(?<!(?:[Ww]{3}\.|://)[\w.-]{1,60}\.)lat(?![\p{L}\p{N}])(?=[^\n]*(?<![\p{L}\p{N}])(?:(?:19|20)\d\d|[Ss]\d{1,2}(?:[Ee]\d{1,3})?)(?![\p{L}\p{N}]))""")

    val MULTISUBS = Regex("""\bmulti(?:ple)?[ ._-]?sub(?:s|bed|titles?)?\b""")
    val ESPANOL_DICHO = Regex("""\b(?:spa|esp|spanish|espanol|castellano)\b""")

    val OTRAS_FORMAS = Regex(
        """\blatin\W{1,2}(?:spanish|espanol)\b""" +
            """|\b(?:castellano|ingles|english|eng|spanish)\W{1,2}(?:y |and |& ?)?latin\b(?!\W{0,2}americ)|\b(?:spa|esp|dual)lat\b"""
    )

    /** El filtro rápido: sin nada de esto el nombre no puede acabar en bueno ni en reserva. «Dual» a secas no entra. */
    val PISTA = Regex(
        """\blat\b|\blatin|\blatam\b|hispan|mexic|es-419|es[-_]mx|\b(?:spa|esp|dual)lat\b|\b(?:spa|esp|spanish|cast)\b|espanol|castellano|🇲🇽|🇪🇸"""
    )
}
