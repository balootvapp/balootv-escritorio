package app.balootv.escritorio.reproductor

import app.balootv.cerebro.reproduccion.AjusteImagen
import app.balootv.cerebro.reproduccion.TrozosDelVideo
import app.balootv.cerebro.servicio.Conexion
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import app.balootv.escritorio.Aplicacion
import app.balootv.escritorio.Arranque
import app.balootv.escritorio.ventana.SinBordes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.awt.Frame
import java.awt.Window

/**
 * Abre el reproductor en lugar de la ventana del programa: la esconde, abre la del vídeo en el mismo sitio y con el
 * mismo tamaño, y al salir la vuelve a enseñar donde haya quedado la del vídeo. Uno cada vez.
 */
class Reproductor internal constructor(
    private val app: Aplicacion,
    /** Enseña la ventana del vídeo y da dónde pinta mpv; las pruebas no la enseñan. */
    private val ensenar: (VentanaVideo) -> Long,
    private val crearMpv: (Long) -> MotorMpv,
    /** Guarda el detalle de un fallo que no se esperaba. */
    private val apuntar: (Throwable) -> Unit,
) {
    constructor(app: Aplicacion) : this(app, VentanaVideo::abrir, { MotorMpv(it) }, { Arranque.registrar(it, Arranque.ficheroRegistro()) })

    @Volatile private var abierto: Abierto? = null

    /** El mpv abierto, para diagnosticar desde las pruebas. */
    val mpvAbierto: MotorMpv? get() = abierto?.mpv
    val controladorAbierto: Controlador? get() = abierto?.controlador

    private class Abierto(val ventana: VentanaVideo, val mpv: MotorMpv, val controlador: Controlador, val ambito: CoroutineScope)

    /**
     * [alCerrar] llega al volver a la ventana principal (para refrescar Seguir viendo); [irAFuentes], después, si se
     * salió con «Ir a Fuentes». Si algo falla al abrir, se vuelve a la ventana principal como estaba y [alFallar] lleva lo que hay
     * que decir.
     */
    fun abrir(
        peticion: PeticionReproduccion, principal: Window?, irAFuentes: () -> Unit = {}, alFallar: (Escrito) -> Unit = {}, alCerrar: () -> Unit = {},
    ) {
        if (abierto != null) return
        try {
            Apertura.intentar { montar(peticion, principal, irAFuentes, alFallar, alCerrar) }
        } catch (t: Throwable) {
            noSeEsperaba(t, alFallar)
        }
    }

    /** El detalle (también si mpv no está o no arranca) va al registro: trae rutas del PC y no se enseña. */
    private fun noSeEsperaba(t: Throwable, alFallar: (Escrito) -> Unit) {
        runCatching { apuntar(t) }
        alFallar(Escrito { Frases.ventana.sinReproductor })
    }

    private fun Apertura.montar(
        peticion: PeticionReproduccion, principal: Window?, irAFuentes: () -> Unit, alFallar: (Escrito) -> Unit, alCerrar: () -> Unit,
    ) {
        // Si el programa estaba en pantalla completa, el vídeo también (y al quitarla, maximizado); al volver no se le
        // toca el tamaño: sigue en la suya.
        val completa = SinBordes.activa(principal as? Frame)
        val maximizada = completa || (principal as? Frame)?.let { it.extendedState and Frame.MAXIMIZED_BOTH != 0 } ?: false
        val limites = principal?.bounds
        val icono = (principal as? Frame)?.iconImage
        lateinit var cerrar: () -> Unit
        val ventana = VentanaVideo(peticion.titulo, limites, maximizada, icono) { cerrar() }
        siFalla { ventana.cerrar() }
        val mpv = crearMpv(ensenar(ventana))
        siFalla { mpv.close() }
        siFalla {
            principal?.isVisible = true
            principal?.toFront()
        }
        principal?.isVisible = false
        val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        siFalla { ambito.cancel() }
        val c = Controlador(
            peticion, mpv, app.motor, app.datosFuentes, app.openSubtitles, app.introDb, app.seguimiento,
            app.buscadorSiguiente, app.preferencias, ambito, { app.cuenta.servicios.value.orden },
            primerServicio = { app.cuenta.enUso.servicio.nombre },
            ajusteInicial = AjusteImagen.de(app.ajustes.valor.value.ajusteImagen),
            guardarAjuste = { a -> app.ajustes.cambiar { it.copy(ajusteImagen = a.name) } },
            completar = app.completarPeticion,
            saltosAnime = app.saltosAnime,
            listaNegra = app.listaNegra,
            siguienteAutomatico = { app.ajustes.valor.value.siguienteAutomatico },
            pistasRecordadas = app.pistasRecordadas,
            retrasos = app.retrasosDeSubtitulos,
            enlacesElegidos = app.enlacesElegidos,
            preguntar = { app.ajustes.valor.value.preguntarSiempre },
            pistasDeSubtitulos = { url -> TrozosDelVideo.pistas(app.http, url, "BalooTV") },
        )
        ventana.alMinimizar = c::segundoPlano
        c.faltaSi { Conexion.falta(app.cuenta.servicios.value, app.cuenta.fuentes.value)?.let { "${it.titulo}. ${it.texto}" } }
        siFalla { abierto = null }
        abierto = Abierto(ventana, mpv, c, ambito)
        var cerrando = false
        var aFuentes = false
        var fallo: Throwable? = null
        cerrar = {
            if (!cerrando) {
                cerrando = true
                val fin = ventana.limites()
                val max = ventana.maximizada()
                ambito.launch {
                    // Pase lo que pase aquí, se vuelve a la ventana principal.
                    runCatching { c.salir() }
                    ambito.cancel()
                    runCatching { mpv.close() }
                    runCatching { ventana.cerrar() }
                    abierto = null
                    principal?.let { p ->
                        if (!completa) {
                            if (p is Frame) p.extendedState = if (max) Frame.MAXIMIZED_BOTH else Frame.NORMAL
                            if (!max) p.bounds = fin
                        }
                        p.isVisible = true
                        p.toFront()
                    }
                    alCerrar()
                    fallo?.let { noSeEsperaba(it, alFallar) }
                    if (aFuentes) irAFuentes()
                }
            }
        }
        ventana.alFallar = { t ->
            if (fallo == null) fallo = t
            cerrar()
        }
        ventana.mostrarCapa { PantallaReproductor(c, ventana, onSalir = cerrar, onFuentes = { aFuentes = true; cerrar() }) }
        ventana.marco.toFront()
        if (completa) ventana.ponerPantallaCompleta(true)
    }
}
