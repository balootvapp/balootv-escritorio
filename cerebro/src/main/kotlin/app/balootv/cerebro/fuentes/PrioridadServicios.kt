package app.balootv.cerebro.fuentes

import app.balootv.cerebro.servicio.Servicio

/**
 * Elegir con varios servicios: el orden manda. Se elige dentro del primer servicio de [orden]
 * que tenga algún candidato que el selector elegiría solo, aunque otro lo tenga mejor; dentro de un servicio, los
 * puntos de siempre. Los candidatos sin servicio (fuentes que no piden clave) cuentan con el primero. Con un servicio
 * o ninguno, es [SelectorBalooTV.elegir] tal cual.
 *
 * Anime con «Audio del anime» en Castellano: el audio castellano va por delante del orden. Primero, la elegida con
 * audio castellano del primer servicio que la tenga; si ninguno, lo de siempre (japonés con subtítulos, por orden).
 *
 * La lista para «Cambiar enlace» va por servicios, en el orden de prioridad, y dentro de cada uno como la ordena el
 * selector. Sin elección, el motivo es el de todos los candidatos juntos.
 */
object PrioridadServicios {

    fun elegir(
        candidatos: List<Candidato>,
        orden: List<Servicio>,
        p: Peticion,
        pref: Preferencias,
        grupoPreferido: String? = null,
    ): Eleccion {
        if (orden.size <= 1) return SelectorBalooTV.elegir(candidatos, p, pref, grupoPreferido)
        val grupos = candidatos.groupBy { c -> c.servicio?.takeIf { it in orden } ?: orden.first() }
        val elecciones = orden.map { s -> SelectorBalooTV.elegir(grupos[s].orEmpty(), p, pref, grupoPreferido) }
        val lista = elecciones.flatMap { it.lista }
        val enDuda = elecciones.flatMap { it.enDuda }
        if (p.anime && pref.audioAnime == AudioDelAnime.CASTELLANO) {
            elecciones.filterIsInstance<Eleccion.Elegido>().firstOrNull { conCastellano(it.mejor) }?.let { return Eleccion.Elegido(it.mejor, lista, enDuda) }
        }
        elecciones.firstOrNull { it is Eleccion.Elegido }?.let { return Eleccion.Elegido((it as Eleccion.Elegido).mejor, lista, enDuda) }
        return when (val todos = SelectorBalooTV.elegir(candidatos, p, pref, grupoPreferido)) {
            is Eleccion.Elegido -> Eleccion.Elegido(todos.mejor, lista, enDuda)
            is Eleccion.SinEleccion -> todos.copy(lista = lista, enDuda = enDuda)
        }
    }

    /** Trae audio castellano: un doblaje o una japonesa que dice traer también castellano. */
    private fun conCastellano(x: Puntuado): Boolean =
        x.idioma == Idioma.CASTELLANO_SEGURO || x.idioma == Idioma.CASTELLANO_PROBABLE ||
            (x.idioma == Idioma.JAPONES && LineasFuente.traeCastellano(x.candidato))
}
