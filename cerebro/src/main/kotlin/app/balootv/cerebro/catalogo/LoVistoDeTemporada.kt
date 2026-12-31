package app.balootv.cerebro.catalogo

import app.balootv.cerebro.textos.Frases

/** Una de las cosas que ofrece el menú de un episodio, en el orden en que salen. */
enum class OpcionEpisodio {
    MARCAR_VISTO, MARCAR_NO_VISTO, MARCAR_TEMPORADA, DESMARCAR_TEMPORADA;

    val texto: String
        get() = when (this) {
            MARCAR_VISTO -> Frases.acciones.marcarComoVisto
            MARCAR_NO_VISTO -> Frases.acciones.marcarComoNoVisto
            MARCAR_TEMPORADA -> Frases.acciones.marcarLaTemporada
            DESMARCAR_TEMPORADA -> Frases.acciones.desmarcarLaTemporada
        }

    /** Si toca la temporada entera: son muchos episodios de golpe y antes se pregunta. */
    val deTemporada: Boolean get() = this == MARCAR_TEMPORADA || this == DESMARCAR_TEMPORADA
}

/**
 * Lo visto de una temporada entera y lo que ofrece el menú de un episodio, como en Android TV (`MenuEpisodio`, `MenuTemporada`)
 * y en la web, donde las dos cosas van en el mismo menú. Los episodios van por su número; los emitidos los dice cada app.
 */
object LoVistoDeTemporada {
    /** Si se ha visto todo lo emitido; null si aún no se ha emitido nada. */
    fun entera(emitidos: Collection<Int>, vistos: Set<Int>): Boolean? = if (emitidos.isEmpty()) null else emitidos.all { it in vistos }

    /** Lo que hay que marcar: solo lo emitido que falta, que lo ya visto se contaría dos veces. */
    fun porMarcar(emitidos: Collection<Int>, vistos: Set<Int>): List<Int> = emitidos.filter { it !in vistos }.distinct().sorted()

    /** El episodio que toca de una serie: el primero de [emitidos] (temporada y número) sin ver, sin los especiales. Null si no queda ninguno. */
    fun queToca(emitidos: Collection<Pair<Int, Int>>, vistos: Set<Pair<Int, Int>>): Pair<Int, Int>? =
        emitidos.filter { it.first > 0 && it !in vistos }.minWithOrNull(compareBy({ it.first }, { it.second }))

    /** Lo que hay que quitar: todo lo visto de la temporada. */
    fun porQuitar(vistos: Set<Int>): List<Int> = vistos.sorted()

    /**
     * Las opciones de un episodio [visto] o no. La de la temporada solo sale si la cuenta ya ha dicho lo visto ([sabido]): antes,
     * lo que no consta puede estarlo, y marcarla lo apuntaría dos veces.
     */
    fun opciones(visto: Boolean, emitidos: Collection<Int>, vistos: Set<Int>, sabido: Boolean): List<OpcionEpisodio> = buildList {
        add(if (visto) OpcionEpisodio.MARCAR_NO_VISTO else OpcionEpisodio.MARCAR_VISTO)
        if (!sabido) return@buildList
        when (entera(emitidos, vistos)) {
            true -> add(OpcionEpisodio.DESMARCAR_TEMPORADA)
            false -> add(OpcionEpisodio.MARCAR_TEMPORADA)
            null -> Unit
        }
    }
}
