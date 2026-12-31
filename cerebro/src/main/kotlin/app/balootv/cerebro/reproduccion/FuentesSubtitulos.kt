package app.balootv.cerebro.reproduccion

import app.balootv.cerebro.addons.PlantillaFuente
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.textos.Frases
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Una fuente de subtítulos instalada: [direccion] es la base a la que se pregunta (sin `/manifest.json`) y [nombre] el
 * que da su manifiesto. De una fuente de fuera solo se usan los subtítulos: ni catálogos ni fichas.
 */
data class FuenteSubtitulos(val direccion: String, val nombre: String, val propio: String = "") {
    /** Como se enseña: el nombre que le puso el usuario ([propio]) o, sin él, el suyo. Por dentro manda [nombre]. */
    val visible: String get() = propio.ifBlank { if (deSerie && nombre == FuentesSubtitulos.DE_SERIE.nombre) Frases.fuentes.deSerie else nombre }
    val deSerie: Boolean get() = FuentesSubtitulos.misma(direccion, FuentesSubtitulos.DE_SERIE.direccion)
}

/** Lo que contestó la dirección del manifiesto al pedirlo. */
sealed interface RespuestaManifiesto {
    data class Cuerpo(val texto: String) : RespuestaManifiesto
    /** Contestó con un código de error HTTP. */
    data class Error(val codigo: Int) : RespuestaManifiesto
    /** No contestó (sin conexión, tiempo agotado, nombre que no existe). */
    data object SinRespuesta : RespuestaManifiesto
}

/** Lo que pasa al intentar añadir una dirección como fuente de subtítulos. */
sealed interface ComprobacionSubtitulos {
    data class Anadida(val fuente: FuenteSubtitulos) : ComprobacionSubtitulos
    data class NoDaSubtitulos(val nombre: String) : ComprobacionSubtitulos
    data class SinConfigurar(val nombre: String) : ComprobacionSubtitulos
    /** Da enlaces (aunque también dé subtítulos) o lleva la clave de un servicio: va en Ajustes, Fuentes. */
    data class DeEnlaces(val nombre: String) : ComprobacionSubtitulos
    data object NoEsDireccion : ComprobacionSubtitulos
    data object NoResponde : ComprobacionSubtitulos
    data object NoEsFuente : ComprobacionSubtitulos
    data object Repetida : ComprobacionSubtitulos
}

/** Lo que pasa al quitar una: [Hecho] con la lista que queda, o [Unica] si era la única (no se quita). */
sealed interface QuitarSubtitulos {
    data class Hecho(val lista: List<FuenteSubtitulos>) : QuitarSubtitulos
    data class Unica(val nombre: String) : QuitarSubtitulos
}

/**
 * Las fuentes de subtítulos que se pueden añadir y quitar (regla común en `docs/ajustes-comunes.md` de la
 * raíz). La regla y los textos se copiaron a mano de la tele (`ComprobacionFuente` y `GestorFuentes`):
 * se pide el manifiesto y entra si declara subtítulos; la única no se quita; sin ninguna vuelve la
 * de serie. Guardar la lista es cosa de cada app; aquí solo cómo se escribe y se lee.
 */
object FuentesSubtitulos {

    /** La que trae la app. Se guarda con este nombre y se lee con el de `Frases.fuentes.deSerie`. Su nombre no dice el del proveedor: en la app no se nombran addons ni webs. */
    val DE_SERIE = FuenteSubtitulos("https://opensubtitles-v3.strem.io", "Fuente de serie")

    /** La lista de una instalación nueva. */
    val DE_FABRICA: List<FuenteSubtitulos> = listOf(DE_SERIE)

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /**
     * La dirección del manifiesto a partir de lo que se pega: admite `stremio://`, con o sin `/manifest.json`, con
     * barra final y con espacios alrededor. Null si no es una dirección web. Como en la tele.
     */
    fun normalizar(texto: String): String? {
        var t = texto.trim()
        if (t.isEmpty() || t.any { it.isWhitespace() }) return null
        if (t.startsWith("stremio://", ignoreCase = true)) t = "https://" + t.substring("stremio://".length)
        if (!t.startsWith("https://", ignoreCase = true) && !t.startsWith("http://", ignoreCase = true)) return null
        val host = t.substringAfter("://").substringBefore('/').substringBefore('?')
        if (host.isBlank() || '.' !in host && !host.startsWith("localhost")) return null
        return base(t) + "/manifest.json"
    }

    /**
     * La base a la que se pregunta: sin `/manifest.json`, sin barra final y sin la parte de `?` (las fuentes llevan su
     * configuración en la ruta). El protocolo y el sitio, en minúsculas; la ruta tal cual (puede llevar una clave).
     */
    fun base(direccion: String): String {
        val t = direccion.trim().substringBefore('?').trimEnd('/').removeSuffix("/manifest.json").trimEnd('/')
        val protocolo = t.substringBefore("://", "")
        if (protocolo.isEmpty()) return t
        val resto = t.substringAfter("://")
        val sitio = resto.substringBefore('/')
        return protocolo.lowercase() + "://" + sitio.lowercase() + resto.removePrefix(sitio)
    }

    fun misma(a: String, b: String): Boolean = base(a) == base(b)

    /** El sitio de una dirección, para enseñarla sin la ruta (puede llevar una clave). */
    fun sitio(direccion: String): String =
        // Sin `URI`: una ruta con el hueco de una clave (`{torbox}`) no es una URI válida y se quedaría sin sitio.
        Regex("^[a-z][a-z0-9+.-]*://(?:[^@/?#]*@)?([^/:?#]+)").find(base(direccion))?.groupValues?.get(1)
            ?.removePrefix("www.")?.takeIf { it.isNotBlank() } ?: Frases.fuentes.fuente

    /** La segunda línea de cada fuente en la lista. */
    fun detalle(f: FuenteSubtitulos): String = if (f.deSerie) Frases.fuentes.vieneConBalooTV else sitio(f.direccion)

    /** El manifiesto de lo pegado, recompuesto si llegó partido en varias líneas ([PlantillaFuente.leerPegado]). */
    private fun pegada(texto: String): String? = normalizar(PlantillaFuente.leerPegado(texto).singleOrNull() ?: texto)

    /** Antes de ir a la red: si no es una dirección o ya está. Null si hay que pedir el manifiesto. */
    fun antesDeLaRed(texto: String, actuales: List<FuenteSubtitulos>): ComprobacionSubtitulos? {
        val manifiesto = pegada(texto) ?: return ComprobacionSubtitulos.NoEsDireccion
        // Con el hueco de la clave de un servicio (`{torbox}`…) es de enlaces: ni se guarda ni se pregunta.
        if (PlantillaFuente.lleva(manifiesto)) return ComprobacionSubtitulos.DeEnlaces(sitio(manifiesto))
        return if (actuales.any { misma(it.direccion, manifiesto) }) ComprobacionSubtitulos.Repetida else null
    }

    /** El veredicto con lo que contestó el manifiesto de [direccion]. */
    fun juzgar(direccion: String, respuesta: RespuestaManifiesto): ComprobacionSubtitulos = when (respuesta) {
        RespuestaManifiesto.SinRespuesta -> ComprobacionSubtitulos.NoResponde
        // Contesta, pero no con un manifiesto (una web normal, un 404).
        is RespuestaManifiesto.Error ->
            if (respuesta.codigo in 400..499) ComprobacionSubtitulos.NoEsFuente else ComprobacionSubtitulos.NoResponde
        is RespuestaManifiesto.Cuerpo -> juzgarManifiesto(direccion, respuesta.texto)
    }

    private fun juzgarManifiesto(direccion: String, texto: String): ComprobacionSubtitulos {
        val m = runCatching { json.parseToJsonElement(texto) }.getOrNull() as? JsonObject
            ?: return ComprobacionSubtitulos.NoEsFuente
        val id = m.texto("id")
        if (id.isNullOrBlank()) return ComprobacionSubtitulos.NoEsFuente
        val nombre = m.texto("name")?.trim()?.takeIf { it.isNotEmpty() } ?: sitio(direccion)
        val configurar = ((m["behaviorHints"] as? JsonObject)?.get("configurationRequired") as? JsonPrimitive)?.booleanOrNull == true
        val recursos = (m["resources"] as? JsonArray)?.mapNotNull { r ->
            (r as? JsonPrimitive)?.contentOrNull ?: (r as? JsonObject)?.texto("name")
        }.orEmpty()
        // Como en Android TV (`ComprobacionFuente.enSubtitulos`): la que da enlaces y subtítulos se manda a
        // Fuentes aunque pida configurarse; la que da enlaces y no subtítulos, «no da subtítulos».
        return when {
            configurar && "stream" !in recursos -> ComprobacionSubtitulos.SinConfigurar(nombre)
            recursos.isEmpty() -> ComprobacionSubtitulos.NoEsFuente
            "subtitles" !in recursos -> ComprobacionSubtitulos.NoDaSubtitulos(nombre)
            "stream" in recursos -> ComprobacionSubtitulos.DeEnlaces(nombre)
            else -> ComprobacionSubtitulos.Anadida(FuenteSubtitulos(base(direccion), nombre))
        }
    }

    /** Todo el paso de añadir: lo de antes de la red, pedir el manifiesto con [pedir] y juzgarlo. No guarda nada. */
    suspend fun comprobar(
        texto: String,
        actuales: List<FuenteSubtitulos>,
        pedir: suspend (String) -> RespuestaManifiesto,
    ): ComprobacionSubtitulos {
        antesDeLaRed(texto, actuales)?.let { return it }
        val manifiesto = pegada(texto)!!
        val respuesta = runCatching { pedir(manifiesto) }.getOrElse {
            if (it is kotlinx.coroutines.CancellationException) throw it
            RespuestaManifiesto.SinRespuesta
        }
        return juzgar(manifiesto, respuesta)
    }

    /** Pide un manifiesto con [http] (bloquea: llamarlo fuera del hilo principal). */
    fun pedirCon(http: OkHttpClient, agente: String = "BalooTV"): (String) -> RespuestaManifiesto {
        // Con tiempo para la petición entera: el cliente de Windows solo lo tiene por lectura, y «Comprobando…» no acababa.
        val corto = http.newBuilder().callTimeout(ClienteSubtitulos.LIMITE_MS, java.util.concurrent.TimeUnit.MILLISECONDS).build()
        return { url -> pedirUna(corto, url, agente) }
    }

    private fun pedirUna(http: OkHttpClient, url: String, agente: String): RespuestaManifiesto =
        runCatching {
            http.newCall(Request.Builder().url(url).header("User-Agent", agente).build()).execute().use { r ->
                if (r.isSuccessful) RespuestaManifiesto.Cuerpo(r.body?.string().orEmpty()) else RespuestaManifiesto.Error(r.code)
            }
        }.getOrDefault(RespuestaManifiesto.SinRespuesta)

    /** [lista] con [nueva] al final, si no estaba ya. */
    fun anadir(lista: List<FuenteSubtitulos>, nueva: FuenteSubtitulos): List<FuenteSubtitulos> =
        if (lista.any { misma(it.direccion, nueva.direccion) }) lista else lista + nueva

    /** Quita la de [direccion]; la única no se quita. Una que no está no cambia nada. */
    fun quitar(lista: List<FuenteSubtitulos>, direccion: String): QuitarSubtitulos {
        val esta = lista.firstOrNull { misma(it.direccion, direccion) } ?: return QuitarSubtitulos.Hecho(lista)
        if (lista.none { !misma(it.direccion, direccion) }) return QuitarSubtitulos.Unica(esta.visible)
        return QuitarSubtitulos.Hecho(lista.filterNot { misma(it.direccion, direccion) })
    }

    /**
     * [lista] con la de [direccion] un puesto más arriba ([paso] -1) o más abajo (1). La primera no sube ni la última
     * baja, y una que no está no cambia nada.
     */
    fun mover(lista: List<FuenteSubtitulos>, direccion: String, paso: Int): List<FuenteSubtitulos> {
        val i = lista.indexOfFirst { misma(it.direccion, direccion) }
        val j = i + paso.coerceIn(-1, 1)
        if (i < 0 || j == i || j !in lista.indices) return lista
        return lista.toMutableList().apply { add(j, removeAt(i)) }
    }

    /** [lista] con lo [escrito] como nombre de la de [direccion]; vacío o igual que el suyo, vuelve al suyo. */
    fun nombrar(lista: List<FuenteSubtitulos>, direccion: String, escrito: String): List<FuenteSubtitulos> = lista.map { f ->
        if (misma(f.direccion, direccion)) f.copy(propio = app.balootv.cerebro.fuentes.NombresPropios.propio(escrito, f.nombre)) else f
    }

    val SUBIR: String get() = Frases.ajustes.subir
    val BAJAR: String get() = Frases.ajustes.bajar
    /** La línea que explica el orden, solo con más de una fuente. */
    fun textoOrden(lista: List<FuenteSubtitulos>, contenido: IdiomaContenido): String? =
        Frases.contenido(contenido).ordenSubtitulos.takeIf { lista.size > 1 }

    /** Sin ninguna, vuelve la de serie. */
    fun reponer(lista: List<FuenteSubtitulos>): List<FuenteSubtitulos> = lista.ifEmpty { DE_FABRICA }

    /** La lista para guardarla (JSON: `[{"direccion":…,"nombre":…}]`). */
    fun codificar(lista: List<FuenteSubtitulos>): String = buildJsonArray {
        lista.forEach { f -> add(buildJsonObject {
            put("direccion", f.direccion); put("nombre", f.nombre)
            if (f.propio.isNotBlank()) put("propio", f.propio)
        }) }
    }.toString()

    /**
     * La lista guardada. Sin nada (instalación nueva o versión anterior), vacía o estropeada, vuelve la de serie; lo
     * que no es una dirección web se descarta y las repetidas salen una vez.
     */
    fun leer(guardado: String?): List<FuenteSubtitulos> {
        if (guardado.isNullOrBlank()) return DE_FABRICA
        val lista = runCatching { json.parseToJsonElement(guardado) }.getOrNull() as? JsonArray ?: return DE_FABRICA
        return limpiar(lista.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            FuenteSubtitulos(o.texto("direccion") ?: return@mapNotNull null, o.texto("nombre").orEmpty(), o.texto("propio").orEmpty())
        })
    }

    /** Lo leído de donde sea (ver [leer]): solo direcciones web, sin repetidas y, si no queda ninguna, la de serie. */
    fun limpiar(lista: List<FuenteSubtitulos>): List<FuenteSubtitulos> = reponer(
        lista.filter { normalizar(it.direccion) != null }
            .map { f -> FuenteSubtitulos(base(f.direccion), f.nombre.ifBlank { sitio(f.direccion) }, f.propio) }
            .distinctBy { it.direccion },
    )

    fun texto(c: ComprobacionSubtitulos): String = when (c) {
        is ComprobacionSubtitulos.Anadida -> Frases.fuentes.anadidaDeSubtitulos(c.fuente.nombre)
        is ComprobacionSubtitulos.NoDaSubtitulos -> Frases.fuentes.noDaSubtitulos(c.nombre)
        is ComprobacionSubtitulos.SinConfigurar ->
            Frases.fuentes.sinConfigurar(c.nombre)
        ComprobacionSubtitulos.NoEsDireccion -> Frases.fuentes.noEsDireccionWeb
        ComprobacionSubtitulos.NoResponde -> Frases.fuentes.noRespondeComprueba
        ComprobacionSubtitulos.NoEsFuente -> Frases.fuentes.noEsFuenteValida
        ComprobacionSubtitulos.Repetida -> Frases.fuentes.yaLaTenias
        is ComprobacionSubtitulos.DeEnlaces -> Frases.fuentes.esDeEnlaces(c.nombre)
    }

    fun texto(u: QuitarSubtitulos.Unica): String = Frases.fuentes.unicaDeSubtitulos(u.nombre)

    private fun JsonObject.texto(clave: String): String? = (this[clave] as? JsonPrimitive)?.contentOrNull
}
