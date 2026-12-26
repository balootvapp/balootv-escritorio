package app.balootv.cerebro.cabecera

import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/* Como en la app de Android TV. */

/**
 * Cómo se enseña un logotipo en la cabecera, que siempre es oscura: tal cual, pintado en blanco si es tan oscuro que no se
 * leería, o su nombre escrito si en blanco sería una mancha.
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

        /** Llenando más que esto de su caja es una placa: las letras, aun muy gruesas, no llegan. */
        private const val PLACA = .7f
        /** Con más que esto de lo pintado en claro o en color y rodeado de oscuro, son letras o dibujos dentro de una silueta. */
        private const val ALGO_DENTRO = .05f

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
            if (n == 0 || oscuros < CASI_TODO_OSCURO * n || claros >= ALGO_CLARO * n) return TAL_CUAL
            // Una placa o una silueta con letras dentro: en blanco sería un bloque y no se leerían.
            val lleno = n.toFloat() / pixeles.size
            val desvio = sqrt(max(0f, suma2 / n - (suma / n).pow(2)))
            return if (lleno > PLACA || dentro > ALGO_DENTRO * n || lleno > .5f && desvio > 50) NOMBRE else EN_BLANCO
        }

        /** Si a dos píxeles de [i], hacia los cuatro lados, sigue habiendo dibujo: un filo claro toca el borde y no cuenta. */
        private fun rodeado(p: IntArray, i: Int, ancho: Int): Boolean {
            val x = i % ancho
            if (x < 2 || x >= ancho - 2 || i < 2 * ancho || i + 2 * ancho >= p.size) return false
            for (paso in 1..2) for (j in intArrayOf(i - paso, i + paso, i - paso * ancho, i + paso * ancho)) if (p[j] ushr 24 <= 128) return false
            return true
        }
    }
}
