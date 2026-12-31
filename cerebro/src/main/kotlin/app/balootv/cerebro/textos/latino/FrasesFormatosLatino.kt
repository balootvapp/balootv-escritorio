package app.balootv.cerebro.textos.latino

import app.balootv.cerebro.textos.FrasesFormatos
import java.util.Locale

open class FrasesFormatosLatino : FrasesFormatos() {
    override val local: Locale = Locale("es", "MX")
}
