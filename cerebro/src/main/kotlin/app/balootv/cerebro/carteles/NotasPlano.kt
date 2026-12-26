package app.balootv.cerebro.carteles

// Como en la app de Android TV.

import app.balootv.cerebro.carteles.ColorCartel.alfa
import app.balootv.cerebro.carteles.ColorCartel.mezcla
import kotlin.math.max
import kotlin.math.min

/*
 * BalooTV: dónde van las notas de fuera de la línea y la etiqueta de arriba, en el mismo lienzo que [PlanoCartel]. La letra
 * se mide para todas las notas que podría llevar el cartel ([ContenidoCartel.huecos]): así, en una fila, va igual en todos.
 */

/** Unas piezas ya colocadas. [pila]: lo que ocupan desde el borde de abajo. */
internal class BloquePlano(
    val placas: List<PlacaPlano> = emptyList(), val piezas: List<PiezaPlano> = emptyList(), val anillos: List<AnilloPlano> = emptyList(), val pila: Float = 0f,
)

internal object NotasPlano {
    private const val W = PlanoCartel.ANCHO
    private const val H = PlanoCartel.ALTO
    private const val PESO = 700
    private const val BLANCO = 0xFFFFFFFF.toInt()
    private const val GRIS = 0xFFD0D0D0.toInt()

    /** De lado a lado, lo más que ocupan las notas de abajo cuando se agranda la letra. */
    private const val ANCHO_FILA = 480f

    private fun Medidor.nota(t: String, fs: Float) = ancho(t, fs, PESO, LetraPlano.INTER, 0f)

    private fun texto(t: String, x: Float, centro: Float, fs: Float, color: Int, sombra: SombraPlano = SombraPlano.NINGUNA) =
        TextoPlano(t, x, centro + fs * .36f, fs, PESO, color, sombra = sombra)

    /** El logotipo de la web, o la estrella si es una nota sola. */
    private fun marca(n: NotaAparte, x: Float, centro: Float, lado: Float, estrella: Int?, color: Int? = null, sombra: SombraPlano = SombraPlano.NINGUNA): PiezaPlano =
        if (n.web == null) EstrellaPlano(x, centro, lado, estrella, sombra) else LogoWebPlano(n.web, x, centro, lado, color, sombra)

    /** Cuánto crece una fila con la letra elegida: [parte] de lo que crece lo demás, y solo mientras quepan todas las notas posibles. */
    private fun crece(z: Float, parte: Float, ancho: Float, notas: Int, huecos: Int): Float =
        min(1 + (z - 1) * parte, ANCHO_FILA / (ancho * max(huecos, notas) / notas))

    /** Las notas abajo. [linea]: lo que va en el escalón de arriba de la pestaña, si es la forma elegida. */
    fun abajo(c: ContenidoCartel, linea: String, tono: Int, claro: Boolean, m: Medidor): BloquePlano {
        val notas = c.aparte
        if (notas.isEmpty()) return BloquePlano()
        val z = c.letra.factor
        val n = notas.size
        return when (c.look.formaNotas) {
            FormaNotas.ANILLOS -> anillos(notas, z, c.huecos, m)
            FormaNotas.PILDORAS -> {
                fun anchos(fs: Float) = notas.map { 2.75f * fs + m.nota(it.texto, fs) }
                fun total(fs: Float) = anchos(fs).sum() + .45f * fs * (n - 1)
                val k = min(1f, 470 / total(26f))
                val g = crece(z, .7f, total(26f * k), n, c.huecos)
                val fs = 26f * k * g
                val h = 44f / 26 * fs
                val centro = H - 14 - 2 * g - h / 2
                val piel = PlanoCartel.satinada(claro)
                val placas = ArrayList<PlacaPlano>()
                val piezas = ArrayList<PiezaPlano>()
                var x = (W - total(fs)) / 2
                notas.zip(anchos(fs)) { nota, w ->
                    placas += PlacaPlano(Caja(x, centro - h / 2, w, h), SiluetaPlano.Redonda(h / 2), piel)
                    piezas += marca(nota, x + .7f * fs, centro, fs, piel.estrella)
                    piezas += texto(nota.texto, x + 2.05f * fs, centro, fs, piel.tinta)
                    x += w + .45f * fs
                }
                BloquePlano(placas, piezas, pila = H - (centro - h / 2))
            }
            FormaNotas.BARRA -> {
                // Cada una en el centro de su parte.
                val g = min(1 + (z - 1) * .7f, (W / n - 14) / notas.maxOf { 34 + m.nota(it.texto, 24f) })
                val fs = 24 * g
                val h = 58 * g
                val piel = PlanoCartel.satinada(claro)
                val piezas = notas.flatMapIndexed { i, nota ->
                    val x = W * (i + .5f) / n - (34 * g + m.nota(nota.texto, fs)) / 2
                    listOf(marca(nota, x, H - h / 2, 26 * g, piel.estrella), texto(nota.texto, x + 34 * g, H - h / 2, fs, piel.tinta))
                }
                BloquePlano(listOf(PlacaPlano(Caja(0f, H - h, W, h), SiluetaPlano.Barra(0f), piel)), piezas, pila = h)
            }
            FormaNotas.GRIS, FormaNotas.ICONOS -> {
                val gris = c.look.formaNotas == FormaNotas.GRIS
                // El logotipo, algo mayor que la letra.
                fun anchos(fs: Float) = notas.map { 1.5f * fs + m.nota(it.texto, fs) }
                fun total(fs: Float) = anchos(fs).sum() + .75f * fs * (n - 1)
                val fs = 27 * crece(z, .7f, total(27f), n, c.huecos)
                val lado = 1.15f * fs
                val centro = H - 14 - .6f * fs
                val color = if (gris) GRIS else BLANCO
                val piezas = ArrayList<PiezaPlano>()
                var x = (W - total(fs)) / 2
                notas.zip(anchos(fs)) { nota, w ->
                    piezas += marca(nota, x, centro, lado, GRIS.takeIf { gris }, GRIS.takeIf { gris }, SombraPlano.FUERTE)
                    piezas += texto(nota.texto, x + 1.5f * fs, centro, fs, color, SombraPlano.FUERTE)
                    x += w + .75f * fs
                }
                BloquePlano(piezas = piezas, pila = H - centro + lado / 2)
            }
            FormaNotas.PESTANA -> {
                // Un peldaño: las notas pegadas al borde y, encima, otro más estrecho con el género y el año.
                val rotulo = linea.uppercase()
                val letra = PlanoCartel.letra(c.look.letra)
                fun anchos(fs: Float) = notas.map { 2.67f * fs + m.nota(it.texto, fs) }
                fun rotulado(fs: Float) = m.ancho(rotulo, .8f * fs, PESO, letra, .06f)
                fun arriba(fs: Float) = if (rotulo.isEmpty()) 0f else rotulado(fs) + 2.56f * fs
                fun abajo(fs: Float) = max(anchos(fs).sum(), if (rotulo.isEmpty()) 0f else arriba(fs) + 2.4f * fs)
                val base = 26 * min(1f, 440 / abajo(26f))
                val fs = base * min(1 + (z - 1) * .7f, ANCHO_FILA / (max(anchos(base).sum() * max(c.huecos, n) / n, abajo(base)) + 44))
                val h1 = 2.3f * fs
                val h2 = 1.36f * fs
                // Dos trozos que se tocan: ni borde ni sombra, que se verían en la junta.
                val piel = PlanoCartel.ahumar(PlanoCartel.pestana(c.look.color, tono, arriba = false), c.look.banda == null || !c.conTitulo).copy(borde = emptyList(), conSombra = false)
                val placas = ArrayList<PlacaPlano>()
                val piezas = ArrayList<PiezaPlano>()
                val w1 = abajo(fs)
                placas += PlacaPlano(Caja((W - w1) / 2, H - h1, w1, h1), SiluetaPlano.Pestana(min(16f, h1 / 2), .8f * h1, BordePlano.ABAJO), piel)
                if (rotulo.isNotEmpty()) {
                    val w2 = arriba(fs)
                    placas += PlacaPlano(Caja((W - w2) / 2, H - h1 - h2, w2, h2), SiluetaPlano.Pestana(h2 / 2, .6f * h2, BordePlano.ABAJO), piel)
                    piezas += TextoPlano(rotulo, (W - rotulado(fs)) / 2, H - h1 - h2 / 2 + .8f * fs * .36f, .8f * fs, PESO, alfa(piel.tinta, .85f), letra, .06f, SombraPlano.NINGUNA)
                }
                var x = (W - anchos(fs).sum()) / 2
                notas.zip(anchos(fs)) { nota, w ->
                    if (piezas.any { it is LogoWebPlano }) piezas += RayaPlano(Caja(x - 1, H - h1 * .72f, 2f, h1 * .44f), alfa(piel.tinta, .3f))
                    piezas += marca(nota, x + .7f * fs, H - h1 / 2, .92f * fs, piel.estrella)
                    piezas += texto(nota.texto, x + 1.97f * fs, H - h1 / 2, fs, piel.tinta)
                    x += w
                }
                BloquePlano(placas, piezas, pila = h1 + if (rotulo.isEmpty()) 0f else h2)
            }
        }
    }

    /**
     * Las notas en columna a la derecha, desde [arriba]. [hasta]: lo más abajo que llegan. Una sola en su pestaña va más
     * grande que en el diseño, que está hecho para cuatro, y sin la curva de los lados: no cabe entre ella y la esquina redonda.
     */
    fun columna(c: ContenidoCartel, tono: Int, claro: Boolean, arriba: Float, hasta: Float, m: Medidor): BloquePlano {
        val notas = c.aparte
        if (notas.isEmpty()) return BloquePlano()
        val n = notas.size
        val huecos = max(c.huecos, n)
        val z = c.letra.factor
        /** Lo que mide cada nota a tamaño 1, y hasta dónde se puede agrandar. */
        fun crece(paso: Float) = min(z, (hasta - arriba) / (huecos * paso))
        return when (c.look.formaNotas) {
            FormaNotas.PILDORAS -> {
                val g = crece(69f)
                val fs = 23 * g
                val lado = 26 * g
                val h = 58.8f * g
                val w = max(lado + 4 * g, notas.maxOf { m.nota(it.texto, fs) }) + 1.2f * fs
                val piel = PlanoCartel.satinada(claro)
                val x = W - 25 - w
                BloquePlano(
                    notas.indices.map { PlacaPlano(Caja(x, arriba + it * (h + 5 * g), w, h), SiluetaPlano.Redonda(.32f * h), piel) },
                    notas.flatMapIndexed { i, nota ->
                        val y = arriba + i * (h + 5 * g)
                        listOf(
                            marca(nota, x + (w - lado) / 2, y + 5 * g + lado / 2, lado, piel.estrella),
                            TextoPlano(nota.texto, x + (w - m.nota(nota.texto, fs)) / 2, y + 9 * g + lado + fs * .73f, fs, PESO, piel.tinta, sombra = SombraPlano.NINGUNA),
                        )
                    },
                )
            }
            FormaNotas.ANILLOS -> {
                val g = crece(72.3f)
                val fs = 21 * g
                val lado = ladoAnillo(fs)
                BloquePlano(anillos = notas.mapIndexed { i, nota -> anillo(nota, W - 25 - lado / 2, arriba + lado / 2 + i * (lado + 6 * g), fs, m) })
            }
            else -> {
                val sola = huecos == 1
                // Cada nota ocupa 1,55 veces su letra, y la pestaña .4 más.
                val fs = min((if (sola) DatoCartel.COLUMNA_SOLA else DatoCartel.COLUMNA).de(c.letra), (hasta - arriba) / (huecos * 1.55f + .4f))
                val lado = if (sola) .95f * fs else 1.2f * fs
                val fila = 1.55f * fs
                val w = 1.6f * fs + lado + (if (sola) .35f else .5f) * fs + notas.maxOf { m.nota(it.texto, fs) }
                val h = n * fila + .4f * fs
                val piel = PlanoCartel.pestana(c.look.color, tono, arriba = true)
                BloquePlano(
                    listOf(PlacaPlano(Caja(W - w, arriba, w, h), SiluetaPlano.Pestana(min(.9f * fs, h / 2), if (sola) 0f else 14f, BordePlano.DERECHA), piel)),
                    notas.flatMapIndexed { i, nota ->
                        val y = arriba + .2f * fs + fila * (i + .5f)
                        listOf(marca(nota, W - w + .8f * fs, y, lado, piel.estrella), texto(nota.texto, W - .8f * fs - m.nota(nota.texto, fs), y, fs, piel.tinta))
                    },
                )
            }
        }
    }

    /** Las notas abajo en la Entrada, impresas en su [tinta] sobre el resguardo. */
    fun enEntrada(c: ContenidoCartel, tinta: Int, m: Medidor): List<PiezaPlano> {
        val n = c.aparte.size
        val centro = H - 31
        val g = min(1 + (c.letra.factor - 1) * .5f, (W - 40) / n / c.aparte.maxOf { 50 + m.nota(it.texto, 26f) })
        val fs = 26 * g
        return listOf(RayaPlano(Caja(30f, H - 62, W - 60, 2f), alfa(tinta, .28f))) + c.aparte.flatMapIndexed { i, nota ->
            val x = 20 + (W - 40) * (i + .5f) / n - (36 * g + m.nota(nota.texto, fs)) / 2
            listOf(marca(nota, x, centro, 28 * g, tinta), texto(nota.texto, x + 36 * g, centro, fs, tinta))
        }
    }

    private fun ladoAnillo(fs: Float) = 2 * (1.53f * fs + 1)

    private fun anillo(n: NotaAparte, x: Float, y: Float, fs: Float, m: Medidor): AnilloPlano {
        // «100%» no cabe entero: se encoge.
        val letra = (.9f * fs).let { it * min(1f, 2f * fs / m.ancho(n.texto, it, 800, LetraPlano.INTER, 0f)) }
        val w = m.ancho(n.texto, letra, 800, LetraPlano.INTER, 0f)
        return AnilloPlano(x, y, 1.25f * fs, .28f * fs, n.parte, TextoPlano(n.texto, x - w / 2, y + letra * .36f, letra, 800, BLANCO), n.web)
    }

    /** Las notas abajo, cada una en su anillo. Una sola, más grande que las cuatro del diseño. */
    private fun anillos(notas: List<NotaAparte>, z: Float, huecos: Int, m: Medidor): BloquePlano {
        val n = notas.size
        val fs1 = if (max(huecos, n) == 1) 33f else 23.5f
        val g = crece(z, .4f, n * (ladoAnillo(fs1) + 10), n, huecos)
        val fs = fs1 * g
        val lado = ladoAnillo(fs)
        val total = n * lado + (n - 1) * 10
        val y = H - 22 - lado / 2
        val l = notas.mapIndexed { i, nota -> anillo(nota, (W - total) / 2 + lado / 2 + i * (lado + 10), y, fs, m) }
        return BloquePlano(anillos = l, pila = H - l.minOf { it.y - it.fuera })
    }

    /**
     * La etiqueta, arriba en el centro, con la forma y el color de la línea de abajo; acaba antes de donde empiezan las
     * marcas. La de lo que está por salir va siempre en cristal ahumado, también donde las otras son claras o de color.
     */
    fun etiqueta(c: ContenidoCartel, tono: Int, claro: Boolean, m: Medidor): BloquePlano {
        val texto = c.rotulo ?: c.etiqueta?.nombre ?: return BloquePlano()
        val look = c.look
        val letra = PlanoCartel.letra(look.letra)
        val suelta = look.forma == FormaCartel.TEXTO && (look.acabado == AcabadoCartel.EDITORIAL || look.acabado == AcabadoCartel.CREDITOS)
        if (suelta) {
            val t = texto.uppercase()
            val fs = min(31.25f * min(c.letra.factor, 1.15f), 31.25f * 440 / m.ancho(t, 31.25f, 600, letra, .18f))
            val w = m.ancho(t, fs, 600, letra, .18f)
            return BloquePlano(
                piezas = listOf(
                    TextoPlano(t, (W - w) / 2, 50f, fs, 600, alfa(BLANCO, .95f), letra, .18f, SombraPlano.FUERTE),
                    RayaPlano(Caja(W / 2 - 1.4f * fs, 64f, 2.8f * fs, 2.5f), alfa(BLANCO, .85f)),
                ),
            )
        }
        val marco = look.forma == FormaCartel.MARCO || look.forma == FormaCartel.TEXTO && look.acabado == AcabadoCartel.TENIDO
        val pildora = look.forma == FormaCartel.PILDORA && look.acabado != AcabadoCartel.EN_COLOR
        val pestana = look.forma == FormaCartel.PESTANA
        val alto = if (pestana || pildora) 1.6f else 1.8f
        val margen = if (pestana || marco) .75f else if (pildora) .55f else .75f
        val y = if (marco || pildora) 10f else 0f
        val fs = min(32.9f * c.letra.factor, if (marco) 37f else 41f).let { it * min(1f, 420 / (m.ancho(texto, it, PESO, letra, 0f) + 2 * margen * it)) }
        val w = m.ancho(texto, fs, PESO, letra, 0f) + 2 * margen * fs
        val h = alto * fs
        val enColor = PielPlano(listOf(tono), BLANCO)
        val piel = when {
            c.etiqueta == EtiquetaCartel.PROXIMAMENTE -> PlanoCartel.pestana(ColorDePestana.CRISTAL, tono, arriba = true)
            pestana -> PlanoCartel.pestana(look.color, tono, arriba = true)
            marco -> PlanoCartel.placa(if (look.forma == FormaCartel.MARCO) look.acabado else AcabadoCartel.BORDE, tono, claro).let { PlanoCartel.ahumar(it, true) }
            pildora -> PlanoCartel.placa(look.acabado, tono, claro)
            look.acabado == AcabadoCartel.EN_COLOR || look.acabado == AcabadoCartel.SUAVE -> enColor
            else -> PlanoCartel.satinada(claro)
        }
        val silueta = when {
            pestana -> SiluetaPlano.Pestana(h / 2, .8f * h, BordePlano.ARRIBA)
            marco -> SiluetaPlano.Redonda(.55f * fs)
            pildora -> SiluetaPlano.Redonda(h / 2)
            else -> SiluetaPlano.Colgada(.45f * fs)
        }
        return BloquePlano(
            listOf(PlacaPlano(Caja((W - w) / 2, y, w, h), silueta, piel)),
            listOf(TextoPlano(texto, (W - w) / 2 + margen * fs, y + h / 2 + fs * .36f, fs, PESO, piel.tinta, letra, sombra = SombraPlano.NINGUNA)),
        )
    }
}
