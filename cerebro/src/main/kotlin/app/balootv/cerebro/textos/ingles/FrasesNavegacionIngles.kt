package app.balootv.cerebro.textos.ingles

import app.balootv.cerebro.textos.FrasesNavegacion

open class FrasesNavegacionIngles : FrasesNavegacion() {
    override val volver: String get() = "Back"
    override val cancelar: String get() = "Cancel"
    override val ajustes: String get() = "Settings"
    override val buscar: String get() = "Search"
    override val catalogo: String get() = "Catalog"
    override val todasLasPlataformas: String get() = "All"
    override val vista: String get() = "Watched"
    override val abrirLaFicha: String get() = "Open details"
    override val masAcciones: String get() = "More actions"
    override val irAAjustes: String get() = "Go to Settings"
    override val inicio: String get() = "Home"
    override val elegido: String get() = "Selected"
}
