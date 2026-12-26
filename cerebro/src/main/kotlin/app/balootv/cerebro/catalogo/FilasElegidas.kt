package app.balootv.cerebro.catalogo

import java.time.LocalDate

/**
 * Las filas de una pestaña al gusto de cada uno (Ajustes › Catálogo › Filas de Películas y Filas de Series). Todo va por
 * el [Fila.id], que es estable, y nunca por la posición. Vacío, lo de fábrica ([ConfigCatalogo.filas]).
 *
 * Una fila que se añada después a [ConfigCatalogo.filas] no necesita migración: quien ya guardó su orden la ve detrás de
 * la que la precede de fábrica, encendida o apagada según [Fila.deFabrica]; las temáticas apagadas, al final. Las de
 * temporada ([Fila.temporada]) están en la lista todo el año, para no perder su sitio al mover otra, y solo salen sus días.
 *
 * Como en la app de Android TV, la misma regla para el móvil y para Windows.
 *
 * [orden]: los ids en el orden elegido. [visibles]: solo lo que no está como de fábrica (true, encendida; false, escondida).
 */
data class FilasElegidas(val orden: List<String> = emptyList(), val visibles: Map<String, Boolean> = emptyMap()) {

    val deFabrica: Boolean get() = orden.isEmpty() && visibles.isEmpty()

    fun visible(f: Fila): Boolean = visibles[f.id] ?: f.deFabrica

    /** [todas] (las de la pestaña, en el orden de fábrica) en el orden elegido, también las escondidas. */
    fun ordenadas(todas: List<Fila>): List<Fila> {
        if (orden.isEmpty()) return todas
        val porId = todas.associateBy { it.id }
        val puestas = orden.distinct().mapNotNullTo(ArrayList()) { porId[it] }
        todas.forEachIndexed { i, f ->
            // La anterior de fábrica ya está puesta: se recorren en orden y la que faltaba se acaba de meter. Un tema que
            // se enciende a mano sale abajo del todo, no detrás de su vecina: no se sabe dónde la habrá puesto cada uno.
            if (f !in puestas) puestas.add(if (f.tematica && !f.encendida) puestas.size else if (i == 0) 0 else puestas.indexOf(todas[i - 1]) + 1, f)
        }
        return puestas
    }

    /**
     * Las filas que se enseñan para ordenarlas: todas menos los temas apagados y los de temporada fuera de sus días, que
     * están en su grupo. [ademas]: temas que se quedan aunque se acaben de apagar.
     */
    fun paraOrdenar(todas: List<Fila>, hoy: LocalDate, ademas: Set<String> = emptySet()): List<Fila> =
        ordenadas(todas).filter { !it.tematica || it.toca(hoy) && (visible(it) || it.id in ademas) }

    /**
     * Sube ([paso] -1) o baja (+1) una fila un puesto entre las que se están enseñando ([aLaVista], ids), saltando las
     * demás; en el borde no hace nada.
     */
    fun mover(todas: List<Fila>, id: String, paso: Int, aLaVista: Collection<String>): FilasElegidas {
        val ids = ordenadas(todas).mapTo(ArrayList()) { it.id }
        val desde = ids.indexOf(id)
        if (desde < 0) return this
        var hasta = desde + paso
        while (hasta in ids.indices && ids[hasta] !in aLaVista) hasta += paso
        if (hasta !in ids.indices) return this
        // Al bajar pasa también las que no se ven detrás de la que adelanta: así subirla otra vez lo deja como estaba.
        if (paso > 0) while (hasta + 1 in ids.indices && ids[hasta + 1] !in aLaVista) hasta++
        ids.add(hasta, ids.removeAt(desde))
        // Lo que no se ve ni se ha colocado nunca no se guarda: sigue detrás de su vecina de fábrica (Navidad, de lo más
        // visto aunque se mueva en verano) y, si es un tema apagado, al final cuando se encienda.
        val nuevas = copy(orden = ids.filter { it in aLaVista || it in orden })
        return if (nuevas.ordenadas(todas) == todas) copy(orden = emptyList()) else nuevas
    }

    /**
     * Si [id] es la única fila encendida: no se puede esconder, porque la pestaña se quedaría vacía. Las de temporada no
     * cuentan: se acabarían sus días y no quedaría ninguna.
     */
    fun esLaUltima(todas: List<Fila>, id: String): Boolean = todas.filter { visible(it) && it.temporada == null }.singleOrNull()?.id == id

    /** Esconde una fila o la vuelve a mostrar; la última que queda no se esconde. */
    fun alternar(todas: List<Fila>, id: String): FilasElegidas {
        val f = todas.firstOrNull { it.id == id } ?: return this
        if (esLaUltima(todas, id)) return this
        val nueva = !visible(f)
        return copy(visibles = if (nueva == f.deFabrica) visibles - id else visibles + (id to nueva))
    }

    /** Para guardarlo: los ids en su orden y, tras «|», lo cambiado («estrenos-series,series-crimen|+terror,-comedia»). */
    fun aTexto(): String = orden.joinToString(",") + "|" + visibles.entries.joinToString(",") { (id, si) -> (if (si) "+" else "-") + id }

    companion object {
        /**
         * Lo que había elegido quien marcaba géneros antes de que las filas se pudieran ordenar: las mismas filas de
         * género, en el orden de siempre. [elegidos]: las claves de [ConfigCatalogo.generos]; null, los de siempre.
         */
        fun deGeneros(tipo: TipoFila, elegidos: Set<String>?): FilasElegidas {
            elegidos ?: return FilasElegidas()
            val portada = if (tipo == TipoFila.PELICULA) Portada.PELICULAS else Portada.SERIES
            val cambiadas = ConfigCatalogo.todas(portada).filter { it.genero != null && (it.genero in elegidos) != it.deFabrica }
            return FilasElegidas(visibles = cambiadas.associate { it.id to !it.deFabrica })
        }

        /** Lo guardado con [aTexto]; null o algo que no se entiende, lo de fábrica. */
        fun deTexto(texto: String?): FilasElegidas {
            val partes = texto?.split('|') ?: return FilasElegidas()
            val orden = partes[0].split(',').map { it.trim() }.filter { it.isNotEmpty() }
            val visibles = partes.getOrNull(1).orEmpty().split(',').map { it.trim() }.filter { it.length > 1 && it[0] in "+-" }
            return FilasElegidas(orden, visibles.associate { it.drop(1) to (it[0] == '+') })
        }
    }
}
