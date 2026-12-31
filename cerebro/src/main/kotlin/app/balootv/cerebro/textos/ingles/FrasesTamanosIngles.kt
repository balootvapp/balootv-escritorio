package app.balootv.cerebro.textos.ingles

import app.balootv.cerebro.ajustes.TamanoDescripcion
import app.balootv.cerebro.ajustes.TamanoLetra
import app.balootv.cerebro.carteles.TamanoCartel
import app.balootv.cerebro.textos.FrasesTamanos

open class FrasesTamanosIngles : FrasesTamanos() {
    override fun letra(v: TamanoLetra): String = when (v) {
        TamanoLetra.NORMAL -> "Normal"
        TamanoLetra.GRANDE -> "Large"
        TamanoLetra.MUY_GRANDE -> "Extra large"
    }
    override fun descripcion(v: TamanoDescripcion): String = when (v) {
        TamanoDescripcion.NORMAL -> "Normal"
        TamanoDescripcion.GRANDE -> "Large"
        TamanoDescripcion.MUY_GRANDE -> "Extra large"
    }
    override fun cartel(v: TamanoCartel): String = when (v) {
        TamanoCartel.NORMAL -> "Normal"
        TamanoCartel.GRANDE -> "Large"
        TamanoCartel.MUY_GRANDE -> "Extra large"
    }
}
