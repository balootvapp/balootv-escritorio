package app.balootv.cerebro.textos

import app.balootv.cerebro.fuentes.AudioDelAnime
import app.balootv.cerebro.fuentes.Motivo

/**
 * Las frases que dependen de los dos ajustes, el idioma de la aplicación (en qué se escriben) y cómo se quiere ver el contenido (qué
 * idioma dicen que se busca, se encuentra o falta). Estas son las de ver en castellano, escritas en castellano. Son solo para
 * enseñar y nadie decide leyéndolas. El nombre del idioma de una pista o de un enlace concreto está en [FrasesPistas].
 */
open class FrasesContenido {
    /** El idioma en pocas palabras, para «Hay … a 1080p», y lo mismo en el botón de Reproducir, donde hay menos sitio. */
    protected open val nombre: String get() = "castellano"
    protected open val corto: String get() = "Castellano"

    open val noEncontrado: String get() = "No se ha encontrado en castellano"

    /** Solo está el otro español o, en versión original, los doblajes. */
    open val soloElOtro: String get() = "Solo hay versión en latino"
    open val soloElOtroTexto: String get() = "Tus fuentes solo tienen doblaje latino, no castellano de España."
    open val sinAudio: String get() = "Tus fuentes no tienen audio en castellano de España a 1080p o más."

    /** Solo cuando de verdad es un estreno. En una película de 1952 prometería algo que no va a pasar. */
    open val trasElEstreno: String get() = "Suele llegar unas semanas después del estreno."
    open val verEnVersionOriginal: String get() = "Ver en versión original"

    /** Lo de «En duda», detrás de [noEncontrado]. */
    protected open val dudas: String get() = "Los enlaces de «En duda» pueden estar en castellano, en latino o solo subtitulados."
    protected open val sinNadaCorto: String get() = "Sin castellano por ahora"
    protected open val soloElOtroCorto: String get() = "Solo en latino"

    open val sinAudioEnEnlace: String get() = "Este enlace no trae audio en castellano."
    open val otroEspanolSinSalto: String get() = "Este enlace está en español latino y no queda otro en castellano."
    open val sinAudioSinSalto: String get() = "Este enlace no trae audio en castellano y no queda otro seguro."
    open val noEsta: String get() = "No está en castellano"
    open val descartado: String get() = "Descartado por no estar en castellano"

    /** Al final del aviso de que no está, por si lo que falta es una fuente. */
    open val pistaFuentes: String get() = pista("una fuente con castellano")

    open fun verPlegados(n: Int): String = "Ver $n en duda"
    open val ocultarPlegados: String get() = "Ocultar en duda"

    protected open fun pista(falta: String): String = "Si te pasa con muchos títulos, puede que te falte $falta. Se añaden en Ajustes, en Fuentes."
    protected open fun sinPreparar(servicio: String): String =
        "Hay $nombre a 1080p, pero $servicio aún no lo tiene listo. " + tardan(servicio)
    protected fun tardan(servicio: String): String = "Los enlaces de «Aún no está en $servicio» tardan unos minutos en estar disponibles."
    protected open val sinConfirmar: String
        get() = "Hay $nombre, pero el nombre de estos enlaces no confirma que sean este título. Comprueba el título y el año antes de elegir uno."

    /** Por qué no ha empezado solo, para la cabecera de «Cambiar enlace». Null si no hay nada que elegir y se usa [noEncontrado]. */
    open fun porQueNoEmpieza(motivo: Motivo, servicio: String): String? = when (motivo) {
        Motivo.SOLO_DUDOSO -> "$noEncontrado. $dudas"
        Motivo.SOLO_NO_CACHEADO -> sinPreparar(servicio)
        Motivo.SIN_CALIDAD -> "Solo hay $nombre por debajo de 1080p."
        Motivo.SOLO_SIN_CONFIRMAR -> sinConfirmar
        Motivo.AUN_EN_CINES -> "Esta película solo está en cines. Estos enlaces pueden ser de otra película o una grabación."
        Motivo.SIN_CASTELLANO, Motivo.SOLO_LATINO -> null
    }

    /** El porqué en pocas palabras, bajo el botón Reproducir de la ficha. */
    open fun porQueNoEmpiezaCorto(motivo: Motivo, servicio: String): String = when (motivo) {
        Motivo.AUN_EN_CINES -> "Aún en cines"
        Motivo.SOLO_LATINO -> soloElOtroCorto
        Motivo.SIN_CASTELLANO -> sinNadaCorto
        Motivo.SIN_CALIDAD -> "$corto solo por debajo de 1080p"
        Motivo.SOLO_NO_CACHEADO -> "$corto aún sin preparar en $servicio"
        Motivo.SOLO_DUDOSO -> noEncontrado
        Motivo.SOLO_SIN_CONFIRMAR -> "Enlaces sin confirmar"
    }

    /** Por qué no se ha elegido enlace para una descarga, que se elige a mano. */
    open fun porQueNoSeDescarga(motivo: Motivo?, servicio: String): String = when (motivo) {
        Motivo.SOLO_NO_CACHEADO -> "Aún no está en $servicio. Prueba más tarde o elige otro enlace."
        Motivo.SOLO_DUDOSO -> "$sinSeguro. Elige el enlace en «Cambiar enlace»."
        Motivo.SIN_CALIDAD -> "Solo hay $nombre por debajo de 1080p. Elige el enlace en «Cambiar enlace»."
        Motivo.SOLO_SIN_CONFIRMAR -> "Los enlaces no confirman el título. Elige a mano en «Cambiar enlace»."
        Motivo.AUN_EN_CINES -> aunSinSalir
        Motivo.SOLO_LATINO -> "$soloElOtro."
        Motivo.SIN_CASTELLANO, null -> "$sinVersion."
    }
    protected open val aunSinSalir: String get() = "Aún está en cines, no ha salido en casa."
    protected open val sinSeguro: String get() = "No hay $nombre seguro"
    protected open val sinVersion: String get() = "No hay versión en $nombre"

    /** Mientras se elige solo. */
    open val buscandoElMejor: String get() = "Buscando la mejor fuente en $nombre…"

    /** Encima de la lista de enlaces de la ficha. */
    open val reproducirEligeSolo: String get() = "Reproducir elige solo el mejor en $nombre. Aquí puedes empezar con el que quieras."

    /** La ayuda de «Al pulsar Reproducir». */
    open val alPulsar: String get() = "Automático reproduce el mejor enlace en $nombre y, si falla, el siguiente. Preguntar siempre muestra los enlaces para elegir."

    // Lo de Ajustes que nombra ese idioma. «Audio del anime» no se enseña en versión original.
    open fun audioDelAnime(v: AudioDelAnime): String = when (v) {
        AudioDelAnime.JAPONES -> Frases.pistas.japones
        AudioDelAnime.CASTELLANO -> corto
    }
    open fun ayudaAudioDelAnime(v: AudioDelAnime): String = when (v) {
        AudioDelAnime.JAPONES -> animeConSubtitulos
        AudioDelAnime.CASTELLANO -> "Doblado si hay doblaje; si no, en japonés con subtítulos"
    }
    protected open val animeConSubtitulos: String get() = "Con subtítulos en castellano"
    /** Para el resumen de Configuración avanzada. */
    open val cambioAnimeDoblado: String get() = "Anime en castellano"
    open val ordenSubtitulos: String get() = "Se consultan en este orden. Entre dos subtítulos de la misma calidad se elige el de más arriba; el castellano de España y el que coincide con el vídeo van siempre primero."
    /** Los botones que se nombran son los de la lista de enlaces. */
    open val ayudaRestablecerDescartados: String get() = "Vuelve a mostrar los que descartaste con «No es este título» o «No está en castellano». Los descartados automáticamente o en versiones anteriores siguen ocultos."
}

/** Ver el contenido en español latino. */
open class FrasesContenidoLatino : FrasesContenido() {
    override val nombre: String get() = "español latino"
    override val corto: String get() = "Latino"
    override val noEncontrado: String get() = "No se ha encontrado en español latino"
    override val soloElOtro: String get() = "Solo hay versión en castellano"
    override val soloElOtroTexto: String get() = "Tus fuentes solo tienen doblaje en castellano de España, no en español latino."
    override val sinAudio: String get() = "Tus fuentes no tienen audio en español latino a 1080p o más."
    override val dudas: String get() = "Los enlaces de «En duda» pueden estar en latino, en castellano o solo subtitulados."
    override val sinNadaCorto: String get() = "Sin español latino por ahora"
    override val soloElOtroCorto: String get() = "Solo en castellano"
    override val sinAudioEnEnlace: String get() = "Este enlace no trae audio en español latino."
    override val otroEspanolSinSalto: String get() = "Este enlace está en castellano y no queda otro en español latino."
    override val sinAudioSinSalto: String get() = "Este enlace no trae audio en español latino y no queda otro seguro."
    override val noEsta: String get() = "No está en español latino"
    override val descartado: String get() = "Descartado por no estar en español latino"
    override val pistaFuentes: String get() = pista("una fuente con español latino")
    override val animeConSubtitulos: String get() = "Con subtítulos en español"
    override val cambioAnimeDoblado: String get() = "Anime en latino"
    override val ordenSubtitulos: String get() = "Se consultan en este orden. Entre dos subtítulos de la misma calidad se elige el de más arriba; el español latino y el que coincide con el vídeo van siempre primero."
    override val ayudaRestablecerDescartados: String get() = "Vuelve a mostrar los que descartaste con «No es este título» o «No está en español latino». Los descartados automáticamente o en versiones anteriores siguen ocultos."
}

/** Buscando latino en algo que se rodó en español, vale cualquier audio español y no se dice «latino». */
open class FrasesContenidoEspanol : FrasesContenido() {
    override val nombre: String get() = "español"
    override val corto: String get() = "Español"
    override val noEncontrado: String get() = "No se ha encontrado en español"
    override val soloElOtro: String get() = noEncontrado
    override val soloElOtroTexto: String get() = sinAudio
    override val sinAudio: String get() = "Tus fuentes no tienen audio en español a 1080p o más."
    override val dudas: String get() = "Los enlaces de «En duda» pueden estar en otro idioma o solo subtitulados."
    override val sinNadaCorto: String get() = "Sin audio en español por ahora"
    override val soloElOtroCorto: String get() = sinNadaCorto
    override val sinAudioEnEnlace: String get() = "Este enlace no trae audio en español."
    override val otroEspanolSinSalto: String get() = sinAudioSinSalto
    override val sinAudioSinSalto: String get() = "Este enlace no trae audio en español y no queda otro seguro."
    override val noEsta: String get() = "No está en español"
    override val descartado: String get() = "Descartado por no estar en español"
    override val pistaFuentes: String get() = pista("una fuente con español")
}

/** Ver cada título en su versión original. */
open class FrasesContenidoOriginal : FrasesContenido() {
    override val nombre: String get() = "versión original"
    override val corto: String get() = "Versión original"
    override val noEncontrado: String get() = "No se ha encontrado en versión original"
    override val soloElOtro: String get() = "Solo hay versión en otros idiomas"
    override val soloElOtroTexto: String get() = "Tus fuentes solo tienen doblajes, no la versión original."
    override val sinAudio: String get() = "Tus fuentes no tienen la versión original a 1080p o más."
    override val dudas: String get() = "Los enlaces de «En duda» pueden ser un doblaje."
    override val sinNadaCorto: String get() = "Sin versión original por ahora"
    override val soloElOtroCorto: String get() = "Solo en otros idiomas"
    override val sinAudioEnEnlace: String get() = "Este enlace no trae la versión original."
    override val otroEspanolSinSalto: String get() = sinAudioSinSalto
    override val sinAudioSinSalto: String get() = "Este enlace no trae la versión original y no queda otro seguro."
    override val noEsta: String get() = "No está en versión original"
    override val descartado: String get() = "Descartado por no estar en versión original"
    override val pistaFuentes: String get() = pista("una fuente con versión original")
    override fun sinPreparar(servicio: String): String = "Hay versión original a 1080p, pero $servicio aún no la tiene lista. " + tardan(servicio)
    override fun verPlegados(n: Int): String =
        if (n == 1) "Ver 1 enlace más, en duda o en otro idioma" else "Ver $n enlaces más, en duda o en otros idiomas"
    override val ocultarPlegados: String get() = "Ocultar los enlaces en duda o en otros idiomas"
    override val sinSeguro: String get() = "No hay versión original segura"
    override val sinVersion: String get() = "No hay versión original"
    override val ayudaRestablecerDescartados: String get() = "Vuelve a mostrar los que descartaste con «No es este título» o «No está en versión original». Los descartados automáticamente o en versiones anteriores siguen ocultos."
}
