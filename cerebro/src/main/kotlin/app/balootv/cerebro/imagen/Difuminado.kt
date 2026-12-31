package app.balootv.cerebro.imagen

/**
 * El difuminado de la imagen de un episodio sin ver, igual en el móvil y en Windows: se adivina la escena, no lo que
 * pasa. Lógica pura sobre los píxeles; cada app la aplica al decodificar la imagen, una sola vez.
 */
object Difuminado {

    /** El radio para una imagen de [ancho] píxeles: una vigésima parte, y al menos 4. */
    fun radio(ancho: Int): Int = maxOf(4, ancho / 20)

    /**
     * Difumina en el sitio [px] (4 bytes por píxel, en cualquier orden de canales: cada canal va aparte) con [pasadas]
     * de caja separables, que juntas se parecen a una gaussiana.
     */
    fun difuminar(px: ByteArray, w: Int, h: Int, radio: Int, pasadas: Int = 3) {
        val tmp = ByteArray(px.size)
        repeat(pasadas) {
            pasada(px, tmp, w, h, radio, horizontal = true)
            pasada(tmp, px, w, h, radio, horizontal = false)
        }
    }

    private fun pasada(origen: ByteArray, destino: ByteArray, w: Int, h: Int, radio: Int, horizontal: Boolean) {
        val largo = if (horizontal) w else h
        val lineas = if (horizontal) h else w
        val suma = IntArray(4)
        for (l in 0 until lineas) {
            fun i(pos: Int) = 4 * (if (horizontal) l * w + pos else pos * w + l)
            // Ventana deslizante: se suma el que entra y se resta el que sale (los bordes se repiten).
            suma.fill(0)
            for (k in -radio..radio) {
                val j = i(k.coerceIn(0, largo - 1))
                for (c in 0..3) suma[c] += origen[j + c].toInt() and 0xFF
            }
            val n = 2 * radio + 1
            for (pos in 0 until largo) {
                val d = i(pos)
                for (c in 0..3) destino[d + c] = ((suma[c] + n / 2) / n).toByte()
                val sale = i((pos - radio).coerceIn(0, largo - 1))
                val entra = i((pos + radio + 1).coerceIn(0, largo - 1))
                for (c in 0..3) suma[c] += (origen[entra + c].toInt() and 0xFF) - (origen[sale + c].toInt() and 0xFF)
            }
        }
    }
}
