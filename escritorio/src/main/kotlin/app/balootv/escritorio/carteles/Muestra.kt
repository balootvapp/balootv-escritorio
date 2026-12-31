package app.balootv.escritorio.carteles

import app.balootv.cerebro.carteles.ArteCartel
import app.balootv.cerebro.carteles.AspectoCartel
import app.balootv.cerebro.carteles.DatosCarteles
import app.balootv.cerebro.carteles.EjemplosCarteles
import app.balootv.cerebro.carteles.EstiloCartel
import app.balootv.cerebro.carteles.LoSabido
import app.balootv.cerebro.carteles.NotaEnCartel
import app.balootv.cerebro.carteles.OpcionesCarteles
import app.balootv.cerebro.carteles.TituloCartel
import app.balootv.cerebro.carteles.TituloDeEjemplo
import app.balootv.cerebro.carteles.TituloDeMuestra
import app.balootv.cerebro.carteles.TitulosDeMuestra
import app.balootv.cerebro.catalogo.Catalogo
import app.balootv.cerebro.catalogo.LogosPlataforma
import app.balootv.cerebro.catalogo.TipoFila
import app.balootv.cerebro.idioma.RegionEnUso
import app.balootv.cerebro.nota.AlmacenClaveMdblist
import app.balootv.cerebro.nota.ClaveMdblist
import app.balootv.cerebro.nota.ClienteMdblist
import app.balootv.cerebro.nota.EstadoMdblist
import app.balootv.cerebro.nota.NotasWebs
import app.balootv.cerebro.nota.WebNota
import app.balootv.escritorio.datos.AlmacenCifrado
import app.balootv.escritorio.datos.Secretos
import app.balootv.escritorio.inicio.FuenteFichas
import app.balootv.escritorio.inicio.Tipo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * La clave de MDBList de la persona, cifrada como las de los servicios (DPAPI) y en su mismo almacén. No va en los
 * diseños guardados, ni en `ajustes.json`, ni en ningún registro, y nunca se enseña. Si no se puede descifrar (otro
 * usuario, otro PC), es como si no hubiera: hay que escribirla otra vez. Si no se puede cifrar, [guardar] lanza y no
 * queda nada a medias.
 */
class ClaveMdblistGuardada(private val almacen: AlmacenCifrado) : AlmacenClaveMdblist {
    override suspend fun leer(): String? = withContext(Dispatchers.IO) { almacen.texto(Secretos.MDBLIST)?.takeIf { it.isNotBlank() } }

    override suspend fun guardar(clave: String) = withContext(Dispatchers.IO) { almacen.guardar(Secretos.MDBLIST, clave) }

    override suspend fun quitar() = withContext(Dispatchers.IO) { almacen.borrar(Secretos.MDBLIST) }
}

/**
 * La clave de MDBList en uso: al arrancar se lee la guardada, y desde Ajustes se pone (comprobada antes) o se quita.
 * Nunca se enseña ni se registra.
 */
class MdblistEnUso(
    private val almacen: AlmacenClaveMdblist,
    private val notas: NotasWebs,
    private val cliente: ClienteMdblist,
) {
    val estado: StateFlow<EstadoMdblist> get() = notas.estado

    suspend fun cargar() {
        notas.cargar()
        notas.ponerClave(almacen.leer())
    }

    /** Comprueba lo [escrito] y, si vale, lo guarda cifrado y lo pone en uso; si no, devuelve por qué. */
    suspend fun probar(escrito: String): String? =
        ClaveMdblist.probar(escrito, cliente::comprobar, almacen).also { motivo -> if (motivo == null) notas.ponerClave(ClaveMdblist.limpiar(escrito)) }

    suspend fun quitar() {
        almacen.quitar()
        notas.ponerClave(null)
    }
}

/**
 * Lo que hay para la vista previa de los carteles. [ejemplos]: los del cartel grande; null, ninguno sirve. [titulos]: los
 * que han llegado para el Inicio de ejemplo. [completa]: ya no llegan más.
 */
data class MuestraCarteles(val ejemplos: EjemplosCarteles?, val titulos: List<TituloDeEjemplo>, val completa: Boolean)

/**
 * Los títulos de ejemplo de la pantalla Carteles: los de la muestra fija ([TitulosDeMuestra]), reales y siempre los
 * mismos. Su ficha sale de donde las del Inicio (guardada un día en disco) y lo que lleva escrito su cartel se pide
 * como para cualquier cartel. Primero los del cartel grande, que no esperan a los demás. Sin conexión y sin nada
 * guardado no hay muestra, y la vista previa deja su hueco: nunca se inventa un título. Misma regla que la tele y el móvil.
 */
class BuscadorDeEjemplos(
    private val titulos: FuenteFichas,
    private val datos: DatosCarteles,
    private val logos: LogosPlataforma,
    private val ambito: CoroutineScope,
) {
    private val _muestra = MutableStateFlow<MuestraCarteles?>(null)

    /** Null mientras se buscan los primeros. */
    val muestra: StateFlow<MuestraCarteles?> = _muestra.asStateFlow()

    private var trabajo: Job? = null
    private var region = RegionEnUso.actual

    /** Al entrar en Carteles. Si ya están todos no hace nada; si la otra vez no llegó ninguno, se vuelve a probar. */
    @Synchronized
    fun pedir() {
        // Los de otra región llevan sus títulos y sus carteles.
        if (region != RegionEnUso.actual) {
            region = RegionEnUso.actual
            trabajo?.cancel()
            trabajo = null
            _muestra.value = null
        }
        if (trabajo?.isActive == true) return
        val antes = _muestra.value
        if (antes != null && antes.completa && antes.titulos.size == TitulosDeMuestra.TODOS.size) return
        trabajo = ambito.launch {
            val primeros = antes?.takeIf { it.ejemplos != null } ?: delCartel().also { _muestra.value = it }
            _muestra.value = conElResto(primeros)
        }
    }

    /** Con otra clave de MDBList las notas de la muestra ya no valen: se piden otra vez. */
    @Synchronized
    fun renovar() {
        trabajo?.cancel()
        trabajo = null
        _muestra.value = null
        pedir()
    }

    private suspend fun delCartel(): MuestraCarteles {
        val cinco = completar(TitulosDeMuestra.PARA_TI.take(TitulosDeMuestra.DEL_CARTEL))
        return MuestraCarteles(EjemplosCarteles.elegir(cinco), cinco.filter { it.sirve }, completa = false)
    }

    private suspend fun conElResto(antes: MuestraCarteles): MuestraCarteles {
        // Si de los primeros no llegó ninguno no hay conexión ni nada guardado, y no se espera a pedir el resto.
        if (antes.titulos.isEmpty()) return antes.copy(completa = true)
        val ya = antes.titulos.map { it.item.id }.toSet()
        val delCartel = TitulosDeMuestra.PARA_TI.take(TitulosDeMuestra.DEL_CARTEL).map { it.id }.toSet()
        val demas = completar(TitulosDeMuestra.TODOS.distinct().filter { it.id !in ya && it.id !in delCartel })
        return antes.copy(titulos = antes.titulos + demas.filter { it.sirve }, completa = true)
    }

    /** De pocos en pocos y cada uno con su plazo: si uno tarda, salen los demás. */
    private suspend fun completar(lista: List<TituloDeMuestra>): List<TituloDeEjemplo> = coroutineScope {
        val turnos = Semaphore(A_LA_VEZ)
        lista.map { t -> async { turnos.withPermit { withTimeoutOrNull(ESPERA_MS) { runCatching { completar(t) }.getOrNull() } } } }.awaitAll().filterNotNull()
    }

    private suspend fun completar(t: TituloDeMuestra): TituloDeEjemplo? = coroutineScope {
        val titulo = titulos.ficha(if (t.tipo == TipoFila.SERIE) Tipo.SERIE else Tipo.PELICULA, t.tmdb)?.titulo ?: return@coroutineScope null
        val item = TituloCartel.de(t.tipo, t.tmdb, titulo.ids.imdb)
        val plataforma = async { runCatching { logos.de(t.tipo, t.tmdb) }.getOrNull()?.let { "${Catalogo.IMAGENES}/w92${it.logo}" } }
        val ya = LoSabido.ahora(item, CON_TODO, datos)
        // Si lo que falta tarda y sin ello ya vale, sale con lo que se sabe.
        val sabido = (if (ya.falta) withTimeoutOrNull(ESPERA_DATOS_MS) { LoSabido.pedir(item, CON_TODO, datos) } else null)
            ?: ya.takeUnless { it.falta } ?: return@coroutineScope null.also { plataforma.cancel() }
        // El premio, el declarado en la lista: es verdad y no depende de que nadie conteste.
        TituloDeEjemplo(
            item, titulo.titulo, titulo.cartel, sabido.ficha, sabido.nota ?: sabido.webs[WebNota.IMDB]?.div(10), plataforma.await(), sabido.webs,
            premio = t.premio, fondo = titulo.fondo,
        )
    }

    private companion object {
        const val ESPERA_MS = 8_000L
        const val ESPERA_DATOS_MS = 4_500L
        const val A_LA_VEZ = 3

        /** Lo más que puede llevar un cartel: con esto se sabe todo lo que cualquier opción vaya a necesitar. */
        val CON_TODO = OpcionesCarteles(
            EstiloCartel.ESENCIAL, AspectoCartel(arte = ArteCartel.LOGOTIPO, ano = true, nota = NotaEnCartel.CADA), webs = WebNota.entries.toSet(),
        )
    }
}
