package app.balootv.cerebro.textos

/** Buscar e instalar una versión nueva. */
open class FrasesActualizador {
    /** [porcentaje] no llega hasta saber cuánto ocupa. */
    open fun descargando(version: String, porcentaje: Int?): String = if (porcentaje == null) "Descargando BalooTV $version" else "Descargando BalooTV $version · $porcentaje %"
    open val sinDescargar: String get() = "No se ha podido descargar. Vuelve a intentarlo."
    open val apkNoValida: String get() = "La descarga no es una APK válida."
    open val sinLeerInstalada: String get() = "No se puede leer la app instalada."
    open val noEsBalooTV: String get() = "La APK no es de BalooTV."
    open val noEsMasNueva: String get() = "La APK no es más nueva que la instalada."
    open val otraFirma: String get() = "La APK no está firmada por BalooTV."
    open val permisoInstalar: String get() = "Para instalarla, BalooTV necesita permiso para instalar apps. Se abre el ajuste: activa «Permitir de esta fuente» y vuelve. La instalación sigue sola."
    open fun disponible(version: String): String = "BalooTV $version disponible"
    open val actualizar: String get() = "Actualizar"
    open val puedesSeguir: String get() = "Puedes seguir usando la app. Al terminar, Android pide confirmar la instalación."
    open val permisoNecesario: String get() = "Permiso necesario"
    open val abrirElAjuste: String get() = "Abrir el ajuste"
}
