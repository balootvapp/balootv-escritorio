package app.balootv.escritorio.inicio

import app.balootv.cerebro.catalogo.DondeVisto
import app.balootv.cerebro.catalogo.QuitarLoVisto
import app.balootv.escritorio.modelo.Tarjeta

/**
 * Lo marcado como visto desde el menú de un cartel con el programa abierto: no se rehace nada, solo se dejan de pintar
 * sus carteles en las filas que no muestran lo visto. [deIdeas] sale de las filas de ideas del Inicio (siempre);
 * [dePestana], de Películas, Series, Anime y la fila de temporada del Inicio (con «Ocultar lo ya visto»). Si la marca
 * falla, el cartel vuelve ([sin]). Como en la app de Android TV.
 */
data class RecienVistas(val deIdeas: Set<String> = emptySet(), val dePestana: Set<String> = emptySet()) {

    /** Con [t] marcado. [ocultarVistos]: el ajuste, en el momento de marcar. */
    fun con(t: Tarjeta, ocultarVistos: Boolean): RecienVistas {
        val suyas = claves(t)
        val enPestana = QuitarLoVisto.seQuita(DondeVisto.PESTANA, t.serie, terminada = true, ocultarVistos = ocultarVistos)
        return RecienVistas(deIdeas + suyas, if (enPestana) dePestana + suyas else dePestana)
    }

    fun sin(t: Tarjeta): RecienVistas {
        val suyas = claves(t).toSet()
        return if (suyas.none { it in deIdeas || it in dePestana }) this else RecienVistas(deIdeas - suyas, dePestana - suyas)
    }

    /** Con las filas de pestaña cargadas de nuevo (ya traen o no lo visto según el ajuste): solo queda lo de las ideas. */
    fun sinPestana(): RecienVistas = if (dePestana.isEmpty()) this else copy(dePestana = emptySet())

    /** Las filas del Inicio sin lo recién visto; una fila que se queda sin nada no sale. */
    fun enInicio(filas: List<FilaInicio>): List<FilaInicio> {
        if (deIdeas.isEmpty() && dePestana.isEmpty()) return filas
        return filas.mapNotNull { f ->
            val tarjetas = enFila(f.tarjetas, donde(f.clave))
            if (tarjetas === f.tarjetas) f else if (tarjetas.isEmpty()) null else f.copy(tarjetas = tarjetas)
        }
    }

    /** Los carteles de una fila de [donde] sin lo recién visto. Sin nada que quitar, la misma lista. */
    fun enFila(tarjetas: List<Tarjeta>, donde: DondeVisto): List<Tarjeta> = when (donde) {
        DondeVisto.IDEAS -> QuitarLoVisto.sin(tarjetas, deIdeas, ::claves)
        DondeVisto.PESTANA -> QuitarLoVisto.sin(tarjetas, dePestana, ::claves)
        DondeVisto.NUNCA -> tarjetas
    }

    companion object {
        /** La fila de temporada del Inicio («Películas de Navidad»): viene del catálogo, no de las ideas. */
        const val CLAVE_TEMPORADA = "tema:temporada"

        /** Qué hace cada fila del Inicio con lo visto, por su clave. */
        fun donde(claveFila: String): DondeVisto = when (claveFila) {
            FilasInicio.TEMPORADA, FilasInicio.EPISODIOS -> DondeVisto.NUNCA
            CLAVE_TEMPORADA -> DondeVisto.PESTANA
            else -> DondeVisto.IDEAS
        }

        /**
         * Si el cartel de una película que se marca como vista desde su menú se va de donde está: de Seguir viendo
         * ([enSeguir]) y de las ideas, siempre; de una fila de pestaña, con «Ocultar lo ya visto»; de Buscar, Mi lista o
         * una persona ([DondeVisto.NUNCA]), no. Con el teclado, solo entonces pasa el foco al cartel de al lado.
         */
        fun seVa(fila: DondeVisto, enSeguir: Boolean, ocultarVistos: Boolean): Boolean =
            enSeguir || QuitarLoVisto.seQuita(fila, esSerie = false, terminada = true, ocultarVistos = ocultarVistos)

        /** Por su id y por el de IMDb; la película y la serie con el mismo id son distintas. */
        fun claves(t: Tarjeta): List<String> = listOfNotNull(t.id, t.imdb?.takeIf { it.isNotBlank() }).map { EnTuLista.clave(t.serie, it) }
    }
}
