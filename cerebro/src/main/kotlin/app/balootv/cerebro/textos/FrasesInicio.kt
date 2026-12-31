package app.balootv.cerebro.textos

/** El Inicio, sus filas y las tarjetas de «Seguir viendo». */
open class FrasesInicio {
    open fun sinConexionActualizado(hace: String): String = "Sin conexión · actualizado $hace"
    open val nadaAMedias: String get() = "Todavía no hay nada a medias. Lo que empieces a ver aparecerá aquí."
    open val temporadaNueva: String get() = "Temporada nueva disponible"
    open fun porqueViste(titulo: String): String = "Porque viste «$titulo»"
    open val estaSemana: String get() = "Lo que se está viendo esta semana"
    open val masVistoMes: String get() = "Lo más visto del mes"
    /** [episodio] ya viene escrito («T4 · E3»). */
    open fun siguienteEpisodio(episodio: String): String = "$episodio · Siguiente episodio"
    /** El siguiente episodio, si aún no ha salido; [dia] ya viene escrito («8 ene»). */
    open fun seEstrenaEl(dia: String): String = "Se estrena el $dia"
    /** «T3 · 14 de marzo». */
    open fun estreno(temporada: Int, dia: String): String = "T$temporada · $dia"
    open val sinRed: String get() = "Sin conexión. Cuando vuelva la red, aquí estará lo que estás viendo."
    open val sinRedIdeas: String get() = "Sin conexión. Cuando vuelva la red, aquí tendrás ideas para esta noche."
    open val imprescindibles: String get() = "Imprescindibles"
    open fun diaYEpisodio(dia: String, temporada: Int, episodio: Int): String = "$dia · T$temporada E$episodio"
    open fun peliculasDe(tema: String): String = "Películas de $tema"
    open val vinculaEnAjustes: String get() = "Vincula Trakt o SIMKL en Ajustes para ver aquí lo que estás viendo. Mientras, tienes películas y series en Catálogo."
    open val episodiosDeLaSemana: String get() = "Episodios de esta semana"
    open val proximosEstrenos: String get() = "Próximos estrenos"
    open val loUltimo: String get() = "Lo último que has visto"
    open val abrirEnEsteEpisodio: String get() = "Abrir la ficha en este episodio"
}
