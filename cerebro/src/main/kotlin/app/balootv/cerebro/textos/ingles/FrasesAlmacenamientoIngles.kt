package app.balootv.cerebro.textos.ingles

import app.balootv.cerebro.textos.FrasesAlmacenamiento

open class FrasesAlmacenamientoIngles : FrasesAlmacenamiento() {
    override fun vaciar(tamano: String): String = "Clear cache · $tamano"
    override val yaVacia: String get() = "The cache was already empty."
    override fun liberados(tamano: String): String = "Freed up $tamano."
    override val resumen: String get() = "Space used by the app and clearing the cache"
    override val descargas: String get() = "Downloads"
    override val descargasTexto: String get() = "What you’ve downloaded to watch offline"
    override val imagenes: String get() = "Saved images"
    override val imagenesTexto: String get() = "Posters and backgrounds you’ve already seen"
    override val catalogo: String get() = "Catalog data"
    override val catalogoTexto: String get() = "Details, rows, ratings, and other saved data"
    override val subtitulos: String get() = "Subtitles"
    override val subtitulosTexto: String get() = "The ones downloaded for what you’ve watched"
    override val laApp: String get() = "The app and your data"
    override val laAppTexto: String get() = "The app itself, your account, your sources, and your settings"
    override val ocupaAqui: String get() = "used by BalooTV on this device"
    override val otraVezParaVaciar: String get() = "Tap again to clear"
    override val vaciando: String get() = "Clearing the cache…"
    override val vacia: String get() = "The cache is empty."
    override val explicaCache: String get() = "The cache holds images, catalog data, and subtitles, which are downloaded again when needed. Clearing it doesn’t affect your account, your sources, your settings, or your downloads."
}
