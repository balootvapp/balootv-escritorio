package app.balootv.cerebro.reproduccion

import app.balootv.cerebro.fuentes.AudioCastellano
import app.balootv.cerebro.fuentes.AudioDelAnime
import app.balootv.cerebro.fuentes.ClasificadorIdioma
import app.balootv.cerebro.fuentes.Candidato
import app.balootv.cerebro.fuentes.Idioma
import java.text.Normalizer
import java.util.Locale

/** Una pista de audio o de subtítulos del vídeo, sin nada de Media3: [grupo] y [indice] la sitúan en el reproductor. */
data class Pista(
    val grupo: Int,
    val indice: Int,
    val idioma: String?,
    val nombre: String?,
    val codec: String? = null,
    val canales: Int? = null,
    val forzada: Boolean = false,
    /** La que el vídeo marca para ponerse sola. */
    val porDefecto: Boolean = false,
)

/** Subtítulos de fuera del vídeo (OpenSubtitles, o el `castellano.srt` de una descarga). */
data class SubtituloExterno(
    val id: String,
    val url: String,
    val idioma: String,
    /** El nombre de la publicación para la que se hizo («….1080p.WEB-DL…-GRUPO»), si el proveedor lo da. */
    val publicacion: String? = null,
    /** El proveedor dice que casa con la huella de esta copia. */
    val casaHuella: Boolean = false,
    /** El proveedor lo marca como traducción automática o por inteligencia artificial. */
    val automaticaProveedor: Boolean = false,
    /** Lo que dice su texto, si se ha bajado y leído ([SubtitulosDeFuera]). */
    val lectura: Lectura? = null,
    /** Casa con la copia que suena, por la huella o por el nombre de la publicación ([SubtitulosDeFuera.ordenar]). */
    val casaCopia: Boolean = false,
    /** Dónde quedó guardado su texto en el aparato, si se bajó (el reproductor lo abre de ahí, sin volver a bajarlo). */
    val fichero: String? = null,
) {
    /** Traducción automática, por la marca del proveedor o por su texto. */
    val automatica: Boolean get() = automaticaProveedor || lectura?.automatica == true

    /** Latino por su texto (o por el nombre, si lo dice). */
    val latino: Boolean get() = lectura?.variante == Variante.LATINO || !SubtitulosCastellano.esCastellano(idioma, publicacion)

    /**
     * Vale como «Castellano»: leído, no latino ni automático, y completo (los forzados o un trozo no). Uno que no se ha
     * podido leer no se pone solo (regla común: mejor sin subtítulos que con unos latinos o automáticos).
     */
    val castellano: Boolean get() = lectura != null && !latino && !automatica && lectura.completa
}

/**
 * Lo apartado: una pista del vídeo o un descargado que dice «castellano» pero es traducción automática. Lo latino no
 * se aparta: no se ofrece (regla común).
 */
data class Apartado(val pista: Pista? = null, val externo: SubtituloExterno? = null)

/** Lo que ofrece la hoja de subtítulos: castellano de España y, apartado al final, lo automático. Nada latino. */
data class OpcionesSubtitulos(
    val forzados: Pista?,
    val completoInterno: Pista?,
    val completoExterno: SubtituloExterno?,
    /** Las demás pistas en castellano sin marca de forzados: por si la primera no es la completa. */
    val otrosInternos: List<Pista> = emptyList(),
    /** Los demás descargados en castellano, para probar otro sin salir del vídeo (en orden: el mejor primero). */
    val otrosExternos: List<SubtituloExterno> = emptyList(),
    /** Traducciones automáticas: al final, nunca se eligen solas. */
    val apartados: List<Apartado> = emptyList(),
)

/**
 * Subtítulos en castellano y nada más (tele, `SubtitulosCastellano.kt`, 67ccf83). Muchas pistas latinas van como
 * «spa»/«es» a secas: decide el nombre («Latino», «LAT», «Latinoamérica», «México») o la región (es-419, es-MX…).
 */
object SubtitulosCastellano {

    private val CODIGOS = setOf("es", "spa", "spn", "esp", "es-es", "spa-es", "castellano", "spanish")
    // "Latin American", "Spanish (Latin America)": así llaman a la pista latina los discos y las plataformas.
    private val LATINO = Regex("""\blat(?:ino|inoamerica(?:no)?|am|am\.|in)?\b|latinoamerica|mexic|\b419\b""")
    private val FORZADOS = Regex("forzad|forced")
    private val COMPLETOS = Regex("complet|full|sdh|sordos|\\bcc\\b")

    fun esCastellano(idioma: String?, nombre: String?): Boolean {
        val codigo = idioma?.trim()?.lowercase()?.replace('_', '-') ?: return false
        if (codigo !in CODIGOS) return false
        return !LATINO.containsMatchIn(normalizar(nombre.orEmpty()))
    }

    /**
     * [lecturas]: lo leído del texto de las pistas del vídeo (por `grupo:indice`, ver [clave]); una que resulta latina
     * deja de contar y no se ofrece, y una automática va a [OpcionesSubtitulos.apartados]. Las de imagen (PGS) no se
     * leen: se fían de su etiqueta. De los [externos], los que valen como castellano en su orden ([SubtitulosDeFuera]
     * ya los ordena: primero los que casan con la copia), y apartados los automáticos que no se sabe que sean latinos.
     * Lo latino, por la etiqueta, el nombre o el texto, no sale en ningún sitio (regla común).
     */
    fun opciones(
        internas: List<Pista>,
        externos: List<SubtituloExterno>,
        lecturas: Map<String, Lectura> = emptyMap(),
    ): OpcionesSubtitulos {
        // Forzados y completos se deciden con todas las castellanas por etiqueta; lo que la lectura aparta se quita
        // después, para que unos forzados no pasen a ser los completos al apartar la pista completa.
        val castellanas = internas.filter { esCastellano(it.idioma, it.nombre) }
        val latinas = castellanas.filter { lecturas[clave(it)]?.variante == Variante.LATINO }.toSet()
        val apartadosInternos = castellanas.filter { it !in latinas && lecturas[clave(it)]?.automatica == true }.map { Apartado(pista = it) }
        // Fuera de «Castellano»: lo automático (apartado) y lo latino (que no sale).
        val apartadas = latinas + apartadosInternos.mapNotNull { it.pista }
        val sinMarca = castellanas.filterNot(::esForzada)
        // Muchas copias traen dos pistas en castellano sin nombre ni marca: la primera, la
        // que se pone sola, son los forzados, y la otra los completos. Visto en una tablet:
        // «Castellano» ponía la de forzados y no salía nada.
        val forzadosSinMarca = sinMarca.takeIf { castellanas.none(::esForzada) && it.size >= 2 }
            ?.let { varias -> varias.firstOrNull { it.porDefecto } ?: varias.first() }
            ?.takeIf { !COMPLETOS.containsMatchIn(normalizar(it.nombre.orEmpty())) }
        val completas = sinMarca.filter { it != forzadosSinMarca && it !in apartadas }
        // Si el nombre no las distingue (todas iguales o sin nombre), la completa suele ser la última (se ha visto
        // una segunda de tres sin una línea en los diálogos). Si los nombres
        // difieren («Completos», «SDH»), la primera, como siempre. Las demás quedan a mano en la hoja.
        val indistinguibles = completas.size >= 2 && completas.map { normalizar(it.nombre.orEmpty()) }.distinct().size == 1
        val completa = if (indistinguibles) completas.last() else completas.firstOrNull()
        // Los que casan con la copia, primero; entre iguales, el que su texto dice castellano antes que el que no lo
        // deja claro; y si no, el orden del proveedor (sortedWith es estable).
        val buenos = externos.filter { it.castellano }
            .sortedWith(compareBy({ !it.casaCopia }, { it.lectura?.variante != Variante.CASTELLANO }))
        val apartadosExternos = externos.filter { it.lectura != null && it.automatica && !it.latino }.map { Apartado(externo = it) }
        return OpcionesSubtitulos(
            forzados = (castellanas.firstOrNull(::esForzada) ?: forzadosSinMarca)?.takeIf { it !in apartadas },
            completoInterno = completa,
            completoExterno = buenos.firstOrNull(),
            otrosInternos = completas.filter { it != completa },
            otrosExternos = buenos.drop(1),
            apartados = apartadosInternos + apartadosExternos,
        )
    }

    /** La clave de una pista del vídeo para [opciones]: `grupo:indice`. */
    fun clave(p: Pista): String = "${p.grupo}:${p.indice}"

    fun esForzada(p: Pista): Boolean = p.forzada || FORZADOS.containsMatchIn(normalizar(p.nombre.orEmpty()))

    // Media3 («application/pgs», «application/vobsub», «application/dvbsubs») y mpv («hdmv_pgs_subtitle»,
    // «dvd_subtitle», «dvb_subtitle»).
    private val IMAGEN = Regex("pgs|vobsub|dvbsub|dvd_sub|dvb_sub")

    /** Una pista de subtítulos de imagen: no da líneas que leer. */
    fun esImagen(p: Pista): Boolean = IMAGEN.containsMatchIn(p.codec.orEmpty().lowercase())

    /**
     * Las pistas del vídeo cuyo texto se lee aunque no estén en pantalla: las que valdrían como
     * «Castellano · del vídeo» (castellanas por la etiqueta y sin marca de forzados), de texto y aún sin leer; la que
     * se pondría como completa, primero. Así una pista «Castellano» de traductor se aparta sin que nadie la ponga.
     */
    fun porLeer(internas: List<Pista>, lecturas: Map<String, Lectura> = emptyMap()): List<Pista> {
        val o = opciones(internas, emptyList(), lecturas)
        return (listOfNotNull(o.completoInterno) + o.otrosInternos).filter { clave(it) !in lecturas && !esImagen(it) }
    }
}

/** La pista de audio que se pone al empezar (null: la que traiga el vídeo) y si es castellano. */
data class AudioInicial(val pista: Pista?, val castellano: Boolean)

/** Qué subtítulos se ponen al empezar. */
enum class Subtitulos { NINGUNO, FORZADOS, CASTELLANO_INTERNO, CASTELLANO_EXTERNO }

/**
 * Lo que se pone solo al empezar: el audio en castellano de España si lo hay (aunque el vídeo diga «und», lo dicen su
 * nombre o el de la fuente); con él, los forzados en castellano si existen. Si no hay audio en castellano (versión
 * original, anime), subtítulos completos en castellano: los del vídeo y, si no, los de OpenSubtitles.
 */
object EleccionPistas {

    fun audio(pistas: List<Pista>, textoFuente: String?, idiomaFuente: Idioma? = null): Pista? {
        val castellanas = pistas.filter { AudioCastellano.esCastellano(it.idioma, it.nombre, textoFuente, idiomaFuente) }
        // Entre varias en español, primero la que se dice de España: una «spa» sin nombre puede ser la latina (un
        // remux traía dos «spa» sin nombre, latinas las dos, y otro la castellana detrás de una «spa» a secas). Luego,
        // la de más canales (la 5.1 antes que la estéreo de comentarios); a igualdad, la primera.
        return castellanas.maxWithOrNull(
            compareBy<Pista>({ AudioCastellano.deEspana(it.idioma, it.nombre) }, { it.canales ?: 0 }).thenBy { -it.indice }
        )
    }

    /**
     * El audio con el que se empieza. En anime, el japonés aunque el vídeo traiga castellano (que queda a mano en el
     * selector de audio), y por eso subtítulos completos; si no hay pista japonesa reconocible, la que ponga el vídeo.
     * Con «Audio del anime» en castellano ([audioAnime]), la castellana si el vídeo la trae y, si no, lo mismo.
     * Fuera del anime, [audio]. [castellano] dice si lo que suena es castellano (decide los subtítulos).
     */
    fun alEmpezar(
        pistas: List<Pista>,
        textoFuente: String?,
        anime: Boolean,
        idiomaFuente: Idioma? = null,
        audioAnime: AudioDelAnime = AudioDelAnime.JAPONES,
    ): AudioInicial {
        if (anime && audioAnime == AudioDelAnime.CASTELLANO) castellanaDelAnime(pistas, textoFuente)?.let { return AudioInicial(it, castellano = true) }
        if (anime) return AudioInicial(pistas.filter(::esJapones).maxByOrNull { it.canales ?: 0 }, castellano = false)
        val c = audio(pistas, textoFuente, idiomaFuente)
        return AudioInicial(c, castellano = c != null)
    }

    /**
     * La pista castellana de un anime: la que lo dice (idioma o nombre), nunca la japonesa ni la latina. Lo que diga la
     * publicación solo cuenta con una única pista sin idioma (un doblaje; su nombre puede ser técnico, «Stereo», pero no
     * otro idioma), y con la regla estricta del anime
     * ([ClasificadorIdioma.audioCastellanoExplicito]): «Sub Castellano» son subtítulos, no audio.
     */
    private fun castellanaDelAnime(pistas: List<Pista>, textoFuente: String?): Pista? {
        val publicacion = textoFuente?.let { Candidato(it, "", true, null, null, null, null) }
        // En una publicación latina, una pista «spa» a secas puede ser la latina: solo vale la que se diga de España
        // (regla común, sección 3).
        val latina = publicacion != null && ClasificadorIdioma.diceLatino(publicacion)
        val dichas = pistas.filter {
            !esJapones(it) && AudioCastellano.esCastellano(it.idioma, it.nombre, null) && (!latina || deEspana(it))
        }
        if (dichas.isNotEmpty()) return dichas.maxByOrNull { it.canales ?: 0 }
        val unica = pistas.singleOrNull() ?: return null
        val sinIdioma = unica.idioma?.trim()?.lowercase().orEmpty() in AudioCastellano.SIN_IDIOMA &&
            !OTRO_IDIOMA.containsMatchIn(unica.nombre.orEmpty())
        publicacion ?: return null
        return unica.takeIf { sinIdioma && ClasificadorIdioma.audioCastellanoExplicito(publicacion) }
    }

    private val DE_ESPANA = Regex("castellano|espa[nñ]a|\\bspain\\b", RegexOption.IGNORE_CASE)

    private fun deEspana(p: Pista): Boolean =
        p.idioma?.trim()?.lowercase() in setOf("es-es", "spa-es") || DE_ESPANA.containsMatchIn(p.nombre.orEmpty())

    private val OTRO_IDIOMA = Regex("japon|japanese|english|ingl[eé]s|latin|french|franc[eé]s|german|alem[aá]n|italian|italiano", RegexOption.IGNORE_CASE)

    private val JAPONES = Regex("japon|japanese|\\bjpn?\\b", RegexOption.IGNORE_CASE)

    fun esJapones(p: Pista): Boolean {
        val codigo = p.idioma?.trim()?.lowercase()?.substringBefore('-')
        return codigo == "ja" || codigo == "jpn" || codigo == "jp" || JAPONES.containsMatchIn(p.nombre.orEmpty())
    }

    fun subtitulos(audioCastellano: Boolean, opciones: OpcionesSubtitulos): Subtitulos = when {
        audioCastellano -> if (opciones.forzados != null) Subtitulos.FORZADOS else Subtitulos.NINGUNO
        opciones.completoInterno != null -> Subtitulos.CASTELLANO_INTERNO
        opciones.completoExterno != null -> Subtitulos.CASTELLANO_EXTERNO
        opciones.forzados != null -> Subtitulos.FORZADOS
        else -> Subtitulos.NINGUNO
    }
}

/** «Castellano · DTS 5.1»: cómo se nombra una pista de audio en la hoja (tele, `EtiquetaPista.kt`, 67ccf83). */
object EtiquetaPista {

    private val ESPANA = Locale.forLanguageTag("es-ES")
    private val LATINO = Regex("latin|\\blat\\b|mexic|419", RegexOption.IGNORE_CASE)
    private val CANALES = Regex("""\b[1-7]\.[01]\b""")
    private const val JAPONES = "Japonés"

    /**
     * [japonesSiNoSeSabe]: en anime con una sola pista de audio, la que no dice idioma ni es castellano es el japonés
     * que dice la línea de la fuente (en vez de «Pista 1», que no casa con lo que pone arriba).
     */
    fun audio(p: Pista, textoFuente: String? = null, japonesSiNoSeSabe: Boolean = false): String {
        val nombre = p.nombre.orEmpty()
        val idioma = idioma(p.idioma, nombre)
            ?: if (AudioCastellano.esCastellano(p.idioma, p.nombre, textoFuente)) "Castellano"
            else if (japonesSiNoSeSabe && nombre.isBlank()) JAPONES
            else return nombre.ifBlank { "Pista ${p.indice + 1}" }
        val formato = listOfNotNull(
            codec(p.codec) ?: codec(nombre.lowercase()),
            canales(p.canales) ?: CANALES.find(nombre)?.value?.let { if (it == "2.0") "estéreo" else it },
        ).joinToString(" ")
        return if (formato.isEmpty()) idioma else "$idioma · $formato"
    }

    /**
     * Las etiquetas de [pistas] para el selector de audio, sin dos iguales: a las repetidas se les añade el nombre que
     * da el vídeo si las distingue («Inglés · AC-3 5.1 · Comentarios») y, si aun así se repiten, un número por orden
     * («Inglés · Opus 5.1 (2)»).
     */
    fun audios(pistas: List<Pista>, textoFuente: String? = null, japonesSiNoSeSabe: Boolean = false): List<String> {
        val base = pistas.map { audio(it, textoFuente, japonesSiNoSeSabe) }
        val conNombre = base.mapIndexed { i, b ->
            val nombre = pistas[i].nombre?.trim().orEmpty()
            if (base.count { it == b } > 1 && nombre.isNotEmpty() && !b.contains(nombre, ignoreCase = true)) "$b · $nombre" else b
        }
        val vistas = mutableMapOf<String, Int>()
        return conNombre.map { e ->
            val n = (vistas[e] ?: 0) + 1
            vistas[e] = n
            if (n == 1) e else "$e ($n)"
        }
    }

    /** «Castellano AC-3»: idioma y códec, para la línea de la fuente que suena. Null si no se sabe el idioma. */
    fun corta(p: Pista, textoFuente: String? = null, japonesSiNoSeSabe: Boolean = false): String? {
        val nombre = p.nombre.orEmpty()
        val idioma = idioma(p.idioma, nombre)
            ?: if (AudioCastellano.esCastellano(p.idioma, p.nombre, textoFuente)) "Castellano"
            else if (japonesSiNoSeSabe && nombre.isBlank()) JAPONES else return null
        return listOfNotNull(idioma, codec(p.codec) ?: codec(nombre.lowercase())).joinToString(" ")
    }

    private fun idioma(codigo: String?, nombre: String): String? {
        val c = codigo?.trim()?.lowercase()?.takeIf { it.isNotEmpty() && it != "und" } ?: return null
        if (c.startsWith("es") || c == "spa") return if (LATINO.containsMatchIn(nombre) || c.length > 3 && c != "es-es") "Latino" else "Castellano"
        val nombreIdioma = Locale.forLanguageTag(c).getDisplayLanguage(ESPANA)
        if (nombreIdioma.isBlank() || nombreIdioma.equals(c, ignoreCase = true)) return null
        return nombreIdioma.replaceFirstChar { it.titlecase(ESPANA) }
    }

    private fun codec(mime: String?): String? {
        val m = mime?.lowercase() ?: return null
        return when {
            "eac3" in m || "e-ac-3" in m -> "E-AC-3"
            "ac3" in m || "ac-3" in m -> "AC-3"
            "true-hd" in m || "truehd" in m -> "TrueHD"
            "dts-hd" in m || "dts.hd" in m -> "DTS-HD"
            "dts" in m -> "DTS"
            "mp4a" in m || "aac" in m -> "AAC"
            "opus" in m -> "Opus"
            "flac" in m -> "FLAC"
            else -> null
        }
    }

    private fun canales(n: Int?): String? = when (n) {
        null, 0, -1 -> null
        1 -> "mono"
        2 -> "estéreo"
        6 -> "5.1"
        8 -> "7.1"
        else -> "$n canales"
    }
}

private fun normalizar(texto: String): String =
    Normalizer.normalize(texto.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
