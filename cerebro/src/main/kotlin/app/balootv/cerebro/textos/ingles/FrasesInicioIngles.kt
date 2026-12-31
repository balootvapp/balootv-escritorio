package app.balootv.cerebro.textos.ingles

import app.balootv.cerebro.textos.FrasesInicio

open class FrasesInicioIngles : FrasesInicio() {
    override fun sinConexionActualizado(hace: String): String = "No connection · updated $hace"
    override val nadaAMedias: String get() = "Nothing in progress yet. What you start watching will appear here."
    override val temporadaNueva: String get() = "New season available"
    override fun porqueViste(titulo: String): String = "Because you watched “$titulo”"
    override val estaSemana: String get() = "What people are watching this week"
    override val masVistoMes: String get() = "Most watched this month"
    override fun siguienteEpisodio(episodio: String): String = "$episodio · Next episode"
    override fun seEstrenaEl(dia: String): String = "Premieres $dia"
    override fun estreno(temporada: Int, dia: String): String = "S$temporada · $dia"
    override val sinRed: String get() = "No connection. When you’re back online, what you’re watching will be here."
    override val sinRedIdeas: String get() = "No connection. When you’re back online, you’ll find ideas for tonight here."
    override val imprescindibles: String get() = "Must-see"
    override fun diaYEpisodio(dia: String, temporada: Int, episodio: Int): String = "$dia · S$temporada E$episodio"
    override fun peliculasDe(tema: String): String = "$tema movies"
    override val vinculaEnAjustes: String get() = "Connect Trakt or SIMKL in Settings to see what you’re watching here. Meanwhile, you have movies and TV shows in Catalog."
    override val episodiosDeLaSemana: String get() = "Episodes this week"
    override val proximosEstrenos: String get() = "Coming soon"
    override val loUltimo: String get() = "What you’ve watched recently"
    override val abrirEnEsteEpisodio: String get() = "Open details on this episode"
}
