package app.balootv.cerebro.cabecera

import app.balootv.cerebro.carteles.ColorCartel
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/* Como en la app de Android TV (d7cfc76c y 4794e967). */

/**
 * Cómo se enseña un logotipo donde el fondo es siempre oscuro (la cabecera, la ficha y dentro del cartel): tal cual, pintado en
 * blanco si es tan oscuro que no se leería, o su nombre escrito si en blanco sería una mancha.
 */
enum class TratoLogo {
    TAL_CUAL, EN_BLANCO, NOMBRE;

    companion object {
        /** El ancho de la muestra que se mira. */
        const val ANCHO_MUESTRA = 80

        /** Por debajo, sobre el velo de la cabecera no se lee; por encima, se lee de sobra. */
        private const val OSCURO = .10f
        private const val CLARO = .40f
        private const val CASI_TODO_OSCURO = .75f
        private const val ALGO_CLARO = .12f

        /** Con esto de oscuro, y casi todo ello lejos de lo claro, lo oscuro son las letras. De 156 logotipos, el que más se acerca sin serlo llega a .64 de lejos. */
        private const val SOBRE_TODO_OSCURO = .6f
        private const val CASI_TODO_LEJOS = .8f
        private const val CERCA = 3

        /** Llenando más que esto de su caja puede ser una placa o, como en Deadpool, letras muy gruesas. */
        private const val PLACA = .7f
        /** Con más que esto de lo pintado en claro o en color y rodeado de oscuro, son letras o dibujos dentro de una silueta. */
        private const val ALGO_DENTRO = .05f
        /** Los filos ([ColorCartel.filos]) que dejan unas letras dentro de algo, aun oscuras. Las manchas de unas letras gastadas dejan menos. */
        private const val CON_FILOS = .06f

        /** La luminancia de cada valor de un canal (WCAG), hecha una vez: se mira para miles de píxeles. */
        private val LUZ = FloatArray(256) { v -> (v / 255.0).let { if (it <= .03928) it / 12.92 else ((it + .055) / 1.055).pow(2.4) }.toFloat() }

        /** [pixeles] de una muestra del logotipo de [ancho] píxeles por fila, en 0xAArrggbb. */
        fun de(pixeles: IntArray, ancho: Int = ANCHO_MUESTRA): TratoLogo {
            var n = 0
            var dentro = 0
            var oscuros = 0
            var claros = 0
            var suma = 0f
            var suma2 = 0f
            for (i in pixeles.indices) {
                val c = pixeles[i]
                if (c ushr 24 <= 128) continue
                val r = c shr 16 and 255
                val g = c shr 8 and 255
                val b = c and 255
                val luz = .2126f * LUZ[r] + .7152f * LUZ[g] + .0722f * LUZ[b]
                val tono = .2126f * r + .7152f * g + .0722f * b
                n++
                if (luz < OSCURO) oscuros++ else if (rodeado(pixeles, i, ancho)) dentro++
                if (luz > CLARO) claros++
                suma += tono
                suma2 += tono * tono
            }
            val seLee = n == 0 || oscuros < CASI_TODO_OSCURO * n || claros >= ALGO_CLARO * n
            // Lo claro puede ser un dibujo aparte, y las letras no se leen igual: las de Forrest Gump, azul marino junto a una pluma blanca.
            val claroAparte = seLee && n > 0 && oscuros >= SOBRE_TODO_OSCURO * n && lejosDeLoClaro(pixeles, ancho) >= CASI_TODO_LEJOS * oscuros
            if (seLee && !claroAparte) return TAL_CUAL
            // Una placa o una silueta con letras dentro: en blanco sería un bloque y no se leerían.
            val lleno = n.toFloat() / pixeles.size
            val desvio = sqrt(max(0f, suma2 / n - (suma / n).pow(2)))
            val algoDentro = (lleno > PLACA || dentro > ALGO_DENTRO * n) && ColorCartel.filos(pixeles, ancho, ColorCartel.FILO_SUAVE) > CON_FILOS
            return when {
                !(lleno > ColorCartel.BLOQUE || algoDentro || lleno > .5f && desvio > 50) -> EN_BLANCO
                // Una placa oscura con sus letras claras a un lado: se lee como está.
                claroAparte -> TAL_CUAL
                else -> NOMBRE
            }
        }

        /** Cuántos píxeles oscuros no tienen nada claro ni de color a [CERCA] píxeles o menos: los de un contorno o un degradado sí lo tienen. */
        private fun lejosDeLoClaro(p: IntArray, ancho: Int): Int {
            fun luz(c: Int) = .2126f * LUZ[c shr 16 and 255] + .7152f * LUZ[c shr 8 and 255] + .0722f * LUZ[c and 255]
            val claro = BooleanArray(p.size) { p[it] ushr 24 > 128 && luz(p[it]) >= OSCURO }
            val alto = p.size / ancho
            return p.indices.count { i ->
                p[i] ushr 24 > 128 && !claro[i] && run {
                    val x = i % ancho
                    val y = i / ancho
                    (max(0, y - CERCA)..min(alto - 1, y + CERCA)).none { fila -> (max(0, x - CERCA)..min(ancho - 1, x + CERCA)).any { claro[fila * ancho + it] } }
                }
            }
        }

        /**
         * Dentro de un cartel, lo mismo que en la cabecera y, además, en blanco los de color apagado: ahí el logotipo es pequeño y va
         * sobre la imagen. La Entrada lo pinta en la tinta de su resguardo y no pregunta aquí, sino a [ColorCartel.esMacizo].
         */
        fun enCartel(pixeles: IntArray, ancho: Int = ANCHO_MUESTRA): TratoLogo =
            de(pixeles, ancho).let { if (it == TAL_CUAL && ColorCartel.esApagado(pixeles, ancho)) EN_BLANCO else it }

        /** Si a dos píxeles de [i], hacia los cuatro lados, sigue habiendo dibujo: un filo claro toca el borde y no cuenta. */
        private fun rodeado(p: IntArray, i: Int, ancho: Int): Boolean {
            val x = i % ancho
            if (x < 2 || x >= ancho - 2 || i < 2 * ancho || i + 2 * ancho >= p.size) return false
            for (paso in 1..2) for (j in intArrayOf(i - paso, i + paso, i - paso * ancho, i + paso * ancho)) if (p[j] ushr 24 <= 128) return false
            return true
        }
    }
}
