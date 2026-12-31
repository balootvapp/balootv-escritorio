package app.balootv.cerebro.carteles

import app.balootv.cerebro.catalogo.TipoFila
import app.balootv.cerebro.nota.Premio
import app.balootv.cerebro.nota.WebNota
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * Un título, para su cartel: su [id] («tmdb:123», o el «tt…» de IMDb), el de IMDb si se sabe, su [tipo] («movie», «series»
 * o «tv») y lo que ya trae la lista de la que sale ([ficha]). Cada app lo hace con su propio modelo.
 */
data class TituloCartel(val id: String, val imdbId: String? = null, val tipo: String, val ficha: FichaCartel? = null) {
    val serie: Boolean get() = ReglaFichas.esSerie(tipo)

    val tipoFila: TipoFila get() = if (serie) TipoFila.SERIE else TipoFila.PELICULA

    /** Su número de TMDB, si el id lo trae: con él se piden la nota de IMDb y el premio. */
    val tmdb: Int? get() = id.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:")?.substringBefore(':')?.toIntOrNull()

    companion object {
        fun de(tipo: TipoFila, tmdb: Int, imdbId: String? = null, ficha: FichaCartel? = null) =
            TituloCartel("tmdb:$tmdb", imdbId, if (tipo == TipoFila.SERIE) "series" else "movie", ficha)
    }
}

/**
 * Lo que se sabe de un título para su cartel. [nota]: la de IMDb. [webs]: las de «Tus webs», de 0 a 100. [premio]: el que ha
 * ganado, si se sabe. [falta]: hay algo que pedir. [faltaPremio]: hay que pedir su premio; si solo es eso, el cartel sale
 * mientras tanto con lo demás. [fallo]: se ha pedido y no ha llegado (sin red); se queda el cartel de siempre y se vuelve a
 * probar la próxima vez que salga en pantalla. MDBList no cuenta para eso: si no contesta, el cartel sale con las demás notas.
 * Como en la app de Android TV, sin su modelo de título.
 */
data class LoSabido(
    val ficha: FichaCartel, val nota: Float?, val falta: Boolean, val fallo: Boolean = false, val webs: Map<WebNota, Float> = emptyMap(),
    val premio: Premio? = null, val faltaPremio: Boolean = false,
) {
    /** Qué notas pide [o]. */
    private class Quiere(o: OpcionesCarteles, conClave: Boolean) {
        val webs = if (o.aspecto.nota.conWebs) o.websEnUso(conClave) else emptyList()
        val sola = o.aspecto.nota == NotaEnCartel.IMDB
        val imdb = sola || WebNota.IMDB in webs
        /** Viene en la misma respuesta que la nota de IMDb. */
        val premio = o.premios
        val cinemeta = imdb || premio
        val mdblist = webs.any { it.conClave }

        /** IMDb y TMDB, de donde salen siempre; las demás, de MDBList, que también suple la de IMDb si falta. */
        fun juntar(imdb: Float?, ficha: FichaCartel, deMdblist: Map<WebNota, Float>?): Map<WebNota, Float> = buildMap {
            webs.forEach { w ->
                val n = when (w) {
                    WebNota.IMDB -> imdb?.times(10) ?: deMdblist?.get(w)
                    WebNota.TMDB -> ficha.nota?.times(10)
                    else -> deMdblist?.get(w)
                }
                if (n != null) put(w, n)
            }
        }
    }

    companion object {
        /** Lo que ya está en memoria, sin esperar a nada. Con el cartel de siempre ([OpcionesCarteles.talCual]) no hay nada que saber. */
        fun ahora(item: TituloCartel, o: OpcionesCarteles, d: DatosCarteles): LoSabido {
            val tipo = item.tipo
            val q = Quiere(o, d.conClave())
            val guardada = d.fichas?.sabida(item.id, item.imdbId, tipo, fechas = o.conFechas)
            val ficha = (item.ficha ?: FichaCartel()).mas(guardada)
            val imdbId = item.imdbId ?: ficha.imdbId
            // La nota de IMDb y el premio se piden con el número de TMDB: sin él, no hay a quién preguntar.
            val tmdb = item.tmdb.takeIf { d.notas != null }
            val nota = if (q.cinemeta && tmdb != null) d.notas?.sabido(item.tipoFila, tmdb) else null
            val deMdblist = if (q.mdblist) d.webs?.sabidas(item.id, imdbId, tipo) else null
            return LoSabido(
                ficha, nota?.valor?.takeIf { q.imdb },
                falta = guardada == null && ficha.incompleta(o) ||
                    q.imdb && tmdb != null && (nota == null || q.sola && guardada == null && nota.valor == null && ficha.nota == null) ||
                    q.mdblist && d.webs?.falta(item.id, imdbId, tipo) == true,
                webs = q.juntar(nota?.valor, ficha, deMdblist), premio = nota?.premio, faltaPremio = q.premio && tmdb != null && nota == null,
            )
        }

        /** Lo mismo, pidiendo lo que falte: primero lo de TMDB, que trae el id de IMDb, y después la nota. */
        suspend fun pedir(item: TituloCartel, o: OpcionesCarteles, d: DatosCarteles): LoSabido = coroutineScope {
            val tipo = item.tipo
            val fichas = d.fichas
            val q = Quiere(o, d.conClave())
            val mia = item.ficha ?: FichaCartel()
            val pidiendo = if (mia.incompleta(o)) async { fichas?.ficha(item.id, item.imdbId, tipo, fechas = o.conFechas) } else null
            // MDBList entiende los dos ids: si el título trae alguno, no espera a la ficha.
            val webs = d.webs?.takeIf { q.mdblist }
            val conSuId = webs?.entiende(item.id, item.imdbId ?: mia.imdbId, tipo) == true
            val pronto = if (conSuId) async { webs?.notas(item.id, item.imdbId ?: mia.imdbId, tipo) } else null
            val tmdb = item.tmdb
            val pidiendoNota = if (q.cinemeta && tmdb != null) async { d.notas?.saber(item.tipoFila, tmdb) } else null
            // Sin ficha que pedir vale la guardada.
            val ficha = pidiendo?.await() ?: fichas?.sabida(item.id, item.imdbId, tipo)
            val sabido = pidiendoNota?.await()
            val nota = sabido?.valor?.takeIf { q.imdb }
            var junta = mia.mas(ficha)
            if (q.sola && nota == null && junta.nota == null && ficha == null && pidiendo == null) {
                junta = junta.mas(fichas?.ficha(item.id, item.imdbId, tipo))
            }
            val deMdblist = if (conSuId) pronto?.await() else webs?.notas(item.id, junta.imdbId, tipo)
            LoSabido(junta, nota, falta = false, fallo = pidiendo != null && ficha == null, webs = q.juntar(nota, junta, deMdblist), premio = sabido?.premio)
        }
    }
}
