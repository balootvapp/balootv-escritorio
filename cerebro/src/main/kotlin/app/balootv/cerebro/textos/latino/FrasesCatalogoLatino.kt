package app.balootv.cerebro.textos.latino

import app.balootv.cerebro.textos.FrasesCatalogo

open class FrasesCatalogoLatino : FrasesCatalogo() {
    override fun tituloDeFila(id: String): String? = if (id == "tema-atracos-peliculas") "Robos y asaltos" else super.tituloDeFila(id)
    override val sinCargar: String get() = "No se pudo cargar el catálogo. Revisa la conexión y vuelve a intentarlo."
}
