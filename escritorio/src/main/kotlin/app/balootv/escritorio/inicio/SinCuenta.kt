package app.balootv.escritorio.inicio

import app.balootv.cerebro.inicio.IdeasDeLoVisto
import app.balootv.cerebro.inicio.LoVisto
import app.balootv.cerebro.inicio.ReglasSinSeguir
import app.balootv.cerebro.inicio.TituloVisto
import java.time.Instant
import java.time.LocalDate

/**
 * Un título visto en este PC, sin cuenta: su id de TMDB, cuándo se vio por última vez y, en las series, la mayor
 * temporada con algún episodio terminado (0 si ninguna). [abandonada]: aparcada en la cuenta, y entonces no se sigue.
 */
data class VistoLocal(val tipo: Tipo, override val tmdb: Int, val nombre: String, val vistoEn: Instant, override val ultimaTemporada: Int = 0, val abandonada: Boolean = false) : TituloVisto {
    override val serie: Boolean get() = tipo == Tipo.SERIE
    override val imdb: String? get() = null
}

/**
 * El Inicio sin cuenta conectada (el de la tele): las mismas filas que con Trakt, hechas con lo visto en
 * este PC y con TMDB. Lo más visto de la semana y del mes sale siempre de Trakt ([IdeasDeLoVisto.masVisto]), con cuenta o
 * sin ella. La lógica de las ideas es la común de `:cerebro` ([IdeasDeLoVisto], la misma que el móvil).
 */
object SinCuenta {
    /**
     * De lo visto ([vistos], lo último primero), las series en las que se mira si hay temporada nueva: una petición a TMDB por
     * serie. Las que no se siguen ([sinSeguir]) no le quitan el sitio a otra.
     */
    fun aMirar(vistos: List<VistoLocal>, sinSeguir: Set<Int>): List<VistoLocal> =
        ReglasSinSeguir.aMirar(vistos.filter { it.tipo == Tipo.SERIE && it.ultimaTemporada > 0 && !it.abandonada }, sinSeguir) { it.tmdb }

    /** Lo visto en este PC ([VistosLocales]), un título por fila, el último primero. */
    fun vistos(registros: List<RegistroVisto>): List<VistoLocal> = registros
        .groupBy { it.serie to it.tmdb }
        .map { (clave, vs) ->
            val ultimo = vs.maxBy { it.vistoEnMs }
            VistoLocal(
                tipo = if (clave.first) Tipo.SERIE else Tipo.PELICULA,
                tmdb = clave.second,
                nombre = ultimo.nombre.ifBlank { vs.firstNotNullOfOrNull { v -> v.nombre.ifBlank { null } }.orEmpty() },
                vistoEn = Instant.ofEpochMilli(ultimo.vistoEnMs),
                ultimaTemporada = if (clave.first) vs.maxOf { it.temporada ?: 0 } else 0,
            )
        }
        .sortedByDescending { it.vistoEn }

    /**
     * Lo que, si cambia, obliga a rehacer el Inicio: qué títulos se han visto y hasta qué temporada (no cada episodio
     * ni cuándo, para no rehacerlo a cada rato).
     */
    fun huella(vistos: List<VistoLocal>): String = LoVisto.huella(vistos)

    /** Los títulos vistos de cuyas recomendaciones sale «Para ti»: los más recientes que no son semilla de hoy. */
    fun fuentesParaTi(vistos: List<VistoFechado>, semillas: List<Titulo>): List<Titulo> =
        IdeasDeLoVisto.fuentesParaTi(vistos, semillas, VistoFechado::titulo, VistoFechado::vistoEn, Titulo::clave)

    /**
     * «Para ti» sin cuenta: las recomendaciones de TMDB de [deFuentes] intercaladas (la primera de cada una, luego la
     * segunda…) y, detrás, las de las semillas a partir de la que ya no cabe en «Porque viste», para no quitarle
     * títulos a esa fila. En el orden del día por id de TMDB, como el de Trakt.
     */
    fun paraTi(deFuentes: List<List<Titulo>>, deSemillas: List<List<Titulo>>, hoy: LocalDate): List<Titulo> =
        IdeasDeLoVisto.paraTi(deFuentes, deSemillas, Ideas.MAXIMO_POR_FILA, Titulo::clave) { Ideas.ordenDelDia(it, hoy, Ids::tmdb) }

    /** Películas y luego series, como Trakt da lo más visto. */
    fun juntar(peliculas: List<Titulo>?, series: List<Titulo>?): List<Titulo> = peliculas.orEmpty() + series.orEmpty()
}
