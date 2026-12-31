package app.balootv.cerebro.carteles

import app.balootv.cerebro.textos.Frases

/**
 * Ajustes › Catálogo › Carteles › «Tamaño de los carteles». Aquí es un [factor] sobre el ancho que cada pantalla da a sus
 * carteles, no una medida fija: cada app lo aplica a sus anchos y a la tarjeta de «Seguir viendo», que crece lo mismo. El
 * alto sale del ancho, y de él lo demás. En la tele son 100, 120 y 148 dp: las mismas proporciones.
 */
enum class TamanoCartel(val factor: Float) {
    NORMAL(1f), GRANDE(1.2f), MUY_GRANDE(1.48f);

    val nombre: String get() = Frases.tamanos.cartel(this)

    /** El ancho de un cartel que en Normal mide [base]. Vale igual para un hueco o una marca que crezca con él. */
    fun ancho(base: Float): Float = base * factor

    /**
     * El ancho de la tarjeta de «Seguir viendo» que en Normal mide [base]: crece como los carteles y nunca pasa de [tope]
     * (el ancho de la pantalla menos sus márgenes).
     */
    fun anchoSeguir(base: Float, tope: Float = Float.MAX_VALUE): Float = minOf(base * factor, tope)

    /** Cuántos carteles enteros caben en [disponible] (ya sin márgenes) con [base] de ancho en Normal y [hueco] entre ellos; al menos uno. */
    fun caben(disponible: Float, base: Float, hueco: Float): Int = ((disponible + hueco) / (ancho(base) + hueco)).toInt().coerceAtLeast(1)
}
