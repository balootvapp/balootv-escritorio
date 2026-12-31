package app.balootv.cerebro.carteles

// Como en la app de Android TV.

import app.balootv.cerebro.carteles.ColorCartel.alfa
import app.balootv.cerebro.carteles.ColorCartel.mezcla
import app.balootv.cerebro.nota.WebNota
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/*
 * BalooTV: dónde va cada cosa dentro de un cartel, en el lienzo del diseño (500 × 750, que en pantalla son 100 × 150 dp).
 * Solo cuentas: el dibujo está en PintorCartel.kt.
 */

/** Las letras de los carteles: la de la casa, la estrecha y la marcada (la de Editorial y Noir). */
enum class LetraPlano { INTER, ESTRECHA, OSWALD }

/** Mide lo que ocupa un texto en el lienzo. [espaciado]: entre letras, en partes del tamaño. */
fun interface Medidor {
    fun ancho(texto: String, tamano: Float, peso: Int, letra: LetraPlano, espaciado: Float): Float
}

data class Caja(val x: Float, val y: Float, val ancho: Float, val alto: Float) {
    val derecha get() = x + ancho
    val abajo get() = y + alto
}

sealed interface PiezaPlano
/** [y]: la línea de base. */
data class TextoPlano(
    val texto: String, val x: Float, val y: Float, val tamano: Float, val peso: Int, val color: Int,
    val letra: LetraPlano = LetraPlano.INTER, val espaciado: Float = 0f,
    /** null: la del plano ([PlanoCartel.sombra]). */
    val sombra: SombraPlano? = null,
) : PiezaPlano
/** [centroY]: a la altura de su centro. [color] null: dorada. */
data class EstrellaPlano(val x: Float, val centroY: Float, val lado: Float, val color: Int?, val sombra: SombraPlano? = null) : PiezaPlano
/** El logotipo de una web, en un cuadrado de [lado]. [color]: todo de uno; null, los suyos. */
data class LogoWebPlano(val web: WebNota, val x: Float, val centroY: Float, val lado: Float, val color: Int? = null, val sombra: SombraPlano = SombraPlano.NINGUNA) : PiezaPlano
data class RayaPlano(val caja: Caja, val color: Int) : PiezaPlano

/** Cuánta sombra lleva la letra: la fina del diseño o la fuerte, para carteles claros y para el cartel original. */
enum class SombraPlano { NINGUNA, FINA, MEDIA, FUERTE }

/**
 * El degradado de abajo: su negro ([oscuro]) y el [tinte] del color del cartel, oscurecido hasta [hacia].
 * [suavizada]: debajo va además la propia imagen sin detalle, ya preparada (en la tele no se difumina al pintar).
 */
data class FranjaPlano(val alto: Float, val oscuro: Float, val tinte: Float, val hacia: Float = -.7f, val suavizada: Boolean = false) {
    /** Cuánto se nota en [t], de 0 (arriba) a 1 (abajo). Entra poco a poco: sin difuminar, un escalón se vería. */
    fun curva(t: Float): Float = (t * t * (3 - 2 * t)).pow(.8f)

    companion object {
        val PARADAS = floatArrayOf(0f, .15f, .3f, .45f, .6f, .75f, .9f, 1f)
    }
}

/** El resguardo de la Entrada: a qué altura se corta, sus dos colores, su tinta y su línea de puntos. */
data class ResguardoPlano(
    val corte: Float, val arriba: Int, val abajo: Int, val tinta: Int, val llenos: Int,
    /** La línea de puntos vertical que separa la nota (x y alturas), si hay nota. */
    val separador: Caja?,
) {
    companion object {
        const val PRIMERO = 46f
        /** Radio de la muesca de cada lado. */
        const val MUESCA = 22f
        const val PASO = (PlanoCartel.ANCHO - 2 * PRIMERO) / (ContenidoCartel.PUNTOS - 1)
    }
}

/** Lo que rellena una placa: sus colores de arriba abajo ([paradas] null: repartidos), su letra y su borde. */
data class PielPlano(
    val colores: List<Int>,
    val tinta: Int,
    /** null: dorada. */
    val estrella: Int? = null,
    val paradas: List<Float>? = null,
    /** Otra capa de color encima. */
    val encima: Int? = null,
    /** Vacío, sin borde; uno, liso; varios, en diagonal. */
    val borde: List<Int> = emptyList(),
    val grosor: Float = 1.5f,
    val conSombra: Boolean = true,
)

sealed interface SiluetaPlano {
    data class Redonda(val radio: Float) : SiluetaPlano
    /** De lado a lado, pegada abajo, con las esquinas de arriba redondas. */
    data class Barra(val radio: Float) : SiluetaPlano
    /** Colgada del borde de arriba, con las esquinas de abajo redondas. */
    data class Colgada(val radio: Float) : SiluetaPlano
    /** Sale de [borde] y se funde con él en una curva de [vuelo]. */
    data class Pestana(val radio: Float, val vuelo: Float, val borde: BordePlano) : SiluetaPlano
}

enum class BordePlano { ARRIBA, ABAJO, DERECHA }

data class PlacaPlano(val caja: Caja, val silueta: SiluetaPlano, val piel: PielPlano)

/** Un anillo de nota: [parte] de él, lleno, del color de su [web] (null: el dorado de la estrella). */
data class AnilloPlano(val x: Float, val y: Float, val radio: Float, val trazo: Float, val parte: Float, val texto: TextoPlano, val web: WebNota? = null) {
    /** El radio del círculo oscuro de debajo. */
    val fuera get() = radio + trazo
}

data class PlanoCartel(
    val franja: FranjaPlano?,
    /** Sombra ligera debajo de la letra cuando el cartel es el original. */
    val velo: Boolean,
    /** Sombra de arriba, para las marcas, en los carteles sin letras. */
    val sombraArriba: Boolean,
    val logo: Caja?,
    /** El nombre escrito cuando no hay logotipo. */
    val nombre: List<TextoPlano>,
    val piezas: List<PiezaPlano>,
    val sombra: SombraPlano,
    /** Debajo de [piezas]: la de la línea y la de la nota. */
    val placas: List<PlacaPlano>,
    val anillos: List<AnilloPlano>,
    val resguardo: ResguardoPlano?,
) {
    companion object {
        const val ANCHO = 500f
        const val ALTO = 750f

        /** Donde empiezan las notas de la derecha, a la altura de la plataforma; con las novedades o los premios activados, más abajo. */
        const val ARRIBA = 25f
        const val ARRIBA_CON_NOVEDADES = 80f

        private fun arriba(c: ContenidoCartel) = if (c.bajan) ARRIBA_CON_NOVEDADES else ARRIBA

        private const val BLANCO = 0xFFFFFFFF.toInt()
        private const val GRIS_CLARO = 0xFFE5E7EB.toInt()

        /** [proporcion] del logotipo (ancho entre alto), o null si no lo hay y se escribe el nombre. */
        fun de(c: ContenidoCartel, proporcion: Float?, luz: LuzCartel, m: Medidor): PlanoCartel =
            if (c.estilo == EstiloCartel.ENTRADA) entrada(c, proporcion, luz, m) else normal(c, proporcion, luz, m)

        // En la tele no se difumina, así que el degradado va más cargado que el del diseño.
        private fun franja(b: BandaCartel) = when (b) {
            BandaCartel.NATURAL -> FranjaPlano(ALTO * .48f, .68f, .20f)
            BandaCartel.EDITORIAL -> FranjaPlano(ALTO * .42f, .62f, 0f)
            BandaCartel.COLOR -> FranjaPlano(ALTO * .56f, .40f, .92f, hacia = -.5f)
            BandaCartel.NEGRO -> FranjaPlano(ALTO * .55f, .97f, 0f)
            BandaCartel.NOTCH -> FranjaPlano(ALTO * .48f, .72f, 0f)
            BandaCartel.NOIR -> FranjaPlano(ALTO * .52f, .94f, 0f)
            BandaCartel.GLASS -> FranjaPlano(ALTO * .50f, .52f, .35f, suavizada = true)
        }

        internal fun letra(t: TipoLetraCartel) = when (t) {
            TipoLetraCartel.NORMAL -> LetraPlano.INTER
            TipoLetraCartel.ESTRECHA -> LetraPlano.ESTRECHA
            TipoLetraCartel.MARCADA -> LetraPlano.OSWALD
        }

        private val TINTA_CLARA = alfa(BLANCO, .95f)
        private val CRISTAL = listOf(alfa(BLANCO, .16f))
        /** El cristal sin degradado debajo (arriba, o sobre el cartel original), ahumado: se lee también sobre un cartel blanco. */
        private val AHUMADO = 0xA8101218.toInt()

        /** Clara u oscura, lo contrario que el cartel. */
        internal fun satinada(claro: Boolean) =
            if (claro) PielPlano(listOf(0xD9344056.toInt(), 0xD4172030.toInt(), 0xD60C121E.toInt(), 0xE0000000.toInt()), TINTA_CLARA, null, listOf(0f, .35f, .7f, 1f), borde = listOf(alfa(0, .12f)))
            else PielPlano(listOf(0xF5FFFFFF.toInt(), 0xDBFFFFFF.toInt()), alfa(0, .88f), alfa(0, .88f), borde = listOf(alfa(BLANCO, .22f)))

        /** El color de una pestaña con el del cartel, [a]. [arriba]: sobre la parte del cartel que no lleva degradado. */
        internal fun pestana(c: ColorDePestana, a: Int, arriba: Boolean): PielPlano = when (c) {
            ColorDePestana.DEL_CARTEL, ColorDePestana.CREMA -> mezcla(a, -.85f).let { PielPlano(listOf(mezcla(a, .86f)), it, it) }
            ColorDePestana.CRISTAL -> PielPlano(if (arriba) listOf(AHUMADO) else CRISTAL, TINTA_CLARA, borde = listOf(alfa(BLANCO, .45f)), grosor = 1.2f, conSombra = false)
            ColorDePestana.NEGRO -> PielPlano(listOf(mezcla(a, -.82f)), alfa(BLANCO, .92f), borde = listOf(alfa(BLANCO, .28f)), grosor = 1.2f)
            ColorDePestana.DEGRADADO -> PielPlano(listOf(alfa(a, .9f), alfa(mezcla(a, -.55f), .97f)), BLANCO)
        }

        /** Sin degradado debajo, lo transparente va ahumado o no se leería en un cartel claro. */
        internal fun ahumar(p: PielPlano, sinDegradado: Boolean): PielPlano =
            if (sinDegradado && p.colores.size == 1 && (p.colores[0] ushr 24) < (AHUMADO ushr 24)) p.copy(colores = listOf(AHUMADO)) else p

        internal fun placa(acabado: AcabadoCartel?, a: Int, claro: Boolean): PielPlano = when (acabado) {
            AcabadoCartel.EN_COLOR -> PielPlano(listOf(a), BLANCO)
            AcabadoCartel.TINTE -> PielPlano(listOf(alfa(0, .5f)), mezcla(a, .68f), encima = alfa(a, .25f), borde = listOf(alfa(mezcla(a, .3f), .7f)))
            AcabadoCartel.BORDE -> PielPlano(listOf(alfa(0, .32f)), GRIS_CLARO, borde = listOf(alfa(BLANCO, .6f)), grosor = 2f, conSombra = false)
            AcabadoCartel.CRISTAL -> PielPlano(CRISTAL, TINTA_CLARA, borde = listOf(alfa(BLANCO, .5f)), conSombra = false)
            AcabadoCartel.DEGRADADO -> PielPlano(listOf(0xBD0A0E18.toInt()), BLANCO, borde = listOf(alfa(BLANCO, .9f), mezcla(a, .2f), alfa(BLANCO, .25f)), grosor = 1.6f, conSombra = false)
            else -> satinada(claro)
        }

        private fun normal(c: ContenidoCartel, proporcion: Float?, luz: LuzCartel, m: Medidor): PlanoCartel {
            val suelto = !c.conTitulo
            // Las notas abajo en una pestaña llevan la línea dentro; si no hay ninguna, la línea hace de pestaña.
            val peldano = c.look.sitioNota == SitioNota.ABAJO && c.look.formaNotas == FormaNotas.PESTANA
            val enPeldano = peldano && c.aparte.isNotEmpty()
            val look = if (peldano) c.look.copy(forma = FormaCartel.PESTANA) else c.look
            val conLinea = c.conLinea && !enPeldano
            val a = luz.tono
            // Sin degradado detrás, el texto limpio lleva más sombra.
            val acabado = look.acabado.let { if (it == AcabadoCartel.LIMPIO && look.banda == null) AcabadoCartel.SOMBRA else it }
            val soloTexto = look.forma == FormaCartel.TEXTO
            val dato = when {
                !soloTexto -> DatoCartel.PLACA
                acabado == AcabadoCartel.EDITORIAL -> DatoCartel.EDITORIAL
                acabado == AcabadoCartel.CREDITOS -> DatoCartel.CREDITOS
                acabado == AcabadoCartel.SUAVE -> DatoCartel.SUAVE
                else -> DatoCartel.SUELTO
            }
            // El sitio de todo sale del tamaño de la tabla y no del encogido: así va a la misma altura en toda la fila.
            val fs = dato.de(c.letra)
            val aire = ProporcionCartel.aire(fs)
            val conRaya = soloTexto && (acabado == AcabadoCartel.EDITORIAL || acabado == AcabadoCartel.CREDITOS)
            val pegada = look.forma == FormaCartel.PESTANA || look.forma == FormaCartel.BARRA
            val altoPlaca = (if (look.forma == FormaCartel.MARCO || look.forma == FormaCartel.BARRA) 1.8f else 1.6f) * fs
            val letra = letra(look.letra)

            val abajo = if (look.sitioNota == SitioNota.ABAJO) NotasPlano.abajo(c, listOfNotNull(c.genero, c.ano).joinToString(" · "), a, luz.abajoClaro, m) else BloquePlano()
            /** Lo que ocupa desde el borde de abajo lo que va pegado a él. */
            val pila = abajo.pila
            /** La línea base del texto o la base de la placa. */
            val base = when {
                pegada -> ALTO
                // Con el cartel original, lo más abajo que se puede: el título va impreso.
                suelto -> ALTO - max(if (soloTexto) 14f else 15f, pila + 14)
                pila > 0 -> ALTO - pila - ProporcionCartel.ENTRE_DATOS
                else -> ALTO - ProporcionCartel.MARGEN
            }
            /** Donde empieza la tinta de la línea, y la raya si la lleva. */
            val techoLinea = base - if (soloTexto) ProporcionCartel.mayusculas(letra) * fs else altoPlaca
            val raya = techoLinea - aire - RAYA
            /** Donde acaba la tinta del título con la línea debajo. */
            val tituloConLinea = (if (conRaya) raya else techoLinea) - aire
            val baseTitulo = if (conLinea) tituloConLinea else ALTO - if (pila > 0) pila + aire else ProporcionCartel.TITULO_SOLO

            val columna = if (look.sitioNota == SitioNota.COLUMNA) NotasPlano.columna(c, a, luz.arribaClaro, arriba(c), ProporcionCartel.finColumna(tituloConLinea), m) else BloquePlano()
            val bloques = listOf(NotasPlano.etiqueta(c, a, luz.arribaClaro, m), columna, abajo)
            val placas = bloques.flatMapTo(ArrayList()) { it.placas }
            val piezas = bloques.flatMapTo(ArrayList()) { it.piezas }
            var sombra = SombraPlano.NINGUNA
            if (conLinea) {
                if (!soloTexto) {
                    val piel = when (look.forma) {
                        FormaCartel.PESTANA -> pestana(look.color, a, arriba = false)
                        FormaCartel.BARRA -> satinada(luz.abajoClaro)
                        else -> placa(acabado, a, luz.abajoClaro)
                    }.let { ahumar(it, suelto || look.banda == null) }
                    val barra = look.forma == FormaCartel.BARRA
                    val margen = when (look.forma) {
                        FormaCartel.PILDORA -> .55f * fs
                        FormaCartel.MARCO -> .75f * fs
                        FormaCartel.PESTANA -> .45f * altoPlaca
                        else -> 0f
                    }
                    val (l, k) = ajustada(c, fs, Linea(600, letra, piel.tinta, "•", estrella = piel.estrella), if (barra) ANCHO * .9f else ProporcionCartel.ANCHO_LINEA, 2 * margen, m)
                    val w = if (barra) ANCHO else l.ancho + 2 * margen * k
                    placas += PlacaPlano(
                        Caja((ANCHO - w) / 2, base - altoPlaca, w, altoPlaca),
                        when (look.forma) {
                            FormaCartel.PESTANA -> SiluetaPlano.Pestana(altoPlaca / 2, .8f * altoPlaca, BordePlano.ABAJO)
                            FormaCartel.BARRA -> SiluetaPlano.Barra(.7f * fs)
                            FormaCartel.MARCO -> SiluetaPlano.Redonda(.55f * fs)
                            else -> SiluetaPlano.Redonda(altoPlaca / 2)
                        },
                        piel,
                    )
                    piezas += l.en((ANCHO - l.ancho) / 2, base - altoPlaca / 2)
                } else {
                    val claro = suelto || luz.abajoClaro
                    val tenue = if (claro) BLANCO else GRIS_CLARO
                    val estilo = when (acabado) {
                        AcabadoCartel.SOMBRA -> Linea(600, letra, tenue, "•")
                        AcabadoCartel.SUAVE -> Linea(600, letra, if (claro) BLANCO else alfa(BLANCO, .8f), "•")
                        AcabadoCartel.TENIDO -> Linea(600, letra, mezcla(a, if (claro) .88f else .68f), "•", estrella = alfa(BLANCO, .92f))
                        AcabadoCartel.EDITORIAL -> Linea(600, letra, if (claro) BLANCO else TINTA_CLARA, "·", .18f, mayusculas = true, orden = Orden.NOTA_AL_FINAL)
                        AcabadoCartel.CREDITOS -> Linea(500, letra, if (claro) BLANCO else alfa(BLANCO, .92f), "/", .24f, mayusculas = true, orden = Orden.ANO_PRIMERO, tintaSeparador = mezcla(a, .4f))
                        else -> Linea(600, letra, tenue, "|")
                    }
                    sombra = when {
                        claro -> SombraPlano.FUERTE
                        acabado == AcabadoCartel.SOMBRA || acabado == AcabadoCartel.TENIDO -> SombraPlano.MEDIA
                        else -> SombraPlano.FINA
                    }
                    val (l, k) = ajustada(c, fs, estilo, ProporcionCartel.ANCHO_LINEA, 0f, m)
                    val creditos = acabado == AcabadoCartel.CREDITOS
                    // La línea base no se mueve aunque la letra se haya encogido.
                    piezas += l.en(if (creditos) ANCHO * .09f else (ANCHO - l.ancho) / 2, base - centroABase(letra) * fs * k)
                    if (conRaya) piezas += if (creditos) RayaPlano(Caja(ANCHO * .09f, raya, ANCHO * .82f, RAYA), alfa(BLANCO, .55f))
                    else RayaPlano(Caja(ANCHO / 2 - 1.4f * fs, raya, 2.8f * fs, RAYA), alfa(BLANCO, .85f))
                }
            }
            val logo = if (c.conTitulo && proporcion != null) {
                val (w, h) = ProporcionCartel.logo(proporcion)
                Caja((ANCHO - w) / 2, baseTitulo - h, w, h)
            } else null
            return PlanoCartel(
                franja = look.banda?.takeIf { c.conTitulo }?.let(::franja),
                velo = suelto && (c.conLinea || pila > 0),
                sombraArriba = c.conTitulo,
                logo = logo,
                nombre = if (c.conTitulo && logo == null) nombre(ProporcionCartel.nombre(c.nombre, columna.placas.isNotEmpty() || columna.anillos.isNotEmpty(), m), baseTitulo, m) else emptyList(),
                piezas = piezas, sombra = sombra, placas = placas, anillos = columna.anillos + abajo.anillos, resguardo = null,
            )
        }

        /** El grueso de la raya de Editorial y de Créditos. */
        private const val RAYA = 2.5f

        /** El nombre centrado, con su tinta acabando en [base]. */
        private fun nombre(n: ProporcionCartel.Nombre, base: Float, m: Medidor): List<TextoPlano> = n.lineas.mapIndexed { i, l ->
            val w = m.ancho(l, n.tamano, ProporcionCartel.PESO_NOMBRE, LetraPlano.INTER, ProporcionCartel.ESPACIADO_NOMBRE)
            TextoPlano(l, (ANCHO - w) / 2, base - n.rabo - (n.lineas.size - 1 - i) * n.paso, n.tamano, ProporcionCartel.PESO_NOMBRE, BLANCO, espaciado = ProporcionCartel.ESPACIADO_NOMBRE)
        }

        /** La línea de [c] a tamaño [fs], ajustada para que con sus [margenes] quepa en [maximo], y cuánto se ha encogido. */
        private fun ajustada(c: ContenidoCartel, fs: Float, e: Linea, maximo: Float, margenes: Float, m: Medidor): Pair<Medida, Float> {
            val entera = linea(c, fs, e, m)
            var que = c
            var medida = entera
            val ajuste = ProporcionCartel.ajustar(maximo, entera.ancho + margenes) {
                c.generoCorto?.let { corto ->
                    que = c.copy(genero = corto)
                    medida = linea(que, fs, e, m)
                    medida.ancho + margenes
                }
            }
            return (if (ajuste.escala == 1f) medida else linea(que, fs * ajuste.escala, e, m)) to ajuste.escala
        }

        /** De la altura del centro de una línea a su línea base, en partes del cuerpo: la mitad de las mayúsculas. */
        private fun centroABase(letra: LetraPlano) = ProporcionCartel.mayusculas(letra) / 2

        /** El del diseño es género, nota y año. */
        private enum class Orden { NORMAL, NOTA_AL_FINAL, ANO_PRIMERO }

        private class Linea(
            val peso: Int, val letra: LetraPlano, val tinta: Int, val separador: String, val espaciado: Float = 0f,
            val mayusculas: Boolean = false, val estrella: Int? = null, val orden: Orden = Orden.NORMAL,
            /** null: la de la letra, apagada. */
            val tintaSeparador: Int? = null,
        )

        /** Una línea ya medida: sus piezas desde x = 0, con la altura del centro en 0. */
        private class Medida(val ancho: Float, private val piezas: List<PiezaPlano>) {
            fun en(x: Float, centro: Float): List<PiezaPlano> = piezas.map {
                when (it) {
                    is TextoPlano -> it.copy(x = it.x + x, y = it.y + centro)
                    is EstrellaPlano -> it.copy(x = it.x + x, centroY = it.centroY + centro)
                    is LogoWebPlano -> it.copy(x = it.x + x, centroY = it.centroY + centro)
                    is RayaPlano -> it.copy(caja = it.caja.copy(x = it.caja.x + x, y = it.caja.y + centro))
                }
            }
        }

        /**
         * Género, nota y año en una línea, en el orden de [e]. Si no cabe, quien llama la encoge entera ([ajustada]).
         */
        private fun linea(c: ContenidoCartel, fs: Float, e: Linea, m: Medidor): Medida {
            val partes = listOf(false to c.genero, true to c.nota, false to c.ano)
                .mapNotNull { (nota, t) -> t?.let { nota to it } }
                .let {
                    when (e.orden) {
                        Orden.NORMAL -> it
                        Orden.NOTA_AL_FINAL -> it.sortedBy { (nota, _) -> nota }
                        Orden.ANO_PRIMERO -> it.reversed().sortedBy { (nota, _) -> nota }
                    }
                }
            val hueco = fs / 3
            val yBase = fs * centroABase(e.letra)
            val l = ArrayList<PiezaPlano>()
            var x = 0f
            partes.forEachIndexed { i, (nota, t) ->
                if (i > 0) {
                    x += hueco
                    val apagada = e.tintaSeparador ?: alfa(e.tinta, .45f * (e.tinta ushr 24) / 255f)
                    if (e.separador == "|") {
                        l += RayaPlano(Caja(x, -fs * .4f, fs * .06f, fs * .8f), apagada)
                        x += fs * .08f
                    } else {
                        l += TextoPlano(e.separador, x, yBase, fs, e.peso, apagada, e.letra)
                        x += m.ancho(e.separador, fs, e.peso, e.letra, 0f)
                    }
                    x += hueco
                }
                if (nota) {
                    l += EstrellaPlano(x, 0f, fs * .92f, e.estrella)
                    x += fs * .92f + fs / 6
                }
                val s = if (e.mayusculas) t.uppercase() else t
                l += TextoPlano(s, x, yBase, fs, e.peso, e.tinta, e.letra, e.espaciado)
                x += m.ancho(s, fs, e.peso, e.letra, e.espaciado)
            }
            return Medida(x, l)
        }

        /** Una entrada de cine: arriba la imagen; abajo, el resguardo del color del cartel con el título en una tinta y la nota. */
        private fun entrada(c: ContenidoCartel, proporcion: Float?, luz: LuzCartel, m: Medidor): PlanoCartel {
            // Con las notas abajo, el resguardo es más alto.
            val notasAbajo = c.look.sitioNota == SitioNota.ABAJO && c.aparte.isNotEmpty()
            val corte = ALTO - if (notasAbajo) 262 else 220
            // Lo que está por salir va entero en gris, también el resguardo.
            val a = if (c.etiqueta == EtiquetaCartel.PROXIMAMENTE) ColorCartel.tono(GRIS_CLARO) else luz.tono
            val color = c.look.color
            val letra = letra(c.look.letra)
            val tinta = when (color) { ColorDePestana.CREMA -> mezcla(a, -.72f); ColorDePestana.NEGRO -> mezcla(a, .88f); else -> mezcla(a, .9f) }
            val arriba = corte + 20
            val abajo = ALTO - if (notasAbajo) 62 else 16
            val yc = (arriba + abajo) / 2
            val piezas = ArrayList<PiezaPlano>()
            var derecha = ANCHO - 30
            var separador: Caja? = null
            c.nota?.let { n ->
                // Los números de la marcada son más altos: algo más pequeños y con la estrella más arriba.
                val alta = letra == LetraPlano.OSWALD
                val fs = DatoCartel.NOTA_ENTRADA.de(c.letra) * (if (alta) .92f else 1f)
                val w = m.ancho(n, fs, 700, letra, -.02f)
                val bloque = w + 44
                derecha = ANCHO - bloque - 14
                val cx = ANCHO - bloque / 2 - 5
                separador = Caja(ANCHO - bloque - 3, arriba + 14, 3f, abajo - arriba - 28)
                piezas += EstrellaPlano(cx - 15, yc - fs * (if (alta) .56f else .47f), 30f, tinta)
                piezas += TextoPlano(n, cx - w / 2, yc + fs * (if (alta) .64f else .58f), fs, 700, tinta, letra, -.02f)
            }
            val izquierda = 30f
            val ancho = derecha - izquierda - (if (c.nota != null) 8 else 0)
            // El género y el año, debajo del título; largos, como en los demás estilos.
            val cuerpo = DatoCartel.GENERO_ENTRADA.de(c.letra)
            fun escrita(genero: String?) = listOfNotNull(genero, c.ano).joinToString("  ·  ")
            fun mide(t: String) = m.ancho(t, cuerpo, 600, letra, 0f)
            val ajuste = ProporcionCartel.ajustar(ancho, mide(escrita(c.genero))) { c.generoCorto?.let { mide(escrita(it)) } }
            val linea = escrita(if (ajuste.abreviado) c.generoCorto else c.genero)
            val conLinea = linea.isNotEmpty()
            /** De la tinta del título a la línea base del género. */
            val bajoTitulo = if (conLinea) ProporcionCartel.aire(cuerpo) + ProporcionCartel.mayusculas(letra) * cuerpo else 0f
            // El título y el género acaban a la misma altura en toda la fila, sea como sea de alto cada logotipo.
            val base = yc + (ProporcionCartel.TITULO_ENTRADA + bajoTitulo) / 2
            val finTitulo = base - bajoTitulo
            val centrado = c.nota == null
            var logo: Caja? = null
            var nombre = emptyList<TextoPlano>()
            if (proporcion != null) {
                val (w0, h0) = ProporcionCartel.logo(proporcion)
                val k = minOf(1f, ancho / w0, ProporcionCartel.TITULO_ENTRADA / h0)
                val w = w0 * k
                logo = Caja(if (centrado) (ANCHO - w) / 2 else izquierda, finTitulo - h0 * k, w, h0 * k)
            } else {
                val n = ProporcionCartel.nombreEntrada(c.nombre, ancho, m)
                val y0 = finTitulo - n.rabo - (n.lineas.size - 1) * n.paso
                nombre = n.lineas.mapIndexed { i, s ->
                    val w = m.ancho(s, n.tamano, ProporcionCartel.PESO_NOMBRE, LetraPlano.INTER, ProporcionCartel.ESPACIADO_NOMBRE)
                    TextoPlano(s, if (centrado) (ANCHO - w) / 2 else izquierda, y0 + i * n.paso, n.tamano, ProporcionCartel.PESO_NOMBRE, tinta, espaciado = ProporcionCartel.ESPACIADO_NOMBRE)
                }
            }
            if (conLinea) {
                val fl = cuerpo * ajuste.escala
                val w = m.ancho(linea, fl, 600, letra, 0f)
                piezas += TextoPlano(linea, if (centrado) (ANCHO - w) / 2 else izquierda, base, fl, 600, alfa(tinta, .86f), letra)
            }
            if (notasAbajo) piezas += NotasPlano.enEntrada(c, tinta, m)
            val columna = if (c.look.sitioNota == SitioNota.COLUMNA) NotasPlano.columna(c, a, luz.arribaClaro, arriba(c), ALTO * .58f, m) else BloquePlano()
            val etiqueta = NotasPlano.etiqueta(c, a, luz.arribaClaro, m)
            return PlanoCartel(
                franja = null, velo = false, sombraArriba = false, logo = logo, nombre = nombre, piezas = piezas + columna.piezas + etiqueta.piezas,
                sombra = SombraPlano.NINGUNA, placas = columna.placas + etiqueta.placas, anillos = columna.anillos,
                resguardo = when (color) {
                    ColorDePestana.CREMA -> ResguardoPlano(corte, mezcla(a, .88f), mezcla(a, .8f), tinta, c.puntos, separador)
                    ColorDePestana.NEGRO -> ResguardoPlano(corte, 0xFF17171A.toInt(), 0xFF0E0E10.toInt(), tinta, c.puntos, separador)
                    else -> ResguardoPlano(corte, mezcla(a, -.08f), mezcla(a, -.36f), tinta, c.puntos, separador)
                },
            )
        }
    }
}
