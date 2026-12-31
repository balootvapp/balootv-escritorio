package app.balootv.cerebro.fuentes

import app.balootv.cerebro.idioma.IdiomaContenido

/**
 * Idioma del audio en castellano, de más a menos fiable. Los dos primeros se eligen solos y salen juntos en la lista
 * principal; DUDOSO va plegado en «Ver N en duda» (regla común, sección 4 bis).
 */
/**
 * JAPONES: solo lo pone el selector en anime (audio japonés en versión original). JAPONES_CASTELLANO: además trae el doblaje que se
 * busca; solo lo pone buscando latino, porque en castellano eso se lee del nombre al enseñarlo.
 */
enum class Idioma { CASTELLANO_SEGURO, CASTELLANO_PROBABLE, DUDOSO, LATINO, SIN_ESPANOL, JAPONES, JAPONES_CASTELLANO }

/**
 * El [idioma] de un enlace y la [regla] que lo decide, por su número en [TablaIdioma]. [sinElPrincipal], solo en versión original
 * ([SenalesOriginal.sinElPrincipal]).
 */
data class Decision(val idioma: Idioma, val regla: String, val sinElPrincipal: Boolean = false)

/**
 * Clasifica el idioma de un enlace con estas señales:
 * marcas de latino (ganan salvo que también haya marca castellana), título hispanoamericano de TMDB,
 * origen español, marcas de castellano, remux multiidioma con "Spa" y "Dual" sin contexto. Aquí están las expresiones;
 * las señales de cada enlace, en [SenalesEnlace], y qué se decide con ellas y en qué orden, en [TablaIdioma].
 */
object ClasificadorIdioma {

    // También «Latin American», «ES-MX», «latinoamericana» o «hispano», como lo dicen las copias de plataforma.
    internal val LATINO = Regex(
        """\b(lat|latino|latam|latinoamerica|latinoamerican[oa]s?|hispano|hispanoamerican[oa]s?|es-419|es[-_]mx|latin\W{0,2}americ(?:a|an))\b|🇲🇽"""
    )
    // Palabras que solo usan las publicaciones de España. "Dream Cast" es un estudio de doblaje ruso.
    internal val CASTELLANO = Regex("""castellano|(?<!dream )\bcast\b|\[esp]|\besp\b""")
    // "Spanish"/"Spa": en discos europeos suele ser castellano; en ripeos de plataformas y anime, a menudo latino.
    internal val ESPANOL = Regex("""\bspanish\b|\bespanol\b|\bspa\b""")
    internal val CASTELLANO_EXPLICITO = Regex("""castellano|\bcast\b""")
    private val CAST_CHECO = Regex("""(?iu)(?<!\p{L})č[aá]st(?!\p{L})""")
    private val CAST_SUELTO = Regex("""\bcast\b""")
    // «Español Latino», «Spanish (Latin American)», «Español (México)», «Mexican Spanish»: ese «español» es el nombre
    // del latino, no otra pista, y se lee como «latino». «México» suelto no cuenta: puede ser parte del título.
    private val ESPANOL_LATINO = Regex(
        """\b(?:espanol|spanish)\W{0,3}(?:latino|latinoamerica|latinoamerican[oa]s?|latin\W{0,2}americ(?:a|an)|latam|hispano|hispanoamerican[oa]s?|mexic(?:o|an[oa]?))\b""" +
            """|\b(?:latin\W{0,2}american|mexican[oa]?|latinoamerican[oa]|hispano)\W{0,3}(?:spanish|espanol)\b"""
    )
    // «Spanish»/«Spa» a secas puede ser latino (la auditoría lo encontró): solo es probable con algo más de España.
    internal val ESPANA = Regex("""\bespanol\b|\bcastilian\b|\bspain\b|\bespana\b|\bes-es\b""")
    internal val LENGUAS_EN_INGLES = Regex("""\b(english|french|german|italian|portuguese|russian|japanese|hindi|polish|czech|hungarian|turkish|ukrainian)\b""")
    internal val OTRAS_LENGUAS = Regex("""\b(english|eng|french|fre|fra|german|ger|deu|italian|ita|portuguese|por|russian|rus|japanese|jpn|hindi|multi|dubs?)\b""")
    internal val PLATAFORMA = Regex("""\bweb\b|web-?dl|webrip|webmux|dlmux|\b(amzn|nf|dsnp|hmax|atvp|cr)\b""")
    // Listas de subtítulos ("Sub (Rus Eng Esp)", "💬 🇪🇸 🇬🇧"): sus idiomas no son los del audio.
    // También "[Multi Sub] [EN|FR|ESP]": la lista puede ir en otro corchete justo después.
    private val SUBTITULOS = Regex("""\b(multi ?)?(subs?|subtitles|subtitulos|subtitulado)\b[)\]]?\s*[(\[][^)\]]*[)\]]|💬[^/\n|]*|$SUB_SIN_CORCHETES""")
    // "Sub Rus Eng Spa Fra" (sitios rusos), sin paréntesis: la lista de lenguas que sigue a "Sub" es de subtítulos.
    // También con códigos de dos letras («Subs: EN, ES», «Sub ES», «Subs ES-EN»).
    private const val SUB_SIN_CORCHETES =
        """\bsubs?\b(?:[ ,/+:.-]+(?:rus|eng|spa|esp|fra|fre|ger|deu|ita|por|ukr|pol|chi|jpn|kor|ara|heb|tur|dut|nld|cze|hun|swe|nor|dan|fin|gre|rum|bul|hrv|srp|tha|vie|ind|hin|es|en|fr|it|de|pt|ru|ja|jp|ko|zh|ar|nl|pl)\b)+"""
    // "Sub Castellano", "[Sub-Castellano]", "Subs: castellano", "Subtitulos en castellano", "subtitulado al castellano".
    private val SUB_CASTELLANO = Regex("""\b(subs?|subtitulos|subtitulado|subtitulada)\b[^a-z0-9]{0,3}(?:(?:en|al|in)\s+)?(?:castellano|cast)\b""")
    internal val DUAL = Regex("""\bdual\b""")
    // Algún addon lista las pistas de audio reales tras 🎙 (sin el selector de variación, que quita la normalización).
    private val AUDIO_PISTAS = Regex("""🎙([^/
💬]*)""")
    private const val BANDERA_ESPANA = "🇪🇸"
    private const val BANDERA_REINO_UNIDO = "🇬🇧"
    internal const val BANDERA_MEXICO = "🇲🇽"
    // Una bandera: dos letras de indicador regional seguidas.
    private val BANDERA = Regex("""[\x{1F1E6}-\x{1F1FF}]{2}""")
    // Otro addon pone el audio en una línea propia tras 🔊, con los idiomas en castellano («🔊 Japonés - Español») y
    // el latino como «Latino»: ahí «Español» es una pista de audio de España, no un subtítulo.
    private val AUDIO_ALTAVOZ = Regex("""🔊([^\n]*)""")
    // «Español (México)» o «Español latino» no es de España; lo que va tras «Subs» son subtítulos.
    private val ESPANOL_EN_AUDIO = Regex("""\bespanol\b(?!\s*\(?\s*(mexic|latin))|castellano""")
    private val TRAS_SUBTITULOS = Regex("""\bsub""")
    // «ES» en mayúsculas como código de idioma («[ES+EN]», «FR-EN-ES», «ES PCM 5.1»), en el texto sin normalizar: en
    // minúsculas es una palabra o un dominio («.es»). Dentro del título («LA VIDA ES BELLA») no cuenta: se quita antes
    // (ver [diceEs]). «ES-419» y «ES-LAT» los coge antes el latino.
    internal val ES_MAYUSCULAS = Regex("""(?<![\p{L}\p{N}])ES(?![\p{L}\p{N}])""")
    // «DTS-ES» es un formato de sonido, no castellano.
    private val DTS_ES = Regex("""(?i)\bdts[-. ]?es\b""")
    // «ES» con algo que lo delata como código de idioma: entre corchetes, junto a otro código («ES-EN», «FR/ES») o
    // delante del sonido («ES AC3»). En un nombre todo en mayúsculas es lo que hace falta (ver [diceEs]).
    private const val CODIGOS = "EN|ENG|FR|FRE|FRA|IT|ITA|DE|GER|DEU|PT|POR|JP|JA|JAP|JPN|RU|RUS|CAT|EUS|GL|PL|NL|KO|ZH"
    private val ES_CODIGO = Regex(
        """[\[(]\s*ES\s*[\])]|(?<![\p{L}\p{N}])ES\s*[-+/|,]\s*(?:$CODIGOS)(?![\p{L}\p{N}])|(?<![\p{L}\p{N}])(?:$CODIGOS)\s*[-+/|,]\s*ES(?![\p{L}\p{N}])""" +
            """|(?<![\p{L}\p{N}])ES\s+(?:PCM|AC-?3|E-?AC-?3|DD\+?|DDP|DTS|AAC|FLAC|TRUE-?HD|OPUS|MP3)(?![\p{L}\p{N}])"""
    )
    private val PALABRA = Regex("""[\p{L}\p{N}]+""")
    private val SUBTITULOS_SIN_NORMALIZAR = Regex(SUBTITULOS.pattern, RegexOption.IGNORE_CASE)
    // Los orígenes en castellano y la etiqueta de proveedor salen de [Origenes]. La etiqueta de proveedor ("⚙️ Sitio",
    // "🌐 Sitio") no basta: ese proveedor también tiene publicaciones sin castellano. Solo cuenta como origen español si
    // el nombre lleva además alguna marca de las publicaciones de España.
    private val MARCA_ESPANA = Regex("""castellano|\bcast\b|\besp\b|\bspa\b|spanish|espanol|\bdual\b|\bcap\.?\s?\d{3,4}\b""")

    // Cualquier pista de español (o de latino, para que el latino se clasifique como tal). Sin ninguna, el
    // resultado es SIN_ESPANOL y se puede saltar todo lo demás: la mayoría de enlaces globales están en inglés.
    private val PISTA = Regex("""castellano|\bcast\b|\besp|\bspa|espanol|\bdual\b|\blat|es-419|es[-_]mx|hispan|🇲🇽""")

    /** El texto con los nombres del latino («Español (México)», «Spanish (Latin American)») dichos «latino». */
    private fun conLatinoDicho(t: String): String =
        if ("latin" in t || "mexic" in t || "hispan" in t) t.replace(ESPANOL_LATINO, " latino ") else t

    fun puedeSerEspanol(c: Candidato): Boolean =
        PISTA.containsMatchIn(c.normalizado) || Origenes.actual.patronCastellano?.containsMatchIn(c.normalizado) == true ||
            soloBanderaEspana(c.normalizado) || ES_MAYUSCULAS.containsMatchIn(c.texto)

    /** Lo mismo para el latino. «Dual» a secas no basta, porque en latino no vale. */
    fun puedeSerLatino(c: Candidato): Boolean =
        MarcasLatino.PISTA.containsMatchIn(c.normalizado) || ES_MAYUSCULAS.containsMatchIn(c.texto) ||
            Origenes.actual.patronCastellano?.containsMatchIn(c.normalizado) == true ||
            Origenes.actual.patronFirmasLatinas?.containsMatchIn(c.normalizado) == true

    /** «ES» como código de idioma, fuera de las listas de subtítulos y de los títulos de TMDB que lleven la palabra «es». */
    internal fun diceEs(c: Candidato, titulos: TitulosTmdb): Boolean {
        var texto = c.texto.replace(SUBTITULOS_SIN_NORMALIZAR, " ")
        if (!ES_MAYUSCULAS.containsMatchIn(texto)) return false
        texto = texto.replace(DTS_ES, " ")
        listOfNotNull(titulos.es, titulos.mx, titulos.original, titulos.en)
            .map { t -> PALABRA.findAll(t).map { it.value }.toList() }
            .filter { palabras -> palabras.any { it.equals("es", ignoreCase = true) } }
            .forEach { palabras ->
                val titulo = Regex(palabras.joinToString("""[\W_]+""") { Regex.escape(it) }, RegexOption.IGNORE_CASE)
                texto = texto.replace(titulo, " ")
            }
        // En una línea toda en mayúsculas «ES» puede ser una palabra del título («ES», título alemán): ahí solo cuenta
        // si algo lo delata como código de idioma.
        return texto.lineSequence().any { l ->
            ES_MAYUSCULAS.containsMatchIn(l) && (l.any { it.isLowerCase() } || ES_CODIGO.containsMatchIn(l))
        }
    }

    /**
     * La 🇪🇸 sale fuera de la lista de pistas que pone el addon tras 🎙. Esa lista traduce la etiqueta de idioma de cada
     * pista a una bandera, y una latina también es «spa»: la bandera de ahí dice lo mismo que «spa» a secas. Un remux
     * 4K de 90,8 GB con solo «🎙 🇪🇸 🇬🇧» traía dos pistas «spa» sin nombre, y las dos eran el doblaje latino.
     */
    internal fun banderaFueraDePistas(t: String): Boolean = BANDERA_ESPANA in t.replace(AUDIO_PISTAS, " ")

    /** Lleva 🇪🇸 y ninguna otra bandera salvo la del Reino Unido. */
    internal fun soloBanderaEspana(t: String): Boolean {
        val banderas = BANDERA.findAll(t).map { it.value }.toSet()
        return BANDERA_ESPANA in banderas && banderas.all { it == BANDERA_ESPANA || it == BANDERA_REINO_UNIDO }
    }

    /**
     * Para el anime: ¿dice la publicación que trae audio en castellano? Más estricto que [clasificar], porque en anime
     * «SPA», «ESP» y las banderas sueltas casi siempre son subtítulos. Vale la bandera de España entre las pistas de
     * audio (🎙) o «castellano»/«cast» en el nombre; nunca si es latina sin decir castellano.
     */
    fun audioCastellanoExplicito(c: Candidato): Boolean {
        val t = conLatinoDicho(c.normalizado.replace(SUBTITULOS, " ").replace(SUB_CASTELLANO, " "))
        if (LATINO.containsMatchIn(t) && !CASTELLANO_EXPLICITO.containsMatchIn(t)) return false
        AUDIO_PISTAS.find(t)?.let { return BANDERA_ESPANA in it.groupValues[1] }
        AUDIO_ALTAVOZ.find(t)?.let {
            val pistas = it.groupValues[1].split(TRAS_SUBTITULOS, limit = 2).first()
            if (ESPANOL_EN_AUDIO.containsMatchIn(pistas)) return true
        }
        return CASTELLANO_EXPLICITO.containsMatchIn(t)
    }

    /** ¿Dice la publicación que es latina (palabra o bandera 🇲🇽)? Entonces una pista «spa» a secas puede ser la latina. */
    fun diceLatino(c: Candidato): Boolean = LATINO.containsMatchIn(conLatinoDicho(c.normalizado.replace(SUBTITULOS, " ")))

    /** El idioma de un enlace para quien quiere ver el contenido en [contenido]. */
    fun clasificar(c: Candidato, titulos: TitulosTmdb, contenido: IdiomaContenido): Idioma =
        SenalesEnlace(c, titulos, contenido).let { TablaIdioma.decide(it, contenido).idioma(it) }

    /** Lo mismo, diciendo también la fila de [TablaIdioma] que lo decide. */
    fun decidir(c: Candidato, titulos: TitulosTmdb, contenido: IdiomaContenido): Decision {
        val senales = SenalesEnlace(c, titulos, contenido)
        val fila = TablaIdioma.decide(senales, contenido)
        return Decision(fila.idioma(senales), fila.id, contenido == IdiomaContenido.VERSION_ORIGINAL && senales.enOriginal.sinElPrincipal)
    }

    /**
     * El texto normalizado, sin las listas de subtítulos y con «español latino» dicho «latino». «Část» (checo, «parte») se queda en
     * «cast» al quitar los acentos y no es «castellano». En castellano se quitan entonces todos los «cast», también uno de verdad, que
     * es lo de siempre aquí; los demás idiomas del contenido quitan solo la palabra checa, como Android TV.
     */
    internal fun textoDelAudio(c: Candidato, contenido: IdiomaContenido): String {
        val base = when {
            !CAST_CHECO.containsMatchIn(c.texto) -> c.normalizado
            contenido == IdiomaContenido.CASTELLANO -> c.normalizado.replace(CAST_SUELTO, " ")
            else -> normalizar(c.texto.replace(CAST_CHECO, " "))
        }
        return conLatinoDicho(base.replace(SUBTITULOS, " "))
    }

    /**
     * El mismo texto, ya sin ningún «latino» que no sea del audio. El de los subtítulos se quita antes que sus listas: si se
     * borrara primero «Subs Eng», el «Lat» de «Subs Eng Lat» se quedaría suelto y parecería del audio.
     */
    internal fun textoDelAudioSinOtroLatino(c: Candidato): String {
        val sinTitulo = if ("lat" in c.texto) c.texto.replace(MarcasLatino.LAT_DEL_TITULO, " ") else c.texto
        val base = if (sinTitulo == c.texto && 'č' !in c.texto && 'Č' !in c.texto) c.normalizado else normalizar(sinTitulo.replace(CAST_CHECO, " "))
        val sinLatinoAjeno = base.replace(MarcasLatino.NO_DICE_IDIOMA, " ")
            .replace(MarcasLatino.SUBTITULOS_LATINOS, " ")
            .replace(MarcasLatino.LATINO_SUBTITULADO, " ")
        // Otra vez al final, por «Latin American Spanish Subs», que hasta ahí no se dice «latino».
        return conLatinoDicho(sinLatinoAjeno.replace(SUBTITULOS, " ")).replace(MarcasLatino.SUBTITULOS_LATINOS, " ")
    }

    /**
     * El texto en palabras, para el anime. En latino y en versión original, sin el «část» checo y con «español latino» dicho
     * «latino», como Android TV. En castellano, tal cual, como siempre aquí.
     */
    internal fun palabras(texto: String, contenido: IdiomaContenido): String =
        if (contenido == IdiomaContenido.CASTELLANO) comoPalabras(texto) else conLatinoDicho(comoPalabras(texto.replace(CAST_CHECO, " ")))

    /** Lo que el addon pone tras 🎙 en el texto del audio, o null si no dice qué pistas lleva. */
    internal fun pistasDichas(t: String): String? = AUDIO_PISTAS.find(t)?.groupValues?.get(1)

    /** Entre las banderas de [texto] está la de España. */
    internal fun banderaDeEspana(texto: String): Boolean = BANDERA.findAll(texto).any { it.value == BANDERA_ESPANA }

    /** El addon dice qué pistas de audio lleva (🎙) y no está la bandera de España. */
    internal fun pistasSinEspanol(t: String): Boolean = pistasDichas(t)?.let { BANDERA_ESPANA !in it } ?: false

    /**
     * Títulos de España y México en palabras, solo si son distintos entre sí (si coinciden no distinguen nada).
     * Se comparan sin palabras de una letra, para que "UNO x DOS" y "UNO×DOS" cuenten como el mismo.
     */
    internal fun titulosDistintos(titulos: TitulosTmdb): Pair<String?, String?> {
        // Sin traducción de España, TMDB usa el título original (cine español); si no se
        // tomara, el título mexicano igual al original delataría un falso latino.
        val es = (titulos.es ?: titulos.original)?.let(::comoPalabras)?.takeIf { it.isNotBlank() }
        val mx = titulos.mx?.let(::comoPalabras)?.takeIf { it.isNotBlank() }
        val sinLetrasSueltas = { s: String -> s.split(' ').filter { it.length > 1 }.joinToString(" ") }
        return if (es != null && mx != null && sinLetrasSueltas(es) == sinLetrasSueltas(mx)) null to null else es to mx
    }

    /** Origen español fiable: el dominio o el grupo en el nombre, o la etiqueta del proveedor con una marca de España. */
    internal fun origenEspanol(t: String): Boolean {
        val origenes = Origenes.actual
        val origenEs = origenes.patronCastellano ?: return false
        if (!origenEs.containsMatchIn(t)) return false
        val sinEtiqueta = origenes.etiquetaProveedor?.let { t.replace(it, " ") } ?: t
        if (origenEs.containsMatchIn(sinEtiqueta)) return true
        return MARCA_ESPANA.containsMatchIn(t)
    }

    internal fun contiene(palabras: String, titulo: String): Boolean = " $palabras ".contains(" $titulo ")
}
