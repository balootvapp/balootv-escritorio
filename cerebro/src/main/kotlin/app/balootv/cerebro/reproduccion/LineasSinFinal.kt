package app.balootv.cerebro.reproduccion

/**
 * Los subtítulos de un MP4 (tx3g) se quitan cuando llega una muestra vacía. Hay copias que no llevan ninguna, y cada línea se
 * quedaba en pantalla hasta la siguiente. Esto es lo que dura entonces una línea, igual que en Android TV.
 */
object LineasSinFinal {
    private const val MINIMO_MS = 3_000L
    private const val MAXIMO_MS = 7_000L

    /** Un segundo y 70 ms por letra, entre 3 y 7 segundos, que es lo más que suele durar una línea. */
    fun duracionMs(letras: Int): Long = (1_000L + letras * 70L).coerceIn(MINIMO_MS, MAXIMO_MS)
}
