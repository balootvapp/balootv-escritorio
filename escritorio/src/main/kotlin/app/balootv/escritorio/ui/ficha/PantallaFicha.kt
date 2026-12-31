package app.balootv.escritorio.ui.ficha

import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import app.balootv.escritorio.ui.cabecera.huecoDeFicha
import app.balootv.escritorio.ui.cabecera.TituloConLogo
import app.balootv.escritorio.ui.componentes.Pildora
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.withTimeoutOrNull
import app.balootv.cerebro.idioma.RegionEnUso
import app.balootv.cerebro.reproduccion.Avance
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.balootv.escritorio.ficha.EpisodioVista
import app.balootv.escritorio.ficha.FichaCompleta
import app.balootv.escritorio.ui.Destino
import app.balootv.cerebro.ajustes.SeccionAjustes
import app.balootv.escritorio.ui.Estados
import app.balootv.escritorio.ui.LocalVentana
import app.balootv.escritorio.ui.componentes.Aviso
import app.balootv.escritorio.ui.componentes.imagenSinVer
import app.balootv.escritorio.ui.componentes.BotonCristal
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import app.balootv.cerebro.catalogo.OpcionEpisodio
import app.balootv.escritorio.ui.componentes.BotonIcono
import app.balootv.escritorio.ui.componentes.FilaDeMenu
import app.balootv.escritorio.ui.componentes.MenuFlotante
import app.balootv.escritorio.ui.componentes.TarjetaDeMenu
import app.balootv.escritorio.ui.componentes.conMenu
import app.balootv.escritorio.ui.componentes.FilaCarteles
import app.balootv.escritorio.ui.componentes.FilaDesplazable
import app.balootv.escritorio.ui.componentes.ListaDeFuentes
import app.balootv.escritorio.ui.componentes.FondoEscena
import app.balootv.escritorio.ui.componentes.Icono
import app.balootv.escritorio.ui.componentes.NotaImdb
import app.balootv.escritorio.ui.componentes.Progreso
import app.balootv.escritorio.ui.componentes.pulsable
import app.balootv.escritorio.ui.componentes.resaltado
import app.balootv.escritorio.ui.tema.Colores
import app.balootv.escritorio.ui.tema.Escala
import app.balootv.escritorio.ui.tema.Medidas
import app.balootv.escritorio.ui.tema.cristal
import app.balootv.escritorio.ui.tema.estilo
import app.balootv.escritorio.ui.tema.estiloDescripcion
import coil3.compose.AsyncImage
import app.balootv.cerebro.fuentes.ListasFuentes
import app.balootv.cerebro.fuentes.Puntuado
import java.time.Instant

private val RADIO = RoundedCornerShape(8.dp)
private val PILDORA = RoundedCornerShape(50)

/**
 * La ficha de la tele en el PC: la imagen del título de fondo, el logo o el nombre, la nota, la línea de datos, la
 * sinopsis y los botones (Reproducir, Cambiar enlace, Mi lista); en series, las temporadas y sus episodios; después la
 * saga, «Más como esta» y «Dirección y reparto».
 */
@Composable
fun PantallaFicha(e: Estados, d: Destino.Ficha) {
    val ambito = rememberCoroutineScope()
    val ventana = LocalVentana.current
    val app = e.app
    lateinit var estado: EstadoFicha
    estado = remember(d) {
        EstadoFicha(app, ambito, d, reproducir = { p ->
            e.reproductor.abrir(p, ventana, irAFuentes = {
                e.ajustes.elegirSeccion(SeccionAjustes.FUENTES)
                e.navegacion.encima(Destino.Ajustes)
            }, alFallar = estado::avisar) { estado.alVolver(); e.inicio.refrescar() }
        }, alMarcar = { e.inicio.refrescar() })
    }
    LaunchedEffect(d) {
        estado.cargar()
        RegionEnUso.flujo.drop(1).collect { estado.otraRegion() }
    }
    DisposableEffect(estado) {
        val capa = { estado.cerrarMenu() || estado.cerrarFuentes() }
        e.navegacion.capa = capa
        e.fichaAbierta = estado
        onDispose { if (e.navegacion.capa === capa) e.navegacion.capa = null }
    }
    val lista by app.miLista.titulos.collectAsState()
    val enLista = remember(lista, estado.ficha) { estado.enLista() }
    val f = estado.ficha
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // A la medida de la ventana: el fondo ocupa la pantalla entera y la cabecera baja hasta poco más
        // de la mitad, para que con lo de debajo no quede media pantalla vacía.
        val alto = maxHeight
        FondoEscena(f?.tarjeta?.fondo ?: d.tarjeta.fondo, alto = maxOf(Medidas.ALTO_FONDO + 140.dp, alto))
        // Al volver de una persona (o de otra ficha), donde estaba: la ficha se vuelve a montar y sus filas llegan
        // poco a poco, así que se espera a que esté la que se veía arriba (por su clave) y se baja hasta ella.
        val lista = rememberLazyListState()
        val claves = listOfNotNull(
            "volver", "cabecera", "episodios".takeIf { f?.serie == true }, "saga".takeIf { estado.saga != null },
            "parecidas".takeIf { f?.parecidas?.isNotEmpty() == true }, "reparto".takeIf { f?.reparto?.isNotEmpty() == true },
        )
        val clavesAlDia by rememberUpdatedState(claves)
        LaunchedEffect(d) {
            val (clave, desplazamiento) = e.navegacion.posiciones.remove(d) ?: return@LaunchedEffect
            // Con la ficha ya cargada: antes, la cabecera es más baja y el desplazamiento no cabría.
            withTimeoutOrNull(5_000) { snapshotFlow { if (estado.ficha == null) -1 else clavesAlDia.indexOf(clave) }.first { it >= 0 } }
                ?.let { i -> withFrameNanos { }; lista.scrollToItem(i, desplazamiento) }
        }
        DisposableEffect(d, lista) {
            onDispose {
                val arriba = lista.layoutInfo.visibleItemsInfo.firstOrNull()
                if (arriba != null && e.navegacion.pila.any { it === d }) e.navegacion.posiciones[d] = arriba.key to lista.firstVisibleItemScrollOffset
            }
        }
        LazyColumn(Modifier.fillMaxSize(), state = lista, contentPadding = PaddingValues(bottom = 56.dp), verticalArrangement = Arrangement.spacedBy(26.dp)) {
            item(key = "volver") {
                BotonCristal(Frases.navegacion.volver, { e.navegacion.atras() }, Modifier.padding(start = Medidas.MARGEN, top = 22.dp), icono = "arrow_back")
            }
            item(key = "cabecera") {
                when {
                    estado.fallo -> Aviso(Frases.ventana.sinFicha, Frases.ventana.tmdbNoResponde, onReintentar = estado::cargar)
                    else -> Cabecera(estado, f, d, enLista, Modifier.heightIn(min = alto * ALTO_CABECERA_FICHA))
                }
            }
            if (f != null && f.serie) item(key = "episodios") { Episodios(estado) }
            estado.saga?.let { s ->
                item(key = "saga") {
                    FilaCarteles(s.nombre, s.partes.map { it.tarjeta }, {}, { e.navegacion.ir(Destino.Ficha(it)) })
                }
            }
            if (f != null && f.parecidas.isNotEmpty()) item(key = "parecidas") {
                FilaCarteles(Frases.ventana.masComoEsta, f.parecidas, {}, { e.navegacion.ir(Destino.Ficha(it)) })
            }
            // Lo último de la ficha; sin nadie que enseñar, sin fila.
            if (f != null && f.reparto.isNotEmpty()) item(key = "reparto") {
                FilaReparto(f.reparto) { e.navegacion.ir(Destino.Persona(it)) }
            }
        }
        if (estado.fuentes != EstadoFuentes.Cerrado) PanelFuentes(estado, Modifier.align(Alignment.CenterEnd))
        estado.aviso?.let { texto -> AvisoFlotante(texto.texto, estado::quitarAviso, Modifier.align(Alignment.BottomCenter)) }
        MenuEpisodio(estado)
    }
}

/** El menú de un episodio: marcarlo o desmarcarlo, a él o a su temporada. Lo de la temporada se pregunta en el mismo menú. */
@Composable
private fun MenuEpisodio(e: EstadoFicha) {
    MenuFlotante(e.menu, { it.donde }, { e.cerrarMenu() }) { m -> TarjetaMenuEpisodio(m, e.conCuenta, { e.elegirEnMenu(m, it) }, { e.cerrarMenu() }) }
}

@Composable
fun TarjetaMenuEpisodio(m: EstadoFicha.MenuAbierto, conCuenta: Boolean, onElegir: (OpcionEpisodio) -> Unit, onCancelar: () -> Unit) {
    val textos = Frases.acciones
    val pregunta = m.pregunta
    if (pregunta == null) {
        TarjetaDeMenu(m, m.episodio.nombre ?: Frases.ficha.episodio(m.episodio.numero), m.episodio.etiqueta, m.opciones.map { o -> FilaDeMenu(o.icono, o.texto) { onElegir(o) } }, ancho = 340.dp)
        return
    }
    val marcar = pregunta == OpcionEpisodio.MARCAR_TEMPORADA
    TarjetaDeMenu(
        m,
        if (marcar) textos.marcarTemporadaVista(m.episodio.temporada) else textos.quitarTemporadaDeLoVisto(m.episodio.temporada),
        if (marcar) textos.seMarcanSusEpisodios(conCuenta) else textos.seBorraLoVistoDeLaTemporada(conCuenta),
        // Lo que se borra no vuelve: el foco empieza en «Cancelar».
        listOf(
            FilaDeMenu("close", Frases.navegacion.cancelar, onCancelar),
            FilaDeMenu(pregunta.icono, if (marcar) textos.marcar else Frases.ajustes.quitar) { onElegir(pregunta) },
        ),
        lineas = 4, ancho = 340.dp,
    )
}

private val OpcionEpisodio.icono: String
    get() = when (this) {
        OpcionEpisodio.MARCAR_VISTO -> "check"
        OpcionEpisodio.MARCAR_TEMPORADA -> "check_circle"
        OpcionEpisodio.MARCAR_NO_VISTO, OpcionEpisodio.DESMARCAR_TEMPORADA -> "close"
    }

/** Hasta dónde llega la cabecera de la ficha, en parte del alto de la ventana (sin contar «Volver»). */
private const val ALTO_CABECERA_FICHA = 0.52f

@Composable
private fun Cabecera(estado: EstadoFicha, f: FichaCompleta?, d: Destino.Ficha, enLista: Boolean, modifier: Modifier = Modifier) {
    val t = f?.tarjeta ?: d.tarjeta
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = Medidas.MARGEN).padding(top = 60.dp)) {
        Column(Modifier.widthIn(max = maxWidth * 0.58f).align(Alignment.BottomStart), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // El logotipo, con el trato de la cabecera: en blanco si es oscuro y el nombre si no se leería o no llega.
            TituloConLogo(huecoDeFicha(t.logo, sabido = f != null || estado.fallo), t.nombre, alto = 120.dp, ancho = 420.dp, vacio = 96.dp) {
                Text(t.nombre, style = estilo(Escala.TITULO_1, FontWeight.Bold), maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            Row(Modifier.height(24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                estado.nota?.let { NotaImdb(it) }
                Text(f?.linea(estado.temporadas.count { it > 0 }.takeIf { it > 0 }) ?: t.detalle.orEmpty(), style = estilo(Escala.PIE_1, FontWeight.SemiBold), color = Colores.TEXTO_2, maxLines = 1)
            }
            f?.tituloOriginal?.let { Text(Frases.ventana.tituloOriginal(it), style = estilo(Escala.PIE_1), color = Colores.TEXTO_3, maxLines = 1) }
            f?.poscreditos?.let { Etiqueta(it.texto, "sports_score") }
            (f?.tarjeta?.sinopsis ?: t.sinopsis)?.let {
                Text(it, style = estiloDescripcion(Escala.CUERPO), color = Colores.TEXTO_2, maxLines = 5, overflow = TextOverflow.Ellipsis)
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                val elegidos by estado.elegidos.collectAsState()
                val elegido = remember(elegidos, f, estado.toca) { estado.conElElegido() }
                val (texto, detalle) = textoReproducir(estado, f, elegido)
                BotonCristal(texto, { estado.reproducir() }, icono = "play_arrow", principal = true, detalle = detalle)
                BotonCristal(Frases.ficha.cambiarEnlace, estado::abrirFuentes, icono = "swap_horiz")
                // Ya en Mi lista se enciende, con el icono relleno; si no, de contorno, como una acción por hacer.
                BotonCristal(if (enLista) Frases.ajustes.enMiLista else Frases.ficha.miLista, estado::alternarLista, icono = if (enLista) "bookmark_fill" else "bookmark_add", activo = enLista)
                if (estado.noSigue) BotonCristal(Frases.acciones.volverASeguir, estado::volverASeguir, icono = "refresh")
            }
            estado.anunciado?.let { e ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icono("event", 16.dp, Colores.TEXTO_2)
                    Text("${e.etiqueta} · ${e.estreno(Instant.now())}", style = estilo(Escala.PIE_1, FontWeight.SemiBold), color = Colores.TEXTO_2, maxLines = 1)
                }
            }
            if (f == null && !estado.fallo) Text(Frases.ventana.preparandoLaFicha, style = estilo(Escala.PIE_1), color = Colores.TEXTO_3)
        }
    }
}

/**
 * «Reproducir» / «Seguir» con lo que queda, o en series el episodio que toca. Con el [elegido] a mano la otra vez se dice, en el sitio
 * del nombre del episodio.
 */
private fun textoReproducir(estado: EstadoFicha, f: FichaCompleta?, elegido: Boolean): Pair<String, String?> {
    val conElElegido = Frases.ficha.conElEnlaceElegido.takeIf { elegido }
    if (f == null) return Frases.ficha.reproducir to null
    if (f.serie) {
        val t = estado.toca ?: return Frases.ficha.reproducir to null
        val medias = estado.aMedias[t.temporada to t.numero]?.takeIf(Avance::aMedias)
        return (if (medias != null) Frases.ventana.seguir else Frases.ficha.reproducir) to listOfNotNull(t.etiqueta, conElElegido ?: t.nombre).joinToString(" · ")
    }
    val p = estado.progreso?.takeIf(Avance::aMedias) ?: return Frases.ficha.reproducir to conElElegido
    val quedan = f.duracionMin?.let { ((100 - p) / 100 * it).toInt().coerceAtLeast(1) }
    val donde = quedan?.let { Frases.ventana.quedan(FichaCompleta.duracion(it)) } ?: Frases.ventana.dondeLoDejaste
    return Frases.ventana.seguir to listOfNotNull(donde, conElElegido).joinToString(" · ")
}

@Composable
private fun Etiqueta(texto: String, icono: String) {
    Row(
        Modifier.cristal(PILDORA).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icono(icono, 16.dp, Colores.TEXTO_2)
        Text(texto, style = estilo(Escala.PIE_1, FontWeight.SemiBold), color = Colores.TEXTO_2)
    }
}

@Composable
private fun Episodios(e: EstadoFicha) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
            e.cargandoEpisodios && e.episodios.isEmpty() ->
                Text(Frases.ventana.preparandoLosEpisodios, Modifier.padding(start = Medidas.MARGEN), style = estilo(Escala.PIE_1), color = Colores.TEXTO_3)
            e.falloEpisodios -> Aviso(Frases.ventana.sinEpisodios, Frases.ventana.sinEpisodiosTexto, onReintentar = e::reintentarEpisodios)
            else -> {
                if (e.temporadas.size > 1) {
                    // Con flechas al pasar el ratón, como las filas: con muchas temporadas (hay series con casi cuarenta) las
                    // últimas quedaban fuera y la rueda del ratón no mueve una fila horizontal.
                    FilaDesplazable(null, cuantos = e.temporadas.size) { relleno, estadoTemporadas ->
                        LaunchedEffect(e.temporadas.size) {
                            val i = e.temporadas.indexOf(e.temporada)
                            if (i > 2) estadoTemporadas.scrollToItem(i - 2)
                        }
                        LazyRow(
                            state = estadoTemporadas,
                            contentPadding = PaddingValues(start = relleno.calculateStartPadding(LayoutDirection.Ltr), end = relleno.calculateEndPadding(LayoutDirection.Ltr)),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(e.temporadas) { t -> Pildora(if (t > 0) Frases.ficha.temporadaNumero(t) else Frases.ficha.especiales, t == e.temporada) { e.elegirTemporada(t) } }
                        }
                    }
                } else {
                    Text(Frases.reproductor.episodios, Modifier.padding(start = Medidas.MARGEN), style = estilo(Escala.TITULAR, FontWeight.Bold))
                }
                val lista = e.deTemporada
                FilaDesplazable(null, cuantos = lista.size) { relleno, estadoLista ->
                    LaunchedEffect(e.temporada, e.toca) {
                        val donde = e.anunciado ?: e.toca
                        val i = lista.indexOfFirst { it.temporada == donde?.temporada && it.numero == donde?.numero }
                        if (i > 0) estadoLista.scrollToItem(i)
                    }
                    LazyRow(state = estadoLista, contentPadding = relleno, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        items(lista, key = { "${it.temporada}:${it.numero}" }) { ep ->
                            TarjetaEpisodio(
                                ep, visto = (ep.temporada to ep.numero) in e.vistos, progreso = e.aMedias[ep.temporada to ep.numero],
                                toca = ep == e.toca,
                                onMenu = if (e.opcionesDe(ep).isEmpty()) null else ({ donde, volver -> e.abrirMenu(ep, donde, volver) }),
                            ) { e.reproducir(ep) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TarjetaEpisodio(
    ep: EpisodioVista, visto: Boolean, progreso: Double?, toca: Boolean,
    /** El menú del episodio, con el clic derecho, la tecla de menú o el botón «⋯»; null si no hay nada que marcar. */
    onMenu: ((donde: Offset, volver: (() -> Unit)?) -> Unit)? = null,
    onClick: () -> Unit,
) {
    val i = remember { MutableInteractionSource() }
    val luz = resaltado(i)
    val escala by animateFloatAsState(if (luz) 1.05f else 1f, tween(150))
    Column(Modifier.width(Medidas.ANCHO_SEGUIR), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier.fillMaxWidth().height(Medidas.ANCHO_SEGUIR * 9f / 16f)
                .graphicsLayer { scaleX = escala; scaleY = escala }
                .clip(RADIO).background(Colores.TARJETA)
                .border(if (luz || toca) 2.dp else 0.dp, if (luz) Color.White else if (toca) Colores.ELEGIDO else Color.Transparent, RADIO)
                .then(if (onMenu == null) Modifier else Modifier.conMenu(ep.temporada to ep.numero, onMenu))
                .pulsable(i, onClick),
        ) {
            ep.imagen?.let { AsyncImage(imagenSinVer(it, sinVer = !visto && progreso == null), contentDescription = ep.nombre, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            if (luz) {
                Box(Modifier.align(Alignment.Center).size(44.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
                    Icono("play_arrow", 26.dp, Color.Black)
                }
            }
            if (visto) {
                Box(Modifier.align(Alignment.TopEnd).padding(8.dp).background(Colores.CRISTAL_OPACO, CircleShape).padding(3.dp)) {
                    Icono("check", 16.dp)
                }
            }
            progreso?.takeIf(Avance::aMedias)?.let {
                Progreso((it / 100).toFloat(), Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(10.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(listOfNotNull("E${ep.numero}", ep.nombre).joinToString(" · "), Modifier.weight(1f),
                style = estilo(Escala.PIE_1, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            onMenu?.let { abrir ->
                val sitio = remember { arrayOfNulls<LayoutCoordinates>(1) }
                val foco = remember { FocusRequester() }
                BotonIcono(
                    "more_horiz", { sitio[0]?.takeIf { it.isAttached }?.let { c -> abrir(c.localToRoot(Offset(0f, c.size.height.toFloat()))) { runCatching { foco.requestFocus() } } } },
                    Modifier.onGloballyPositioned { sitio[0] = it }.focusRequester(foco), tamano = 32.dp, descripcion = Frases.acciones.opcionesDeEpisodio(ep.etiqueta),
                )
            }
        }
        val linea = listOfNotNull(ep.estreno(Instant.now()), ep.duracionMin?.let { FichaCompleta.duracion(it) }, ep.sinopsis).joinToString(" · ")
        if (linea.isNotEmpty()) Text(linea, style = estilo(Escala.PIE_2), color = Colores.TEXTO_3, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * «Cambiar enlace» desde la ficha: el mismo panel de cristal que en el reproductor, a la derecha. Con «Preguntar siempre» lo abre también
 * Reproducir, y arriba dice qué se va a ver.
 */
@Composable
private fun PanelFuentes(e: EstadoFicha, modifier: Modifier) {
    Column(
        modifier.fillMaxHeight().width(420.dp).padding(18.dp)
            .cristal(RoundedCornerShape(24.dp), Colores.PANEL_SOLIDO)
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                e.tituloFuentes ?: Frases.ficha.cambiarEnlace, Modifier.weight(1f).padding(start = 6.dp),
                style = estilo(Escala.TITULAR, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            app.balootv.escritorio.ui.componentes.BotonIcono("close", { e.cerrarFuentes() }, tamano = 36.dp, descripcion = Frases.ventana.cerrar)
        }
        val debajo = e.episodioFuentes?.takeIf { e.tituloFuentes == null }
        if (debajo == null) {
            Spacer(Modifier.height(10.dp))
        } else {
            Text(debajo, Modifier.padding(start = 6.dp, top = 2.dp, bottom = 10.dp),
                style = estilo(Escala.PIE_1), color = Colores.TEXTO_3, maxLines = 1)
        }
        when (val f = e.fuentes) {
            EstadoFuentes.Buscando -> Text(Frases.ventana.preguntandoALasFuentes, Modifier.padding(6.dp), style = estilo(Escala.CUERPO), color = Colores.TEXTO_2)
            is EstadoFuentes.Fallo -> Text(f.texto, Modifier.padding(6.dp), style = estilo(Escala.CUERPO), color = Colores.TEXTO_2)
            is EstadoFuentes.Lista -> {
                ListaParaElegir(f, e.servicio) { e.elegirFuente(it) }
            }
            EstadoFuentes.Cerrado -> Unit
        }
    }
}

/** Los enlaces de [f], por grupos, antes de abrir ninguno. */
@Composable
internal fun ListaParaElegir(f: EstadoFuentes.Lista, servicio: String, onElegir: (Puntuado) -> Unit) {
    val lista = remember(f, servicio, app.balootv.cerebro.fuentes.VistaEnlacesAparato.actual, app.balootv.escritorio.ui.tema.LocalCatalogo.current) {
        ListasFuentes.de(
            f.fuentes, f.recomendada, null, f.variosServicios, servicio, f.peticion.anime,
            grupoAnterior = f.peticion.grupoDelAnterior,
        )
    }
    ListaDeFuentes(lista, onElegir = { onElegir(it.fuente) })
}

@Composable
private fun AvisoFlotante(texto: String, onCerrar: () -> Unit, modifier: Modifier) {
    LaunchedEffect(texto) { kotlinx.coroutines.delay(6000); onCerrar() }
    Row(
        modifier.padding(bottom = 28.dp).widthIn(max = 640.dp).cristal(RoundedCornerShape(16.dp), Colores.CRISTAL_OPACO).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icono("error", 20.dp, Colores.TEXTO_2)
        Text(texto, Modifier.weight(1f, fill = false), style = estilo(Escala.CUERPO), color = Colores.TEXTO)
        app.balootv.escritorio.ui.componentes.BotonIcono("close", onCerrar, tamano = 32.dp, descripcion = Frases.ventana.cerrar)
    }
}
