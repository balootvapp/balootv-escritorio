package app.balootv.escritorio.datos

import app.balootv.cerebro.carteles.CartelesGuardados
import app.balootv.cerebro.carteles.OpcionesCarteles
import app.balootv.cerebro.catalogo.FilasElegidas
import app.balootv.cerebro.catalogo.OpcionesCatalogo
import app.balootv.cerebro.catalogo.Portada
import app.balootv.cerebro.catalogo.TipoFila
import app.balootv.cerebro.fuentes.MostrarServicio
import app.balootv.cerebro.fuentes.VistaEnlaces
import app.balootv.cerebro.idioma.IdiomasGuardados
import app.balootv.cerebro.idioma.RegionContenido
import app.balootv.cerebro.reproduccion.FuenteSubtitulos
import app.balootv.cerebro.reproduccion.FuentesSubtitulos
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import java.io.File

/** Lo que el programa recuerda de sí mismo (`ajustes.json`): si ya se vio la bienvenida y qué versión se aplazó. */
@Serializable
data class AjustesGuardados(
    val bienvenidaHecha: Boolean = false,
    val aplazadaVersion: String? = null,
    val aplazadaDesde: Long? = null,
    /** Cómo quedó la ventana al cerrar; sin nada, se abre maximizada. */
    val ventana: app.balootv.escritorio.ventana.VentanaGuardada? = null,
    /**
     * El «Modo avanzado» que se quitó. Solo se lee para migrar un `ajustes.json` viejo (ver
     * [Ajustes.sinModoAvanzado]); después queda en null.
     */
    val modoAvanzado: Boolean? = null,
    val soloEstrenoDigital: Boolean = false,
    /**
     * Los géneros con fila como se guardaban antes de poder ordenar las filas (`ConfigCatalogo.generos`); null: los de
     * siempre. Solo se leen para quien actualiza y no ha tocado sus filas; al tocarlas quedan en null.
     */
    val generosPeliculas: Set<String>? = null,
    val generosSeries: Set<String>? = null,
    /** Las filas de Películas y de Series, su orden y lo que se ve (`FilasElegidas.aTexto`); null: sin tocar. */
    val filasPeliculas: String? = null,
    val filasSeries: String? = null,
    /** Cómo llena la imagen la ventana del vídeo (`AjusteImagen`, por su nombre); null, Ajustar. */
    val ajusteImagen: String? = null,
    /**
     * El ajuste de antes de «Carteles» («Nota de IMDb en los carteles»). Solo se lee para conservar la nota de quien la
     * tenía ([carteles]); al tocar los carteles queda apagado.
     */
    val notaEnCarteles: Boolean = false,
    /** Ajustes › Catálogo › «Carteles»: lo elegido (`OpcionesCarteles.aJson`); null, el cartel de siempre. */
    val carteles: String? = null,
    /** Los diseños de carteles guardados (`CartelesGuardados.disenosAJson`); null, ninguno. */
    val disenosCarteles: String? = null,
    /** «Calidad automática» (`CalidadAutomatica`, por su nombre); null, Equilibrada. */
    val calidadAutomatica: String? = null,
    /** «Audio del anime» (`AudioDelAnime`, por su nombre); null, Japonés. */
    val audioAnime: String? = null,
    /**
     * Las fuentes de subtítulos como se guardaban antes, en claro. Solo se leen para pasarlas a
     * [AlmacenSubtitulos] (cifradas) y después quedan en null.
     */
    val fuentesSubtitulos: List<FuenteSubtitulosGuardada>? = null,
    /** «Cómo mostrar los enlaces»: si cada enlace dice su fuente (encendido de fábrica). */
    val enlacesFuente: Boolean = true,
    /** Cuándo dice su servicio (`MostrarServicio`, por su nombre); null, solo con varios. */
    val enlacesServicio: String? = null,
    /** Si enseña el nombre del archivo (apagado de fábrica). */
    val enlacesFichero: Boolean = false,
    /** «Tamaño del texto» (`TamanoLetra`, por su nombre); null, Normal. */
    val tamanoLetra: String? = null,
    /** «Tamaño de la descripción» (`TamanoDescripcion`, por su nombre), lo elegido; null, Normal. */
    val tamanoDescripcion: String? = null,
    /** «Ocultar lo ya visto» (apagado de fábrica). */
    val ocultarVistos: Boolean = false,
    /** «Difuminar los episodios sin ver» (encendido de fábrica, también para quien actualiza). */
    val difuminarSinVer: Boolean = true,
    /** «Siguiente episodio automático» (encendido de fábrica, también para quien actualiza). */
    val siguienteAutomatico: Boolean = true,
    /** «Al pulsar Reproducir» en «Preguntar siempre» (de fábrica, Automático). */
    val preguntarSiempre: Boolean = false,
    /** La última versión cuyas novedades se cerraron; null, ninguna (se viene de una versión sin esa pantalla). */
    val novedadesVistas: String? = null,
    /** Ajustes › Idioma (`IdiomaAplicacion` e `IdiomaContenido`, por su nombre); null o algo que no se entiende, castellano. */
    val idiomaAplicacion: String? = null,
    val idiomaContenido: String? = null,
    /** Los contenidos con los que ya se tuvieron fuentes, para avisar una sola vez de que pueden no tener ese audio. */
    val idiomasUsados: Set<String> = emptySet(),
    /** Las filas de las regiones que no son la de siempre, por `RegionContenido.fichero`; las de castellano van en [filasPeliculas] y [filasSeries]. */
    val filasPorRegion: Map<String, String> = emptyMap(),
) {
    fun idiomas(): IdiomasGuardados = IdiomasGuardados(idiomaAplicacion, idiomaContenido, idiomasUsados)

    fun conIdiomas(g: IdiomasGuardados): AjustesGuardados = copy(idiomaAplicacion = g.aplicacion, idiomaContenido = g.contenido, idiomasUsados = g.usados)

    private fun claveFilas(portada: Portada): String = idiomas().region.fichero(if (portada == Portada.SERIES) "series" else "peliculas")

    private val enCastellano: Boolean get() = idiomas().region === RegionContenido.CASTELLANO

    /** «Cómo mostrar los enlaces», como la usa la lista de enlaces. */
    fun vistaEnlaces(): VistaEnlaces = VistaEnlaces(enlacesFuente, MostrarServicio.de(enlacesServicio), enlacesFichero)

    /**
     * Los carteles guardados o, para quien actualiza con «Nota de IMDb en los carteles» encendida y no ha tocado nada
     * después, el cartel de siempre con su nota.
     */
    fun carteles(): CartelesGuardados =
        if (carteles == null && notaEnCarteles) CartelesGuardados.de(null, disenosCarteles).copy(actual = OpcionesCarteles.CON_LA_NOTA_DE_ANTES)
        else CartelesGuardados.de(carteles, disenosCarteles)

    /** Con los carteles cambiados; lo de fábrica no guarda nada, y la marca de la nota de antes ya no cuenta. */
    fun conCarteles(g: CartelesGuardados): AjustesGuardados = copy(
        carteles = g.actual.takeUnless { it == OpcionesCarteles.DE_FABRICA }?.aJson(),
        disenosCarteles = g.takeUnless { it.disenos.isEmpty() && it.activo == null && it.sueltas == null }?.disenosAJson(),
        notaEnCarteles = false,
    )

    /** Lo que el catálogo tiene que saber: las opciones de Ajustes › Catálogo, siempre en uso. */
    fun opcionesCatalogo(): OpcionesCatalogo = OpcionesCatalogo(soloEstrenoDigital, ocultarVistos = ocultarVistos)
        .con(Portada.PELICULAS, filas(Portada.PELICULAS)).con(Portada.SERIES, filas(Portada.SERIES))

    /** Las filas de [portada] en la región en que se ve, porque no hay las mismas plataformas en todas: lo guardado por identificador o, para quien actualiza con géneros marcados, esas mismas filas. */
    fun filas(portada: Portada): FilasElegidas = if (!enCastellano) {
        FilasElegidas.deTexto(filasPorRegion[claveFilas(portada)])
    } else if (portada == Portada.SERIES) {
        filasSeries?.let(FilasElegidas::deTexto) ?: FilasElegidas.deGeneros(TipoFila.SERIE, generosSeries)
    } else {
        filasPeliculas?.let(FilasElegidas::deTexto) ?: FilasElegidas.deGeneros(TipoFila.PELICULA, generosPeliculas)
    }

    /** Con las filas de [portada] cambiadas; lo de fábrica no guarda nada, y los géneros de antes ya no cuentan. */
    fun conFilas(portada: Portada, elegidas: FilasElegidas): AjustesGuardados {
        val texto = elegidas.takeUnless { it.deFabrica }?.aTexto()
        if (!enCastellano) {
            val clave = claveFilas(portada)
            return copy(filasPorRegion = if (texto == null) filasPorRegion - clave else filasPorRegion + (clave to texto))
        }
        return if (portada == Portada.SERIES) copy(filasSeries = texto, generosSeries = null) else copy(filasPeliculas = texto, generosPeliculas = null)
    }

    /** Las fuentes de subtítulos en claro, para migrarlas: nunca ninguna (ver [FuentesSubtitulos.limpiar]). */
    fun fuentesSubtitulosEnClaro(): List<FuenteSubtitulos> =
        fuentesSubtitulos?.let { l -> FuentesSubtitulos.limpiar(l.map { FuenteSubtitulos(it.direccion, it.nombre) }) }
            ?: FuentesSubtitulos.DE_FABRICA
}

/** Una fuente de subtítulos en el `ajustes.json` de antes de cifrarlas. */
@Serializable
data class FuenteSubtitulosGuardada(val direccion: String = "", val nombre: String = "")

class Ajustes(carpeta: File) {
    private val f = FicheroJson(File(carpeta, "ajustes.json"), AjustesGuardados.serializer()) { AjustesGuardados() }
    // La marca vieja del modo avanzado se quita una vez. Si no se puede guardar (fichero bloqueado, disco lleno), el
    // programa abre igual con lo migrado en memoria y lo vuelve a intentar al cambiar un ajuste o en el próximo arranque.
    private val _valor = MutableStateFlow(f.leer().let { g ->
        if (g.modoAvanzado == null) g else runCatching { f.cambiar(::sinModoAvanzado) }.getOrElse { sinModoAvanzado(g) }
    })
    val valor: StateFlow<AjustesGuardados> = _valor.asStateFlow()

    fun cambiar(cambio: (AjustesGuardados) -> AjustesGuardados) {
        _valor.value = f.cambiar { cambio(sinModoAvanzado(it)) }
    }

    companion object {
        /**
         * Migración de una sola vez: sin el «Modo avanzado», sus opciones están siempre en uso. Si estaba
         * apagado, vuelven a su valor por defecto para que nada cambie; si estaba encendido, se conservan. En los dos
         * casos la marca queda en null, así que no vuelve a correr.
         */
        fun sinModoAvanzado(g: AjustesGuardados): AjustesGuardados = when (g.modoAvanzado) {
            null -> g
            true -> g.copy(modoAvanzado = null)
            false -> g.copy(modoAvanzado = null, soloEstrenoDigital = false, generosPeliculas = null, generosSeries = null, filasPeliculas = null, filasSeries = null)
        }
    }
}
