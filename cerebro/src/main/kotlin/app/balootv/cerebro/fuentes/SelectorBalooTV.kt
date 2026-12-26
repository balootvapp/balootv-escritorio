package app.balootv.cerebro.fuentes

import java.util.Locale

/** Un enlace ya clasificado, con su puntuación y la línea que se muestra en "Cambiar enlace". */
data class Puntuado(
    val candidato: Candidato,
    val idioma: Idioma,
    val calidad: Calidad,
    val puntos: Int,
    val linea: String,
    /** El validador confirma que es lo pedido. Sin confirmar, nunca se elige solo. */
    val confirmado: Boolean = true,
    /**
     * Los límites del aparato que pasa: explican la recomendada. Del castellano, todos; de lo demás, solo Dolby Vision
     * (para avisar en su fila).
     */
    val excesos: Set<Exceso> = emptySet(),
)

/** Un límite del aparato: la resolución, Dolby Vision o el tope de peso de «Equilibrada». */
enum class Exceso { RESOLUCION, DOLBY_VISION, PESO }

/**
 * Por qué no se puede reproducir nada solo. SOLO_SIN_CONFIRMAR: hay castellano, pero no se
 * puede confirmar que sea lo pedido; AUN_EN_CINES: la película aún no ha salido en casa; SOLO_LATINO: el único español
 * es latino.
 */
enum class Motivo { SIN_CASTELLANO, SOLO_NO_CACHEADO, SIN_CALIDAD, SOLO_DUDOSO, SOLO_SIN_CONFIRMAR, AUN_EN_CINES, SOLO_LATINO }

sealed interface Eleccion {
    val lista: List<Puntuado>

    /**
     * Lo que está «En duda» cuando hay castellano seguro: no se elige solo ni entra en [lista] (ni en los saltos ni en
     * las descargas); solo se enseña plegado al final de «Cambiar enlace» (regla común, sección 4, «Fila plegada»).
     */
    val enDuda: List<Puntuado>

    data class Elegido(val mejor: Puntuado, override val lista: List<Puntuado>, override val enDuda: List<Puntuado> = emptyList()) : Eleccion
    /** `vose`: versión original ≥ mínimo y en caché (nunca latino), para ofrecerla preguntando. */
    data class SinEleccion(
        val motivo: Motivo,
        override val lista: List<Puntuado>,
        val vose: List<Puntuado> = emptyList(),
        override val enDuda: List<Puntuado> = emptyList(),
    ) : Eleccion
}

/**
 * Elige el enlace que se reproduce solo: castellano seguro o probable (regla común, sección 4 bis), del título pedido, en caché y a
 * `altoMinimo` o más, con la mejor puntuación. Nunca latino ni por debajo del mínimo. Lo que el aparato no
 * aguanta (más resolución o bitrate de la cuenta, Dolby Vision sin decodificador) queda de reserva: solo se
 * elige si no hay otra cosa, empezando por lo que menos se pasa.
 * Con algún castellano (seguro o probable), la lista para "Cambiar enlace" solo lleva eso: los elegibles, los que se
 * pasan del aparato, los sin confirmar y los que aún no están en caché. Sin ninguno, la lista es lo que está en duda
 * y `vose` la versión original.
 * `grupoPreferido` (el `bingeGroup` del episodio anterior) gana entre los elegibles, para seguir con la
 * misma publicación de un episodio a otro; nunca saca de la lista algo que no fuera elegible.
 */
object SelectorBalooTV {

    /**
     * Lo único que se elige solo y lo que sale en la lista principal: el castellano seguro y el probable juntos, que
     * compiten solo por calidad (regla común, sección 4 bis).
     */
    val CASTELLANO = setOf(Idioma.CASTELLANO_SEGURO, Idioma.CASTELLANO_PROBABLE)
    /** «En duda», plegado: lo que casi nunca resulta castellano («dual» sin más, listas en inglés, mezclas con latino). */
    val EN_DUDA = setOf(Idioma.DUDOSO)
    private val ORIGEN = Regex("""(?:⚙️|🌐)\s*([^\n|]+)""")
    // Símbolos (emojis y banderas) y los selectores y uniones que los acompañan.
    private val EMOJI = Regex("""[\p{So}\x{FE0F}\x{200D}\x{20E3}]+""")
    private val ESPACIOS = Regex("""\s+""")

    /** Resultado de clasificar un enlace; null si no es del título pedido. Se recuerda entre llamadas. */
    private data class Analisis(val idioma: Idioma, val calidad: Calidad, val puntos: Int, val linea: String, val confirmado: Boolean = true)

    // La pantalla de fuentes vuelve a elegir cada vez que responde una fuente, con casi los mismos enlaces:
    // recordar el análisis evita repetirlo (en la tele, cada análisis completo cuesta del orden de 1 s).
    private val memoria = object : LinkedHashMap<String, Analisis?>(512, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Analisis?>?) = size > 4000
    }

    fun limpiarMemoria() = synchronized(memoria) { memoria.clear() }

    fun elegir(
        candidatos: List<Candidato>,
        p: Peticion,
        pref: Preferencias = PreferenciasAparato.actual,
        grupoPreferido: String? = null,
    ): Eleccion {
        if (p.anime) return elegirAnime(candidatos, p, pref, grupoPreferido)
        val validos = candidatos
            .filter { ClasificadorIdioma.puedeSerEspanol(it) && !ListaNegraFuentes.contiene(it, p.temporada, p.episodio) }
            .mapNotNull { c -> analizar(c, p, pref)?.let { Puntuado(c, it.idioma, it.calidad, it.puntos, it.linea, it.confirmado) } }
            .filter { !it.calidad.camara }
            // Lo demás solo lleva Dolby Vision: en «Cambiar enlace», sus filas avisan si el aparato no puede con él.
            .map { it.copy(excesos = if (it.idioma in CASTELLANO) excesosDe(it, p, pref) else soloDolbyVision(it, pref)) }
        validos.forEach { x ->
            x.candidato.enlace?.let { s -> RegistroIdioma.recordar(listOf(s.url, s.filename), x.idioma) }
        }
        val alcanzaMinimo = { x: Puntuado -> (x.calidad.alto ?: 0) >= pref.altoMinimo }
        val porPuntos = porPuntos(pref)

        val (cacheados, sinConfirmar) = validos.filter { it.idioma in CASTELLANO && alcanzaMinimo(it) && it.candidato.enCache }
            .sortedWith(porPuntos).partition { it.confirmado }
        val (elegibles, reserva) = cacheados.partition { excesos(it, p, pref) == 0 }
        val pesados = reserva.sortedWith(compareBy<Puntuado> { excesos(it, p, pref) }.then(porPuntos))
        val dudosos = validos.filter { it.idioma in EN_DUDA && alcanzaMinimo(it) }
            .sortedWith(compareByDescending<Puntuado> { it.candidato.enCache }.then(porPuntos))
        val noCacheados = validos.filter { it.idioma in CASTELLANO && alcanzaMinimo(it) && !it.candidato.enCache }.sortedWith(porPuntos)
        // Regla común, sección 4 bis: con algún castellano (seguro o probable), la lista solo enseña eso.
        val seguros = elegibles + pesados + sinConfirmar + noCacheados

        if (elegibles.isNotEmpty()) {
            val delGrupo = grupoPreferido?.let { g -> elegibles.firstOrNull { it.candidato.bingeGroup == g } }
            return Eleccion.Elegido(delGrupo ?: elegibles.first(), seguros, dudosos)
        }
        // Todo lo castellano se pasa de lo que aguanta el aparato: mejor intentarlo que no reproducir nada.
        if (pesados.isNotEmpty()) return Eleccion.Elegido(pesados.first(), seguros, dudosos)
        // Ningún castellano llega al mínimo, ni en caché ni sin ella (series y películas antiguas): el mejor que haya
        // por debajo, en caché y confirmado, con su calidad tal cual en la línea. Nunca con la película aún en cines (lo
        // de poca calidad de un estreno suele ser una grabación de sala sin decirlo).
        val bajos = validos.filter { it.idioma in CASTELLANO && !alcanzaMinimo(it) && it.candidato.enCache && it.confirmado }
            .sortedWith(compareByDescending<Puntuado> { it.calidad.alto ?: 0 }.then(porPuntos))
        val algunoAlMinimo = validos.any { it.idioma in CASTELLANO && alcanzaMinimo(it) }
        if (bajos.isNotEmpty() && !algunoAlMinimo && p.estrenadaEnCasa != false) {
            val delGrupo = grupoPreferido?.let { g -> bajos.firstOrNull { it.candidato.bingeGroup == g && it.calidad.alto == bajos.first().calidad.alto } }
            return Eleccion.Elegido(delGrupo ?: bajos.first(), bajos + seguros, dudosos)
        }
        val castellano = validos.any { it.idioma in CASTELLANO }
        val motivo = when {
            p.estrenadaEnCasa == false && (castellano || dudosos.isNotEmpty()) -> Motivo.AUN_EN_CINES
            sinConfirmar.isNotEmpty() -> Motivo.SOLO_SIN_CONFIRMAR
            noCacheados.isNotEmpty() -> Motivo.SOLO_NO_CACHEADO
            castellano -> Motivo.SIN_CALIDAD
            dudosos.isNotEmpty() -> Motivo.SOLO_DUDOSO
            validos.any { it.idioma == Idioma.LATINO } -> Motivo.SOLO_LATINO
            else -> Motivo.SIN_CASTELLANO
        }
        // Sin castellano: lo que puede serlo («En duda») y, aparte, la versión original, por si se quiere probar.
        if (seguros.isEmpty() && !castellano) return Eleccion.SinEleccion(motivo, dudosos, versionOriginal(candidatos, p, pref))
        // Hay castellano que no se puede poner solo (por debajo del mínimo, aún en cines): solo eso, por si acaso.
        val porDebajo = validos.filter { it.idioma in CASTELLANO && !alcanzaMinimo(it) }
            .sortedWith(compareByDescending<Puntuado> { it.calidad.alto ?: 0 }.then(porPuntos))
        return Eleccion.SinEleccion(motivo, seguros + porDebajo, enDuda = dudosos)
    }

    /**
     * Anime: audio japonés, ≥ mínimo y en caché; nunca un doblaje sin japonés. A igual calidad gana
     * la que trae subtítulos en español dentro. La lista lleva primero las elegibles, luego las que faltan en caché y al
     * final los doblajes al castellano (tele, 72fc4e7). Con «Audio del anime» en castellano, gana la mejor de las que
     * traen audio castellano (japonés y castellano, o el doblaje) que valga con las reglas de siempre; sin ninguna, lo de
     * siempre.
     */
    private fun elegirAnime(candidatos: List<Candidato>, p: Peticion, pref: Preferencias, grupoPreferido: String?): Eleccion {
        val validos = candidatos.asSequence()
            .filter { !ListaNegraFuentes.contiene(it, p.temporada, p.episodio) }
            .mapNotNull { c -> analizarAnime(c, p, pref)?.let { Puntuado(c, Idioma.JAPONES, it.calidad, it.puntos, it.linea) } }
            .filter { !it.calidad.camara && (it.calidad.alto ?: 0) >= pref.altoMinimo }
            .sortedWith(porPuntos(pref))
            .toList()
        val (cacheados, noCacheados) = validos.partition { it.candidato.enCache }
        // En anime no hay techo de bitrate (nunca lo hubo): solo cuenta lo que el aparato decodifica.
        val (elegibles, reserva) = cacheados.partition { excesos(it, p, pref, red = false) == 0 }
        // Los doblajes al castellano sin japonés van al final de «Cambiar enlace», para quien los quiera (tele, 72fc4e7):
        // solos, solo con «Audio del anime» en castellano.
        val doblajes = doblajesCastellano(candidatos, p, pref).sortedWith(porPuntos(pref))
        val lista = elegibles + reserva.sortedBy { excesos(it, p, pref, red = false) } + noCacheados + doblajes
        if (pref.audioAnime == AudioDelAnime.CASTELLANO) {
            val castellanas = (elegibles.filter { LineasFuente.traeCastellano(it.candidato) } + doblajes.filter { excesos(it, p, pref, red = false) == 0 })
                .sortedWith(porCalidadSinSubtitulos(pref))
            if (castellanas.isNotEmpty()) {
                val delGrupo = grupoPreferido?.let { g -> castellanas.firstOrNull { it.candidato.bingeGroup == g } }
                return Eleccion.Elegido(delGrupo ?: castellanas.first(), lista)
            }
        }
        if (elegibles.isEmpty() && reserva.isNotEmpty()) return Eleccion.Elegido(lista.first(), lista)
        if (elegibles.isNotEmpty()) {
            // El grupo del episodio anterior gana solo si no pierde los subtítulos en español de la mejor.
            val conSubs = { x: Puntuado -> x.puntos >= PUNTOS_SUBS_ESPANOL }
            val delGrupo = grupoPreferido?.let { g ->
                elegibles.firstOrNull { it.candidato.bingeGroup == g && (conSubs(it) || !conSubs(elegibles.first())) }
            }
            return Eleccion.Elegido(delGrupo ?: elegibles.first(), lista)
        }
        return Eleccion.SinEleccion(if (noCacheados.isNotEmpty()) Motivo.SOLO_NO_CACHEADO else Motivo.SIN_CALIDAD, lista)
    }

    /** En anime, los subtítulos en español dentro mandan sobre la calidad: sin ellos casi nunca hay castellano. */
    private const val PUNTOS_SUBS_ESPANOL = 10_000

    /** Con audio castellano los subtítulos no hacen falta: entre esas, solo la calidad (y el tamaño con «Máxima»). */
    private fun porCalidadSinSubtitulos(pref: Preferencias): Comparator<Puntuado> {
        val puntos = compareByDescending<Puntuado> { if (it.puntos >= PUNTOS_SUBS_ESPANOL) it.puntos - PUNTOS_SUBS_ESPANOL else it.puntos }
        return if (pref.calidad == CalidadAutomatica.MAXIMA) puntos.thenByDescending { it.calidad.bytes ?: 0L } else puntos
    }

    /** Anime doblado al castellano sin japonés: en caché, ≥ mínimo, del título y no latino ni chino (tele, 72fc4e7). */
    private fun doblajesCastellano(candidatos: List<Candidato>, p: Peticion, pref: Preferencias): List<Puntuado> =
        candidatos.asSequence()
            .filter { it.enCache && !ListaNegraFuentes.contiene(it, p.temporada, p.episodio) && ClasificadorAnime.audio(it) == AudioAnime.SOLO_DOBLAJE }
            .filter { !ClasificadorAnime.china(it) && validoParaAnime(it, p) }
            .mapNotNull { c ->
                // Solo el castellano seguro (regla común, sección 3), con lo comprobado al reproducir y el título de España: en
                // anime el probable no vale, porque «SPA» o «ESP» sueltos casi siempre son subtítulos.
                val idioma = (ComprobacionesIdioma.idioma(c) ?: ClasificadorIdioma.clasificar(c, p.titulos)).takeIf { it == Idioma.CASTELLANO_SEGURO }
                    ?: return@mapNotNull null
                val q = ClasificadorCalidad.clasificar(c)
                if (q.camara || (q.alto ?: 0) < pref.altoMinimo) return@mapNotNull null
                val puntos = (pref.puntosAlto[q.alto] ?: 0) + (pref.puntosHdr[q.hdr] ?: 0) + (pref.puntosAudio[q.audio] ?: 0) +
                    (pref.puntosTipo[q.tipo] ?: 0)
                Puntuado(c, idioma, q, puntos, linea(idioma, q, c, anime = true))
            }
            .toList()

    /**
     * Anime: los enlaces rara vez llevan año, así que «sin confirmar» vale, salvo con la película aún en cines: ahí,
     * como en el resto, solo lo confirmado. Los homónimos no cuentan: en las pruebas, exigir año en
     * una película de anime dejaba fuera los fansubs japoneses y elegía un doblaje inglés.
     */
    private fun validoParaAnime(c: Candidato, p: Peticion): Boolean = when (ValidadorTitulo.comprobar(c, p)) {
        Confirmacion.CONFIRMADO -> true
        Confirmacion.SIN_CONFIRMAR -> p.estrenadaEnCasa != false
        Confirmacion.DESCARTADO -> false
    }

    /** null si no vale para anime (solo doblaje, china o de otro título). Se recuerda como [analizar]. */
    private fun analizarAnime(c: Candidato, p: Peticion, pref: Preferencias): Analisis? {
        val clave = "anime|${p.hashCode()}|${pref.hashCode()}|${c.addon}|${c.enCache}|${c.bytes}|${c.texto}"
        synchronized(memoria) { if (memoria.containsKey(clave)) return memoria[clave] }
        val analisis = if (ClasificadorAnime.audio(c) == AudioAnime.SOLO_DOBLAJE || ClasificadorAnime.china(c) ||
            !validoParaAnime(c, p)
        ) {
            null
        } else {
            val q = ClasificadorCalidad.clasificar(c)
            val puntos = (pref.puntosAlto[q.alto] ?: 0) + (pref.puntosHdr[q.hdr] ?: 0) + (pref.puntosAudio[q.audio] ?: 0) +
                (pref.puntosTipo[q.tipo] ?: 0) + (if (ClasificadorAnime.subtitulosEspanol(c)) PUNTOS_SUBS_ESPANOL else 0)
            Analisis(Idioma.JAPONES, q, puntos, linea(Idioma.JAPONES, q, c, anime = true))
        }
        synchronized(memoria) { memoria[clave] = analisis }
        return analisis
    }

    /** Solo cuando no hay nada en castellano: enlaces sin español, válidos, ≥ mínimo, en caché y en la red. */
    private fun versionOriginal(candidatos: List<Candidato>, p: Peticion, pref: Preferencias): List<Puntuado> =
        candidatos.asSequence()
            .filter { it.enCache && !ClasificadorIdioma.puedeSerEspanol(it) && !ListaNegraFuentes.contiene(it, p.temporada, p.episodio) }
            .mapNotNull { c -> analizar(c, p, pref)?.let { Puntuado(c, it.idioma, it.calidad, it.puntos, it.linea) } }
            .filter { it.idioma == Idioma.SIN_ESPANOL && !it.calidad.camara && (it.calidad.alto ?: 0) >= pref.altoMinimo }
            .map { it.copy(excesos = soloDolbyVision(it, pref)) }
            .sortedByDescending { it.puntos }
            .toList()

    private fun analizar(c: Candidato, p: Peticion, pref: Preferencias): Analisis? {
        // Lo comprobado al reproducir cambia el idioma: va en la clave.
        val clave = "${p.hashCode()}|${pref.hashCode()}|${c.addon}|${c.enCache}|${c.bytes}|${ComprobacionesIdioma.de(c)}|${c.texto}"
        synchronized(memoria) { if (memoria.containsKey(clave)) return memoria[clave] }
        val confirmacion = ValidadorTitulo.comprobar(c, p)
        val analisis = if (confirmacion == Confirmacion.DESCARTADO) null else puntuar(c, p, pref).let {
            Analisis(it.idioma, it.calidad, it.puntos, it.linea, confirmacion == Confirmacion.CONFIRMADO)
        }
        synchronized(memoria) { memoria[clave] = analisis }
        return analisis
    }

    /** Lo mejor primero; con «Calidad automática» en Máxima, a puntos iguales, la copia de más tamaño. */
    private fun porPuntos(pref: Preferencias): Comparator<Puntuado> {
        val puntos = compareByDescending<Puntuado> { it.puntos }
        return if (pref.calidad == CalidadAutomatica.MAXIMA) puntos.thenByDescending { it.calidad.bytes ?: 0L } else puntos
    }

    /**
     * Cuántos límites del aparato pasa [x]: resolución, Dolby Vision y, con [red], bitrate (solo con «Calidad
     * automática» en Equilibrada). 0, si lo aguanta todo.
     */
    private fun excesos(x: Puntuado, p: Peticion, pref: Preferencias, red: Boolean = true): Int = excesosDe(x, p, pref, red).size

    private fun excesosDe(x: Puntuado, p: Peticion, pref: Preferencias, red: Boolean = true): Set<Exceso> =
        buildSet {
            if ((x.calidad.alto ?: 0) > pref.altoMaximo) add(Exceso.RESOLUCION)
            if (!pref.dolbyVision && x.calidad.hdr == Hdr.DV) add(Exceso.DOLBY_VISION)
            if (red && pref.calidad == CalidadAutomatica.EQUILIBRADA && (mbps(x, p)?.let { it > pref.mbpsMaximo } ?: false)) add(Exceso.PESO)
        }

    private fun soloDolbyVision(x: Puntuado, pref: Preferencias): Set<Exceso> =
        if (!pref.dolbyVision && x.calidad.hdr == Hdr.DV) setOf(Exceso.DOLBY_VISION) else emptySet()

    /** Bitrate medio estimado en Mbps, o null si falta el tamaño o la duración. */
    private fun mbps(x: Puntuado, p: Peticion): Double? {
        val bytes = x.calidad.bytes ?: return null
        val minutos = p.duracionMin?.takeIf { it > 0 } ?: return null
        return bytes * 8.0 / (minutos * 60.0) / 1e6
    }

    fun puntuar(c: Candidato, p: Peticion, pref: Preferencias = PreferenciasAparato.actual): Puntuado {
        // Lo comprobado al reproducir (las pistas de verdad) manda sobre lo que dice el texto.
        val idioma = ComprobacionesIdioma.idioma(c) ?: ClasificadorIdioma.clasificar(c, p.titulos)
        val q = ClasificadorCalidad.clasificar(c)
        val puntos = (pref.puntosAlto[q.alto] ?: 0) +
            (pref.puntosHdr[q.hdr] ?: 0) +
            (pref.puntosAudio[q.audio] ?: 0) +
            (pref.puntosTipo[q.tipo] ?: 0) +
            (if (idioma in CASTELLANO) pref.puntosCastellanoSeguro else 0) +
            (if ((pref.origenesConfianza ?: Origenes.actual.confianza).any { c.normalizado.contains(it) }) pref.puntosOrigenConfianza else 0)
        return Puntuado(c, idioma, q, puntos, linea(idioma, q, c, p.anime))
    }

    /**
     * De dónde sale el enlace, sin los emojis que ponen los addons («SGF 🔍 Sitio» → «SGF Sitio»). null si el texto
     * no lo dice: el nombre de la fuente es el de su servidor, que no se enseña.
     */
    internal fun origen(c: Candidato): String? =
        ORIGEN.findAll(c.texto).lastOrNull()?.groupValues?.get(1)
            ?.replace(EMOJI, " ")?.replace(ESPACIOS, " ")?.trim()?.takeIf { it.isNotEmpty() }

    /**
     * La línea de la fuente que suena (arriba en el reproductor, en las descargas): lo que se ve y se oye y el tamaño.
     * Sin el sitio de origen (regla común, sección 2: «Lo que se quita de la fila»). El sonido es el de su fila de
     * «Cambiar enlace» ([ListasFuentes.sonido]), también en [anime] y en lo que está en duda: la pantalla de carga y la
     * lista dicen lo mismo.
     */
    internal fun linea(idioma: Idioma, q: Calidad, c: Candidato, anime: Boolean = false): String {
        val f = formato(idioma, q, c)
        val imagen = listOfNotNull(f.resolucion, f.hdrLargo).joinToString(" ").ifEmpty { null }
        return listOfNotNull(imagen, ListasFuentes.sonido(idioma, c, f, anime), q.bytes?.let(::tamano)).joinToString(" · ")
    }

    /** Lo mismo por partes, para las insignias. El códec solo va con el castellano y el japonés. */
    internal fun formato(idioma: Idioma, q: Calidad): Formato {
        val audio = nombreAudio(q.audio)
        val (nombre, codec) = when (idioma) {
            Idioma.CASTELLANO_SEGURO, Idioma.CASTELLANO_PROBABLE -> "Castellano" to audio
            Idioma.SIN_ESPANOL -> "Versión original" to null
            Idioma.JAPONES -> "Japonés" to audio
            // Solo sale en la lista cuando sus pistas lo han dicho y la fuente se eligió a mano (ComprobacionesIdioma).
            Idioma.LATINO -> "Latino" to null
            else -> "Idioma por confirmar" to null
        }
        val resolucion = when (q.alto) { 2160 -> "4K"; null -> null; else -> "${q.alto}p" }
        return Formato(resolucion, q.hdr, nombre, codec)
    }

    /**
     * Lo que enseña la lista de una fuente: como [formato], pero con el castellano el códec solo va si el nombre lo
     * atribuye sin duda a esa pista ([ClasificadorCalidad.audioEtiqueta]); si no, «Castellano» a secas. Solo cambia el
     * texto: el orden, la elección y las repetidas siguen con [formato].
     */
    internal fun formato(idioma: Idioma, q: Calidad, c: Candidato): Formato {
        val f = formato(idioma, q)
        if (idioma != Idioma.CASTELLANO_SEGURO && idioma != Idioma.CASTELLANO_PROBABLE) return f
        return f.copy(audio = nombreAudio(ClasificadorCalidad.audioEtiqueta(c)))
    }

    private fun nombreAudio(a: Audio?): String? = when (a) {
        Audio.AC3 -> "AC-3"; Audio.DTS -> "DTS"; Audio.EAC3 -> "E-AC-3"; Audio.TRUEHD -> "TrueHD"
        Audio.DTSHD -> "DTS-HD"; Audio.AAC -> "AAC"; Audio.OTRO, null -> null
    }

    internal fun tamano(bytes: Long): String = String.format(Locale("es", "ES"), "%.1f GB", bytes / 1e9)
}
