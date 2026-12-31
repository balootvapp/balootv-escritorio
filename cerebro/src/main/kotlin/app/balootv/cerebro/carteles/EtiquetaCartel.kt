package app.balootv.cerebro.carteles

// Como en la app de Android TV.

import app.balootv.cerebro.nota.Premio
import app.balootv.cerebro.textos.Frases
import java.time.LocalDate

/** La etiqueta de arriba de un cartel; como mucho, una. */
enum class EtiquetaCartel {
    PROXIMAMENTE, NOVEDAD, TEMPORADA_NUEVA, OSCAR, EMMY;

    val nombre: String get() = Frases.carteles.etiqueta(this)
}

/** Qué etiqueta le toca a un título, por sus fechas ([FichaCartel.enCasa] y compañía) y, si no es ninguna de esas, por el premio que ha ganado. */
object ReglaEtiquetas {
    /** Los días que algo es novedad. */
    const val DIAS_NOVEDAD = 30L

    /** Una película que lleva más que esto estrenada y de la que TMDB no sabe cuándo salió en digital se da por disponible. */
    const val DIAS_EN_CINES = 180L

    /** Si la primera salida en casa que consta es más tardía que esto, es una reedición: en su día ya salió y TMDB no lo sabe. */
    const val DIAS_REEDICION = 365L

    fun de(f: FichaCartel, o: OpcionesCarteles, hoy: LocalDate, premio: Premio? = null): EtiquetaCartel? = when {
        o.proximamente && sinSalir(f, hoy) -> EtiquetaCartel.PROXIMAMENTE
        o.novedades && reciente(enCasa(f), hoy) -> EtiquetaCartel.NOVEDAD
        o.novedades && f.temporadas.any { reciente(dia(it), hoy) } -> EtiquetaCartel.TEMPORADA_NUEVA
        !o.premios -> null
        else -> when (premio) { Premio.OSCAR -> EtiquetaCartel.OSCAR; Premio.EMMY -> EtiquetaCartel.EMMY; null -> null }
    }

    /** Aún no se puede ver en casa: una serie sin empezar, o una película sin estrenar o que solo está en cines. */
    fun sinSalir(f: FichaCartel, hoy: LocalDate): Boolean {
        enCasa(f)?.let { return it > hoy }
        return dia(f.estreno)?.let { it > hoy.minusDays(DIAS_EN_CINES) } ?: false
    }

    private fun enCasa(f: FichaCartel): LocalDate? =
        dia(f.enCasa)?.takeUnless { casa -> dia(f.estreno)?.let { casa > it.plusDays(DIAS_REEDICION) } == true }

    /** Si las fechas de un título ya no van a cambiar su etiqueta: una película que salió hace mucho. */
    fun cerrada(f: FichaCartel, hoy: LocalDate): Boolean =
        f.estreno != f.enCasa && dia(f.estreno).let { it != null && it < hoy.minusDays(DIAS_REEDICION + DIAS_NOVEDAD) }

    private fun reciente(d: LocalDate?, hoy: LocalDate) = d != null && d <= hoy && d > hoy.minusDays(DIAS_NOVEDAD)

    private fun dia(t: String?): LocalDate? = t?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
}
