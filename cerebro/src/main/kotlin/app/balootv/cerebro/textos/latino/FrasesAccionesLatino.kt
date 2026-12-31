package app.balootv.cerebro.textos.latino

import app.balootv.cerebro.textos.FrasesAcciones

open class FrasesAccionesLatino : FrasesAcciones() {
    override val anadirAMiLista: String get() = "Agregar a Mi lista"
    override val soloDeTmdb: String get() = "Solo se guardan títulos de TMDB"
    override val noSeHaPodidoGuardar: String get() = "No se pudo guardar. Vuelve a intentarlo."
}
