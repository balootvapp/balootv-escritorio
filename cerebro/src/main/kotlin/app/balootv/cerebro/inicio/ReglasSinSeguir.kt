package app.balootv.cerebro.inicio

import kotlinx.serialization.Serializable

/** Una serie que se ha dejado de seguir, para enseñarla en Ajustes › Catálogo. */
data class SerieSinSeguir(val tmdb: Int, val nombre: String)

/** Lo que se guarda de cada una. Las cuentas van como `trakt:usuario`. */
@Serializable
data class SerieApartada(
    val tmdb: Int,
    val nombre: String = "",
    /** Cuándo se decidió, en milisegundos. */
    val en: Long = 0,
    /** Se eligió en este aparato, y no solo se leyó de la cuenta. */
    val aqui: Boolean = true,
    /** La cuenta que ya la tiene apartada; null, ninguna. */
    val cuenta: String? = null,
    /** La cuenta a la que falta contárselo; null, ninguna. */
    val porContar: String? = null,
    /** Se ha vuelto a seguir: ya sale, y solo queda para decírselo a la cuenta. */
    val sigue: Boolean = false,
)

/**
 * Dejar de seguir una serie: no sale en «Temporada nueva disponible» ni en «Episodios de esta semana» hasta que se vuelva a
 * seguir a mano, aunque se vea otro episodio. Las mismas reglas que Samsung, LG y iPhone, que están en
 * `balootv-web\docs\reglas-dejar-de-seguir.md`. Cada función devuelve la misma lista si no cambia nada.
 */
object ReglasSinSeguir {
    /** Cuántas series de lo visto se miran al buscar estrenos. */
    const val A_MIRAR = 15

    /**
     * Las primeras de [series] hasta tener [cuantas] que se siguen. Las que no se siguen van también, para que vuelvan al momento
     * si se las vuelve a seguir, pero no le quitan el sitio a otra.
     */
    fun <T> aMirar(series: List<T>, sinSeguir: Set<Int>, cuantas: Int = A_MIRAR, tmdb: (T) -> Int?): List<T> {
        var seguidas = 0
        return series.takeWhile { tmdb(it) in sinSeguir || seguidas++ < cuantas }
    }

    /** Tope de lo guardado; pasado, se pierde lo más viejo. */
    const val MAXIMO = 500

    /** Deja de seguir una serie. [cuenta], a la que hay que decírselo; null, ninguna. */
    fun apartar(lista: List<SerieApartada>, serie: SerieSinSeguir, cuenta: String?, en: Long): List<SerieApartada> =
        listOf(SerieApartada(serie.tmdb, serie.nombre, en, porContar = cuenta)) + lista.filter { it.tmdb != serie.tmdb }

    /** Vuelve a seguirla. Si la cuenta la tiene apartada, o puede tenerla, queda apuntado que hay que decírselo. */
    fun volverASeguir(lista: List<SerieApartada>, tmdb: Int, cuenta: String?): List<SerieApartada> = lista.mapNotNull { x ->
        when {
            x.tmdb != tmdb -> x
            cuenta != null && (x.cuenta == cuenta || x.porContar == cuenta) -> x.copy(cuenta = null, porContar = cuenta, sigue = true)
            else -> null
        }
    }

    /** Suelta lo de las cuentas que no son [queda]: se conserva lo que se eligió aquí y se va lo que solo venía de ellas. */
    fun soltarCuentas(lista: List<SerieApartada>, queda: String?): List<SerieApartada> {
        fun suya(c: String?) = c.takeIf { it == queda }
        if (lista.all { suya(it.cuenta) == it.cuenta && suya(it.porContar) == it.porContar }) return lista
        return lista.map { it.copy(cuenta = suya(it.cuenta), porContar = suya(it.porContar)) }
            .filter { if (it.sigue) it.porContar != null else it.aqui || it.cuenta != null }
    }

    /**
     * Lo del aparato con lo que acaba de decir la cuenta. Manda ella en lo que ya sabía: lo que ha dejado de tener apartado se
     * vuelve a seguir. Lo que aún no se le ha contado se queda como está. Sin [completa] (de alguna no se sabe cuál es) no se
     * quita nada.
     */
    fun conLaCuenta(lista: List<SerieApartada>, suyas: List<SerieSinSeguir>, cuenta: String, completa: Boolean, en: Long): List<SerieApartada> {
        val enCuenta = suyas.mapTo(HashSet()) { it.tmdb }
        val hay = lista.mapTo(HashSet()) { it.tmdb }
        val salida = lista.mapNotNull { x ->
            when {
                x.porContar == cuenta -> x
                x.cuenta == cuenta && x.tmdb !in enCuenta && completa -> null
                x.cuenta != cuenta && x.tmdb in enCuenta -> x.copy(cuenta = cuenta)
                else -> x
            }
        } + suyas.filter { hay.add(it.tmdb) }.map { SerieApartada(it.tmdb, it.nombre, en, aqui = false, cuenta = cuenta) }
        return if (salida == lista) lista else salida
    }
}
