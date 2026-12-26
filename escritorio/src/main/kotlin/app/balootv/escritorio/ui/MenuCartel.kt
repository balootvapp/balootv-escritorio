package app.balootv.escritorio.ui

import app.balootv.cerebro.inicio.EpisodiosSemana
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.balootv.escritorio.Aplicacion
import app.balootv.escritorio.inicio.AccionCartel
import app.balootv.escritorio.inicio.Apuntado
import app.balootv.escritorio.inicio.EnSeguir
import app.balootv.escritorio.inicio.OpcionesCartel
import app.balootv.escritorio.inicio.RecienVistas
import app.balootv.cerebro.catalogo.DondeVisto
import app.balootv.escritorio.inicio.SituacionCartel
import app.balootv.escritorio.modelo.Tarjeta
import app.balootv.escritorio.reproductor.EpisodioReproducible
import app.balootv.escritorio.reproductor.PeticionReproduccion
import app.balootv.escritorio.trakt.TraktIds
import app.balootv.cerebro.simkl.MedioSimkl
import app.balootv.escritorio.ui.componentes.Icono
import app.balootv.escritorio.ui.componentes.pulsable
import app.balootv.escritorio.ui.componentes.resaltado
import app.balootv.escritorio.ui.tema.Colores
import app.balootv.escritorio.ui.tema.Escala
import app.balootv.escritorio.ui.tema.cristal
import app.balootv.escritorio.ui.tema.estilo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

/**
 * El menú de un cartel (clic derecho o la tecla de menú): las acciones de la tele sobre ese título. Al
 * elegir una se aplica al momento y el menú se cierra, sin confirmación: lo hecho se deshace con la contraria, que el
 * menú ofrece al volver a abrirlo (como en el móvil). Lo que se escribe en la cuenta sale de este PC primero.
 */
class EstadoMenuCartel(
    private val app: Aplicacion,
    private val ambito: CoroutineScope,
    /** Una película se marca como vista (true) o la marca no ha llegado a guardarse (false): quien pinta las filas quita o devuelve su cartel. */
    private val alVisto: (Tarjeta, Boolean) -> Unit = { _, _ -> },
    /** Tras aplicar algo: lo que enseñan Inicio y Mi lista ha cambiado. */
    private val alCambiar: (AccionCartel, EnSeguir?) -> Unit,
) {
    /** [donde]: el punto del clic (o del cartel, con el teclado) en píxeles de la ventana. [volver]: el foco al cartel. */
    class Abierto(
        val tarjeta: Tarjeta,
        val enSeguir: EnSeguir?,
        val situacion: SituacionCartel,
        val opciones: List<AccionCartel>,
        val donde: Offset,
        val volver: (() -> Unit)?,
        /** Qué hace con lo visto la fila desde la que se abrió. */
        val fila: DondeVisto = DondeVisto.NUNCA,
    )

    var abierto by mutableStateOf<Abierto?>(null)
        private set

    /** Lo que se avisa al aplicar (el límite de la cuenta en Mi lista); se borra al abrir otro. */
    var aviso by mutableStateOf<String?>(null)
        private set

    fun abrir(t: Tarjeta, enSeguir: EnSeguir?, donde: Offset, volver: (() -> Unit)?, fila: DondeVisto = DondeVisto.NUNCA) {
        val s = situacion(t, enSeguir)
        val opciones = OpcionesCartel.de(s)
        aviso = null
        if (opciones.isEmpty()) return
        abierto = Abierto(t, enSeguir, s, opciones, donde, volver, fila)
    }

    /** false si no estaba abierto (para que Esc haga lo de siempre). */
    fun cerrar(): Boolean {
        val a = abierto ?: return false
        abierto = null
        a.volver?.invoke()
        return true
    }

    fun quitarAviso() { aviso = null }

    /** Pasa el foco del teclado al cartel de al lado (lo pone `Programa`). Solo se usa si el que lo tiene se va a quitar. */
    var pasarFoco: (() -> Unit)? = null

    private fun situacion(t: Tarjeta, enSeguir: EnSeguir?): SituacionCartel {
        val tmdb = t.tmdbId ?: enSeguir?.tmdb
        val imdb = t.imdb ?: enSeguir?.imdb
        return SituacionCartel(
            serie = t.serie, tmdb = tmdb, imdb = imdb, enSeguir = enSeguir,
            vista = OpcionesCartel.vista(t.serie, tmdb, imdb, app.inicio.guardado.value?.entrada?.vistos.orEmpty(), app.vistos.todos()),
            enLista = OpcionesCartel.enLista(t.serie, tmdb, imdb, app.miLista.titulos.value),
        )
    }

    /** Aplica [accion] (ir a la ficha lo hace quien llama). Sigue aunque se cambie de pantalla. */
    fun aplicar(a: Abierto, accion: AccionCartel) {
        // Un segundo clic mientras el menú se desvanece no repite la acción (apuntar y desapuntar, dos «visto»).
        if (abierto !== a) return
        abierto = null
        a.volver?.invoke()
        val s = a.situacion
        // Antes de escribir nada: el cartel se va al momento de las filas que no enseñan lo visto y, si falla, vuelve.
        // Con el teclado, el foco pasa antes al de al lado, pero solo si el cartel se va de la fila en la que está.
        val quitada = accion == AccionCartel.MARCAR_VISTA && !s.serie && s.tmdb != null
        if (quitada) {
            if (a.volver != null && RecienVistas.seVa(a.fila, a.enSeguir != null, app.ajustes.valor.value.ocultarVistos)) pasarFoco?.invoke()
            alVisto(a.tarjeta, true)
        }
        ambito.launch {
            withContext(NonCancellable) {
                when (accion) {
                    AccionCartel.IR_A_FICHA -> Unit
                    AccionCartel.ANADIR_A_LISTA, AccionCartel.QUITAR_DE_LISTA -> {
                        app.miLista.alternar(Apuntado(s.serie, s.tmdb, a.tarjeta.nombre, a.tarjeta.anio ?: EpisodiosSemana.anio(a.tarjeta.detalle), s.imdb))
                        if (app.miLista.limite) aviso = if (app.miLista.enSimkl) "SIMKL no admite más por hoy (su límite diario). Queda guardado en este PC y se sube cuando SIMKL lo admita."
                        else "Trakt no deja apuntar más (el límite de la cuenta gratuita). Queda guardado en este PC."
                    }
                    AccionCartel.MARCAR_VISTA -> if (!marcarVista(a) && quitada) alVisto(a.tarjeta, false)
                    AccionCartel.QUITAR_DE_SEGUIR -> a.enSeguir?.let { quitarDeSeguir(it) }
                }
            }
            alCambiar(accion, a.enSeguir)
        }
    }

    /**
     * Como al acabar de verla: se apunta en este PC (lo visto y fuera de Seguir viendo) y en la cuenta, con el mismo
     * camino que el reproductor al pasar del umbral (si no llega, queda pendiente y se sube después).
     */
    private suspend fun marcarVista(a: Abierto): Boolean {
        val s = a.situacion
        val tmdb = s.tmdb ?: return false
        val e = a.enSeguir
        val episodio = if (s.serie) e?.temporada?.let { t -> e.episodio?.let { EpisodioReproducible(t, it, e.tituloEpisodio) } } ?: return false else null
        val p = PeticionReproduccion(tmdbId = tmdb, imdb = s.imdb.orEmpty(), serie = s.serie, titulo = a.tarjeta.nombre, episodio = episodio)
        return runCatching { app.seguimiento.parar(p, 100.0) }.isSuccess
    }

    /**
     * Fuera de Seguir viendo: en este PC al momento (lo quitado y sus puntos de retomar) y, con cuenta, lo empezado de
     * Trakt o de SIMKL; una serie, además, se oculta en Trakt para que su siguiente episodio no vuelva a salir en la tele
     * ni en el móvil. Sin red, lo de la cuenta no se reintenta: aquí ya no sale.
     */
    private suspend fun quitarDeSeguir(e: EnSeguir) {
        app.quitadosSeguir.quitar(e, Instant.now())
        val tmdb = e.tmdb
        app.puntos.todos().keys.filter { clave -> tmdb != null && clave.startsWith(if (e.serie) "$tmdb:serie:" else "$tmdb:peli") }
            .forEach(app.puntos::borrar)
        fun es(t: Int?, i: String?) = (tmdb != null && t == tmdb) || (!e.imdb.isNullOrBlank() && i == e.imdb)
        runCatching {
            if (app.trakt.conCuenta) {
                app.trakt.playback().orEmpty()
                    .filter { p -> if (e.serie) p.show?.ids.let { es(it?.tmdb, it?.imdb) } else p.movie?.ids.let { es(it?.tmdb, it?.imdb) } }
                    .mapNotNull { it.id }.forEach { app.trakt.borrarPlayback(it) }
                if (e.serie) app.trakt.ocultarProgreso(TraktIds(tmdb = tmdb, imdb = e.imdb?.takeIf { it.startsWith("tt") }))
            }
            if (app.simkl.conCuenta) {
                val medio = if (e.serie) MedioSimkl.SERIE else MedioSimkl.PELICULA
                app.simkl.pausados().orEmpty().filter { p -> (p.titulo.medio == medio || (e.serie && p.episodio != null)) && es(p.titulo.tmdb, p.titulo.imdb) }
                    .forEach { app.simkl.borrarPausado(it.id) }
            }
        }
    }
}

/**
 * El menú abierto, encima de todo: una tarjeta de cristal en el punto del clic (dentro de la ventana), con el título
 * arriba y una fila por acción. Se cierra con Esc, al pulsar fuera o al elegir. Las flechas se quedan dentro.
 */
@Composable
fun MenuCartel(e: EstadoMenuCartel, onIrAFicha: (Tarjeta, EnSeguir?) -> Unit) {
    var origen by remember { mutableStateOf(Offset.Zero) }
    val a = e.abierto
    // Lo último abierto, para que se vea mientras se va.
    var ultimo by remember { mutableStateOf<EstadoMenuCartel.Abierto?>(null) }
    if (a != null) ultimo = a
    Box(Modifier.fillMaxSize().onGloballyPositioned { origen = it.positionInRoot() }) {
        if (a != null) {
            Box(
                Modifier.fillMaxSize().pointerInput(a) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false).consume()
                        e.cerrar()
                    }
                },
            )
        }
        val m = ultimo ?: return@Box
        val donde = m.donde - origen
        Box(
            Modifier.layout { medible, limites ->
                val p = medible.measure(limites.copy(minWidth = 0, minHeight = 0))
                val margen = 12.dp.roundToPx()
                val x = donde.x.toInt().coerceIn(margen, (limites.maxWidth - p.width - margen).coerceAtLeast(margen))
                // Si no cabe debajo del punto, se abre hacia arriba.
                val y = (if (donde.y + p.height + margen > limites.maxHeight) donde.y.toInt() - p.height else donde.y.toInt())
                    .coerceIn(margen, (limites.maxHeight - p.height - margen).coerceAtLeast(margen))
                layout(limites.maxWidth, limites.maxHeight) { p.place(x, y) }
            },
        ) {
            AnimatedVisibility(
                a != null,
                enter = fadeIn(tween(120)) + scaleIn(tween(120), initialScale = 0.96f, transformOrigin = TransformOrigin(0f, 0f)),
                exit = fadeOut(tween(100)),
            ) {
                ContenidoMenu(m, { accion ->
                    if (accion == AccionCartel.IR_A_FICHA && e.abierto === m) onIrAFicha(m.tarjeta, m.enSeguir)
                    e.aplicar(m, accion)
                })
            }
        }
    }
}

@Composable
private fun ContenidoMenu(m: EstadoMenuCartel.Abierto, onAccion: (AccionCartel) -> Unit) {
    val focos = remember(m) { m.opciones.map { FocusRequester() } }
    var enFoco by remember(m) { mutableStateOf(0) }
    LaunchedEffect(m) { runCatching { focos.firstOrNull()?.requestFocus() } }
    Column(
        Modifier.width(300.dp).cristal(RoundedCornerShape(16.dp), Colores.CRISTAL_OPACO).padding(8.dp)
            .onPreviewKeyEvent { k ->
                if (k.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val paso = when (k.key) {
                    Key.DirectionDown -> 1
                    Key.DirectionUp -> -1
                    Key.Tab -> if (k.isShiftPressed) -1 else 1
                    Key.DirectionLeft, Key.DirectionRight -> 0
                    else -> return@onPreviewKeyEvent false
                }
                if (paso != 0) {
                    enFoco = (enFoco + paso).mod(focos.size)
                    runCatching { focos[enFoco].requestFocus() }
                }
                true
            },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 8.dp)) {
            Text(m.tarjeta.nombre, style = estilo(Escala.CUERPO, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            val linea = m.enSeguir?.let { listOfNotNull(it.detalle, it.tituloEpisodio).joinToString(" · ").ifEmpty { null } } ?: m.tarjeta.detalle
            linea?.let { Text(it, style = estilo(Escala.PIE_1), color = Colores.TEXTO_3, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        m.opciones.forEachIndexed { i, accion ->
            FilaMenu(accion.icono, OpcionesCartel.texto(accion, m.situacion), Modifier.focusRequester(focos[i])) { onAccion(accion) }
        }
    }
}

@Composable
private fun FilaMenu(icono: String, texto: String, modifier: Modifier, onClick: () -> Unit) {
    val i = remember { MutableInteractionSource() }
    val luz = resaltado(i)
    val forma = RoundedCornerShape(10.dp)
    val tinta = if (luz) Color.Black else Color.White
    Row(
        modifier.fillMaxWidth().background(if (luz) Color.White else Color.Transparent, forma)
            .pulsable(i, onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icono(icono, 18.dp, tinta)
        Text(texto, style = estilo(Escala.CUERPO, FontWeight.SemiBold), color = tinta, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
