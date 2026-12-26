package app.balootv.escritorio.ui.cabecera

import app.balootv.cerebro.cabecera.ImagenesDeLogo
import app.balootv.cerebro.cabecera.SucesoLogo
import app.balootv.cerebro.cabecera.LogoSabido
import app.balootv.escritorio.modelo.Tarjeta

/** El logotipo de un título, dirección e imagen: lo usan la cabecera ([SeguimientoTitulo]) y la precarga. Como en la app de Android TV. */
class BuscadorLogo(private val logos: LogosDeTitulo, private val imagenes: ImagenesDeLogo) {
    /** Lo que se sabe ya, sin pedir nada. El que trae el propio título manda. Uno que no se leería es como no tenerlo. */
    fun sabido(item: Tarjeta): LogoSabido =
        (item.logo?.takeIf { it.isNotBlank() }?.let { LogoSabido.Con(it) } ?: logos.sabido(item))
            .let { if (it is LogoSabido.Con && imagenes.ilegible(it.url)) LogoSabido.Sin else it }

    fun enMemoria(logo: LogoSabido): Boolean = logo is LogoSabido.Con && imagenes.enMemoria(logo.url)

    /** Si no hay nada que traer: la imagen está en memoria o se sabe que no tiene logotipo. */
    fun listo(item: Tarjeta): Boolean = sabido(item).let { it == LogoSabido.Sin || enMemoria(it) }

    /** Vuelve a traer una imagen que la memoria ha soltado. Falso si no se puede o no cabe en ella. */
    suspend fun recuperar(url: String): Boolean = imagenes.cargar(url) && imagenes.enMemoria(url)

    /** Busca la dirección si falta y trae la imagen a la memoria. */
    suspend fun traer(item: Tarjeta): SucesoLogo {
        val logo = sabido(item).takeIf { it != LogoSabido.NoSeSabe } ?: logos.de(item)
        return when (logo) {
            is LogoSabido.Con -> when {
                !enMemoria(logo) && !imagenes.cargar(logo.url) -> SucesoLogo.Fallo
                imagenes.ilegible(logo.url) -> SucesoLogo.SinLogo
                else -> SucesoLogo.ImagenLista(logo.url)
            }
            LogoSabido.Sin -> SucesoLogo.SinLogo
            LogoSabido.NoSeSabe -> SucesoLogo.Fallo
        }
    }
}
