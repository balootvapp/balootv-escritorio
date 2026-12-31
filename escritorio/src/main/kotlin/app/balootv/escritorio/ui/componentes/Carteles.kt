package app.balootv.escritorio.ui.componentes

import androidx.compose.runtime.rememberUpdatedState
import app.balootv.cerebro.textos.Frases
import app.balootv.escritorio.ui.cabecera.LocalPrecargaLogos
import app.balootv.escritorio.ui.cabecera.TituloConLogo
import app.balootv.cerebro.cabecera.HuecoTitulo
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.balootv.cerebro.catalogo.Catalogo
import app.balootv.cerebro.catalogo.LogosPlataforma
import app.balootv.cerebro.catalogo.TipoFila
import app.balootv.escritorio.inicio.EnTuLista
import app.balootv.escritorio.modelo.InsigniaPlataforma
import app.balootv.escritorio.modelo.Tarjeta
import app.balootv.escritorio.ui.tema.LocalCatalogo
import app.balootv.escritorio.ui.tema.Colores
import app.balootv.escritorio.ui.tema.Escala
import app.balootv.escritorio.ui.tema.Medidas
import app.balootv.escritorio.ui.tema.estiloDescripcion
import app.balootv.escritorio.ui.tema.estiloFijo
import app.balootv.cerebro.carteles.Avance
import app.balootv.cerebro.carteles.ContenidoCartel
import app.balootv.cerebro.carteles.DatosCarteles
import app.balootv.cerebro.carteles.EsperaDeEstilo
import app.balootv.cerebro.carteles.EstiloCartel
import app.balootv.cerebro.carteles.EtiquetaCartel
import app.balootv.cerebro.carteles.FichaCartel
import app.balootv.cerebro.carteles.FormaCartel
import app.balootv.cerebro.carteles.FormaNotas
import app.balootv.cerebro.carteles.LoSabido
import app.balootv.cerebro.carteles.OpcionesCarteles
import app.balootv.cerebro.carteles.ProgresoEnCarteles
import app.balootv.cerebro.carteles.SitioNota
import app.balootv.cerebro.carteles.TituloCartel
import app.balootv.cerebro.carteles.VistoEnCartel
import app.balootv.escritorio.carteles.CartelAPintar
import app.balootv.escritorio.carteles.LocalCarteles
import app.balootv.escritorio.carteles.anchoCartel
import app.balootv.escritorio.carteles.paraCartel
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.crossfade
import kotlinx.coroutines.delay
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val RADIO_CARTEL = RoundedCornerShape(8.dp)

/**
 * Un cartel de la tele: al pasar el ratón (o con el foco del teclado) crece un poco, se bordea de blanco y avisa con
 * [onFoco] para que la cabecera enseñe ese título. Con el clic derecho o la tecla de menú, su menú ([conMenu]).
 *
 * Con un estilo de Ajustes › Catálogo › «Carteles» que escribe algo, sale compuesto en una sola imagen
 * (`CartelCompuesto`); si no, el de siempre: la imagen tal cual y, sin ella, el nombre sobre el fondo de la tarjeta.
 * Si el compuesto falla, también el de siempre.
 *
 * Las marcas van encima y son las mismas en todos los estilos: el logo de la plataforma arriba a la izquierda y, a la
 * derecha, lo ya visto o lo que está en Mi lista ([marcaLista]; en Mi lista, no). Cada una se puede quitar en «Carteles».
 *
 * Sin cambio a la vista: mientras no se sabe lo que va escrito, el cartel no pinta el de siempre para cambiarlo
 * enseguida; deja su hueco ([EsperaDeEstilo]) y sale ya compuesto. Si tarda más del tope o falla, el de siempre.
 */
@Composable
fun Cartel(
    t: Tarjeta,
    onFoco: (Tarjeta) -> Unit,
    onClick: (Tarjeta) -> Unit,
    modifier: Modifier = Modifier,
    ancho: Dp = anchoCartel(),
    conNombre: Boolean = false,
    marcaLista: Boolean = true,
) {
    val i = remember { MutableInteractionSource() }
    val claves = if (marcaLista) LocalEnTuLista.current else emptySet()
    val enLista = remember(claves, t.serie, t.id, t.imdb) { EnTuLista.contiene(claves, t.serie, t.id, t.imdb) }
    val vistos = if (marcaLista) LocalVistos.current else emptySet()
    val vista = remember(vistos, t.serie, t.id, t.imdb) { EnTuLista.contiene(vistos, t.serie, t.id, t.imdb) }
    val luz = resaltado(i)
    val escala by animateFloatAsState(if (luz) 1.06f else 1f, tween(150))
    val plataforma = insigniaDe(t)
    val enUso = LocalCarteles.current
    val o = enUso.opciones
    val para = remember(t.id, t.imdb, t.serie) { t.paraCartel() }
    val avance = if (!vista && (o.porDondeVas || o.aspecto.ano)) ProgresoEnCarteles.de(enUso.avances, para) else null
    val compuesto = when {
        !o.talCual -> contenidoDe(para, t.cartel, t.nombre, o, enUso.datos, avance, vista, t.rotulo)
        // Con el estilo de siempre, el día de «Episodios de esta semana» se compone igual. No le falta nada, así que sale de una vez.
        t.rotulo != null -> remember(t.nombre, t.serie, t.cartel, avance, vista, o, t.rotulo, LocalCatalogo.current) {
            Compuesto(ContenidoCartel.de(t.nombre, t.serie, t.cartel, FichaCartel(), null, avance, vista, o, rotulo = t.rotulo), hueco = false)
        }
        else -> null
    }
    // Si su imagen no llega, el cartel de siempre (hasta que vuelva a salir en pantalla) y no un hueco.
    var fallido by remember(compuesto?.contenido) { mutableStateOf(false) }
    val contenido = compuesto?.contenido.takeUnless { fallido }
    val anchoPx = with(androidx.compose.ui.platform.LocalDensity.current) { ancho.roundToPx() }
    // Lo último pintado: al llegar un dato más (la nota), se pasa de una imagen a otra sin volver al hueco.
    val pintada = remember(para) { arrayOfNulls<MemoryCache.Key>(1) }
    var pintado by remember(para) { mutableStateOf(false) }
    // Si el de siempre ya salió (lo escrito tardó más del tope), no se vuelve al hueco: se queda debajo hasta que el
    // compuesto ha terminado de entrar encima.
    var salioBasico by remember(para) { mutableStateOf(false) }
    var tapado by remember(para) { mutableStateOf(false) }
    val hueco = compuesto != null && !fallido && (compuesto.hueco || contenido != null && !salioBasico && !pintado)
    val basico = contenido == null && !hueco
    androidx.compose.runtime.SideEffect { if (basico && compuesto != null && !salioBasico) salioBasico = true }
    androidx.compose.runtime.LaunchedEffect(pintado) {
        if (pintado) {
            delay(300L)
            tapado = true
        }
    }
    val basicoDebajo = contenido != null && salioBasico && !tapado
    // La cabecera enseña también el logo, aunque llegue después del cartel.
    if (luz) androidx.compose.runtime.LaunchedEffect(t.id, plataforma) { onFoco(if (plataforma == t.plataforma) t else t.copy(plataforma = plataforma)) }
    Column(modifier.width(ancho), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier.fillMaxWidth().height(ancho * 1.5f)
                .graphicsLayer { scaleX = escala; scaleY = escala }
                .clip(RADIO_CARTEL)
                // La Entrada tiene dos muescas por las que se ve lo de detrás.
                .background(if (contenido?.estilo == EstiloCartel.ENTRADA && pintado && !basicoDebajo) Color.Transparent else Colores.TARJETA)
                .border(if (luz) 2.dp else 0.dp, if (luz) Color.White else Color.Transparent, RADIO_CARTEL)
                .conMenu(t)
                .pulsable(i) { onClick(t) },
        ) {
            if (basico || basicoDebajo) {
                if (t.cartel != null) {
                    AsyncImage(
                        t.cartel, contentDescription = t.nombre, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                        colorFilter = if (vista && o.visto == VistoEnCartel.GRIS) FiltroGris else null,
                    )
                } else {
                    Text(t.nombre, Modifier.align(Alignment.BottomStart).padding(10.dp), style = estiloFijo(Escala.PIE_1, FontWeight.Bold), maxLines = 4)
                }
            }
            if (contenido != null) {
                val contexto = LocalPlatformContext.current
                val peticion = remember(contenido, anchoPx) {
                    ImageRequest.Builder(contexto).data(CartelAPintar(contenido, anchoPx)).crossfade(150).placeholderMemoryCacheKey(pintada[0]).build()
                }
                AsyncImage(
                    model = peticion, contentDescription = t.nombre, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                    onSuccess = { pintada[0] = it.result.memoryCacheKey; pintado = true },
                    onError = { fallido = true },
                )
            }
            // Con el hueco no hay imagen, ni nombre, ni marcas: todo sale a la vez.
            if (!hueco) {
                MarcasDelCartel(
                    o = o, e = o.tamano.factor, logo = plataforma.takeIf { o.plataforma },
                    vista = vista && o.visto == VistoEnCartel.MARCA, enLista = enLista && !vista && o.enMiLista,
                    avance = avance.takeIf { o.porDondeVas },
                    porSalir = contenido?.etiqueta == EtiquetaCartel.PROXIMAMENTE, bajan = contenido?.bajan == true,
                    aLaIzquierda = contenido != null && o.marcasALaIzquierda,
                )
            }
        }
        if (conNombre) {
            Text(t.nombre, style = estiloFijo(Escala.PIE_1, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            t.detalle?.let { Text(it, style = estiloFijo(Escala.PIE_2), color = Colores.TEXTO_3, maxLines = 1) }
        }
    }
}

/** Lo que se sabe del cartel con estilo de un título: qué pintar (null: aún nada, o el de siempre) y si deja su hueco. */
private class Compuesto(val contenido: ContenidoCartel?, val hueco: Boolean)

/**
 * Lo que va en el cartel de [para] con el estilo de [o]: lo que ya está en memoria sale al momento y lo que falta se
 * pide una vez (la petición se corta si el cartel sale de la pantalla). Misma regla que la tele y el móvil.
 */
@Composable
private fun contenidoDe(
    para: TituloCartel, cartel: String?, nombre: String, o: OpcionesCarteles, datos: DatosCarteles, avance: Avance?, visto: Boolean,
    /** Ver [Tarjeta.rotulo]. Con él hay algo que componer aunque no se sepa nada más. */
    rotulo: String? = null,
): Compuesto {
    val conClave = datos.conClave()
    // Lo que se pide depende de estas opciones; con otra letra o en otra escala vale lo mismo.
    val pide = listOf(LocalRegion.current, o.arte, o.aspecto.genero, o.aspecto.ano, o.aspecto.nota, o.websEnUso(conClave).takeIf { o.aspecto.nota.conWebs }, o.conFechas, o.premios)
    var sabido by remember(para, pide, datos) { mutableStateOf(LoSabido.ahora(para, o, datos)) }
    if (sabido.falta || sabido.faltaPremio) {
        androidx.compose.runtime.LaunchedEffect(para, pide, datos) { sabido = LoSabido.pedir(para, o, datos) }
    }
    val s = sabido
    // Si lo que falta tarda, el cartel de siempre.
    val pasado = if (s.falta) androidx.compose.runtime.produceState(false, para, pide) { delay(EsperaDeEstilo.TOPE_MS); value = true }.value else false
    val hueco = !EsperaDeEstilo.pinta(esperaEstilo = true, talCual = false, falta = s.falta, fallo = s.fallo, pasado = pasado)
    val contenido = remember(s, cartel, nombre, o, avance, visto, conClave, rotulo, pasado, LocalCatalogo.current) {
        // Con el día de «Episodios de esta semana» y sin datos (fallan, o tardan más del tope), el día se compone igual,
        // como con el estilo de siempre. Mientras dura el hueco, nada.
        if (s.falta || s.fallo) {
            if (EsperaDeEstilo.soloRotulo(rotulo != null, s.falta, s.fallo, pasado)) ContenidoCartel.de(nombre, para.serie, cartel, FichaCartel(), null, avance, visto, o, rotulo = rotulo) else null
        }
        else ContenidoCartel.de(nombre, para.serie, cartel, s.ficha, s.nota, avance, visto, o, s.webs, conClave, premio = s.premio, rotulo = rotulo)
            .takeIf { it.escrito || it.conTitulo || it.etiqueta != null || it.rotulo != null }
    }
    return Compuesto(contenido, hueco)
}

/**
 * Las marcas de un cartel, iguales en todos los estilos; crecen con el cartel ([e]: lo que mide respecto al Normal).
 * [porSalir]: con la etiqueta de lo que aún no se puede ver, sin plataforma. [bajan]: dejan sitio a la etiqueta de
 * arriba. [aLaIzquierda]: con las notas en columna a la derecha, visto y Mi lista van bajo la plataforma.
 */
@Composable
internal fun androidx.compose.foundation.layout.BoxScope.MarcasDelCartel(
    o: OpcionesCarteles, e: Float, logo: InsigniaPlataforma?, vista: Boolean, enLista: Boolean, avance: Avance?,
    porSalir: Boolean, bajan: Boolean, aLaIzquierda: Boolean,
) {
    val margen = 6.dp * e
    val lado = 20.dp * e
    val arriba = if (bajan || porSalir) 17.dp * e else margen
    val conLogo = logo != null && !porSalir
    if (logo != null && conLogo) LogoPlataforma(logo, Modifier.align(Alignment.TopStart).padding(start = margen, top = arriba).size(lado))
    val sitio = if (!aLaIzquierda || porSalir) Modifier.align(Alignment.TopEnd).padding(end = margen, top = arriba)
    else Modifier.align(Alignment.TopStart).padding(start = margen, top = if (conLogo) arriba + lado + 4.dp * e else arriba)
    if (vista) {
        // Vista: el círculo blanco con ✓ de la tele, del tamaño de la de Mi lista y en su sitio; si está vista y en
        // Mi lista, gana esta, como en la tele.
        Box(sitio.size(lado).background(Color.White.copy(alpha = 0.92f), CircleShape), contentAlignment = Alignment.Center) {
            Icono("check", 15.dp * e, Color.Black)
        }
    } else if (enLista) {
        // Ya en Mi lista: discreta, en cristal oscuro y con el icono de «ya en Mi lista», como en la tele.
        Box(sitio.size(lado).background(Colores.CRISTAL_OPACO, RoundedCornerShape(5.dp)), contentAlignment = Alignment.Center) {
            Icono("bookmark_added", 14.dp * e, Color.White.copy(alpha = 0.9f))
        }
    }
    // Por dónde vas; en la Entrada lo dicen los puntos.
    if (avance != null && o.estilo != EstiloCartel.ENTRADA) {
        // Sobre una pestaña o una barra clara, lo que falta va en oscuro: en blanco no se vería dónde acaba.
        val pegada = o.look.forma.let { it == FormaCartel.PESTANA || it == FormaCartel.BARRA } && o.conLinea ||
            o.sitioNota == SitioNota.ABAJO && o.formaNotas.let { it == FormaNotas.PESTANA || it == FormaNotas.BARRA }
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp * e).background(if (pegada) Color.Black.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.28f))) {
            Box(Modifier.fillMaxWidth(avance.fraccion.coerceIn(0f, 1f)).height(3.dp * e).background(Color.White))
        }
    }
}

/** Lo ya visto con «En gris», en el cartel de siempre: sin color y algo más oscuro, como lo pinta el compuesto. */
internal val FiltroGris = androidx.compose.ui.graphics.ColorFilter.colorMatrix(
    androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0f) }.also { m -> listOf(0, 1, 2, 5, 6, 7, 10, 11, 12).forEach { m.values[it] *= 0.8f } },
)

/** Lo que está en Mi lista ([EnTuLista]), para la marca de los carteles (lo pone [app.balootv.escritorio.ui.Programa]). */
val LocalEnTuLista = androidx.compose.runtime.compositionLocalOf<Set<String>> { emptySet() }

/** Lo visto ([app.balootv.escritorio.inicio.VistosCartel]), para la marca de «visto» de los carteles. */
val LocalVistos = androidx.compose.runtime.compositionLocalOf<Set<String>> { emptySet() }

/** Los logos de los carteles de todo el programa (los pone [app.balootv.escritorio.ui.Programa]). */
val LocalLogos = androidx.compose.runtime.staticCompositionLocalOf<LogosPlataforma?> { null }

/** La región en que se ve el contenido, para lo que cada cartel pide por su cuenta (la pone [app.balootv.escritorio.ui.Programa]). */
val LocalRegion = androidx.compose.runtime.staticCompositionLocalOf { app.balootv.cerebro.idioma.RegionEnUso.actual }

/**
 * El logo de un cartel, con el criterio de [app.balootv.cerebro.catalogo.CriterioLogo] en todas las pantallas: el de
 * la tarjeta si ya lo trae (el filtro del catálogo) o, si no, el que diga TMDB del título, sin frenar el cartel (el logo
 * aparece cuando llega). Sin id de TMDB, sin logo.
 */
@Composable
fun insigniaDe(t: Tarjeta): InsigniaPlataforma? {
    val logos = LocalLogos.current
    val id = t.tmdbId
    if (t.plataforma != null || id == null || logos == null) return t.plataforma
    val tipo = if (t.serie) TipoFila.SERIE else TipoFila.PELICULA
    val plataforma = androidx.compose.runtime.key(LocalRegion.current) {
        val p by androidx.compose.runtime.produceState(logos.sabida(tipo, id), tipo, id) { value = logos.de(tipo, id) }
        p
    }
    return plataforma?.let { InsigniaPlataforma(it.nombre, "${Catalogo.IMAGENES}/w92${it.logo}") }
}

@Composable
fun LogoPlataforma(p: InsigniaPlataforma, modifier: Modifier = Modifier) {
    AsyncImage(p.logo, contentDescription = p.nombre, contentScale = ContentScale.Crop, modifier = modifier.clip(RoundedCornerShape(5.dp)))
}

/**
 * Una fila de la tele: su título y los carteles en fila. Con el ratón encima salen flechas a los lados para pasar de
 * página (la rueda mueve la pantalla hacia abajo; con Mayúsculas, la fila). [alFinal]: se acerca el final (cargar más).
 */
@Composable
fun FilaCarteles(
    titulo: String,
    tarjetas: List<Tarjeta>,
    onFoco: (Tarjeta) -> Unit,
    onClick: (Tarjeta) -> Unit,
    modifier: Modifier = Modifier,
    alFinal: (() -> Unit)? = null,
    marcaLista: Boolean = true,
) {
    val primero = remember { FocusRequester() }
    var primeroConFoco by remember { mutableStateOf(false) }
    // Al parar en un cartel se van trayendo los logotipos de los de al lado, para que la cabecera no los espere.
    val precarga = LocalPrecargaLogos.current
    val alDia by rememberUpdatedState(tarjetas)
    FilaDesplazable(titulo, modifier, alFinal = alFinal, cuantos = tarjetas.size, primero = primero, enPrimero = { primeroConFoco }) { relleno, estado ->
        LazyRow(state = estado, contentPadding = relleno, horizontalArrangement = Arrangement.spacedBy(Medidas.HUECO_CARTELES)) {
            itemsIndexed(tarjetas, key = { _, it -> "${it.serie}:${it.id}" }) { i, t ->
                Cartel(
                    t, { onFoco(it); precarga?.parada(titulo, alDia, i, emptyList()) }, onClick,
                    if (i == 0) Modifier.focusRequester(primero).onFocusChanged { primeroConFoco = it.hasFocus } else Modifier,
                    marcaLista = marcaLista,
                )
            }
        }
    }
}

/**
 * El armazón de una fila que se desplaza a los lados: título, flechas al pasar el ratón, arrastre con el ratón
 * ([arrastrable]) y aviso del final (llegue como llegue la fila hasta él).
 */
@Composable
fun FilaDesplazable(
    titulo: String?,
    modifier: Modifier = Modifier,
    alFinal: (() -> Unit)? = null,
    cuantos: Int,
    /** El primer elemento y si tiene el foco: con los dos, Esc dentro de la fila vuelve a él ([FilaConFoco]). */
    primero: FocusRequester? = null,
    enPrimero: () -> Boolean = { true },
    contenido: @Composable (PaddingValues, androidx.compose.foundation.lazy.LazyListState) -> Unit,
) {
    val estado = rememberLazyListState()
    val densidad = androidx.compose.ui.platform.LocalDensity.current.density
    val ambito = rememberCoroutineScope()
    val encimaI = remember { MutableInteractionSource() }
    val encima by encimaI.collectIsHoveredAsState()
    if (alFinal != null) {
        val ultimo = estado.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        if (cuantos > 0 && ultimo >= cuantos - 6) androidx.compose.runtime.LaunchedEffect(cuantos) { alFinal() }
    }
    val alPrincipio: () -> Boolean = remember(primero) {
        {
            if (primero == null || enPrimero()) false
            else {
                ambito.launch {
                    estado.scrollToItem(0)
                    withFrameNanos { }
                    runCatching { primero.requestFocus() }
                }
                true
            }
        }
    }
    // Una fila que se va (otra pantalla) no puede quedarse con Esc.
    androidx.compose.runtime.DisposableEffect(alPrincipio) {
        onDispose { if (FilaConFoco.alPrincipio === alPrincipio) FilaConFoco.alPrincipio = null }
    }
    val conFoco = if (primero == null) Modifier else Modifier.onFocusChanged { f ->
        if (f.hasFocus) FilaConFoco.alPrincipio = alPrincipio
        else if (FilaConFoco.alPrincipio === alPrincipio) FilaConFoco.alPrincipio = null
    }
    Column(modifier.fillMaxWidth().hoverable(encimaI).then(conFoco)) {
        titulo?.let {
            Text(it, Modifier.padding(start = Medidas.MARGEN, bottom = 4.dp), style = estiloFijo(Escala.TITULAR, FontWeight.Bold))
        }
        BoxWithConstraints(Modifier.fillMaxWidth().arrastrable(estado)) {
            val paso = (maxWidth - Medidas.MARGEN * 2).value * 0.85f
            contenido(PaddingValues(horizontal = Medidas.MARGEN, vertical = 10.dp), estado)
            if (encima && estado.canScrollBackward) {
                Flecha(Modifier.align(Alignment.CenterStart), izquierda = true) { ambito.launch { estado.animateScrollBy(-paso * densidad, tween(350)) } }
            }
            if (encima && estado.canScrollForward) {
                Flecha(Modifier.align(Alignment.CenterEnd), izquierda = false) { ambito.launch { estado.animateScrollBy(paso * densidad, tween(350)) } }
            }
        }
    }
}

/** Lo que hay que mover el ratón con el botón pulsado para que sea un arrastre y no un clic. */
private val UMBRAL_ARRASTRE = 8.dp

/**
 * La fila se arrastra con el botón izquierdo del ratón y sigue un poco al soltar; un arrastre no abre el cartel
 * ([Arrastre]). Se mira antes que los carteles (pase `Initial`): el arrastre se queda con el movimiento y con la suelta,
 * y el clic del cartel no llega a saltar. Con lo demás (teclado, rueda, flechas) no tiene que ver.
 */
@Composable
private fun Modifier.arrastrable(estado: androidx.compose.foundation.lazy.LazyListState): Modifier {
    val inercia = androidx.compose.foundation.gestures.ScrollableDefaults.flingBehavior()
    val ambito = rememberCoroutineScope()
    val umbral = with(androidx.compose.ui.platform.LocalDensity.current) { UMBRAL_ARRASTRE.toPx() }
    return pointerInput(estado, inercia, umbral) {
        var siguiendo: Job? = null
        awaitEachGesture {
            val abajo = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (abajo.type != PointerType.Mouse || !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
            // Pulsar para la fila si aún iba sola.
            siguiendo?.cancel()
            val arrastre = Arrastre(umbral)
            val velocidad = VelocityTracker().apply { addPosition(abajo.uptimeMillis, abajo.position) }
            while (true) {
                val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == abajo.id } ?: break
                if (!c.pressed) {
                    if (!arrastre.esClic) c.consume()
                    break
                }
                velocidad.addPosition(c.uptimeMillis, c.position)
                val desplazar = arrastre.mover(c.position.x - c.previousPosition.x)
                if (!arrastre.esClic) {
                    if (desplazar != 0f) estado.dispatchRawDelta(-desplazar)
                    c.consume()
                }
            }
            if (!arrastre.esClic) {
                val v = velocidad.calculateVelocity().x
                siguiendo = ambito.launch { estado.scroll { with(inercia) { performFling(-v) } } }
            }
        }
    }
}

/**
 * Esc dentro de una fila de carteles: si el foco no está en el primero, vuelve a él (como Atrás en la tele); si ya
 * está, Esc hace lo de siempre. La raíz del programa ([app.balootv.escritorio.ui.Programa]) lo pregunta antes de volver atrás.
 */
object FilaConFoco {
    var alPrincipio: (() -> Boolean)? = null
}

@Composable
private fun Flecha(modifier: Modifier, izquierda: Boolean, onClick: () -> Unit) {
    val fondo = Brush.horizontalGradient(
        if (izquierda) listOf(Colores.ESCENA.copy(alpha = 0.85f), Color.Transparent) else listOf(Color.Transparent, Colores.ESCENA.copy(alpha = 0.85f)),
    )
    Box(modifier.width(Medidas.MARGEN).fillMaxHeight().background(fondo), contentAlignment = Alignment.Center) {
        BotonIcono("chevron_right", onClick, Modifier.rotate(if (izquierda) 180f else 0f), tamano = 40.dp, descripcion = if (izquierda) Frases.ventana.anterior else Frases.bienvenida.siguiente)
    }
}

/**
 * La cabecera del título señalado, como la de la tele: logo de la plataforma, nombre grande, nota de IMDb y año, y la
 * sinopsis en dos líneas. Alto fijo, para que las filas no bailen al cambiar de título.
 */
@Composable
fun CabeceraEnfocada(t: Tarjeta?, nota: Float?, modifier: Modifier = Modifier, hueco: HuecoTitulo = HuecoTitulo.Texto) {
    Box(modifier.fillMaxWidth().height(Medidas.ALTO_CABECERA).padding(start = Medidas.MARGEN, end = Medidas.MARGEN, bottom = 16.dp)) {
        Crossfade(t, animationSpec = tween(220)) { actual ->
            if (actual == null) return@Crossfade
            BoxWithConstraints(Modifier.fillMaxSize()) {
                Column(Modifier.width(maxWidth * 0.55f).align(Alignment.BottomStart), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    actual.plataforma?.let { LogoPlataforma(it, Modifier.size(26.dp)) }
                    // El título que se va con el fundido no tiene ya su logotipo a mano: se despide con el sitio vacío.
                    TituloConLogo(if (t?.id == actual.id && t.serie == actual.serie) hueco else HuecoTitulo.Vacio, actual.nombre, alto = 64.dp, ancho = 320.dp, vacio = 64.dp) {
                        Text(actual.nombre, style = estiloFijo(Escala.TITULO_2, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Row(Modifier.height(22.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (nota != null && t?.id == actual.id) NotaImdb(nota)
                        actual.detalle?.let { Text(it, style = estiloFijo(Escala.PIE_1, FontWeight.SemiBold), color = Colores.TEXTO_2) }
                    }
                    actual.sinopsis?.let {
                        Text(it, style = estiloDescripcion(Escala.CUERPO, prieta = true), color = Colores.TEXTO_2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** La etiqueta amarilla de IMDb con la nota («IMDb 8,1»), la de la tele. */
@Composable
fun NotaImdb(nota: Float) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("IMDb", Modifier.background(Colores.NOTA, RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
            style = estiloFijo(Escala.PIE_2, FontWeight.ExtraBold), color = Color.Black)
        Text(Frases.formatos.decimal(nota), style = estiloFijo(Escala.PIE_1, FontWeight.Bold))
    }
}

/**
 * El fondo de la escena: la imagen del título señalado arriba a la derecha, fundida a la escena por la izquierda y por
 * abajo (el velo de la tele), cambiando con un fundido.
 */
@Composable
fun FondoEscena(url: String?, modifier: Modifier = Modifier, alto: Dp = Medidas.ALTO_FONDO) {
    Box(modifier.fillMaxWidth().height(alto)) {
        Crossfade(url, animationSpec = tween(400)) { u ->
            if (u != null) {
                Box(Modifier.fillMaxSize()) {
                    AsyncImage(u, contentDescription = null, contentScale = ContentScale.Crop, alignment = Alignment.TopEnd,
                        modifier = Modifier.fillMaxHeight().fillMaxWidth(0.78f).align(Alignment.TopEnd))
                }
            }
        }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Colores.ESCENA, 0.22f to Colores.ESCENA, 0.4f to Colores.ESCENA.copy(alpha = 0.85f), 0.64f to Colores.ESCENA.copy(alpha = 0.35f), 1f to Color.Transparent)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Colores.ESCENA)))
    }
}

/** Un mensaje en el sitio de lo que no ha llegado: título, explicación y, si se puede, «Volver a intentarlo» u otra [accion]. */
@Composable
fun Aviso(titulo: String, texto: String?, modifier: Modifier = Modifier, icono: String = "cloud_off", accion: String? = null, onReintentar: (() -> Unit)? = null) {
    Column(modifier.padding(start = Medidas.MARGEN, top = 40.dp, end = Medidas.MARGEN), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Icono(icono, 30.dp, Colores.TEXTO_2)
        Text(titulo, style = estiloFijo(Escala.TITULO_3, FontWeight.Bold))
        texto?.let { Text(it, style = estiloFijo(Escala.CUERPO), color = Colores.TEXTO_2) }
        onReintentar?.let { BotonCristal(accion ?: Frases.ventana.otraVez, it, Modifier.padding(top = 6.dp), icono = if (accion == null) "refresh" else null, principal = true) }
    }
}

/** Unos carteles grises mientras llega la fila (sin girar nada: la tele tampoco). */
@Composable
fun FilaCargando(titulo: String?) {
    Column(Modifier.fillMaxWidth()) {
        titulo?.let { Text(it, Modifier.padding(start = Medidas.MARGEN, bottom = 4.dp), style = estiloFijo(Escala.TITULAR, FontWeight.Bold), color = Colores.TEXTO_3) }
        Row(Modifier.padding(horizontal = Medidas.MARGEN, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(Medidas.HUECO_CARTELES)) {
            val ancho = anchoCartel()
            repeat(8) { Box(Modifier.width(ancho).height(ancho * 1.5f).background(Colores.TARJETA, RADIO_CARTEL)) }
        }
    }
}

/** Una barra de progreso fina (Seguir viendo). */
@Composable
fun Progreso(fraccion: Float, modifier: Modifier = Modifier) {
    Box(modifier.height(3.dp).background(Color.White.copy(alpha = 0.3f), CircleShape)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraccion.coerceIn(0f, 1f)).background(Color.White, CircleShape))
    }
}
