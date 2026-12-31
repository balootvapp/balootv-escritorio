package app.balootv.cerebro.idioma

import java.text.Normalizer
import java.util.Locale

/** Un logotipo o un cartel de TMDB: su [ruta] y de qué idioma y país es lo que lleva escrito. */
data class ImagenConLetras(val ruta: String?, val idioma: String?, val region: String?)

/**
 * Qué se hace con las imágenes de España cuando el contenido se ve en latino y no hay de México. Si el título se llama igual en los dos
 * sitios, valen. Si no, dirían otro nombre («Vengadores» en vez de «Avengers») y van la original o la inglesa. En castellano no
 * cambia nada, porque ninguna imagen está apartada ([RegionContenido.apartada]). Es la misma regla que en Android TV.
 */
object ReglaEspana {

    /**
     * Si en España se llama de otra manera. [aqui]: lo que TMDB dice en el idioma de la región. [enEspana]: su título allí, que TMDB deja
     * vacío si es el original. Sin nombre mexicano se enseña el de España, así que su imagen dice lo mismo. Una obra en español que en España
     * lleva su título original tampoco cuenta como otro nombre, porque su imagen es la original.
     */
    fun otroNombre(aqui: CamposTmdb, enEspana: String?): Boolean {
        if (ReglaFalta.titulo(aqui)) return false
        val alli = enEspana?.takeIf { it.isNotBlank() } ?: aqui.tituloOriginal ?: return false
        if (aqui.idiomaOriginal == "es" && igualado(alli) == igualado(aqui.tituloOriginal.orEmpty())) return false
        return igualado(aqui.titulo.orEmpty()) != igualado(alli)
    }

    /**
     * Si hace falta saber cómo se llama en España. Solo cuando el logotipo o el cartel que tocan son los de allí, que es en uno de cada
     * cuatro títulos. Así no se pide para los demás.
     */
    fun hayQueMirar(aqui: CamposTmdb, logos: List<ImagenConLetras>, cartel: String?, carteles: List<ImagenConLetras>, region: RegionContenido): Boolean {
        if (region.vueltas.isEmpty() || ReglaFalta.titulo(aqui)) return false
        val logo = logos.minByOrNull { region.ordenImagen(it.idioma, it.region) }
        return logo != null && region.apartada(logo.idioma, logo.region) || deEspana(cartel, carteles, region)
    }

    private fun deEspana(cartel: String?, carteles: List<ImagenConLetras>, region: RegionContenido) =
        carteles.any { it.ruta == cartel && region.apartada(it.idioma, it.region) }

    /** Solo letras y números, en minúsculas y sin tildes. */
    private fun igualado(titulo: String): String =
        Normalizer.normalize(titulo, Normalizer.Form.NFD).filter(Char::isLetterOrDigit).lowercase(Locale.ROOT)

    /** La mejor de [imagenes] para [region]. Con [otroNombre] las de España no cuentan, aunque no quede ninguna. */
    fun mejor(imagenes: List<ImagenConLetras>, region: RegionContenido, otroNombre: Boolean): String? =
        imagenes.filterNot { otroNombre && region.apartada(it.idioma, it.region) }.minByOrNull { region.ordenImagen(it.idioma, it.region) }?.ruta

    /**
     * El cartel que va en vez de [actual], que es el que da TMDB. El mismo si no es de España, si allí se llama igual o si no hay otro en
     * español ni en inglés. [carteles] van del mejor votado al peor, como los da TMDB.
     */
    fun cartel(actual: String?, carteles: List<ImagenConLetras>, region: RegionContenido, otroNombre: Boolean): String? {
        if (!otroNombre || !deEspana(actual, carteles, region)) return actual
        return mejor(carteles.filter { it.idioma == "es" || it.idioma == "en" }, region, otroNombre = true) ?: actual
    }
}
