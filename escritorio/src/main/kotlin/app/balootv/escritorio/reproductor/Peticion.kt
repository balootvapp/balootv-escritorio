package app.balootv.escritorio.reproductor

import app.balootv.cerebro.textos.Frases
import app.balootv.cerebro.Busqueda
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.fuentes.Peticion
import app.balootv.cerebro.fuentes.TitulosTmdb
import app.balootv.cerebro.reproduccion.EnlaceElegido
import app.balootv.cerebro.reproduccion.EnlacesElegidos
import kotlinx.serialization.Serializable

/** Un episodio, para pasar al siguiente sin volver a la ficha. */
@Serializable
data class EpisodioReproducible(val temporada: Int, val episodio: Int, val titulo: String? = null)

/**
 * Lo que hay que reproducir, tal y como lo pide una pantalla (copia de la del móvil sin descargas). Sin [urlAddon], el
 * reproductor busca la fuente solo con el motor de `:cerebro`; con él, reproduce ese enlace (el de «Cambiar enlace»).
 */
@Serializable
data class PeticionReproduccion(
    val tmdbId: Int,
    val imdb: String,
    val serie: Boolean,
    val titulo: String,
    val tituloEs: String? = null,
    val tituloMx: String? = null,
    val tituloOriginal: String? = null,
    val anio: Int? = null,
    val duracionMin: Int? = null,
    val anime: Boolean = false,
    val episodio: EpisodioReproducible? = null,
    val siguiente: EpisodioReproducible? = null,
    val fondo: String? = null,
    /** El logo del título (TMDB, w500), para la pantalla de carga como la de la tele; sin él, su nombre. */
    val logo: String? = null,
    /** Dónde empezar, en ms; null: lo que diga el punto guardado. */
    val posicionMs: Long? = null,
    val urlAddon: String? = null,
    /** El texto del enlace elegido: decide el idioma de las pistas sin etiqueta. */
    val textoFuente: String? = null,
    val bingeGroup: String? = null,
    /**
     * El grupo de publicación de la fuente con la que se vio el episodio anterior, cuando se pasó de uno a otro en el
     * reproductor; con él, «Cambiar enlace» puede decir «La misma del capítulo anterior». No cambia al elegir otra fuente.
     */
    val grupoAnterior: String? = null,
    /**
     * [urlAddon] no se acaba de elegir. Es el que la persona eligió otra vez y se recuerda ([EnlacesElegidos]): si no abre, se olvida y
     * se busca como siempre.
     */
    val recordado: Boolean = false,
) {
    /** [grupoAnterior] solo en series: una película no tiene capítulo anterior. */
    val grupoDelAnterior: String?
        get() = grupoAnterior.takeIf { serie }

    /** Una por película o por episodio: el punto guardado va por ella. */
    val clave: String
        get() = if (serie) "$tmdbId:serie:${episodio?.temporada}:${episodio?.episodio}" else "$tmdbId:peli"

    /** «T1 · E2 · Título» o nada si es película. */
    val subtitulo: String?
        get() = episodio?.let(::enUnaLinea)

    /** Lo mismo del episodio que va después, para «¿Sigues viendo?». */
    val subtituloSiguiente: String?
        get() = siguiente?.let(::enUnaLinea)

    private fun enUnaLinea(e: EpisodioReproducible) =
        listOfNotNull(Frases.formatos.codigoEpisodio(e.temporada, e.episodio), e.titulo).joinToString(" · ")

    fun busqueda() = Busqueda(
        imdb,
        Peticion(
            TitulosTmdb(es = tituloEs ?: titulo, mx = tituloMx, original = tituloOriginal),
            anio, episodio?.temporada, episodio?.episodio, duracionMin, anime,
        ),
    )

    /**
     * La del episodio [e] de la misma serie: sin enlace, y desde donde se dejó si está a medias; el de después lo dice [despues]. [grupo]: el de la
     * fuente con la que se vio este, para seguir con la misma publicación.
     */
    fun paraEpisodio(e: EpisodioReproducible, despues: EpisodioReproducible?, grupo: String? = null) = copy(
        episodio = e, siguiente = despues, posicionMs = null, urlAddon = null, textoFuente = null,
        bingeGroup = grupo, grupoAnterior = grupo, recordado = false,
    )

    /** El enlace con el que se pide, si se acaba de elegir a mano. */
    val elegidoAMano: EnlaceElegido?
        get() = urlAddon?.takeIf { !recordado }?.let { EnlaceElegido(it, textoFuente, bingeGroup) }

    /** Con el enlace que se eligió a mano la otra vez para esto mismo, si esta petición no trae ya con qué verse. */
    fun conElegido(elegidos: EnlacesElegidos?, contenido: IdiomaContenido): PeticionReproduccion {
        val e = elegidos?.takeIf { urlAddon == null }?.de(clave, contenido) ?: return this
        return copy(urlAddon = e.url, textoFuente = e.texto, bingeGroup = e.grupo ?: bingeGroup, recordado = true)
    }

    /** Sin el enlace recordado, para que decida la app. */
    fun sinElRecordado() = if (recordado) copy(urlAddon = null, textoFuente = null, recordado = false) else this
}

/** Lo que se cuenta de lo que se ve, para retomar y para Trakt. [progreso] en %. */
interface Seguimiento {
    suspend fun progresoGuardado(p: PeticionReproduccion): Double?
    suspend fun empezar(p: PeticionReproduccion, progreso: Double)
    suspend fun pausar(p: PeticionReproduccion, progreso: Double)
    /** Al salir o al acabar: guarda el punto o, si pasó del umbral, lo da por visto. */
    suspend fun parar(p: PeticionReproduccion, progreso: Double)
}

/**
 * Lo que la pantalla de carga y los controles enseñan del título, puesto antes de buscar: el nombre de los episodios en
 * castellano (venga de donde venga la petición: la ficha, su lista de episodios, Seguir viendo o «Siguiente», que
 * traen el de Cinemeta, en inglés) y el logo si no lo trae.
 */
fun interface CompletarPeticion {
    suspend fun completar(p: PeticionReproduccion): PeticionReproduccion
}

/** El episodio que va después de uno, para la cuenta atrás. */
fun interface BuscadorSiguiente {
    suspend fun despues(p: PeticionReproduccion, e: EpisodioReproducible): EpisodioReproducible?
}

/** Lo que TMDB añade a la búsqueda de fuentes (título en inglés, homónimos, si ya salió en casa). [contenido]: el idioma en que se va a buscar. */
fun interface DatosFuentes {
    suspend fun busqueda(p: PeticionReproduccion, contenido: IdiomaContenido): Busqueda
}
