package app.balootv.escritorio.ui.cabecera

import app.balootv.cerebro.cabecera.LogoSabido
import app.balootv.escritorio.modelo.Tarjeta

/* La cabecera con el logotipo directo, como en la app de Android TV con el modelo de títulos de Windows. La regla, en `:cerebro` (`cabecera`). */

/** De dónde sale la dirección del logotipo de un título que no la trae. */
interface LogosDeTitulo {
    /** Lo que ya está en memoria, sin esperar. */
    fun sabido(t: Tarjeta): LogoSabido

    /** Lo mismo, pidiéndolo si falta. [LogoSabido.NoSeSabe] si no se ha podido (sin red). */
    suspend fun de(t: Tarjeta): LogoSabido
}

/** Un título, sin confundir una película con la serie que tiene su mismo número en TMDB. */
internal val Tarjeta.claveTitulo: String get() = "${if (serie) "series" else "movie"}:$id"
