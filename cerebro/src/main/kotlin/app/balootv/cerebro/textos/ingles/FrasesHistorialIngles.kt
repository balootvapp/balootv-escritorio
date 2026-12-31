package app.balootv.cerebro.textos.ingles

import app.balootv.cerebro.textos.FrasesHistorial

open class FrasesHistorialIngles : FrasesHistorial() {
    override val nadaPorAqui: String get() = "Nothing here"
    override fun nadaCon(texto: String): String = "Nothing matching “$texto” in your history"
    override val sinPeliculas: String get() = "You haven’t watched any movies yet"
    override val sinSeries: String get() = "You haven’t watched any TV shows yet"
    override val sinRed: String get() = "No connection. When you’re back online, everything you’ve watched will be here."
    override val todo: String get() = "All"
    override val marcarNoVistos: String get() = "Mark as unwatched"
    override val historial: String get() = "History"
    override val vinculaTrakt: String get() = "Connect Trakt in Settings to see everything you’ve watched."
    override val vacio: String get() = "When you mark something as watched, it will appear here."
    override val buscar: String get() = "Search your history"
    override val sinConexion: String get() = "No connection · showing the last saved version"
    override val plegar: String get() = "Collapse"
    override val desplegar: String get() = "Expand"
    override val descargando: String get() = "Downloading your history…"
    override val abrir: String get() = "Open history"
    override fun noQuitado(varios: Boolean): String =
        if (varios) "Couldn’t mark them as unwatched. They’re still in your history." else "Couldn’t mark it as unwatched. It’s still in your history."
}
