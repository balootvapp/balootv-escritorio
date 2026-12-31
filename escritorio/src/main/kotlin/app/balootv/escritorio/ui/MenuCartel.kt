package app.balootv.escritorio.ui

import app.balootv.cerebro.inicio.EpisodiosSemana
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import app.balootv.cerebro.inicio.SerieSinSeguir
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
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
import app.balootv.escritorio.ui.componentes.FilaDeMenu
import app.balootv.escritorio.ui.componentes.MenuFlotante
import app.balootv.escritorio.ui.componentes.TarjetaDeMenu
import app.balootv.escritorio.ficha.SerieAMano
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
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
    /** Quita del historial de la cuenta esas veces. Si no puede, lo dice él. */
    private val desmarcar: suspend (List<Long>) -> Unit = {},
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
        /** En el Historial, las veces de la fila y qué es (el episodio y cuándo). */
        val veces: List<Long> = emptyList(),
        val linea: String? = null,
        /** La misma mientras el menú sigue abierto, aunque le llegue otra opción. */
        val clave: Any = Any(),
    ) {
        /** Si aún puede salir el episodio que toca: se le guarda sitio debajo. */
        val puedeLlegarOtra get() = situacion.serie && situacion.veces == 0 && situacion.toca == null && AccionCartel.MARCAR_VISTA !in opciones

        fun con(s: SituacionCartel) = Abierto(tarjeta, enSeguir, s, OpcionesCartel.de(s), donde, volver, fila, veces, linea, clave)
    }

    var abierto by mutableStateOf<Abierto?>(null)
        private set

    /** Lo que se avisa al aplicar (el límite de la cuenta en Mi lista) o con [avisar]; se borra al abrir otro. */
    var aviso by mutableStateOf<Escrito?>(null)
        private set

    fun abrir(t: Tarjeta, enSeguir: EnSeguir?, donde: Offset, volver: (() -> Unit)?, fila: DondeVisto = DondeVisto.NUNCA, enEstrenos: Boolean = false) {
        val s = situacion(t, enSeguir, enEstrenos)
        val opciones = OpcionesCartel.de(s)
        aviso = null
        if (opciones.isEmpty()) return
        val a = Abierto(t, enSeguir, s, opciones, donde, volver, fila)
        abierto = a
        preguntando?.cancel()
        if (s.serie) preguntando = ambito.launch { completar(a) }
    }

    /** El de una fila del Historial: [veces], las que desmarcaría; [linea], qué episodio y cuándo. */
    fun abrirDelHistorial(t: Tarjeta, veces: List<Long>, linea: String?, donde: Offset, volver: (() -> Unit)?) {
        val s = situacion(t, null, enEstrenos = false).copy(veces = veces.size)
        aviso = null
        preguntando?.cancel()
        abierto = Abierto(t, null, s, OpcionesCartel.de(s), donde, volver, veces = veces, linea = linea)
    }

    /** Lo que hay que preguntar para el menú abierto: llega un momento después, y si ya se ha cerrado no hace nada. */
    private var preguntando: Job? = null

    private fun actualizar(a: Abierto, cambio: (SituacionCartel) -> SituacionCartel) {
        val vivo = abierto?.takeIf { it.clave === a.clave } ?: return
        abierto = vivo.con(cambio(vivo.situacion))
    }

    private suspend fun completar(a: Abierto) {
        val s = a.situacion
        // De un cartel que solo trae el número de IMDb hay que preguntar cuál es: si no se sigue, su opción llega un momento después.
        if (s.serie && s.tmdb == null && !s.imdb.isNullOrBlank() && sinSeguir.isNotEmpty()) {
            app.sinSeguir.numeroDe(null, s.imdb)?.takeIf { it in sinSeguir }?.let { n -> actualizar(a) { it.copy(tmdb = n, noSigue = true) } }
        }
        // El de una tarjeta de Seguir viendo ya se sabe cuál es.
        val tmdb = s.tmdb?.takeIf { AccionCartel.MARCAR_VISTA !in a.opciones } ?: return
        app.episodioDelMenu.de(tmdb, s.imdb)?.let { toca -> actualizar(a) { it.copy(toca = toca) } }
    }

    /** Los números de TMDB de las series que se han dejado de seguir. */
    @Volatile private var sinSeguir: Set<Int> = emptySet()

    init { ambito.launch { app.sinSeguir.numeros.collect { sinSeguir = it } } }

    /** Deja de seguir la serie [tmdb] o vuelve a seguirla, y lo dice. */
    private suspend fun ponerSeguir(tmdb: Int, nombre: String, seguir: Boolean) {
        val bien = app.sinSeguir.poner(SerieSinSeguir(tmdb, nombre), seguir)
        aviso = Escrito {
            if (!bien) Frases.acciones.noSeHaPodidoGuardar
            else if (seguir) Frases.acciones.laSiguesOtraVez(nombre) else Frases.acciones.yaNoLaSigues
        }
    }

    /** false si no estaba abierto (para que Esc haga lo de siempre). */
    fun cerrar(): Boolean {
        val a = abierto ?: return false
        abierto = null
        preguntando?.cancel()
        a.volver?.invoke()
        return true
    }

    fun quitarAviso() { aviso = null }

    /** Dice algo que no sale del menú, encima de la pantalla que haya. */
    fun avisar(texto: Escrito) { aviso = texto }

    /** Pasa el foco del teclado al cartel de al lado o, en una lista, a la fila de debajo (lo pone `Programa`). Solo se usa si el que lo tiene se va a quitar. */
    var pasarFoco: ((enLista: Boolean) -> Unit)? = null

    private fun situacion(t: Tarjeta, enSeguir: EnSeguir?, enEstrenos: Boolean): SituacionCartel {
        val tmdb = t.tmdbId ?: enSeguir?.tmdb
        val imdb = t.imdb ?: enSeguir?.imdb
        return SituacionCartel(
            serie = t.serie, tmdb = tmdb, imdb = imdb, enSeguir = enSeguir,
            vista = OpcionesCartel.vista(t.serie, tmdb, imdb, app.inicio.guardado.value?.entrada?.vistos.orEmpty(), app.vistos.todos()),
            enLista = OpcionesCartel.enLista(t.serie, tmdb, imdb, app.miLista.titulos.value),
            enEstrenos = enEstrenos, noSigue = t.serie && tmdb in sinSeguir,
        )
    }

    /** Aplica [accion] (ir a la ficha lo hace quien llama). Sigue aunque se cambie de pantalla. */
    fun aplicar(a: Abierto, accion: AccionCartel) {
        // Un segundo clic mientras el menú se desvanece no repite la acción (apuntar y desapuntar, dos «visto»).
        if (abierto?.clave !== a.clave) return
        abierto = null
        preguntando?.cancel()
        a.volver?.invoke()
        val s = a.situacion
        // Antes de escribir nada: el cartel se va al momento de las filas que no enseñan lo visto y, si falla, vuelve.
        // Con el teclado, el foco pasa antes al de al lado, pero solo si el cartel se va de la fila en la que está.
        val quitada = accion == AccionCartel.MARCAR_VISTA && !s.serie && s.tmdb != null
        if (quitada) {
            if (a.volver != null && RecienVistas.seVa(a.fila, a.enSeguir != null, app.ajustes.valor.value.ocultarVistos)) pasarFoco?.invoke(false)
            alVisto(a.tarjeta, true)
        }
        // El cartel se va de la fila en cuanto se guarda.
        if ((accion == AccionCartel.DEJAR_DE_SEGUIR || accion == AccionCartel.DESMARCAR) && a.volver != null) pasarFoco?.invoke(accion == AccionCartel.DESMARCAR)
        ambito.launch {
            withContext(NonCancellable) {
                when (accion) {
                    AccionCartel.IR_A_FICHA -> Unit
                    AccionCartel.DESMARCAR -> desmarcar(a.veces)
                    AccionCartel.ANADIR_A_LISTA, AccionCartel.QUITAR_DE_LISTA -> {
                        app.miLista.alternar(Apuntado(s.serie, s.tmdb, a.tarjeta.nombre, a.tarjeta.anio ?: EpisodiosSemana.anio(a.tarjeta.detalle), s.imdb))
                        if (app.miLista.limite) aviso = if (app.miLista.enSimkl) Escrito { Frases.ventana.limiteDeSimkl }
                        else Escrito { Frases.ventana.limiteDeTrakt }
                    }
                    AccionCartel.MARCAR_VISTA -> if (!marcarVista(a) && quitada) alVisto(a.tarjeta, false)
                    AccionCartel.MARCAR_EPISODIO -> marcarEpisodio(a)
                    AccionCartel.QUITAR_DE_SEGUIR -> a.enSeguir?.let { quitarDeSeguir(it) }
                    AccionCartel.DEJAR_DE_SEGUIR, AccionCartel.VOLVER_A_SEGUIR ->
                        s.tmdb?.let { ponerSeguir(it, a.tarjeta.nombre, seguir = accion == AccionCartel.VOLVER_A_SEGUIR) }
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

    /** El primer episodio sin ver, por el mismo camino que el menú de un episodio en la ficha. */
    private suspend fun marcarEpisodio(a: Abierto) {
        val tmdb = a.situacion.tmdb ?: return
        val toca = a.situacion.toca ?: return
        app.episodiosAMano.apuntar(SerieAMano(tmdb, toca.imdb, a.tarjeta.nombre), listOf(toca.temporada to toca.episodio), visto = true)
        runCatching { app.episodiosAMano.subir() }
        if (app.episodiosAMano.limite) aviso = if (app.simkl.conCuenta) Escrito { Frases.ventana.limiteDeSimkl } else Escrito { Frases.ventana.limiteDeTrakt }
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
    MenuFlotante(e.abierto, { it.donde }, { e.cerrar() }, reserva = { if (it.puedeLlegarOtra) 44.dp else 0.dp }) { m ->
        TarjetaMenuCartel(m) { accion ->
            if (accion == AccionCartel.IR_A_FICHA && e.abierto?.clave === m.clave) onIrAFicha(m.tarjeta, m.enSeguir)
            e.aplicar(m, accion)
        }
    }
}

@Composable
fun TarjetaMenuCartel(m: EstadoMenuCartel.Abierto, onElegir: (AccionCartel) -> Unit) {
    val linea = m.enSeguir?.let { listOfNotNull(it.detalle, it.tituloEpisodio).joinToString(" · ").ifEmpty { null } } ?: m.linea ?: m.tarjeta.detalle
    TarjetaDeMenu(m.clave, m.tarjeta.nombre, linea, m.opciones.map { accion -> FilaDeMenu(accion.icono, OpcionesCartel.texto(accion, m.situacion)) { onElegir(accion) } })
}
