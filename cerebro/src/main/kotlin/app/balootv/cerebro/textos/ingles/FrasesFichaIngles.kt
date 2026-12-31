package app.balootv.cerebro.textos.ingles

import app.balootv.cerebro.catalogo.Papel
import app.balootv.cerebro.textos.Frases
import app.balootv.cerebro.textos.FrasesFicha

open class FrasesFichaIngles : FrasesFicha() {
    override fun papel(p: Papel): String? = when (p) {
        Papel.DIRECCION -> "Director"
        Papel.CREACION -> "Creator"
        Papel.REPARTO -> null
    }
    override val temporada: String get() = "Season"
    override fun temporadaNumero(n: Int): String = "Season $n"
    override val especiales: String get() = "Specials"
    override fun temporadas(n: Int): String = if (n == 1) "1 season" else "$n seasons"
    override fun episodios(n: Int): String = if (n == 1) "1 episode" else "$n episodes"
    override fun notaImdb(nota: Float): String = "IMDb ${Frases.formatos.decimal(nota)}"
    override fun disponibleEn(pais: String, plataformas: String): String = when (pais) {
        "MX" -> "Available in Mexico on $plataformas"
        "US" -> "Available in the United States on $plataformas"
        else -> "Available in Spain on $plataformas"
    }
    override val pelicula: String get() = "Movie"
    override val serie: String get() = "TV show"
    override val laSaga: String get() = "The collection"
    override fun botonVisto(visto: Boolean): String = if (visto) "Watched" else "Mark watched"
    override fun botonApuntar(apuntada: Boolean): String = if (apuntada) "Saved" else "Save"
    override val faltaImdb: String get() = "Its IMDb ID is missing, so it can’t be searched"
    override val sinListaDeEpisodios: String get() = "The episode list is missing. Use Try again, below"
    override val haceFaltaCuenta: String get() = "You need an account"
    override val haceFaltaCuentaTexto: String
        get() = "To mark titles as watched and save them, connect Trakt or SIMKL in Settings. They’re free and keep your data on all your devices."
    override val sesionCerrada: String get() = "You’ve been signed out"
    override val sesionCerradaTexto: String
        get() = "Your account is no longer connected. Connect it again in Settings to mark titles as watched and save them."
    override val escenasDuranteYDespues: String get() = "Mid- and post-credits scenes"
    override val escenaPoscreditos: String get() = "Post-credits scene"
    override val escenaDurante: String get() = "Mid-credits scene"
    override val cambiarEnlace: String get() = "Change link"
    override val reproducirPregunta: String get() = "Choose the link you want to start with. Play opens this list too."
    override val conElEnlaceElegido: String get() = "With the link you chose"
    override val reproducir: String get() = "Play"
    override val buscandoElEpisodio: String get() = "Finding the episode"
    override val visto: String get() = "Watched"
    override val miLista: String get() = "My list"
    override val sinLeer: String get() = "Couldn’t read the details from TMDB. Check your connection."
    override val direccionYReparto: String get() = "Director and cast"
    override val verSusTitulos: String get() = "See their movies and TV shows"
    override val vinculaParaApuntar: String get() = "Connect Trakt or SIMKL in Settings to save it or mark it as watched."
    override val sesionCerradaAjustes: String get() = "You’ve been signed out of your account. Connect it again in Settings."
    override val saga: String get() = "Collection"
    override val sinLeerEpisodios: String get() = "Couldn’t read the episodes."
    override val cerrarTemporadas: String get() = "Close seasons"
    override val elegirTemporada: String get() = "Choose a season"
    override fun episodio(numero: Int): String = "Episode $numero"
    override val saleEl: String get() = "Airs on"
    override val aMedias: String get() = "In progress"
    override fun reproducirEste(episodio: String): String = "Play $episodio"
    override val sinCargarPersona: String get() = "Couldn’t load their movies and TV shows. Check your connection and try again."
    override val personaSinTitulos: String get() = "There are no movies or TV shows of theirs to show."
}
