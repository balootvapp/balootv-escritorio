package app.balootv.escritorio.carteles

import app.balootv.cerebro.cabecera.TratoLogo
import app.balootv.cerebro.carteles.AnilloPlano
import app.balootv.cerebro.carteles.BordePlano
import app.balootv.cerebro.carteles.Caja
import app.balootv.cerebro.carteles.ColorCartel
import app.balootv.cerebro.carteles.ContenidoCartel
import app.balootv.cerebro.carteles.EstiloCartel
import app.balootv.cerebro.carteles.EstrellaPlano
import app.balootv.cerebro.carteles.FranjaPlano
import app.balootv.cerebro.carteles.LetraPlano
import app.balootv.cerebro.carteles.LogoWebPlano
import app.balootv.cerebro.carteles.LuzCartel
import app.balootv.cerebro.carteles.Medidor
import app.balootv.cerebro.carteles.PiezaPlano
import app.balootv.cerebro.carteles.PlacaPlano
import app.balootv.cerebro.carteles.PlanoCartel
import app.balootv.cerebro.carteles.RayaPlano
import app.balootv.cerebro.carteles.ResguardoPlano
import app.balootv.cerebro.carteles.SiluetaPlano
import app.balootv.cerebro.carteles.SombraPlano
import app.balootv.cerebro.carteles.TextoPlano
import app.balootv.cerebro.nota.WebNota
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorFilter
import org.jetbrains.skia.ColorMatrix
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Data
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontEdging
import org.jetbrains.skia.FontHinting
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.FontVariation
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Matrix33
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.PaintStrokeCap
import org.jetbrains.skia.PaintStrokeJoin
import org.jetbrains.skia.Path
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Shader
import org.jetbrains.skia.Surface
import org.jetbrains.skia.TextBlob
import org.jetbrains.skia.Typeface
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.sin

/** Los píxeles de [b] como los da Android: un entero por píxel (alfa, rojo, verde y azul), sin multiplicar por el alfa. */
private fun pixeles(b: Bitmap): IntArray {
    val info = ImageInfo(b.width, b.height, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL)
    val bytes = b.readPixels(info, b.width * 4, 0, 0) ?: return IntArray(b.width * b.height)
    return IntArray(b.width * b.height).also { ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(it) }
}

/**
 * Lo que se mira de un logotipo para saber cómo enseñarlo ([TratoLogo] y [ColorCartel.esMacizo]). Reducido como lo hace Android, sin
 * promediar, porque las medidas de esas reglas se tomaron así y al promediar se pierden los filos.
 */
internal fun muestraDeLogo(logo: Image): IntArray {
    val w = ColorCartel.ANCHO_LOGO
    val h = (w * logo.height / logo.width.toFloat()).toInt().coerceIn(1, 160)
    val chico = Bitmap().apply { allocN32Pixels(w, h); erase(0) }
    Canvas(chico).drawImageRect(logo, Rect.makeWH(logo.width.toFloat(), logo.height.toFloat()), Rect.makeWH(w.toFloat(), h.toFloat()), SamplingMode.LINEAR, Paint(), true)
    return pixeles(chico)
}

/**
 * Pinta un cartel entero (imagen, degradado, logotipo y letras) en una sola imagen, fuera del hilo de la interfaz: al
 * desplazar una fila, un cartel de cualquier estilo cuesta lo mismo que el de siempre, copiar una imagen. Todo en el
 * lienzo de [PlanoCartel]; aquí no se decide nada. Es el pintor de la tele escrito sobre Skia, que es
 * lo que dibuja el programa: las mismas pasadas, en el mismo orden.
 */
class PintorCartel {
    private val inter: Typeface = letra("inter_variable.ttf")
    // La marcada, ya con su peso (600): solo se lee si se usa.
    private val oswald: Typeface by lazy { runCatching { letra("oswald_semibold.ttf") }.getOrDefault(inter) }
    private val tipos = HashMap<String, Typeface>()

    private fun letra(fichero: String): Typeface {
        val bytes = checkNotNull(PintorCartel::class.java.getResourceAsStream("/fuentes/$fichero")) { "falta la letra $fichero" }.use { it.readBytes() }
        return checkNotNull(FontMgr.default.makeFromData(Data.makeFromBytes(bytes))) { "no se entiende la letra $fichero" }
    }

    /** Una letra lista para medir o pintar: su tipo con su tamaño y lo que se abre cada letra, ya en unidades del lienzo. */
    private class Letra(val tipo: Font, val abre: Float, val peso: Int)

    /** La letra del sistema que tiene un signo que la nuestra no (chino, japonés, coreano…), por su peso. Sin ninguna, null. */
    private val deReserva = HashMap<Pair<Int, Int>, Typeface?>()

    private fun reserva(signo: Int, peso: Int): Typeface? = synchronized(deReserva) {
        deReserva.getOrPut(signo to peso) {
            runCatching { FontMgr.default.matchFamilyStyleCharacter(null, FontStyle.NORMAL.withWeight(peso), null, signo) }.getOrNull()
        }
    }

    /**
     * [texto] en trozos, cada uno con una letra que lo sabe pintar. Skia no cambia de letra por su cuenta, como sí hace el resto del
     * programa, y pondría un cuadro vacío por cada signo que falte. Casi siempre es un solo trozo.
     */
    private fun trozos(texto: String, l: Letra): List<Pair<String, Font>> {
        if (l.tipo.getStringGlyphs(texto).none { it == SIN_LETRA }) return listOf(texto to l.tipo)
        val salida = ArrayList<Pair<StringBuilder, Font>>()
        for (signo in texto.codePoints().toArray()) {
            val anterior = salida.lastOrNull()
            val tipo = when {
                l.tipo.getUTF32Glyph(signo) != SIN_LETRA -> l.tipo
                anterior != null && anterior.second.getUTF32Glyph(signo) != SIN_LETRA -> anterior.second
                else -> reserva(signo, l.peso)?.let { t ->
                    anterior?.second?.takeIf { it.typeface?.uniqueId == t.uniqueId } ?: l.tipo.makeWithSize(l.tipo.size).also { it.setTypeface(t) }
                } ?: l.tipo
            }
            if (anterior != null && anterior.second === tipo) anterior.first.appendCodePoint(signo)
            else salida += StringBuilder().appendCodePoint(signo) to tipo
        }
        return salida.map { (t, f) -> t.toString() to f }
    }

    /** Si [texto] se puede escribir entero, con nuestra letra o con una de reserva. */
    internal fun tieneLetras(texto: String): Boolean =
        trozos(texto, pon(40f, 700, LetraPlano.INTER, 0f)).all { (t, f) -> f.getStringGlyphs(t).none { it == SIN_LETRA } }

    /**
     * El tipo de letra de Inter con su peso y su corte según el tamaño al que se ve (0,4 px por unidad, como en la tele).
     * La estrecha es la misma Inter en negrita, estrechada: Windows no trae una letra condensada como la de Android.
     */
    private fun pon(tamano: Float, peso: Int, letra: LetraPlano, espaciado: Float): Letra {
        val corte = (tamano * PX_POR_UNIDAD).coerceIn(14f, 32f).toInt()
        val tipo = when (letra) {
            LetraPlano.OSWALD -> oswald
            LetraPlano.ESTRECHA -> variante(700, corte)
            LetraPlano.INTER -> variante(peso, corte)
        }
        val f = Font(tipo, tamano).apply {
            isSubpixel = true
            isLinearMetrics = true
            edging = FontEdging.ANTI_ALIAS
            hinting = FontHinting.NONE
            if (letra == LetraPlano.ESTRECHA) scaleX = ANCHO_ESTRECHA
        }
        return Letra(f, espaciado * tamano, if (letra == LetraPlano.ESTRECHA) 700 else peso)
    }

    private fun variante(peso: Int, corte: Int): Typeface = synchronized(tipos) {
        tipos.getOrPut("$peso|$corte") {
            runCatching { inter.makeClone(arrayOf(FontVariation("wght", peso.toFloat()), FontVariation("opsz", corte.toFloat()))) }.getOrDefault(inter)
        }
    }

    val medidor = Medidor { texto, tamano, peso, letra, espaciado ->
        val l = pon(tamano, peso, letra, espaciado)
        trozos(texto, l).sumOf { (t, f) -> f.measureTextWidth(t).toDouble() }.toFloat() + l.abre * texto.length
    }

    /** La muestra de la que sale la luz de la imagen, ya recortada a 2:3. */
    fun luzDe(imagen: Image): LuzCartel {
        val w = ColorCartel.ANCHO_MUESTRA
        val h = ColorCartel.ALTO_MUESTRA
        val m = Bitmap().apply { allocN32Pixels(w, h); erase(0) }
        cubrir(Canvas(m), imagen, Rect.makeWH(w.toFloat(), h.toFloat()), .5f, Paint())
        return ColorCartel.luzDe(pixeles(m))
    }

    /** El cartel de [c] a [ancho] × [alto] píxeles. [imagen] y [bajado], el logotipo, ya leídos. */
    fun pintar(c: ContenidoCartel, imagen: Image?, bajado: Image?, luz: LuzCartel, ancho: Int, alto: Int): Bitmap {
        // En la Entrada el logotipo va en la tinta de su resguardo; en las demás, sobre la imagen oscurecida.
        val trato = if (bajado == null || c.estilo == EstiloCartel.ENTRADA) TratoLogo.TAL_CUAL else TratoLogo.enCartel(muestraDeLogo(bajado))
        val logo = bajado.takeIf { trato != TratoLogo.NOMBRE }
        val plano = PlanoCartel.de(c, logo?.let { it.width / it.height.toFloat() }, luz, medidor)
        val hecho = Bitmap().apply { allocN32Pixels(ancho, alto); erase(0) }
        val l = Canvas(hecho)
        l.scale(ancho / PlanoCartel.ANCHO, alto / PlanoCartel.ALTO)
        val r = plano.resguardo
        val hueco = Rect.makeLTRB(0f, 0f, PlanoCartel.ANCHO, r?.corte ?: PlanoCartel.ALTO)
        if (imagen == null) l.drawRect(Rect.makeWH(PlanoCartel.ANCHO, PlanoCartel.ALTO), Paint().apply { color = SIN_IMAGEN })
        else cubrir(l, imagen, hueco, if (r != null) .28f else .5f, Paint().apply {
            isDither = true
            if (c.gris) colorFilter = grises(if (r != null) .85f else .8f)
        })
        if (r == null) {
            plano.franja?.let {
                if (imagen != null) {
                    if (it.suavizada) suavizar(hecho, l, it)
                    franja(l, it, if (c.gris) GRIS_TINTE else luz.tono)
                }
            }
            if (plano.velo) degradado(l, PlanoCartel.ALTO * .74f, PlanoCartel.ALTO, floatArrayOf(0f, .65f, 1f), intArrayOf(0, negro(.45f), negro(.72f)))
            if (plano.sombraArriba) degradado(l, 0f, PlanoCartel.ALTO * .25f, floatArrayOf(0f, 1f), intArrayOf(negro(.375f), 0))
        } else resguardo(l, r)
        logo?.let { plano.logo?.let { caja -> logo(l, it, caja, luz, r, trato == TratoLogo.EN_BLANCO, ancho) } }
        plano.nombre.forEach { texto(l, it, if (r == null) SombraPlano.FUERTE else SombraPlano.NINGUNA) }
        plano.placas.forEach { placa(l, it) }
        plano.anillos.forEach { anillo(l, it) }
        plano.piezas.forEach { pieza(l, it, plano.sombra) }
        l.close()
        hecho.setImmutable()
        return hecho
    }

    /** Sin color y algo más oscura: los pesos de cada color son los de Android. */
    private fun grises(brillo: Float): ColorFilter {
        val r = .213f * brillo
        val g = .715f * brillo
        val b = .072f * brillo
        return ColorFilter.makeMatrix(ColorMatrix(r, g, b, 0f, 0f, r, g, b, 0f, 0f, r, g, b, 0f, 0f, 0f, 0f, 0f, 1f, 0f))
    }

    /** La imagen llenando [hueco], recortada; [vertical]: por dónde se corta (0 arriba, 1 abajo). */
    private fun cubrir(l: Canvas, b: Image, hueco: Rect, vertical: Float, p: Paint) {
        val e = maxOf(hueco.width / b.width, hueco.height / b.height)
        val w = b.width * e
        val h = b.height * e
        val x = hueco.left - (w - hueco.width) / 2
        val y = hueco.top - (h - hueco.height) * vertical
        l.save()
        l.clipRect(hueco)
        l.drawImageRect(b, Rect.makeWH(b.width.toFloat(), b.height.toFloat()), Rect.makeXYWH(x, y, w, h), FINO, p, true)
        l.restore()
    }

    private fun degradado(l: Canvas, arriba: Float, abajo: Float, paradas: FloatArray, colores: IntArray) {
        l.drawRect(Rect.makeLTRB(0f, arriba, PlanoCartel.ANCHO, abajo), Paint().apply {
            isDither = true
            shader = Shader.makeLinearGradient(0f, arriba, 0f, abajo, colores, paradas)
        })
    }

    private fun franja(l: Canvas, f: FranjaPlano, tono: Int) {
        val t = FranjaPlano.PARADAS
        val arriba = PlanoCartel.ALTO - f.alto
        degradado(l, arriba, PlanoCartel.ALTO, t, IntArray(t.size) { negro(f.oscuro * f.curva(t[it])) })
        if (f.tinte > 0) {
            val tinte = ColorCartel.mezcla(tono, f.hacia)
            degradado(l, arriba, PlanoCartel.ALTO, t, IntArray(t.size) { ColorCartel.alfa(tinte, f.tinte * f.curva(t[it])) })
        }
    }

    /** [origen] a [w] × [h] píxeles, en una imagen aparte. */
    private fun aTamano(origen: Image, w: Int, h: Int, como: SamplingMode): Image {
        val s = Surface.makeRasterN32Premul(w, h)
        s.canvas.drawImageRect(origen, Rect.makeWH(origen.width.toFloat(), origen.height.toFloat()), Rect.makeWH(w.toFloat(), h.toFloat()), como, Paint(), true)
        return s.makeImageSnapshot().also { s.close() }
    }

    /**
     * La parte de abajo de [hecho] sin detalle, entrando poco a poco: una copia diminuta ampliada en dos pasos, que se hace
     * una vez por cartel, al componerlo.
     */
    private fun suavizar(hecho: Bitmap, l: Canvas, f: FranjaPlano) {
        val entera = Image.makeFromBitmap(hecho)
        var w = hecho.width
        var h = hecho.height
        while (w > 24) { w = (w / 2).coerceAtLeast(1); h = (h / 2).coerceAtLeast(1) }
        val chica = aTamano(entera, w, h, FINO)
        // Un paso intermedio quita los rombos que deja ampliar de golpe.
        val media = aTamano(chica, w * 4, h * 4, SamplingMode.LINEAR)
        val arriba = PlanoCartel.ALTO - f.alto
        val capa = l.saveLayer(Rect.makeLTRB(0f, arriba, PlanoCartel.ANCHO, PlanoCartel.ALTO), null)
        l.drawImageRect(media, Rect.makeWH(media.width.toFloat(), media.height.toFloat()), Rect.makeWH(PlanoCartel.ANCHO, PlanoCartel.ALTO), SamplingMode.LINEAR, Paint(), true)
        val t = FranjaPlano.PARADAS
        l.drawRect(Rect.makeLTRB(0f, arriba, PlanoCartel.ANCHO, PlanoCartel.ALTO), Paint().apply {
            shader = Shader.makeLinearGradient(0f, arriba, 0f, PlanoCartel.ALTO, IntArray(t.size) { negro((f.curva(t[it]) * 1.6f).coerceAtMost(1f)) }, t)
            blendMode = BlendMode.DST_IN
        })
        l.restoreToCount(capa)
        entera.close(); chica.close(); media.close()
    }

    private fun resguardo(l: Canvas, r: ResguardoPlano) {
        val y = r.corte
        degradado(l, y - 70, y, floatArrayOf(0f, 1f), intArrayOf(0, negro(.42f)))
        degradado(l, y, PlanoCartel.ALTO, floatArrayOf(0f, 1f), intArrayOf(r.arriba, r.abajo))
        val p = Paint().apply { isAntiAlias = true }
        val claro = ColorCartel.luz(r.arriba) > .5f
        for (i in 0 until ContenidoCartel.PUNTOS) {
            val lleno = i < r.llenos
            // En un resguardo claro, el blanco necesita un cerco.
            if (lleno && claro) l.drawCircle(ResguardoPlano.PRIMERO + i * ResguardoPlano.PASO, y, 9f, p.apply { color = negro(.62f) })
            p.color = if (lleno) BLANCO else negro(.62f)
            l.drawCircle(ResguardoPlano.PRIMERO + i * ResguardoPlano.PASO, y, if (lleno) 7f else 5.5f, p)
        }
        r.separador?.let { s ->
            p.color = ColorCartel.alfa(r.tinta, .38f)
            var a = s.y
            while (a < s.abajo) { l.drawRect(Rect.makeLTRB(s.x, a, s.derecha, minOf(a + 7, s.abajo)), p); a += 15 }
        }
        p.color = BLANCO
        p.blendMode = BlendMode.CLEAR
        l.drawCircle(0f, y, ResguardoPlano.MUESCA, p)
        l.drawCircle(PlanoCartel.ANCHO, y, ResguardoPlano.MUESCA, p)
    }

    private fun logo(l: Canvas, b: Image, caja: Caja, luz: LuzCartel, r: ResguardoPlano?, enBlanco: Boolean, anchoPx: Int) {
        val sitio = Rect.makeLTRB(caja.x, caja.y, caja.derecha, caja.abajo)
        val p = Paint().apply { isAntiAlias = true }
        if (r != null) {
            if (!ColorCartel.esMacizo(muestraDeLogo(b))) p.colorFilter = ColorFilter.makeBlend(r.tinta, BlendMode.SRC_IN)
        } else {
            if (enBlanco) p.colorFilter = ColorFilter.makeBlend(BLANCO, BlendMode.SRC_IN)
            sombraLogo(l, b, sitio, if (luz.tituloClaro) .8f else .5f)
        }
        // Acercado antes al tamaño al que se va a pintar: de golpe a mucho menos se comería los trazos finos.
        val destino = (caja.ancho * anchoPx / PlanoCartel.ANCHO).toInt().coerceAtLeast(1)
        if (b.width > 2 * destino && b.height > 3) {
            val alto = (b.height * 2L * destino / b.width).toInt().coerceAtLeast(1)
            val cerca = aTamano(b, 2 * destino, alto, FINO)
            l.drawImageRect(cerca, Rect.makeWH(cerca.width.toFloat(), cerca.height.toFloat()), sitio, FINO, p, true)
            cerca.close()
        } else l.drawImageRect(b, Rect.makeWH(b.width.toFloat(), b.height.toFloat()), sitio, FINO, p, true)
    }

    /** Sombra suave del logotipo: una copia diminuta en negro, ampliada (sin difuminar). */
    private fun sombraLogo(l: Canvas, b: Image, sitio: Rect, fuerza: Float) {
        val aire = 24f
        val e = .07f
        val w = ((sitio.width + 2 * aire) * e).toInt().coerceAtLeast(3)
        val h = ((sitio.height + 2 * aire) * e).toInt().coerceAtLeast(3)
        val s = Surface.makeRasterN32Premul(w, h)
        s.canvas.drawImageRect(
            b, Rect.makeWH(b.width.toFloat(), b.height.toFloat()), Rect.makeLTRB(aire * e, aire * e, w - aire * e, h - aire * e), FINO,
            Paint().apply { colorFilter = ColorFilter.makeBlend(NEGRO, BlendMode.SRC_IN) }, true,
        )
        val chica = s.makeImageSnapshot()
        s.close()
        val donde = Rect.makeLTRB(sitio.left - aire, sitio.top - aire + 4, sitio.right + aire, sitio.bottom + aire + 4)
        l.drawImageRect(chica, Rect.makeWH(w.toFloat(), h.toFloat()), donde, SamplingMode.LINEAR, Paint().apply { color = ColorCartel.alfa(BLANCO, fuerza) }, true)
        chica.close()
    }

    private fun placa(l: Canvas, p: PlacaPlano) {
        val c = Rect.makeLTRB(p.caja.x, p.caja.y, p.caja.derecha, p.caja.abajo)
        val forma = Path()
        when (val s = p.silueta) {
            is SiluetaPlano.Redonda -> forma.addRRect(RRect.makeLTRB(c.left, c.top, c.right, c.bottom, s.radio))
            is SiluetaPlano.Barra -> forma.addRRect(RRect.makeComplexLTRB(c.left, c.top, c.right, c.bottom, floatArrayOf(s.radio, s.radio, s.radio, s.radio, 0f, 0f, 0f, 0f)))
            is SiluetaPlano.Colgada -> forma.addRRect(RRect.makeComplexLTRB(c.left, c.top, c.right, c.bottom, floatArrayOf(0f, 0f, 0f, 0f, s.radio, s.radio, s.radio, s.radio)))
            is SiluetaPlano.Pestana -> pestana(forma, p.caja, s)
        }
        val piel = p.piel
        val pincel = Paint().apply { isAntiAlias = true; isDither = true }
        if (piel.colores.size == 1) pincel.color = piel.colores[0]
        else pincel.shader = Shader.makeLinearGradient(0f, c.top, 0f, c.bottom, piel.colores.toIntArray(), piel.paradas?.toFloatArray())
        if (piel.conSombra) pincel.imageFilter = sombra(6f, 0f, 2f, negro(.4f))
        l.drawPath(forma, pincel)
        piel.encima?.let { l.drawPath(forma, Paint().apply { isAntiAlias = true; color = it }) }
        if (piel.borde.isNotEmpty()) l.drawPath(forma, Paint().apply {
            isAntiAlias = true
            mode = PaintMode.STROKE
            strokeWidth = piel.grosor
            if (piel.borde.size == 1) color = piel.borde[0]
            else shader = Shader.makeLinearGradient(c.left, c.top, c.right, c.bottom, piel.borde.toIntArray(), null)
        })
    }

    /** Se dibuja como si colgara del borde de arriba y se lleva a su borde. */
    private fun pestana(p: Path, c: Caja, s: SiluetaPlano.Pestana) {
        val aLaDerecha = s.borde == BordePlano.DERECHA
        val inicio = if (aLaDerecha) c.y else c.x
        val largo = if (aLaDerecha) c.alto else c.ancho
        val d = if (aLaDerecha) c.ancho else c.alto
        val fin = inicio + largo
        val q = minOf(s.vuelo, d - s.radio)
        val r = s.radio
        p.moveTo(inicio - s.vuelo, 0f)
        p.quadTo(inicio, 0f, inicio, q)
        p.lineTo(inicio, d - r)
        p.arcTo(Rect.makeLTRB(inicio, d - 2 * r, inicio + 2 * r, d), 180f, -90f, false)
        p.lineTo(fin - r, d)
        p.arcTo(Rect.makeLTRB(fin - 2 * r, d - 2 * r, fin, d), 90f, -90f, false)
        p.lineTo(fin, q)
        p.quadTo(fin, 0f, fin + s.vuelo, 0f)
        p.closePath()
        p.transform(
            when (s.borde) {
                BordePlano.DERECHA -> Matrix33(0f, -1f, c.derecha, 1f, 0f, 0f, 0f, 0f, 1f)
                BordePlano.ABAJO -> Matrix33(1f, 0f, 0f, 0f, -1f, c.abajo, 0f, 0f, 1f)
                BordePlano.ARRIBA -> Matrix33(1f, 0f, 0f, 0f, 1f, c.y, 0f, 0f, 1f)
            },
        )
    }

    private fun anillo(l: Canvas, a: AnilloPlano) {
        val p = Paint().apply { isAntiAlias = true }
        p.color = FONDO_ANILLO
        p.imageFilter = sombra(6f, 0f, 2f, negro(.4f))
        l.drawCircle(a.x, a.y, a.fuera, p)
        p.imageFilter = null
        p.mode = PaintMode.STROKE
        p.strokeWidth = 1f
        p.color = ColorCartel.alfa(BLANCO, .3f)
        l.drawCircle(a.x, a.y, a.fuera, p)
        p.strokeWidth = a.trazo
        p.color = ColorCartel.alfa(BLANCO, .18f)
        l.drawCircle(a.x, a.y, a.radio, p)
        p.strokeCap = PaintStrokeCap.ROUND
        p.color = a.web?.color ?: DORADO
        if (a.parte > 0f) l.drawArc(a.x - a.radio, a.y - a.radio, a.x + a.radio, a.y + a.radio, -90f, 360 * a.parte, false, p)
        texto(l, a.texto, SombraPlano.NINGUNA)
        // De quién es la nota: su logotipo, o la estrella si es una sola, como en los demás estilos (puede ser la de TMDB).
        val lado = a.fuera * .8f
        val x = a.x + .76f * a.radio
        val y = a.y + .76f * a.radio
        l.drawCircle(x, y, lado / 2, Paint().apply { isAntiAlias = true; color = FONDO_CHAPA })
        val web = a.web
        if (web == null) estrella(l, EstrellaPlano(x - lado * .36f, y, lado * .72f, null), SombraPlano.NINGUNA)
        else logoWeb(l, LogoWebPlano(web, x - lado * .36f, y, lado * .72f))
    }

    /**
     * El logotipo de una web: dibujos propios y sencillos, lo justo para reconocerla, en un cuadro de 24 × 24. De un solo
     * color, los detalles van calados en oscuro.
     */
    private fun logoWeb(l: Canvas, w: LogoWebPlano) {
        val relleno = Paint().apply { isAntiAlias = true }
        val trazo = Paint().apply { isAntiAlias = true; mode = PaintMode.STROKE; strokeCap = PaintStrokeCap.ROUND; strokeJoin = PaintStrokeJoin.ROUND }
        val solo = w.color
        fun fondo(color: Int) = relleno.apply { shader = null; this.color = solo ?: color }
        fun detalle(color: Int, grosor: Float) = trazo.apply { this.color = if (solo != null) CALADO else color; strokeWidth = grosor }
        fun redondo(x0: Float, y0: Float, x1: Float, y1: Float, radio: Float, p: Paint) = l.drawRRect(RRect.makeLTRB(x0, y0, x1, y1, radio), p)
        l.save()
        l.translate(w.x, w.centroY - w.lado / 2)
        l.scale(w.lado / 24, w.lado / 24)
        // Sin placa debajo, un cerco oscuro para que se vea sobre cualquier cartel.
        if (w.sombra != SombraPlano.NINGUNA) relleno.imageFilter = sombra(3f, 0f, .6f, negro(.8f))
        when (w.web) {
            WebNota.IMDB -> {
                redondo(1f, 5f, 23f, 19f, 3f, fondo(0xFFF5C518.toInt()))
                val p = Path().apply {
                    moveTo(4.6f, 9f); lineTo(4.6f, 15f)
                    moveTo(7.4f, 15f); lineTo(7.4f, 9f); lineTo(9.4f, 12.6f); lineTo(11.4f, 9f); lineTo(11.4f, 15f)
                    moveTo(14.2f, 9f); lineTo(14.2f, 15f); lineTo(15f, 15f); quadTo(16.8f, 15f, 16.8f, 13f); lineTo(16.8f, 11f); quadTo(16.8f, 9f, 15f, 9f); closePath()
                    moveTo(19.4f, 8.6f); lineTo(19.4f, 15f)
                    addCircle(20.1f, 13.4f, 1.3f)
                }
                l.drawPath(p, detalle(0xFF101010.toInt(), 1.4f))
            }
            WebNota.TMDB -> {
                fondo(0xFF01B4E4.toInt())
                if (solo == null) relleno.shader = Shader.makeLinearGradient(1f, 0f, 23f, 0f, intArrayOf(0xFF90CEA1.toInt(), 0xFF01B4E4.toInt()), null)
                redondo(1f, 5.5f, 23f, 18.5f, 6.5f, relleno)
                val p = Path().apply {
                    moveTo(5.6f, 9.4f); lineTo(10f, 9.4f); moveTo(7.8f, 9.4f); lineTo(7.8f, 14.8f)
                    moveTo(12.6f, 14.8f); lineTo(12.6f, 9.4f); lineTo(15.2f, 12.6f); lineTo(17.8f, 9.4f); lineTo(17.8f, 14.8f)
                }
                l.drawPath(p, detalle(0xFF0D253F.toInt(), 1.7f))
            }
            WebNota.TOMATOES -> {
                l.drawCircle(12f, 13.8f, 8.6f, fondo(0xFFFA320A.toInt()))
                relleno.imageFilter = null
                val hojas = Path().apply { moveTo(6.4f, 5f); quadTo(12f, 6.4f, 17.6f, 5f); quadTo(15.6f, 9.6f, 12f, 9.6f); quadTo(8.4f, 9.6f, 6.4f, 5f); closePath(); addRect(Rect.makeLTRB(11.3f, 1.8f, 12.9f, 6f)) }
                l.drawPath(hojas, relleno.apply { color = if (solo != null) CALADO else 0xFF2C9C34.toInt() })
            }
            WebNota.METACRITIC -> {
                l.drawCircle(12f, 12f, 11f, fondo(0xFFFFCC34.toInt()))
                relleno.imageFilter = null
                l.drawCircle(12f, 12f, 8.8f, relleno.apply { color = CALADO })
                val m = Path().apply { moveTo(7.6f, 15.4f); lineTo(7.6f, 9f); lineTo(12f, 13.4f); lineTo(16.4f, 9f); lineTo(16.4f, 15.4f) }
                l.drawPath(m, trazo.apply { color = solo ?: BLANCO; strokeWidth = 2f })
            }
            WebNota.TRAKT -> {
                l.drawCircle(12f, 12f, 10.6f, fondo(0xFFED1C24.toInt()))
                val v = Path().apply { moveTo(7f, 12.4f); lineTo(10.6f, 16f); lineTo(17.2f, 8.6f) }
                l.drawPath(v, detalle(BLANCO, 2.4f))
            }
            WebNota.LETTERBOXD -> {
                l.drawCircle(4.8f, 12f, 4.3f, fondo(0xFFFF8000.toInt()))
                l.drawCircle(19.2f, 12f, 4.3f, fondo(0xFF40BCF4.toInt()))
                l.drawCircle(12f, 12f, 4.3f, fondo(0xFF00E054.toInt()))
            }
        }
        l.restore()
    }

    private fun pieza(l: Canvas, p: PiezaPlano, sombra: SombraPlano) {
        when (p) {
            is TextoPlano -> texto(l, p, p.sombra ?: sombra)
            is EstrellaPlano -> estrella(l, p, p.sombra ?: sombra)
            is LogoWebPlano -> logoWeb(l, p)
            is RayaPlano -> l.drawRect(Rect.makeLTRB(p.caja.x, p.caja.y, p.caja.derecha, p.caja.abajo), Paint().apply { isAntiAlias = true; color = p.color })
        }
    }

    /** La sombra de Android (radio, desplazamiento y color) como filtro de Skia. */
    private fun sombra(radio: Float, dx: Float, dy: Float, color: Int): ImageFilter {
        val sigma = radio * .57735f + .5f
        return ImageFilter.makeDropShadow(dx, dy, sigma, sigma, color)
    }

    /** Pinta con las sombras de [sombra] debajo (cada una es otra pasada). */
    private inline fun conSombra(p: Paint, sombra: SombraPlano, pasada: () -> Unit) {
        when (sombra) {
            SombraPlano.NINGUNA -> Unit
            SombraPlano.FINA -> p.imageFilter = sombra(3f, 0f, 1.5f, negro(.7f))
            SombraPlano.MEDIA -> {
                p.imageFilter = sombra(9f, 0f, 5f, negro(.55f))
                pasada()
                p.imageFilter = sombra(3f, 0f, 2f, negro(.8f))
            }
            SombraPlano.FUERTE -> {
                p.imageFilter = sombra(10f, 0f, 0f, negro(.8f))
                pasada()
                p.imageFilter = sombra(3.5f, 0f, 1.5f, negro(.95f))
            }
        }
        pasada()
        p.imageFilter = null
    }

    private fun texto(l: Canvas, t: TextoPlano, sombra: SombraPlano) {
        val letra = pon(t.tamano, t.peso, t.letra, t.espaciado)
        val p = Paint().apply { isAntiAlias = true; color = t.color }
        val trozos = trozos(t.texto, letra)
        if (letra.abre == 0f) {
            var x = t.x
            val sitios = trozos.map { (texto, tipo) -> x.also { x += tipo.measureTextWidth(texto) } }
            conSombra(p, sombra) { trozos.forEachIndexed { i, (texto, tipo) -> l.drawString(texto, sitios[i], t.y, tipo, p) } }
            return
        }
        // Skia no abre las letras por su cuenta: cada una va a su sitio, con la mitad de lo que se abre a cada lado.
        var x = letra.abre / 2
        val hechos = trozos.mapNotNull { (texto, tipo) ->
            val signos = tipo.getStringGlyphs(texto)
            val anchos = tipo.getWidths(signos)
            val sitios = FloatArray(signos.size)
            for (i in signos.indices) { sitios[i] = x; x += anchos[i] + letra.abre }
            if (signos.isEmpty()) null else TextBlob.makeFromPosH(signos, sitios, 0f, tipo)
        }
        conSombra(p, sombra) { hechos.forEach { l.drawTextBlob(it, t.x, t.y, p) } }
        hechos.forEach { it.close() }
    }

    private fun estrella(l: Canvas, e: EstrellaPlano, sombra: SombraPlano) {
        val r = e.lado / 2
        val cx = e.x + r
        val cy = e.centroY + .08f * r
        val forma = Path()
        for (i in 0 until 10) {
            val radio = if (i % 2 == 0) r else r * .382f * 1.12f
            val a = Math.toRadians(-90.0 + i * 36)
            val x = cx + radio * cos(a).toFloat()
            val y = cy + radio * sin(a).toFloat()
            if (i == 0) forma.moveTo(x, y) else forma.lineTo(x, y)
        }
        forma.closePath()
        val p = Paint().apply { isAntiAlias = true }
        val color = e.color
        if (color != null) p.color = color
        else p.shader = Shader.makeLinearGradient(0f, cy - r, 0f, cy + r, intArrayOf(0xFFFCD34D.toInt(), 0xFFF59E0B.toInt()), null)
        conSombra(p, sombra) { l.drawPath(forma, p) }
    }

    companion object {
        /** Lo que mide una unidad del lienzo para elegir el corte de la letra: el de la tele, para que los estilos se vean iguales. */
        private const val PX_POR_UNIDAD = .4f
        /** Lo que se estrecha Inter para hacer de letra estrecha. */
        const val ANCHO_ESTRECHA = .82f
        /** El signo que da Skia cuando la letra no lo tiene. */
        private const val SIN_LETRA: Short = 0
        private const val SIN_IMAGEN = 0xFF2A2A2E.toInt()
        private const val GRIS_TINTE = 0xFF303030.toInt()
        private const val BLANCO = 0xFFFFFFFF.toInt()
        private const val NEGRO = 0xFF000000.toInt()
        /** El amarillo de la nota de IMDb. */
        private const val DORADO = 0xFFF5C518.toInt()
        private const val FONDO_ANILLO = 0xC7080A10.toInt()
        /** Los detalles de un logotipo de un solo color. */
        private const val CALADO = 0xFF141414.toInt()
        private const val FONDO_CHAPA = 0xE6080A10.toInt()
        /** Al encoger una imagen, con sus copias a la mitad: sin ellas se salta píxeles y los trazos finos bailan. */
        private val FINO: SamplingMode = FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR)
        private fun negro(a: Float) = ColorCartel.alfa(0, a)
    }
}
