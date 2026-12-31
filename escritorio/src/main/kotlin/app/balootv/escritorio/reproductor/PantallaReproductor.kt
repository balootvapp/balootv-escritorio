package app.balootv.escritorio.reproductor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.balootv.cerebro.textos.Frases
import app.balootv.escritorio.ui.componentes.BotonCristal
import app.balootv.escritorio.ui.componentes.BotonIcono
import app.balootv.escritorio.ui.componentes.FilaPanel
import app.balootv.escritorio.ui.ficha.EstadoFuentes
import app.balootv.escritorio.ui.ficha.ListaParaElegir
import app.balootv.escritorio.ui.componentes.FilaPlegada
import app.balootv.escritorio.ui.componentes.ListaDeFuentes
import app.balootv.escritorio.ui.tema.Colores
import app.balootv.escritorio.ui.tema.Escala
import app.balootv.escritorio.ui.tema.TemaBalooTV
import app.balootv.escritorio.ui.tema.cristal
import app.balootv.escritorio.ui.tema.estiloFijo
import coil3.compose.AsyncImage
import app.balootv.cerebro.reproduccion.AjusteImagen
import app.balootv.cerebro.reproduccion.DesfaseSubtitulos
import app.balootv.cerebro.reproduccion.FrasesPistas
import app.balootv.cerebro.fuentes.ListasFuentes
import app.balootv.cerebro.reproduccion.Oferta
import app.balootv.cerebro.reproduccion.SiguienteSolo
import app.balootv.cerebro.reproduccion.PanelAbierto
import kotlinx.coroutines.delay
import java.awt.Cursor
import java.awt.Point
import java.awt.Toolkit
import java.awt.image.BufferedImage

/** [SIGUIENTE]: los enlaces del siguiente episodio, con «Preguntar siempre». No se abre aquí, lo dice el estado. */
private enum class Panel { NINGUNO, PISTAS, FUENTES, SIGUIENTE }

/**
 * Teclas de mentira para las capturas de las pruebas (`desarrollo`): pasan por el mismo sitio que las de verdad, sin
 * mandar pulsaciones al sistema (que irían a la ventana que tenga el foco, que puede ser otra).
 */
object TeclasDemo {
    val teclas = kotlinx.coroutines.flow.MutableSharedFlow<Key>(extraBufferCapacity = 8)
}

/** Para que la capa transparente reciba el ratón en toda la ventana (un píxel del todo transparente no lo recibe). */
private val CASI_TRANSPARENTE = Color.Black.copy(alpha = 0.004f)

/** El alto del logo en la pantalla de carga (el de la ficha de la tele, a medio metro). */
private val ALTO_LOGO = 140.dp

private val TECLAS_SIN_PANEL = setOf(Key.Spacebar, Key.DirectionRight, Key.DirectionLeft, Key.DirectionUp, Key.DirectionDown)
private val TECLAS = TECLAS_SIN_PANEL + setOf(Key.F, Key.F11, Key.A, Key.C, Key.I, Key.N, Key.Escape)

private val TECLAS_DE_LA_PREGUNTA = setOf(Key.Spacebar, Key.N, Key.Escape, Key.F, Key.F11)

/** Cuánto siguen a la vista los controles tras mover el ratón. */
private const val CONTROLES_MS = 3_000L

/**
 * Los controles de BalooTV sobre el vídeo de mpv (van en la capa transparente de [VentanaVideo]): título y fuente
 * arriba; barra de tiempo y botones abajo, sobre un velo; panel «Audio y subtítulos» y «Cambiar enlace» a la derecha.
 * Se esconden solos (y el puntero con ellos) mientras se ve. Teclado: espacio pausa, flechas ±10 s, arriba y abajo el
 * volumen, F o doble clic pantalla completa, A el panel de audio y subtítulos (con la imagen), C el de fuentes, I el
 * modo de imagen (Ajustar, Rellenar, Estirar), N el siguiente episodio, Esc cierra el panel, cancela la cuenta del siguiente,
 * sale de pantalla completa o sale. Con «¿Sigues viendo?» delante, Intro o espacio siguen viendo y Esc sale.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun PantallaReproductor(
    c: Controlador,
    ventana: VentanaVideo,
    onSalir: () -> Unit,
    /** «Ir a Fuentes» del aviso sin castellano: cierra el vídeo y abre Ajustes › Fuentes en el programa. */
    onFuentes: () -> Unit = onSalir,
) {
    val e by c.estado.collectAsState()
    // Atado al episodio: al pasar al siguiente (botón, tecla N o la cuenta) se cierra solo.
    var abierto by remember { mutableStateOf(PanelAbierto<Panel>()) }
    val panel = if (e.eligiendo != null) Panel.SIGUIENTE else abierto.en(e.cambiosEpisodio) ?: Panel.NINGUNO
    fun ponerPanel(p: Panel) {
        c.dejarDeElegir()
        abierto = if (p == Panel.NINGUNO) abierto.cerrar() else abierto.abrir(p, c.estado.value.cambiosEpisodio)
    }
    fun alternarPanel(p: Panel) {
        c.dejarDeElegir()
        abierto = abierto.alternar(p, c.estado.value.cambiosEpisodio)
    }
    var ultimoMovimiento by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var visibles by remember { mutableStateOf(true) }
    val foco = remember { FocusRequester() }
    val focoPregunta = remember { FocusRequester() }
    // «¿Sigues viendo?» ocupa la ventana entera: solo se sigue o se sale.
    val pregunta = (e.oferta as? Oferta.SiguesViendo).takeIf { e.fase is Fase.Reproduciendo }
    // El modo de imagen recién cambiado con la tecla, a la vista un momento; [cambiosImagen] reinicia la espera.
    var avisoImagen by remember { mutableStateOf<AjusteImagen?>(null) }
    var cambiosImagen by remember { mutableLongStateOf(0L) }
    LaunchedEffect(avisoImagen, cambiosImagen) { if (avisoImagen != null) { delay(2_000); avisoImagen = null } }
    val viendo = e.fase is Fase.Reproduciendo && !e.pausa && panel == Panel.NINGUNO

    LaunchedEffect(ultimoMovimiento, viendo) {
        visibles = true
        if (viendo) {
            delay(CONTROLES_MS)
            visibles = false
        }
    }
    // Con los controles a la vista vuelve el botón de saltar, que se va solo a los 10 s.
    LaunchedEffect(visibles) { c.controlesVisibles(visibles) }
    // Lo que ocupan por abajo la barra y los botones, del alto de la ventana: los subtítulos suben mientras se ven.
    var parteControles by remember { mutableFloatStateOf(0f) }
    val tapan = if (visibles && e.fase is Fase.Reproduciendo && pregunta == null) parteControles else 0f
    LaunchedEffect(tapan) { c.controlesTapan(tapan) }
    LaunchedEffect(visibles) {
        ventana.capa.cursor = if (visibles) Cursor.getDefaultCursor() else cursorInvisible
    }
    // La ventana de los controles puede activarse después de pedir el foco (Windows la activa al abrir el vídeo):
    // sin volver a pedirlo, Esc y el espacio no llegan hasta que se pulsa dentro.
    // También con un panel abierto: si nada tiene el foco, Esc no llega a nadie y el panel no se cierra con el teclado.
    // Y al abrir o cerrar un panel o cambiar de episodio, porque la fila o el botón que tenía el foco puede desaparecer
    // con él (elegir una fuente cierra el panel) y el foco se queda en el aire.
    val ventanaActiva = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(ventanaActiva, panel, e.cambiosEpisodio, pregunta != null) {
        if (ventanaActiva) runCatching { (if (pregunta != null) focoPregunta else foco).requestFocus() }
    }
    LaunchedEffect(e.fase is Fase.Fallo) { if (e.fase is Fase.Fallo && panel == Panel.PISTAS) ponerPanel(Panel.NINGUNO) }
    LaunchedEffect(panel != Panel.NINGUNO) { c.panelAbierto(panel != Panel.NINGUNO) }
    fun moverRaton() {
        ultimoMovimiento = System.currentTimeMillis()
        c.sigoAhi()
    }
    val tecla: (Key) -> Boolean = { k ->
        moverRaton()
        if (pregunta != null) when (k) {
            Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.N -> c.seguirViendo()
            Key.Escape -> onSalir()
            Key.F, Key.F11 -> ventana.alternarPantallaCompleta()
            else -> Unit
        } else when (k) {
            Key.Spacebar -> if (panel == Panel.NINGUNO) c.alternarPausa()
            Key.DirectionRight -> if (panel == Panel.NINGUNO) c.saltar(10.0)
            Key.DirectionLeft -> if (panel == Panel.NINGUNO) c.saltar(-10.0)
            Key.DirectionUp -> if (panel == Panel.NINGUNO) c.volumen(e.volumen + 5)
            Key.DirectionDown -> if (panel == Panel.NINGUNO) c.volumen(e.volumen - 5)
            Key.F, Key.F11 -> ventana.alternarPantallaCompleta()
            // Sin vídeo no hay pistas que elegir, y taparía el fallo.
            Key.A -> if (e.fase is Fase.Reproduciendo) alternarPanel(Panel.PISTAS)
            Key.C -> alternarPanel(Panel.FUENTES)
            Key.I -> if (e.fase is Fase.Reproduciendo) {
                c.siguienteImagen()
                avisoImagen = c.estado.value.ajusteImagen
                cambiosImagen++
            }
            Key.N -> if (e.haySiguiente) c.siguiente()
            Key.Escape -> when {
                panel != Panel.NINGUNO -> ponerPanel(Panel.NINGUNO)
                c.cancelarSiguiente() -> Unit
                ventana.pantallaCompleta -> ventana.ponerPantallaCompleta(false)
                else -> onSalir()
            }
            else -> Unit
        }
        k in TECLAS && (panel == Panel.NINGUNO || k !in TECLAS_SIN_PANEL)
    }
    val teclaActual by rememberUpdatedState(tecla)
    LaunchedEffect(Unit) { TeclasDemo.teclas.collect { teclaActual(it) } }
    // Las que llegan a la ventana del vídeo y no a la de los controles (Windows le da el foco a veces): Esc siempre.
    LaunchedEffect(Unit) { ventana.teclasSueltas.collect { teclaActual(it) } }
    LaunchedEffect(e.terminado) { if (e.terminado) onSalir() }

    TemaBalooTV { app.balootv.escritorio.ui.tema.EnElIdiomaEnUso { app.balootv.escritorio.ui.tema.Escalado {
        Box(
            Modifier.fillMaxSize().background(CASI_TRANSPARENTE)
                .focusRequester(foco).focusable()
                .onPreviewKeyEvent { k ->
                    if (k.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    // Con un panel abierto, espacio y flechas son para moverse por él.
                    if (panel != Panel.NINGUNO && k.key in TECLAS_SIN_PANEL) return@onPreviewKeyEvent false
                    // Con la pregunta delante, Intro pulsa el botón que tenga el foco, y las flechas y el tabulador lo mueven.
                    if (pregunta != null && k.key !in TECLAS_DE_LA_PREGUNTA) return@onPreviewKeyEvent false
                    tecla(k.key)
                }
                .alMoverElRaton(::moverRaton)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { ventana.alternarPantallaCompleta() },
                        onTap = {
                            moverRaton()
                            if (panel != Panel.NINGUNO) ponerPanel(Panel.NINGUNO) else c.alternarPausa()
                        },
                    )
                },
        ) {
            when (val f = e.fase) {
                Fase.Buscando, Fase.Preparando -> Espera(e, if (f == Fase.Buscando) Frases.ventana.buscandoFuente else Frases.reproductor.preparandoVideo)
                is Fase.Fallo -> Espera(e, null) {
                    Text(f.causa, style = estiloFijo(Escala.TITULAR, FontWeight.SemiBold), textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(max = 620.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 22.dp)) {
                        if (f.cambiar) BotonCristal(Frases.ficha.cambiarEnlace, { ponerPanel(Panel.FUENTES) }, icono = "swap_horiz", principal = true)
                        BotonCristal(Frases.cuentas.reintentar, c::reintentar, icono = "refresh")
                        // Puede faltar una fuente con castellano: a Ajustes › Fuentes, donde se añaden.
                        if (f.irAFuentes) BotonCristal(Frases.reproductor.irAFuentes, onFuentes, icono = "extension")
                        BotonCristal(Frases.ventana.salir, onSalir, icono = "arrow_back")
                    }
                }
                Fase.Reproduciendo -> Unit
            }

            AnimatedVisibility(visibles && e.fase is Fase.Reproduciendo && pregunta == null, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
                Controles(e, c, ventana, onSalir, abrirPanel = ::alternarPanel, alMedir = { parteControles = it })
            }

            if (e.cargando && e.fase is Fase.Reproduciendo) {
                CircularProgressIndicator(Modifier.align(Alignment.Center).size(46.dp), color = Color.White, strokeWidth = 3.dp)
            }

            avisoImagen?.let { a ->
                Row(
                    Modifier.align(Alignment.TopCenter).padding(top = 96.dp)
                        .cristal(CircleShape, Colores.CRISTAL_OPACO).padding(horizontal = 22.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${AjusteImagen.TITULO}: ${a.nombre}", style = estiloFijo(Escala.CUERPO, FontWeight.SemiBold))
                }
            }

            // La fuente que eligió la app no trae castellano y no queda otra segura: un momento a la vista al
            // saberse y después solo con los controles.
            if (e.fase is Fase.Reproduciendo) {
                AvisoIdiomaReproductor(e.avisoIdioma?.texto, visibles, { ponerPanel(Panel.FUENTES) }, c::descartarAvisoIdioma, Modifier.align(Alignment.TopCenter).padding(top = 150.dp))
            }

            // «Enlace descartado»: una línea arriba, también sobre la espera del enlace siguiente.
            AnimatedVisibility(e.aviso != null, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter).padding(top = 96.dp)) {
                var ultimo by remember { mutableStateOf("") }
                e.aviso?.let { ultimo = it.texto }
                Row(Modifier.cristal(CircleShape, Colores.CRISTAL_OPACO).padding(horizontal = 22.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(ultimo, style = estiloFijo(Escala.CUERPO, FontWeight.SemiBold))
                }
            }

            if (e.ofertaVisible) Oferta(e.oferta, c, Modifier.align(Alignment.BottomEnd).padding(end = 36.dp, bottom = if (visibles) 150.dp else 48.dp))

            AnimatedVisibility(
                panel != Panel.NINGUNO, modifier = Modifier.align(Alignment.CenterEnd),
                enter = slideInHorizontally { it / 3 } + fadeIn(), exit = slideOutHorizontally { it / 3 } + fadeOut(),
            ) {
                val cerrar = { ponerPanel(Panel.NINGUNO) }
                when (panel) {
                    Panel.PISTAS -> PanelPistas(e, c, cerrar)
                    Panel.FUENTES -> PanelFuentes(e, cerrar, c::reintentarLista, { m -> if (c.descartarEnlace(m)) ponerPanel(Panel.NINGUNO) }) { f -> ponerPanel(Panel.NINGUNO); c.cambiarFuente(f) }
                    Panel.SIGUIENTE -> e.eligiendo?.let { PanelSiguiente(it, e.servicio, cerrar, c::elegirDelSiguiente) }
                    Panel.NINGUNO -> Unit
                }
            }

            pregunta?.let { SiguesViendo(e.siguiente, it.restanteS, focoPregunta, c::seguirViendo, onSalir) }
        }
    } } }
}

/**
 * Avisa cuando el puntero cambia de sitio. Compose manda también un movimiento con el ratón quieto si algo aparece o se recoloca debajo
 * (la pastilla del siguiente episodio, al esconderse los controles), y ese no cuenta.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun Modifier.alMoverElRaton(alMover: () -> Unit): Modifier {
    // Sin estado de Compose: solo se compara al llegar cada aviso.
    val ultimo = remember { arrayOfNulls<Offset>(1) }
    fun mirar(donde: Offset) {
        val antes = ultimo[0]
        ultimo[0] = donde
        if (antes != null && antes != donde) alMover()
    }
    return onPointerEvent(PointerEventType.Enter) { mirar(it.changes.first().position) }
        .onPointerEvent(PointerEventType.Move) { mirar(it.changes.first().position) }
}

private val cursorInvisible: Cursor by lazy {
    Toolkit.getDefaultToolkit().createCustomCursor(BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), Point(0, 0), "nada")
}

/**
 * Mientras se busca o se prepara, como en la tele: la imagen del título velada, su logo (o, sin logo, su nombre), el
 * episodio debajo y qué pasa (o el fallo y sus botones). El logo y el episodio salen cuando ya están en castellano.
 */
@Composable
private fun Espera(e: EstadoReproductor, texto: String?, abajo: @Composable () -> Unit = {}) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        e.fondo?.let {
            AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)))
        }
        Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // Alto fijo: el logo llega después y no mueve lo de debajo.
            Box(Modifier.height(ALTO_LOGO).widthIn(max = 560.dp), contentAlignment = Alignment.BottomCenter) {
                if (e.nombresListos) {
                    var sinLogo by remember(e.logo) { mutableStateOf(e.logo == null) }
                    if (!sinLogo) {
                        AsyncImage(e.logo, contentDescription = e.titulo, contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(), onError = { sinLogo = true })
                    } else {
                        Text(e.titulo, style = estiloFijo(Escala.TITULO_2, FontWeight.Bold), textAlign = TextAlign.Center, maxLines = 2)
                    }
                }
            }
            Box(Modifier.height(30.dp).padding(top = 10.dp)) {
                if (e.nombresListos) e.subtitulo?.let { Text(it, style = estiloFijo(Escala.LLAMADA), color = Colores.TEXTO_2, maxLines = 1) }
            }
            Spacer(Modifier.height(28.dp))
            if (texto != null) {
                CircularProgressIndicator(Modifier.size(34.dp), color = Color.White, strokeWidth = 3.dp)
                Text(texto, style = estiloFijo(Escala.CUERPO), color = Colores.TEXTO_2, modifier = Modifier.padding(top = 14.dp))
                e.fuente?.let { Text(it, style = estiloFijo(Escala.PIE_1), color = Colores.TEXTO_3, modifier = Modifier.padding(top = 6.dp)) }
            }
            abajo()
        }
    }
}

@Composable
private fun Controles(e: EstadoReproductor, c: Controlador, ventana: VentanaVideo, onSalir: () -> Unit, abrirPanel: (Panel) -> Unit, alMedir: (Float) -> Unit) {
    Box(Modifier.fillMaxSize()) {
        // Velo arriba y abajo: los textos se leen sobre una imagen clara.
        Box(Modifier.fillMaxWidth().height(150.dp).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.75f), Color.Transparent))))
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(230.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)))),
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp), verticalAlignment = Alignment.Top) {
            BotonIcono("arrow_back", onSalir, descripcion = Frases.navegacion.volver)
            Column(Modifier.weight(1f).padding(start = 14.dp, top = 2.dp)) {
                Text(e.titulo, style = estiloFijo(Escala.TITULO_3, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val linea = listOfNotNull(e.subtitulo, e.fuente).joinToString(" · ")
                if (linea.isNotEmpty()) Text(linea, style = estiloFijo(Escala.PIE_1), color = Colores.TEXTO_2, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .onGloballyPositioned { m -> m.parentLayoutCoordinates?.size?.height?.takeIf { it > 0 }?.let { alMedir(m.size.height / it.toFloat()) } }
                .padding(horizontal = 32.dp, vertical = 24.dp),
        ) {
            BarraTiempo(e, c)
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                BotonIcono("replay_10", { c.saltar(-10.0) }, descripcion = Frases.ventana.atrasDiez)
                BotonIcono(if (e.pausa) "play_arrow" else "pause", c::alternarPausa, tamano = 54.dp, descripcion = if (e.pausa) Frases.ficha.reproducir else Frases.reproductor.pausa)
                BotonIcono("forward_10", { c.saltar(10.0) }, descripcion = Frases.ventana.adelanteDiez)
                if (e.haySiguiente) BotonIcono("skip_next", c::siguiente, descripcion = Frases.reproductor.siguienteEpisodio)
                Text(
                    "${tiempo(e.posicionS)} / ${tiempo(e.duracionS)}", style = estiloFijo(Escala.PIE_1, FontWeight.SemiBold), color = Colores.TEXTO_2,
                    modifier = Modifier.padding(start = 14.dp),
                )
                Spacer(Modifier.weight(1f))
                BotonCristal(Frases.ventana.audioYSubtitulos, { abrirPanel(Panel.PISTAS) }, icono = "subtitles")
                Spacer(Modifier.width(10.dp))
                BotonCristal(Frases.ficha.cambiarEnlace, { abrirPanel(Panel.FUENTES) }, icono = "swap_horiz")
                Spacer(Modifier.width(10.dp))
                BotonIcono("fit_screen", ventana::alternarPantallaCompleta, descripcion = Frases.ventana.pantallaCompleta)
            }
        }
    }
}

@Composable
private fun BarraTiempo(e: EstadoReproductor, c: Controlador) {
    val dur = e.duracionS.coerceAtLeast(0.001)
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(22.dp).pointerHoverIcon(PointerIcon.Hand)
            .pointerInput(dur) { detectTapGestures { p -> c.irA(p.x / size.width * dur) } },
        contentAlignment = Alignment.CenterStart,
    ) {
        val ancho = maxWidth
        Box(Modifier.fillMaxWidth().height(5.dp).background(Color.White.copy(alpha = 0.22f), CircleShape))
        val bufer = ((e.posicionS + e.buferS) / dur).toFloat().coerceIn(0f, 1f)
        Box(Modifier.width(ancho * bufer).height(5.dp).background(Color.White.copy(alpha = 0.35f), CircleShape))
        val hecho = (e.posicionS / dur).toFloat().coerceIn(0f, 1f)
        Box(Modifier.width(ancho * hecho).height(5.dp).background(Color.White, CircleShape))
        Box(Modifier.padding(start = (ancho * hecho - 7.dp).coerceAtLeast(0.dp)).size(14.dp).background(Color.White, CircleShape))
    }
}

@Composable
private fun AvisoIdiomaReproductor(texto: String?, controles: Boolean, onCambiar: () -> Unit, onDescartar: () -> Unit, modifier: Modifier) {
    var reciente by remember(texto) { mutableStateOf(true) }
    LaunchedEffect(texto) {
        if (texto != null) {
            kotlinx.coroutines.delay(12_000)
            reciente = false
        }
    }
    AnimatedVisibility(texto != null && (reciente || controles), modifier = modifier, enter = fadeIn(), exit = fadeOut()) {
        Row(
            Modifier.widthIn(max = 760.dp).cristal(RoundedCornerShape(24.dp), Colores.CRISTAL_OPACO).padding(horizontal = 22.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(texto.orEmpty(), style = estiloFijo(Escala.CUERPO), modifier = Modifier.weight(1f, fill = false))
            BotonCristal(Frases.ficha.cambiarEnlace, onCambiar, icono = "swap_horiz", principal = true)
            BotonCristal(Frases.reproductor.seguirAsi, onDescartar)
        }
    }
}

@Composable
private fun Oferta(o: Oferta, c: Controlador, modifier: Modifier) {
    when (o) {
        is Oferta.Saltar -> BotonCristal(o.texto, c::ofertaPulsada, modifier, icono = "skip_next", sobreVideo = true)
        // Una sola pastilla: pulsarla pasa ya. Con la cuenta en marcha, su línea y un aspa pequeña al lado que la cancela.
        is Oferta.Siguiente -> Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BotonCristal(
                Frases.reproductor.siguienteEpisodio, c::ofertaPulsada, icono = "skip_next", sobreVideo = true,
                relleno = PaddingValues(horizontal = 18.dp, vertical = 13.dp), linea = o.restanteS?.let { avanceDeLaCuenta(it) },
            )
            if (o.restanteS != null) {
                BotonIcono(
                    "close", { c.cancelarSiguiente() }, Modifier.cristal(CircleShape, Colores.CRISTAL_OPACO), tamano = 36.dp,
                    descripcion = Frases.navegacion.cancelar,
                )
            }
        }
        // La pregunta va aparte, en el centro ([SiguesViendo]).
        is Oferta.SiguesViendo, Oferta.Ninguna -> Unit
    }
}

/** «¿Sigues viendo?», con el vídeo en pausa detrás de un velo. [siguiente]: el episodio que empezaría. */
@Composable
private fun SiguesViendo(siguiente: String?, restanteS: Int, foco: FocusRequester, onSeguir: () -> Unit, onSalir: () -> Unit) {
    Box(
        // El velo se queda los clics, para que no lleguen al vídeo.
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.width(520.dp).cristal(RoundedCornerShape(28.dp), Colores.CRISTAL_OPACO).padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(Frases.reproductor.siguesViendo, style = estiloFijo(Escala.TITULO_3, FontWeight.Bold))
            Text(
                listOfNotNull(siguiente, Frases.reproductor.seDetieneEn(restanteS)).joinToString(" · "),
                style = estiloFijo(Escala.CUERPO), color = Colores.TEXTO_2, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BotonCristal(Frases.reproductor.seguirViendo, onSeguir, Modifier.focusRequester(foco), icono = "play_arrow", principal = true)
                BotonCristal(Frases.reproductor.salir, onSalir)
            }
        }
    }
}

/** Hasta dónde llega la línea, de 0 a 1: va a la marca de cada segundo en ese segundo y, si la cuenta vuelve a empezar, sale de cero. */
@Composable
private fun avanceDeLaCuenta(restanteS: Int): FloatState {
    val avance = remember { mutableFloatStateOf(0f) }
    val objetivo = SiguienteSolo.avance(restanteS)
    LaunchedEffect(objetivo) {
        val desde = if (objetivo < avance.floatValue) 0f else avance.floatValue
        val inicio = withFrameNanos { it }
        do {
            val parte = withFrameNanos { ((it - inicio) / 1e9f).coerceIn(0f, 1f) }
            avance.floatValue = desde + (objetivo - desde) * parte
        } while (parte < 1f)
    }
    return avance
}

@Composable
private fun PanelLateral(titulo: String, onCerrar: () -> Unit, contenido: @Composable () -> Unit) {
    Column(
        // Deja ver la barra de abajo y el título: el panel no tapa los controles.
        Modifier.fillMaxHeight().width(400.dp).padding(start = 18.dp, end = 18.dp, top = 86.dp, bottom = 120.dp)
            .cristal(RoundedCornerShape(24.dp), Colores.CRISTAL_OPACO)
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(18.dp),
    ) {
        // El aspa a la vista: Esc o tocar fuera también lo cierran, pero con el ratón hay que verlo.
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(titulo, style = estiloFijo(Escala.TITULAR, FontWeight.Bold), modifier = Modifier.weight(1f).padding(start = 6.dp))
            BotonIcono("close", onCerrar, tamano = 40.dp, descripcion = Frases.ventana.cerrar)
        }
        contenido()
    }
}

@Composable
private fun PanelPistas(e: EstadoReproductor, c: Controlador, onCerrar: () -> Unit) {
    // Cada vez que se abre el panel vuelven plegados, salvo que se esté viendo uno de ellos.
    var verOtros by remember { mutableStateOf(e.otrosSubtitulos.any { it.elegida }) }
    PanelLateral(Frases.ventana.audioSubtitulosEImagen, onCerrar) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            item { Seccion(Frases.reproductor.audio) }
            if (e.audios.isEmpty()) item { Text(Frases.ventana.sinPistasDeAudio, style = estiloFijo(Escala.PIE_1), color = Colores.TEXTO_3) }
            items(e.audios) { o -> FilaPanel(o.texto, o.elegida, { o.id?.let(c::elegirAudio) }, lineas = 2) }
            item { Seccion(Frases.ajustes.subtitulos, Modifier.padding(top = 14.dp)) }
            // Lo latino y lo hecho con traductor no salen.
            items(e.subtitulos) { o -> FilaPanel(o.texto, o.elegida, { c.elegirSubtitulos(o) }, origen = o.origen) }
            // Solo informa: por qué no hay ninguno completo, o que aún se buscan.
            e.sinSubtitulos?.let { s ->
                item {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (e.buscandoSubtitulos) {
                            Text(Frases.reproductor.buscandoSubtitulos, style = estiloFijo(Escala.PIE_1), color = Colores.TEXTO_2)
                        } else {
                            Text(s.titulo, style = estiloFijo(Escala.PIE_1), color = Colores.TEXTO_2)
                            s.porque?.let { Text(it, style = estiloFijo(Escala.PIE_1), color = Colores.TEXTO_3) }
                        }
                    }
                }
            }
            if (e.otrosSubtitulos.isNotEmpty()) {
                item { FilaPlegada(if (verOtros) FrasesPistas.OCULTAR_OTROS else FrasesPistas.VER_OTROS) { verOtros = !verOtros } }
                if (verOtros) items(e.otrosSubtitulos) { o -> FilaPanel(o.texto, o.elegida, { c.elegirSubtitulos(o) }, origen = o.origen) }
            }
            if (e.subtitulos.size > 1 || e.otrosSubtitulos.isNotEmpty()) item { Sincronizar(e.desfaseSubtitulosMs, c) }
            item { Seccion(AjusteImagen.TITULO, Modifier.padding(top = 14.dp)) }
            items(AjusteImagen.entries) { a -> FilaPanel(a.nombre, a == e.ajusteImagen, { c.imagen(a) }, secundario = a.explicacion) }
            item { Text(Frases.ventana.teclaDeLaImagen, style = estiloFijo(Escala.PIE_1), color = Colores.TEXTO_3, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) }
        }
    }
}

@Composable
private fun PanelFuentes(
    e: EstadoReproductor, onCerrar: () -> Unit, onReintentar: () -> Unit,
    descartar: (app.balootv.cerebro.fuentes.MotivoDescarte) -> Unit, elegir: (app.balootv.cerebro.fuentes.Puntuado) -> Unit,
) {
    PanelLateral(Frases.ficha.cambiarEnlace, onCerrar) {
        // Lo que suena no es lo que se pidió: se aparta y se pasa al siguiente. Arriba, para no tener que buscarlo.
        if (e.fase is Fase.Reproduciendo) {
            // Uno debajo del otro: el panel es estrecho y en fila el segundo se cortaba.
            Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                app.balootv.cerebro.fuentes.MotivoDescarte.entries.forEach { m -> BotonCristal(m.boton(e.idiomas.contenido, e.rodadaEnEspanol), { descartar(m) }, Modifier.fillMaxWidth()) }
            }
        }
        if (e.fuentes.isEmpty()) {
            when {
                // Con la fuente elegida en la ficha, la lista llega aparte.
                e.buscandoFuentes -> Text(Frases.reproductor.buscandoFuentes, style = estiloFijo(Escala.CUERPO), color = Colores.TEXTO_2)
                e.listaFallida -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(Frases.reproductor.sinListaDeFuentes, style = estiloFijo(Escala.CUERPO), color = Colores.TEXTO_2)
                    BotonCristal(Frases.cuentas.reintentar, onReintentar, icono = "refresh")
                }
                else -> Text(Frases.reproductor.sinOtrasFuentes, style = estiloFijo(Escala.CUERPO), color = Colores.TEXTO_2)
            }
        }
        // La que suena, con el audio de verdad (el nombre de la publicación a veces lo dice mal).
        val lista = remember(app.balootv.escritorio.ui.tema.LocalCatalogo.current, e.fuentes, e.recomendada, e.sonando, e.variosServicios, e.servicio, e.anime, e.audioFuente, e.grupoAnterior, e.rodadaEnEspanol, app.balootv.cerebro.fuentes.VistaEnlacesAparato.actual) {
            ListasFuentes.de(e.fuentes, e.recomendada, e.sonando, e.variosServicios, e.servicio, e.anime, e.audioFuente, e.grupoAnterior, rodadaEnEspanol = e.rodadaEnEspanol)
        }
        ListaDeFuentes(lista, onElegir = { elegir(it.fuente) })
    }
}

/** Con «Preguntar siempre», los enlaces del siguiente episodio sobre el que se ve. */
@Composable
private fun PanelSiguiente(s: EligiendoSiguiente, servicio: String, onCerrar: () -> Unit, elegir: (app.balootv.cerebro.fuentes.Puntuado) -> Unit) {
    PanelLateral(s.titulo, onCerrar) {
        when (val l = s.lista) {
            is EstadoFuentes.Lista -> ListaParaElegir(l, servicio, elegir)
            is EstadoFuentes.Fallo -> Text(l.texto, style = estiloFijo(Escala.CUERPO), color = Colores.TEXTO_2)
            else -> Text(Frases.ventana.preguntandoALasFuentes, style = estiloFijo(Escala.CUERPO), color = Colores.TEXTO_2)
        }
    }
}

/** Los subtítulos a mano: adelantar o retrasar 0,25 s cada vez, con el valor a la vista y «Restablecer». */
@Composable
private fun Sincronizar(desfaseMs: Long, c: Controlador) {
    Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Seccion(DesfaseSubtitulos.TITULO)
        Text(DesfaseSubtitulos.AYUDA, style = estiloFijo(Escala.PIE_1), color = Colores.TEXTO_2, modifier = Modifier.padding(horizontal = 12.dp))
        Text(DesfaseSubtitulos.texto(desfaseMs), style = estiloFijo(Escala.CUERPO, FontWeight.Bold), modifier = Modifier.padding(horizontal = 12.dp))
        Row(Modifier.padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BotonCristal(DesfaseSubtitulos.ADELANTAR, c::adelantarSubtitulos, detalle = Frases.reproductor.antes(Frases.formatos.segundos(0.25)))
            BotonCristal(DesfaseSubtitulos.RETRASAR, c::retrasarSubtitulos, detalle = Frases.reproductor.despues(Frases.formatos.segundos(0.25)))
        }
        if (desfaseMs != 0L) BotonCristal(DesfaseSubtitulos.RESTABLECER, c::restablecerSubtitulos, Modifier.padding(horizontal = 6.dp))
    }
}

@Composable
private fun Seccion(texto: String, modifier: Modifier = Modifier) {
    Text(texto, style = estiloFijo(Escala.PIE_1, FontWeight.Bold), color = Colores.TEXTO_3, modifier = modifier.padding(start = 12.dp, bottom = 4.dp))
}

/** «1:02:05» o «4:07». */
fun tiempo(segundos: Double): String {
    val s = segundos.toLong().coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val r = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, r) else "%d:%02d".format(m, r)
}
