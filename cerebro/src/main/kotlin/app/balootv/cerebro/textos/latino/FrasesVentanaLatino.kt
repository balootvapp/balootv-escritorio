package app.balootv.cerebro.textos.latino

import app.balootv.cerebro.textos.FrasesVentana

open class FrasesVentanaLatino : FrasesVentana() {
    override val cerradoPorUnFallo: String get() = "BalooTV se cerró por un fallo."
    override val sinArrancar: String get() = "BalooTV no pudo arrancar."
    override val siCuentasElFallo: String get() = "Si cuentas el fallo, ese archivo dice qué pasó."
    override val limiteDeTrakt: String get() = "Trakt no deja guardar más (el límite de la cuenta gratuita). Queda guardado en este PC."
    override val sinInicio: String get() = "No se pudo preparar el Inicio"
    override val sinInicioTexto: String get() = "Hace falta conexión para traer las ideas de hoy. Revisa la conexión y vuelve a intentarlo."
    override fun sinCargar(que: String): String = "No se pudo cargar $que"
    override val tmdbNoResponde: String get() = "TMDB no responde. Revisa la conexión y vuelve a intentarlo."
    override val miListaVaciaTexto: String get() = "Lo que guardes desde la ficha de una película o una serie aparece aquí. Con Trakt o SIMKL vinculado, es la misma lista que en Android TV y en el celular."
    override val sinBuscar: String get() = "No se pudo buscar"
    override val sinFicha: String get() = "No se pudo abrir la ficha"
    override val sinEpisodios: String get() = "No se pudieron traer los episodios"
    override val sinObras: String get() = "No se pudieron cargar sus películas y series"
    override val nadaQueMostrarTexto: String get() = "TMDB no tiene películas ni series suyas con póster."
    override val sinPistasDeAudio: String get() = "El video no trae pistas de audio."
    override val elVideoNoSeAbre: String get() = "El video no se pudo abrir"
    override fun sinAbrirElVideo(causa: String): String = "No se pudo abrir el video de este enlace ($causa)."
    override fun seHaCortado(causa: String): String = "Se cortó el video ($causa)."
    override val sesionDeSimklCerrada: String get() = "Se cerró la sesión de SIMKL. Vuelve a vincular."
    override val explicaTrakt: String get() = "Con Trakt, BalooTV sabe qué estás viendo y por dónde vas, guarda Mi lista y te da ideas. Es gratis. Es la misma cuenta que en Android TV y en el celular."
    override val explicaSimkl: String get() = "SIMKL es otra forma de llevar lo que ves, por dónde vas y Mi lista. Es gratis. Es la misma cuenta que en Android TV y en el celular."
    override val abreEnElMovil: String get() = "En el celular o en otra pestaña, abre"
    override val seDaCuentaSolo: String get() = "BalooTV se da cuenta solo cuando lo escribas."
    override val otraVezParaDesvincular: String get() = "Presiona otra vez para desvincular"
    override val comoSeVenLosCarteles: String get() = "Cómo se ven los pósteres en todo el programa."
    override val claveDeMdblist: String get() = "Con ella llegan las calificaciones de Rotten Tomatoes, Metacritic, Trakt y Letterboxd. Está cifrada en este PC."
    override val actualizarAhoraDetalle: String get() = "Se descarga y se abre el instalador; BalooTV se cierra"
}
