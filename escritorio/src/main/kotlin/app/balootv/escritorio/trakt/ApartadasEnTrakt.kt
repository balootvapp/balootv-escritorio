package app.balootv.escritorio.trakt

import app.balootv.cerebro.inicio.CuentaQueAparta
import app.balootv.cerebro.inicio.PaginasOcultas
import app.balootv.cerebro.inicio.RespuestaApartar
import app.balootv.cerebro.inicio.SerieDeCuenta

/**
 * Las series que no se siguen, en Trakt: las que se quitan de su calendario (`users/hidden/calendar`). Con SIMKL, que no
 * tiene nada igual, o sin cuenta, no hay a quién decírselo y se quedan en este PC. Una sesión caducada sigue siendo de su
 * cuenta: no contesta, pero no se olvida nada de ella.
 */
class ApartadasEnTrakt(private val trakt: RepositorioTrakt) : CuentaQueAparta {
    override suspend fun clave(): String? = trakt.usuario?.let { "trakt:$it" }

    override suspend fun seguir(tmdb: Int, seguir: Boolean): RespuestaApartar = trakt.enElCalendario(tmdb, mostrar = seguir)

    override suspend fun apartadas(): List<SerieDeCuenta>? =
        trakt.ocultas(PaginasOcultas.SECCION)?.map { SerieDeCuenta(it.ids?.tmdb, it.ids?.imdb, it.title.orEmpty()) }
}
