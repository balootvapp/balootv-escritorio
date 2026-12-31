package app.balootv.escritorio.reproductor

import app.balootv.cerebro.textos.Frases
import app.balootv.cerebro.textos.Escrito
import com.sun.jna.Pointer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

/** Lo que se ve del reproductor en cada momento. */
data class EstadoMpv(
    val posicionS: Double = 0.0,
    val duracionS: Double = 0.0,
    val pausa: Boolean = false,
    /** Esperando a tener imagen (al abrir o al saltar). */
    val cargando: Boolean = true,
    /** Lo que lleva en el búfer por delante, en segundos. */
    val bufer: Double = 0.0,
    val pistas: List<PistaMpv> = emptyList(),
    val volumen: Double = 100.0,
    val fin: Fin? = null,
)

sealed interface Fin {
    data object Terminado : Fin
    data class Error(val escrito: Escrito, val antesDeEmpezar: Boolean) : Fin {
        constructor(causa: String, antesDeEmpezar: Boolean) : this(Escrito.fijo(causa), antesDeEmpezar)

        val causa: String get() = escrito.texto
    }
}

/**
 * Un reproductor mpv pintando en la ventana nativa [ventana] (el HWND de un `Canvas`). Las órdenes son asíncronas
 * para no parar nunca la interfaz; el estado llega por [estado] desde un hilo que espera los eventos de mpv.
 */
class MotorMpv(ventana: Long, private val lib: LibMpv = LibMpv.cargar()) : AutoCloseable {
    private val ctx: Pointer = lib.mpv_create() ?: error(Frases.ventana.sinCrearMpv)
    private val _estado = MutableStateFlow(EstadoMpv())
    val estado: StateFlow<EstadoMpv> = _estado.asStateFlow()

    @Volatile private var cerrado = false

    /** Cada línea de subtítulos que sale en pantalla (desde el hilo de mpv). */
    @Volatile var alTexto: ((String) -> Unit)? = null

    /** Cada línea de la pista que se lee sin enseñarla ([leerPista]), desde el hilo de mpv. */
    @Volatile var alTextoLeido: ((Int, String) -> Unit)? = null
    @Volatile private var empezado = false

    /** La pista que se lee aparte: cada línea va con ella, aunque mpv cambie de pista antes de avisar. */
    @Volatile private var leyendo: Int? = null
    private var textoLeido: String? = null
    private var ultimaMirada = 0L

    /** Los subtítulos de los MP4 que no se quitan solos. [seVen]: si ahora están a la vista. */
    private val finales = FinalDeLineas()
    private var seVen = true
    @Volatile private var colocacion = app.balootv.cerebro.reproduccion.ColocacionSubtitulos()

    /** Qué hacer si no va una orden mandada con número, hasta que mpv la contesta. */
    private val siFalla = ConcurrentHashMap<Long, () -> Unit>()
    private val numeros = AtomicLong()
    private val hilo: Thread

    // El último de los campos: el hilo que arranca aquí los usa todos.
    init {
        opcion("wid", ventana.toString())
        // Decodificación por hardware cuando se puede (HEVC y 4K sin tirones) y la salida moderna de mpv.
        opcion("vo", "gpu-next")
        opcion("hwdec", "auto-safe")
        opcion("keep-open", "yes")
        opcion("idle", "yes")
        opcion("osc", "no")
        opcion("osd-level", "0")
        opcion("input-default-bindings", "no")
        opcion("input-vo-keyboard", "no")
        opcion("input-cursor", "no")
        opcion("cursor-autohide", "no")
        opcion("terminal", "no")
        // Castellano primero si mpv tiene que elegir antes que BalooTV (luego manda EleccionPistas).
        opcion("alang", "spa,es,esp,cas,eng,en")
        opcion("slang", "spa,es,esp,cas")
        opcion("sub-auto", "no")
        opcion("cache", "yes")
        opcion("demuxer-max-bytes", "400MiB")
        opcion("demuxer-readahead-secs", "60")
        opcion("network-timeout", "30")
        opcion("user-agent", "BalooTV")
        opcion("sub-font", "Inter")
        opcion("sub-font-size", "44")
        opcion("sub-border-size", "2.5")
        opcion("sub-shadow-offset", "1")
        // La segunda pista de subtítulos solo se lee, nunca se ve.
        opcion("secondary-sub-visibility", "no")
        check(lib.mpv_initialize(ctx) >= 0) { Frases.ventana.sinIniciarMpv }
        listOf("time-pos", "duration", "demuxer-cache-duration", "volume").forEachIndexed { i, p ->
            lib.mpv_observe_property(ctx, i + 1L, p, LibMpv.FORMATO_DOUBLE)
        }
        listOf("pause", "paused-for-cache", "seeking", "eof-reached").forEachIndexed { i, p ->
            lib.mpv_observe_property(ctx, i + 10L, p, LibMpv.FORMATO_FLAG)
        }
        // Sin datos: solo avisa de que cambió (pista elegida, subtítulos añadidos) y se vuelven a leer.
        lib.mpv_observe_property(ctx, 20L, "track-list", 0)
        // La línea de subtítulos en pantalla, para leer su texto: se lee al avisar.
        lib.mpv_observe_property(ctx, 21L, "sub-text", 0)
        hilo = Thread(::bucle, "mpv-eventos").apply { isDaemon = true; start() }
    }

    /** Abre [url] desde [inicio] (lo que entiende mpv: segundos «754.2» o porcentaje «37.5%»; null, el principio). */
    fun abrir(url: String, inicio: String? = null) {
        empezado = false
        _estado.update { it.copy(cargando = true, fin = null, posicionS = 0.0, duracionS = 0.0, pistas = emptyList()) }
        if (inicio != null) orden("loadfile", url, "replace", "-1", "start=$inicio") else orden("loadfile", url, "replace")
    }

    fun pausar(pausa: Boolean) = propiedad("pause", if (pausa) "yes" else "no")
    fun alternarPausa() = orden("cycle", "pause")
    fun saltarA(segundos: Double) = orden("seek", segundos.coerceAtLeast(0.0).toString(), "absolute+keyframes")
    fun saltar(segundos: Double) = orden("seek", segundos.toString(), "relative+keyframes")
    /** Al punto exacto, no al fotograma clave de antes: el botón de saltar no puede caer otra vez dentro del tramo. */
    fun saltarExactoA(segundos: Double) = orden("seek", segundos.coerceAtLeast(0.0).toString(), "absolute+exact")
    fun volumen(v: Double) = propiedad("volume", v.coerceIn(0.0, 130.0).toString())
    fun audio(id: Int) = propiedad("aid", id.toString())
    fun subtitulos(id: Int?) = propiedad("sid", id?.toString() ?: "no")
    /**
     * Lee el texto de la pista de subtítulos [id] mientras suena, sin enseñarla (la segunda pista de mpv, oculta);
     * null, ninguna. Así se ve si una pista «Castellano» es latina o de traductor sin que nadie la ponga.
     */
    fun leerPista(id: Int?) {
        leyendo = id
        textoLeido = null
        propiedad("secondary-sid", id?.toString() ?: "no")
    }

    /**
     * mpv no avisa de los cambios de `secondary-sub-text` (sí de `sub-text`): mientras se lee una pista aparte, se
     * mira cada 150 ms desde el hilo de eventos (un subtítulo dura bastante más) y cada línea nueva se pasa.
     */
    private fun mirarTextoLeido() {
        val id = leyendo ?: return
        val ahora = System.nanoTime()
        if (ahora - ultimaMirada < 150_000_000L) return
        ultimaMirada = ahora
        val t = leer("secondary-sub-text")?.takeIf { it.isNotBlank() }
        if (t == null || t == textoLeido) {
            if (t == null) textoLeido = null
            return
        }
        textoLeido = t
        runCatching { alTextoLeido?.invoke(id, t) }
    }
    /** Dónde caen los subtítulos, con lo movido a mano y su corrección. Vale para todas las pistas de subtítulos. */
    fun colocarSubtitulos(c: app.balootv.cerebro.reproduccion.ColocacionSubtitulos) {
        colocacion = c
        propiedad("sub-delay", (c.totalMs / 1000.0).toString())
        propiedad("sub-speed", c.ritmo.toString())
    }

    /** La hora de los subtítulos en la [posicion] del vídeo, en segundos. */
    private fun enSubtitulos(posicion: Double) = colocacion.enSubtitulosUs((posicion * 1_000_000).toLong()) / 1_000_000.0

    /** Esconde la línea que ya se ha leído o vuelve a enseñar los subtítulos. [posicion] sin el desfase, como los da mpv. */
    private fun ponerFinal(posicion: Double) {
        val ver = finales.seVe(enSubtitulos(posicion))
        if (ver == seVen) return
        seVen = ver
        propiedad("sub-visibility", if (ver) "yes" else "no")
    }
    /** Sube los subtítulos de abajo [parte] del alto de la ventana (0, donde siempre), para que no los tapen los controles. */
    fun subirSubtitulos(parte: Float) = propiedad("sub-pos", (100 - (parte.coerceIn(0f, .6f) * 100).roundToInt()).toString())

    /** Cómo llena la imagen la ventana: `panscan` y `keepaspect`, que mpv conserva de un vídeo al siguiente. */
    fun imagen(a: app.balootv.cerebro.reproduccion.AjusteImagen) = a.propiedadesMpv.forEach { (n, v) -> propiedad(n, v) }
    /**
     * Subtítulos de fuera: [poner] los elige ya; si no, quedan en la lista para elegirlos en el panel. [alFallar], desde el hilo de
     * mpv, si no se pueden bajar o leer y sigue el mismo vídeo.
     */
    fun anadirSubtitulos(url: String, titulo: String, idioma: String, poner: Boolean, alFallar: () -> Unit = {}) {
        if (cerrado) return
        val numero = numeros.incrementAndGet()
        siFalla[numero] = alFallar
        val mandada = lib.mpv_command_async(ctx, numero, arrayOf("sub-add", url, if (poner) "select" else "auto", titulo, idioma, null))
        // Rechazada de entrada, mpv no la contesta.
        if (mandada < 0) siFalla.remove(numero)?.invoke()
    }
    fun parar() {
        empezado = false
        // Lo que falle a partir de ahora era del vídeo que se deja.
        siFalla.clear()
        _estado.update { EstadoMpv(volumen = it.volumen) }
        orden("stop")
    }

    private fun opcion(n: String, v: String) {
        lib.mpv_set_option_string(ctx, n, v)
    }

    private fun propiedad(n: String, v: String) {
        if (!cerrado) lib.mpv_set_property_string(ctx, n, v)
    }

    private fun orden(vararg args: String) {
        if (!cerrado) lib.mpv_command_async(ctx, 0, arrayOf(*args, null))
    }

    /** Una propiedad de mpv en texto (para diagnosticar: `hwdec-current`, `frame-drop-count`…). */
    fun leer(n: String): String? {
        if (cerrado) return null
        val p = lib.mpv_get_property_string(ctx, n) ?: return null
        return try {
            p.getString(0, "UTF-8")
        } finally {
            lib.mpv_free(p)
        }
    }

    /** Las pistas de ahora, leídas de `track-list`. */
    fun pistas(): List<PistaMpv> {
        val n = leer("track-list/count")?.toIntOrNull() ?: return emptyList()
        return (0 until n).mapNotNull { i ->
            fun c(campo: String) = leer("track-list/$i/$campo")
            PistaMpv(
                id = c("id")?.toIntOrNull() ?: return@mapNotNull null,
                tipo = c("type").orEmpty(),
                idioma = c("lang"),
                titulo = c("title"),
                codec = c("codec"),
                canales = c("demux-channel-count")?.toIntOrNull(),
                porDefecto = c("default") == "yes",
                forzada = c("forced") == "yes",
                externa = c("external") == "yes",
                // La segunda pista (la que solo se lee) sale «selected» con main-selection 1: no es la elegida.
                elegida = c("selected") == "yes" && c("main-selection") != "1",
                leyendo = c("selected") == "yes" && c("main-selection") == "1",
                describe = c("visual-impaired") == "yes",
            )
        }
    }

    private fun bucle() {
        while (!cerrado) {
            val ev = lib.mpv_wait_event(ctx, if (leyendo != null) 0.15 else 0.5)
            val id = ev.getInt(0)
            if (cerrado) break
            mirarTextoLeido()
            when (id) {
                LibMpv.EV_SHUTDOWN -> return
                LibMpv.EV_COMMAND_REPLY -> {
                    val alFallar = siFalla.remove(ev.getLong(8))
                    if (ev.getInt(4) < 0) runCatching { alFallar?.invoke() }
                }
                LibMpv.EV_FILE_LOADED -> _estado.update { it.copy(pistas = pistas()) }
                LibMpv.EV_PLAYBACK_RESTART -> {
                    empezado = true
                    _estado.update { it.copy(cargando = false) }
                }
                LibMpv.EV_END_FILE -> {
                    val datos = ev.getPointer(16)
                    val razon = datos?.getInt(0) ?: -1
                    val error = datos?.getInt(4) ?: 0
                    when (razon) {
                        LibMpv.FIN_EOF -> _estado.update { it.copy(fin = Fin.Terminado) }
                        LibMpv.FIN_ERROR -> _estado.update {
                            it.copy(fin = Fin.Error(lib.mpv_error_string(error), antesDeEmpezar = !empezado), cargando = false)
                        }
                    }
                }
                LibMpv.EV_PROPERTY_CHANGE -> cambio(ev.getPointer(16))
            }
        }
    }

    private fun cambio(p: Pointer?) {
        p ?: return
        val nombre = p.getPointer(0)?.getString(0, "UTF-8") ?: return
        val formato = p.getInt(8)
        if (nombre == "track-list") {
            val todas = pistas()
            _estado.update { it.copy(pistas = todas) }
            finales.pista(todas.firstOrNull { it.tipo == "sub" && it.elegida })
            ponerFinal(_estado.value.posicionS)
            return
        }
        if (nombre == "sub-text") {
            val texto = leer("sub-text").orEmpty()
            val posicion = leer("time-pos")?.toDoubleOrNull() ?: _estado.value.posicionS
            finales.linea(texto, leer("sub-start")?.toDoubleOrNull(), leer("sub-end")?.toDoubleOrNull(), enSubtitulos(posicion))
            ponerFinal(posicion)
            if (texto.isNotBlank()) runCatching { alTexto?.invoke(texto) }
            return
        }
        val datos = p.getPointer(16)
        if (datos == null || formato == 0) return
        when (formato) {
            LibMpv.FORMATO_DOUBLE -> {
                val v = datos.getDouble(0)
                if (nombre == "time-pos") ponerFinal(v)
                _estado.update {
                    when (nombre) {
                        "time-pos" -> it.copy(posicionS = v)
                        "duration" -> it.copy(duracionS = v)
                        "demuxer-cache-duration" -> it.copy(bufer = v)
                        "volume" -> it.copy(volumen = v)
                        else -> it
                    }
                }
            }
            LibMpv.FORMATO_FLAG -> {
                val v = datos.getInt(0) != 0
                _estado.update {
                    when (nombre) {
                        "pause" -> it.copy(pausa = v)
                        "paused-for-cache", "seeking" -> if (empezado) it.copy(cargando = v) else it
                        // Con keep-open el vídeo se queda parado en su final; al rebobinar desde ahí deja de estar terminado.
                        "eof-reached" -> if (v) it.copy(fin = Fin.Terminado) else if (it.fin == Fin.Terminado) it.copy(fin = null) else it
                        else -> it
                    }
                }
            }
        }
    }

    override fun close() {
        if (cerrado) return
        cerrado = true
        lib.mpv_wakeup(ctx)
        hilo.join(2000)
        lib.mpv_terminate_destroy(ctx)
    }
}
