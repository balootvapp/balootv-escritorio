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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.balootv.escritorio.ui.componentes.BotonCristal
import app.balootv.escritorio.ui.componentes.BotonIcono
import app.balootv.escritorio.ui.componentes.FilaPanel
import app.balootv.escritorio.ui.componentes.ListaDeFuentes
import app.balootv.escritorio.ui.tema.Colores
import app.balootv.escritorio.ui.tema.Escala
import app.balootv.escritorio.ui.tema.TemaBalooTV
import app.balootv.escritorio.ui.tema.cristal
import app.balootv.escritorio.ui.tema.estiloFijo
import coil3.compose.AsyncImage
import app.balootv.cerebro.reproduccion.AjusteImagen
import app.balootv.cerebro.reproduccion.DesfaseSubtitulos
import app.balootv.cerebro.fuentes.ListasFuentes
import app.balootv.cerebro.reproduccion.Oferta
import app.balootv.cerebro.reproduccion.PanelAbierto
import kotlinx.coroutines.delay
import java.awt.Cursor
import java.awt.Point
import java.awt.Toolkit
import java.awt.image.BufferedImage

private enum class Panel { NINGUNO, PISTAS, FUENTES }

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

/** Cuánto siguen a la vista los controles tras mover el ratón. */
private const val CONTROLES_MS = 3_000L

/**
 * Los controles de BalooTV sobre el vídeo de mpv (van en la capa transparente de [VentanaVideo]): título y fuente
 * arriba; barra de tiempo y botones abajo, sobre un velo; panel «Audio y subtítulos» y «Cambiar enlace» a la derecha.
 * Se esconden solos (y el puntero con ellos) mientras se ve. Teclado: espacio pausa, flechas ±10 s, arriba y abajo el
 * volumen, F o doble clic pantalla completa, A el panel de audio y subtítulos (con la imagen), C el de fuentes, I el
 * modo de imagen (Ajustar, Rellenar, Estirar), N el siguiente episodio, Esc cierra el panel, sale de pantalla completa o sale.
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
    // Atado al episodio: al pasar al siguiente (botón, tecla N o la cuenta atrás) se cierra solo.
    var abierto by remember { mutableStateOf(PanelAbierto<Panel>()) }
    val panel = abierto.en(e.cambiosEpisodio) ?: Panel.NINGUNO
    fun ponerPanel(p: Panel) {
        abierto = if (p == Panel.NINGUNO) abierto.cerrar() else abierto.abrir(p, c.estado.value.cambiosEpisodio)
    }
    fun alternarPanel(p: Panel) {
        abierto = abierto.alternar(p, c.estado.value.cambiosEpisodio)
    }
    var ultimoMovimiento by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var visibles by remember { mutableStateOf(true) }
    val foco = remember { FocusRequester() }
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
    LaunchedEffect(visibles) {
        ventana.capa.cursor = if (visibles) Cursor.getDefaultCursor() else cursorInvisible
    }
    // La ventana de los controles puede activarse después de pedir el foco (Windows la activa al abrir el vídeo):
    // sin volver a pedirlo, Esc y el espacio no llegan hasta que se pulsa dentro.
    // También con un panel abierto: si nada tiene el foco, Esc no llega a nadie y el panel no se cierra con el teclado.
    // Y al abrir o cerrar un panel o cambiar de episodio, porque la fila o el botón que tenía el foco puede desaparecer
    // con él (elegir una fuente cierra el panel) y el foco se queda en el aire.
    val ventanaActiva = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(ventanaActiva, panel, e.cambiosEpisodio) { if (ventanaActiva) runCatching { foco.requestFocus() } }
    fun moverRaton() {
        ultimoMovimiento = System.currentTimeMillis()
    }
    val tecla: (Key) -> Boolean = { k ->
        moverRaton()
        when (k) {
            Key.Spacebar -> if (panel == Panel.NINGUNO) c.alternarPausa()
            Key.DirectionRight -> if (panel == Panel.NINGUNO) c.saltar(10.0)
            Key.DirectionLeft -> if (panel == Panel.NINGUNO) c.saltar(-10.0)
            Key.DirectionUp -> if (panel == Panel.NINGUNO) c.volumen(e.volumen + 5)
            Key.DirectionDown -> if (panel == Panel.NINGUNO) c.volumen(e.volumen - 5)
            Key.F, Key.F11 -> ventana.alternarPantallaCompleta()
            Key.A -> alternarPanel(Panel.PISTAS)
            Key.C -> alternarPanel(Panel.FUENTES)
            Key.I -> if (e.fase is Fase.Reproduciendo) {
                c.siguienteImagen()
                avisoImagen = c.estado.value.ajusteImagen
                cambiosImagen++
            }
            Key.N -> if (e.haySiguiente) c.siguiente()
            Key.Escape -> when {
                panel != Panel.NINGUNO -> ponerPanel(Panel.NINGUNO)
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

    TemaBalooTV { app.balootv.escritorio.ui.tema.Escalado {
        Box(
            Modifier.fillMaxSize().background(CASI_TRANSPARENTE)
                .focusRequester(foco).focusable()
                .onPreviewKeyEvent { k ->
                    if (k.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    // Con un panel abierto, espacio y flechas son para moverse por él.
                    if (panel != Panel.NINGUNO && k.key in TECLAS_SIN_PANEL) return@onPreviewKeyEvent false
                    tecla(k.key)
                }
                .onPointerEvent(PointerEventType.Move) { moverRaton() }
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
                Fase.Buscando, Fase.Preparando -> Espera(e, if (f == Fase.Buscando) "Buscando la mejor fuente…" else "Preparando el vídeo…")
                is Fase.Fallo -> Espera(e, null) {
                    Text(f.causa, style = estiloFijo(Escala.TITULAR, FontWeight.SemiBold), textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(max = 620.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 22.dp)) {
                        if (f.cambiar) BotonCristal("Cambiar enlace", { ponerPanel(Panel.FUENTES) }, icono = "swap_horiz", principal = true)
                        BotonCristal("Reintentar", c::reintentar, icono = "refresh")
                        // Puede faltar una fuente con castellano: a Ajustes › Fuentes, donde se añaden.
                        if (f.irAFuentes) BotonCristal("Ir a Fuentes", onFuentes, icono = "extension")
                        BotonCristal("Salir", onSalir, icono = "arrow_back")
                    }
                }
                Fase.Reproduciendo -> Unit
            }

            AnimatedVisibility(visibles && e.fase is Fase.Reproduciendo, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
                Controles(e, c, ventana, onSalir, abrirPanel = ::alternarPanel)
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
                AvisoIdiomaReproductor(e.avisoIdioma, visibles, { ponerPanel(Panel.FUENTES) }, c::descartarAvisoIdioma, Modifier.align(Alignment.TopCenter).padding(top = 150.dp))
            }

            // «Enlace descartado»: una línea arriba, también sobre la espera del enlace siguiente.
            AnimatedVisibility(e.aviso != null, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter).padding(top = 96.dp)) {
                var ultimo by remember { mutableStateOf("") }
                e.aviso?.let { ultimo = it }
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
                    Panel.NINGUNO -> Unit
                }
            }
        }
    } }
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
private fun Controles(e: EstadoReproductor, c: Controlador, ventana: VentanaVideo, onSalir: () -> Unit, abrirPanel: (Panel) -> Unit) {
    Box(Modifier.fillMaxSize()) {
        // Velo arriba y abajo: los textos se leen sobre una imagen clara.
        Box(Modifier.fillMaxWidth().height(150.dp).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.75f), Color.Transparent))))
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(230.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)))),
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp), verticalAlignment = Alignment.Top) {
            BotonIcono("arrow_back", onSalir, descripcion = "Volver")
            Column(Modifier.weight(1f).padding(start = 14.dp, top = 2.dp)) {
                Text(e.titulo, style = estiloFijo(Escala.TITULO_3, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val linea = listOfNotNull(e.subtitulo, e.fuente).joinToString(" · ")
                if (linea.isNotEmpty()) Text(linea, style = estiloFijo(Escala.PIE_1), color = Colores.TEXTO_2, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 32.dp, vertical = 24.dp)) {
            BarraTiempo(e, c)
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                BotonIcono("replay_10", { c.saltar(-10.0) }, descripcion = "Atrás 10 segundos")
                BotonIcono(if (e.pausa) "play_arrow" else "pause", c::alternarPausa, tamano = 54.dp, descripcion = if (e.pausa) "Reproducir" else "Pausa")
                BotonIcono("forward_10", { c.saltar(10.0) }, descripcion = "Adelante 10 segundos")
                if (e.haySiguiente) BotonIcono("skip_next", c::siguiente, descripcion = "Siguiente episodio")
                Text(
                    "${tiempo(e.posicionS)} / ${tiempo(e.duracionS)}", style = estiloFijo(Escala.PIE_1, FontWeight.SemiBold), color = Colores.TEXTO_2,
                    modifier = Modifier.padding(start = 14.dp),
                )
                Spacer(Modifier.weight(1f))
                BotonCristal("Audio y subtítulos", { abrirPanel(Panel.PISTAS) }, icono = "subtitles")
                Spacer(Modifier.width(10.dp))
                BotonCristal("Cambiar enlace", { abrirPanel(Panel.FUENTES) }, icono = "swap_horiz")
                Spacer(Modifier.width(10.dp))
                BotonIcono("fit_screen", ventana::alternarPantallaCompleta, descripcion = "Pantalla completa")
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
            BotonCristal("Cambiar enlace", onCambiar, icono = "swap_horiz", principal = true)
            BotonCristal("Seguir así", onDescartar)
        }
    }
}

@Composable
private fun Oferta(o: Oferta, c: Controlador, modifier: Modifier) {
    when (o) {
        is Oferta.Saltar -> BotonCristal(o.texto, c::ofertaPulsada, modifier, icono = "skip_next", principal = true)
        is Oferta.Siguiente -> Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BotonCristal("Siguiente episodio", c::ofertaPulsada, icono = "skip_next", principal = true, detalle = "En ${o.segundos} s")
            BotonCristal(null, c::descartarSiguiente, icono = "close", relleno = androidx.compose.foundation.layout.PaddingValues(12.dp))
        }
        Oferta.Ninguna -> Unit
    }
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
            BotonIcono("close", onCerrar, tamano = 40.dp, descripcion = "Cerrar")
        }
        contenido()
    }
}

@Composable
private fun PanelPistas(e: EstadoReproductor, c: Controlador, onCerrar: () -> Unit) {
    PanelLateral("Audio, subtítulos e imagen", onCerrar) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            item { Seccion("Audio") }
            if (e.audios.isEmpty()) item { Text("El vídeo no trae pistas de audio.", style = estiloFijo(Escala.PIE_1), color = Colores.TEXTO_3) }
            items(e.audios) { o -> FilaPanel(o.texto, o.elegida, { o.id?.let(c::elegirAudio) }, lineas = 2) }
            item { Seccion("Subtítulos", Modifier.padding(top = 14.dp)) }
            // Lo latino y lo hecho con traductor no salen.
            items(e.subtitulos) { o -> FilaPanel(o.texto, o.elegida, { c.elegirSubtitulos(o.id) }, origen = o.origen) }
            if (e.subtitulos.size > 1) item { Sincronizar(e.desfaseSubtitulosMs, c) }
            item { Seccion(AjusteImagen.TITULO, Modifier.padding(top = 14.dp)) }
            items(AjusteImagen.entries) { a -> FilaPanel(a.nombre, a == e.ajusteImagen, { c.imagen(a) }, secundario = a.explicacion) }
            item { Text("Tecla I para cambiarla sin abrir el panel.", style = estiloFijo(Escala.PIE_1), color = Colores.TEXTO_3, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) }
        }
    }
}

@Composable
private fun PanelFuentes(
    e: EstadoReproductor, onCerrar: () -> Unit, onReintentar: () -> Unit,
    descartar: (app.balootv.cerebro.fuentes.MotivoDescarte) -> Unit, elegir: (app.balootv.cerebro.fuentes.Puntuado) -> Unit,
) {
    PanelLateral("Cambiar enlace", onCerrar) {
        // Lo que suena no es lo que se pidió: se aparta y se pasa al siguiente. Arriba, para no tener que buscarlo.
        if (e.fase is Fase.Reproduciendo) {
            // Uno debajo del otro: el panel es estrecho y en fila el segundo se cortaba.
            Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                app.balootv.cerebro.fuentes.MotivoDescarte.entries.forEach { m -> BotonCristal(m.boton, { descartar(m) }, Modifier.fillMaxWidth()) }
            }
        }
        if (e.fuentes.isEmpty()) {
            when {
                // Con la fuente elegida en la ficha, la lista llega aparte.
                e.buscandoFuentes -> Text("Buscando las fuentes de este título…", style = estiloFijo(Escala.CUERPO), color = Colores.TEXTO_2)
                e.listaFallida -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("No se ha podido traer la lista de fuentes. Sigue sonando la que elegiste.", style = estiloFijo(Escala.CUERPO), color = Colores.TEXTO_2)
                    BotonCristal("Reintentar", onReintentar, icono = "refresh")
                }
                else -> Text("No hay otras fuentes para este título.", style = estiloFijo(Escala.CUERPO), color = Colores.TEXTO_2)
            }
        }
        // La que suena, con el audio de verdad (el nombre de la publicación a veces lo dice mal).
        val lista = remember(e.fuentes, e.recomendada, e.urlFuente, e.variosServicios, e.servicio, e.anime, e.audioFuente, e.grupoAnterior, app.balootv.cerebro.fuentes.VistaEnlacesAparato.actual) {
            ListasFuentes.de(e.fuentes, e.recomendada, e.urlFuente, e.variosServicios, e.servicio, e.anime, e.audioFuente, e.grupoAnterior)
        }
        ListaDeFuentes(lista, onElegir = { elegir(it.fuente) })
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
            BotonCristal(DesfaseSubtitulos.ADELANTAR, c::adelantarSubtitulos, detalle = "0,25 s antes")
            BotonCristal(DesfaseSubtitulos.RETRASAR, c::retrasarSubtitulos, detalle = "0,25 s después")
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
