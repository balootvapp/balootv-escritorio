package app.balootv.cerebro.fuentes

import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.servicio.Servicio

/**
 * Elige el enlace cuando el contenido se busca en latino o en versión original. Es el selector de Android TV (`SelectorBalooTV.kt`,
 * d5cc04fe) sin lo del castellano, que sigue en [SelectorBalooTV] con las reglas de siempre.
 *
 * Qué es bueno, qué está en duda y qué queda de reserva lo dicen las [ReglasContenido]. Solo lo bueno se elige solo, del título
 * pedido, preparado y a `altoMinimo` o más; por debajo, solo si no hay otra cosa. La reserva (el castellano buscando latino, los demás
 * idiomas en versión original) nunca se elige sola.
 */
internal object SelectorPorContenido {

    /** Resultado de clasificar un enlace; null si no es del título pedido. Se recuerda entre llamadas. */
    private data class Analisis(
        val idioma: Idioma,
        val calidad: Calidad,
        val puntos: Int,
        val confirmado: Boolean = true,
        /** La fila de [TablaIdioma] que decidió el idioma. En anime no hay. */
        val regla: String = "",
        val sinElPrincipal: Boolean = false,
    )

    /** Lo que se sabe de un fichero por la fuente que más dice de él, y cuál es. */
    private class Sabido(val decision: Decision, val segun: Candidato)

    private val memoria = object : LinkedHashMap<String, Analisis?>(512, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Analisis?>?) = size > 4000
    }

    fun limpiarMemoria() = synchronized(memoria) { memoria.clear() }

    /** [saben]: copias que ya no se pueden elegir, pero que cuentan lo que saben de su fichero. */
    fun elegir(
        candidatos: List<Candidato>, p: Peticion, pref: Preferencias, grupoPreferido: String?, orden: List<Servicio>, saben: List<Candidato>,
    ): Eleccion {
        if (p.anime) return elegirAnime(candidatos, p, pref, grupoPreferido, orden)
        if (pref.contenido == IdiomaContenido.VERSION_ORIGINAL) return elegirOriginal(candidatos, p, pref, grupoPreferido, orden, saben)
        val juntas = juntarFuentes((candidatos + saben).distinct(), p, pref)
        return entre(validos(candidatos, p, pref, juntas), p, pref, grupoPreferido, orden) { versionOriginal(candidatos, p, pref, orden, juntas) }
    }

    /**
     * Elige en versión original. Es la única que no puede descartar nada por el nombre, porque lo normal es que no diga el idioma,
     * así que para no analizar cientos de enlaces, en este orden,
     * 1. fuera, antes de analizarlo, lo que no dice 1080p o más ([diceDefinicion]), salvo que no haya otra cosa;
     * 2. las copias de un mismo fichero se analizan una vez ([unaPorFichero]);
     * 3. para elegir solo se mira lo que está preparado y, de eso, primero lo que dice 4K ([masPuntosQueNadie]). Lo demás, cuando alguien
     *    pide la lista o si no hay nada bueno preparado.
     */
    private fun elegirOriginal(
        candidatos: List<Candidato>, p: Peticion, pref: Preferencias, grupoPreferido: String?, orden: List<Servicio>, saben: List<Candidato>,
    ): Eleccion {
        val altos = candidatos.filter(::diceDefinicion)
        val unicos = unaPorFichero((altos + saben).distinct(), p.titulos)
        fun elegidos(lista: List<Candidato>, copias: Map<String, Lazy<Candidato>> = unicos) = validos(lista, p, pref, copias)
        fun decidir(validos: List<Puntuado>) = entre(validos, p, pref, grupoPreferido, orden) { emptyList() }

        val (preparados, sinPreparar) = altos.partition { it.enCache }
        val (en4k, resto) = preparados.partition { pref.altoMaximo >= 2160 && EN_4K.containsMatchIn(it.texto) }
        var buenos = elegidos(en4k)
        var pendientes = resto
        var eleccion = decidir(buenos)
        if (!masPuntosQueNadie(eleccion, resto, grupoPreferido, orden)) {
            buenos = buenos + elegidos(resto)
            pendientes = emptyList()
            eleccion = decidir(buenos)
        }
        if (eleccion is Eleccion.Elegido && (eleccion.mejor.calidad.alto ?: 0) >= pref.altoMinimo) {
            val entera by lazy { decidir(buenos + elegidos(pendientes + sinPreparar)) }
            return eleccion.copy(lista = AlPedirla { entera.lista }, enDuda = AlPedirla { entera.enDuda })
        }
        val todos = buenos + elegidos(sinPreparar)
        val hayBuenos = todos.any { pref.reglas.veredicto(it.idioma) == Veredicto.BUENO && (it.calidad.alto ?: 0) >= pref.altoMinimo }
        return decidir(if (hayBuenos) todos else todos + elegidos(candidatos.filterNot(::diceDefinicion), emptyMap()))
    }

    /**
     * Si [e] ya no la puede mejorar nada de [resto], que no dice 4K, porque la resolución suma más que todo lo demás junto
     * ([Preferencias.puntosAlto]). No vale si allí hay algo de un servicio que va antes o de la publicación del episodio anterior, que
     * ganan sin mirar los puntos, ni si a [e] le puede ganar uno que nombre la lengua principal ([Puntuado.sinElPrincipal]).
     */
    private fun masPuntosQueNadie(e: Eleccion, resto: List<Candidato>, grupoPreferido: String?, orden: List<Servicio>): Boolean {
        val mejor = (e as? Eleccion.Elegido)?.takeIf { it.cabe && (it.mejor.calidad.alto ?: 0) >= 2160 }?.mejor?.takeIf { !it.sinElPrincipal }?.candidato ?: return false
        if (grupoPreferido != null && mejor.bingeGroup != grupoPreferido && resto.any { it.bingeGroup == grupoPreferido }) return false
        val suyo = SelectorBalooTV.puesto(mejor.servicio, orden)
        return resto.none { SelectorBalooTV.puesto(it.servicio, orden) < suyo }
    }

    /** Una lista que se calcula si alguien la mira, y así quien solo quiere el elegido no paga lo demás. */
    private class AlPedirla(calcular: () -> List<Puntuado>) : AbstractList<Puntuado>() {
        private val lista by lazy(calcular)
        override val size: Int get() = lista.size
        override fun get(index: Int): Puntuado = lista[index]
    }

    private val EN_4K = Regex("""\b(?:2160p|4k|uhd)""", RegexOption.IGNORE_CASE)
    private val DEFINICION = Regex("""\b(?:2160p|4k|uhd)|\b1080[pi]\b""", RegexOption.IGNORE_CASE)

    /** Dice 1080p o más, como lo lee [ClasificadorCalidad]. Sin normalizar el texto, que es lo que cuesta. */
    private fun diceDefinicion(c: Candidato): Boolean = DEFINICION.containsMatchIn(c.texto)

    /** De cada fichero que llega por varias fuentes, la copia que se analiza ([laQueMasSabe]). Se decide cuando hace falta. */
    private fun unaPorFichero(candidatos: List<Candidato>, titulos: TitulosTmdb): Map<String, Lazy<Candidato>> =
        candidatos.filter { it.publicacion != null }.groupBy { it.publicacion!! }.mapValues { (_, copias) -> lazy { laQueMasSabe(copias, titulos) } }

    /**
     * La que dice qué pistas lleva. Si no lo dice ninguna, la que decide una fila de antes en [TablaIdioma], como al juntar las del
     * latino, porque con el nombre más largo mandaba una que no decía nada sobre otra con la bandera de España. A igual fila, la que
     * nombra la lengua principal del rodaje y, si no, la más larga.
     */
    private fun laQueMasSabe(copias: List<Candidato>, titulos: TitulosTmdb): Candidato {
        val conPistas = copias.filter { PISTAS in it.texto }
        val largas = conPistas.ifEmpty { copias }.sortedByDescending { it.texto.length }
        if (conPistas.isNotEmpty() || largas.size == 1) return largas.first()
        return largas.distinctBy { it.texto }.map { it to ClasificadorIdioma.decidir(it, titulos, IdiomaContenido.VERSION_ORIGINAL) }
            .minWith(compareBy({ TablaIdioma.puesto(it.second.regla) }, { it.second.sinElPrincipal })).first
    }

    private const val PISTAS = "🎙"

    /** En versión original, los enlaces del título pedido, cada uno con el análisis de la copia de su fichero que toca. Suyo es el tamaño. */
    private fun validos(candidatos: List<Candidato>, p: Peticion, pref: Preferencias, unicos: Map<String, Lazy<Candidato>>): List<Puntuado> =
        candidatos.filter { !apartado(it, p, pref) }.mapNotNull { c ->
            val unica = c.publicacion?.let(unicos::get)?.value?.takeIf { it != c }
            val suyo = unica?.let { analizar(it, p, pref) }
            val a = suyo?.let { it.copy(calidad = it.calidad.copy(bytes = c.bytes ?: it.calidad.bytes)) } ?: analizar(c, p, pref)
            a?.let { terminar(puntuado(c, it, null, pref).copy(segun = unica?.takeIf { suyo != null }), p, pref) }
        }.also { recordar(it, pref) }.filter { !it.calidad.camara }

    /** En latino, los enlaces del título pedido que pueden valer, por su nombre o por lo que otra fuente sabe de su fichero ([juntas]). */
    @JvmName("validosJuntos")
    private fun validos(candidatos: List<Candidato>, p: Peticion, pref: Preferencias, juntas: Map<String, Sabido>): List<Puntuado> {
        val reglas = pref.reglas
        val puedeValer = reglas.filtro(p.titulos)
        fun vale(c: Candidato) = puedeValer(c) || juntas[c.publicacion]?.let { reglas.veredicto(it.decision.idioma) != Veredicto.FUERA } ?: false ||
            ComprobacionesIdioma.de(c, pref.contenido) != null
        return candidatos.filter { vale(it) && !apartado(it, p, pref) }
            .mapNotNull { c -> analizar(c, p, pref)?.let { terminar(puntuado(c, it, juntas[c.publicacion], pref), p, pref) } }
            .also { recordar(it, pref) }
            .filter { !it.calidad.camara }
    }

    private fun recordar(validos: List<Puntuado>, pref: Preferencias) = validos.forEach { x ->
        x.candidato.enlace?.let { s -> RegistroIdioma.recordar(listOf(s.url, s.filename), x.idioma, pref.contenido) }
    }

    private fun apartado(c: Candidato, p: Peticion, pref: Preferencias) = ListaNegraFuentes.contiene(c, pref.contenido, p.temporada, p.episodio)

    /** Lo que se elige entre los [validos] y las listas que lo acompañan. [original]: lo que se ofrece si no hay nada en el idioma que se busca. */
    private fun entre(
        validos: List<Puntuado>, p: Peticion, pref: Preferencias, grupoPreferido: String?, orden: List<Servicio>, original: () -> List<Puntuado>,
    ): Eleccion {
        val reglas = pref.reglas
        val alcanzaMinimo = { x: Puntuado -> (x.calidad.alto ?: 0) >= pref.altoMinimo }
        val porPuntos = SelectorBalooTV.porPuntos(pref)
        val puesto = { x: Puntuado -> SelectorBalooTV.puesto(x.candidato.servicio, orden) }
        // Antes que el servicio y los puntos: rodada en catalán, un «Castellano» con mejor imagen puede ser el doblaje.
        val porPrincipal = compareBy<Puntuado> { it.sinElPrincipal }

        val seguros = validos.filter { reglas.veredicto(it.idioma) == Veredicto.BUENO }
        val (cacheados, sinConfirmar) = seguros.filter { alcanzaMinimo(it) && it.candidato.enCache }
            .sortedWith(porPuntos).partition { it.confirmado }
        val (elegiblesPorPuntos, sePasan) = cacheados.partition { it.excesos.isEmpty() }
        val elegibles = elegiblesPorPuntos.sortedWith(porPrincipal.thenBy(puesto).then(porPuntos))
        val pesados = sePasan.sortedWith(porPrincipal.thenBy(puesto).thenBy { it.excesos.size }.then(porPuntos))
        val noCacheados = seguros.filter { alcanzaMinimo(it) && !it.candidato.enCache }.sortedWith(porPuntos)
        // Por debajo del mínimo, al final de la lista. Con la película en cines, nunca.
        val bajos = if (p.estrenadaEnCasa == false) emptyList() else seguros
            .filter { !alcanzaMinimo(it) && it.candidato.enCache && it.confirmado }
            .sortedWith(porPrincipal.thenByDescending { it.calidad.alto ?: 0 }.then(porPuntos))
        val lista = elegibles + pesados + sinConfirmar + noCacheados + bajos
        val dudosos = validos.filter { reglas.veredicto(it.idioma) == Veredicto.EN_DUDA && alcanzaMinimo(it) }
            .sortedWith(compareBy<Puntuado> { it.puestoEnDuda }.thenByDescending { it.candidato.enCache }.then(porPuntos))
        val deReserva = validos.filter { reglas.veredicto(it.idioma) == Veredicto.RESERVA && alcanzaMinimo(it) }
            .sortedWith(compareByDescending<Puntuado> { it.candidato.enCache }.then(porPuntos))
        // En versión original la reserva también va plegada al final: los demás idiomas.
        val plegados = if (pref.contenido == IdiomaContenido.VERSION_ORIGINAL) dudosos + deReserva else dudosos

        if (lista.isNotEmpty()) {
            if (elegibles.isNotEmpty()) {
                // El grupo del episodio anterior gana solo dentro del servicio que toca.
                val delGrupo = grupoPreferido?.let { g -> elegibles.firstOrNull { it.candidato.bingeGroup == g && puesto(it) == puesto(elegibles.first()) } }
                return Eleccion.Elegido(delGrupo ?: elegibles.first(), lista, plegados)
            }
            // Todo lo bueno se pasa de lo que aguanta el aparato: mejor intentarlo que no reproducir nada.
            if (pesados.isNotEmpty()) return Eleccion.Elegido(pesados.first(), lista, plegados, cabe = false)
            if (bajos.isNotEmpty() && sinConfirmar.isEmpty() && noCacheados.isEmpty()) return Eleccion.Elegido(bajos.first(), lista, plegados)
            val motivo = when {
                p.estrenadaEnCasa == false -> Motivo.AUN_EN_CINES
                sinConfirmar.isNotEmpty() -> Motivo.SOLO_SIN_CONFIRMAR
                noCacheados.isNotEmpty() -> Motivo.SOLO_NO_CACHEADO
                else -> Motivo.SIN_CALIDAD
            }
            return Eleccion.SinEleccion(motivo, lista, enDuda = plegados)
        }
        // Nada en el idioma que se busca: lo que puede serlo, la reserva y, aparte, la versión original.
        val motivo = when {
            p.estrenadaEnCasa == false && (dudosos.isNotEmpty() || seguros.isNotEmpty() || deReserva.isNotEmpty()) -> Motivo.AUN_EN_CINES
            dudosos.isNotEmpty() -> Motivo.SOLO_DUDOSO
            seguros.isNotEmpty() -> Motivo.SIN_CALIDAD
            deReserva.isNotEmpty() -> Motivo.SOLO_LATINO
            else -> Motivo.SIN_CASTELLANO
        }
        return Eleccion.SinEleccion(motivo, dudosos + deReserva, original())
    }

    /**
     * Lo que se sabe de cada fichero que llega por varias fuentes, si alguna puede valer: manda la fila que va antes en
     * [TablaIdioma]. Un fichero solo tiene un audio, así que si una fuente dice «Latino» y otra no dice nada, es latino en las
     * dos. No cuenta lo que diga un enlace apartado o de otro título.
     */
    private fun juntarFuentes(candidatos: List<Candidato>, p: Peticion, pref: Preferencias): Map<String, Sabido> {
        if (!pref.reglas.juntaFuentes) return emptyMap()
        val puedeValer = pref.reglas.filtro(p.titulos)
        val salida = HashMap<String, Sabido>()
        candidatos.filter { it.publicacion != null }.groupBy { it.publicacion!! }.forEach { (publicacion, copias) ->
            if (copias.size < 2 || copias.none(puedeValer)) return@forEach
            copias.filterNot { apartado(it, p, pref) }
                .mapNotNull { c -> analizar(c, p, pref)?.let { c to it } }
                .minByOrNull { (_, a) -> TablaIdioma.puesto(a.regla) }
                ?.let { (c, a) -> salida[publicacion] = Sabido(Decision(a.idioma, a.regla), c) }
        }
        return salida
    }

    /** El enlace con su análisis. Con [junta], el idioma es el que se sabe por otra fuente del mismo fichero. */
    private fun puntuado(c: Candidato, a: Analisis, junta: Sabido?, pref: Preferencias): Puntuado {
        val regla = junta?.decision?.regla ?: a.regla
        val x = Puntuado(
            c, a.idioma, a.calidad, a.puntos, pref.contenido, pref.aplicacion, confirmado = a.confirmado,
            puestoEnDuda = TablaIdioma.puestoEnDuda(regla, pref.contenido), originalEnEspanol = regla == TablaIdioma.ORIGINAL_EN_ESPANOL,
            sinElPrincipal = a.sinElPrincipal, segun = junta?.segun?.takeIf { it != c },
        )
        return if (junta == null || junta.decision.regla == a.regla) x else conIdioma(x, junta.decision.idioma, pref)
    }

    /** [x] con otro [idioma]: cambian los puntos que da el idioma que se busca. */
    private fun conIdioma(x: Puntuado, idioma: Idioma, pref: Preferencias): Puntuado =
        x.copy(idioma = idioma, puntos = x.puntos + puntosIdioma(idioma, pref) - puntosIdioma(x.idioma, pref))

    private fun puntosIdioma(idioma: Idioma, pref: Preferencias): Int =
        if (pref.reglas.veredicto(idioma) == Veredicto.BUENO) pref.puntosCastellanoSeguro else 0

    /** Lo que ya se oyó al reproducirlo manda sobre el nombre, y después se apunta lo que se pasa del aparato. */
    private fun terminar(x: Puntuado, p: Peticion, pref: Preferencias): Puntuado {
        val enEspanol = p.titulos.idiomaOriginal == "es"
        val oido = ComprobacionesIdioma.idioma(x.candidato, pref.contenido, enEspanol)
        val y = if (oido == null || oido == x.idioma) x else conIdioma(x.copy(puestoEnDuda = 0, originalEnEspanol = enEspanol), oido, pref)
        return conLimites(y, p, pref)
    }

    private fun conLimites(x: Puntuado, p: Peticion, pref: Preferencias): Puntuado = x.copy(
        excesos = if (pref.reglas.veredicto(x.idioma) == Veredicto.BUENO) SelectorBalooTV.excesosDe(x, p, pref) else SelectorBalooTV.soloDolbyVision(x, pref),
        enMaxima = SelectorBalooTV.enMaxima(x.calidad, p, pref),
    )

    /**
     * Anime: audio japonés, ≥ mínimo y en caché; nunca un doblaje sin japonés, salvo con «Audio del anime» en doblado. El doblaje
     * pedido y los subtítulos que valen los dicen las [ReglasContenido]. La lista lleva primero las elegibles y luego las que faltan en
     * caché; si alguna trae subtítulos que valen, solo esas (y la elegida). En versión original «Audio del anime» no cuenta.
     */
    private fun elegirAnime(candidatos: List<Candidato>, p: Peticion, pref: Preferencias, grupoPreferido: String?, orden: List<Servicio>): Eleccion {
        val puesto = { x: Puntuado -> SelectorBalooTV.puesto(x.candidato.servicio, orden) }
        val porPuntos = SelectorBalooTV.porPuntos(pref)
        val excesos = { x: Puntuado -> SelectorBalooTV.excesosDe(x, p, pref, red = false).size }
        val validos = candidatos.filter { !apartado(it, p, pref) }
            .mapNotNull { c -> analizarAnime(c, p, pref)?.let { deAnime(c, it.idioma, it.calidad, it.puntos, p, pref) } }
            .filter { !it.calidad.camara && (it.calidad.alto ?: 0) >= pref.altoMinimo }
            .sortedWith(porPuntos)
        val (cacheados, noCacheados) = validos.partition { it.candidato.enCache }
        // En anime no hay techo de bitrate (nunca lo hubo): solo cuenta lo que el aparato decodifica.
        val (elegiblesPorPuntos, reserva) = cacheados.partition { excesos(it) == 0 }
        val elegibles = elegiblesPorPuntos.sortedBy(puesto)
        val doblajes = doblajes(candidatos, p, pref) { it == pref.reglas.confirmado }.sortedWith(compareBy(puesto).then(porPuntos))
        val lista = elegibles + reserva.sortedWith(compareBy(puesto).thenBy(excesos)) + noCacheados + doblajes
        val conSubs = { x: Puntuado -> x.puntos >= SelectorBalooTV.PUNTOS_SUBS_ESPANOL }
        fun limpia(mejor: Puntuado?): List<Puntuado> = if (validos.none(conSubs)) lista else lista.filter { conSubs(it) || it === mejor }
        if (pref.audioAnime == AudioDelAnime.CASTELLANO && pref.contenido != IdiomaContenido.VERSION_ORIGINAL) {
            // Primero lo que trae el doblaje, solo o con el japonés, sin el empuje de los subtítulos, que aquí no hacen falta.
            val doblados = (elegibles.filter { it.idioma == Idioma.JAPONES_CASTELLANO } + doblajes).filter { excesos(it) == 0 }
                .sortedWith(compareBy(puesto).then(SelectorBalooTV.porPuntos(pref) { it.puntos % SelectorBalooTV.PUNTOS_SUBS_ESPANOL }))
            if (doblados.isNotEmpty()) {
                val delGrupo = grupoPreferido?.let { g -> doblados.firstOrNull { puesto(it) == puesto(doblados.first()) && it.candidato.bingeGroup == g } }
                return Eleccion.Elegido(delGrupo ?: doblados.first(), doblados + noCacheados.filter { it.idioma == Idioma.JAPONES_CASTELLANO })
            }
        }
        if (elegibles.isEmpty() && reserva.isNotEmpty()) return Eleccion.Elegido(lista.first(), limpia(lista.first()), cabe = false)
        if (elegibles.isNotEmpty()) {
            // El grupo del episodio anterior gana solo si no pierde los subtítulos de la mejor, y dentro del servicio que toca.
            val delGrupo = grupoPreferido?.let { g ->
                elegibles.firstOrNull { puesto(it) == puesto(elegibles.first()) && it.candidato.bingeGroup == g && (conSubs(it) || !conSubs(elegibles.first())) }
            }
            val mejor = delGrupo ?: elegibles.first()
            return Eleccion.Elegido(mejor, limpia(mejor))
        }
        // Sin nada que enseñar, el doblaje de reserva (el castellano, buscando latino) se ofrece para ponerlo a mano.
        if (lista.isEmpty()) {
            val deReserva = doblajes(candidatos, p, pref) { pref.reglas.veredicto(it) == Veredicto.RESERVA }
            if (deReserva.isNotEmpty()) return Eleccion.SinEleccion(Motivo.SOLO_LATINO, deReserva.sortedWith(compareBy(puesto).then(porPuntos)))
        }
        return Eleccion.SinEleccion(if (noCacheados.isNotEmpty()) Motivo.SOLO_NO_CACHEADO else Motivo.SIN_CALIDAD, limpia(null))
    }

    private fun deAnime(c: Candidato, idioma: Idioma, q: Calidad, puntos: Int, p: Peticion, pref: Preferencias) =
        Puntuado(c, idioma, q, puntos, pref.contenido, pref.aplicacion, anime = true, enMaxima = SelectorBalooTV.enMaxima(q, p, pref))

    /** null si no vale para anime (solo doblaje, china o de otro título). Se recuerda como [analizar]. */
    private fun analizarAnime(c: Candidato, p: Peticion, pref: Preferencias): Analisis? = recordado("anime|", c, p, pref) {
        val reglas = pref.reglas
        if (reglas.audioAnime(c) == AudioAnime.SOLO_DOBLAJE || ClasificadorAnime.china(c) || !SelectorBalooTV.validoParaAnime(c, p)) return@recordado null
        val q = ClasificadorCalidad.clasificar(c)
        val subtitulos = reglas.puestoSubtitulosAnime(c)
        // Entre los subtítulos que valen, el puesto que les dan las reglas solo desempata.
        val puntos = puntosDeImagenYSonido(q, pref) + (pref.puntosTipo[q.tipo] ?: 0) +
            (if (subtitulos > 0) SelectorBalooTV.PUNTOS_SUBS_ESPANOL + subtitulos - 1 else 0)
        Analisis(if (reglas.traeDoblajeAnime(c)) Idioma.JAPONES_CASTELLANO else Idioma.JAPONES, q, puntos)
    }

    /** Anime doblado, sin japonés, en un idioma que [vale]: en caché, ≥ mínimo, del título y no chino. */
    private fun doblajes(candidatos: List<Candidato>, p: Peticion, pref: Preferencias, vale: (Idioma) -> Boolean): List<Puntuado> = candidatos
        .filter { it.enCache && !apartado(it, p, pref) && pref.reglas.audioAnime(it) == AudioAnime.SOLO_DOBLAJE }
        .filter { !ClasificadorAnime.china(it) && SelectorBalooTV.validoParaAnime(it, p) }
        .mapNotNull { c ->
            val idioma = ComprobacionesIdioma.idioma(c, pref.contenido, enEspanol = false) ?: pref.reglas.idiomaDoblajeAnime(c, p.titulos)
            if (!vale(idioma)) return@mapNotNull null
            val q = ClasificadorCalidad.clasificar(c)
            if (q.camara || (q.alto ?: 0) < pref.altoMinimo) return@mapNotNull null
            val puntos = puntosDeImagenYSonido(q, pref) + (if (pref.calidad == CalidadAutomatica.MAXIMA) pref.puntosTipo[q.tipo] ?: 0 else 0)
            deAnime(c, idioma, q, puntos, p, pref)
        }

    /** Solo cuando no hay nada en el idioma que se busca: enlaces sin español, válidos, ≥ mínimo, en caché y en la red. */
    private fun versionOriginal(candidatos: List<Candidato>, p: Peticion, pref: Preferencias, orden: List<Servicio>, juntas: Map<String, Sabido>): List<Puntuado> =
        candidatos.filter { it.enCache && !pref.reglas.puedeValer(it) && !apartado(it, p, pref) }
            .mapNotNull { c -> analizar(c, p, pref)?.let { conLimites(puntuado(c, it.copy(confirmado = true), juntas[c.publicacion], pref), p, pref) } }
            .filter { it.idioma == Idioma.SIN_ESPANOL && !it.calidad.camara && (it.calidad.alto ?: 0) >= pref.altoMinimo }
            .sortedWith(compareBy<Puntuado> { SelectorBalooTV.puesto(it.candidato.servicio, orden) }.then(SelectorBalooTV.porPuntos(pref)))
            .also { SelectorBalooTV.recordarOriginal(it, pref) }

    private fun analizar(c: Candidato, p: Peticion, pref: Preferencias): Analisis? = recordado("", c, p, pref) {
        val confirmacion = ValidadorTitulo.comprobar(c, p)
        if (confirmacion == Confirmacion.DESCARTADO) return@recordado null
        val decision = ClasificadorIdioma.decidir(c, p.titulos, pref.contenido)
        val x = puntuar(c, p, decision, pref)
        Analisis(x.idioma, x.calidad, x.puntos, confirmacion == Confirmacion.CONFIRMADO, decision.regla, decision.sinElPrincipal)
    }

    private inline fun recordado(tipo: String, c: Candidato, p: Peticion, pref: Preferencias, analizar: () -> Analisis?): Analisis? {
        val clave = "$tipo${p.hashCode()}|${pref.hashCode()}|${c.addon}|${c.enCache}|${c.bytes}|${c.texto}"
        synchronized(memoria) { if (memoria.containsKey(clave)) return memoria[clave] }
        val analisis = analizar()
        synchronized(memoria) { memoria[clave] = analisis }
        return analisis
    }

    /** Un enlace por su cuenta, con lo que ya se oyó de él. */
    fun puntuar(c: Candidato, p: Peticion, pref: Preferencias): Puntuado =
        terminar(puntuar(c, p, ClasificadorIdioma.decidir(c, p.titulos, pref.contenido), pref), p, pref)

    private fun puntuar(c: Candidato, p: Peticion, decision: Decision, pref: Preferencias): Puntuado {
        val q = ClasificadorCalidad.clasificar(c)
        val puntos = puntosDeImagenYSonido(q, pref) + (pref.puntosTipo[q.tipo] ?: 0) + puntosIdioma(decision.idioma, pref) + SelectorBalooTV.puntosDeOrigen(c, pref)
        return Puntuado(
            c, decision.idioma, q, puntos, pref.contenido, pref.aplicacion, anime = p.anime,
            puestoEnDuda = TablaIdioma.puestoEnDuda(decision.regla, pref.contenido),
            originalEnEspanol = decision.regla == TablaIdioma.ORIGINAL_EN_ESPANOL, sinElPrincipal = decision.sinElPrincipal,
        )
    }

    private fun puntosDeImagenYSonido(q: Calidad, pref: Preferencias): Int =
        (pref.puntosAlto[q.alto] ?: 0) + (pref.puntosHdr[q.hdr] ?: 0) + pref.puntosDeSonido(q.audio, q.tipo)
}
