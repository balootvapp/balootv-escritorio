package app.balootv.cerebro.fuentes

/** Las marcas pequeñas de una fila, solo cuando tocan (regla común, sección 2). */
enum class AvisoFuente(val texto: String) {
    SUENA_AHORA("Suena ahora"),
    PREPARAR("Hay que prepararla"),
    DUDOSA("¿Castellano?"),
    /** Dolby Vision en un aparato que no ha podido con él: la fila va al final de su bloque. */
    DOLBY_VISION("Puede fallar aquí"),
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

/** Un bloque por resolución, con su cabecera («4K», «1080p», «Menos de 1080p»). */
data class BloqueFuentes(val titulo: String, val filas: List<FilaFuente>)

/**
 * La lista de «Cambiar enlace» (en la ficha y en el reproductor) por grupos: arriba la [recomendada], la que pondría
 * sola la app, y después los [bloques]. Un bloque sin filas no existe. [sinCastellano]: no hay ningún castellano
 * seguro y lo que se enseña es lo demás, por si se quiere probar (regla común, sección 4). [enDuda]: con castellano
 * seguro, lo que está en duda, que va plegado al final tras la fila «Ver N en duda» (null si no hay nada).
 */
data class ListaFuentes(
    val recomendada: FilaFuente?,
    val bloques: List<BloqueFuentes>,
    val sinCastellano: Boolean = false,
    val enDuda: BloqueFuentes? = null,
) {
    val vacia: Boolean get() = recomendada == null && bloques.isEmpty() && enDuda == null

    /** Todas las de a la vista (sin las plegadas), en el orden en que se pintan. */
    val filas: List<FilaFuente> get() = listOfNotNull(recomendada) + bloques.flatMap { it.filas }

    /** El texto de la fila que pliega y despliega lo que está en duda, o null si no hay nada en duda. */
    fun textoEnDuda(desplegado: Boolean): String? = enDuda?.let { if (desplegado) ListasFuentes.OCULTAR_EN_DUDA else ListasFuentes.verEnDuda(it.filas.size) }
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
 */
object ListasFuentes {

    /** En masculino: es un enlace. */
    const val RECOMENDADA = "Recomendado"
    const val BLOQUE_4K = "4K"
    const val BLOQUE_1080 = "1080p"
    const val BLOQUE_MENOS = "Menos de 1080p"
    const val SIN_PREPARAR = "Sin preparar"
    const val EN_DUDA = "En duda"
    const val VERSION_ORIGINAL = "Versión original"

    /** La fila plegada del final con castellano seguro (regla común, sección 4, «Fila plegada»). */
    fun verEnDuda(n: Int) = "Ver $n en duda"
    const val OCULTAR_EN_DUDA = "Ocultar en duda"

    /** Encima de la lista cuando no hay castellano seguro (regla común, sección 4). */
    const val AVISO_SIN_CASTELLANO = "No se ha encontrado en castellano. Debajo tienes lo demás, por si quieres probar."

    /** Por qué la recomendada no es la primera de su bloque (o hay más resolución por encima). */
    const val RAZON_PESO = "Más ligera"
    const val RAZON_DV = "Este dispositivo no reproduce Dolby Vision"
    const val RAZON_4K = "Este dispositivo no reproduce 4K"
    const val RAZON_SONIDO = "Mejor sonido"
    const val RAZON_COPIA = "Mejor copia"
    const val RAZON_GRUPO = "La misma del capítulo anterior"
    const val RAZON_TITULO = "Las otras no dicen bien el título"

    /** En anime, la línea 1 dice el audio en llano. */
    const val JAPONES_SUBTITULOS = "Japonés · subtítulos en castellano"
    const val JAPONES = "Japonés"

    /** Lo que está en duda: dice español, pero no de dónde. */
    const val ESPANOL = "Español"

    /** El orden fijo dentro de un bloque: imagen y, a igual imagen, de mayor a menor tamaño. */
    val porImagenYTamano: Comparator<Puntuado> =
        compareBy<Puntuado> { it.calidad.hdr.ordinal }.thenByDescending { it.calidad.bytes ?: 0L }

    private val sinDolbyVisionDelante: Comparator<Puntuado> = compareBy { Exceso.DOLBY_VISION in it.excesos }

    /** Con la resolución delante (los bloques sin cabecera de resolución). */
    private val porResolucionImagenYTamano: Comparator<Puntuado> =
        compareByDescending<Puntuado> { it.calidad.alto ?: 0 }.then(porImagenYTamano)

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
    ): ListaFuentes {
        val recomendada = (e as? Eleccion.Elegido)?.mejor?.candidato?.enlace?.url
        return de(LineasFuente.sinRepetir(e.mostrables, sonando), recomendada, sonando, variosServicios, servicioDelAparato, anime, audioSonando, grupoAnterior, vista)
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
    ): ListaFuentes {
        val esUrl = { p: Puntuado, url: String? -> url != null && p.candidato.enlace?.url == url }
        val conAnime = anime || fuentes.any { it.idioma == Idioma.JAPONES }
        // «Seguro» aquí es seguro o probable, que van juntos (regla común, sección 4 bis).
        val haySeguro = fuentes.any { it.idioma in SelectorBalooTV.CASTELLANO }
        // Con castellano, solo eso (la que suena se queda siempre, para verla con su «Suena ahora»).
        val mostradas = when {
            conAnime -> fuentes
            haySeguro -> fuentes.filter { it.idioma in SelectorBalooTV.CASTELLANO || esUrl(it, sonando) || esUrl(it, recomendada) }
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
            p to (if (razon != null) f.copy(linea2 = listOfNotNull(f.linea2, razon).joinToString(" · ")) else f)
        }
        // La recomendada lleva su resolución y, si suena, el audio de verdad: para ver si otra fila es la misma
        // publicación de otro sitio, se compara con cómo se vería ella en su bloque.
        val comoArriba = arriba?.let { (p, _) -> igualdad(p, enBloque(p, false)) }
        val resto = sinIguales(filas.filter { it.first !== arribaP && (it.second.sonando || igualdad(it.first, it.second) != comoArriba) })
        val bloques = when {
            conAnime -> {
                val (listas, preparar) = resto.partition { it.first.candidato.enCache }
                porResolucion(listas, null) + listOfNotNull(bloque(SIN_PREPARAR, preparar, null))
            }
            sinCastellano -> listOfNotNull(
                bloque(EN_DUDA, resto.filter { it.first.idioma in SelectorBalooTV.EN_DUDA }, preparadasPrimeroYPorResolucion),
                bloque(VERSION_ORIGINAL, resto.filter { it.first.idioma !in SelectorBalooTV.EN_DUDA }, porResolucionImagenYTamano),
            )
            else -> {
                val (listas, preparar) = resto.partition { it.first.candidato.enCache }
                porResolucion(listas, porImagenYTamano) + listOfNotNull(bloque(SIN_PREPARAR, preparar, porResolucionImagenYTamano))
            }
        }
        // Con castellano seguro, lo que está en duda va plegado al final, con las mismas filas y el mismo orden que su
        // bloque sin castellano. Nunca la versión original ni el latino.
        val plegadas = if (conAnime || !haySeguro) emptyList() else fuentes
            .filter { it.idioma in SelectorBalooTV.EN_DUDA && it !in mostradas }
            .map { p -> p to fila(p, false, variosServicios, servicioDelAparato, anime, conResolucion = true, enDuda = true, vista = vista) }
        val enDuda = bloque(EN_DUDA, sinIguales(plegadas), preparadasPrimeroYPorResolucion)
        return ListaFuentes(arriba?.second, bloques, sinCastellano, enDuda)
    }

    private fun porResolucion(filas: List<Pair<Puntuado, FilaFuente>>, orden: Comparator<Puntuado>?): List<BloqueFuentes> =
        listOf(BLOQUE_4K, BLOQUE_1080, BLOQUE_MENOS).mapNotNull { titulo -> bloque(titulo, filas.filter { bloque(it.first) == titulo }, orden) }

    private fun bloque(titulo: String, filas: List<Pair<Puntuado, FilaFuente>>, orden: Comparator<Puntuado>?): BloqueFuentes? {
        // Lo que el aparato no puede reproducir (Dolby Vision que ha fallado aquí) baja al final del bloque.
        val ordenadas = if (orden == null) filas else filas.sortedWith(compareBy(sinDolbyVisionDelante.then(orden)) { it.first })
        return ordenadas.takeIf { it.isNotEmpty() }?.let { f -> BloqueFuentes(titulo, f.map { it.second }) }
    }

    /**
     * Por qué la recomendada no es la primera de su bloque, o por qué no es de la resolución más alta que hay en
     * caché: lo que dejó fuera a la que va delante. null si es la primera. [grupoAnterior]: el grupo de publicación del
     * capítulo anterior visto, con el que el motor sigue la serie; sin él (películas, o nada visto) nunca se dice
     * «La misma del capítulo anterior».
     */
    fun razon(recomendada: Puntuado, mostradas: List<Puntuado>, grupoAnterior: String? = null): String? {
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
            // Todas las de delante se pasan de algún límite del aparato.
            return when {
                delante.all { Exceso.RESOLUCION in it.excesos } -> RAZON_4K
                delante.all { Exceso.DOLBY_VISION in it.excesos } -> RAZON_DV
                else -> RAZON_PESO
            }
        }
        if (libres.all { !it.confirmado }) return RAZON_TITULO
        val grupo = recomendada.candidato.bingeGroup?.takeIf { it == grupoAnterior }
        if (grupo != null && libres.none { it.candidato.bingeGroup == grupo } && libres.any { it.puntos >= recomendada.puntos }) return RAZON_GRUPO
        val primera = libres.minWith(porImagenYTamano)
        val pref = PreferenciasAparato.actual
        val sonido = { x: Puntuado -> pref.puntosAudio[x.calidad.audio] ?: 0 }
        return if (sonido(recomendada) > sonido(primera)) RAZON_SONIDO else RAZON_COPIA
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
    fun bloque(p: Puntuado): String {
        val alto = p.calidad.alto ?: 0
        return when {
            alto >= 2160 -> BLOQUE_4K
            alto >= 1080 -> BLOQUE_1080
            else -> BLOQUE_MENOS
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
        val formato = SelectorBalooTV.formato(p.idioma, q, p.candidato)
        val sonido = audioSonando?.takeIf { it.isNotBlank() && !esAnime(p, anime) } ?: sonido(p.idioma, p.candidato, formato, anime)
        val imagen = listOfNotNull(formato.resolucion.takeIf { conResolucion }, formato.hdrLargo).joinToString(" ").ifEmpty { null }
        val linea1 = listOfNotNull(imagen, sonido).joinToString(" · ")
        val servicio = when (vista.servicio) {
            MostrarServicio.SI_VARIOS -> variosServicios
            MostrarServicio.SIEMPRE -> true
            MostrarServicio.NUNCA -> false
        }.let { seVe -> if (seVe) p.candidato.servicio?.nombre ?: servicioDelAparato else null }
        val fuente = NombreFuente.visible(p.candidato.addon).takeIf { vista.fuente && it.isNotBlank() }
        val linea2 = listOfNotNull(tipo(q.tipo), fuente, servicio).joinToString(" · ").ifEmpty { null }
        val avisos = listOfNotNull(
            AvisoFuente.SUENA_AHORA.takeIf { sonando },
            AvisoFuente.DUDOSA.takeIf { p.idioma in SelectorBalooTV.EN_DUDA && !enDuda },
            AvisoFuente.PREPARAR.takeIf { !p.candidato.enCache && !enSinPreparar },
            AvisoFuente.DOLBY_VISION.takeIf { Exceso.DOLBY_VISION in p.excesos },
        )
        return FilaFuente(
            p, linea1, linea2, q.bytes?.let(SelectorBalooTV::tamano), avisos,
            linea3 = LineasFuente.fichero(p.candidato).takeIf { vista.fichero },
        )
    }

    private fun esAnime(p: Puntuado, anime: Boolean) = anime || p.idioma == Idioma.JAPONES

    /**
     * El idioma con el sonido: «Castellano DTS», «Español AC-3» (dudoso), «Versión original» o el audio del anime. Lo
     * dicen igual la fila y la línea de la fuente que suena ([SelectorBalooTV.linea]): [f] es el formato de la fila
     * ([SelectorBalooTV.formato] con el candidato).
     */
    internal fun sonido(idioma: Idioma, c: Candidato, f: Formato, anime: Boolean): String = when {
        idioma == Idioma.JAPONES -> when {
            LineasFuente.traeCastellano(c) -> LineasFuente.JAPONES_Y_CASTELLANO
            ClasificadorAnime.subtitulosEspanol(c) -> JAPONES_SUBTITULOS
            else -> JAPONES
        }
        // Un doblaje al castellano en anime: el audio en llano, sin códec.
        anime && idioma in SelectorBalooTV.CASTELLANO -> "Castellano"
        anime && idioma in SelectorBalooTV.EN_DUDA -> ESPANOL
        idioma in SelectorBalooTV.EN_DUDA -> listOfNotNull(ESPANOL, f.audio).joinToString(" ")
        else -> listOfNotNull(f.idioma, f.audio).joinToString(" ")
    }

    /** El tipo de copia en llano. Lo que no se sabe no se pone. */
    fun tipo(t: Tipo): String? = when (t) {
        Tipo.REMUX -> "Remux"
        Tipo.BLURAY -> "Blu-ray"
        Tipo.WEBDL -> "WEB"
        Tipo.MICRO, Tipo.RIP -> "Ligera"
        Tipo.HDTV -> "Grabado de TV"
        Tipo.DESCONOCIDO -> null
    }
}
