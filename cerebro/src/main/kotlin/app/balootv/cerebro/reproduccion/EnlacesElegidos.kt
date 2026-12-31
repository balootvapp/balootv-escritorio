package app.balootv.cerebro.reproduccion

import app.balootv.cerebro.idioma.IdiomaContenido
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Un enlace elegido a mano en «Cambiar enlace», con lo que dice de él su publicación ([texto], [grupo]) y cuándo sonó por primera vez
 * ([en], en ms).
 */
@Serializable
data class EnlaceElegido(val url: String, val texto: String? = null, val grupo: String? = null, val en: Long = 0)

/**
 * El enlace que la persona eligió a mano para cada película o episodio, para seguir con él la próxima vez (Android TV, 2e52f399). Dura
 * [VIDA_MS] desde que sonó. Cada idioma del contenido tiene el suyo.
 *
 * La dirección puede llevar la clave de la persona, así que [leer] y [escribir] tienen que cifrarla. Lo que no se pueda leer se olvida.
 */
class EnlacesElegidos(
    private val leer: () -> String?,
    private val escribir: (String) -> Unit,
    private val ahora: () -> Long = System::currentTimeMillis,
) {
    private val json = Json { ignoreUnknownKeys = true }

    /** Lo último elegido, al final. */
    private val todos: MutableStateFlow<Map<String, EnlaceElegido>> by lazy {
        MutableStateFlow(runCatching { leer()?.let { json.decodeFromString<Map<String, EnlaceElegido>>(it) } }.getOrNull().orEmpty())
    }

    /** Cambia cada vez que se recuerda o se olvida uno, para la ficha. Se consulta con [de]. */
    val cambios: StateFlow<Map<String, EnlaceElegido>> get() = todos.asStateFlow()

    private fun clave(video: String, contenido: IdiomaContenido) = "$video:${contenido.name}"

    private fun vale(e: EnlaceElegido) = ahora() - e.en in 0..VIDA_MS

    /** El de [video] (`PeticionReproduccion.clave`), si se eligió hace menos de una semana. */
    fun de(video: String, contenido: IdiomaContenido): EnlaceElegido? = todos.value[clave(video, contenido)]?.takeIf(::vale)

    @Synchronized
    fun recordar(video: String, contenido: IdiomaContenido, e: EnlaceElegido) {
        val quedan = LinkedHashMap(todos.value.filterValues(::vale))
        quedan.remove(clave(video, contenido))
        quedan[clave(video, contenido)] = e.copy(en = ahora())
        while (quedan.size > MAXIMO) quedan.remove(quedan.keys.first())
        poner(quedan)
    }

    /** Se olvida el de [video] si es [url]; con [url] null, sea el que sea. */
    @Synchronized
    fun olvidar(video: String, contenido: IdiomaContenido, url: String? = null) {
        val clave = clave(video, contenido)
        val suyo = todos.value[clave] ?: return
        if (url == null || suyo.url == url) poner(todos.value - clave)
    }

    /** Ha sonado [url] en [video] sin elegirla a mano: si se recordaba otra, ya no vale. */
    fun suena(video: String, contenido: IdiomaContenido, url: String) {
        if (todos.value[clave(video, contenido)]?.url.let { it != null && it != url }) olvidar(video, contenido)
    }

    private fun poner(nuevos: Map<String, EnlaceElegido>) {
        todos.value = nuevos
        runCatching { escribir(json.encodeToString<Map<String, EnlaceElegido>>(nuevos)) }
    }

    companion object {
        const val VIDA_MS = 7 * 24 * 60 * 60 * 1000L
        private const val MAXIMO = 300
    }
}

/**
 * El enlace que se está abriendo en un reproductor, para saber cuándo se recuerda. Un enlace elegido a mano se guarda una sola vez, con
 * su primera imagen, y el que pone la app no se guarda nunca. Sin [almacen] no recuerda nada.
 */
class EnlaceEnCurso(private val almacen: EnlacesElegidos?) {
    private var pendiente: EnlaceElegido? = null

    /** Si ya se ha visto algo de lo que se abre. */
    var conImagen = false
        private set

    /** Empieza a abrirse otro vídeo. [aMano], si es un enlace que se acaba de tocar en la lista. Al reintentar el mismo sigue contando. */
    fun abre(url: String?, aMano: EnlaceElegido? = null) {
        conImagen = false
        pendiente = aMano ?: pendiente?.takeIf { it.url == url }
    }

    fun conImagen(video: String, contenido: IdiomaContenido, url: String?) {
        if (conImagen || url == null) return
        conImagen = true
        val e = pendiente
        pendiente = null
        if (e?.url == url) almacen?.recordar(video, contenido, e) else almacen?.suena(video, contenido, url)
    }

    /** [url] no se ha podido abrir. Si ya había dado imagen, es un corte y se sigue recordando. */
    fun falla(video: String, contenido: IdiomaContenido, url: String?) {
        if (!conImagen && url != null) almacen?.olvidar(video, contenido, url)
    }

    /** La persona lo ha apartado («No es este título» o «No está en castellano»): no se recuerda, ni ahora ni después. */
    fun apartado(video: String, contenido: IdiomaContenido, url: String?) {
        pendiente = null
        if (url != null) almacen?.olvidar(video, contenido, url)
    }
}
