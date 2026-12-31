package app.balootv.cerebro.fuentes

import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.textos.Frases

/** Las marcas pequeñas de una fila, solo cuando tocan (regla común, sección 2). */
enum class AvisoFuente {
    SUENA_AHORA,
    PREPARAR,
    DUDOSA,
    /** Lo mismo sin buscar castellano. */
    POR_CONFIRMAR,
    /** Dolby Vision en un aparato que no ha podido con él: la fila va al final de su bloque. */
    DOLBY_VISION;

    val texto: String get() = Frases.fuentes.aviso(this)
}

/**
 * Una fila de la lista de fuentes: [linea1] lo que se ve y se oye («Dolby Vision · Castellano DTS»; la resolución la
 * dice la cabecera del bloque), [linea2] en pequeño el tipo de copia, la fuente que lo trae y el servicio, según
 * [VistaEnlaces] («Remux · Mi fuente · TorBox»), [linea3] el nombre del archivo si se pide, [tamano] a la derecha
 * («61,4 GB») y sus [avisos].
 */
data class FilaFuente(
    val fuente: Puntuado,
    val linea1: String,
    val linea2: String?,
    val tamano: String?,
    val avisos: List<AvisoFuente>,
    /** El nombre del archivo, en una tercera línea cortada, si lo pide [VistaEnlaces.fichero]. */
    val linea3: String? = null,
) {
    val sonando: Boolean get() = AvisoFuente.SUENA_AHORA in avisos

    /** Para las listas de Compose: la dirección del enlace o, si no trae, su texto. */
    val clave: String get() = fuente.candidato.enlace?.url ?: fuente.candidato.texto
}

/** De qué va un bloque de la lista. */
enum class Cabecera {
    CUATRO_K,
    MIL_OCHENTA,
    MENOS,
    SIN_PREPARAR,
    EN_DUDA,
    /** La reserva buscando latino. */
    CASTELLANO,
    /** La reserva buscando la versión original. */
    OTROS_IDIOMAS,
    VERSION_ORIGINAL;

    val texto: String get() = Frases.fuentes.cabecera(this)
}

/** Por qué la recomendada no es la primera de su bloque (o hay más resolución por encima). */
enum class Razon {
    PESO,
    DOLBY_VISION,
    CUATRO_K,
    SONIDO,
    COPIA,
    /** Solo en Máxima: gana por ser un remux, o por estar menos comprimida que la otra. */
    REMUX,
    COMPRESION,
    GRUPO,
    TITULO;

    val texto: String get() = Frases.fuentes.razon(this)
}

/** Un bloque por resolución («4K», «1080p», «Menos de 1080p») o por lo que diga su [cabecera]. */
data class BloqueFuentes(val cabecera: Cabecera, val filas: List<FilaFuente>) {
    val titulo: String get() = cabecera.texto
}

/**
 * La lista de «Cambiar enlace» (en la ficha y en el reproductor) por grupos: arriba la [recomendada], la que pondría
 * sola la app, y después los [bloques]. Un bloque sin filas no existe. [sinCastellano]: no hay ningún castellano
 * seguro y lo que se enseña es lo demás, por si se quiere probar (regla común, sección 4). [enDuda]: con castellano
 * seguro, lo que está en duda, que va plegado al final tras la fila «Ver N en duda» (null si no hay nada). «Castellano» es aquí el
 * [contenido] que se busca, con sus frases.
 */
data class ListaFuentes(
    val recomendada: FilaFuente?,
    val bloques: List<BloqueFuentes>,
    val sinCastellano: Boolean = false,
    val enDuda: BloqueFuentes? = null,
    val contenido: IdiomaContenido,
    /** Se rodó en español, así que buscando latino vale cualquier audio español y los avisos no dicen «latino». */
    val rodadaEnEspanol: Boolean = false,
) {
    /** Lo que se dice encima de la lista si no está en el idioma que se busca; null si lo está. */
    val aviso: String? get() = if (!sinCastellano) null else
        Frases.fuentes.debajoLoDemas(Frases.contenido(contenido, rodadaEnEspanol).noEncontrado)

    val vacia: Boolean get() = recomendada == null && bloques.isEmpty() && enDuda == null

    /** Todas las de a la vista (sin las plegadas), en el orden en que se pintan. */
    val filas: List<FilaFuente> get() = listOfNotNull(recomendada) + bloques.flatMap { it.filas }

    /** El texto de la fila que pliega y despliega lo que está en duda, o null si no hay nada en duda. */
    fun textoEnDuda(desplegado: Boolean): String? = enDuda?.let {
        val frases = Frases.contenido(contenido, rodadaEnEspanol)
        if (desplegado) frases.ocultarPlegados else frases.verPlegados(it.filas.size)
    }
}

/**
 * Lo que enseña «Cambiar enlace» de una elección: la lista, sin castellano la versión original y, con castellano, lo
 * que está en duda (que [ListasFuentes.de] deja plegado).
 */
val Eleccion.mostrables: List<Puntuado>
    get() = lista + ((this as? Eleccion.SinEleccion)?.vose.orEmpty()) + enDuda

/**
 * Cómo se enseña la lista de fuentes en el móvil, la tablet y Windows (regla común con la tele,
 * secciones 2 y 4). Lógica pura: las dos apps dicen lo mismo y cada una lo dibuja
 * con su diseño. Fuera de la fila quedan el nombre del sitio u origen, el códec de vídeo, las semillas y las siglas
 * sueltas.
 *
 * Con algún castellano seguro o probable solo sale eso: la recomendada, un bloque por resolución con lo que está en caché y al
 * final «Sin preparar». Dentro de cada bloque el orden es fijo y se entiende a la vista: por imagen (Dolby Vision,
 * HDR10+, HDR10, sin HDR) y, a igual imagen, de mayor a menor tamaño. Sin ninguno, dos bloques, «En duda» y «Versión
 * original», con la resolución en cada fila. En anime, el orden de la elección (pesan los subtítulos).
 *
 * Contado para el castellano. En otro idioma, lo bueno, lo que está en duda y la reserva los dice [Puntuado.veredicto]. La reserva sale
 * en su bloque si no hay nada bueno y, si lo hay, no sale, salvo en versión original, donde va plegada detrás de la duda.
 */
object ListasFuentes {

    /** En masculino: es un enlace. */
    val RECOMENDADA: String get() = Frases.fuentes.recomendado
    /** El orden fijo dentro de un bloque: imagen y, a igual imagen, de mayor a menor tamaño. */
    val porImagenYTamano: Comparator<Puntuado> =
        compareBy<Puntuado> { it.calidad.hdr.ordinal }.thenByDescending { it.calidad.bytes ?: 0L }

    private val sinDolbyVisionDelante: Comparator<Puntuado> = compareBy { Exceso.DOLBY_VISION in it.excesos }

    /** Con la resolución delante (los bloques sin cabecera de resolución). */
    private val porResolucionImagenYTamano: Comparator<Puntuado> =
        compareByDescending<Puntuado> { it.calidad.alto ?: 0 }.then(porImagenYTamano)

    /** Antes que nada, lo que más probable es que traiga el idioma ([Puntuado.puestoEnDuda]); en castellano no se distingue. */
    private val deDuda: Comparator<Puntuado> by lazy { compareBy<Puntuado> { it.puestoEnDuda }.then(preparadasPrimeroYPorResolucion) }

    /** Lo de «En duda»: como en la lista principal, primero lo preparado y al final «Sin preparar»; cada grupo, por resolución, imagen y peso. */
    private val preparadasPrimeroYPorResolucion: Comparator<Puntuado> =
        compareBy<Puntuado> { !it.candidato.enCache }.then(porResolucionImagenYTamano)

    /**
     * La lista de una elección del motor. La recomendada es la elegida; sin elección, ninguna. La misma publicación
     * de dos addons sale una vez ([LineasFuente.sinRepetir]). [sonando]: la dirección de la que suena en el
     * reproductor; [audioSonando], el audio de verdad de esa («Castellano AC-3»), que manda sobre el que dice su
     * publicación; [grupoAnterior], el grupo de publicación del capítulo anterior visto (ver [razon]).
     */
    fun de(
        e: Eleccion,
        sonando: String? = null,
        variosServicios: Boolean = false,
        servicioDelAparato: String? = null,
        anime: Boolean = false,
        audioSonando: String? = null,
        grupoAnterior: String? = null,
        vista: VistaEnlaces = VistaEnlacesAparato.actual,
        rodadaEnEspanol: Boolean = false,
    ): ListaFuentes {
        val recomendada = (e as? Eleccion.Elegido)?.mejor?.candidato?.enlace?.url
        return de(
            LineasFuente.sinRepetir(e.mostrables, sonando, recomendada), recomendada, sonando, variosServicios, servicioDelAparato, anime, audioSonando,
            grupoAnterior, vista, rodadaEnEspanol,
        )
    }

    /** Lo mismo desde una lista sin repetidos (la del motor), con la dirección de la [recomendada] (o null). */
    fun de(
        fuentes: List<Puntuado>,
        recomendada: String?,
        sonando: String? = null,
        variosServicios: Boolean = false,
        servicioDelAparato: String? = null,
        anime: Boolean = false,
        audioSonando: String? = null,
        grupoAnterior: String? = null,
        /** Qué más dice cada fila: la fuente, el servicio y el nombre del archivo. */
        vista: VistaEnlaces = VistaEnlacesAparato.actual,
        rodadaEnEspanol: Boolean = false,
    ): ListaFuentes {
        val esUrl = { p: Puntuado, url: String? -> url != null && p.candidato.enlace?.url == url }
        val conAnime = anime || fuentes.any { it.enJapones }
        // «Seguro» aquí es seguro o probable, que van juntos (regla común, sección 4 bis).
        val haySeguro = fuentes.any { it.veredicto == Veredicto.BUENO }
        // Con castellano, solo eso (la que suena se queda siempre, para verla con su «Suena ahora»).
        val mostradas = when {
            conAnime -> fuentes
            haySeguro -> fuentes.filter { it.veredicto == Veredicto.BUENO || esUrl(it, sonando) || esUrl(it, recomendada) }
            else -> fuentes
        }
        // Con la lista vacía (aún buscando, o empezada desde la ficha sin buscar) no hay nada que avisar.
        val sinCastellano = fuentes.isNotEmpty() && !conAnime && !haySeguro
        val arribaP = mostradas.firstOrNull { esUrl(it, recomendada) }
        val razon = arribaP?.takeIf { !conAnime }?.let { razon(it, mostradas, grupoAnterior) }
        // «Sin preparar», «En duda» y «Versión original» no son bloques de una resolución: cada fila dice la suya.
        val sinPreparar = { p: Puntuado -> !p.candidato.enCache && !sinCastellano }
        val enBloque = { p: Puntuado, suena: Boolean ->
            fila(
                p, suena, variosServicios, servicioDelAparato, anime, if (suena) audioSonando else null,
                conResolucion = sinCastellano || sinPreparar(p), enSinPreparar = sinPreparar(p), enDuda = sinCastellano,
                vista = vista,
            )
        }
        val filas = mostradas.map { p ->
            val suena = esUrl(p, sonando)
            p to if (p === arribaP) fila(
                p, suena, variosServicios, servicioDelAparato, anime, if (suena) audioSonando else null,
                conResolucion = true, enDuda = sinCastellano, vista = vista,
            ) else enBloque(p, suena)
        }
        val arriba = filas.firstOrNull { it.first === arribaP }?.let { (p, f) ->
            // «Remux» ya lo dice el tipo de copia de la fila: no se repite.
            p to (if (razon != null && !(razon == Razon.REMUX && p.calidad.tipo == Tipo.REMUX)) f.copy(linea2 = listOfNotNull(f.linea2, razon.texto).joinToString(" · ")) else f)
        }
        // La recomendada lleva su resolución y, si suena, el audio de verdad: para ver si otra fila es la misma
        // publicación de otro sitio, se compara con cómo se vería ella en su bloque.
        val comoArriba = arriba?.let { (p, _) -> igualdad(p, enBloque(p, false)) }
        val resto = sinIguales(filas.filter { it.first !== arribaP && (it.second.sonando || igualdad(it.first, it.second) != comoArriba) })
        val bloques = when {
            conAnime -> {
                val (listas, preparar) = resto.partition { it.first.candidato.enCache }
                porResolucion(listas, null) + listOfNotNull(bloque(Cabecera.SIN_PREPARAR, preparar, null))
            }
            sinCastellano -> listOfNotNull(
                bloque(Cabecera.EN_DUDA, resto.filter { it.first.veredicto == Veredicto.EN_DUDA }, deDuda),
                bloque(Cabecera.CASTELLANO, resto.filter { deReserva(it.first) == Cabecera.CASTELLANO }, preparadasPrimeroYPorResolucion),
                bloque(Cabecera.OTROS_IDIOMAS, resto.filter { deReserva(it.first) == Cabecera.OTROS_IDIOMAS }, preparadasPrimeroYPorResolucion),
                bloque(Cabecera.VERSION_ORIGINAL, resto.filter { it.first.veredicto != Veredicto.EN_DUDA && deReserva(it.first) == null }, porResolucionImagenYTamano),
            )
            else -> {
                val (listas, preparar) = resto.partition { it.first.candidato.enCache }
                porResolucion(listas, porImagenYTamano) + listOfNotNull(bloque(Cabecera.SIN_PREPARAR, preparar, porResolucionImagenYTamano))
            }
        }
        // Con castellano seguro, lo que está en duda va plegado al final, con las mismas filas y el mismo orden que su
        // bloque sin castellano. Nunca la versión original ni el latino. Buscando la versión original, detrás van los demás idiomas.
        fun plegadas(cuales: (Puntuado) -> Boolean) = if (conAnime || !haySeguro) emptyList() else sinIguales(
            fuentes.filter { cuales(it) && it !in mostradas }
                .map { p -> p to fila(p, false, variosServicios, servicioDelAparato, anime, conResolucion = true, enDuda = true, vista = vista) },
        )
        val dudosas = bloque(Cabecera.EN_DUDA, plegadas { it.veredicto == Veredicto.EN_DUDA }, deDuda)
        val otras = bloque(Cabecera.OTROS_IDIOMAS, plegadas { deReserva(it) == Cabecera.OTROS_IDIOMAS }, preparadasPrimeroYPorResolucion)
        val enDuda = if (dudosas != null && otras != null) dudosas.copy(filas = dudosas.filas + otras.filas) else dudosas ?: otras
        // Sin ningún enlace no hay ninguna frase que nombre el idioma, así que da igual cuál se diga.
        val contenido = fuentes.firstOrNull()?.contenido ?: IdiomaContenido.CASTELLANO
        return ListaFuentes(arriba?.second, bloques, sinCastellano, enDuda, contenido, rodadaEnEspanol)
    }

    /**
     * El bloque de un enlace que se ofrece sin ser lo que se busca, o null si no lo es. Buscando la versión original, lo que se sabe
     * que no la trae es también un enlace en otro idioma.
     */
    private fun deReserva(p: Puntuado): Cabecera? = when {
        p.contenido == IdiomaContenido.VERSION_ORIGINAL ->
            Cabecera.OTROS_IDIOMAS.takeIf { p.veredicto == Veredicto.RESERVA || p.veredicto == Veredicto.FUERA }
        p.veredicto == Veredicto.RESERVA -> Cabecera.CASTELLANO
        else -> null
    }

    private val Puntuado.enJapones: Boolean get() = idioma == Idioma.JAPONES || idioma == Idioma.JAPONES_CASTELLANO

    private fun porResolucion(filas: List<Pair<Puntuado, FilaFuente>>, orden: Comparator<Puntuado>?): List<BloqueFuentes> =
        listOf(Cabecera.CUATRO_K, Cabecera.MIL_OCHENTA, Cabecera.MENOS).mapNotNull { c -> bloque(c, filas.filter { bloque(it.first) == c }, orden) }

    private fun bloque(cabecera: Cabecera, filas: List<Pair<Puntuado, FilaFuente>>, orden: Comparator<Puntuado>?): BloqueFuentes? {
        // Lo que el aparato no puede reproducir (Dolby Vision que ha fallado aquí) baja al final del bloque.
        val ordenadas = if (orden == null) filas else filas.sortedWith(compareBy(sinDolbyVisionDelante.then(orden)) { it.first })
        return ordenadas.takeIf { it.isNotEmpty() }?.let { f -> BloqueFuentes(cabecera, f.map { it.second }) }
    }

    /**
     * Por qué la recomendada no es la primera de su bloque, o por qué no es de la resolución más alta que hay en
     * caché: lo que dejó fuera a la que va delante. null si es la primera. [grupoAnterior]: el grupo de publicación del
     * capítulo anterior visto, con el que el motor sigue la serie; sin él (películas, o nada visto) nunca se dice
     * «La misma del capítulo anterior».
     */
    fun razon(recomendada: Puntuado, mostradas: List<Puntuado>, grupoAnterior: String? = null): Razon? {
        if (!recomendada.candidato.enCache) return null
        val alto = recomendada.calidad.alto ?: 0
        val delante = mostradas.filter { it !== recomendada && it.candidato.enCache && it.idioma == recomendada.idioma }
            .filter { o ->
                val a = o.calidad.alto ?: 0
                a > alto && bloque(o) != bloque(recomendada) || bloque(o) == bloque(recomendada) && porImagenYTamano.compare(o, recomendada) < 0
            }
        if (delante.isEmpty()) return null
        val libres = delante.filter { it.excesos.isEmpty() }
        if (libres.isEmpty()) {
            // Todas las de delante se pasan de algún límite del aparato. Si no es el mismo, el peso solo se dice
            // cuando es lo único que deja fuera a alguna.
            return when {
                delante.all { Exceso.RESOLUCION in it.excesos } -> Razon.CUATRO_K
                delante.all { Exceso.DOLBY_VISION in it.excesos } -> Razon.DOLBY_VISION
                delante.any { it.excesos == setOf(Exceso.PESO) } -> Razon.PESO
                else -> Razon.CUATRO_K
            }
        }
        if (libres.all { !it.confirmado }) return Razon.TITULO
        val ganaba = SelectorBalooTV.porPuntos(maxima = recomendada.enMaxima != null)
        val grupo = recomendada.candidato.bingeGroup?.takeIf { it == grupoAnterior }
        if (grupo != null && libres.none { it.candidato.bingeGroup == grupo } && libres.any { ganaba.compare(it, recomendada) <= 0 }) return Razon.GRUPO
        val primera = libres.minWith(porImagenYTamano)
        // Gana por nombrar la lengua en que se rodó, y eso no lo dice ninguna de las razones.
        if (recomendada.sinElPrincipal != primera.sinElPrincipal) return null
        val enMaxima = recomendada.enMaxima
        val laOtra = primera.enMaxima
        if (enMaxima != null && laOtra != null) return razonEnMaxima(recomendada.calidad, enMaxima, primera.calidad, laOtra)
        val pref = PreferenciasAparato.actual
        val sonido = { x: Puntuado -> pref.puntosAudio[x.calidad.audio] ?: 0 }
        return if (sonido(recomendada) > sonido(primera)) Razon.SONIDO else Razon.COPIA
    }

    /** Lo mismo en Máxima, donde un remux y un Blu-ray entero van por delante de los puntos ([Preferencias.puestoDeCopia]). */
    private fun razonEnMaxima(mejor: Calidad, suya: EnMaxima, otra: Calidad, deLaOtra: EnMaxima): Razon? = when {
        suya.copia > 0 && deLaOtra.copia == 0 && pesaMas(mejor, otra) -> Razon.COMPRESION
        suya.copia > deLaOtra.copia -> when {
            // Ante el disco entero, que lleva lo mismo.
            deLaOtra.copia > 0 && mejor.bytes != null && otra.bytes != null && mejor.bytes < otra.bytes -> Razon.PESO
            mejor.tipo == Tipo.REMUX -> Razon.REMUX
            else -> null
        }
        // El sonido de las dos se tiene que saber, y el de la otra no puede ir sin pérdida.
        suya.sonido > deLaOtra.sonido && mejor.audio != null && otra.audio != null && otra.audio != Audio.TRUEHD && otra.audio != Audio.DTSHD ->
            Razon.SONIDO
        else -> Razon.COPIA
    }

    /**
     * Si [mejor] no pesa menos que [otra]. Un Blu-ray puede ser el disco entero sin que se sepa, así que ante él hacen falta los dos
     * tamaños y pesar más.
     */
    private fun pesaMas(mejor: Calidad, otra: Calidad): Boolean {
        val suyo = mejor.bytes
        val delOtro = otra.bytes
        return if (suyo == null || delOtro == null) otra.tipo != Tipo.BLURAY else suyo > delOtro || suyo == delOtro && otra.tipo != Tipo.BLURAY
    }

    /**
     * Sin el sitio en la fila, dos publicaciones de sitios distintos con lo mismo a la vista (imagen, sonido, tipo,
     * fuente, servicio, nombre del archivo, tamaño y avisos) se leen como una repetida: sale la primera, o la que suena si es una de ellas.
     */
    private fun sinIguales(filas: List<Pair<Puntuado, FilaFuente>>): List<Pair<Puntuado, FilaFuente>> =
        filas.groupBy { (p, f) -> igualdad(p, f) }
            .values
            .map { grupo -> grupo.firstOrNull { it.second.sonando } ?: grupo.first() }

    /**
     * Lo que se ve de una fila: si coincide, son la misma publicación a la vista. Sin tamaño no hay con qué saberlo
     * (en anime, muchas dicen solo «Japonés»): cada una cuenta como distinta. Cuentan también el nivel de castellano y
     * el audio que lee el motor, que la fila no enseña: «Castellano» seguro y probable, o dos sonidos distintos, no
     * son la misma.
     */
    private fun igualdad(p: Puntuado, f: FilaFuente): List<Any?> =
        if (f.tamano == null) listOf(f.clave)
        else listOf(bloque(p), f.linea1, f.linea2, f.linea3, f.tamano, f.avisos - AvisoFuente.SUENA_AHORA, p.idioma, p.calidad.audio)

    /** El bloque de una fuente por su resolución; la que no la dice va con lo de menos de 1080p. */
    fun bloque(p: Puntuado): Cabecera {
        val alto = p.calidad.alto ?: 0
        return when {
            alto >= 2160 -> Cabecera.CUATRO_K
            alto >= 1080 -> Cabecera.MIL_OCHENTA
            else -> Cabecera.MENOS
        }
    }

    fun fila(
        p: Puntuado,
        sonando: Boolean = false,
        variosServicios: Boolean = false,
        servicioDelAparato: String? = null,
        anime: Boolean = false,
        audioSonando: String? = null,
        /** La recomendada no va bajo una cabecera de resolución: la dice ella («4K Dolby Vision · Castellano DTS»). */
        conResolucion: Boolean = false,
        /** En «Sin preparar» la marca «Hay que prepararla» sobra: lo dice la cabecera. */
        enSinPreparar: Boolean = false,
        /** En «En duda» la marca «¿Castellano?» sobra: lo dice la cabecera. */
        enDuda: Boolean = false,
        /**
         * Qué más se ve: la fuente y el servicio en la segunda línea, tras el tipo de copia, y el nombre del archivo en
         * una tercera.
         */
        vista: VistaEnlaces = VistaEnlacesAparato.actual,
    ): FilaFuente {
        val q = p.calidad
        val formato = SelectorBalooTV.formato(p)
        val sonido = audioSonando?.takeIf { it.isNotBlank() && !esAnime(p, anime) } ?: sonido(p, formato, anime)
        val imagen = listOfNotNull(formato.resolucion.takeIf { conResolucion }, formato.hdrLargo).joinToString(" ").ifEmpty { null }
        val linea1 = listOfNotNull(imagen, sonido).joinToString(" · ")
        val servicio = when (vista.servicio) {
            MostrarServicio.SI_VARIOS -> variosServicios
            MostrarServicio.SIEMPRE -> true
            MostrarServicio.NUNCA -> false
        }.let { seVe -> if (seVe) p.candidato.servicio?.nombre ?: servicioDelAparato else null }
        val fuente = NombreFuente.visible(p.candidato.addon).takeIf { vista.fuente && it.isNotBlank() }
        val linea2 = listOfNotNull(tipo(LineasFuente.tipoQueSeDice(p)), fuente, servicio).joinToString(" · ").ifEmpty { null }
        val avisos = listOfNotNull(
            AvisoFuente.SUENA_AHORA.takeIf { sonando },
            (if (p.contenido == IdiomaContenido.CASTELLANO) AvisoFuente.DUDOSA else AvisoFuente.POR_CONFIRMAR)
                .takeIf { p.veredicto == Veredicto.EN_DUDA && !enDuda },
            AvisoFuente.PREPARAR.takeIf { !p.candidato.enCache && !enSinPreparar },
            AvisoFuente.DOLBY_VISION.takeIf { Exceso.DOLBY_VISION in p.excesos },
        )
        return FilaFuente(
            p, linea1, linea2, q.bytes?.let(SelectorBalooTV::tamano), avisos,
            linea3 = LineasFuente.fichero(p.candidato).takeIf { vista.fichero },
        )
    }

    private fun esAnime(p: Puntuado, anime: Boolean) = anime || p.enJapones

    /**
     * El idioma con el sonido: «Castellano DTS», «Español» (dudoso), «Versión original» o el audio del anime. Lo
     * dicen igual la fila y la línea de la fuente que suena ([SelectorBalooTV.linea]): [f] es el formato de la fila
     * ([SelectorBalooTV.formato]).
     */
    internal fun sonido(p: Puntuado, f: Formato, anime: Boolean = p.anime): String {
        val dudoso = p.veredicto == Veredicto.EN_DUDA
        return when {
            p.idioma == Idioma.JAPONES -> when {
                p.contenido == IdiomaContenido.CASTELLANO && LineasFuente.traeCastellano(p.candidato) -> LineasFuente.JAPONES_Y_CASTELLANO
                p.reglas.puestoSubtitulosAnime(p.candidato) > 0 -> Frases.pistas.run { japonesConSubtitulos(subtitulosEn(p.contenido, p.aplicacion)) }
                else -> JAPONES
            }
            p.idioma == Idioma.JAPONES_CASTELLANO -> f.idioma
            // Dice español, pero no de dónde. En los demás idiomas ni siquiera se sabe que lo sea.
            dudoso && p.contenido == IdiomaContenido.CASTELLANO -> ESPANOL
            // Un doblaje en anime: el audio en llano, sin códec.
            anime && (p.veredicto == Veredicto.BUENO || p.veredicto == Veredicto.RESERVA) -> f.idioma
            else -> listOfNotNull(f.idioma, f.audio).joinToString(" ")
        }
    }

    /** En anime, la línea 1 dice el audio en llano. */
    val JAPONES: String get() = Frases.pistas.japones

    /** Lo que está en duda: dice español, pero no de dónde. */
    val ESPANOL: String get() = Frases.pistas.espanol

    /** El tipo de copia en llano. Lo que no se sabe no se pone. */
    fun tipo(t: Tipo): String? = Frases.fuentes.tipo(t)
}
