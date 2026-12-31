package app.balootv.escritorio.ui.historial

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.balootv.cerebro.ajustes.SeccionAjustes
import app.balootv.cerebro.idioma.RegionEnUso
import app.balootv.cerebro.textos.Frases
import app.balootv.escritorio.historial.EntradaHistorial
import app.balootv.escritorio.historial.EpisodioVisto
import app.balootv.escritorio.inicio.FilasInicio
import app.balootv.escritorio.inicio.FiltroIdeas
import app.balootv.escritorio.inicio.Tipo
import app.balootv.escritorio.inicio.Titulo
import app.balootv.escritorio.modelo.Tarjeta
import app.balootv.escritorio.ui.Destino
import app.balootv.escritorio.ui.Estados
import app.balootv.escritorio.ui.componentes.Aviso
import app.balootv.escritorio.ui.componentes.BotonCristal
import app.balootv.escritorio.ui.componentes.BotonIcono
import app.balootv.escritorio.ui.componentes.FondoEscena
import app.balootv.escritorio.ui.componentes.Icono
import app.balootv.escritorio.ui.componentes.Pildora
import app.balootv.escritorio.ui.componentes.conMenu
import app.balootv.escritorio.ui.componentes.pulsable
import app.balootv.escritorio.ui.componentes.resaltado
import app.balootv.escritorio.ui.tema.Colores
import app.balootv.escritorio.ui.tema.Escala
import app.balootv.escritorio.ui.tema.Medidas
import app.balootv.escritorio.ui.tema.cristal
import app.balootv.escritorio.ui.tema.estilo
import coil3.compose.AsyncImage
import java.time.Instant
import java.time.LocalDate

private val ANCHO_CARTEL = 40.dp
private val ANCHO_LISTA = 860.dp
private val RENGLON = RoundedCornerShape(12.dp)

/** Con qué se abre el menú de una fila: el título, las veces que desmarcaría, qué es, el punto y el foco. */
internal fun interface MenuDeFila {
    fun abrir(t: Titulo, veces: List<Long>, linea: String?, donde: Offset, volver: (() -> Unit)?)
}

/** Lo que se sabe de cada episodio pintado, por su vez: cómo se llama y su número en la ficha, si Trakt le da otro. */
internal class DichoDeEpisodios(val nombres: Map<Long, String>, val enLaFicha: Map<Long, EpisodioVisto>)

/**
 * Historial (desde Mi lista, con Trakt): todo lo visto por meses, con el filtro y un buscador por título. Los episodios de una serie el
 * mismo día van en una fila que se despliega; en lo demás, pulsar abre la ficha. El clic derecho abre el menú, con «Marcar como no
 * visto» de esa vez.
 */
@Composable
fun PantallaHistorial(e: Estados) {
    val nav = e.navegacion
    val h = e.historial
    val vista by h.vista.collectAsState()
    val filtro by h.filtro.collectAsState()
    val busqueda by h.busqueda.collectAsState()
    val abiertas by h.abiertas.collectAsState()
    val nombres by h.nombres.collectAsState()
    val enLaFicha by h.enLaFicha.collectAsState()
    // Al volver de una ficha, la lista donde estaba.
    val lista = remember {
        val (indice, desplazamiento) = nav.posiciones.remove(Destino.Historial) ?: (0 to 0)
        LazyListState((indice as? Int) ?: 0, desplazamiento)
    }
    DisposableEffect(lista) {
        onDispose { if (Destino.Historial in nav.pila) nav.posiciones[Destino.Historial] = lista.firstVisibleItemIndex to lista.firstVisibleItemScrollOffset }
    }
    LaunchedEffect(Unit) { h.entrar() }
    ContenidoHistorial(
        vista, filtro, busqueda, abiertas, DichoDeEpisodios(nombres, enLaFicha), lista,
        onVolver = { nav.atras() },
        onAjustes = { e.ajustes.elegirSeccion(SeccionAjustes.CUENTA); nav.encima(Destino.Ajustes) },
        onFiltro = h::elegir, onBuscar = h::buscar, onDesplegar = h::desplegar, onReintentar = h::reintentar, onNombrar = h::nombrar,
        onAbrir = { nav.ir(Destino.Ficha(it)) },
        onMenu = { t, veces, linea, donde, volver -> e.menu.abrirDelHistorial(tarjetaDe(t), veces, linea, donde, volver) },
    )
}

/** Un título que TMDB no tiene, ni se sabe su IMDb, se enseña y se puede desmarcar igual. */
private fun tarjetaDe(t: Titulo): Tarjeta = FilasInicio.tarjeta(t) ?: Tarjeta("", t.tipo == Tipo.SERIE, t.titulo)

@Composable
internal fun ContenidoHistorial(
    vista: VistaHistorial, filtro: FiltroIdeas, busqueda: String, abiertas: Set<String>, dicho: DichoDeEpisodios, lista: LazyListState,
    onVolver: () -> Unit, onAjustes: () -> Unit, onFiltro: (FiltroIdeas) -> Unit, onBuscar: (String) -> Unit, onDesplegar: (String) -> Unit,
    onReintentar: () -> Unit, onNombrar: (EntradaHistorial) -> Unit, onAbrir: (Tarjeta) -> Unit, onMenu: MenuDeFila,
) {
    var fondo by remember { mutableStateOf<String?>(null) }
    val datos = vista as? VistaHistorial.Datos
    Box(Modifier.fillMaxSize()) {
        FondoEscena(fondo ?: datos?.meses?.firstOrNull()?.filas?.firstOrNull()?.veces?.first()?.titulo?.fondo)
        // Las filas llegan hasta encima de la imagen: apagada, para que se lean también sobre una clara.
        Box(Modifier.fillMaxWidth().height(Medidas.ALTO_FONDO).background(Colores.ESCENA.copy(alpha = 0.55f)))
        Column(Modifier.fillMaxSize()) {
            BotonCristal(Frases.navegacion.volver, onVolver, Modifier.padding(start = Medidas.MARGEN, top = 22.dp), icono = "arrow_back")
            Text(Frases.historial.historial, Modifier.padding(start = Medidas.MARGEN, top = 20.dp, bottom = 12.dp), style = estilo(Escala.TITULO_2, FontWeight.Bold))
            when (vista) {
                VistaHistorial.SinTrakt -> Aviso(Frases.historial.vinculaTrakt, null, icono = "account_circle", accion = Frases.navegacion.irAAjustes, onReintentar = onAjustes)
                VistaHistorial.SesionCaducada -> Aviso(Frases.cuentas.sesionCerrada("Trakt"), null, icono = "account_circle", accion = Frases.navegacion.irAAjustes, onReintentar = onAjustes)
                VistaHistorial.Cargando -> Cargando()
                VistaHistorial.Vacio -> Aviso(Frases.historial.vacio, null, icono = "video_library")
                is VistaHistorial.Error -> Aviso(vista.escrito.texto, null, onReintentar = onReintentar)
                is VistaHistorial.Datos -> {
                    Cabecera(filtro, busqueda, onFiltro, onBuscar)
                    vista.aviso?.let { Text(it.texto, Modifier.padding(horizontal = Medidas.MARGEN, vertical = 4.dp), style = estilo(Escala.PIE_1), color = Colores.TEXTO_3) }
                    if (vista.meses.isEmpty()) Aviso(sinResultados(filtro, busqueda), null, icono = "search")
                    else ListaPorMeses(vista.meses, abiertas, dicho, lista, { fondo = it.fondo }, onDesplegar, onNombrar, onAbrir, onMenu)
                }
            }
        }
    }
}

/** Los filtros y, a la derecha, el buscador, a lo ancho de la lista. */
@Composable
private fun Cabecera(filtro: FiltroIdeas, busqueda: String, onFiltro: (FiltroIdeas) -> Unit, onBuscar: (String) -> Unit) {
    Row(
        Modifier.padding(horizontal = Medidas.MARGEN).widthIn(max = ANCHO_LISTA).fillMaxWidth().padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FiltroIdeas.entries.forEach { f -> Pildora(nombreDe(f), f == filtro) { onFiltro(f) } }
        Box(Modifier.weight(1f))
        Row(
            Modifier.width(320.dp).cristal(RoundedCornerShape(50), Colores.CRISTAL_OPACO).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icono("search", 18.dp, Colores.TEXTO_2)
            Box(Modifier.weight(1f)) {
                if (busqueda.isEmpty()) Text(Frases.historial.buscar, style = estilo(Escala.CUERPO), color = Colores.TEXTO_3, maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicTextField(busqueda, onBuscar, Modifier.fillMaxWidth(), textStyle = estilo(Escala.CUERPO), singleLine = true, cursorBrush = SolidColor(Colores.TEXTO))
            }
            if (busqueda.isNotEmpty()) BotonIcono("close", { onBuscar("") }, tamano = 20.dp, descripcion = Frases.buscar.borrarElTexto)
        }
    }
}

@Composable
private fun ListaPorMeses(
    meses: List<MesVisto>, abiertas: Set<String>, dicho: DichoDeEpisodios, lista: LazyListState, onFoco: (Titulo) -> Unit,
    onDesplegar: (String) -> Unit, onNombrar: (EntradaHistorial) -> Unit, onAbrir: (Tarjeta) -> Unit, onMenu: MenuDeFila,
) {
    val abrir = { t: Titulo -> FilasInicio.tarjeta(t)?.let(onAbrir); Unit }
    LazyColumn(
        Modifier.fillMaxSize(), state = lista,
        contentPadding = PaddingValues(start = Medidas.MARGEN - 10.dp, end = Medidas.MARGEN, top = 2.dp, bottom = 48.dp), verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        for (mes in meses) {
            item(key = "m:${mes.mes}") {
                Text(
                    Frases.formatos.mesYAnio(mes.mes.monthValue, mes.mes.year), Modifier.padding(start = 10.dp, top = 16.dp, bottom = 6.dp),
                    style = estilo(Escala.TITULAR, FontWeight.Bold),
                )
            }
            for (fila in mes.filas) {
                val clave = claveDe(fila)
                val una = fila.veces.singleOrNull()
                val titulo = fila.veces.first().titulo
                val abierta = una == null && clave in abiertas
                item(key = clave) {
                    if (una != null) LaunchedEffect(una.id) { onNombrar(una) }
                    val episodio = una?.let { lineaEpisodio(it, dicho) }
                    val cuando = if (una != null) diaYHora(una.vistoEn) else diaYMes(fila.dia)
                    val varios = Frases.ficha.episodios(fila.veces.size)
                    Renglon(
                        titulo.cartel, if (una == null) "${titulo.titulo} · $varios" else titulo.titulo,
                        listOfNotNull(episodio, cuando).joinToString(" · "), abierta.takeIf { una == null },
                        claveMenu = fila.veces.map { it.id }, onFoco = { onFoco(titulo) },
                        onClick = { if (una == null) onDesplegar(clave) else abrir(titulo) },
                        onMenu = { donde, volver -> onMenu.abrir(titulo, fila.veces.map { it.id }, listOf(episodio ?: varios.takeIf { una == null }, cuando).filterNotNull().joinToString(" · "), donde, volver) },
                    )
                }
                if (abierta) items(fila.veces, key = { "c:${it.id}" }) { vez ->
                    LaunchedEffect(vez.id) { onNombrar(vez) }
                    val episodio = lineaEpisodio(vez, dicho).orEmpty()
                    RenglonDeEpisodio(
                        episodio, hora(vez.vistoEn), vez.id, onFoco = { onFoco(titulo) }, onClick = { abrir(titulo) },
                        onMenu = { donde, volver -> onMenu.abrir(titulo, listOf(vez.id), "$episodio · ${diaYHora(vez.vistoEn)}", donde, volver) },
                    )
                }
            }
        }
    }
}

/** Una fila: el cartel pequeño, el título y debajo qué episodio y cuándo. [desplegada]: null si no se despliega. */
@Composable
fun Renglon(
    cartel: String?, principal: String, linea: String, desplegada: Boolean?, claveMenu: Any,
    onFoco: () -> Unit, onClick: () -> Unit, onMenu: (Offset, (() -> Unit)?) -> Unit,
) {
    val i = remember { MutableInteractionSource() }
    val luz = resaltado(i)
    if (luz) LaunchedEffect(claveMenu) { onFoco() }
    val tinta = if (luz) Color.Black else Color.White
    Row(
        Modifier.widthIn(max = ANCHO_LISTA + 10.dp).fillMaxWidth().background(if (luz) Color.White else Color.Transparent, RENGLON)
            .conMenu(claveMenu, onMenu).pulsable(i, onClick).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(ANCHO_CARTEL, ANCHO_CARTEL * 1.5f).clip(RoundedCornerShape(5.dp)).background(Colores.TARJETA)) {
            if (cartel != null) AsyncImage(cartel, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(principal, style = estilo(Escala.LLAMADA, FontWeight.SemiBold), color = tinta, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(linea, style = estilo(Escala.PIE_1), color = tinta.copy(alpha = 0.65f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (desplegada != null) {
            val giro by animateFloatAsState(if (desplegada) 180f else 0f, tween(150))
            Icono("expand_more", 20.dp, tinta, Modifier.rotate(giro))
        }
    }
}

@Composable
private fun RenglonDeEpisodio(texto: String, hora: String, claveMenu: Any, onFoco: () -> Unit, onClick: () -> Unit, onMenu: (Offset, (() -> Unit)?) -> Unit) {
    val i = remember { MutableInteractionSource() }
    val luz = resaltado(i)
    if (luz) LaunchedEffect(claveMenu) { onFoco() }
    val tinta = if (luz) Color.Black else Color.White
    Row(
        Modifier.padding(start = ANCHO_CARTEL + 14.dp).widthIn(max = ANCHO_LISTA + 10.dp - ANCHO_CARTEL - 14.dp).fillMaxWidth()
            .background(if (luz) Color.White else Color.Transparent, RENGLON)
            .conMenu(claveMenu, onMenu).pulsable(i, onClick).padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(texto, Modifier.weight(1f), style = estilo(Escala.CUERPO), color = tinta, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(hora, style = estilo(Escala.PIE_1), color = tinta.copy(alpha = 0.65f), maxLines = 1)
    }
}

/** La primera descarga, que puede tardar si el historial es largo: lo dice y pinta los huecos de las filas. */
@Composable
private fun Cargando() {
    Column(Modifier.padding(horizontal = Medidas.MARGEN), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(Frases.historial.descargando, Modifier.padding(bottom = 6.dp), style = estilo(Escala.CUERPO), color = Colores.TEXTO_2)
        repeat(6) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(ANCHO_CARTEL, ANCHO_CARTEL * 1.5f).background(Colores.TARJETA, RoundedCornerShape(5.dp)))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.width(300.dp).height(14.dp).background(Colores.TARJETA, RoundedCornerShape(4.dp)))
                    Box(Modifier.width(150.dp).height(12.dp).background(Colores.TARJETA, RoundedCornerShape(4.dp)))
                }
            }
        }
    }
}

private fun nombreDe(f: FiltroIdeas): String = when (f) {
    FiltroIdeas.Todo -> Frases.historial.todo
    FiltroIdeas.Peliculas -> Frases.catalogo.peliculas
    FiltroIdeas.Series -> Frases.catalogo.series
}

/** Lo que dice la lista cuando el filtro o la búsqueda no dejan nada. */
private fun sinResultados(filtro: FiltroIdeas, busqueda: String): String = when {
    busqueda.isNotBlank() -> Frases.historial.nadaCon(busqueda.trim())
    filtro == FiltroIdeas.Peliculas -> Frases.historial.sinPeliculas
    filtro == FiltroIdeas.Series -> Frases.historial.sinSeries
    else -> Frases.historial.nadaPorAqui
}

/** La misma mientras siga en ella alguna de sus veces: no cambia al desmarcar una ni al llegar otras. */
internal fun claveDe(f: FilaVista): String = f.veces.first().let { if (f.episodios) "e:${it.titulo.clave}:${f.dia}" else "p:${it.id}" }

/** «T2 · E7 · Nombre», o solo «T2 · E7» sin nombre; null en una película. */
private fun lineaEpisodio(e: EntradaHistorial, dicho: DichoDeEpisodios): String? =
    (dicho.enLaFicha[e.id] ?: e.episodio)?.let { listOfNotNull(Frases.formatos.codigoEpisodio(it.temporada, it.numero), dicho.nombres[e.id]).joinToString(" · ") }

/** «31 oct». */
private fun diaYMes(dia: LocalDate): String = Frases.formatos.diaMes(dia.dayOfMonth, dia.monthValue)

/** «22:14», en la hora de la región. */
private fun hora(cuando: Instant): String = cuando.atZone(RegionEnUso.actual.zona).let { "%02d:%02d".format(it.hour, it.minute) }

/** «31 oct · 22:14». */
private fun diaYHora(cuando: Instant): String = "${diaYMes(cuando.atZone(RegionEnUso.actual.zona).toLocalDate())} · ${hora(cuando)}"
