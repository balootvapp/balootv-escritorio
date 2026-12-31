package app.balootv.cerebro.textos.latino

import app.balootv.cerebro.novedades.AppNovedades
import app.balootv.cerebro.novedades.CualNovedad
import app.balootv.cerebro.textos.FrasesNovedades

open class FrasesNovedadesLatino : FrasesNovedades() {
    override fun linea(c: CualNovedad, app: AppNovedades): String = when {
        c == CualNovedad.HISTORIAL -> "Todo lo que viste, por meses, en Mi lista › Historial. Con tu cuenta de Trakt."
        c != CualNovedad.DEJAR -> super.linea(c, app)
        app == AppNovedades.ANDROID -> "Mantén presionada la serie en «Episodios de esta semana», en Inicio."
        else -> "Haz clic derecho en su póster en «Episodios de esta semana», en Inicio."
    }
}
