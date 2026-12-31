package app.balootv.cerebro.textos.latino

import app.balootv.cerebro.textos.FrasesBuscar

open class FrasesBuscarLatino : FrasesBuscar() {
    override val sinBuscar: String get() = "No se pudo buscar en TMDB. Revisa la conexión."
    override val vacio: String get() = "Busca una película o una serie para verla, descargarla o guardarla."
}
