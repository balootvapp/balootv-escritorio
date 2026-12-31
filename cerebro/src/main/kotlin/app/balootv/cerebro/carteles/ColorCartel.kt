package app.balootv.cerebro.carteles

// Como en la app de Android TV.

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Lo que se mira de una imagen para escribir encima: si la zona de abajo, la del título y la de arriba son claras, y el color del
 * cartel para el resguardo de la Entrada (0xFFrrggbb).
 */
data class LuzCartel(val abajoClaro: Boolean, val tituloClaro: Boolean, val tono: Int, val arribaClaro: Boolean = false) {
    fun aTexto(): String = listOf(abajoClaro, tituloClaro, arribaClaro).joinToString("") { if (it) "1" else "0" } + "#${(tono and 0xFFFFFF).toString(16)}"

    companion object {
        fun deTexto(t: String): LuzCartel? {
            // Lo guardado antes de mirar la parte de arriba no lleva la almohadilla: se vuelve a calcular.
            if (t.length < 5 || t[3] != '#') return null
            val tono = t.substring(4).toIntOrNull(16) ?: return null
            return LuzCartel(t[0] == '1', t[1] == '1', OPACO or tono, t[2] == '1')
        }

        /** Sin imagen: el gris de un cartel vacío. */
        val SIN_IMAGEN = LuzCartel(abajoClaro = false, tituloClaro = false, tono = ColorCartel.tono(0xFF1C1C1E.toInt()))
    }
}

private const val OPACO = 0xFF shl 24

/** Las cuentas de color de los carteles, sin Android. */
object ColorCartel {
    /** La muestra que se mira de cada imagen. */
    const val ANCHO_MUESTRA = 50
    const val ALTO_MUESTRA = 75

    private fun r(c: Int) = c shr 16 and 255
    private fun g(c: Int) = c shr 8 and 255
    private fun b(c: Int) = c and 255
    private fun color(r: Float, g: Float, b: Float) =
        OPACO or (r.roundToInt().coerceIn(0, 255) shl 16) or (g.roundToInt().coerceIn(0, 255) shl 8) or b.roundToInt().coerceIn(0, 255)

    fun alfa(c: Int, a: Float): Int = (c and 0xFFFFFF) or ((a * 255).roundToInt().coerceIn(0, 255) shl 24)

    /** Luz de un color, de 0 a 1. */
    fun luz(c: Int): Float = (.2126f * r(c) + .7152f * g(c) + .0722f * b(c)) / 255f

    /** [c] aclarado hacia el blanco ([cuanto] > 0) u oscurecido hacia el negro (< 0). */
    fun mezcla(c: Int, cuanto: Float): Int {
        fun v(x: Int) = if (cuanto > 0) x + (255 - x) * cuanto else x * (1 + cuanto)
        return color(v(r(c)), v(g(c)), v(b(c)))
    }

    /** El mismo tono con una luz y una saturación en las que siempre se ve como color. */
    fun acento(c: Int): Int {
        val r = r(c) / 255f; val g = g(c) / 255f; val b = b(c) / 255f
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
        var l = (mx + mn) / 2
        var s = 0f
        var h = 0f
        if (mx != mn) {
            val d = mx - mn
            s = if (l > .5f) d / (2 - mx - mn) else d / (mx + mn)
            h = (when (mx) { r -> (g - b) / d + (if (g < b) 6 else 0); g -> (b - r) / d + 2; else -> (r - g) / d + 4 }) / 6
        }
        l = l.coerceIn(.36f, .6f)
        s = max(s, .4f)
        fun f(n: Int): Float {
            val k = (n + h * 12) % 12
            return 255 * (l - s * min(l, 1 - l) * max(-1f, minOf(k - 3, 9 - k, 1f)))
        }
        return color(f(0), f(8), f(4))
    }

    /** El color del resguardo: el del cartel, siempre lo bastante oscuro para leer encima; si es gris, un gris azulado. */
    fun tono(c: Int): Int {
        val gris = max(r(c), max(g(c), b(c))) - min(r(c), min(g(c), b(c))) < 14
        var a = if (gris) 0xFF4A505C.toInt() else acento(c)
        while (luz(a) > .34f) a = mezcla(a, -.08f)
        return a
    }

    /**
     * Mira una muestra de [ANCHO_MUESTRA] × [ALTO_MUESTRA] píxeles de la imagen: la luz de las dos zonas y su color,
     * que es la media del grupo de tonos que más pesa (cuentan más los píxeles con color que los grises).
     */
    fun luzDe(p: IntArray): LuzCartel {
        fun zona(x0: Int, y0: Int, x1: Int, y1: Int): Float {
            var s = 0f
            for (y in y0 until y1) for (x in x0 until x1) s += luz(p[y * ANCHO_MUESTRA + x])
            return s / ((x1 - x0) * (y1 - y0))
        }
        return LuzCartel(zona(0, 62, 50, 75) > .6f, zona(6, 54, 44, 70) > .45f, tono(dominante(p)), zona(0, 0, 50, 12) > .62f)
    }

    private fun dominante(p: IntArray): Int {
        val peso = FloatArray(12); val sr = FloatArray(12); val sg = FloatArray(12); val sb = FloatArray(12)
        var mr = 0f; var mg = 0f; var mb = 0f
        for (c in p) {
            val r = r(c); val g = g(c); val b = b(c)
            mr += r; mg += g; mb += b
            val mx = max(r, max(g, b)); val croma = mx - min(r, min(g, b))
            if (croma < 14 || mx < 24) continue
            val h = when (mx) { r -> (g - b).toFloat() / croma + 6; g -> (b - r).toFloat() / croma + 2; else -> (r - g).toFloat() / croma + 4 }
            val i = (h * 2).toInt() % 12
            val w = croma.toFloat()
            peso[i] += w; sr[i] += r * w; sg[i] += g * w; sb[i] += b * w
        }
        val mejor = peso.indices.maxBy { peso[it] }
        // Casi sin color en toda la imagen: su media (saldrá el gris azulado).
        if (peso[mejor] < p.size * 2f) return color(mr / p.size, mg / p.size, mb / p.size).let { m -> gris(luz(m)) }
        return color(sr[mejor] / peso[mejor], sg[mejor] / peso[mejor], sb[mejor] / peso[mejor])
    }

    private fun gris(l: Float) = color(l * 255, l * 255, l * 255)

    /** El ancho de la muestra de un logotipo que se mira. */
    const val ANCHO_LOGO = 80
    /** De un píxel a otro de al lado, una diferencia así es un filo: el de una letra sobre su placa. */
    private const val FILO = 90f
    /** La de unas letras oscuras sobre algo aún más oscuro. */
    const val FILO_SUAVE = 40f
    /** Con más que esto de filos suaves, el dibujo está en sus colores, como en Spider-Man: Cruzando el Multiverso. */
    private const val MUCHO_FILO_SUAVE = .22f
    /** Con más que esto de filos por dentro, las letras van sobre algo macizo aunque el resto del logotipo sea aire. */
    private const val MUCHO_FILO = .1f
    /** Llenando más que esto de su caja es un bloque: las letras, aun muy gruesas, no llegan. */
    const val BLOQUE = .86f

    /**
     * Si un logotipo (sus píxeles, 0xAArrggbb, [ancho] por fila) es un bloque o lleva letras dentro de una placa, como los cuadros de
     * Breaking Bad: en una sola tinta serían manchas, así que se deja con sus colores.
     */
    fun esMacizo(p: IntArray, ancho: Int = ANCHO_LOGO): Boolean {
        val m = medidas(p)
        return m.lleno > BLOQUE || m.lleno > .5f && m.desvio > 50 || filos(p, ancho, FILO) > MUCHO_FILO
    }

    /**
     * Si un logotipo es de un color apagado, como los rojos de The Batman o Arma letal: en la cabecera se lee, pero encima de la
     * imagen de un cartel y en pequeño, no. Va en blanco, salvo que así fuera una mancha.
     */
    fun esApagado(p: IntArray, ancho: Int = ANCHO_LOGO): Boolean {
        val m = medidas(p)
        return m.lleno > 0 && m.media < 72 && m.desvio < 60 && !esMacizo(p, ancho) && filos(p, ancho, FILO_SUAVE) < MUCHO_FILO_SUAVE
    }

    /** Lo pintado de un logotipo: su luz [media] y cuánto se aparta de ella, de 0 a 255, y qué parte de la caja llena. */
    private class Medidas(val media: Float, val desvio: Float, val lleno: Float)

    private fun medidas(p: IntArray): Medidas {
        var n = 0; var s = 0f; var s2 = 0f
        for (c in p) if (c ushr 24 > 128) { val t = luz(c) * 255; n++; s += t; s2 += t * t }
        if (n == 0) return Medidas(0f, 0f, 0f)
        return Medidas(s / n, sqrt(max(0f, s2 / n - (s / n) * (s / n))), n.toFloat() / p.size)
    }

    /** Qué parte de los pasos de un píxel pintado a otro de al lado cambian de luz más que [salto], de 0 a 255. */
    fun filos(p: IntArray, ancho: Int, salto: Float): Float {
        fun dentro(i: Int) = p[i] ushr 24 > 128
        fun tono(i: Int) = luz(p[i]) * 255
        var n = 0; var filos = 0
        for (i in p.indices) if (dentro(i)) {
            val t = tono(i)
            n++
            for (paso in 1..2) {
                if (i % ancho + paso < ancho && dentro(i + paso) && abs(t - tono(i + paso)) > salto) filos++
                val abajo = i + paso * ancho
                if (abajo < p.size && dentro(abajo) && abs(t - tono(abajo)) > salto) filos++
            }
        }
        // Cada píxel se compara con cuatro.
        return if (n == 0) 0f else filos / (4f * n)
    }
}
