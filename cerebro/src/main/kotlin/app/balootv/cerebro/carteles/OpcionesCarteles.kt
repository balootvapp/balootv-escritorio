package app.balootv.cerebro.carteles

import app.balootv.cerebro.nota.WebNota
import app.balootv.cerebro.textos.Frases
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/*
 * BalooTV: los estilos de los carteles (Ajustes › Catálogo › Carteles). Aquí, lo que se puede elegir y sus reglas, sin
 * nada de Android ni de dibujo. Las medidas están en [PlanoCartel]. Como en la app de Android TV.
 */

/**
 * Tamaño de la letra de los carteles. Lo que mide cada texto está en [DatoCartel]; [factor], sobre la «Pequeña», queda para
 * las notas que no están en esa tabla (píldoras, anillos y las de abajo) y para la etiqueta.
 */
enum class LetraCartel(val factor: Float) {
    PEQUENA(1f), NORMAL(1.4f), GRANDE(1.7f), MUY_GRANDE(2f);

    val nombre: String get() = Frases.carteles.letraDe(this)
}

enum class ArteCartel {
    ORIGINAL, LOGOTIPO;

    val nombre: String get() = Frases.carteles.arte(this)
}

enum class GeneroEnCartel {
    NO, ENTERO, ABREVIADO;

    val nombre: String get() = Frases.carteles.generoDe(this)
}

/** [MEDIA] y [CADA], de las webs elegidas en «Tus webs». */
enum class NotaEnCartel {
    NINGUNA, IMDB, MEDIA, CADA;

    val nombre: String get() = Frases.carteles.notaEnCartel(this)

    val conWebs: Boolean get() = this == MEDIA || this == CADA
}

enum class EscalaNotas {
    DE_CADA_WEB, SOBRE_10;

    val nombre: String get() = Frases.carteles.escalaDe(this)
}

enum class VistoEnCartel {
    MARCA, GRIS, NO;

    val nombre: String get() = Frases.carteles.vistoDe(this)
}

/** El degradado de abajo («Fondo del texto»). */
enum class FondoCartel {
    DEL_ESTILO, NATURAL, COLOR, NEGRO, NINGUNO;

    val nombre: String get() = Frases.carteles.fondoDe(this)
}

/** La letra del género, el año y la nota que va con ellos. */
enum class TipoLetraCartel {
    NORMAL, ESTRECHA, MARCADA;

    val nombre: String get() = Frases.carteles.tipoLetraDe(this)
}

/** Cómo van el género, la nota y el año. */
enum class FormaCartel {
    TEXTO, PILDORA, MARCO, PESTANA, BARRA;

    val nombre: String get() = Frases.carteles.forma(this)
}

/** El color y el relieve de cada [forma]; la pestaña lleva [ColorDePestana] y la barra no tiene más que uno. */
enum class AcabadoCartel(val forma: FormaCartel) {
    LIMPIO(FormaCartel.TEXTO), SOMBRA(FormaCartel.TEXTO), SUAVE(FormaCartel.TEXTO),
    TENIDO(FormaCartel.TEXTO), EDITORIAL(FormaCartel.TEXTO), CREDITOS(FormaCartel.TEXTO),
    SEGUN_CARTEL(FormaCartel.PILDORA), EN_COLOR(FormaCartel.PILDORA), TINTE(FormaCartel.PILDORA),
    BORDE(FormaCartel.MARCO), CRISTAL(FormaCartel.MARCO), DEGRADADO(FormaCartel.MARCO);

    val nombre: String get() = Frases.carteles.acabadoDe(this)

    companion object {
        fun de(forma: FormaCartel): List<AcabadoCartel> = entries.filter { it.forma == forma }
    }
}

/** El color de las pestañas y, en la Entrada, el del resguardo. */
enum class ColorDePestana {
    DEL_CARTEL, CREMA, CRISTAL, NEGRO, DEGRADADO;

    val nombre: String get() = Frases.carteles.color(this)
}

/** Dónde van las notas: en la línea del género, en columna a la derecha o en fila abajo. Con la de cada web se elige entre las dos últimas. */
enum class SitioNota {
    LINEA, COLUMNA, ABAJO;

    val nombre: String get() = Frases.carteles.sitio(this)

    companion object {
        val ELEGIBLES = listOf(COLUMNA, ABAJO)
    }
}

/** Cómo va la nota de cada web. A la derecha solo caben las tres primeras. */
enum class FormaNotas {
    PILDORAS, ANILLOS, PESTANA, BARRA, GRIS, ICONOS;

    val nombre: String get() = Frases.carteles.formaDeNotas(this)

    companion object {
        fun de(sitio: SitioNota): List<FormaNotas> = if (sitio == SitioNota.ABAJO) entries.toList() else listOf(PILDORAS, ANILLOS, PESTANA)
    }
}

/** Los degradados que hay; sus medidas, en [PlanoCartel]. */
enum class BandaCartel { NATURAL, COLOR, NEGRO, EDITORIAL, NOTCH, NOIR, GLASS }

/** Cómo se pinta lo escrito, ya resuelto: lo que la combinación no admite no llega aquí. [banda] null: sin degradado. */
data class LookCartel(
    val banda: BandaCartel?,
    val letra: TipoLetraCartel,
    val forma: FormaCartel,
    val acabado: AcabadoCartel?,
    val color: ColorDePestana,
    val sitioNota: SitioNota,
    /** La de las notas que no van en la línea. */
    val formaNotas: FormaNotas = FormaNotas.PILDORAS,
)

/**
 * Lo que cada estilo trae de serie y la persona puede cambiarle; cada estilo recuerda lo suyo. De [fondo] a [color] son los
 * de «Retocar el estilo».
 */
data class AspectoCartel(
    val arte: ArteCartel = ArteCartel.LOGOTIPO,
    val genero: GeneroEnCartel = GeneroEnCartel.ENTERO,
    val ano: Boolean = false,
    val nota: NotaEnCartel = NotaEnCartel.IMDB,
    val fondo: FondoCartel = FondoCartel.DEL_ESTILO,
    val letra: TipoLetraCartel = TipoLetraCartel.NORMAL,
    val forma: FormaCartel = FormaCartel.TEXTO,
    val acabado: AcabadoCartel = AcabadoCartel.LIMPIO,
    val color: ColorDePestana = ColorDePestana.CREMA,
    /** Estos dos, solo para la nota de cada web. */
    val sitioNotas: SitioNota = SitioNota.COLUMNA,
    val formaNotas: FormaNotas = FormaNotas.PILDORAS,
) {
    /** Si hay algo en la línea de debajo del título sin contar la nota. */
    val conDatos: Boolean get() = genero != GeneroEnCartel.NO || ano
}

enum class EstiloCartel(
    val deSerie: AspectoCartel,
    /** Su degradado; null, ninguno (con logotipo lleva el natural, para que el título se lea). */
    val banda: BandaCartel? = BandaCartel.NATURAL,
    /** Dónde pone una nota sola. */
    val sitioNota: SitioNota = SitioNota.LINEA,
) {
    CLASICO(AspectoCartel(ArteCartel.ORIGINAL, GeneroEnCartel.NO, false, NotaEnCartel.NINGUNA), banda = null),
    ENTRADA(AspectoCartel(color = ColorDePestana.DEL_CARTEL), banda = null),
    ESENCIAL(AspectoCartel()),
    VALORACIONES(AspectoCartel(genero = GeneroEnCartel.NO, ano = true, forma = FormaCartel.PILDORA, acabado = AcabadoCartel.SEGUN_CARTEL)),
    RESPLANDOR(AspectoCartel(acabado = AcabadoCartel.SUAVE), BandaCartel.COLOR),
    EDITORIAL(AspectoCartel(letra = TipoLetraCartel.MARCADA, acabado = AcabadoCartel.EDITORIAL), BandaCartel.EDITORIAL),
    NOTCH(AspectoCartel(nota = NotaEnCartel.CADA, formaNotas = FormaNotas.PESTANA, forma = FormaCartel.PESTANA), BandaCartel.NOTCH, SitioNota.COLUMNA),
    NOIR(AspectoCartel(
            nota = NotaEnCartel.CADA, formaNotas = FormaNotas.PESTANA, forma = FormaCartel.PESTANA,
            color = ColorDePestana.NEGRO, letra = TipoLetraCartel.MARCADA,
        ), BandaCartel.NOIR, SitioNota.COLUMNA),
    GLASS(AspectoCartel(forma = FormaCartel.MARCO, acabado = AcabadoCartel.CRISTAL, color = ColorDePestana.CRISTAL, formaNotas = FormaNotas.PESTANA), BandaCartel.GLASS),
    RINGS(AspectoCartel(genero = GeneroEnCartel.NO, nota = NotaEnCartel.CADA, sitioNotas = SitioNota.ABAJO, formaNotas = FormaNotas.ANILLOS), sitioNota = SitioNota.ABAJO);

    val nombre: String get() = Frases.carteles.estilo(this)
    val descripcion: String get() = Frases.carteles.descripcion(this)
}

/**
 * Todo lo elegido en la pantalla Carteles. El estilo decide la composición y el [aspecto]; el tamaño, la letra, las webs, la
 * escala, las etiquetas y las marcas son de la persona y no cambian con él. [memoria]: lo cambiado a los estilos que no están puestos.
 */
data class OpcionesCarteles(
    val estilo: EstiloCartel = EstiloCartel.CLASICO,
    val aspecto: AspectoCartel = EstiloCartel.CLASICO.deSerie,
    val letra: LetraCartel = LetraCartel.NORMAL,
    /** Del aparato y no del diseño: los diseños guardados no lo llevan ([comoDiseno]). */
    val tamano: TamanoCartel = TamanoCartel.NORMAL,
    val plataforma: Boolean = true,
    val porDondeVas: Boolean = true,
    val enMiLista: Boolean = true,
    val visto: VistoEnCartel = VistoEnCartel.MARCA,
    /** «Tus webs», también las que aún no se pueden usar por falta de clave. */
    val webs: Set<WebNota> = WEBS_DE_SERIE,
    val escala: EscalaNotas = EscalaNotas.DE_CADA_WEB,
    /** Las etiquetas de arriba ([EtiquetaCartel]). */
    val novedades: Boolean = false,
    val premios: Boolean = false,
    val proximamente: Boolean = false,
    val memoria: Map<EstiloCartel, AspectoCartel> = emptyMap(),
) {
    /** La Entrada es siempre con logotipo: lo elegido en «Cartel» se guarda, pero no cuenta. */
    val arte: ArteCartel get() = if (estilo == EstiloCartel.ENTRADA) ArteCartel.LOGOTIPO else aspecto.arte

    /** Si hay algo escrito debajo del título (género, año o nota). */
    val escrito: Boolean get() = aspecto.genero != GeneroEnCartel.NO || aspecto.ano || aspecto.nota != NotaEnCartel.NINGUNA

    /** El cartel de siempre: su imagen tal cual, sin componer nada. */
    val talCual: Boolean get() = arte == ArteCartel.ORIGINAL && !escrito && !conEtiquetas

    val conEtiquetas: Boolean get() = conFechas || premios

    /** Si hay etiquetas que salen de las fechas del título, que da TMDB. */
    val conFechas: Boolean get() = novedades || proximamente

    /** Si lo de las esquinas de arriba va más abajo en todos los carteles, para dejar sitio a la etiqueta. */
    val bajan: Boolean get() = novedades || premios

    /** Dónde van las notas; sin notas, como si fueran en la línea. */
    val sitioNota: SitioNota
        get() = when (aspecto.nota) {
            NotaEnCartel.NINGUNA -> SitioNota.LINEA
            NotaEnCartel.CADA -> aspecto.sitioNotas
            else -> estilo.sitioNota
        }

    /** Si las notas van fuera de la línea del género, a la derecha o abajo. */
    val notaAparte: Boolean get() = sitioNota != SitioNota.LINEA

    /** La forma que se pinta en las notas de fuera de la línea. La Entrada, abajo, las lleva impresas en su color. */
    val formaNotas: FormaNotas
        get() = when {
            !notaAparte || estilo == EstiloCartel.ENTRADA && sitioNota == SitioNota.ABAJO -> FormaNotas.PILDORAS
            aspecto.nota != NotaEnCartel.CADA -> if (sitioNota == SitioNota.COLUMNA) FormaNotas.PESTANA else FormaNotas.ANILLOS
            aspecto.formaNotas in FormaNotas.de(sitioNota) -> aspecto.formaNotas
            else -> FormaNotas.PILDORAS
        }

    /** Con las notas abajo en una pestaña, la línea del género va en su escalón de arriba. */
    val lineaEnPestana: Boolean get() = sitioNota == SitioNota.ABAJO && formaNotas == FormaNotas.PESTANA

    /** Cuántas notas caben como mucho. */
    val maximoNotas: Int
        get() = if (sitioNota == SitioNota.ABAJO && formaNotas != FormaNotas.ANILLOS && formaNotas != FormaNotas.PESTANA) 4 else 5

    /** Las webs elegidas que se pueden usar, en su orden. */
    fun websEnUso(conClave: Boolean): List<WebNota> = WebNota.entries.filter { it in webs && (conClave || !it.conClave) }

    /** Si hay línea debajo del título (o etiqueta, o pestaña): género, año o la nota que va con ellos. */
    val conLinea: Boolean get() = aspecto.conDatos || aspecto.nota != NotaEnCartel.NINGUNA && !notaAparte

    /** Si visto y Mi lista van a la izquierda, bajo la plataforma: la columna de las notas ocupa su esquina. */
    val marcasALaIzquierda: Boolean get() = sitioNota == SitioNota.COLUMNA

    /** La forma que se pinta: con notas abajo no caben ni la pestaña ni la barra. */
    val forma: FormaCartel get() = if (aspecto.forma in ReglaCarteles.formas(this)) aspecto.forma else FormaCartel.TEXTO

    /** El acabado que se pinta: si el elegido es de otra forma, el primero de esta. Null si la forma no tiene. */
    val acabado: AcabadoCartel? get() = AcabadoCartel.de(forma).let { l -> aspecto.acabado.takeIf { it in l } ?: l.firstOrNull() }

    /** Todo lo de «Retocar el estilo», ya resuelto. */
    val look: LookCartel
        get() = LookCartel(
            banda = when (aspecto.fondo) {
                FondoCartel.DEL_ESTILO -> estilo.banda ?: BandaCartel.NATURAL.takeIf { arte == ArteCartel.LOGOTIPO }
                FondoCartel.NATURAL -> BandaCartel.NATURAL
                FondoCartel.COLOR -> BandaCartel.COLOR
                FondoCartel.NEGRO -> BandaCartel.NEGRO
                FondoCartel.NINGUNO -> null
            },
            letra = aspecto.letra, forma = forma, acabado = acabado, color = aspecto.color,
            sitioNota = sitioNota, formaNotas = formaNotas,
        )

    /** Cuántas cosas de «Retocar el estilo» están cambiadas. */
    val retoques: Int
        get() = estilo.deSerie.let { s ->
            listOf(aspecto.fondo != s.fondo, aspecto.letra != s.letra, aspecto.forma != s.forma, aspecto.acabado != s.acabado, aspecto.color != s.color).count { it }
        }

    val resumenRetoques: String get() = Frases.carteles.retoques(retoques)

    /** Lo mismo sin lo apuntado de los otros estilos ni el tamaño: lo que guarda un diseño y lo que se compara con él. */
    val comoDiseno: OpcionesCarteles
        get() = if (memoria.isEmpty() && tamano == TamanoCartel.NORMAL) this else copy(memoria = emptyMap(), tamano = TamanoCartel.NORMAL)

    /** Si a este estilo se le ha cambiado algo. Pasar de «Entero» a «Abreviado» no cuenta: es gusto, no retoque. */
    val retocado: Boolean
        get() {
            val serie = estilo.deSerie
            val a = if (aspecto.genero == GeneroEnCartel.ABREVIADO && serie.genero == GeneroEnCartel.ENTERO) {
                aspecto.copy(genero = GeneroEnCartel.ENTERO)
            } else aspecto
            return a != serie
        }

    /** Lo que se lee en la fila «Estilo». */
    val resumenEstilo: String get() = if (retocado) Frases.carteles.estiloModificado(estilo.nombre) else estilo.nombre

    val resumenMarcas: String
        get() = Frases.carteles.marcasPuestas(listOf(plataforma, porDondeVas, enMiLista, visto != VistoEnCartel.NO).count { it }, total = 4)

    /** Lo que se lee en la fila «Notas». */
    fun resumenNotas(conClave: Boolean): String {
        val n = websEnUso(conClave).size
        return when (aspecto.nota) {
            NotaEnCartel.NINGUNA -> Frases.carteles.sinNotas
            NotaEnCartel.IMDB -> WebNota.IMDB.nombre
            else -> when {
                n == 0 -> Frases.carteles.eligeAlgunaWeb
                aspecto.nota == NotaEnCartel.MEDIA -> Frases.carteles.mediaDeWebs(n)
                else -> Frases.carteles.websYSitio(n, sitioNota.nombre)
            }
        }
    }

    val resumenEtiquetas: String
        get() = listOfNotNull("novedades".takeIf { novedades }, "premios".takeIf { premios }, EtiquetaCartel.PROXIMAMENTE.nombre.lowercase().takeIf { proximamente })
            .let { l -> if (l.size > 1) l.dropLast(1).joinToString(", ") + " y " + l.last() else l.firstOrNull() ?: "ninguna" }.replaceFirstChar { it.uppercase() }

    /**
     * Pasa a [nuevo] guardando cómo queda el de ahora. Si ya se había tocado, vuelve como se dejó; si no, como viene de
     * serie (y el género sigue abreviado si lo estaba). Elegir el que ya está puesto no cambia nada.
     */
    fun con(nuevo: EstiloCartel): OpcionesCarteles {
        if (nuevo == estilo) return this
        val serie = nuevo.deSerie
        val aspectoNuevo = memoria[nuevo] ?: serie.copy(
            genero = if (serie.genero == GeneroEnCartel.ENTERO && aspecto.genero == GeneroEnCartel.ABREVIADO) {
                GeneroEnCartel.ABREVIADO
            } else serie.genero,
        )
        return copy(estilo = nuevo, aspecto = aspectoNuevo, memoria = memoria + (estilo to aspecto) - nuevo)
    }

    /** Deja el estilo puesto como viene, también lo que sale en el cartel; los otros estilos siguen como estaban. */
    fun conEstiloDeSerie(): OpcionesCarteles = copy(aspecto = estilo.deSerie, memoria = memoria - estilo)

    fun aJson(): String = JsonObject(aObjeto() + ("tamano" to JsonPrimitive(tamano.name))).toString()

    /** Lo que se guarda en un diseño: sin el tamaño. */
    internal fun aObjeto(): JsonObject = buildJsonObject {
        put("estilo", estilo.name)
        put("aspecto", aspecto.aJson())
        put("letra", letra.name)
        put("plataforma", plataforma)
        put("avance", porDondeVas)
        put("lista", enMiLista)
        put("visto", visto.name)
        put("webs", buildJsonArray { WebNota.entries.filter { it in webs }.forEach { add(JsonPrimitive(it.name)) } })
        put("escala", escala.name)
        put("novedades", novedades)
        put("premios", premios)
        put("por_salir", proximamente)
        put("memoria", buildJsonObject { memoria.forEach { (e, a) -> put(e.name, a.aJson()) } })
    }

    companion object {
        /** Las cuatro más conocidas; dos de ellas, sin clave. */
        val WEBS_DE_SERIE = setOf(WebNota.IMDB, WebNota.TOMATOES, WebNota.TMDB, WebNota.LETTERBOXD)

        /** De fábrica (también tras «Restablecer»): el cartel de siempre con sus marcas. */
        val DE_FABRICA = OpcionesCarteles()

        /** Quien tenía encendida «Nota de IMDb en los carteles» conserva su nota: Clásico con Notas en IMDb. */
        val CON_LA_NOTA_DE_ANTES =
            OpcionesCarteles(aspecto = EstiloCartel.CLASICO.deSerie.copy(nota = NotaEnCartel.IMDB))

        /** Lo guardado; lo que falte o no se entienda queda de fábrica (una versión nueva puede traer estilos que esta no conoce). */
        fun deJson(texto: String?): OpcionesCarteles = texto?.let(::objetoDe)
            ?.let { deObjeto(it).copy(tamano = it.uno<TamanoCartel>("tamano") ?: DE_FABRICA.tamano) } ?: DE_FABRICA

        internal fun objetoDe(texto: String): JsonObject? = objetoJson(texto)

        internal fun deObjeto(o: JsonObject): OpcionesCarteles {
            val estilo = o.uno<EstiloCartel>("estilo") ?: return DE_FABRICA
            val f = DE_FABRICA
            return OpcionesCarteles(
                estilo = estilo,
                aspecto = (o.objeto("aspecto") ?: VACIO).aspecto(estilo),
                letra = o.uno<LetraCartel>("letra") ?: f.letra,
                plataforma = o.si("plataforma") ?: f.plataforma,
                porDondeVas = o.si("avance") ?: f.porDondeVas,
                enMiLista = o.si("lista") ?: f.enMiLista,
                visto = o.uno<VistoEnCartel>("visto") ?: f.visto,
                // Lo guardado antes de las webs y las etiquetas no lo lleva.
                webs = o.lista("webs")?.mapNotNull { w -> (w as? JsonPrimitive)?.takeIf { it.isString }?.content?.let { n -> WebNota.entries.firstOrNull { it.name == n } } }?.toSet() ?: f.webs,
                escala = o.uno<EscalaNotas>("escala") ?: f.escala,
                novedades = o.si("novedades") ?: f.novedades,
                premios = o.si("premios") ?: f.premios,
                proximamente = o.si("por_salir") ?: f.proximamente,
                memoria = EstiloCartel.entries.mapNotNull { e -> o.objeto("memoria")?.objeto(e.name)?.let { e to it.aspecto(e) } }.toMap(),
            )
        }

        private val VACIO = JsonObject(emptyMap())

        private fun AspectoCartel.aJson() = buildJsonObject {
            put("arte", arte.name)
            put("genero", genero.name)
            put("ano", ano)
            put("nota", nota.name)
            put("fondo", fondo.name)
            put("tipo_letra", letra.name)
            put("forma", forma.name)
            put("acabado", acabado.name)
            put("color", color.name)
            put("sitio_notas", sitioNotas.name)
            put("forma_notas", formaNotas.name)
        }

        private fun JsonObject.aspecto(e: EstiloCartel) = AspectoCartel(
            uno<ArteCartel>("arte") ?: e.deSerie.arte,
            uno<GeneroEnCartel>("genero") ?: e.deSerie.genero,
            si("ano") ?: e.deSerie.ano,
            uno<NotaEnCartel>("nota") ?: e.deSerie.nota,
            uno<FondoCartel>("fondo") ?: e.deSerie.fondo,
            uno<TipoLetraCartel>("tipo_letra") ?: e.deSerie.letra,
            uno<FormaCartel>("forma") ?: e.deSerie.forma,
            uno<AcabadoCartel>("acabado") ?: e.deSerie.acabado,
            uno<ColorDePestana>("color") ?: e.deSerie.color,
            uno<SitioNota>("sitio_notas")?.takeIf { it in SitioNota.ELEGIBLES } ?: e.deSerie.sitioNotas,
            uno<FormaNotas>("forma_notas") ?: e.deSerie.formaNotas,
        )

        private inline fun <reified T : Enum<T>> JsonObject.uno(campo: String): T? {
            val v = texto(campo) ?: return null
            return enumValues<T>().firstOrNull { it.name == v }
        }
    }
}

/**
 * Las filas de Carteles, de «Notas» y de «Retocar el estilo» que pueden quedar apagadas, con su porqué (null: se pueden tocar), y qué
 * opciones admite cada una. Lo apagado no se borra: vuelve al cambiar de combinación.
 */
object ReglaCarteles {
    private val SIN_TEXTO: String get() = Frases.carteles.sinTexto
    private val NO_EN_ENTRADA: String get() = Frases.carteles.noEnEntrada

    fun cartelApagado(o: OpcionesCarteles): String? = if (o.estilo == EstiloCartel.ENTRADA) Frases.carteles.conLogotipo else null

    /** «Tamaño de letra». */
    fun letraApagada(o: OpcionesCarteles): String? = if (o.escrito) null else SIN_TEXTO

    /** «Retocar el estilo» entero: con el cartel original y nada escrito no hay qué cambiar. */
    fun retocarApagado(o: OpcionesCarteles): String? =
        if (!o.retocado && listOf(fondoApagado(o), tipoLetraApagado(o), formaApagada(o), acabadoApagado(o), colorApagado(o)).all { it != null }) SIN_TEXTO else null

    /** Con el cartel original no hay degradado: taparía el título impreso. */
    fun fondoApagado(o: OpcionesCarteles): String? = when {
        o.estilo == EstiloCartel.ENTRADA -> NO_EN_ENTRADA
        o.arte == ArteCartel.ORIGINAL -> Frases.carteles.soloConLogotipo
        else -> null
    }

    fun tipoLetraApagado(o: OpcionesCarteles): String? = when {
        o.conLinea -> null
        o.notaAparte -> Frases.carteles.noCambiaLaNota
        else -> SIN_TEXTO
    }

    fun formaApagada(o: OpcionesCarteles): String? = when {
        o.estilo == EstiloCartel.ENTRADA -> NO_EN_ENTRADA
        !o.conLinea -> SIN_TEXTO
        o.lineaEnPestana -> Frases.carteles.enLaPestana
        else -> null
    }

    fun acabadoApagado(o: OpcionesCarteles): String? = formaApagada(o) ?: if (o.acabado == null) Frases.carteles.noTiene else null

    fun colorApagado(o: OpcionesCarteles): String? = when {
        o.estilo == EstiloCartel.ENTRADA -> null
        o.conLinea && o.forma == FormaCartel.PESTANA || o.notaAparte && o.formaNotas == FormaNotas.PESTANA -> null
        else -> Frases.carteles.soloConPestanas
    }

    fun formas(o: OpcionesCarteles): List<FormaCartel> =
        if (o.sitioNota == SitioNota.ABAJO && o.estilo != EstiloCartel.ENTRADA) FormaCartel.entries - FormaCartel.PESTANA - FormaCartel.BARRA
        else FormaCartel.entries.toList()

    private val SOLO_CADA_WEB: String get() = Frases.carteles.conCadaWeb
    val SIN_CLAVE: String get() = Frases.carteles.anadeTuClave

    /** «Sitio» y «Escala»: una nota sola va donde dice el estilo y siempre sobre 10. */
    fun sitioApagado(o: OpcionesCarteles): String? = if (o.aspecto.nota == NotaEnCartel.CADA) null else SOLO_CADA_WEB

    fun formaNotasApagada(o: OpcionesCarteles): String? =
        sitioApagado(o) ?: if (o.estilo == EstiloCartel.ENTRADA && o.sitioNota == SitioNota.ABAJO) NO_EN_ENTRADA else null

    /** Una de «Tus webs». */
    fun webApagada(o: OpcionesCarteles, w: WebNota, conClave: Boolean): String? = when {
        w.conClave && !conClave -> SIN_CLAVE
        !o.aspecto.nota.conWebs -> Frases.carteles.sinUsar
        else -> null
    }

    fun colores(o: OpcionesCarteles): List<ColorDePestana> =
        if (o.estilo == EstiloCartel.ENTRADA) listOf(ColorDePestana.DEL_CARTEL, ColorDePestana.CREMA, ColorDePestana.NEGRO)
        else ColorDePestana.entries - ColorDePestana.DEL_CARTEL
}
