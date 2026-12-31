package app.balootv.cerebro.textos

/** El historial. */
open class FrasesHistorial {
    open val nadaPorAqui: String get() = "Nada por aquí"
    open fun nadaCon(texto: String): String = "Nada con «$texto» en tu historial"
    open val sinPeliculas: String get() = "Todavía no has visto ninguna película"
    open val sinSeries: String get() = "Todavía no has visto ninguna serie"
    open val sinRed: String get() = "Sin conexión. Cuando vuelva la red, aquí tendrás todo lo que has visto."
    open val todo: String get() = "Todo"
    open val marcarNoVistos: String get() = "Marcar como no vistos"
    open val historial: String get() = "Historial"
    open val vinculaTrakt: String get() = "Vincula Trakt en Ajustes para ver todo lo que has visto."
    open val vacio: String get() = "Cuando marques algo como visto, aparecerá aquí."
    open val buscar: String get() = "Buscar en tu historial"
    open val sinConexion: String get() = "Sin conexión · lo que había la última vez"
    open val plegar: String get() = "Plegar"
    open val desplegar: String get() = "Desplegar"
    open val descargando: String get() = "Descargando tu historial…"
    open val abrir: String get() = "Abrir el historial"
    /** Trakt no ha querido quitarlo. Detrás del título. */
    open fun noQuitado(varios: Boolean): String =
        if (varios) "No se han podido marcar como no vistos. Siguen en tu historial." else "No se ha podido marcar como no visto. Sigue en tu historial."
}
