package app.balootv.cerebro.textos

/** Lo que ocupa la aplicación. */
open class FrasesAlmacenamiento {
    open fun vaciar(tamano: String): String = "Vaciar caché · $tamano"
    open val yaVacia: String get() = "La caché ya estaba vacía."
    open fun liberados(tamano: String): String = "Liberados $tamano."
    open val resumen: String get() = "Lo que ocupa la app y vaciar la caché"
    // Cada grupo de lo que ocupa, con su explicación.
    open val descargas: String get() = "Descargas"
    open val descargasTexto: String get() = "Lo que has descargado para ver sin conexión"
    open val imagenes: String get() = "Imágenes guardadas"
    open val imagenesTexto: String get() = "Carteles y fondos ya vistos"
    open val catalogo: String get() = "Datos del catálogo"
    open val catalogoTexto: String get() = "Fichas, filas, notas y demás caché"
    open val subtitulos: String get() = "Subtítulos"
    open val subtitulosTexto: String get() = "Los bajados para lo que has visto"
    open val laApp: String get() = "La app y tus datos"
    open val laAppTexto: String get() = "La propia app, tu cuenta, tus fuentes y tus ajustes"
    open val ocupaAqui: String get() = "ocupa BalooTV en este dispositivo"
    open val otraVezParaVaciar: String get() = "Toca otra vez para vaciar"
    open val vaciando: String get() = "Vaciando la caché…"
    open val vacia: String get() = "La caché está vacía."
    open val explicaCache: String get() = "La caché son imágenes, datos del catálogo y subtítulos, que se descargan de nuevo cuando hace falta. Vaciarla no toca tu cuenta, tus fuentes, tus ajustes ni tus descargas."
}
