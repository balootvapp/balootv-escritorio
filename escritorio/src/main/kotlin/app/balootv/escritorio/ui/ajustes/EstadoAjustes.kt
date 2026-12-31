package app.balootv.escritorio.ui.ajustes

import app.balootv.cerebro.inicio.SerieSinSeguir
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import app.balootv.escritorio.reproductor.CONTENIDO
import app.balootv.cerebro.novedades.AlAbrir
import app.balootv.cerebro.novedades.AppNovedades
import app.balootv.cerebro.novedades.Novedad
import app.balootv.cerebro.novedades.Novedades
import app.balootv.cerebro.novedades.ReglaNovedades
import app.balootv.escritorio.Construccion
import app.balootv.cerebro.nota.TextosMdblist
import app.balootv.cerebro.carteles.EstiloCartel
import app.balootv.cerebro.carteles.CartelesGuardados
import app.balootv.cerebro.carteles.EjemploCartel
import app.balootv.cerebro.carteles.OpcionesCarteles
import app.balootv.cerebro.carteles.TextosCarteles
import app.balootv.cerebro.ajustes.TamanoDescripcion
import app.balootv.cerebro.ajustes.TamanoLetra
import app.balootv.escritorio.ui.componentes.Antispoiler
import app.balootv.escritorio.ui.tema.LetraEnUso
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.balootv.escritorio.Aplicacion
import app.balootv.escritorio.actualizador.Actualizacion
import app.balootv.escritorio.actualizador.Aplazamiento
import app.balootv.escritorio.actualizador.Comprobacion
import app.balootv.cerebro.addons.FuentesPegadas
import app.balootv.cerebro.ajustes.ConfiguracionAvanzada
import app.balootv.cerebro.ajustes.CopiaDeAjustes
import app.balootv.cerebro.ajustes.ResultadoDeCopia
import app.balootv.cerebro.fuentes.ListaNegraFuentes
import app.balootv.cerebro.ajustes.SeccionAjustes
import app.balootv.cerebro.fuentes.AudioDelAnime
import app.balootv.cerebro.fuentes.VistaEnlaces
import app.balootv.cerebro.fuentes.VistaEnlacesAparato
import app.balootv.cerebro.fuentes.CalidadAutomatica
import app.balootv.escritorio.datos.AjustesGuardados
import app.balootv.cerebro.reproduccion.ComprobacionSubtitulos
import app.balootv.cerebro.reproduccion.FuentesSubtitulos
import app.balootv.cerebro.reproduccion.QuitarSubtitulos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import app.balootv.cerebro.catalogo.ConfigCatalogo
import app.balootv.cerebro.idioma.IdiomaAplicacion
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.idioma.IdiomasEnUso
import app.balootv.cerebro.idioma.IdiomasGuardados
import app.balootv.cerebro.idioma.RegionEnUso
import app.balootv.cerebro.catalogo.FilasElegidas
import app.balootv.cerebro.catalogo.Portada
import app.balootv.cerebro.catalogo.TextosFilas
import java.time.LocalDate
import app.balootv.cerebro.servicio.ClaveEnUso
import app.balootv.cerebro.servicio.EstadoServicio
import app.balootv.cerebro.servicio.Servicio
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.system.exitProcess

/** Las páginas de Ajustes › Catálogo › «Carteles» y a cuál vuelve cada una; la primera vuelve a Catálogo. */
enum class PaginaCarteles(val vuelveA: PaginaCarteles?) {
    CARTELES(null),
    DISENOS(CARTELES),
    RETOCAR(CARTELES),
    NOTAS(CARTELES),
    MDBLIST(NOTAS),
    ETIQUETAS(CARTELES);

    /** Se pide cada vez, porque el idioma puede cambiar con el programa abierto. */
    val titulo: String
        get() = when (this) {
            CARTELES -> TextosCarteles.TITULO
            DISENOS -> TextosCarteles.N_DISENOS
            RETOCAR -> TextosCarteles.N_RETOCAR
            NOTAS -> TextosCarteles.N_NOTAS
            MDBLIST -> TextosCarteles.N_MDBLIST
            ETIQUETAS -> TextosCarteles.N_ETIQUETAS
        }
}

/** En qué está la actualización: nada pedido, mirando, al día, una nueva, bajándola o un fallo. */
sealed interface EstadoActualizacion {
    data object Nada : EstadoActualizacion
    data object Mirando : EstadoActualizacion
    data object AlDia : EstadoActualizacion
    data class Nueva(val a: Actualizacion) : EstadoActualizacion
    data class Bajando(val a: Actualizacion, val fraccion: Float) : EstadoActualizacion
    data class Fallo(val causa: Escrito) : EstadoActualizacion
}

/**
 * Ajustes y bienvenida: los servicios en orden y sus claves (nunca se enseñan: solo si funcionan), las fuentes, Trakt o
 * SIMKL y la actualización.
 * La actualización se mira sola al abrir el programa y, si hay una nueva que no se ha aplazado, sale el aviso.
 */
class EstadoAjustes(
    private val app: Aplicacion, private val ambito: CoroutineScope,
    /** Dónde guardar la copia de seguridad, o cuál cargar. */
    private val pedirFichero: PedirFichero = DialogoDeFichero, private val salir: () -> Unit = { exitProcess(0) },
) {
    /** Cómo está cada servicio puesto; falta mientras se comprueba. */
    val estados = mutableStateMapOf<Servicio, EstadoServicio>()
    /** Lo ya comprobado de cada clave: al reordenar no se vuelve a preguntar. Solo en memoria. */
    private val comprobados = mutableMapOf<ClaveEnUso, EstadoServicio>()
    /** Cómo está el primero (la bienvenida enseña uno); null mientras se comprueba. */
    val estadoServicio: EstadoServicio? get() = app.cuenta.servicios.value.primero?.servicio?.let { estados[it] }
    /** Se está comprobando una clave nueva (de todos menos TorBox) antes de guardarla. */
    var comprobando by mutableStateOf(false)
        private set
    /** Por qué no se guardó la última clave nueva, y de qué servicio era. */
    private var rechazoClave by mutableStateOf<Pair<Servicio, Escrito>?>(null)

    /** El aviso de la última clave rechazada, si es del servicio elegido ahora. */
    val avisoClave: Escrito? get() = rechazoClave?.takeIf { it.first == servicioElegido }?.second
    var actualizacion by mutableStateOf<EstadoActualizacion>(EstadoActualizacion.Nada)
        private set
    /** El aviso de versión nueva al abrir (no se enseña si se aplazó hace menos de tres días). */
    var aviso by mutableStateOf<Actualizacion?>(null)
        private set

    /** Las novedades de la versión, si toca mostrarlas (recién actualizado); vacía si no. */
    var novedades by mutableStateOf<List<Novedad>>(emptyList())
        private set
    var novedadesDe: String? = null
        private set
    /** Por cuál va. */
    var pasoNovedades by mutableStateOf(0)

    /** Al abrir: muestra lo nuevo de [version] una vez, o apunta que no había nada que mostrar. */
    fun mirarNovedades(version: String = Construccion.VERSION) {
        val g = app.ajustes.valor.value
        val lista = Novedades.de(AppNovedades.WINDOWS, version)
        novedadesDe = version
        when (ReglaNovedades.alAbrir(version, g.novedadesVistas, primerArranque = !g.bienvenidaHecha, lista.isNotEmpty())) {
            AlAbrir.MOSTRAR -> { pasoNovedades = 0; novedades = lista }
            AlAbrir.GUARDAR -> runCatching { app.ajustes.cambiar { it.copy(novedadesVistas = version) } }
            AlAbrir.NADA -> Unit
        }
    }

    /** «Entendido» o Esc: no se vuelven a mostrar. Devuelve si había algo que cerrar. */
    fun cerrarNovedades(): Boolean {
        if (novedades.isEmpty()) return false
        novedades = emptyList()
        novedadesDe?.let { v -> runCatching { app.ajustes.cambiar { it.copy(novedadesVistas = v) } } }
        return true
    }

    val vinculacion get() = app.vinculacion
    val vinculacionSimkl get() = app.vinculacionSimkl
    val cuenta get() = app.cuenta

    /** Mira cómo está cada servicio puesto (los ya mirados con esa clave no se vuelven a preguntar). */
    fun comprobarClave() {
        // Solo se recuerda lo que funciona: «Sin conexión», «Caducada» o «Clave no válida» se vuelven a mirar (vuelve
        // la red, se renueva la cuenta) sin tener que cerrar el programa.
        comprobados.values.removeAll { it != EstadoServicio.Funciona }
        val activos = app.cuenta.servicios.value
        fun poner() {
            estados.clear()
            activos.activos.forEach { a -> comprobados[a]?.let { estados[a.servicio] = it } }
        }
        poner()
        activos.activos.filter { it !in comprobados }.forEach { a ->
            ambito.launch {
                comprobados[a] = app.cuentaServicio.estado(a)
                if (app.cuenta.servicios.value == activos) poner()
            }
        }
    }

    /**
     * Guarda [clave] para [servicio] (nuevo, al final; ya puesto, en su sitio); vacía, lo quita. TorBox, como siempre:
     * se guarda y luego se comprueba.
     * Los demás se comprueban antes y solo se guardan si funcionan (como en la tele):
     * [alTerminar] dice si se guardó.
     */
    fun guardarClave(servicio: Servicio, clave: String, alTerminar: (Boolean) -> Unit = {}) {
        // Una sola a la vez: una segunda pulsación mientras se comprueba no hace nada.
        if (comprobando) return
        val limpia = clave.trim()
        rechazoClave = null
        if (limpia.isEmpty() || servicio == Servicio.TORBOX) {
            app.cuenta.guardarClave(servicio, limpia)
            comprobarClave()
            alTerminar(true)
            return
        }
        comprobando = true
        ambito.launch {
            val enUso = ClaveEnUso(servicio, limpia)
            val estado = app.cuentaServicio.estado(enUso)
            val rechazo = TextosFuentes.rechazo(servicio, estado)
            comprobando = false
            if (rechazo == null) comprobados[enUso] = estado
            if (rechazo != null) {
                rechazoClave = servicio to Escrito { TextosFuentes.rechazo(servicio, estado).orEmpty() }
                alTerminar(false)
            } else {
                app.cuenta.guardarClave(servicio, limpia)
                comprobarClave()
                alTerminar(true)
            }
        }
    }

    fun olvidarAviso() { rechazoClave = null }

    fun quitar(servicio: Servicio) = guardarClave(servicio, "")

    /** [servicio] un puesto arriba ([paso] = -1) o abajo (+1). */
    fun mover(servicio: Servicio, paso: Int) {
        app.cuenta.mover(servicio, paso)
        comprobarClave()
    }

    /** El servicio cuya clave se está pegando en Ajustes › Servicios (uno a la vez); null si ninguno. */
    var abierto by mutableStateOf<Servicio?>(null)
        private set

    fun abrir(servicio: Servicio?) { abierto = servicio; elegido = servicio; nuevaClave = ""; rechazoClave = null }

    /** El servicio elegido en Ajustes o en la bienvenida, aún sin guardar; null = el guardado. */
    var elegido by mutableStateOf<Servicio?>(null)
        private set
    /** La clave escrita y aún no guardada (la bienvenida la guarda al pulsar «Siguiente»). */
    var nuevaClave by mutableStateOf("")
        private set
    /** El campo de la clave abierto para cambiarla. */
    var cambiandoClave by mutableStateOf(false)

    val servicioElegido: Servicio get() = elegido ?: app.cuenta.enUso.servicio

    fun elegir(servicio: Servicio) { elegido = servicio }

    fun escribirClave(texto: String) { nuevaClave = texto; rechazoClave = null }

    /** Deja el campo como estaba: sin texto, con el servicio guardado y cerrado. */
    fun cancelarClave() { nuevaClave = ""; elegido = null; cambiandoClave = false; rechazoClave = null; abierto = null }

    /** Si lo escrito da para guardarlo. */
    val claveEscritaVale: Boolean get() = nuevaClave.trim().length >= TextosFuentes.LARGO_MINIMO

    /** Guarda lo escrito para el servicio elegido; [alTerminar] dice si se guardó (y entonces se cierra el campo). */
    fun guardarClaveEscrita(alTerminar: (Boolean) -> Unit = {}) {
        if (!claveEscritaVale || comprobando) return alTerminar(false)
        val escrita = nuevaClave
        guardarClave(servicioElegido, escrita) { ok ->
            // Si mientras se comprobaba se escribió otra cosa, no se borra.
            if (ok && nuevaClave == escrita) cancelarClave()
            alTerminar(ok)
        }
    }

    /** Lo pegado en «Añadir» de Fuentes y aún sin añadir: aguanta al cambiar de sección. */
    var fuentesNuevas by mutableStateOf("")
    /** La fuente (de enlaces o de subtítulos) con sus acciones a la vista, por su dirección; null, ninguna. */
    var fuenteAbierta by mutableStateOf<String?>(null)
        private set
    /** Lo escrito en «Cambiar nombre» de la fuente abierta; null si no se está cambiando. */
    var nombreNuevo by mutableStateOf<String?>(null)

    fun abrirFuente(direccion: String?) { fuenteAbierta = direccion; nombreNuevo = null }

    /** Añade lo pegado (una dirección por línea) al final de la lista; si no hay ninguna dirección nueva, nada. */
    fun anadirFuentes() {
        if (!FuentesPegadas.hayQueAnadir(app.cuenta.fuentes.value, fuentesNuevas)) return
        app.cuenta.anadirFuentes(fuentesNuevas)
        fuentesNuevas = ""
    }

    /** Quita la fuente entera: deja de usarse con todos sus servicios y se olvida su nombre. */
    fun quitarFuente(plantilla: String) { app.cuenta.quitarFuente(plantilla); abrirFuente(null) }

    fun nombrarFuente(plantilla: String, escrito: String, original: String) = app.cuenta.nombrarFuente(plantilla, escrito, original)

    fun nombrarSubtitulos(direccion: String, escrito: String) { runCatching { app.subtitulos.nombrar(direccion, escrito) } }

    fun buscarActualizacion(alAbrir: Boolean = false) {
        if (actualizacion is EstadoActualizacion.Mirando || actualizacion is EstadoActualizacion.Bajando) return
        if (!alAbrir) actualizacion = EstadoActualizacion.Mirando
        ambito.launch {
            val r = app.actualizador.comprobar()
            if (alAbrir) {
                val a = (r as? Comprobacion.Nueva)?.actualizacion ?: return@launch
                val g = app.ajustes.valor.value
                if (!Aplazamiento.vigente(g.aplazadaVersion, g.aplazadaDesde, a.version, System.currentTimeMillis())) aviso = a
                actualizacion = EstadoActualizacion.Nueva(a)
                return@launch
            }
            actualizacion = when (r) {
                is Comprobacion.Nueva -> EstadoActualizacion.Nueva(r.actualizacion)
                Comprobacion.AlDia -> EstadoActualizacion.AlDia
                is Comprobacion.Fallo -> EstadoActualizacion.Fallo(r.causa)
            }
        }
    }

    fun aplazar() {
        val a = aviso ?: return
        app.ajustes.cambiar { it.copy(aplazadaVersion = a.version, aplazadaDesde = System.currentTimeMillis()) }
        aviso = null
    }

    /** Baja el instalador, lo lanza y cierra el programa (el instalador lo sustituye). */
    fun instalar(a: Actualizacion) {
        aviso = null
        actualizacion = EstadoActualizacion.Bajando(a, 0f)
        ambito.launch {
            val fallo = app.actualizador.instalar(a) { f -> actualizacion = EstadoActualizacion.Bajando(a, f) }
            if (fallo == null) salir() else actualizacion = EstadoActualizacion.Fallo(fallo)
        }
    }

    val bienvenidaHecha: Boolean get() = app.ajustes.valor.value.bienvenidaHecha

    fun terminarBienvenida() = app.ajustes.cambiar { it.copy(bienvenidaHecha = true) }

    /** Los pasos salen con lo puesto. Por eso el contenido que se estaba viendo sin haberlo elegido queda apuntado como elegido. */
    fun repetirBienvenida() = app.ajustes.cambiar { it.copy(bienvenidaHecha = false, idiomaContenido = it.idiomas().delContenido.name) }

    /** «Tus fuentes actuales pueden no tener audio en este idioma», recién elegido; null si no hay nada que avisar. */
    var avisoIdioma by mutableStateOf<Escrito?>(null)
        private set

    fun olvidarAvisoIdioma() { avisoIdioma = null }

    fun idiomaAplicacion(i: IdiomaAplicacion) = cambiarIdiomas { it.con(i) }

    fun idiomaContenido(c: IdiomaContenido) {
        val antes = app.ajustes.valor.value.idiomas()
        if (antes.contenido != null && antes.delContenido == c) return
        val conFuentes = app.cuenta.fuentes.value.isNotEmpty()
        cambiarIdiomas { it.con(c, conFuentes) }
        if (app.ajustes.valor.value.idiomas().puedeFaltarElAudio(conFuentes)) avisoIdioma = Escrito { Frases.ajustes.fuentesSinEseAudio }
    }

    /** El contenido que se señala en la bienvenida; seguir o saltar sin tocar nada se queda con él. */
    fun contenidoSenalado(g: AjustesGuardados): IdiomaContenido = g.idiomas().contenidoSenalado(nueva = true)

    fun aceptarContenidoSenalado() {
        val g = app.ajustes.valor.value
        if (g.idiomaContenido == null) idiomaContenido(contenidoSenalado(g))
    }

    /** Se guarda y se nota al momento en todo el programa. */
    private fun cambiarIdiomas(cambio: (IdiomasGuardados) -> IdiomasGuardados) {
        olvidarAvisoIdioma()
        app.ajustes.cambiar { it.conIdiomas(cambio(it.idiomas())) }
        IdiomasEnUso.poner(app.ajustes.valor.value.idiomas())
    }

    /** Lo que pasó al pulsar «Restablecer enlaces descartados»; null hasta que se pulsa. */
    var avisoDescartados by mutableStateOf<Escrito?>(null)
        private set

    fun restablecerDescartados() {
        val habia = app.listaNegra.olvidarApartadas(CONTENIDO)
        avisoDescartados = Escrito { ConfiguracionAvanzada.avisoRestablecer(habia) }
    }

    /** Lo que pasó al guardar o cargar la copia de seguridad; null hasta que se hace algo. */
    var avisoCopia by mutableStateOf<Escrito?>(null)
        private set

    private fun decir(r: ResultadoDeCopia) { avisoCopia = Escrito { r.texto } }

    fun guardarCopia() {
        avisoCopia = null
        val fichero = pedirFichero.guardar(CopiaDeAjustes.NOMBRE) ?: return
        val g = app.ajustes.valor.value
        val texto = CopiaDeAjustes.escribir(g.preguntarSiempre, g.idiomas(), ListaNegraFuentes.todos())
        decir(if (runCatching { fichero.writeText(texto) }.isSuccess) ResultadoDeCopia.GUARDADA else ResultadoDeCopia.SIN_GUARDAR)
    }

    /** Lo de la copia sustituye a lo de aquí, y se nota al momento. Lo que no trae se queda como está. */
    fun cargarCopia() {
        avisoCopia = null
        val fichero = pedirFichero.abrir() ?: return
        val texto = runCatching { if (fichero.length() > CopiaDeAjustes.TOPE_BYTES) "" else fichero.readText() }.getOrNull()
            ?: return decir(ResultadoDeCopia.SIN_CARGAR)
        val copia = CopiaDeAjustes.leer(texto) ?: return decir(ResultadoDeCopia.NO_VALE)
        decir(
            runCatching {
                app.listaNegra.reemplazar(copia.enlaces)
                copia.preguntarSiempre?.let(::preguntarSiempre)
                val conFuentes = app.cuenta.fuentes.value.isNotEmpty()
                cambiarIdiomas { g -> copia.contenido.let { c -> if (c == null) g else g.con(c, conFuentes) }.let { n -> copia.aplicacion?.let(n::con) ?: n } }
                copia.contenido != null && app.ajustes.valor.value.idiomas().puedeFaltarElAudio(conFuentes)
            }.fold({ falta -> if (falta) ResultadoDeCopia.CARGADA_SIN_ESE_AUDIO else ResultadoDeCopia.CARGADA }, { ResultadoDeCopia.SIN_CARGAR }),
        )
    }

    /** La sección abierta a la derecha de Ajustes (la primera al abrir el programa). */
    var seccion by mutableStateOf(SeccionAjustes.CUENTA)
    /** Dentro de Acerca de, «Créditos y licencias» abierto. */
    var creditos by mutableStateOf(false)
    /** Dentro de Configuración avanzada, «Fuentes de subtítulos» abierta. */
    var subtitulos by mutableStateOf(false)

    fun elegirSeccion(s: SeccionAjustes) { seccion = s; desplegable = null; creditos = false; subtitulos = false; avisoSubtitulos = null; avisoCopia = null; abrirFuente(null); abrirFilas(null); abrirCarteles(false); abrirSinSeguir(false) }

    // Las fuentes de subtítulos: se guardan en ajustes.json.

    /** Se está comprobando una dirección nueva. */
    var comprobandoSubtitulos by mutableStateOf(false)
        private set
    /** Lo último que pasó al añadir o quitar (añadida, rechazada, la única que no se quita). */
    var avisoSubtitulos by mutableStateOf<Escrito?>(null)
    /** El aviso es de «Quitar»: va junto a la lista, no junto al campo. */
    var avisoDeQuitar by mutableStateOf(false)
        private set
    /** El último añadir salió bien. */
    var subtitulosAnadida by mutableStateOf(false)
        private set

    /** Comprueba [texto] (pide su manifiesto) y, si da subtítulos, la guarda. [alAnadir] limpia el campo. */
    fun anadirSubtitulos(texto: String, alAnadir: () -> Unit) {
        if (comprobandoSubtitulos) return
        comprobandoSubtitulos = true
        avisoSubtitulos = null
        avisoDeQuitar = false
        ambito.launch {
            val c = withContext(Dispatchers.IO) {
                FuentesSubtitulos.comprobar(texto, app.subtitulos.actuales(), FuentesSubtitulos.pedirCon(app.http, Aplicacion.AGENTE))
            }
            // Si no se pudo guardar (DPAPI, disco), ni se limpia el campo ni se dice «Añadida».
            val guardada = c !is ComprobacionSubtitulos.Anadida || runCatching { app.subtitulos.anadir(c.fuente) }.isSuccess
            if (c is ComprobacionSubtitulos.Anadida && guardada) alAnadir()
            subtitulosAnadida = c is ComprobacionSubtitulos.Anadida && guardada
            avisoSubtitulos = if (guardada) Escrito { FuentesSubtitulos.texto(c) } else null
            comprobandoSubtitulos = false
        }
    }

    /** Sube ([paso] -1) o baja (1) un puesto la fuente de subtítulos de [direccion]; el orden queda guardado. */
    fun moverSubtitulos(direccion: String, paso: Int) {
        avisoSubtitulos = null
        runCatching { app.subtitulos.mover(direccion, paso) }
    }

    fun quitarSubtitulos(direccion: String) {
        avisoDeQuitar = true
        avisoSubtitulos = (runCatching { app.subtitulos.quitar(direccion) }.getOrNull() as? QuitarSubtitulos.Unica)?.let { unica -> Escrito { FuentesSubtitulos.texto(unica) } }
        if (avisoSubtitulos == null) abrirFuente(null)
    }

    // El catálogo: se guarda en ajustes.json; el catálogo lo lee en cada página.

    val guardados: kotlinx.coroutines.flow.StateFlow<app.balootv.escritorio.datos.AjustesGuardados> get() = app.ajustes.valor

    fun soloEstrenoDigital(si: Boolean) = app.ajustes.cambiar { it.copy(soloEstrenoDigital = si) }

    /** Las series que se han dejado de seguir (Catálogo › «Series que no sigues»), la última primero. */
    val sinSeguir: kotlinx.coroutines.flow.StateFlow<List<SerieSinSeguir>> =
        app.sinSeguir.series.stateIn(ambito, kotlinx.coroutines.flow.SharingStarted.Eagerly, emptyList())
    /** Su lista abierta. */
    var enSinSeguir by mutableStateOf(false)
        private set
    /** Lo último que ha pasado al volver a seguir una, y si se ha podido. */
    var avisoSinSeguir by mutableStateOf<Pair<Escrito, Boolean>?>(null)
        private set

    fun abrirSinSeguir(si: Boolean) {
        enSinSeguir = si
        avisoSinSeguir = null
    }

    fun volverASeguir(s: SerieSinSeguir) {
        ambito.launch {
            val bien = app.sinSeguir.poner(s, seguir = true)
            avisoSinSeguir = Escrito { if (bien) Frases.acciones.laSiguesOtraVez(nombreDe(s)) else Frases.acciones.noSeHaPodidoGuardar } to bien
        }
    }

    /** De una que solo venía de la cuenta puede no saberse el nombre. */
    fun nombreDe(s: SerieSinSeguir): String = s.nombre.ifBlank { Frases.ajustes.serieSinNombre(s.tmdb) }

    /** La página de Ajustes › Catálogo › «Carteles» abierta; null, la sección. */
    var paginaCarteles by mutableStateOf<PaginaCarteles?>(null)
        private set
    val carteles: Boolean get() = paginaCarteles != null
    /** Lo último que pasó en «Carteles» («Carteles restablecidos», «Diseño guardado»…). */
    var avisoCarteles by mutableStateOf<Escrito?>(null)
        private set
    /** Qué enseña el cartel grande: lo decide la última fila por la que se pasa, para que en él se note lo que esa fila cambia. */
    var casoCartel by mutableStateOf(EjemploCartel.SIN_EMPEZAR)
    /** Los carteles como quedarían con la opción señalada en un desplegable abierto, antes de elegirla; null, los puestos. */
    var cartelesAPrueba by mutableStateOf<OpcionesCarteles?>(null)
    /** «Ver en pantalla»: el Inicio de ejemplo a ventana completa, encima de Ajustes. */
    var verEnPantalla by mutableStateOf(false)

    /** Los títulos reales de la vista previa; null mientras se buscan los primeros. */
    val muestraCarteles get() = app.ejemplosCarteles.muestra
    val estadoMdblist get() = app.mdblist.estado

    fun abrirCarteles(si: Boolean) = irACarteles(if (si) PaginaCarteles.CARTELES else null)

    fun irACarteles(pagina: PaginaCarteles?) {
        paginaCarteles = pagina
        avisoCarteles = null
        desplegable = null
        cartelesAPrueba = null
        nombreDeDiseno = null
        claveMdblist = ""
        motivoMdblist = null
        // En «Etiquetas», un título recién salido: es en el que antes se ve una etiqueta.
        casoCartel = if (pagina == PaginaCarteles.ETIQUETAS) EjemploCartel.NOVEDAD else EjemploCartel.SIN_EMPEZAR
        if (pagina == null) verEnPantalla = false else app.ejemplosCarteles.pedir()
    }

    /** Un nivel atrás dentro de «Carteles» (la flecha y Esc); false si no hay ninguna página suya abierta. */
    fun atrasEnCarteles(): Boolean {
        if (verEnPantalla) { verEnPantalla = false; return true }
        val pagina = paginaCarteles ?: return false
        irACarteles(pagina.vuelveA)
        return true
    }

    /** Cambia lo elegido en «Carteles»: se guarda y se ve ya en todo el programa. */
    fun cambiarCarteles(cambio: (OpcionesCarteles) -> OpcionesCarteles) = cambiarDisenos(null) { it.copy(actual = cambio(it.actual)) }

    /** Cambia los carteles o sus diseños guardados y dice [aviso] («Diseño guardado»). */
    fun cambiarDisenos(aviso: Escrito?, cambio: (CartelesGuardados) -> CartelesGuardados) {
        avisoCarteles = aviso
        nombreDeDiseno = null
        app.ajustes.cambiar { g -> g.conCarteles(cambio(g.carteles())) }
    }

    /** Lo escrito en «Cambiar el nombre» del diseño puesto; null si no se está cambiando. */
    var nombreDeDiseno by mutableStateOf<String?>(null)

    /** Lo escrito en el campo de la clave de MDBList, aún sin guardar. Nunca se enseña la guardada. */
    var claveMdblist by mutableStateOf("")
    var comprobandoMdblist by mutableStateOf(false)
        private set
    /** Por qué no vale la clave escrita. */
    var motivoMdblist by mutableStateOf<Escrito?>(null)

    /** Comprueba la clave escrita y, si vale, la guarda cifrada: con ella llegan las notas de las demás webs. */
    fun guardarClaveMdblist() {
        val escrita = claveMdblist
        if (comprobandoMdblist || escrita.isBlank()) return
        comprobandoMdblist = true
        motivoMdblist = null
        avisoCarteles = null
        ambito.launch {
            val motivo = runCatching { app.mdblist.probar(escrita)?.let(Escrito::fijo) }.getOrElse { Escrito { TextosMdblist.SIN_GUARDAR } }
            if (motivo == null) app.ejemplosCarteles.renovar()
            comprobandoMdblist = false
            motivoMdblist = motivo
            if (motivo == null) { if (claveMdblist == escrita) claveMdblist = ""; avisoCarteles = Escrito { TextosCarteles.CLAVE_GUARDADA } }
        }
    }

    fun quitarClaveMdblist() {
        ambito.launch {
            runCatching { app.mdblist.quitar() }
            app.ejemplosCarteles.renovar()
            motivoMdblist = null
            avisoCarteles = Escrito { TextosCarteles.CLAVE_QUITADA }
        }
    }

    /** Pasa a otro estilo; cada uno recuerda sus retoques. */
    fun estiloDeCarteles(estilo: EstiloCartel) = cambiarDisenos(null) { it.conEstilo(estilo) }

    /** Vuelve a los carteles de fábrica; los diseños guardados se conservan. */
    fun restablecerCarteles() {
        cambiarDisenos(Escrito { TextosCarteles.RESTABLECIDOS }) { it.restablecer() }
        casoCartel = EjemploCartel.SIN_EMPEZAR
    }
    fun preguntarSiempre(si: Boolean) = app.ajustes.cambiar { it.copy(preguntarSiempre = si) }
    fun siguienteAutomatico(si: Boolean) = app.ajustes.cambiar { it.copy(siguienteAutomatico = si) }

    fun ocultarVistos(si: Boolean) = app.ajustes.cambiar { it.copy(ocultarVistos = si) }

    /** «Difuminar los episodios sin ver»: se guarda y vale ya para la ficha que se abra. */
    fun difuminarSinVer(si: Boolean) {
        app.ajustes.cambiar { it.copy(difuminarSinVer = si) }
        Antispoiler.activo = si
    }
    fun calidadAutomatica(c: app.balootv.cerebro.fuentes.CalidadAutomatica) = app.ajustes.cambiar { it.copy(calidadAutomatica = c.name) }
    fun audioAnime(a: app.balootv.cerebro.fuentes.AudioDelAnime) = app.ajustes.cambiar { it.copy(audioAnime = a.name) }

    /** «Tamaño del texto»: se guarda y la letra cambia ya. */
    fun tamanoLetra(t: TamanoLetra) {
        app.ajustes.cambiar { it.copy(tamanoLetra = t.name) }
        LetraEnUso.tamano = t
    }

    /** «Tamaño de la descripción»: lo elegido se guarda aunque el texto la tenga más grande. */
    fun tamanoDescripcion(t: TamanoDescripcion) {
        app.ajustes.cambiar { it.copy(tamanoDescripcion = t.name) }
        LetraEnUso.descripcionElegida = t
    }

    /** El ajuste con varias opciones que tiene su panel abierto, por su nombre; uno a la vez. */
    var desplegable by mutableStateOf<String?>(null)

    /** «Cómo mostrar los enlaces»: se guarda y vale ya para la próxima lista que se abra. */
    fun vistaEnlaces(v: VistaEnlaces) {
        app.ajustes.cambiar { it.copy(enlacesFuente = v.fuente, enlacesServicio = v.servicio.name, enlacesFichero = v.fichero) }
        VistaEnlacesAparato.actual = app.ajustes.valor.value.vistaEnlaces()
    }

    /** Las fuentes de subtítulos (cifradas, fuera de `ajustes.json`). */
    val fuentesSubtitulos: kotlinx.coroutines.flow.StateFlow<List<app.balootv.cerebro.reproduccion.FuenteSubtitulos>> get() = app.subtitulos.lista

    /** Lo de Configuración avanzada, para el resumen de su fila. */
    fun valoresAvanzada(g: AjustesGuardados, subtitulos: Int) = ConfiguracionAvanzada.Valores(
        fuentesSubtitulos = subtitulos,
        calidad = CalidadAutomatica.de(g.calidadAutomatica),
        audioAnime = AudioDelAnime.de(g.audioAnime),
        soloEstrenoDigital = g.soloEstrenoDigital,
        ocultarVistos = g.ocultarVistos,
        difuminarSinVer = g.difuminarSinVer,
        contenido = g.idiomas().delContenido,
        siguienteAutomatico = g.siguienteAutomatico,
        preguntarSiempre = g.preguntarSiempre,
    )

    /** Dentro de Catálogo, «Filas de Películas» o «Filas de Series» abierta; null, la sección. */
    var filasDe by mutableStateOf<Portada?>(null)
        private set
    /** Lo que pasó al pulsar una fila o al restablecer («Tiene que quedar al menos una fila»). */
    var avisoFilas by mutableStateOf<Escrito?>(null)
    /** Los temas apagados en la lista de arriba, que se quedan en ella hasta salir para poder volver a marcarlos ahí. */
    var recienApagadas by mutableStateOf(emptySet<String>())
        private set

    fun abrirFilas(portada: Portada?) { filasDe = portada; avisoFilas = null; recienApagadas = emptySet() }

    fun moverFila(portada: Portada, id: String, paso: Int, aLaVista: List<String>) {
        avisoFilas = null
        app.ajustes.cambiar { it.conFilas(portada, it.filas(portada).mover(ConfigCatalogo.todas(portada, RegionEnUso.actual), id, paso, aLaVista)) }
    }

    /** Muestra u oculta la fila [id]; [enLista]: se ha pulsado en la lista que se ordena y no en «Temáticas». */
    fun alternarFila(portada: Portada, id: String, enLista: Boolean) {
        val todas = ConfigCatalogo.todas(portada, RegionEnUso.actual)
        val hoy = LocalDate.now()
        val antes = app.ajustes.valor.value.filas(portada)
        avisoFilas = if (TextosFilas.avisoUltima(antes, todas, id, hoy) == null) null else Escrito { TextosFilas.avisoUltima(antes, todas, id, hoy).orEmpty() }
        val tema = todas.firstOrNull { it.id == id }?.tematica == true
        recienApagadas = if (enLista && tema) recienApagadas + id else recienApagadas - id
        app.ajustes.cambiar { it.conFilas(portada, it.filas(portada).alternar(todas, id)) }
    }

    fun restablecerFilas(portada: Portada) {
        recienApagadas = emptySet()
        app.ajustes.cambiar { it.conFilas(portada, FilasElegidas()) }
        avisoFilas = Escrito { TextosFilas.RESTABLECIDAS }
    }
}
