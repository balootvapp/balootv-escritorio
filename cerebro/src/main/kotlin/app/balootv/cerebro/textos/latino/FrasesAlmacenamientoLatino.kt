package app.balootv.cerebro.textos.latino

import app.balootv.cerebro.textos.FrasesAlmacenamiento

open class FrasesAlmacenamientoLatino : FrasesAlmacenamiento() {
    override val descargasTexto: String get() = "Lo que descargaste para ver sin conexión"
    override val imagenesTexto: String get() = "Pósteres y fondos ya vistos"
    override val catalogoTexto: String get() = "Fichas, filas, calificaciones y demás caché"
    override val subtitulosTexto: String get() = "Los que se bajaron para lo que viste"
}
