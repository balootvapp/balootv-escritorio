package app.balootv.cerebro.textos

import app.balootv.cerebro.catalogo.Papel

/** La ficha de película y de serie, y la pantalla de una persona. */
open class FrasesFicha {
    /** Lo que hizo una persona en una obra; de quien interpreta se dice su personaje. */
    open fun papel(p: Papel): String? = when (p) {
        Papel.DIRECCION -> "Dirección"
        Papel.CREACION -> "Creación"
        Papel.REPARTO -> null
    }
    open val temporada: String get() = "Temporada"
    open fun temporadaNumero(n: Int): String = "Temporada $n"
    open val especiales: String get() = "Especiales"
    open fun temporadas(n: Int): String = if (n == 1) "1 temporada" else "$n temporadas"
    open fun episodios(n: Int): String = if (n == 1) "1 episodio" else "$n episodios"
    open fun notaImdb(nota: Float): String = "IMDb ${Frases.formatos.decimal(nota)}"
    /** [plataformas] ya vienen como lista escrita, y son las de [pais] («ES», «MX», «US»). */
    open fun disponibleEn(pais: String, plataformas: String): String = when (pais) {
        "MX" -> "Disponible en México en $plataformas"
        "US" -> "Disponible en Estados Unidos en $plataformas"
        else -> "Disponible en España en $plataformas"
    }
    open val pelicula: String get() = "Película"
    open val serie: String get() = "Serie"
    open val laSaga: String get() = "La saga"
    /** El botón, que dice lo que ya pasó. */
    open fun botonVisto(visto: Boolean): String = if (visto) "Vista" else "Visto"
    open fun botonApuntar(apuntada: Boolean): String = if (apuntada) "Apuntada" else "Apuntar"
    open val faltaImdb: String get() = "Falta su ficha de IMDb para buscarla"
    open val sinListaDeEpisodios: String get() = "Sin la lista de episodios: Reintentar, abajo"
    open val haceFaltaCuenta: String get() = "Hace falta una cuenta"
    open val haceFaltaCuentaTexto: String
        get() = "Para marcar vistos y apuntar títulos, vincula Trakt o SIMKL en Ajustes. Son gratis y guardan lo tuyo en todos tus dispositivos."
    open val sesionCerrada: String get() = "Se ha cerrado la sesión"
    open val sesionCerradaTexto: String
        get() = "Tu cuenta ya no está vinculada. Vuelve a vincularla en Ajustes para marcar vistos y apuntar títulos."
    open val escenasDuranteYDespues: String get() = "Escenas durante y después de los créditos"
    open val escenaPoscreditos: String get() = "Escena poscréditos"
    open val escenaDurante: String get() = "Escena durante los créditos"
    open val cambiarEnlace: String get() = "Cambiar enlace"
    /** Encima de «Cambiar enlace» con «Preguntar siempre»; si no, `FrasesContenido.reproducirEligeSolo`. */
    open val reproducirPregunta: String get() = "Elige con qué enlace quieres empezar. Reproducir también abre esta lista."
    /** Bajo «Reproducir», cuando va a poner el que la persona eligió la otra vez. */
    open val conElEnlaceElegido: String get() = "Con el enlace que elegiste"
    open val reproducir: String get() = "Reproducir"
    open val buscandoElEpisodio: String get() = "Buscando el episodio"
    open val visto: String get() = "Visto"
    open val miLista: String get() = "Mi lista"
    open val sinLeer: String get() = "No se ha podido leer la ficha de TMDB. Comprueba la conexión."
    open val direccionYReparto: String get() = "Dirección y reparto"
    open val verSusTitulos: String get() = "Ver sus películas y series"
    open val vinculaParaApuntar: String get() = "Vincula Trakt o SIMKL en Ajustes para apuntarla o marcarla vista."
    open val sesionCerradaAjustes: String get() = "Se ha cerrado la sesión de tu cuenta. Vuelve a vincular en Ajustes."
    open val saga: String get() = "Saga"
    open val sinLeerEpisodios: String get() = "No se han podido leer los episodios."
    open val cerrarTemporadas: String get() = "Cerrar temporadas"
    open val elegirTemporada: String get() = "Elegir temporada"
    open fun episodio(numero: Int): String = "Episodio $numero"
    open val saleEl: String get() = "Sale el"
    open val aMedias: String get() = "A medias"
    open fun reproducirEste(episodio: String): String = "Reproducir $episodio"
    open val sinCargarPersona: String get() = "No se han podido cargar sus películas y series. Mira la conexión y vuelve a intentarlo."
    open val personaSinTitulos: String get() = "No hay películas ni series suyas que mostrar."
}
