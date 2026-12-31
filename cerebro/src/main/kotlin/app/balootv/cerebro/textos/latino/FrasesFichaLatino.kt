package app.balootv.cerebro.textos.latino

import app.balootv.cerebro.textos.FrasesFicha

open class FrasesFichaLatino : FrasesFicha() {
    override val sesionCerrada: String get() = "Se cerró la sesión"
    override val haceFaltaCuentaTexto: String
        get() = "Para marcar vistos y guardar títulos, vincula Trakt o SIMKL en Ajustes. Son gratis y guardan lo tuyo en todos tus dispositivos."
    override val sesionCerradaTexto: String
        get() = "Tu cuenta ya no está vinculada. Vuelve a vincularla en Ajustes para marcar vistos y guardar títulos."
    override val sinLeer: String get() = "No se pudo leer la ficha de TMDB. Revisa la conexión."
    override val vinculaParaApuntar: String get() = "Vincula Trakt o SIMKL en Ajustes para guardarla o marcarla vista."
    override val sesionCerradaAjustes: String get() = "Se cerró la sesión de tu cuenta. Vuelve a vincular en Ajustes."
    override val sinLeerEpisodios: String get() = "No se pudieron leer los episodios."
    override val sinCargarPersona: String get() = "No se pudieron cargar sus películas y series. Revisa la conexión y vuelve a intentarlo."
}
