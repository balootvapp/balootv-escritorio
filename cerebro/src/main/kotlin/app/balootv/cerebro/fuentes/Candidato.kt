package app.balootv.cerebro.fuentes

import app.balootv.cerebro.addons.Enlace
import app.balootv.cerebro.servicio.Servicio
import java.text.Normalizer

/** Lo que el motor sabe de un enlace: su texto visible unido, de dónde viene y si está en la caché del servicio. */
data class Candidato(
    val texto: String,
    val addon: String,
    val enCache: Boolean,
    val bytes: Long?,
    val infoHash: String?,
    val bingeGroup: String?,
    val enlace: Enlace?,
    /** El servicio que lo sirve (el de la variante de la fuente que lo trajo); null si ninguno. */
    val servicio: Servicio? = null,
) {
    /** Texto en minúsculas y sin acentos, para buscar marcas. */
    val normalizado: String by lazy { normalizar(texto) }

    /** El fichero que hay detrás, sea cual sea la fuente o el servicio que lo trae: el infohash y su puesto dentro. Null sin infohash. */
    val publicacion: String? by lazy { infoHash?.lowercase()?.let { "$it#${enlace?.fileIdx}" } }

    companion object {
        private val MARCA_CACHE = Regex("""\[(TB|RD|PM|AD)\+]|⚡""")

        fun desde(enlace: Enlace): Candidato {
            val texto = listOfNotNull(enlace.name, enlace.title, enlace.description, enlace.filename)
                .joinToString("\n")
            return Candidato(
                texto = texto,
                addon = enlace.addon,
                enCache = enlace.enCache == true || MARCA_CACHE.containsMatchIn(texto),
                bytes = enlace.videoSize,
                infoHash = enlace.infoHash,
                bingeGroup = enlace.bingeGroup,
                enlace = enlace,
                servicio = enlace.servicio,
            )
        }
    }
}

/** Títulos de TMDB para el clasificador y el validador: España, México, original y el de TMDB en inglés. */
data class TitulosTmdb(
    val es: String? = null,
    val mx: String? = null,
    val original: String? = null,
    val en: String? = null,
    /** El idioma en que se rodó, como lo da TMDB («en», «es», «ja»). Null si no se sabe. */
    val idiomaOriginal: String? = null,
    /**
     * Los idiomas en que se rodó, separados por comas y el principal delante («ca,es»), si no basta con [idiomaOriginal]
     * ([Rodaje]). Solo lo mira la versión original.
     */
    val rodaje: String? = null,
) {
    /** En qué se rodó, para la versión original: uno o varios idiomas separados por comas. Null si no se sabe. */
    val rodada: String? get() = rodaje ?: idiomaOriginal
}

private val MARCAS_DIACRITICAS = Regex("\\p{M}+")
private val NO_ALFANUMERICO = Regex("[^a-z0-9]+")

internal fun normalizar(texto: String): String =
    Normalizer.normalize(texto.lowercase(), Normalizer.Form.NFD).replace(MARCAS_DIACRITICAS, "")

/** Texto normalizado con separadores (., _, -, :, paréntesis…) convertidos en espacios simples, para comparar títulos. */
internal fun comoPalabras(texto: String): String =
    normalizar(texto).replace(NO_ALFANUMERICO, " ").trim()
