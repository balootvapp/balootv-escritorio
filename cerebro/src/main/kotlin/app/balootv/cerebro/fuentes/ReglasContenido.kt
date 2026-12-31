package app.balootv.cerebro.fuentes

import app.balootv.cerebro.idioma.IdiomaAplicacion
import app.balootv.cerebro.idioma.IdiomaContenido

/** Qué se hace con un enlace según el idioma en que se quiere ver el contenido. */
enum class Veredicto {
    /** Se elige solo y va en la lista principal. */
    BUENO,

    /** No es lo pedido, pero sirve si el usuario lo pide. Nunca se elige solo. */
    RESERVA,

    /** No se sabe: va plegado, en «En duda», y nunca se elige solo. */
    EN_DUDA,

    /** No sale. */
    FUERA,
}

/**
 * Lo que dice un enlace según el idioma del contenido: el motor pregunta aquí en vez de dar por hecho el castellano. Se piden con
 * [Preferencias.reglas].
 */
interface ReglasContenido {

    /**
     * Qué se hace con un enlace del que se sabe el [idioma]. Null con los de anime ([Idioma.JAPONES] y
     * [Idioma.JAPONES_CASTELLANO]), que van por su propio camino y no compiten por el idioma.
     */
    fun veredicto(idioma: Idioma): Veredicto?

    /** El idioma con el que cuenta un enlace que ya se comprobó al reproducirlo. */
    val confirmado: Idioma

    /** El filtro rápido, antes del análisis entero: false si el nombre no puede acabar en nada que valga. */
    fun puedeValer(c: Candidato): Boolean

    /** [puedeValer] para lo pedido, contando también con lo que digan del idioma sus [titulos]. */
    fun filtro(titulos: TitulosTmdb): (Candidato) -> Boolean = ::puedeValer

    /**
     * Si varias fuentes traen el mismo fichero, vale para todas lo que diga la que decide antes en [TablaIdioma]. Si no, cada
     * enlace se queda con lo que dice el suyo.
     */
    val juntaFuentes: Boolean

    /** Si suman puntos los orígenes de confianza ([Preferencias.origenesConfianza]), que son de publicaciones de España. */
    val cuentaOrigenes: Boolean

    /** Qué audio trae un enlace de anime. */
    fun audioAnime(c: Candidato): AudioAnime

    /** Si un enlace de anime trae el doblaje pedido. Ante la duda, no. */
    fun traeDoblajeAnime(c: Candidato): Boolean

    /** El idioma de un anime que solo trae doblaje, por su nombre. Solo el [confirmado] puede sonar solo. */
    fun idiomaDoblajeAnime(c: Candidato, titulos: TitulosTmdb): Idioma

    /** Los subtítulos que valen y trae dentro un enlace de anime: 0 si no los dice y, entre los que valen, más si convienen más. */
    fun puestoSubtitulosAnime(c: Candidato): Int

    companion object {
        fun de(contenido: IdiomaContenido, aplicacion: IdiomaAplicacion): ReglasContenido = when (contenido) {
            IdiomaContenido.CASTELLANO -> ReglasCastellano
            IdiomaContenido.LATINO -> ReglasLatino
            IdiomaContenido.VERSION_ORIGINAL -> ReglasOriginal(aplicacion)
        }
    }
}

internal object ReglasCastellano : ReglasContenido {

    override fun veredicto(idioma: Idioma): Veredicto? = when (idioma) {
        Idioma.CASTELLANO_SEGURO, Idioma.CASTELLANO_PROBABLE -> Veredicto.BUENO
        Idioma.DUDOSO -> Veredicto.EN_DUDA
        Idioma.LATINO, Idioma.SIN_ESPANOL -> Veredicto.FUERA
        Idioma.JAPONES, Idioma.JAPONES_CASTELLANO -> null
    }

    override val confirmado: Idioma get() = Idioma.CASTELLANO_SEGURO

    override fun puedeValer(c: Candidato): Boolean = ClasificadorIdioma.puedeSerEspanol(c)

    override val juntaFuentes: Boolean get() = false

    override val cuentaOrigenes: Boolean get() = true

    override fun audioAnime(c: Candidato): AudioAnime = ClasificadorAnime.audio(c, IdiomaContenido.CASTELLANO)

    override fun traeDoblajeAnime(c: Candidato): Boolean = ClasificadorIdioma.audioCastellanoExplicito(c)

    override fun idiomaDoblajeAnime(c: Candidato, titulos: TitulosTmdb): Idioma =
        ClasificadorIdioma.clasificar(c, titulos, IdiomaContenido.CASTELLANO)

    override fun puestoSubtitulosAnime(c: Candidato): Int = if (ClasificadorAnime.subtitulosEspanol(c, IdiomaContenido.CASTELLANO)) 1 else 0
}

/** En latino, lo castellano es la reserva: nunca suena solo, pero se ofrece. */
internal object ReglasLatino : ReglasContenido {

    override fun veredicto(idioma: Idioma): Veredicto? = when (idioma) {
        Idioma.LATINO -> Veredicto.BUENO
        Idioma.CASTELLANO_SEGURO, Idioma.CASTELLANO_PROBABLE -> Veredicto.RESERVA
        Idioma.DUDOSO -> Veredicto.EN_DUDA
        Idioma.SIN_ESPANOL -> Veredicto.FUERA
        Idioma.JAPONES, Idioma.JAPONES_CASTELLANO -> null
    }

    override val confirmado: Idioma get() = Idioma.LATINO

    override fun puedeValer(c: Candidato): Boolean = ClasificadorIdioma.puedeSerLatino(c)

    /** El título de México basta para quedar en duda, aunque el nombre no diga nada más. */
    override fun filtro(titulos: TitulosTmdb): (Candidato) -> Boolean {
        val deMexico = ClasificadorIdioma.titulosDistintos(titulos).second ?: return ::puedeValer
        // Casi todos los enlaces llegan hasta aquí y el nombre solo se parte en palabras si está la más larga del título.
        val masLarga = deMexico.split(' ').maxBy { it.length }
        return { c -> puedeValer(c) || (masLarga in c.normalizado && ClasificadorIdioma.contiene(comoPalabras(c.texto), deMexico)) }
    }

    override val juntaFuentes: Boolean get() = true

    override val cuentaOrigenes: Boolean get() = false

    override fun audioAnime(c: Candidato): AudioAnime = AnimeLatino.audio(c)

    override fun traeDoblajeAnime(c: Candidato): Boolean = AnimeLatino.doblaje(c)

    override fun idiomaDoblajeAnime(c: Candidato, titulos: TitulosTmdb): Idioma = AnimeLatino.idioma(c, titulos)

    override fun puestoSubtitulosAnime(c: Candidato): Int = AnimeLatino.subtitulos(c)
}

/**
 * La versión original. El nombre de cada [Idioma] solo lleva aquí el veredicto (ver [TablaIdioma]). Los subtítulos son los del
 * idioma de la [aplicacion], y el anime va siempre en japonés.
 */
internal class ReglasOriginal(private val aplicacion: IdiomaAplicacion) : ReglasContenido {

    override fun veredicto(idioma: Idioma): Veredicto? = when (idioma) {
        Idioma.SIN_ESPANOL -> Veredicto.BUENO
        Idioma.CASTELLANO_SEGURO, Idioma.CASTELLANO_PROBABLE -> Veredicto.RESERVA
        Idioma.DUDOSO -> Veredicto.EN_DUDA
        Idioma.LATINO -> Veredicto.FUERA
        Idioma.JAPONES, Idioma.JAPONES_CASTELLANO -> null
    }

    override val confirmado: Idioma get() = Idioma.SIN_ESPANOL

    /** Un nombre que no dice nada también vale. */
    override fun puedeValer(c: Candidato): Boolean = true

    override val juntaFuentes: Boolean get() = true

    override val cuentaOrigenes: Boolean get() = false

    override fun audioAnime(c: Candidato): AudioAnime = AnimeOriginal.audio(c)

    override fun traeDoblajeAnime(c: Candidato): Boolean = false

    /** El doblaje es la reserva, se diga en el idioma que se diga. */
    override fun idiomaDoblajeAnime(c: Candidato, titulos: TitulosTmdb): Idioma = Idioma.CASTELLANO_SEGURO

    override fun puestoSubtitulosAnime(c: Candidato): Int = when (aplicacion) {
        IdiomaAplicacion.CASTELLANO -> if (ClasificadorAnime.subtitulosEspanol(c, IdiomaContenido.VERSION_ORIGINAL)) 1 else 0
        IdiomaAplicacion.LATINO -> AnimeLatino.subtitulos(c)
        IdiomaAplicacion.INGLES -> AnimeOriginal.subtitulosIngleses(c)
    }
}
