package app.balootv.cerebro.textos

import app.balootv.cerebro.ajustes.TamanoDescripcion
import app.balootv.cerebro.ajustes.TamanoLetra
import app.balootv.cerebro.carteles.TamanoCartel

/** Los nombres de los tamaños que se eligen en Ajustes. */
open class FrasesTamanos {
    open fun letra(v: TamanoLetra): String = when (v) {
        TamanoLetra.NORMAL -> "Normal"
        TamanoLetra.GRANDE -> "Grande"
        TamanoLetra.MUY_GRANDE -> "Muy grande"
    }
    open fun descripcion(v: TamanoDescripcion): String = when (v) {
        TamanoDescripcion.NORMAL -> "Normal"
        TamanoDescripcion.GRANDE -> "Grande"
        TamanoDescripcion.MUY_GRANDE -> "Muy grande"
    }
    open fun cartel(v: TamanoCartel): String = when (v) {
        TamanoCartel.NORMAL -> "Normal"
        TamanoCartel.GRANDE -> "Grande"
        TamanoCartel.MUY_GRANDE -> "Muy grande"
    }
}
