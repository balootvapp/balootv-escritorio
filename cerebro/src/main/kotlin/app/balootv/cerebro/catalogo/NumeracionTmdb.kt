package app.balootv.cerebro.catalogo

import kotlin.math.abs

/**
 * Entre la numeración de los episodios de Cinemeta (la de la ficha y las fuentes) y la de TMDB, de la que solo se sabe cuántos episodios
 * tiene cada temporada. Es la misma regla que en Samsung, LG e iOS (`numeracion.ts`), con sus mismos casos de prueba. Las temporadas que
 * tienen los mismos casan por número. Las demás, según por qué no cuadran:
 *
 * - Solo cambia cuántos cuenta cada catálogo ([soloRecuento]): también por número, y lo que una tenga de más se queda sin casar.
 * - TMDB los reparte de otra forma (DAN DA DAN: una temporada de 24 en TMDB, dos de 12 en Cinemeta): entre ellas, por posición.
 *
 * Los episodios son (temporada, número). Los especiales (temporada 0) son los mismos en las dos.
 */
object NumeracionTmdb {
    /** Lo más que puede cambiar una temporada de un catálogo a otro sin ser otro reparto: finales dobles y alguno que solo cuenta uno. */
    private const val OTRO_RECUENTO = 3

    /** Lo que casa por número y lo que queda suelto en cada catálogo, en su orden. */
    private class Reparto(val iguales: List<Pair<Int, Int>>, val deCinemeta: List<Pair<Int, Int>>, val deTmdb: List<Pair<Int, Int>>)

    /** Cada episodio de [cinemeta] en TMDB, que tiene los episodios por temporada de [estructura]. El que no casa, falta; vacío si no se sabe. */
    fun enTmdb(cinemeta: List<Pair<Int, Int>>, estructura: Map<Int, Int>): Map<Pair<Int, Int>, Pair<Int, Int>> {
        val r = repartir(cinemeta, estructura) ?: return emptyMap()
        return (cinemeta.filter { it.first <= 0 } + r.iguales).associateWith { it } + r.deCinemeta.zip(r.deTmdb)
    }

    /**
     * Al revés: el episodio [e] de TMDB como lo numera la ficha. El que Cinemeta aún no tiene va detrás del último de los suyos, o tal cual
     * si es de una temporada posterior. Los especiales y lo que no se sepa casar, tal cual.
     */
    fun enFicha(e: Pair<Int, Int>, cinemeta: List<Pair<Int, Int>>, estructura: Map<Int, Int>): Pair<Int, Int> {
        if (e.first <= 0) return e
        val r = repartir(cinemeta, estructura) ?: return e
        val puesto = r.deTmdb.indexOf(e)
        if (puesto < 0) return e
        r.deCinemeta.getOrNull(puesto)?.let { return it }
        val ultimo = r.deCinemeta.lastOrNull() ?: return e
        return if (e.first > ultimo.first) e else ultimo.first to ultimo.second + puesto - r.deCinemeta.size + 1
    }

    private fun repartir(cinemeta: List<Pair<Int, Int>>, estructura: Map<Int, Int>): Reparto? {
        val normales = cinemeta.filter { it.first > 0 }.distinct().sortedWith(compareBy({ it.first }, { it.second }))
        val tmdb = estructura.filter { (t, n) -> t > 0 && n > 0 }.toSortedMap()
        if (normales.isEmpty() || tmdb.isEmpty()) return null
        val cuantos = normales.groupingBy { it.first }.eachCount()
        val recuento = soloRecuento(cuantos, tmdb)
        val (porNumero, sueltos) = normales.partition { (t, _) -> t in recuento || cuantos[t] == tmdb[t] }
        return Reparto(
            iguales = porNumero.filter { (t, n) -> t !in recuento || n <= tmdb.getValue(t) },
            deCinemeta = sueltos,
            deTmdb = tmdb.filter { (t, n) -> t !in recuento && cuantos[t] != n }.flatMap { (t, n) -> (1..n).map { t to it } },
        )
    }

    /**
     * Las temporadas en las que solo cambia cuántos episodios cuenta cada catálogo: un final doble, o los que uno ya anuncia y el otro no.
     * No es otro reparto, y por posición cada diferencia descolocaría todas las de detrás. Tienen que llamarse igual en los dos y cambiar en
     * pocos; a la última, que puede estar en emisión, le pueden faltar los que sean. Se miran por tramos seguidos: si entre las de un tramo
     * suman lo mismo, lo que le falta a una lo tiene la de al lado, y eso sí es otro reparto.
     */
    private fun soloRecuento(cuantos: Map<Int, Int>, tmdb: Map<Int, Int>): Set<Int> {
        if (cuantos.keys != tmdb.keys) return emptySet()
        val temporadas = tmdb.keys.sorted()
        val deMas = temporadas.map { cuantos.getValue(it) - tmdb.getValue(it) }
        // Si no cuadra ninguna, no hay de qué fiarse.
        if (0 !in deMas) return emptySet()
        val salida = mutableSetOf<Int>()
        var i = 0
        while (i < temporadas.size) {
            var fin = i
            while (fin < temporadas.size && deMas[fin] != 0) fin++
            val tramo = i until fin
            val pocos = tramo.all { it == temporadas.lastIndex || abs(deMas[it]) <= OTRO_RECUENTO }
            if (pocos && tramo.sumOf { deMas[it] } != 0) tramo.mapTo(salida) { temporadas[it] }
            i = fin + 1
        }
        return salida
    }
}
