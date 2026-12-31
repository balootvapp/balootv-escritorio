package app.balootv.escritorio.simkl

import app.balootv.cerebro.simkl.ActividadesSimkl
import app.balootv.cerebro.simkl.ClienteSimkl
import app.balootv.cerebro.simkl.EpisodioSimkl
import app.balootv.cerebro.simkl.VistoSimkl
import app.balootv.cerebro.simkl.FalloSimkl
import app.balootv.cerebro.simkl.LoVistoSimkl
import app.balootv.cerebro.simkl.MedioSimkl
import app.balootv.cerebro.simkl.PausadoSimkl
import app.balootv.cerebro.simkl.TituloSimkl
import app.balootv.escritorio.inicio.Apuntado
import app.balootv.escritorio.inicio.CuentaLista
import app.balootv.escritorio.inicio.ListaPropia
import app.balootv.escritorio.inicio.MiLista
import app.balootv.escritorio.trakt.Escritura
import java.time.Duration
import java.time.Instant

/**
 * Las llamadas a SIMKL que usa el programa, ya leídas, con las mismas reglas que [app.balootv.escritorio.trakt.RepositorioTrakt]:
 * las lecturas devuelven null si no hay red o SIMKL falla, y las escrituras dicen cómo fue. El límite diario de SIMKL
 * cuenta como el 420 de Trakt ([Escritura.LIMITE]): lo escrito se queda pendiente para otro día.
 */
class RepositorioSimkl(
    val cliente: ClienteSimkl,
    val almacen: AlmacenSimkl,
    private val ahora: () -> Instant = Instant::now,
) : CuentaLista {
    override val servicio = SERVICIO
    override val conCuenta: Boolean get() = almacen.conCuenta
    override val cuenta: String? get() = almacen.sesion.value?.cuenta

    /** La última respuesta de `sync/activities` y cuándo llegó: un refresco del Inicio la pide una vez, no tres. */
    @Volatile private var actividades: Pair<Instant, ActividadesSimkl>? = null

    /**
     * `sync/activities`, la misma durante [ACTIVIDADES_VALEN] (Seguir viendo, las ideas y la marca de visto la piden a la
     * vez al abrir el Inicio); tras escribir algo, se pide otra. null si SIMKL no contesta.
     */
    private suspend fun actividades(): ActividadesSimkl? {
        actividades?.let { (cuando, a) -> if (Duration.between(cuando, ahora()) < ACTIVIDADES_VALEN) return a }
        return leer { cliente.actividades() }?.also { actividades = ahora() to it }
    }

    /**
     * Todo lo visto, con los episodios (`sync/all-items`, [ClienteSimkl.vistos]), si cambió desde [marcaAnterior]: como
     * [completadosSiCambio], devuelve la marca nueva y lo visto, o null en lo visto si no cambió nada; todo null si SIMKL
     * no contesta.
     */
    suspend fun vistosSiCambio(marcaAnterior: String?): Pair<String, List<VistoSimkl>?>? {
        val a = actividades() ?: return null
        val marca = marcaVistos(a)
        if (marca == marcaAnterior) return marca to null
        val vistos = leer { cliente.vistos() } ?: return null
        return marca to vistos
    }

    /** Lo empezado y sin terminar (`sync/playback`); null si falla. */
    suspend fun pausados(): List<PausadoSimkl>? = leer { cliente.pausados() }

    /** Mi lista: «Plan to watch» de películas, series y anime, lo último apuntado primero. */
    override suspend fun titulos(): List<Apuntado>? {
        val todos = TIPOS.map { tipo -> leer { cliente.pendientes(tipo) } ?: return null }.flatten()
        return todos.sortedByDescending { it.anadidoEn ?: Instant.EPOCH }
            .mapNotNull { apuntado(it.titulo, it.anadidoEn) }
            .fold(emptyList()) { acc, a -> if (acc.any { it.mismo(a) }) acc else acc + a }
    }

    /** Las listas personales (solo PRO y VIP; con la cuenta gratis, ninguna). Solo se leen. */
    override suspend fun listas(): List<ListaPropia>? {
        val id = almacen.sesion.value?.idCuenta ?: return emptyList()
        val listas = leer { cliente.listas(id) } ?: return null
        return listas.filter { it.elementos > 0 }.take(MiLista.MAXIMO_LISTAS).mapNotNull { l ->
            val elementos = leer { cliente.elementosLista(l.id) } ?: return null
            val titulos = elementos.mapNotNull { apuntado(it, null) }.fold(emptyList<Apuntado>()) { acc, a -> if (acc.any { it.mismo(a) }) acc else acc + a }
            ListaPropia(l.id, l.nombre.trim(), titulos).takeIf { titulos.isNotEmpty() && l.nombre.isNotBlank() }
        }
    }

    /**
     * Lo visto entero («Completed») de películas, series y anime, para la marca de «visto», si cambió
     * desde [marcaAnterior] (`sync/activities`, una petición). Devuelve la marca nueva y los títulos; los títulos son
     * null si no cambió nada, y todo null si SIMKL no contesta.
     */
    suspend fun completadosSiCambio(marcaAnterior: String?): Pair<String, List<TituloSimkl>?>? {
        val actividades = actividades() ?: return null
        // El número cambia cuando lo guardado se leía mal, para bajarlo otra vez (2, películas de anime).
        val marca = "simkl:2:" + ActividadesSimkl.GRUPOS.joinToString("|") { g ->
            "${actividades.de(g, "completed")},${actividades.de(g, "removed_from_list")}"
        }.let { if (it.replace("null", "").all { c -> c == ',' || c == '|' }) actividades.todo.toString() else it }
        if (marca == marcaAnterior) return marca to null
        val titulos = TIPOS.map { tipo -> leer { cliente.completados(tipo) } ?: return null }.flatten().map { it.titulo }
        return marca to titulos
    }

    override suspend fun apuntar(titulo: Apuntado) = escribir { cliente.anadirAPendientes(titulo(titulo)) }

    /** Lo saca de «Plan to watch» sin borrar lo visto ([ClienteSimkl.quitarDePendientes]). */
    override suspend fun desapuntar(titulo: Apuntado) = escribir { cliente.quitarDePendientes(titulo(titulo)) }

    /** `scrobble/{start|pause|stop}`; [progreso] en %. */
    suspend fun scrobble(accion: String, titulo: TituloSimkl, episodio: EpisodioSimkl?, progreso: Double): Escritura =
        escribir { cliente.scrobble(accion, titulo, episodio, progreso.coerceIn(0.0, 100.0)) }

    /** Marca como vista la película [titulo] o su episodio [episodio] en [vistoEn]. */
    suspend fun marcarVisto(titulo: TituloSimkl, episodio: EpisodioSimkl?, vistoEn: Instant): Escritura = escribir {
        if (episodio != null) cliente.marcarEpisodioVisto(titulo, episodio, vistoEn) else cliente.marcarPeliculaVista(titulo, vistoEn)
    }

    /** Varios [episodios] de una serie vistos en [vistoEn], en una sola petición. */
    suspend fun marcarVistos(titulo: TituloSimkl, episodios: List<EpisodioSimkl>, vistoEn: Instant): Escritura =
        escribir { cliente.marcarEpisodiosVistos(titulo, episodios, vistoEn) }

    /** Esos [episodios] dejan de estar vistos; la serie se queda con los demás. */
    suspend fun quitarVistos(titulo: TituloSimkl, episodios: List<EpisodioSimkl>): Escritura = escribir { cliente.quitarEpisodiosVistos(titulo, episodios) }

    /** Borra algo de «Seguir viendo» (`sync/playback/{id}`); uno que ya no existe cuenta como hecho. */
    suspend fun borrarPausado(id: Long): Escritura = escribir { cliente.borrarPausado(id) }

    private suspend fun <T> leer(hacer: suspend () -> T): T? = try {
        hacer()
    } catch (e: FalloSimkl) {
        null
    }

    private suspend fun escribir(hacer: suspend () -> Unit): Escritura = try {
        hacer()
        Escritura.HECHA
    } catch (e: FalloSimkl) {
        escritura(e)
    } finally {
        // Lo escrito cambia las actividades: la próxima lectura las pide de nuevo.
        actividades = null
    }

    companion object {
        const val SERVICIO = "simkl"
        private val TIPOS = listOf("movies", "shows", "anime")

        /** Lo que dura una respuesta de `sync/activities`: lo justo para un refresco del Inicio. */
        val ACTIVIDADES_VALEN: Duration = Duration.ofSeconds(10)

        /** La marca de lo visto en [a]: si no cambia, lo visto tampoco. Sin ninguna fecha, la de todo. */
        fun marcaVistos(a: ActividadesSimkl): String {
            val campos = ActividadesSimkl.GRUPOS.flatMap { g -> LoVistoSimkl.CAMPOS_VISTOS.map { c -> a.de(g, c) } }
            return "vistos:" + if (campos.all { it == null }) a.todo.toString() else campos.joinToString(",")
        }

        /**
         * Cómo queda una escritura que falló: sin red, SIMKL caído, el ritmo o sin sesión se reintentan; el límite diario
         * espera a otro día; lo que SIMKL rechaza (un título que no conoce) no se reintenta en bucle.
         */
        fun escritura(e: FalloSimkl): Escritura = when (e) {
            is FalloSimkl.CuotaAgotada -> Escritura.LIMITE
            is FalloSimkl.NoEncontrado, is FalloSimkl.Rechazo -> Escritura.ERROR
            else -> Escritura.SIN_RED
        }

        fun titulo(a: Apuntado) = TituloSimkl(
            if (a.serie) MedioSimkl.SERIE else MedioSimkl.PELICULA, a.tmdb, a.imdb?.takeIf { it.startsWith("tt") }, a.nombre.ifBlank { null }, a.anio,
        )

        /** Un título de SIMKL como uno de Mi lista; sin TMDB ni IMDb no se puede abrir su ficha. */
        fun apuntado(t: TituloSimkl, anadidoEn: Instant?): Apuntado? {
            if (t.tmdb == null && t.imdb.isNullOrBlank()) return null
            return Apuntado(t.medio == MedioSimkl.SERIE, t.tmdb, t.titulo.orEmpty(), t.anio, t.imdb, apuntadoEnMs = anadidoEn?.toEpochMilli() ?: 0)
        }
    }
}
