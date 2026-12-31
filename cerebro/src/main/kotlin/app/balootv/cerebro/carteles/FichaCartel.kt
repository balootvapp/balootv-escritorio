package app.balootv.cerebro.carteles

import app.balootv.cerebro.idioma.CamposTmdb
import app.balootv.cerebro.idioma.ImagenConLetras
import app.balootv.cerebro.idioma.RegionContenido
import app.balootv.cerebro.idioma.ReglaEspana
import app.balootv.cerebro.nota.WebNota
import app.balootv.cerebro.textos.Frases
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.io.Reader

/**
 * Lo que un cartel puede necesitar además de su imagen de siempre. Lo que ya trae la lista (el catálogo, el Inicio)
 * viene puesto en [TituloCartel.ficha]; lo que falta lo busca [FichasCarteles], una sola petición por título.
 * Como en la app de Android TV.
 * [limpio]: el cartel sin letras. [logo]: el logotipo del título. Las dos, rutas de TMDB («/abc.jpg») o direcciones enteras.
 * [conImagenes]: si ya se ha mirado si tiene cartel sin letras y logotipo (null es entonces «no tiene»).
 * [nota]: la de TMDB, para cuando no hay de IMDb.
 * [conFechas]: si ya se han mirado las de abajo, que solo hacen falta para las novedades y lo que está por salir ([ReglaEtiquetas]).
 * [entera]: false si TMDB no ha contestado a algo que hacía falta. Se enseña, pero no se guarda.
 */
data class FichaCartel(
    val genero: String? = null,
    val ano: String? = null,
    val nota: Float? = null,
    val limpio: String? = null,
    val logo: String? = null,
    val conImagenes: Boolean = false,
    val imdbId: String? = null,
    /** El estreno («2026-12-23»): en cines el de una película, y el primer episodio de una serie. */
    val estreno: String? = null,
    /** Desde cuándo se puede ver en casa: lo primero que salga en digital, en disco o en la televisión, en cualquier país. */
    val enCasa: String? = null,
    /** El estreno de sus últimas temporadas, sin la primera. */
    val temporadas: List<String> = emptyList(),
    val conFechas: Boolean = false,
    val entera: Boolean = true,
) {
    /** Esta con lo que le falta tomado de [otra]. */
    fun mas(otra: FichaCartel?): FichaCartel = if (otra == null) this else FichaCartel(
        genero = genero ?: otra.genero,
        ano = ano ?: otra.ano,
        nota = nota ?: otra.nota,
        limpio = if (conImagenes) limpio else otra.limpio,
        logo = if (conImagenes) logo else otra.logo,
        conImagenes = conImagenes || otra.conImagenes,
        imdbId = imdbId ?: otra.imdbId,
        estreno = if (conFechas) estreno else otra.estreno,
        enCasa = if (conFechas) enCasa else otra.enCasa,
        temporadas = if (conFechas) temporadas else otra.temporadas,
        conFechas = conFechas || otra.conFechas,
    )

    /**
     * Si con [o] hay que preguntar a TMDB por este título. La nota que hace de reserva de la de IMDb va aparte; la de «Tus
     * webs» sí cuenta.
     */
    fun incompleta(o: OpcionesCarteles): Boolean =
        (o.arte == ArteCartel.LOGOTIPO && !conImagenes) ||
            (o.aspecto.genero != GeneroEnCartel.NO && genero == null) ||
            (o.aspecto.ano && ano == null) ||
            (o.aspecto.nota.conWebs && WebNota.TMDB in o.webs && nota == null) ||
            (o.conFechas && !conFechas)
}

/** El género que se escribe en un cartel, el primero de TMDB. Se guarda en castellano ([GenerosTmdb]) y se escribe en el idioma de la app. */
object GenerosCartel {
    fun deIds(ids: List<Int>): String? = GenerosTmdb.deIds(ids)

    /** El primero de [nombres] que se conoce, venga en castellano (TMDB) o en inglés (TMDB o Trakt). */
    fun deNombres(nombres: List<String>): String? = GenerosTmdb.deNombres(nombres)

    fun texto(genero: String?, como: GeneroEnCartel): String? = when (como) {
        GeneroEnCartel.NO -> null
        GeneroEnCartel.ENTERO -> genero?.let(Frases.generos::de)
        GeneroEnCartel.ABREVIADO -> genero?.let(Frases.generos::abreviado)
    }
}

/** Qué se elige de la respuesta de TMDB (`movie|tv/{id}?append_to_response=images,external_ids`, y `release_dates` en las películas). */
object LectorFichaCartel {
    private class Imagen(val ruta: String, val idioma: String?, val region: String?, val nota: Double, val votos: Int)

    /**
     * La [ficha] y, si su logotipo es el de España, lo que hace falta para saber si vale ([ReglaEspana]): cómo se llama aquí y el
     * logotipo que iría en su lugar. [mirar]: si hay que preguntar cómo se llama allí.
     */
    class Leida(val ficha: FichaCartel, val mirar: Boolean, private val campos: CamposTmdb, private val otroLogo: String?) {
        /** La ficha sabiendo cómo se llama en España. */
        fun sabiendo(enEspana: String?): FichaCartel = if (ReglaEspana.otroNombre(campos, enEspana)) ficha.copy(logo = otroLogo) else ficha
    }

    fun leer(entrada: Reader, region: RegionContenido): Leida? = leer(entrada.readText(), region)

    fun de(entrada: Reader): FichaCartel? = de(entrada.readText())

    /** La del castellano, que no necesita saber nada más. Null si no se entiende. */
    fun de(texto: String): FichaCartel? = leer(texto, RegionContenido.CASTELLANO)?.ficha

    /** Null si no se entiende. */
    fun leer(texto: String, region: RegionContenido): Leida? {
        val o = objetoJson(texto) ?: return null
        val ids = o.lista("genres").orEmpty().mapNotNull { (it as? JsonObject)?.entero("id")?.toInt() }
        // Una serie se ve en casa desde el primer día.
        val deSerie = o.texto("first_air_date")?.takeIf { it.length == 10 }
        val estreno = deSerie ?: o.texto("release_date")?.takeIf { it.length == 10 }
        var enCasa: String? = deSerie
        o.objeto("release_dates")?.lista("results").orEmpty().forEach { pais ->
            (pais as? JsonObject)?.lista("release_dates").orEmpty().forEach { e ->
                val d = e as? JsonObject ?: return@forEach
                val dia = d.texto("release_date")?.take(10) ?: return@forEach
                if ((d.entero("type")?.toInt() ?: 0) in EN_CASA && enCasa.let { it == null || dia < it }) enCasa = dia
            }
        }
        val temporadas = o.lista("seasons").orEmpty().mapNotNull { e ->
            val s = e as? JsonObject ?: return@mapNotNull null
            s.texto("air_date")?.takeIf { (s.entero("season_number") ?: 0) > 1 }
        }
        val imdb = (o.objeto("external_ids")?.texto("imdb_id") ?: o.texto("imdb_id"))?.takeIf { it.startsWith("tt") }
            ?: o.texto("imdb_id")?.takeIf { it.startsWith("tt") }
        val imagenes = o.objeto("images")
        val logos = imagenes(imagenes?.lista("logos")).filter { it.idioma == null || it.idioma == "es" || it.idioma == "en" }
            .map { ImagenConLetras(it.ruta, it.idioma, it.region) }
        val campos = CamposTmdb(
            o.texto("title") ?: o.texto("name"), o.texto("original_title") ?: o.texto("original_name"), o.texto("original_language"),
            o.texto("overview"), o.texto("poster_path"),
        )
        val ficha = FichaCartel(
            GenerosCartel.deIds(ids), estreno?.take(4), o.decimal("vote_average")?.toFloat()?.takeIf { it > 0f },
            limpio(imagenes(imagenes?.lista("posters"))), ReglaEspana.mejor(logos, region, otroNombre = false), conImagenes = true, imdbId = imdb,
            estreno, enCasa, temporadas.sorted().takeLast(3), conFechas = true,
        )
        return Leida(ficha, ReglaEspana.hayQueMirar(campos, logos, null, emptyList(), region), campos, ReglaEspana.mejor(logos, region, otroNombre = true))
    }

    /** Los tipos de estreno de TMDB que se ven en casa: digital, disco y televisión. */
    private val EN_CASA = setOf(4, 5, 6)

    /** El cartel sin letras mejor votado. */
    private fun limpio(l: List<Imagen>): String? =
        l.filter { it.idioma == null }.maxWithOrNull(compareBy<Imagen>({ it.nota }, { it.votos }))?.ruta

    private fun imagenes(l: JsonArray?): List<Imagen> = l.orEmpty().mapNotNull { e ->
        val i = e as? JsonObject ?: return@mapNotNull null
        Imagen(i.texto("file_path") ?: return@mapNotNull null, i.texto("iso_639_1"), i.texto("iso_3166_1"), i.decimal("vote_average") ?: 0.0, i.entero("vote_count")?.toInt() ?: 0)
    }
}
