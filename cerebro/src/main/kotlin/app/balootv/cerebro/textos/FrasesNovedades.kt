package app.balootv.cerebro.textos

import app.balootv.cerebro.novedades.AppNovedades
import app.balootv.cerebro.novedades.CualNovedad

/** Lo nuevo de cada versión. */
open class FrasesNovedades {
    open fun titulo(c: CualNovedad): String = when (c) {
        CualNovedad.PLATAFORMAS -> "Ya disponible en iOS, Samsung y LG"
        CualNovedad.IDIOMAS -> "Elige los idiomas"
        CualNovedad.PERSONAJE -> "El personaje de cada actor"
        CualNovedad.DEJAR -> "Deja de seguir una serie"
        CualNovedad.SUBTITULOS -> "Subtítulos que se corrigen solos"
        CualNovedad.HISTORIAL -> "Historial"
    }
    /** [app]: donde lo que se hace no es igual en las dos, lo de cada una. */
    open fun linea(c: CualNovedad, app: AppNovedades): String = when (c) {
        CualNovedad.PLATAFORMAS -> "Cómo instalar BalooTV en cada uno, en balootv.com."
        CualNovedad.IDIOMAS -> "En Ajustes › Idioma, uno para la aplicación y otro para el contenido."
        CualNovedad.PERSONAJE -> "En la ficha, debajo de cada nombre sale a quién interpreta."
        CualNovedad.DEJAR ->
            if (app == AppNovedades.ANDROID) "Mantén pulsada la serie en «Episodios de esta semana», en Inicio."
            else "Haz clic derecho en su cartel en «Episodios de esta semana», en Inicio."
        CualNovedad.SUBTITULOS -> "Los de fuera que van adelantados o atrasados se ajustan al empezar."
        CualNovedad.HISTORIAL -> "Todo lo que has visto, por meses, en Mi lista › Historial. Con tu cuenta de Trakt."
    }
    open val todosLosCambios: String get() = "Todos los cambios, en r/BalooTVes"
    open fun cabecera(version: String): String = "Novedades de BalooTV $version"
    open val entendido: String get() = "Entendido"
}
