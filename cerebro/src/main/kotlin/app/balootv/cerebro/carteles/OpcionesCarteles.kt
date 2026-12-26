package app.balootv.cerebro.carteles

import app.balootv.cerebro.nota.WebNota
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
enum class LetraCartel(val nombre: String, val factor: Float) {
    PEQUENA("Pequeña", 1f), NORMAL("Normal", 1.4f), GRANDE("Grande", 1.7f), MUY_GRANDE("Muy grande", 2f)
}

enum class ArteCartel(val nombre: String) { ORIGINAL("Original"), LOGOTIPO("Con logotipo") }

enum class GeneroEnCartel(val nombre: String) { NO("No"), ENTERO("Entero"), ABREVIADO("Abreviado") }

/** [MEDIA] y [CADA], de las webs elegidas en «Tus webs». */
enum class NotaEnCartel(val nombre: String) {
    NINGUNA("Ninguna"), IMDB("IMDb"), MEDIA("La media de tus webs"), CADA("La de cada web");

    val conWebs: Boolean get() = this == MEDIA || this == CADA
}

enum class EscalaNotas(val nombre: String) { DE_CADA_WEB("La de cada web"), SOBRE_10("Todas sobre 10") }

enum class VistoEnCartel(val nombre: String) { MARCA("Con una marca"), GRIS("En gris"), NO("Sin señalar") }

/** El degradado de abajo («Fondo del texto»). */
enum class FondoCartel(val nombre: String) {
    DEL_ESTILO("El del estilo"), NATURAL("Natural"), COLOR("Del color del cartel"), NEGRO("Negro"), NINGUNO("Ninguno")
}

/** La letra del género, el año y la nota que va con ellos. */
enum class TipoLetraCartel(val nombre: String) { NORMAL("Normal"), ESTRECHA("Estrecha"), MARCADA("Marcada") }

/** Cómo van el género, la nota y el año. */
enum class FormaCartel(val nombre: String) { TEXTO("Solo texto"), PILDORA("Píldora"), MARCO("Marco"), PESTANA("Pestaña"), BARRA("Barra") }

/** El color y el relieve de cada [forma]; la pestaña lleva [ColorDePestana] y la barra no tiene más que uno. */
enum class AcabadoCartel(val nombre: String, val forma: FormaCartel) {
    LIMPIO("Limpio", FormaCartel.TEXTO), SOMBRA("Con sombra", FormaCartel.TEXTO), SUAVE("Grande y suave", FormaCartel.TEXTO),
    TENIDO("Teñido", FormaCartel.TEXTO), EDITORIAL("Editorial", FormaCartel.TEXTO), CREDITOS("Créditos", FormaCartel.TEXTO),
    SEGUN_CARTEL("Según el cartel", FormaCartel.PILDORA), EN_COLOR("En color", FormaCartel.PILDORA), TINTE("Tinte", FormaCartel.PILDORA),
    BORDE("Con borde", FormaCartel.MARCO), CRISTAL("Cristal", FormaCartel.MARCO), DEGRADADO("Degradado", FormaCartel.MARCO);

    companion object {
        fun de(forma: FormaCartel): List<AcabadoCartel> = entries.filter { it.forma == forma }
    }
}

/** El color de las pestañas y, en la Entrada, el del resguardo. */
enum class ColorDePestana(val nombre: String) {
    DEL_CARTEL("El del cartel"), CREMA("Crema"), CRISTAL("Cristal"), NEGRO("Negro"), DEGRADADO("Degradado")
}

/** Dónde van las notas: en la línea del género, en columna a la derecha o en fila abajo. Con la de cada web se elige entre las dos últimas. */
enum class SitioNota(val nombre: String) {
    LINEA("En la línea"), COLUMNA("A la derecha"), ABAJO("Abajo");

    companion object {
        val ELEGIBLES = listOf(COLUMNA, ABAJO)
    }
}

/** Cómo va la nota de cada web. A la derecha solo caben las tres primeras. */
enum class FormaNotas(val nombre: String) {
    PILDORAS("Píldoras"), ANILLOS("Anillos"), PESTANA("Pestaña"), BARRA("Barra"), GRIS("En gris"), ICONOS("Solo iconos");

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
    val nombre: String,
    val descripcion: String,
    val deSerie: AspectoCartel,
    /** Su degradado; null, ninguno (con logotipo lleva el natural, para que el título se lea). */
    val banda: BandaCartel? = BandaCartel.NATURAL,
    /** Dónde pone una nota sola. */
    val sitioNota: SitioNota = SitioNota.LINEA,
) {
    CLASICO(
        "Clásico", "El cartel original, sin datos añadidos.",
        AspectoCartel(ArteCartel.ORIGINAL, GeneroEnCartel.NO, false, NotaEnCartel.NINGUNA), banda = null,
    ),
    ENTRADA(
        "Entrada", "Una entrada de cine del color de cada cartel. La línea de puntos muestra tu progreso.",
        AspectoCartel(color = ColorDePestana.DEL_CARTEL), banda = null,
    ),
    ESENCIAL("Esencial", "El género y la nota, debajo del título.", AspectoCartel()),
    VALORACIONES(
        "Valoraciones", "La nota y el año, en una etiqueta.",
        AspectoCartel(genero = GeneroEnCartel.NO, ano = true, forma = FormaCartel.PILDORA, acabado = AcabadoCartel.SEGUN_CARTEL),
    ),
    RESPLANDOR("Resplandor", "El color del cartel sube desde abajo.", AspectoCartel(acabado = AcabadoCartel.SUAVE), BandaCartel.COLOR),
    EDITORIAL(
        "Editorial", "Estilo de revista, con letra marcada en mayúsculas.",
        AspectoCartel(letra = TipoLetraCartel.MARCADA, acabado = AcabadoCartel.EDITORIAL), BandaCartel.EDITORIAL,
    ),
    NOTCH(
        "Notch", "Pestañas claras unidas al borde, con las notas arriba a la derecha.",
        AspectoCartel(nota = NotaEnCartel.CADA, formaNotas = FormaNotas.PESTANA, forma = FormaCartel.PESTANA), BandaCartel.NOTCH, SitioNota.COLUMNA,
    ),
    NOIR(
        "Noir", "Como Notch, en negro y con letra marcada.",
        AspectoCartel(
            nota = NotaEnCartel.CADA, formaNotas = FormaNotas.PESTANA, forma = FormaCartel.PESTANA,
            color = ColorDePestana.NEGRO, letra = TipoLetraCartel.MARCADA,
        ),
        BandaCartel.NOIR, SitioNota.COLUMNA,
    ),
    GLASS(
        "Glass", "El género y la nota en una placa de cristal, sobre el cartel difuminado.",
        AspectoCartel(forma = FormaCartel.MARCO, acabado = AcabadoCartel.CRISTAL, color = ColorDePestana.CRISTAL, formaNotas = FormaNotas.PESTANA), BandaCartel.GLASS,
    ),
    RINGS(
        "Rings", "Cada nota dentro de un anillo, debajo del título.",
        AspectoCartel(genero = GeneroEnCartel.NO, nota = NotaEnCartel.CADA, sitioNotas = SitioNota.ABAJO, formaNotas = FormaNotas.ANILLOS),
        sitioNota = SitioNota.ABAJO,
    ),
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

    val resumenRetoques: String get() = when (val n = retoques) { 0 -> "Sin cambios"; 1 -> "1 cambio"; else -> "$n cambios" }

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
    val resumenEstilo: String get() = estilo.nombre + if (retocado) ", modificado" else ""

    val resumenMarcas: String
        get() = when (val n = listOf(plataforma, porDondeVas, enMiLista, visto != VistoEnCartel.NO).count { it }) {
            4 -> "Todas"
            0 -> "Ninguna"
            else -> "$n de 4"
        }

    /** Lo que se lee en la fila «Notas». */
    fun resumenNotas(conClave: Boolean): String {
        val n = websEnUso(conClave).size
        val webs = if (n == 1) "1 web" else "$n webs"
        return when (aspecto.nota) {
            NotaEnCartel.NINGUNA -> "Ninguna"
            NotaEnCartel.IMDB -> "IMDb"
            else -> when {
                n == 0 -> "Elige alguna web"
                aspecto.nota == NotaEnCartel.MEDIA -> "Media de $webs"
                else -> "$webs, ${sitioNota.nombre.lowercase()}"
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
    private const val SIN_TEXTO = "Sin texto"
    private const val NO_EN_ENTRADA = "No en Entrada"

    fun cartelApagado(o: OpcionesCarteles): String? = if (o.estilo == EstiloCartel.ENTRADA) "Con logotipo" else null

    /** «Tamaño de letra». */
    fun letraApagada(o: OpcionesCarteles): String? = if (o.escrito) null else SIN_TEXTO

    /** «Retocar el estilo» entero: con el cartel original y nada escrito no hay qué cambiar. */
    fun retocarApagado(o: OpcionesCarteles): String? =
        if (!o.retocado && listOf(fondoApagado(o), tipoLetraApagado(o), formaApagada(o), acabadoApagado(o), colorApagado(o)).all { it != null }) SIN_TEXTO else null

    /** Con el cartel original no hay degradado: taparía el título impreso. */
    fun fondoApagado(o: OpcionesCarteles): String? = when {
        o.estilo == EstiloCartel.ENTRADA -> NO_EN_ENTRADA
        o.arte == ArteCartel.ORIGINAL -> "Solo con logotipo"
        else -> null
    }

    fun tipoLetraApagado(o: OpcionesCarteles): String? = when {
        o.conLinea -> null
        o.notaAparte -> "No cambia la nota"
        else -> SIN_TEXTO
    }

    fun formaApagada(o: OpcionesCarteles): String? = when {
        o.estilo == EstiloCartel.ENTRADA -> NO_EN_ENTRADA
        !o.conLinea -> SIN_TEXTO
        o.lineaEnPestana -> "En la pestaña"
        else -> null
    }

    fun acabadoApagado(o: OpcionesCarteles): String? = formaApagada(o) ?: if (o.acabado == null) "No tiene" else null

    fun colorApagado(o: OpcionesCarteles): String? = when {
        o.estilo == EstiloCartel.ENTRADA -> null
        o.conLinea && o.forma == FormaCartel.PESTANA || o.notaAparte && o.formaNotas == FormaNotas.PESTANA -> null
        else -> "Solo con pestañas"
    }

    fun formas(o: OpcionesCarteles): List<FormaCartel> =
        if (o.sitioNota == SitioNota.ABAJO && o.estilo != EstiloCartel.ENTRADA) FormaCartel.entries - FormaCartel.PESTANA - FormaCartel.BARRA
        else FormaCartel.entries.toList()

    private const val SOLO_CADA_WEB = "Con cada web"
    const val SIN_CLAVE = "Añade tu clave de MDBList"

    /** «Sitio» y «Escala»: una nota sola va donde dice el estilo y siempre sobre 10. */
    fun sitioApagado(o: OpcionesCarteles): String? = if (o.aspecto.nota == NotaEnCartel.CADA) null else SOLO_CADA_WEB

    fun formaNotasApagada(o: OpcionesCarteles): String? =
        sitioApagado(o) ?: if (o.estilo == EstiloCartel.ENTRADA && o.sitioNota == SitioNota.ABAJO) NO_EN_ENTRADA else null

    /** Una de «Tus webs». */
    fun webApagada(o: OpcionesCarteles, w: WebNota, conClave: Boolean): String? = when {
        w.conClave && !conClave -> SIN_CLAVE
        !o.aspecto.nota.conWebs -> "Sin usar"
        else -> null
    }

    fun colores(o: OpcionesCarteles): List<ColorDePestana> =
        if (o.estilo == EstiloCartel.ENTRADA) listOf(ColorDePestana.DEL_CARTEL, ColorDePestana.CREMA, ColorDePestana.NEGRO)
        else ColorDePestana.entries - ColorDePestana.DEL_CARTEL
}
