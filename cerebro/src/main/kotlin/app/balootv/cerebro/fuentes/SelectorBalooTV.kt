package app.balootv.cerebro.fuentes

import app.balootv.cerebro.idioma.IdiomaAplicacion
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.servicio.Servicio
import app.balootv.cerebro.textos.Frases

/** Un enlace ya clasificado buscando [contenido], con su puntuación. */
data class Puntuado(
    val candidato: Candidato,
    val idioma: Idioma,
    val calidad: Calidad,
    val puntos: Int,
    /** El idioma en que se buscaba. De él depende lo que quiere decir [idioma] y cómo se enseña. */
    val contenido: IdiomaContenido,
    /** El de los subtítulos que se buscaban, si [contenido] es la versión original. */
    val aplicacion: IdiomaAplicacion = IdiomaAplicacion.CASTELLANO,
    /** Es de un anime, donde el audio se dice en llano. */
    val anime: Boolean = false,
    /** El validador confirma que es lo pedido. Sin confirmar, nunca se elige solo. */
    val confirmado: Boolean = true,
    /**
     * Los límites del aparato que pasa: explican la recomendada. Del castellano, todos; de lo demás, solo Dolby Vision
     * (para avisar en su fila).
     */
    val excesos: Set<Exceso> = emptySet(),
    /** Con «Calidad automática» en Máxima, lo que manda antes que los puntos. En Equilibrada, null. */
    val enMaxima: EnMaxima? = null,
    /** Entre lo que está en duda, cuál sale antes ([TablaIdioma.puestoEnDuda]). En castellano, siempre 0. */
    val puestoEnDuda: Int = 0,
    /** Bueno por ser una obra original en español: su audio se llama «Español», no «Latino». */
    val originalEnEspanol: Boolean = false,
    /** En versión original, va detrás de los que nombran la lengua principal del rodaje ([SenalesOriginal.sinElPrincipal]). */
    val sinElPrincipal: Boolean = false,
    /** La copia del mismo fichero de la que sale lo que se sabe de este, si no es él mismo ([ReglasContenido.juntaFuentes]). */
    val segun: Candidato? = null,
) {
    val reglas: ReglasContenido get() = ReglasContenido.de(contenido, aplicacion)

    /** Qué se hace con él. Null en anime, donde el japonés no compite por el idioma. */
    val veredicto: Veredicto? get() = reglas.veredicto(idioma)

    /** Lo que se ve y se oye y el tamaño, en texto. Solo para enseñarlo ([SelectorBalooTV.linea]). */
    val linea: String get() = SelectorBalooTV.linea(this)
}

/**
 * Lo que mira Máxima de una copia: los puntos de su [resolucion], su puesto de [copia] ([Preferencias.puestoDeCopia]) y los
 * puntos de su [sonido] ([Preferencias.puntosDeSonido]).
 */
data class EnMaxima(val resolucion: Int, val copia: Int, val sonido: Int)

/** Un límite del aparato: la resolución, Dolby Vision o el tope de peso de «Equilibrada». */
enum class Exceso { RESOLUCION, DOLBY_VISION, PESO }

/**
 * Por qué no se puede reproducir nada solo, contado desde el idioma que se busca ([Preferencias.contenido]) aunque los nombres
 * vengan del castellano. SOLO_SIN_CONFIRMAR: lo hay, pero no se puede confirmar que sea lo pedido; AUN_EN_CINES: la película aún
 * no ha salido en casa; SOLO_LATINO: solo está el otro español (buscando castellano, el latino, que no se enseña; buscando latino,
 * el castellano, que sale de reserva) o, en versión original, solo los doblajes.
 */
enum class Motivo { SIN_CASTELLANO, SOLO_NO_CACHEADO, SIN_CALIDAD, SOLO_DUDOSO, SOLO_SIN_CONFIRMAR, AUN_EN_CINES, SOLO_LATINO }

sealed interface Eleccion {
    val lista: List<Puntuado>

    /**
     * Lo que está «En duda» cuando hay castellano seguro: no se elige solo ni entra en [lista] (ni en los saltos ni en
     * las descargas); solo se enseña plegado al final de «Cambiar enlace» (regla común, sección 4, «Fila plegada»). En versión
     * original van detrás los que solo nombran otro idioma.
     */
    val enDuda: List<Puntuado>

    /** [cabe]: false si es la de reserva porque todo lo recibido se pasa de lo que aguanta el aparato. */
    data class Elegido(
        val mejor: Puntuado,
        override val lista: List<Puntuado>,
        override val enDuda: List<Puntuado> = emptyList(),
        val cabe: Boolean = true,
    ) : Eleccion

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
 *
 * Con varios servicios manda su orden, mirándolo todo junto como en Android TV. Se elige dentro del primer servicio que tenga
 * algún elegible, aunque otro lo tenga mejor, y dentro de él por puntos (o por el grupo del episodio anterior). Lo que se
 * pasa del aparato solo entra si ningún servicio tiene nada elegible, y lo de menos del mínimo, si ninguno llega. Un enlace
 * sin servicio compite con el primero y uno de un servicio que ya no está puesto va el último. En anime con el audio en
 * castellano, traerlo va por delante del orden.
 *
 * Esto es el castellano. Con otro [Preferencias.contenido] elige [SelectorPorContenido], y de aquí salen las piezas comunes y cómo
 * se enseña cada enlace.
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
    private data class Analisis(val idioma: Idioma, val calidad: Calidad, val puntos: Int, val confirmado: Boolean = true)

    // La pantalla de fuentes vuelve a elegir cada vez que responde una fuente, con casi los mismos enlaces:
    // recordar el análisis evita repetirlo (en la tele, cada análisis completo cuesta del orden de 1 s).
    private val memoria = object : LinkedHashMap<String, Analisis?>(512, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Analisis?>?) = size > 4000
    }

    fun limpiarMemoria() {
        synchronized(memoria) { memoria.clear() }
        SelectorPorContenido.limpiarMemoria()
    }

    fun elegir(
        candidatos: List<Candidato>,
        p: Peticion,
        pref: Preferencias = PreferenciasAparato.actual,
        grupoPreferido: String? = null,
        /** Los servicios, por prioridad. Vacío, el orden no cuenta. */
        orden: List<Servicio> = emptyList(),
        /** Copias que ya no se pueden elegir (fallaron) y que aún cuentan lo que dicen de su fichero. En castellano no hacen falta. */
        saben: List<Candidato> = emptyList(),
    ): Eleccion {
        if (pref.contenido != IdiomaContenido.CASTELLANO) return SelectorPorContenido.elegir(candidatos, p, pref, grupoPreferido, orden, saben)
        val puesto = { x: Puntuado -> puesto(x.candidato.servicio, orden) }
        if (p.anime) return elegirAnime(candidatos, p, pref, grupoPreferido, puesto)
        val validos = candidatos
            .filter { ClasificadorIdioma.puedeSerEspanol(it) && !apartado(it, p) }
            .mapNotNull { c -> analizar(c, p, pref)?.let { Puntuado(c, it.idioma, it.calidad, it.puntos, pref.contenido, confirmado = it.confirmado, enMaxima = enMaxima(it.calidad, p, pref)) } }
            .filter { !it.calidad.camara }
            // Lo demás solo lleva Dolby Vision: en «Cambiar enlace», sus filas avisan si el aparato no puede con él.
            .map { it.copy(excesos = if (it.idioma in CASTELLANO) excesosDe(it, p, pref) else soloDolbyVision(it, pref)) }
        validos.forEach { x ->
            x.candidato.enlace?.let { s -> RegistroIdioma.recordar(listOf(s.url, s.filename), x.idioma, pref.contenido) }
        }
        val alcanzaMinimo = { x: Puntuado -> (x.calidad.alto ?: 0) >= pref.altoMinimo }
        val porPuntos = porPuntos(pref)

        val (cacheados, sinConfirmar) = validos.filter { it.idioma in CASTELLANO && alcanzaMinimo(it) && it.candidato.enCache }
            .sortedWith(porPuntos).partition { it.confirmado }
        val (elegiblesPorPuntos, reserva) = cacheados.partition { excesos(it, p, pref) == 0 }
        val elegibles = elegiblesPorPuntos.sortedBy(puesto)
        val pesados = reserva.sortedWith(compareBy(puesto).thenBy { excesos(it, p, pref) }.then(porPuntos))
        val dudosos = validos.filter { it.idioma in EN_DUDA && alcanzaMinimo(it) }
            .sortedWith(compareByDescending<Puntuado> { it.candidato.enCache }.then(porPuntos))
        val noCacheados = validos.filter { it.idioma in CASTELLANO && alcanzaMinimo(it) && !it.candidato.enCache }.sortedWith(porPuntos)
        // Regla común, sección 4 bis: con algún castellano (seguro o probable), la lista solo enseña eso.
        val seguros = elegibles + pesados + sinConfirmar + noCacheados

        if (elegibles.isNotEmpty()) {
            // El grupo del episodio anterior gana solo dentro del servicio que toca.
            val delGrupo = grupoPreferido?.let { g -> elegibles.firstOrNull { it.candidato.bingeGroup == g && puesto(it) == puesto(elegibles.first()) } }
            return Eleccion.Elegido(delGrupo ?: elegibles.first(), seguros, dudosos)
        }
        // Todo lo castellano se pasa de lo que aguanta el aparato: mejor intentarlo que no reproducir nada.
        if (pesados.isNotEmpty()) return Eleccion.Elegido(pesados.first(), seguros, dudosos, cabe = false)
        // Ningún castellano llega al mínimo, ni en caché ni sin ella (series y películas antiguas): el mejor que haya
        // por debajo, en caché y confirmado, con su calidad tal cual en la línea. Nunca con la película aún en cines (lo
        // de poca calidad de un estreno suele ser una grabación de sala sin decirlo).
        val bajos = validos.filter { it.idioma in CASTELLANO && !alcanzaMinimo(it) && it.candidato.enCache && it.confirmado }
            .sortedWith(compareByDescending<Puntuado> { it.calidad.alto ?: 0 }.then(porPuntos).thenBy(puesto))
        val algunoAlMinimo = validos.any { it.idioma in CASTELLANO && alcanzaMinimo(it) }
        if (bajos.isNotEmpty() && !algunoAlMinimo && p.estrenadaEnCasa != false) {
            val delGrupo = grupoPreferido?.let { g ->
                bajos.firstOrNull { it.candidato.bingeGroup == g && it.calidad.alto == bajos.first().calidad.alto && puesto(it) == puesto(bajos.first()) }
            }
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
        if (seguros.isEmpty() && !castellano) return Eleccion.SinEleccion(motivo, dudosos, versionOriginal(candidatos, p, pref, puesto))
        // Hay castellano que no se puede poner solo (por debajo del mínimo, aún en cines): solo eso, por si acaso.
        val porDebajo = validos.filter { it.idioma in CASTELLANO && !alcanzaMinimo(it) }
            .sortedWith(compareByDescending<Puntuado> { it.calidad.alto ?: 0 }.then(porPuntos).thenBy(puesto))
        return Eleccion.SinEleccion(motivo, seguros + porDebajo, enDuda = dudosos)
    }

    /**
     * Anime: audio japonés, ≥ mínimo y en caché; nunca un doblaje sin japonés. A igual calidad gana
     * la que trae subtítulos en español dentro. La lista lleva primero las elegibles, luego las que faltan en caché y al
     * final los doblajes al castellano (tele, 72fc4e7). Con «Audio del anime» en castellano, gana la mejor de las que
     * traen audio castellano (japonés y castellano, o el doblaje) que valga con las reglas de siempre; sin ninguna, lo de
     * siempre.
     */
    private fun elegirAnime(
        candidatos: List<Candidato>, p: Peticion, pref: Preferencias, grupoPreferido: String?, puesto: (Puntuado) -> Int,
    ): Eleccion {
        val validos = candidatos.asSequence()
            .filter { !apartado(it, p) }
            .mapNotNull { c -> analizarAnime(c, p, pref)?.let { Puntuado(c, Idioma.JAPONES, it.calidad, it.puntos, pref.contenido, anime = true, enMaxima = enMaxima(it.calidad, p, pref)) } }
            .filter { !it.calidad.camara && (it.calidad.alto ?: 0) >= pref.altoMinimo }
            .sortedWith(porPuntos(pref))
            .toList()
        val (cacheados, noCacheados) = validos.partition { it.candidato.enCache }
        // En anime no hay techo de bitrate (nunca lo hubo): solo cuenta lo que el aparato decodifica.
        val (elegiblesPorPuntos, reserva) = cacheados.partition { excesos(it, p, pref, red = false) == 0 }
        val elegibles = elegiblesPorPuntos.sortedBy(puesto)
        // Los doblajes al castellano sin japonés van al final de «Cambiar enlace», para quien los quiera (tele, 72fc4e7):
        // solos, solo con «Audio del anime» en castellano.
        val doblajes = doblajesCastellano(candidatos, p, pref).sortedWith(compareBy(puesto).then(porPuntos(pref)))
        val lista = elegibles + reserva.sortedWith(compareBy(puesto).thenBy { excesos(it, p, pref, red = false) }) + noCacheados + doblajes
        if (pref.audioAnime == AudioDelAnime.CASTELLANO) {
            val castellanas = (elegibles.filter { LineasFuente.traeCastellano(it.candidato) } + doblajes.filter { excesos(it, p, pref, red = false) == 0 })
                // Con audio castellano los subtítulos no hacen falta: entre esas, sin los puntos que dan.
                .sortedWith(compareBy(puesto).then(porPuntos(pref) { it.puntos % PUNTOS_SUBS_ESPANOL }))
            if (castellanas.isNotEmpty()) {
                val delGrupo = grupoPreferido?.let { g ->
                    castellanas.firstOrNull { it.candidato.bingeGroup == g && puesto(it) == puesto(castellanas.first()) }
                }
                return Eleccion.Elegido(delGrupo ?: castellanas.first(), lista)
            }
        }
        if (elegibles.isEmpty() && reserva.isNotEmpty()) return Eleccion.Elegido(lista.first(), lista, cabe = false)
        if (elegibles.isNotEmpty()) {
            // El grupo del episodio anterior gana solo si no pierde los subtítulos en español de la mejor, y dentro del
            // servicio que toca.
            val conSubs = { x: Puntuado -> x.puntos >= PUNTOS_SUBS_ESPANOL }
            val delGrupo = grupoPreferido?.let { g ->
                elegibles.firstOrNull {
                    puesto(it) == puesto(elegibles.first()) && it.candidato.bingeGroup == g && (conSubs(it) || !conSubs(elegibles.first()))
                }
            }
            return Eleccion.Elegido(delGrupo ?: elegibles.first(), lista)
        }
        return Eleccion.SinEleccion(if (noCacheados.isNotEmpty()) Motivo.SOLO_NO_CACHEADO else Motivo.SIN_CALIDAD, lista)
    }

    private fun apartado(c: Candidato, p: Peticion) = ListaNegraFuentes.contiene(c, IdiomaContenido.CASTELLANO, p.temporada, p.episodio)

    /** En anime, los subtítulos en español dentro mandan sobre la calidad: sin ellos casi nunca hay castellano. */
    internal const val PUNTOS_SUBS_ESPANOL = 10_000

    /** Anime doblado al castellano sin japonés: en caché, ≥ mínimo, del título y no latino ni chino (tele, 72fc4e7). */
    private fun doblajesCastellano(candidatos: List<Candidato>, p: Peticion, pref: Preferencias): List<Puntuado> =
        candidatos.asSequence()
            .filter { it.enCache && !apartado(it, p) && pref.reglas.audioAnime(it) == AudioAnime.SOLO_DOBLAJE }
            .filter { !ClasificadorAnime.china(it) && validoParaAnime(it, p) }
            .mapNotNull { c ->
                // Solo el castellano seguro (regla común, sección 3), con lo comprobado al reproducir y el título de España: en
                // anime el probable no vale, porque «SPA» o «ESP» sueltos casi siempre son subtítulos.
                val idioma = (ComprobacionesIdioma.idioma(c, pref.contenido, enEspanol = false) ?: pref.reglas.idiomaDoblajeAnime(c, p.titulos)).takeIf { it == Idioma.CASTELLANO_SEGURO }
                    ?: return@mapNotNull null
                val q = ClasificadorCalidad.clasificar(c)
                if (q.camara || (q.alto ?: 0) < pref.altoMinimo) return@mapNotNull null
                val puntos = (pref.puntosAlto[q.alto] ?: 0) + (pref.puntosHdr[q.hdr] ?: 0) + pref.puntosDeSonido(q.audio, q.tipo) +
                    (pref.puntosTipo[q.tipo] ?: 0)
                Puntuado(c, idioma, q, puntos, pref.contenido, anime = true, enMaxima = enMaxima(q, p, pref))
            }
            .toList()

    /**
     * Anime: los enlaces rara vez llevan año, así que «sin confirmar» vale, salvo con la película aún en cines: ahí,
     * como en el resto, solo lo confirmado. Los homónimos no cuentan: en las pruebas, exigir año en
     * una película de anime dejaba fuera los fansubs japoneses y elegía un doblaje inglés.
     */
    internal fun validoParaAnime(c: Candidato, p: Peticion): Boolean = when (ValidadorTitulo.comprobar(c, p)) {
        Confirmacion.CONFIRMADO -> true
        Confirmacion.SIN_CONFIRMAR -> p.estrenadaEnCasa != false
        Confirmacion.DESCARTADO -> false
    }

    /** null si no vale para anime (solo doblaje, china o de otro título). Se recuerda como [analizar]. */
    private fun analizarAnime(c: Candidato, p: Peticion, pref: Preferencias): Analisis? {
        val clave = "anime|${p.hashCode()}|${pref.hashCode()}|${c.addon}|${c.enCache}|${c.bytes}|${c.texto}"
        synchronized(memoria) { if (memoria.containsKey(clave)) return memoria[clave] }
        val analisis = if (pref.reglas.audioAnime(c) == AudioAnime.SOLO_DOBLAJE || ClasificadorAnime.china(c) ||
            !validoParaAnime(c, p)
        ) {
            null
        } else {
            val q = ClasificadorCalidad.clasificar(c)
            val puntos = (pref.puntosAlto[q.alto] ?: 0) + (pref.puntosHdr[q.hdr] ?: 0) + pref.puntosDeSonido(q.audio, q.tipo) +
                (pref.puntosTipo[q.tipo] ?: 0) + (if (pref.reglas.puestoSubtitulosAnime(c) > 0) PUNTOS_SUBS_ESPANOL else 0)
            Analisis(Idioma.JAPONES, q, puntos)
        }
        synchronized(memoria) { memoria[clave] = analisis }
        return analisis
    }

    /** Solo cuando no hay nada en castellano: enlaces sin español, válidos, ≥ mínimo, en caché y en la red. */
    private fun versionOriginal(candidatos: List<Candidato>, p: Peticion, pref: Preferencias, puesto: (Puntuado) -> Int): List<Puntuado> =
        candidatos.asSequence()
            .filter { it.enCache && !ClasificadorIdioma.puedeSerEspanol(it) && !apartado(it, p) }
            .mapNotNull { c -> analizar(c, p, pref)?.let { Puntuado(c, it.idioma, it.calidad, it.puntos, pref.contenido, enMaxima = enMaxima(it.calidad, p, pref)) } }
            .filter { it.idioma == Idioma.SIN_ESPANOL && !it.calidad.camara && (it.calidad.alto ?: 0) >= pref.altoMinimo }
            .map { it.copy(excesos = soloDolbyVision(it, pref)) }
            .sortedWith(compareBy(puesto).then(porPuntos(pref)))
            .toList()
            .also { recordarOriginal(it, pref) }

    /**
     * Para la pista con la que empieza un enlace de versión original ([app.balootv.cerebro.reproduccion.PistasDelVideo.laOriginal]). Solo
     * por su dirección, porque otro enlace con el mismo fichero puede decir más.
     */
    internal fun recordarOriginal(enlaces: List<Puntuado>, pref: Preferencias) = enlaces.forEach { x ->
        x.candidato.enlace?.let { s -> RegistroIdioma.recordar(listOf(s.url), x.idioma, pref.contenido) }
    }

    private fun analizar(c: Candidato, p: Peticion, pref: Preferencias): Analisis? {
        // Lo comprobado al reproducir cambia el idioma: va en la clave.
        val clave = "${p.hashCode()}|${pref.hashCode()}|${c.addon}|${c.enCache}|${c.bytes}|${ComprobacionesIdioma.de(c, pref.contenido)}|${c.texto}"
        synchronized(memoria) { if (memoria.containsKey(clave)) return memoria[clave] }
        val confirmacion = ValidadorTitulo.comprobar(c, p)
        val analisis = if (confirmacion == Confirmacion.DESCARTADO) null else puntuar(c, p, pref).let {
            Analisis(it.idioma, it.calidad, it.puntos, confirmacion == Confirmacion.CONFIRMADO)
        }
        synchronized(memoria) { memoria[clave] = analisis }
        return analisis
    }

    /** El lugar de [servicio] en el [orden]: el que no se sabe va con el primero, y el que no está puesto, el último. */
    internal fun puesto(servicio: Servicio?, orden: List<Servicio>): Int =
        if (servicio == null) 0 else orden.indexOf(servicio).let { if (it < 0) orden.size else it }

    internal fun enMaxima(q: Calidad, p: Peticion, pref: Preferencias): EnMaxima? =
        if (pref.calidad != CalidadAutomatica.MAXIMA) null
        else EnMaxima(pref.puntosAlto[q.alto] ?: 0, pref.puestoDeCopia(q, p.duracionMin), pref.puntosDeSonido(q.audio, q.tipo))

    internal fun porPuntos(pref: Preferencias, puntos: (Puntuado) -> Int = { it.puntos }): Comparator<Puntuado> =
        porPuntos(pref.calidad == CalidadAutomatica.MAXIMA, puntos)

    /**
     * Más puntos primero. En [maxima], antes de los puntos manda la resolución y, a igual resolución, lo que no se ha vuelto a
     * comprimir ([Preferencias.puestoDeCopia]); a puntos iguales, la de más tamaño. En anime, los subtítulos en español siguen
     * por delante de todo.
     */
    internal fun porPuntos(maxima: Boolean, puntos: (Puntuado) -> Int = { it.puntos }): Comparator<Puntuado> {
        if (!maxima) return compareByDescending(puntos)
        return compareByDescending<Puntuado> { puntos(it) >= PUNTOS_SUBS_ESPANOL }
            .thenByDescending { it.enMaxima?.resolucion ?: 0 }
            .thenByDescending { it.enMaxima?.copia ?: 0 }
            .thenByDescending(puntos)
            .thenByDescending { it.calidad.bytes ?: 0L }
    }

    /**
     * Cuántos límites del aparato pasa [x]: resolución, Dolby Vision y, con [red], bitrate (solo con «Calidad
     * automática» en Equilibrada). 0, si lo aguanta todo.
     */
    private fun excesos(x: Puntuado, p: Peticion, pref: Preferencias, red: Boolean = true): Int = excesosDe(x, p, pref, red).size

    internal fun excesosDe(x: Puntuado, p: Peticion, pref: Preferencias, red: Boolean = true): Set<Exceso> =
        buildSet {
            if ((x.calidad.alto ?: 0) > pref.altoMaximo) add(Exceso.RESOLUCION)
            if (!pref.dolbyVision && x.calidad.hdr == Hdr.DV) add(Exceso.DOLBY_VISION)
            if (red && pref.calidad == CalidadAutomatica.EQUILIBRADA && (mbps(x, p)?.let { it > pref.mbpsMaximo } ?: false)) add(Exceso.PESO)
        }

    internal fun soloDolbyVision(x: Puntuado, pref: Preferencias): Set<Exceso> =
        if (!pref.dolbyVision && x.calidad.hdr == Hdr.DV) setOf(Exceso.DOLBY_VISION) else emptySet()

    private fun mbps(x: Puntuado, p: Peticion): Double? = mbpsMedios(x.calidad.bytes, p.duracionMin)

    fun puntuar(c: Candidato, p: Peticion, pref: Preferencias = PreferenciasAparato.actual): Puntuado {
        if (pref.contenido != IdiomaContenido.CASTELLANO) return SelectorPorContenido.puntuar(c, p, pref)
        // Lo comprobado al reproducir (las pistas de verdad) manda sobre lo que dice el texto.
        val idioma = ComprobacionesIdioma.idioma(c, pref.contenido, enEspanol = false) ?: ClasificadorIdioma.clasificar(c, p.titulos, pref.contenido)
        val q = ClasificadorCalidad.clasificar(c)
        val puntos = (pref.puntosAlto[q.alto] ?: 0) +
            (pref.puntosHdr[q.hdr] ?: 0) +
            pref.puntosDeSonido(q.audio, q.tipo) +
            (pref.puntosTipo[q.tipo] ?: 0) +
            (if (idioma in CASTELLANO) pref.puntosCastellanoSeguro else 0) +
            puntosDeOrigen(c, pref)
        return Puntuado(c, idioma, q, puntos, pref.contenido, anime = p.anime, enMaxima = enMaxima(q, p, pref))
    }

    /** Lo que suma venir de un origen de confianza. Son de publicaciones de España, así que solo cuentan en castellano. */
    internal fun puntosDeOrigen(c: Candidato, pref: Preferencias): Int =
        if (pref.reglas.cuentaOrigenes && (pref.origenesConfianza ?: Origenes.actual.confianza).any { c.normalizado.contains(it) }) pref.puntosOrigenConfianza else 0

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
     * «Cambiar enlace» ([ListasFuentes.sonido]), también en anime y en lo que está en duda: la pantalla de carga y la
     * lista dicen lo mismo. [audio], el de verdad si ya se sabe.
     */
    internal fun linea(p: Puntuado, audio: String? = null): String {
        val f = formato(p)
        val imagen = listOfNotNull(f.resolucion, f.hdrLargo).joinToString(" ").ifEmpty { null }
        return listOfNotNull(imagen, audio ?: ListasFuentes.sonido(p, f), p.calidad.bytes?.let(::tamano)).joinToString(" · ")
    }

    /** El idioma que se dice de un enlace. El castellano seguro y el probable se dicen igual. */
    internal enum class Nombre {
        CASTELLANO, LATINO, ESPANOL, ORIGINAL, JAPONES, JAPONES_Y_LATINO, OTROS, POR_CONFIRMAR;

        val texto: String
            get() = with(Frases.pistas) {
                when (this@Nombre) {
                    CASTELLANO -> castellano
                    LATINO -> latino
                    ESPANOL -> espanol
                    ORIGINAL -> versionOriginal
                    JAPONES -> japones
                    JAPONES_Y_LATINO -> japonesYLatino
                    OTROS -> otrosIdiomas
                    POR_CONFIRMAR -> idiomaPorConfirmar
                }
            }
    }

    internal fun nombre(p: Puntuado): Nombre = when {
        p.idioma == Idioma.JAPONES -> Nombre.JAPONES
        p.idioma == Idioma.JAPONES_CASTELLANO -> Nombre.JAPONES_Y_LATINO
        p.idioma == Idioma.DUDOSO -> Nombre.POR_CONFIRMAR
        p.contenido == IdiomaContenido.VERSION_ORIGINAL -> if (p.veredicto == Veredicto.BUENO) Nombre.ORIGINAL else Nombre.OTROS
        p.idioma == Idioma.SIN_ESPANOL -> Nombre.ORIGINAL
        // En castellano, el latino solo sale en la lista cuando sus pistas lo han dicho y se eligió a mano (ComprobacionesIdioma).
        p.idioma == Idioma.LATINO -> if (p.originalEnEspanol) Nombre.ESPANOL else Nombre.LATINO
        else -> Nombre.CASTELLANO
    }

    /** El códec que cuenta con ese idioma: solo con el que se busca, con el castellano y con el japonés. Null si no se dice. */
    internal fun codec(p: Puntuado): Audio? = p.calidad.audio.takeIf {
        it != Audio.OTRO && when (nombre(p)) {
            Nombre.CASTELLANO, Nombre.JAPONES, Nombre.JAPONES_Y_LATINO -> true
            Nombre.ORIGINAL, Nombre.LATINO, Nombre.ESPANOL -> p.contenido != IdiomaContenido.CASTELLANO && p.veredicto == Veredicto.BUENO
            Nombre.OTROS, Nombre.POR_CONFIRMAR -> false
        }
    }

    /**
     * Lo que enseña la lista de una fuente, por partes. Con el idioma que se busca y con el castellano el códec solo va si el nombre
     * lo atribuye sin duda a esa pista ([ClasificadorCalidad.audioEtiqueta]); si no, «Castellano» a secas. Solo cambia el
     * texto: el orden, la elección y las repetidas siguen con [codec].
     */
    internal fun formato(p: Puntuado): Formato {
        val nombre = nombre(p)
        val c = p.candidato
        val audio = when (nombre) {
            Nombre.CASTELLANO -> ClasificadorCalidad.audioEtiqueta(c)
            // Obra original en español: su pista la dicen las mismas palabras que al castellano.
            Nombre.ESPANOL, Nombre.ORIGINAL -> if (codec(p) == null) null else ClasificadorCalidad.audioEtiqueta(c)
            Nombre.LATINO -> if (codec(p) == null) null else ClasificadorCalidad.audioEtiquetaLatino(c)
            else -> codec(p)
        }
        val alto = p.calidad.alto
        val resolucion = when (alto) { 2160 -> "4K"; null -> null; else -> "${alto}p" }
        return Formato(resolucion, p.calidad.hdr, (if (nombre == Nombre.OTROS) unicoIdioma(c) else null) ?: nombre.texto, nombreAudio(audio))
    }

    /** El idioma que nombra un enlace de la reserva de la versión original, si nombra uno solo: «Francés». */
    private fun unicoIdioma(c: Candidato): String? = IdiomasDelNombre.leer(c.texto, TitulosTmdb()).idiomas.singleOrNull()?.let { codigo ->
        val nombre = Frases.formatos.idioma(codigo)
        nombre.takeIf { codigo != MarcasOriginal.OTRO && it.isNotBlank() && !it.equals(codigo, ignoreCase = true) }
    }

    private fun nombreAudio(a: Audio?): String? = when (a) {
        Audio.AC3 -> "AC-3"; Audio.DTS -> "DTS"; Audio.EAC3 -> "E-AC-3"; Audio.TRUEHD -> "TrueHD"
        Audio.DTSHD -> "DTS-HD"; Audio.AAC -> "AAC"; Audio.OTRO, null -> null
    }

    internal fun tamano(bytes: Long): String = Frases.formatos.gigas(bytes / 1e9)
}
