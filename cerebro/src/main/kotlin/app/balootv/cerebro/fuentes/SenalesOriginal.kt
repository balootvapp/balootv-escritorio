package app.balootv.cerebro.fuentes

import app.balootv.cerebro.idioma.IdiomaPista

/**
 * Lo que solo se pregunta para ver el contenido en versión original. Va aparte de [SenalesEnlace], como las del latino, para
 * que los demás no paguen nada por ello. Es de un solo uso y de un solo hilo.
 */
internal class SenalesOriginal(private val c: Candidato, private val titulos: TitulosTmdb, private val otras: SenalesEnlace) {

    private fun <T> alPedirla(calcular: () -> T): Lazy<T> = lazy(LazyThreadSafetyMode.NONE, calcular)

    /** En qué se rodó, el principal delante. Casi siempre uno; varios, en las obras de España que mezclan lenguas ([Rodaje]). */
    private val originales: List<String> = IdiomaPista.grupos(titulos.rodada)

    /** Se sabe en qué idioma se rodó. */
    val seSabe: Boolean get() = originales.isNotEmpty()

    val rodadaEnEspanol: Boolean get() = originales.firstOrNull() == "es"

    /** El español es el idioma del rodaje o uno de ellos. */
    private val conEspanol: Boolean get() = "es" in originales

    /** Las banderas que la fuente pone tras 🎙. Vacía si no pone ninguna. */
    private val banderas by alPedirla { ClasificadorIdioma.pistasDichas(c.normalizado)?.let(ClasificadorAnime::banderas).orEmpty() }

    private val conElOriginal by alPedirla { banderas.any { b -> MarcasOriginal.idiomas(b).any { it in originales } } }

    /** La fuente dice qué pistas lleva y está la original. */
    val pistasConOriginal by alPedirla { seSabe && conElOriginal }

    /** La fuente dice qué pistas lleva y no está la original. Con una bandera que no se conoce no se da por hecho. */
    val pistasSinOriginal by alPedirla {
        seSabe && banderas.isNotEmpty() && !conElOriginal && banderas.none { MarcasOriginal.idiomas(it).isEmpty() }
    }

    private val nombre by alPedirla { IdiomasDelNombre.leer(c.texto, titulos) }

    /** El nombre dice el idioma original. Si se rodó en español, aunque no sea solo en español, vale cualquier marca de español, sea de donde sea. */
    val diceElOriginal by alPedirla {
        seSabe && (originales.any { it in nombre.idiomas } ||
            conEspanol && (otras.castellano || otras.spanish || otras.latino || otras.codigoEs || otras.origenEspanol || otras.enLatino.otraForma))
    }

    /**
     * Rodada en gallego, catalán o euskera según TMDB, y también con español, y el enlace no nombra esa lengua. Solo dice
     * «Castellano», que puede ser el doblaje, o no dice nada. Vale igual, pero detrás de los que la nombran. Si el principal no lo dice
     * TMDB sino [Rodaje], como en «As bestas», lo que se rodó es la mezcla que rotulan como «spa», y no hay nada que distinguir.
     */
    val sinElPrincipal by alPedirla {
        originales.size > 1 && originales.first() == IdiomaPista.grupo(titulos.idiomaOriginal) && originales.first() !in nombre.idiomas &&
            banderas.none { originales.first() in MarcasOriginal.idiomas(it) }
    }

    /**
     * Rodada en español, y la única bandera es la de España. Con otras no se sabe cuál es el audio, y con «Dual» tampoco se da por
     * bueno buscando castellano.
     */
    val soloBanderaDeEspana by alPedirla { conEspanol && otras.soloBanderaEspana && !otras.dual }

    /** «Multi», «Dual» o varios audios, sin decir cuáles. */
    val varios by alPedirla { nombre.varios }

    /** El nombre dice algún idioma. Se pregunta cuando ya se sabe que ninguno es el original. */
    val diceAlguno by alPedirla { nombre.idiomas.isNotEmpty() }

    /** No se sabe el original y el enlace dice algún idioma: no hay manera de saber si es ese. */
    val diceAlgunoSinSaber by alPedirla { !seSabe && (diceAlguno || banderas.isNotEmpty()) }

    /** Viene de una web de España o lleva un título que solo se usa en español. Se pregunta cuando no dice ningún idioma. */
    val copiaEspanola by alPedirla {
        otras.origenEspanol || TitulosEnEspanol.de(titulos).let { t -> t.isNotEmpty() && t.any { ClasificadorIdioma.contiene(otras.palabras, it) } }
    }
}

/** Los títulos de España y de México que no dicen también el original o el inglés. */
internal object TitulosEnEspanol {

    /** Los del último título pedido: todos los enlaces de una búsqueda llevan el mismo. */
    @Volatile private var ultimos: Pair<TitulosTmdb, List<String>>? = null

    fun de(t: TitulosTmdb): List<String> = ultimos?.takeIf { it.first == t }?.second ?: calcular(t).also { ultimos = t to it }

    private fun calcular(t: TitulosTmdb): List<String> {
        val deFuera = listOfNotNull(t.original, t.en).map(::sinLetrasSueltas).filter { it.isNotEmpty() }
        // «君の名は。» no se puede comparar: sin el título inglés no se sabe si el de España es el mismo.
        if (deFuera.isEmpty()) return emptyList()
        return listOfNotNull(t.es, t.mx).filter { titulo ->
            val suyo = sinLetrasSueltas(titulo)
            suyo.isNotEmpty() && deFuera.none { ClasificadorIdioma.contiene(it, suyo) }
        }.map(::comoPalabras).distinct()
    }

    /** «SPY x FAMILY» y «SPY×FAMILY» son el mismo. */
    private fun sinLetrasSueltas(titulo: String): String = comoPalabras(titulo).split(' ').filter { it.length > 1 }.joinToString(" ")
}

/** Las marcas de la versión original. Se preparan la primera vez que hacen falta. */
internal object MarcasOriginal {

    /** Qué idiomas puede ser una bandera. La de la India vale por todos los suyos. */
    private val BANDERAS: Map<String, Set<String>> = buildMap {
        fun pon(paises: String, vararg idiomas: String) = paises.split(',').forEach { p ->
            put(p.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString(""), idiomas.toSet())
        }
        pon("GB,US,AU,NZ,IE", "en")
        pon("CA", "en", "fr")
        pon("ES", "es")
        pon("MX,AR,BO,CL,CO,CR,CU,DO,EC,GT,HN,NI,PA,PE,PR,PY,SV,UY,VE", "es")
        pon("JP", "ja"); pon("KR", "ko"); pon("CN,HK,TW", "zh"); pon("SG", "en", "zh")
        pon("FR", "fr"); pon("BE", "fr", "nl"); pon("CH", "de", "fr", "it"); pon("IT", "it"); pon("DE,AT", "de")
        pon("PT,BR", "pt"); pon("RU", "ru"); pon("UA", "uk"); pon("PL", "pl"); pon("CZ", "cs"); pon("SK", "sk"); pon("HU", "hu")
        pon("IN", "hi", "ta", "te", "ml", "kn", "bn", "pa", "mr"); pon("PK", "ur"); pon("BD", "bn")
        pon("TR", "tr"); pon("SE", "sv"); pon("DK", "da"); pon("NO", "no"); pon("FI", "fi"); pon("IS", "is"); pon("NL", "nl")
        pon("GR", "el"); pon("RO", "ro"); pon("BG", "bg"); pon("HR", "hr"); pon("RS", "sr"); pon("SI", "sl"); pon("IL", "he")
        pon("SA,AE,EG", "ar"); pon("IR", "fa"); pon("TH", "th"); pon("VN", "vi"); pon("ID", "id"); pon("MY", "ms"); pon("PH", "tl")
        pon("LT", "lt"); pon("LV", "lv"); pon("EE", "et"); pon("KZ", "kk")
    }

    /** Vacío si esa bandera no se conoce. */
    fun idiomas(bandera: String): Set<String> = BANDERAS[bandera].orEmpty()

    /** Un doblaje que no dice a qué idioma. */
    const val OTRO = "otro"

    /**
     * Las palabras enteras, sin acentos y en minúsculas, que dicen el idioma del audio. «MVO», «AVO» y «DVO» son las voces
     * superpuestas de las publicaciones rusas, y «Lektor», la de las polacas.
     */
    val PALABRAS: Map<String, String> = mapOf(
        "en" to "eng,english,ingles,inglese,anglais,englisch,angielski,ing",
        "es" to "castellano,espanol,spanish,spa,esp,cast,latino,lat,latin",
        "ru" to "rus,russian,ru,mvo,avo,dvo,pdub",
        "uk" to "ukr,ukrainian,ua",
        "it" to "ita,italian,italiano",
        "fr" to "french,truefrench,vff,vf2,vfq,vfi,vof,vf,fre,fra,francais",
        "de" to "german,ger,deu,deutsch",
        "pt" to "portuguese,portugues,dublado,por,ptbr",
        "pl" to "pl,polish,polski,lektor,pldub,dubpl",
        "hi" to "hindi,hin",
        "ta" to "tamil,tam",
        "te" to "telugu,tel",
        "ml" to "malayalam",
        "kn" to "kannada",
        "bn" to "bengali",
        "pa" to "punjabi",
        "cs" to "cz,czech,cze,cesky",
        "sk" to "sk,slovak",
        "hu" to "hun,hungarian,magyar",
        "tr" to "tur,turkish,turkce",
        "ja" to "jpn,japanese,jap,ja",
        "ko" to "kor,korean",
        "zh" to "chinese,mandarin,cantonese,chi,chs,cht,zho",
        "sv" to "swedish,swe",
        "da" to "danish",
        "no" to "norwegian",
        "fi" to "finnish",
        "nl" to "dutch,nld,gesproken",
        "el" to "greek",
        "ro" to "romanian",
        "bg" to "bulgarian,bul",
        "he" to "hebrew,heb",
        "ar" to "arabic,ara",
        "th" to "thai,tha",
        "vi" to "vietnamese,vie",
        "fa" to "persian,farsi",
        "lt" to "lithuanian",
        "lv" to "latvian",
        "kk" to "kaz",
        "ca" to "catalan,catala,valenciano",
        "gl" to "gallego,galego,galician",
        "eu" to "euskera,euskara,basque",
    ).flatMap { (idioma, palabras) -> palabras.split(',').map { it to idioma } }.toMap()

    /** Los códigos que solo valen en mayúsculas, porque en minúsculas son palabras. Los de tres letras, además, solo junto a otro idioma. */
    val CODIGOS: Map<String, String> = mapOf(
        "EN" to "en", "ES" to "es", "FR" to "fr", "IT" to "it", "DE" to "de", "PT" to "pt", "TR" to "tr", "KR" to "ko",
        "NL" to "nl", "BG" to "bg", "DK" to "da", "FI" to "fi", "SE" to "sv", "GR" to "el", "RO" to "ro",
        "CAT" to "ca", "GAL" to "gl", "EUS" to "eu",
    )

    /** Una palabra que habla de subtítulos, sola o pegada a un idioma («EngSub», «MultiSubs»). */
    val SUBTITULOS = Regex(
        """(?:multi|multiple|dual|nordic|eng|english|en|ita|fr|french|esp|spa|spanish|rus|ger|pl|e|m)?""" +
            """(?:subs?|subtitles?|subbed|subtitulos|subtitulad[oa]s?|sottotitoli|napisy|legendas?)|rosub.*"""
    )

    /** Lo que, delante de una de esas palabras y pegado a ella, también es de los subtítulos. */
    val ANTES_DE_SUBTITULOS: Set<String> =
        "multi,multiple,dual,nordic,eng,english,en,ita,fr,french,esp,spa,spanish,rus,ger,pl,e,m,lat,latino".split(',').toSet()

    /** Los idiomas que solo se dicen en una lista de subtítulos. */
    val EN_LISTA_DE_SUBTITULOS: Set<String> =
        "ara,bul,chi,cze,dan,deu,dut,eng,esp,fin,fra,fre,ger,gre,heb,hin,hrv,hun,ind,ita,jpn,kor,nld,nor,pol,por,rum,rus,spa,srp,swe,tha,tur,ukr,vie,es,en,fr,it,de,pt,br,ru,ja,jp,ko,zh,ar,nl,pl,multi"
            .split(',').toSet()

    /** Versión original con subtítulos: el idioma que va detrás es el de los subtítulos. */
    val CON_SUBTITULOS: Set<String> = setOf("vostfr", "subfrench", "vost", "vose", "vosi")

    /** «Multi», «Multi4», «Dual», «ML» (varios idiomas, en las publicaciones alemanas). */
    val VARIOS = Regex("""x?multi\d?|multiaudio|multilang\w*|dual|dualaudio|ml|[2-9]audios?""")

    /** Detrás de esto acaba el nombre: lo demás de la línea lo pone la fuente. */
    const val DE_LA_FUENTE = "👤🌱💾⚙🌐🎙💬🔍🔎"
}

/** Los [idiomas] que dice el nombre de un enlace, sin contar los de los subtítulos, y si dice que trae [varios]. */
internal class IdiomasDelNombre private constructor(val idiomas: Set<String>, val varios: Boolean) {

    companion object {

        /**
         * Lee el nombre palabra a palabra y una sola vez, porque hay cientos de enlaces y buscar cada
         * idioma por su lado costaría cuarenta pasadas. Un título pedido que contenga el nombre de un idioma no cuenta.
         */
        fun leer(texto: String, titulos: TitulosTmdb): IdiomasDelNombre {
            val pedidos = titulosDe(titulos)
            val salida = HashSet<String>(4)
            var varios = false
            sinTitulosDeOtraEscritura(texto, pedidos).lineSequence().forEach { linea ->
                val l = Linea(linea.substringBeforeFuente(), pedidos.enPalabras)
                l.leer(salida)
                varios = varios || l.varios
            }
            return IdiomasDelNombre(salida, varios)
        }

        private class Titulos(val de: TitulosTmdb, val enPalabras: List<List<String>>, val deOtraEscritura: List<String>)

        /** Los del último título pedido: todos los enlaces de una búsqueda llevan el mismo. */
        @Volatile private var ultimos: Titulos? = null

        private fun titulosDe(t: TitulosTmdb): Titulos = ultimos?.takeIf { it.de == t } ?: run {
            val todos = listOfNotNull(t.original, t.en, t.es, t.mx).distinct()
            Titulos(
                t,
                todos.map { titulo -> palabras(titulo).map { it.normal } }.filter { it.isNotEmpty() }.distinct().sortedByDescending { it.size },
                // En chino, japonés o coreano no hay espacios y el título puede ir pegado a otra cosa.
                todos.filter { titulo -> titulo.any { it.code in 0x2E80..0xD7A3 } },
            ).also { ultimos = it }
        }

        private fun sinTitulosDeOtraEscritura(texto: String, t: Titulos): String =
            t.deOtraEscritura.fold(texto) { s, titulo -> s.replace(titulo, " ") }

        private fun String.substringBeforeFuente(): String {
            var i = 0
            while (i < length) {
                val c = codePointAt(i)
                if (c > 0x2000 && MarcasOriginal.DE_LA_FUENTE.indexOf(String(Character.toChars(c))) >= 0) return substring(0, i)
                i += Character.charCount(c)
            }
            return this
        }

        private class Palabra(val desde: Int, val hasta: Int, val cruda: String, val normal: String)

        private fun deUnaPalabra(c: Char): Boolean = c.isLetterOrDigit() || c.category == CharCategory.NON_SPACING_MARK

        private fun palabras(texto: String): List<Palabra> {
            val salida = ArrayList<Palabra>()
            var i = 0
            while (i < texto.length) {
                if (!deUnaPalabra(texto[i])) { i++; continue }
                val desde = i
                while (i < texto.length && deUnaPalabra(texto[i])) i++
                val cruda = texto.substring(desde, i)
                // Una tilde suelta no es una palabra.
                val normal = if (cruda.all { it.code < 128 }) cruda.lowercase() else normalizar(cruda)
                if (normal.isNotEmpty()) salida += Palabra(desde, i, cruda, normal)
            }
            return salida
        }

        private val DEFINICION = Regex("""\d{3,4}p""")
        private val VEZ = Regex("""\d+x""")
        private val ENTRE_IDIOMAS = " ,/+:._-|"

        private class Linea(private val texto: String, titulos: List<List<String>>) {
            private val p = palabras(texto)

            /** Las que no cuentan: las de un título y las de los subtítulos. */
            private val fuera = BooleanArray(p.size)
            private val conMinusculas = texto.any { it.isLowerCase() }
            var varios = false
                private set

            init {
                titulos.forEach(::quitarTitulo)
                p.indices.forEach(::quitarSubtitulos)
            }

            private fun quitarTitulo(titulo: List<String>) {
                var i = 0
                while (i + titulo.size <= p.size) {
                    if (titulo.indices.all { p[i + it].normal == titulo[it] && !fuera[i + it] }) {
                        repeat(titulo.size) { fuera[i + it] = true }
                        i += titulo.size
                    } else {
                        i++
                    }
                }
            }

            private fun entre(i: Int): String = texto.substring(p[i].hasta, p[i + 1].desde)

            /** «Subs (Eng, Spa)», «Sub Rus Eng», «Eng Subs», «VOSE Castellano». */
            private fun quitarSubtitulos(i: Int) {
                val palabra = p[i].normal
                val versionOriginal = palabra in MarcasOriginal.CON_SUBTITULOS
                if (!versionOriginal && !("sub" in palabra || "napisy" == palabra || "legenda" in palabra || "sottot" in palabra)) return
                if (!versionOriginal && !MarcasOriginal.SUBTITULOS.matches(palabra)) return
                fuera[i] = true
                var j = i + 1
                val corchete = if (j < p.size) entre(i).trimStart(')', ']').trim().takeIf { it.length == 1 && it[0] in "([" } else null
                if (corchete != null) {
                    val fin = texto.indexOfAny(charArrayOf(')', ']'), p[j].desde).let { if (it < 0) texto.length else it }
                    while (j < p.size && p[j].desde < fin) fuera[j++] = true
                } else {
                    while (j < p.size && entre(j - 1).all { it in ENTRE_IDIOMAS } && deIdioma(j)) fuera[j++] = true
                }
                // «ITA ENG Sub ITA»: con la lista detrás, lo de delante es el audio.
                val conLista = j > i + 1
                if (versionOriginal || i == 0 || entre(i - 1).let { it.length > 1 || it.any { s -> s !in " ._-" } }) return
                val antes = p[i - 1].normal
                if (antes in MarcasOriginal.ANTES_DE_SUBTITULOS && (!conLista || antes == "multi" || antes == "multiple")) fuera[i - 1] = true
            }

            private fun deIdioma(j: Int): Boolean = p[j].normal in MarcasOriginal.PALABRAS || p[j].normal in MarcasOriginal.EN_LISTA_DE_SUBTITULOS

            fun leer(salida: MutableSet<String>) {
                p.indices.forEach { i ->
                    if (fuera[i]) return@forEach
                    val siguiente = p.getOrNull(i + 1)?.normal
                    val anterior = p.getOrNull(i - 1)?.normal
                    val palabra = p[i].normal
                    varios = varios || when {
                        palabra[0] in "mdx23456789" && MarcasOriginal.VARIOS.matches(palabra) -> true
                        // «German.DL.1080p». «WEB-DL» no lo es.
                        palabra == "dl" -> anterior != "web" && siguiente != null && DEFINICION.matches(siguiente)
                        palabra == "tri" -> siguiente == "audio"
                        // «2 audios», pero no «5.1 Audio».
                        palabra == "audio" || palabra == "audios" ->
                            anterior != null && anterior.length == 1 && anterior[0] in '2'..'9' && !(i >= 2 && entre(i - 2) == "." && deCanales(p[i - 2].normal))
                        else -> false
                    }
                    idioma(i, palabra, anterior, siguiente)?.let(salida::add)
                    if (p[i].cruda.any { it.code >= 128 }) escritura(p[i].cruda.lowercase(), salida)
                }
            }

            /** El «5» de «5.1» o de «DDP5.1», y no el final de «1080p.2.audios». */
            private fun deCanales(palabra: String): Boolean = palabra.last().isDigit() && palabra.getOrNull(palabra.length - 2)?.isDigit() != true

            private fun idioma(i: Int, palabra: String, anterior: String?, siguiente: String?): String? {
                // Un estudio de doblaje ruso.
                if (palabra == "cast" && anterior == "dream") return "ru"
                // «2xRus», «3xUkr».
                val sinVeces = if (palabra[0].isDigit()) palabra.replaceFirst(VEZ, "") else palabra
                MarcasOriginal.PALABRAS[sinVeces]?.let { return it }
                if (palabra == "org" && siguiente == "audio") return "hi"
                if (palabra == "dubbed" && siguiente != "eng" && siguiente != "english") return MarcasOriginal.OTRO
                if (palabra.length !in 2..3) return null
                if (palabra == "es" && anterior == "dts") return null
                MarcasOriginal.CODIGOS[p[i].cruda]?.let { if (conMinusculas && palabra.length == 2 || juntoAOtro(i)) return it }
                // «es-en», «en+es» en minúsculas.
                if (palabra == "es" || palabra == "en") {
                    val otro = if (palabra == "es") "en" else "es"
                    val junto = siguiente == otro && entre(i).trim() in SIGNOS || anterior == otro && entre(i - 1).trim() in SIGNOS
                    if (junto) return palabra
                }
                return null
            }

            /** En una línea toda en mayúsculas, «DE» o «ES» pueden ser palabras del título: solo valen junto a otro idioma. */
            private fun juntoAOtro(i: Int): Boolean = listOf(i - 1, i + 1).any { j ->
                j in p.indices && (p[j].normal in MarcasOriginal.PALABRAS || p[j].cruda in MarcasOriginal.CODIGOS) &&
                    entre(minOf(i, j)).trim().let { it.length <= 1 }
            }

            /** Lo que dicen las letras, para los nombres que no están en alfabeto latino. */
            private fun escritura(palabra: String, salida: MutableSet<String>) {
                var cirilicas = 0
                var ideogramas = 0
                palabra.forEach { c ->
                    when (c) {
                        in 'а'..'я', 'ё' -> { cirilicas++; if (cirilicas == 3) salida += "ru" }
                        'і', 'ї', 'є', 'ґ' -> salida += "uk"
                        'ł', 'ż', 'ź', 'ć' -> salida += "pl"
                        in '\u3040'..'\u30FF', in '\u31F0'..'\u31FF', in '\uFF66'..'\uFF9F' -> salida += "ja"
                        in '\uAC00'..'\uD7A3' -> salida += "ko"
                        in '\u3400'..'\u4DBF', in '\u4E00'..'\u9FFF', in '\uF900'..'\uFAFF' -> { ideogramas++; if (ideogramas == 2) salida += "zh" }
                    }
                }
            }
        }

        private val SIGNOS = setOf("-", "+")
    }
}
