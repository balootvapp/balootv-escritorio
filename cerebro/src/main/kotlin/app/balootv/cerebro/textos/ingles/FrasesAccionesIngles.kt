package app.balootv.cerebro.textos.ingles

import app.balootv.cerebro.textos.FrasesAcciones

open class FrasesAccionesIngles : FrasesAcciones() {
    override fun marcarEpisodio(episodio: String): String = "Mark episode $episodio as watched"
    override val marcarSerie: String get() = "Mark whole show as watched"
    override val marcarSerieNoVista: String get() = "Mark show as unwatched"
    override val quitarSerieDeLoVisto: String get() = "Mark the whole show as unwatched?"
    override val quitarSerieDeLoVistoTexto: String get() = "This deletes the watch history of all its episodes from your account, including dates. It can’t be undone."
    override val marcarSerieVista: String get() = "Mark the whole show as watched?"
    override val marcarSerieVistaTexto: String get() = "All its aired episodes are marked as watched in your account."
    override val marcar: String get() = "Mark"
    override val anadirAMiLista: String get() = "Add to My list"
    override val marcarComoVista: String get() = "Mark as watched"
    override val marcarComoNoVista: String get() = "Mark as unwatched"
    override val quitarDeSeguirViendo: String get() = "Remove from Continue watching"
    override val soloDeTmdb: String get() = "Only titles from TMDB can be saved"
    override val marcarComoNoVisto: String get() = "Mark as unwatched"
    override val quitarDeMiLista: String get() = "Remove from My list"
    override fun opcionesDeEpisodio(episodio: String): String = "Mark or unmark $episodio"
    override val marcarComoVisto: String get() = "Mark as watched"
    override val marcarLaTemporada: String get() = "Mark the season as watched"
    override val desmarcarLaTemporada: String get() = "Mark the season as unwatched"
    override fun marcarTemporadaVista(t: Int): String = if (t > 0) "Mark season $t as watched?" else "Mark the specials as watched?"
    override fun seMarcanSusEpisodios(conCuenta: Boolean): String =
        if (conCuenta) "Marks all aired episodes as watched in your account." else "Marks all aired episodes as watched."
    override fun quitarTemporadaDeLoVisto(t: Int): String = if (t > 0) "Remove season $t from your watch history?" else "Remove the specials from your watch history?"
    override fun seBorraLoVistoDeLaTemporada(conCuenta: Boolean): String =
        if (conCuenta) "Deletes the watch history of all its episodes from your account and this device, with their dates. This can’t be undone."
        else "Deletes the watch history of all its episodes, with their dates. This can’t be undone."
    override val dejarDeSeguir: String get() = "Unfollow"
    override val volverASeguir: String get() = "Follow again"
    override val yaNoLaSigues: String get() = "Unfollowed. Change it in Settings › Catalog"
    override fun laSiguesOtraVez(nombre: String): String = "$nombre: you follow it again"
    override val noSeHaPodidoGuardar: String get() = "Couldn’t save it. Try again."
}
