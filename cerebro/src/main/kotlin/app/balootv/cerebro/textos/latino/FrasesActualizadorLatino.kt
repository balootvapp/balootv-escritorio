package app.balootv.cerebro.textos.latino

import app.balootv.cerebro.textos.FrasesActualizador

open class FrasesActualizadorLatino : FrasesActualizador() {
    override val sinDescargar: String get() = "No se pudo descargar. Vuelve a intentarlo."
    override val sinLeerInstalada: String get() = "No se pudo leer la app instalada."
}
