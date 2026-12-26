package app.balootv.cerebro.reproduccion

import kotlinx.coroutines.delay
import java.text.Normalizer

/**
 * Lo de fuera, ordenado y leído (regla común de subtítulos, puntos 3 y 5).
 *
 * Orden: primero los que casan con la copia que suena (por la huella, si el proveedor la marca, o por el nombre de la
 * publicación frente al del fichero), luego los marcados como de España, luego por el puesto de su fuente en Ajustes
 * y, dentro de cada fuente, en el orden del proveedor (que no da valoración ni descargas). Entre los igual de buenos
 * se turnan las fuentes ([intercalar]). Lo que no se va a ofrecer (marcado automático, o latino por el nombre), al final.
 * Como en la tele (`OrdenSubtitulos.kt`).
 *
 * Lectura: se bajan los primeros [MAXIMO] de ese orden, uno tras otro y separados (los proveedores castigan con 429), y
 * se lee su texto con [LecturaSubtitulos]. Lo que no se pudo bajar queda sin lectura y no se pone solo.
 */
object SubtitulosDeFuera {
    const val MAXIMO = 5
    const val PAUSA_MS = 250L
    /** Tras tantos fallos al bajar se deja de pedir (un 429 no se arregla insistiendo). */
    const val FALLOS_MAXIMOS = 2

    // Los códigos con que el proveedor dice «español de España» y no español a secas (el addon usa `spn`).
    private val DE_ESPANA = setOf("spn", "es-es", "spa-es")

    /**
     * Si la etiqueta dice que es de España: va delante de los que solo dicen «español», porque solo se leen los
     * primeros y uno de España que llegaba más atrás ni se miraba.
     */
    fun deEspana(idioma: String?): Boolean = idioma?.trim()?.lowercase()?.replace('_', '-') in DE_ESPANA

    /**
     * [fuentes]: los nombres de las fuentes de subtítulos en el orden de Ajustes; a igualdad gana la de más arriba. Sin
     * [fuentes], el orden en que llegan en [externos] (el cliente ya los junta en el orden de Ajustes). Cada uno sale
     * con su [SubtituloExterno.casaCopia] y su [SubtituloExterno.puesto].
     */
    fun ordenar(externos: List<SubtituloExterno>, fichero: String?, fuentes: List<String> = emptyList()): List<SubtituloExterno> {
        val orden = fuentes.ifEmpty { externos.mapNotNull { it.fuente }.distinct() }
        val ordenados = externos
            .map { s ->
                val puesto = orden.indexOf(s.fuente).let { if (it < 0) orden.size else it }
                s.copy(casaCopia = s.casaHuella || mismaPublicacion(s.publicacion, fichero), puesto = puesto)
            }
            .withIndex()
            .sortedWith(compareBy({ noSeOfrece(it.value) }, { !it.value.casaCopia }, { !deEspana(it.value.idioma) }, { it.value.puesto }, { it.index }))
            .map { it.value }
        return intercalar(ordenados, { listOf(noSeOfrece(it), it.casaCopia, deEspana(it.idioma)) }) { it.fuente }
    }

    /** Lo que ya se sabe que no vale sin leerlo: marcado automático, o latino por el nombre. Ni se lee ni se ofrece. */
    private fun noSeOfrece(s: SubtituloExterno): Boolean = s.automaticaProveedor || s.latino

    /**
     * Los ya leídos que valen como castellano, de mejor a peor: el que casa con la copia, el que su texto dice
     * castellano antes que el que no lo deja claro, el marcado como de España, el de la fuente de más arriba y, si no,
     * el orden en que vienen. Entre los igual de buenos se turnan las fuentes, para que una sola no se lleve todos los
     * huecos de la lista.
     */
    fun repartir(buenos: List<SubtituloExterno>): List<SubtituloExterno> {
        val claro = { s: SubtituloExterno -> s.lectura?.variante == Variante.CASTELLANO }
        val ordenados = buenos.sortedWith(compareBy({ !it.casaCopia }, { !claro(it) }, { !deEspana(it.idioma) }, { it.puesto }))
        return intercalar(ordenados, { listOf(it.casaCopia, claro(it), deEspana(it.idioma)) }) { it.fuente }
    }

    /**
     * Reparte los huecos entre fuentes: [lista] ya va ordenada por nivel de calidad ([nivel]) y, dentro de cada nivel,
     * por el puesto de su fuente. En cada nivel se toma uno de cada fuente por turno (la de más arriba primero), luego
     * el segundo de cada una, y así. Lo mejor sigue siendo lo primero y un nivel peor nunca adelanta a uno mejor.
     */
    fun <T> intercalar(lista: List<T>, nivel: (T) -> Any, fuente: (T) -> String?): List<T> {
        val salida = ArrayList<T>(lista.size)
        var i = 0
        while (i < lista.size) {
            val n = nivel(lista[i])
            var j = i
            while (j < lista.size && nivel(lista[j]) == n) j++
            val porFuente = lista.subList(i, j).groupBy(fuente).values.map { ArrayDeque(it) }
            while (porFuente.any { it.isNotEmpty() }) porFuente.forEach { g -> g.removeFirstOrNull()?.let(salida::add) }
            i = j
        }
        return salida
    }

    /**
     * Baja y lee los primeros [maximo] de [ordenados] con [bajar]; [guardar] recibe cada texto leído y devuelve dónde
     * quedó (para darle al reproductor el fichero y no volver a bajarlo), o null para dejar la URL. [yaBajado] da el
     * texto si ya está guardado de antes (no se pide otra vez). Tras [FALLOS_MAXIMOS] fallos se deja de pedir.
     * [avance] recibe la lista tras cada uno, para quien no puede esperar al final. Devuelve la lista entera, con la
     * lectura en los que se pudieron leer.
     */
    suspend fun leer(
        ordenados: List<SubtituloExterno>,
        bajar: suspend (String) -> String?,
        guardar: (SubtituloExterno, String) -> String? = { _, _ -> null },
        maximo: Int = MAXIMO,
        yaBajado: (SubtituloExterno) -> String? = { null },
        avance: (List<SubtituloExterno>) -> Unit = {},
    ): List<SubtituloExterno> {
        val lista = ordenados.toMutableList()
        var pedidos = 0
        var fallos = 0
        for (i in lista.indices) {
            val s = lista[i]
            if (i >= maximo || fallos >= FALLOS_MAXIMOS) break
            if (noSeOfrece(s)) continue
            val guardado = yaBajado(s)
            val texto = guardado ?: run {
                if (pedidos++ > 0) delay(PAUSA_MS)
                runCatching { bajar(s.url) }.getOrNull()
            }
            if (texto == null) {
                fallos++
                continue
            }
            lista[i] = s.copy(lectura = LecturaSubtitulos.leer(texto), fichero = guardar(s, texto))
            avance(lista.toList())
        }
        return lista
    }

    /**
     * Todo de una vez, para el móvil, Windows y las descargas: pregunta al proveedor con el nombre y el tamaño del
     * fichero, ordena, baja y lee, y guarda cada texto leído en [carpeta] (`<id>.srt`, en UTF-8; si ya estaba, no se
     * baja otra vez). Cualquier fallo es «no hay». [avance]: lo que hay hasta ahora (ver [leer]).
     */
    suspend fun preparar(
        cliente: ClienteSubtitulos,
        imdb: String,
        temporada: Int?,
        episodio: Int?,
        fichero: String?,
        tamano: Long?,
        carpeta: java.io.File?,
        avance: (List<SubtituloExterno>) -> Unit = {},
        /** Las descargas: se espera a todas las fuentes (ver [ClienteSubtitulos.buscar]). */
        sinPrisa: Boolean = false,
    ): List<SubtituloExterno> = try {
        val lista = ordenar(cliente.buscar(imdb, temporada, episodio, fichero, tamano, sinPrisa), fichero)
        avance(lista)
        fun enCarpeta(s: SubtituloExterno) = carpeta?.let { java.io.File(it, s.id.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".srt") }
        leer(
            lista,
            { cliente.texto(it) },
            { s, texto ->
                enCarpeta(s)?.let { f ->
                    runCatching {
                        if (!f.isFile) {
                            f.parentFile.mkdirs()
                            f.writeText(texto, Charsets.UTF_8)
                        }
                        f.path
                    }.getOrNull()
                }
            },
            yaBajado = { s -> enCarpeta(s)?.takeIf { it.isFile }?.let { runCatching { it.readText(Charsets.UTF_8) }.getOrNull() } },
            avance = avance,
        )
    } catch (c: kotlinx.coroutines.CancellationException) {
        throw c
    } catch (_: Exception) {
        emptyList()
    }

    /**
     * Borra los subtítulos leídos que quedaron en [carpeta] de otras veces: solo sirven mientras se ve el título,
     * y sin limpiar la carpeta crecía sin fin. Se llama al arrancar; solo lo de más de un día, por si otro BalooTV
     * abierto a la vez (el de desarrollo y el instalado) acaba de bajar uno. Las subcarpetas no se tocan.
     */
    fun vaciar(carpeta: java.io.File, ahoraMs: Long = System.currentTimeMillis()) {
        carpeta.listFiles()?.filter { it.isFile && ahoraMs - it.lastModified() > UN_DIA_MS }?.forEach { runCatching { it.delete() } }
    }

    private const val UN_DIA_MS = 24L * 60 * 60 * 1000

    /** Un `.srt` ya en el aparato (el de una descarga): se lee para saber qué es. */
    fun local(ruta: String): SubtituloExterno? {
        val f = java.io.File(ruta)
        val texto = runCatching { f.readText(Charsets.UTF_8) }.getOrNull() ?: return null
        return SubtituloExterno("local", f.toURI().toString(), "spa", lectura = LecturaSubtitulos.leer(texto), fichero = f.path)
    }

    private val PISTA = Regex("""_track\d+_\[\w+]$""")
    private val EXTENSION = Regex("""\.(mkv|mp4|avi|m4v|webm|ts|srt)$""")
    private val RESOLUCION = Regex("""\b(2160p|1080p|720p|480p|4k)\b""")
    private val ORIGEN = Regex("""\b(web-?dl|webrip|bluray|blu-ray|bdrip|brrip|remux|hdtv|dvdrip)\b""")

    /**
     * El subtítulo se hizo para esta publicación: el mismo nombre, o el mismo grupo con la misma resolución y origen.
     * Sin nombre de un lado, no se sabe (false).
     */
    fun mismaPublicacion(publicacion: String?, fichero: String?): Boolean {
        val a = limpiar(publicacion ?: return false)
        val b = limpiar(fichero ?: return false)
        if (a.isEmpty() || b.isEmpty()) return false
        if (plano(a) == plano(b)) return true
        val grupoA = grupo(a) ?: return false
        if (grupoA != grupo(b)) return false
        val resA = RESOLUCION.find(a)?.value
        val resB = RESOLUCION.find(b)?.value
        val origenA = ORIGEN.find(a)?.value?.replace("-", "")
        val origenB = ORIGEN.find(b)?.value?.replace("-", "")
        return resA == resB && origenA == origenB && resA != null
    }

    private fun limpiar(t: String): String =
        Normalizer.normalize(t.trim().lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
            .replace(EXTENSION, "").replace(PISTA, "")

    private fun plano(t: String) = t.replace(Regex("[^a-z0-9]+"), " ").trim()

    // «…H.264-NTb» → «ntb»; sin guion al final, no hay grupo.
    private fun grupo(t: String): String? = Regex("""-([a-z0-9]+)$""").find(t.replace(Regex("""\s+"""), "."))?.groupValues?.get(1)
}
