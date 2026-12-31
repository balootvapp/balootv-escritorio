package app.balootv.cerebro.carteles

import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases

/**
 * Un punto de lo que se está viendo, como lo tenga cada app: el [id] del título («tmdb:123» o «tt…»), cuánto lleva de 0 a 1,
 * si sigue [aMedias] (false: ya se terminó) y cuándo fue.
 */
data class PuntoAMedias(
    val id: String, val pelicula: Boolean, val fraccion: Float, val aMedias: Boolean, val cuando: Long,
    val temporada: Int? = null, val episodio: Int? = null,
)

/** Por dónde va cada título a medias: un mapa ya hecho, una vez por cambio. Como en la app de Android TV, sin su modelo. */
object ProgresoEnCarteles {
    /** La clave de un id con su tipo: el mismo id de TMDB es una película y una serie distintas. */
    fun clave(pelicula: Boolean, id: String): String = (if (pelicula) "p:" else "s:") + id

    /** Los títulos de [progreso] cuyo último punto sigue a medias, con su id y el de su pareja en [pares] (por [clave]). */
    fun de(progreso: List<PuntoAMedias>, pares: Map<String, String> = emptyMap()): Map<String, Avance> {
        val mapa = HashMap<String, Avance>()
        progreso.sortedBy { it.cuando }.forEach { p ->
            val k = clave(p.pelicula, p.id)
            val otra = pares[k]?.takeIf { it.isNotEmpty() && !it.startsWith("!") }?.let { clave(p.pelicula, it) }
            // Terminado después: ya no va por ningún sitio, aunque «Seguir viendo» aún no se haya enterado.
            if (!p.aMedias) { mapa -= k; otra?.let { mapa -= it }; return@forEach }
            // De cinco en cinco por ciento: mientras se ve algo, el mapa no cambia (ni se rehace ningún cartel) a cada rato.
            val pasos = (p.fraccion * PASOS).toInt().coerceIn(1, PASOS)
            val a = Avance(pasos / PASOS.toFloat(), if (!p.pelicula && p.temporada != null && p.episodio != null) Escrito { Frases.formatos.codigoEpisodio(p.temporada, p.episodio) } else null)
            mapa[k] = a
            otra?.let { mapa[it] = a }
        }
        return mapa
    }

    fun de(mapa: Map<String, Avance>, item: TituloCartel): Avance? {
        if (mapa.isEmpty()) return null
        return mapa[clave(!item.serie, item.id)] ?: item.imdbId?.let { mapa[clave(!item.serie, it)] }
    }

    private const val PASOS = 20
}
