package app.balootv.cerebro.textos.latino

import app.balootv.cerebro.textos.FrasesHistorial

open class FrasesHistorialLatino : FrasesHistorial() {
    override val sinPeliculas: String get() = "Todavía no viste ninguna película"
    override val sinSeries: String get() = "Todavía no viste ninguna serie"
    override val sinRed: String get() = "Sin conexión. Cuando vuelva la red, aquí tendrás todo lo que viste."
    override fun noQuitado(varios: Boolean): String =
        if (varios) "No se pudieron marcar como no vistos. Siguen en tu historial." else "No se pudo marcar como no visto. Sigue en tu historial."
    override val vinculaTrakt: String get() = "Vincula Trakt en Ajustes para ver todo lo que viste."
}
