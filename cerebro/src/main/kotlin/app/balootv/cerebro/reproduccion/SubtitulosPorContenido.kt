package app.balootv.cerebro.reproduccion

import app.balootv.cerebro.fuentes.AudioLatino
import app.balootv.cerebro.fuentes.Candidato
import app.balootv.cerebro.fuentes.ClasificadorIdioma
import app.balootv.cerebro.fuentes.Idioma
import app.balootv.cerebro.fuentes.QueEspanol
import app.balootv.cerebro.fuentes.TitulosTmdb
import app.balootv.cerebro.fuentes.normalizar
import app.balootv.cerebro.idioma.IdiomaAplicacion
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.idioma.IdiomaPista
import app.balootv.cerebro.textos.Frases

/** En qué idioma se ve un vídeo y en cuál está la aplicación. Se fija al abrirlo y no cambia aunque se cambien los ajustes. */
data class IdiomasDelVideo(val contenido: IdiomaContenido, val aplicacion: IdiomaAplicacion) {
    /** Si los subtítulos que se buscan son los ingleses. */
    internal val enIngles: Boolean get() = contenido == IdiomaContenido.VERSION_ORIGINAL && aplicacion == IdiomaAplicacion.INGLES
}

/**
 * Lo que cambia de unos subtítulos a otros según lo que se busca (Android TV, `ReglasSubtitulos` en `ReglasContenido.kt`,
 * d5cc04fe). Viendo en castellano manda siempre [SubtitulosCastellano], que sigue como estaba, y aquí solo se dice cuáles son.
 */
internal sealed interface ReglasSubtitulos {

    /** Si unos subtítulos están en este idioma, sea cual sea su región, por su código. */
    fun esDelIdioma(idioma: String?): Boolean = SubtitulosPorContenido.esEspanol(idioma)

    /** Si lo que se lee de su texto dice algo. Las palabras que se miran y las señales de traducción automática son del español. */
    val textoEnEspanol: Boolean get() = true

    /** Si una pista del vídeo se ofrece, por su idioma y su nombre. */
    fun esSubtitulo(idioma: String?, nombre: String?): Boolean

    /** Lo mismo de unos de fuera, cuyo nombre lleva el de la publicación. */
    fun esSubtituloDeFuera(idioma: String?, nombre: String?): Boolean = esSubtitulo(idioma, nombre)

    /** Si, leído el texto, son de la variante que no se ofrece. */
    fun textoApartado(variante: Variante): Boolean = false

    /** Si, leído el texto, son del español que solo se pone a falta del otro. Se siguen ofreciendo, pero se cambian si hay unos mejores. */
    fun textoAjeno(variante: Variante): Boolean = textoApartado(variante)

    /** Si, leído el texto, son de la variante que se busca. */
    fun textoConfirmado(variante: Variante): Boolean

    /**
     * Qué español son. Manda lo que dice su texto ([leida]) y, si no aclara o no se ha leído, su código y su nombre. [deFuera]:
     * el nombre lleva el de la publicación, donde una palabra suelta puede ser del título.
     */
    fun variante(idioma: String?, nombre: String?, leida: Variante?, deFuera: Boolean): Variante

    /** Qué español llevan las pistas que no dicen cuál son, por el nombre del [fichero]. */
    fun varianteDelFichero(fichero: String?): Variante = Variante.NO_SE_SABE

    /** Van delante los de más puesto. */
    fun puesto(variante: Variante): Int

    /** Si el código dice que son justo de la región que se busca. A igualdad de lo demás, van delante. */
    fun deAqui(idioma: String?): Boolean

    /** Cómo se llaman en la lista unos completos de esa [variante]. */
    fun nombre(variante: Variante): String

    /** Si se deja de bajar de fuera en cuanto hay uno leído de la variante que se busca. */
    val bastaUnoConfirmado: Boolean

    data object Castellano : ReglasSubtitulos {
        override fun esSubtitulo(idioma: String?, nombre: String?): Boolean = SubtitulosCastellano.esCastellano(idioma, nombre)
        override fun textoApartado(variante: Variante): Boolean = variante == Variante.LATINO
        override fun textoConfirmado(variante: Variante): Boolean = variante == Variante.CASTELLANO
        override fun variante(idioma: String?, nombre: String?, leida: Variante?, deFuera: Boolean): Variante = Variante.CASTELLANO
        override fun puesto(variante: Variante): Int = 0
        override fun deAqui(idioma: String?): Boolean = SubtitulosDeFuera.deEspana(idioma)
        override fun nombre(variante: Variante): String = FrasesPistas.CASTELLANO
        override val bastaUnoConfirmado: Boolean get() = false
    }

    /** Valen todos los españoles y los latinos solo van delante. Equivocarse no quita ninguno, solo cambia el orden y el nombre. */
    data object Latino : ReglasSubtitulos {
        override fun esSubtitulo(idioma: String?, nombre: String?): Boolean = esDelIdioma(idioma)
        override fun textoConfirmado(variante: Variante): Boolean = variante == Variante.LATINO
        override fun variante(idioma: String?, nombre: String?, leida: Variante?, deFuera: Boolean): Variante =
            leida?.takeIf { it != Variante.NO_SE_SABE } ?: SubtitulosPorContenido.dicha(idioma, nombre, deFuera)
        override fun puesto(variante: Variante): Int = when (variante) {
            Variante.LATINO -> 2
            Variante.NO_SE_SABE -> 1
            Variante.CASTELLANO -> 0
        }
        override fun deAqui(idioma: String?): Boolean = SubtitulosPorContenido.dicha(idioma, null, deFuera = true) == Variante.LATINO
        /** «Latino» solo si se sabe. Los de España también son «Español», porque aquí no se busca distinguirlos. */
        override fun nombre(variante: Variante): String = if (variante == Variante.LATINO) FrasesPistas.LATINO else FrasesPistas.ESPANOL
        override val bastaUnoConfirmado: Boolean get() = true
    }

    /**
     * Los españoles de la versión original. Ahí son para entender lo que se oye, así que valen los de cualquier sitio, primero los de la
     * región de la aplicación ([propia]) y, si solo hay de la otra, esos. Cada uno se llama como lo que es.
     */
    class Espanol private constructor(private val propia: Variante) : ReglasSubtitulos {
        override fun esSubtitulo(idioma: String?, nombre: String?): Boolean = esDelIdioma(idioma)
        override fun textoAjeno(variante: Variante): Boolean = variante != propia && variante != Variante.NO_SE_SABE
        override fun textoConfirmado(variante: Variante): Boolean = variante == propia
        override fun variante(idioma: String?, nombre: String?, leida: Variante?, deFuera: Boolean): Variante =
            Latino.variante(idioma, nombre, leida, deFuera)
        override fun varianteDelFichero(fichero: String?): Variante = SubtitulosPorContenido.delFichero(fichero)
        override fun puesto(variante: Variante): Int = when (variante) {
            propia -> 2
            Variante.NO_SE_SABE -> 1
            else -> 0
        }
        override fun deAqui(idioma: String?): Boolean = if (propia == Variante.LATINO) Latino.deAqui(idioma) else Castellano.deAqui(idioma)
        override fun nombre(variante: Variante): String = when (variante) {
            Variante.LATINO -> FrasesPistas.LATINO
            Variante.CASTELLANO -> FrasesPistas.CASTELLANO
            Variante.NO_SE_SABE -> FrasesPistas.ESPANOL
        }
        override val bastaUnoConfirmado: Boolean get() = propia == Variante.LATINO

        /**
         * Los del vídeo van antes que los de fuera, que pueden ir desacompasados, salvo que sean de la otra región y fuera los haya
         * mejores. Con la aplicación en latino también se adelantan los que se sabe que son latinos a unos del vídeo que no dicen cuáles
         * son. En castellano no, porque «español» a secas siempre ha contado como de España.
         */
        fun externoPrimero(dentro: Variante, fuera: Variante): Boolean =
            (textoAjeno(dentro) || propia == Variante.LATINO) && puesto(fuera) > puesto(dentro)

        companion object {
            val DE_ESPANA = Espanol(Variante.CASTELLANO)
            val DE_AMERICA = Espanol(Variante.LATINO)
        }
    }

    /** Los ingleses, vengan de donde vengan. De su texto solo cuenta si está entero. */
    data object Ingles : ReglasSubtitulos {
        private val CODIGOS = setOf("english", "ingles", "ing")

        /** En anime, la pista que solo traduce carteles y canciones; y la de los comentarios del director. */
        private val NO_ES_EL_DIALOGO = Regex("""\bsigns?\b|\bsongs?\b|karaoke|comment""")
        private val FORZADOS = Regex("forced|forzad")
        private val PARA_SORDOS = Regex("""\bsdh\b|\bcc\b|hearing""")

        override fun esDelIdioma(idioma: String?): Boolean {
            val codigo = idioma?.trim()?.lowercase()?.replace('_', '-') ?: return false
            return codigo in CODIGOS || IdiomaPista.grupo(codigo) == "en"
        }
        override val textoEnEspanol: Boolean get() = false
        override fun esSubtitulo(idioma: String?, nombre: String?): Boolean = esDelIdioma(idioma) && !noEsElDialogo(nombre)
        /** En el nombre de una publicación, «Song» puede ser del título. */
        override fun esSubtituloDeFuera(idioma: String?, nombre: String?): Boolean = esDelIdioma(idioma)
        override fun textoConfirmado(variante: Variante): Boolean = true
        override fun variante(idioma: String?, nombre: String?, leida: Variante?, deFuera: Boolean): Variante = Variante.NO_SE_SABE
        override fun puesto(variante: Variante): Int = 0
        override fun deAqui(idioma: String?): Boolean = false
        override fun nombre(variante: Variante): String = FrasesPistas.idioma("en")
        override val bastaUnoConfirmado: Boolean get() = true

        fun noEsElDialogo(nombre: String?): Boolean = NO_ES_EL_DIALOGO.containsMatchIn(normalizar(nombre.orEmpty()))
        fun forzada(p: Pista): Boolean = p.forzada || FORZADOS.containsMatchIn(normalizar(p.nombre.orEmpty()))
        fun paraSordos(p: Pista): Boolean = diceParaSordos(p.nombre)
        fun diceParaSordos(nombre: String?): Boolean = PARA_SORDOS.containsMatchIn(normalizar(nombre.orEmpty()))
    }

    companion object {
        fun de(idiomas: IdiomasDelVideo): ReglasSubtitulos = when (idiomas.contenido) {
            IdiomaContenido.CASTELLANO -> Castellano
            IdiomaContenido.LATINO -> Latino
            IdiomaContenido.VERSION_ORIGINAL -> when (idiomas.aplicacion) {
                IdiomaAplicacion.CASTELLANO -> Espanol.DE_ESPANA
                IdiomaAplicacion.LATINO -> Espanol.DE_AMERICA
                IdiomaAplicacion.INGLES -> Ingles
            }
        }
    }
}

/** Lo que dice el panel cuando no hay subtítulos completos: [titulo] y, si se sabe, [porque]. */
data class SinSubtitulos(val titulo: String, val porque: String?)

/** Lo que les pasa a los de fuera que se han mirado, todos juntos. */
enum class DescarteSubtitulos {
    LATINOS, AUTOMATICOS, INCOMPLETOS, LATINOS_AUTOMATICOS, LATINOS_INCOMPLETOS, AUTOMATICOS_INCOMPLETOS, TODO;

    companion object {
        fun de(latinos: Boolean, automaticos: Boolean, incompletos: Boolean): DescarteSubtitulos = when {
            latinos && automaticos -> if (incompletos) TODO else LATINOS_AUTOMATICOS
            latinos -> if (incompletos) LATINOS_INCOMPLETOS else LATINOS
            automaticos -> if (incompletos) AUTOMATICOS_INCOMPLETOS else AUTOMATICOS
            else -> INCOMPLETOS
        }
    }
}

/**
 * Los subtítulos según lo que se busca (Android TV, `SubtitulosCastellano.kt`, `SubtitulosLatino.kt`, `SubtitulosEspanol.kt`,
 * `SubtitulosIngles.kt` y `OrdenSubtitulos.kt`, d5cc04fe). Viendo en castellano se pregunta a [SubtitulosCastellano] y a
 * [SubtitulosDeFuera], que siguen decidiendo lo mismo que antes.
 */
internal object SubtitulosPorContenido {

    // «ea» y «spl» son los códigos de algunas fuentes para el español de América.
    private val ESPANOL = setOf("es", "spa", "spn", "esp", "castellano", "spanish", "espanol", "español", "ea", "spl")
    private val DE_AMERICA = setOf("ea", "spl", "es-lat", "spa-lat")

    /**
     * En el nombre de una publicación «Mexico», «America» o «Latin» pueden ser del título, y hace falta algo más claro que en el
     * nombre de una pista.
     */
    private val LATINO = Regex("""\blatino|\blatam\b|\blatin\W{0,2}americ|\bhispanoameric|\b(?:spanish|espanol)\W{0,3}(?:latin|lat\b|mexic)""")
    private val ESPANA = Regex("""castellano|castilian|\b(?:spanish|espanol)\W{0,3}(?:de )?(?:spain|espana|europe)""")
    private val AUTOMATICA_EN_NOMBRE = Regex(
        """machine[ ._-]?translat|auto[ ._-]?translat|ai[ ._-]translat|\bdeepl\b|google[ ._-]?translat|traduccion[ ._-]automatica""",
    )
    private val COMPLETOS = Regex("""complet|full|sdh|sordos|\bcc\b""")

    /** Si el código dice español, de donde sea (es, spa, es-419, es-MX…). */
    fun esEspanol(idioma: String?): Boolean {
        val c = idioma?.trim()?.lowercase()?.replace('_', '-') ?: return false
        return c in ESPANOL || IdiomaPista.grupo(c) == "es"
    }

    /** Qué español dicen ser por el código y el nombre, sin leer el texto. */
    fun dicha(idioma: String?, nombre: String?, deFuera: Boolean): Variante {
        val codigo = idioma?.trim()?.lowercase()?.replace('_', '-').orEmpty()
        val norma = when {
            codigo in DE_AMERICA -> "es-419"
            SubtitulosDeFuera.deEspana(codigo) || codigo == "castellano" -> "es-es"
            IdiomaPista.grupo(codigo) == "es" -> codigo
            else -> "es"
        }
        return when (AudioLatino.que(norma, if (deFuera) loClaro(nombre) else nombre)) {
            QueEspanol.LATINO -> Variante.LATINO
            QueEspanol.CASTELLANO -> Variante.CASTELLANO
            else -> Variante.NO_SE_SABE
        }
    }

    private fun loClaro(nombre: String?): String {
        val n = normalizar(nombre.orEmpty()).replace('_', ' ')
        return listOfNotNull("latino".takeIf { LATINO.containsMatchIn(n) }, "castellano".takeIf { ESPANA.containsMatchIn(n) }).joinToString(" ")
    }

    /** El último leído, porque la lista lo pregunta cada vez que se pinta. */
    @Volatile
    private var ultimo: Pair<String, Variante>? = null

    fun delFichero(fichero: String?): Variante {
        if (fichero.isNullOrBlank()) return Variante.NO_SE_SABE
        ultimo?.takeIf { it.first == fichero }?.let { return it.second }
        val idioma = ClasificadorIdioma.clasificar(Candidato(fichero, "", true, null, null, null, null), TitulosTmdb(), IdiomaContenido.LATINO)
        val variante = when (idioma) {
            Idioma.LATINO -> Variante.LATINO
            Idioma.CASTELLANO_SEGURO -> Variante.CASTELLANO
            else -> Variante.NO_SE_SABE
        }
        ultimo = fichero to variante
        return variante
    }

    /** Lo que dice el texto de unos subtítulos. En inglés, solo si está entero. */
    fun lectura(l: Lectura, reglas: ReglasSubtitulos): Lectura =
        if (reglas.textoEnEspanol) l else l.copy(variante = Variante.NO_SE_SABE, automatica = false)

    // ── Los de fuera ────────────────────────────────────────────────────────────────────────────────────────────

    /** Lo que se mira para decidir por el nombre: la fuente, el id y la publicación. */
    private fun nombre(s: SubtituloExterno): String = listOfNotNull(s.fuente, s.id, s.publicacion).joinToString(" ")

    /** Marcado como automático sin leerlo, por la fuente o por el nombre. */
    fun automaticaSinLeer(s: SubtituloExterno): Boolean = s.automaticaProveedor || AUTOMATICA_EN_NOMBRE.containsMatchIn(normalizar(nombre(s)))

    /** Qué español son, por su texto y, si no aclara o no se ha leído, por su código y su nombre. En otro idioma no se sabe. */
    fun variante(s: SubtituloExterno): Variante =
        if (esEspanol(s.idioma)) ReglasSubtitulos.Latino.variante(s.idioma, nombre(s), s.lectura?.variante, deFuera = true) else Variante.NO_SE_SABE

    /** Si dicen ser para sordos, en el nombre de su publicación. */
    fun paraSordos(s: SubtituloExterno): Boolean = ReglasSubtitulos.Ingles.diceParaSordos(s.publicacion)

    enum class Clase { CONFIRMADO, NO_SE_SABE, SIN_LEER, TROZO, APARTADO }

    class DeFuera(val externo: SubtituloExterno, val clase: Clase, val variante: Variante) {
        val elegible: Boolean get() = clase == Clase.CONFIRMADO || clase == Clase.NO_SE_SABE
    }

    private fun clase(s: SubtituloExterno, reglas: ReglasSubtitulos): Clase {
        val l = s.lectura
        return when {
            !reglas.esSubtituloDeFuera(s.idioma, nombre(s)) || automaticaSinLeer(s) -> Clase.APARTADO
            l == null -> Clase.SIN_LEER
            reglas.textoApartado(l.variante) || l.automatica -> Clase.APARTADO
            !l.completa -> Clase.TROZO
            reglas.textoConfirmado(l.variante) -> Clase.CONFIRMADO
            else -> Clase.NO_SE_SABE
        }
    }

    /**
     * Los del idioma que se busca, el mejor primero. Antes que nada manda cuál es ([ReglasSubtitulos.puesto]) y después lo mismo que en
     * castellano, que es casar con la copia, lo que dice su texto, su código y el orden de su fuente. Llegan ya marcados
     * ([SubtitulosDeFuera.marcar]).
     */
    fun ordenar(externos: List<SubtituloExterno>, reglas: ReglasSubtitulos): List<DeFuera> {
        val ordenados = externos.filter { reglas.esDelIdioma(it.idioma) }.distinctBy { it.url }
            .map { DeFuera(it, clase(it, reglas), reglas.variante(it.idioma, nombre(it), it.lectura?.variante, deFuera = true)) }
            .sortedWith(
                compareBy(
                    { !it.elegible }, { it.clase == Clase.APARTADO }, { -reglas.puesto(it.variante) }, { !it.externo.casaCopia },
                    { it.clase != Clase.CONFIRMADO }, { !reglas.deAqui(it.externo.idioma) }, { it.externo.puesto },
                ),
            )
        return SubtitulosDeFuera.intercalar(ordenados, { e ->
            listOf(
                e.elegible, e.clase == Clase.APARTADO, reglas.puesto(e.variante), e.externo.casaCopia, e.clase == Clase.CONFIRMADO,
                reglas.deAqui(e.externo.idioma),
            )
        }) { it.externo.fuente }
    }

    /** Los que hay que bajar y leer, por orden: los que dicen ser los que se buscan y ninguno más en cuanto basta con lo leído ([bastaLoLeido]). */
    fun porLeer(externos: List<SubtituloExterno>, reglas: ReglasSubtitulos): List<SubtituloExterno> {
        if (bastaLoLeido(externos, reglas)) return emptyList()
        fun puesto(s: SubtituloExterno) = reglas.puesto(reglas.variante(s.idioma, nombre(s), null, deFuera = true))
        val candidatos = externos.filter { reglas.esDelIdioma(it.idioma) && clase(it.copy(lectura = null), reglas) == Clase.SIN_LEER }.distinctBy { it.url }
            .sortedWith(compareBy({ -puesto(it) }, { !it.casaCopia }, { !reglas.deAqui(it.idioma) }, { it.puesto }))
        return SubtitulosDeFuera.intercalar(candidatos, { listOf(puesto(it), it.casaCopia, reglas.deAqui(it.idioma)) }) { it.fuente }
            .take(maximo(reglas)).filter { it.lectura == null }
    }

    /** Los que podrían ser del idioma que se busca y aún no se han leído, en el orden en que vienen. */
    fun sinLeer(externos: List<SubtituloExterno>, reglas: ReglasSubtitulos): List<SubtituloExterno> = externos.filter { clase(it, reglas) == Clase.SIN_LEER }

    fun maximo(reglas: ReglasSubtitulos): Int = if (reglas.bastaUnoConfirmado) SubtitulosDeFuera.MAXIMO_EN_OTRO else SubtitulosDeFuera.MAXIMO

    /**
     * Si ya no hace falta bajar más. Donde basta con uno, en cuanto está leído y es el que se busca. Si no, con
     * [SubtitulosDeFuera.BUENOS_BASTANTES] claros o, leídos ya [SubtitulosDeFuera.MINIMO_CON_DUDOSOS], contando también los que no lo dejan
     * claro (Android TV, `OrdenSubtitulos.bastaLoLeido`, 8ab22669).
     */
    fun bastaLoLeido(externos: List<SubtituloExterno>, reglas: ReglasSubtitulos): Boolean {
        val leidos = externos.count { it.lectura != null }
        if (leidos == 0) return false
        val ordenados = ordenar(externos, reglas)
        if (reglas.bastaUnoConfirmado) return ordenados.any { it.elegible && reglas.textoConfirmado(it.variante) }
        val claros = ordenados.count { it.clase == Clase.CONFIRMADO }
        val dudosos = if (leidos >= SubtitulosDeFuera.MINIMO_CON_DUDOSOS) ordenados.count { it.clase == Clase.NO_SE_SABE } else 0
        return claros + dudosos >= SubtitulosDeFuera.BUENOS_BASTANTES
    }

    /**
     * Por qué no hay ninguno completo que ofrecer, o null si lo hay (Android TV, `FilasSubtitulos.porQueNoHay`, 8ab22669). [sinRespuesta]:
     * ninguna fuente de subtítulos ha contestado y no se sabe si los hay. De los que no se han leído no se sabe nada, y no se dice.
     * [tarde]: los que han llegado con el vídeo empezado a un reproductor que ya no deja añadirlos (Android).
     */
    fun porQueNoHay(
        o: OpcionesSubtitulos, externos: List<SubtituloExterno>, sinRespuesta: Boolean, idiomas: IdiomasDelVideo, tarde: List<SubtituloExterno> = emptyList(),
    ): SinSubtitulos? {
        if (o.hayCompletos) return null
        if (tarde.isNotEmpty()) {
            if (!opciones(emptyList(), tarde, emptyMap(), idiomas, null).hayCompletos) return porQueNoHay(o, tarde, false, idiomas)
            return SinSubtitulos(if (o.forzados != null) FrasesPistas.sinCompletos(idiomas) else FrasesPistas.faltanSubtitulos(idiomas), Frases.reproductor.subtitulosTarde)
        }
        val reglas = ReglasSubtitulos.de(idiomas)
        val hallados = externos.filter { reglas.esDelIdioma(it.idioma) }.distinctBy { it.url }
        val sinPreguntar = Frases.reproductor.subtitulosSinPreguntar
        if (hallados.isEmpty() && o.forzados == null) return SinSubtitulos(if (sinRespuesta) sinPreguntar else FrasesPistas.listaVacia(idiomas), null)
        val porque = when {
            hallados.isNotEmpty() -> Frases.pistas.hayPeroNoValen(hallados.size, idiomas.enIngles, descarte(hallados, reglas))
            sinRespuesta -> sinPreguntar
            else -> null
        }
        return SinSubtitulos(if (o.forzados != null) FrasesPistas.sinCompletos(idiomas) else FrasesPistas.faltanSubtitulos(idiomas), porque)
    }

    private fun descarte(hallados: List<SubtituloExterno>, reglas: ReglasSubtitulos): String {
        var latinos = 0
        var automaticos = 0
        var incompletos = 0
        for (s in hallados) {
            val l = s.lectura
            when {
                !reglas.esSubtituloDeFuera(s.idioma, nombre(s)) || l != null && reglas.textoApartado(l.variante) -> latinos++
                s.automatica -> automaticos++
                l != null -> incompletos++
            }
        }
        val leidos = latinos + automaticos + incompletos
        if (leidos == 0) return Frases.pistas.sinPoderLeer(uno = hallados.size == 1)
        return Frases.pistas.noValen(DescarteSubtitulos.de(latinos > 0, automaticos > 0, incompletos > 0), uno = leidos == 1, todos = leidos == hallados.size)
    }

    // ── Todos ───────────────────────────────────────────────────────────────────────────────────────────────────

    /**
     * Lo que se ofrece y lo que se pone solo. [lecturas], lo leído de las pistas del vídeo; [fichero], el nombre del que suena, por si
     * sus pistas no dicen qué español son.
     */
    fun opciones(
        internas: List<Pista>, externos: List<SubtituloExterno>, lecturas: Map<String, Lectura>, idiomas: IdiomasDelVideo, fichero: String?,
    ): OpcionesSubtitulos {
        val reglas = ReglasSubtitulos.de(idiomas)
        if (reglas == ReglasSubtitulos.Castellano) return SubtitulosCastellano.opciones(internas, externos, lecturas)
        val suyas = internas.filter { reglas.esSubtitulo(it.idioma, it.nombre) }
        val apartadas = suyas.filter { p -> lecturas[SubtitulosCastellano.clave(p)]?.let { reglas.textoApartado(it.variante) || it.automatica } == true }.toSet()
        val variantes = suyas.associateWith { variante(it, lecturas[SubtitulosCastellano.clave(it)]?.variante, fichero, internas, reglas) }
        val (forzados, completas) = if (reglas == ReglasSubtitulos.Ingles) enIngles(suyas) else enEspanol(suyas, apartadas, variantes, reglas)
        val deFuera = ordenar(externos, reglas).filter { it.elegible }
        val completa = completas.firstOrNull()
        return OpcionesSubtitulos(
            forzados = forzados,
            completoInterno = completa,
            completoExterno = deFuera.firstOrNull()?.externo,
            otrosInternos = completas.drop(1),
            otrosExternos = deFuera.drop(1).map { it.externo },
            variantes = variantes,
            variantesDeFuera = deFuera.associate { it.externo.url to it.variante },
            externoPrimero = reglas is ReglasSubtitulos.Espanol && completa != null && deFuera.isNotEmpty() &&
                reglas.externoPrimero(variantes.getValue(completa), deFuera.first().variante),
        )
    }

    /**
     * Donde valen varios españoles, cada uno trae sus forzados y sus completos. Dos pistas sin nombre de regiones distintas son dos
     * completas, no unas forzadas y otras completas. Para juntarlas cuenta lo que dice cada una y no el nombre del fichero.
     */
    private fun enEspanol(suyas: List<Pista>, apartadas: Set<Pista>, variantes: Map<Pista, Variante>, reglas: ReglasSubtitulos): Pair<Pista?, List<Pista>> {
        val grupos = suyas.groupBy { reglas.variante(it.idioma, it.nombre, null, deFuera = false) }.toList()
            .sortedByDescending { (dicha, _) -> reglas.puesto(dicha) }
            .map { (_, pistas) -> forzadosYCompletos(pistas, apartadas) }
        return grupos.firstNotNullOfOrNull { it.first } to grupos.flatMap { it.second }.sortedByDescending { reglas.puesto(variantes.getValue(it)) }
    }

    /** Lo mismo que en castellano ([SubtitulosCastellano.opciones]), pero sin marca solo son forzados si no se distinguen por el nombre. */
    private fun forzadosYCompletos(pistas: List<Pista>, apartadas: Set<Pista>): Pair<Pista?, List<Pista>> {
        val sinMarca = pistas.filterNot(SubtitulosCastellano::esForzada)
        fun nombresIguales(l: List<Pista>) = l.size >= 2 && l.map { normalizar(it.nombre.orEmpty()) }.distinct().size == 1
        val forzadosSinMarca = sinMarca.takeIf { pistas.none(SubtitulosCastellano::esForzada) && nombresIguales(it) }
            ?.let { varias -> varias.firstOrNull { it.porDefecto } ?: varias.first() }
            ?.takeIf { !COMPLETOS.containsMatchIn(normalizar(it.nombre.orEmpty())) }
        val completas = sinMarca.filter { it != forzadosSinMarca && it !in apartadas }
        return (pistas.firstOrNull(SubtitulosCastellano::esForzada) ?: forzadosSinMarca)?.takeIf { it !in apartadas } to
            if (nombresIguales(completas)) completas.reversed() else completas
    }

    /**
     * Dos pistas inglesas que se llaman igual son dos completas, así que solo es forzada la que lo dice, y la que se pone es la primera
     * que no es para sordos.
     */
    private fun enIngles(suyas: List<Pista>): Pair<Pista?, List<Pista>> =
        suyas.firstOrNull(ReglasSubtitulos.Ingles::forzada) to
            suyas.filterNot(ReglasSubtitulos.Ingles::forzada).sortedBy { ReglasSubtitulos.Ingles.paraSordos(it) }

    /**
     * Qué español es la pista [p], que es lo leído de ella ([leida]), lo que dice o, si no dice nada, lo que diga el nombre del [fichero].
     * Eso último, solo si entre las demás [internas] no hay ya unos completos que se digan de ese español.
     */
    fun variante(p: Pista, leida: Variante?, fichero: String?, internas: List<Pista>, reglas: ReglasSubtitulos): Variante {
        fun dicha(de: Pista, texto: Variante?) = reglas.variante(de.idioma, de.nombre, texto, deFuera = false)
        dicha(p, leida).let { if (it != Variante.NO_SE_SABE) return it }
        val delFichero = reglas.varianteDelFichero(fichero)
        if (delFichero == Variante.NO_SE_SABE) return delFichero
        val yaEsta = internas.any { it != p && !SubtitulosCastellano.esForzada(it) && reglas.esSubtitulo(it.idioma, it.nombre) && dicha(it, null) == delFichero }
        return if (yaEsta) Variante.NO_SE_SABE else delFichero
    }

    /**
     * Las pistas del vídeo cuyo texto se lee aunque no estén en pantalla, para saber si alguna es de traductor o del otro español. Las
     * inglesas no, porque de su texto no se saca nada.
     */
    fun internasPorLeer(opciones: OpcionesSubtitulos, lecturas: Map<String, Lectura>, idiomas: IdiomasDelVideo): List<Pista> =
        if (!ReglasSubtitulos.de(idiomas).textoEnEspanol) emptyList()
        else (listOfNotNull(opciones.completoInterno) + opciones.otrosInternos)
            .filter { SubtitulosCastellano.clave(it) !in lecturas && !SubtitulosCastellano.esImagen(it) }

    /** Las filas de los que valen: los forzados, los del vídeo y hasta tres de fuera, cada uno con el nombre de lo que se sabe que es. */
    fun filas(o: OpcionesSubtitulos, idiomas: IdiomasDelVideo): List<FilaSubtitulo> {
        val reglas = ReglasSubtitulos.de(idiomas)
        if (reglas == ReglasSubtitulos.Castellano) return ListaSubtitulos.filas(o)
        val veces = mutableMapOf<Pair<String, String>, Int>()
        fun texto(variante: Variante?, origen: String): String {
            val nombre = reglas.nombre(variante ?: Variante.NO_SE_SABE)
            return FrasesPistas.numerado(nombre, veces.merge(nombre to origen, 1, Int::plus)!!)
        }
        return listOfNotNull(o.forzados?.let { FilaSubtitulo(pista = it, texto = FrasesPistas.forzados(idiomas), origen = ListaSubtitulos.VIDEO) }) +
            (listOfNotNull(o.completoInterno) + o.otrosInternos).map { FilaSubtitulo(pista = it, texto = texto(o.variantes[it], ListaSubtitulos.VIDEO), origen = ListaSubtitulos.VIDEO) } +
            ListaSubtitulos.descargados(o).map { e -> ListaSubtitulos.origen(e).let { FilaSubtitulo(externo = e, texto = texto(o.variantesDeFuera[e.url], it), origen = it) } }
    }
}
