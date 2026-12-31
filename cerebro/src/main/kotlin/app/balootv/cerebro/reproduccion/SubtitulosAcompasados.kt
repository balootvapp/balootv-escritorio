package app.balootv.cerebro.reproduccion

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Dónde caen los subtítulos que se ven: lo movido a mano ([retrasoMs]) y la [correccion] que llevan. */
data class ColocacionSubtitulos(val retrasoMs: Long = 0, val correccion: CorreccionSubtitulos? = null) {
    /** La hora de los subtítulos que toca en la [posicionUs] del vídeo. */
    fun enSubtitulosUs(posicionUs: Long): Long = (posicionUs - retrasoMs * 1_000).let { correccion?.enSubtitulosUs(it) ?: it }

    /** Lo mismo para mpv, que los mueve y luego los lleva a otro ritmo ([ritmo]). */
    val totalMs: Long get() = retrasoMs + (correccion?.desplazamientoMs ?: 0)
    val ritmo: Double get() = correccion?.ritmo ?: 1.0
}

/** Lo medido de los subtítulos de fuera de un vídeo. Es de un vídeo y una copia: con otra se empieza de nuevo. */
class SubtitulosAcompasados(val duracionMs: Long) {

    data class Medida(val alineacion: Alineacion?, val alcance: AlcanceSubtitulos) {
        val fueraDeAlcance: Boolean get() = alcance == AlcanceSubtitulos.CORTO || alcance == AlcanceSubtitulos.IMPOSIBLE

        /** No son para esta copia: van a saltos, o no llegan al final o lo pasan. */
        val noValen: Boolean get() = fueraDeAlcance || alineacion?.veredicto == VeredictoAlineacion.NO_CUADRA

        /** Se sabe que valen: van a compás (o se corrigen) y llegan al final. Sin relojes, basta lo que duran. */
        fun valen(hayRelojes: Boolean): Boolean =
            !fueraDeAlcance && if (hayRelojes) alineacion?.vaACompas == true else alcance == AlcanceSubtitulos.BIEN
    }

    /** Los relojes que hay, los de fuera por su dirección; null, aún no se han pedido. */
    @Volatile var relojes: Map<String, RelojSubtitulos>? = null

    /** Ya se han pedido los de fuera, o no hacen falta porque el vídeo trae una pista de texto. */
    @Volatile var sinPedirMas = false

    /** Los de [relojes] que son pistas de imagen del vídeo. No dicen del todo cuándo aparece cada línea y pueden llevar solo rótulos. */
    @Volatile var deImagen: Set<String> = emptySet()
    private val medidas = ConcurrentHashMap<String, Medida>()
    private val correcciones = ConcurrentHashMap<String, CorreccionSubtitulos>()

    fun medida(clave: String): Medida? = medidas[clave]

    /** Mide los de [horas] y lo da por bueno. */
    fun medir(clave: String, horas: DoubleArray): Medida = apuntar(clave, probar(clave, horas))

    fun apuntar(clave: String, medida: Medida): Medida = medida.also { medidas[clave] = it }

    /** Mide los de [horas] sin apuntarlo. Uno de los relojes puede ser el que se mide, que consigo mismo cuadra siempre: ese no cuenta. */
    fun probar(clave: String, horas: DoubleArray): Medida {
        val otros = relojes.orEmpty().filterKeys { it != clave }
        val alineacion = if (otros.isEmpty()) null else AlineacionSubtitulos.conRelojes(otros.values.toList(), horas).let {
            if (it.veredicto != VeredictoAlineacion.NO_CUADRA || deImagen.isEmpty()) it else segunLosDeFuera(otros.filterKeys { k -> k !in deImagen }.values, horas) ?: it
        }
        return Medida(alineacion, AlineacionSubtitulos.alcance(horas, duracionMs, alineacion?.correccion))
    }

    /** Lo que desdice a una pista de imagen que no encaja, que es uno de esta misma copia o dos de otras que los den por buenos. Si no, null. */
    private fun segunLosDeFuera(relojes: Collection<RelojSubtitulos>, horas: DoubleArray): Alineacion? {
        val (suyos, ajenos) = relojes.partition { it.casa }
        fun van(de: List<RelojSubtitulos>) = AlineacionSubtitulos.conRelojes(de, horas).takeIf { it.vaACompas }
        return van(suyos) ?: ajenos.takeIf { a -> a.size > 1 && a.all { AlineacionSubtitulos.alinear(it.horas, horas).vaACompas } }?.let(::van)
    }

    /** Pone la corrección de los de [clave], si la tienen. Lo puesto a mano se ajusta a ella en [DesfaseSubtitulos.trasCorregir]. */
    fun corregir(clave: String): CorreccionSubtitulos? {
        val medida = medidas[clave] ?: return null
        val c = medida.alineacion?.correccion?.takeUnless { medida.fueraDeAlcance } ?: return null
        correcciones[clave] = c
        return c
    }

    /** La que llevan puesta los de [clave]; null, ninguna. */
    fun correccion(clave: String): CorreccionSubtitulos? = correcciones[clave]
}

/**
 * Los subtítulos de fuera que no están hechos para la copia que suena se miden contra las pistas de subtítulos del propio vídeo y, si no
 * trae o son de imagen y no encajan, contra uno o dos de fuera en inglés. Si van adelantados o atrasados, se corrigen; si no cuadran y los puso la app, se pasa a otros que sí. Los que eligió la persona se corrigen, pero nunca se
 * cambian. Es lo de Android TV (`PlayerRuntimeControllerAcompasar.kt`, 02f2db69 y 4435d87e), igual para Android y Windows, que solo ponen
 * lo que sale de aquí. Uno por reproductor.
 *
 * [bajar]: el texto de unos, o null si no se puede. [registrar]: lo que se ha medido, para el registro.
 */
class Acompasador(private val bajar: suspend (SubtituloExterno) -> String?, private val registrar: (String) -> Unit = {}) {

    @Volatile private var mirados: SubtitulosAcompasados? = null

    /** Otro vídeo u otra copia: lo medido era del anterior. */
    fun otroVideo() { mirados = null }

    /** La corrección que llevan ahora unos; null, ninguna, o son del vídeo. */
    fun correccion(s: SubtituloExterno?): CorreccionSubtitulos? = s?.let { mirados?.correccion(it.url) }

    /**
     * Mide los que se ven. Al volver, [correccion] ya dice la suya. Devuelve otros si hay que ponerlos en su lugar, ya medidos y corregidos.
     *
     * [externos]: todos los que han llegado, de donde salen los relojes. [otros]: los completos del idioma que se busca que se pueden
     * poner, del mejor al peor. [sePuedenCambiar]: si los puso la app y siguen puestos. [delVideo]: las pistas de subtítulos del vídeo que
     * suena ([TrozosDelVideo]), que se piden una vez por vídeo y solo si hacen falta.
     */
    suspend fun mirar(
        puestos: SubtituloExterno, externos: List<SubtituloExterno>, copia: CopiaQueSuena, duracionMs: Long,
        otros: () -> List<SubtituloExterno>, sePuedenCambiar: () -> Boolean, delVideo: suspend () -> List<PistaDelMkv>? = { null },
    ): SubtituloExterno? = try {
        medirYEscoger(puestos, duracionMs, otros, sePuedenCambiar, Relojes({ relojesDelVideo(delVideo, duracionMs) }, { bajarRelojes(externos, copia, duracionMs) }))
    } catch (c: CancellationException) {
        throw c
    } catch (e: Exception) {
        // Sin poder medir se quedan como vienen.
        registrar("no se pudo medir id=${puestos.id.corto()}: ${e.javaClass.simpleName}")
        null
    }

    /** De dónde salen los relojes cuando hacen falta: los [delVideo] y los [deFuera]. */
    private class Relojes(val delVideo: suspend () -> List<RelojesDelVideo.Reloj>, val deFuera: suspend () -> Map<String, RelojSubtitulos>)

    private suspend fun medirYEscoger(
        puestos: SubtituloExterno, duracionMs: Long, otros: () -> List<SubtituloExterno>, sePuedenCambiar: () -> Boolean, relojes: Relojes,
    ): SubtituloExterno? {
        // Los de esta misma copia ya van bien, los de una descarga no tienen con qué medirse y unos forzados tienen pocas líneas.
        if (duracionMs <= 0 || puestos.casaCopia || puestos.fuente == null || SubtitulosAMano.esForzadoDeFuera(puestos)) return null
        val estos = mirados ?: SubtitulosAcompasados(duracionMs).also { mirados = it }
        val medida = estos.medida(puestos.url) ?: run {
            medir(estos, puestos.url, horas(puestos) ?: return null, relojes)
        }
        val correccion = estos.corregir(puestos.url)
        registrar(
            "id=${puestos.id.corto()} relojes=${estos.relojes?.size} ${medida.alineacion?.veredicto} ${medida.alcance} " +
                "ritmo=${correccion?.ritmo} despl=${correccion?.desplazamientoMs}",
        )
        if (correccion != null || !medida.noValen || !sePuedenCambiar()) return null
        // Solo se cambian unos completos del idioma que se busca por otros iguales.
        val lista = otros()
        if (lista.none { it.url == puestos.url }) return null
        for (s in lista.filter { it.url != puestos.url }.take(OTROS_MAXIMOS)) {
            if (!s.casaCopia && !vale(s, estos, relojes)) continue
            if (mirados !== estos || !sePuedenCambiar()) return null
            // Ya se han medido para escogerlos: salen corregidos desde la primera línea.
            val suya = estos.corregir(s.url)
            registrar("cambiado id=${puestos.id.corto()} por id=${s.id.corto()} ritmo=${suya?.ritmo} despl=${suya?.desplazamientoMs}")
            return s
        }
        return null
    }

    /** Mide [horas], primero con lo que diga el propio vídeo. Los de fuera se bajan si no trae nada o si, siendo de imagen, con ella no van a compás. */
    private suspend fun medir(estos: SubtitulosAcompasados, clave: String, horas: DoubleArray, de: Relojes): SubtitulosAcompasados.Medida {
        if (estos.relojes == null) {
            val delVideo = de.delVideo()
            estos.sinPedirMas = delVideo.any { !it.deImagen }
            estos.relojes = delVideo.withIndex().associate { (i, r) -> "video$i" to r.reloj }
            estos.deImagen = if (estos.sinPedirMas) emptySet() else estos.relojes.orEmpty().keys
        }
        if (!estos.relojes.isNullOrEmpty()) {
            val medida = withContext(Dispatchers.Default) { estos.probar(clave, horas) }
            if (estos.sinPedirMas || medida.alineacion?.let { it.vaACompas || it.correccion != null } == true) return estos.apuntar(clave, medida)
        }
        if (!estos.sinPedirMas) {
            // Se apunta al acabar: si a mitad se eligen otros, esto se corta y los siguientes tienen que poder pedirlos.
            val deFuera = de.deFuera()
            estos.relojes = estos.relojes.orEmpty() + deFuera
            estos.sinPedirMas = true
        }
        return withContext(Dispatchers.Default) { estos.medir(clave, horas) }
    }

    private suspend fun relojesDelVideo(delVideo: suspend () -> List<PistaDelMkv>?, duracionMs: Long): List<RelojesDelVideo.Reloj> {
        val pistas = delVideo()
        val relojes = withContext(Dispatchers.Default) { RelojesDelVideo.de(pistas.orEmpty(), duracionMs) }
        registrar("del vídeo: ${pistas?.size ?: "sin leer"} pistas, relojes=${relojes.map { "${it.idioma}${if (it.deImagen) "/imagen" else ""}:${it.reloj.horas.size}" }}")
        return relojes
    }

    private suspend fun vale(s: SubtituloExterno, estos: SubtitulosAcompasados, relojes: Relojes): Boolean {
        val medida = estos.medida(s.url) ?: medir(estos, s.url, horas(s) ?: return false, relojes)
        return medida.valen(hayRelojes = !estos.relojes.isNullOrEmpty())
    }

    /** Uno o dos en inglés de la copia que suena o de otras de su mismo origen. Los que no son de ella, de publicaciones distintas. */
    private suspend fun bajarRelojes(externos: List<SubtituloExterno>, copia: CopiaQueSuena, duracionMs: Long): Map<String, RelojSubtitulos> {
        val salida = LinkedHashMap<String, RelojSubtitulos>()
        val yaEstan = mutableSetOf<String>()
        var pedidos = 0
        for (s in RelojesSubtitulos.escoger(externos, copia)) {
            if (pedidos >= RelojesSubtitulos.MAXIMO * 2 || salida.size >= RelojesSubtitulos.MAXIMO) break
            val suya = RelojesSubtitulos.publicacion(s)
            if (!s.casaCopia && suya in yaEstan) continue
            pedidos++
            val horas = horas(s) ?: continue
            val alcance = AlineacionSubtitulos.alcance(horas, duracionMs)
            if (horas.size < RelojesSubtitulos.LINEAS || alcance == AlcanceSubtitulos.CORTO || alcance == AlcanceSubtitulos.IMPOSIBLE) continue
            yaEstan += suya
            salida[s.url] = RelojSubtitulos(s.casaCopia, horas)
        }
        return salida
    }

    private var bajados = 0

    /** Las horas a las que habla cada línea de [s], o null si no se pudo bajar. */
    private suspend fun horas(s: SubtituloExterno): DoubleArray? {
        // Los proveedores castigan las peticiones seguidas.
        if (s.fichero == null && bajados++ > 0) delay(SubtitulosDeFuera.PAUSA_MS)
        val texto = bajar(s) ?: return null
        return withContext(Dispatchers.Default) { AlineacionSubtitulos.horas(HorasSubtitulos.lineas(texto)) }
    }

    /** Alguna fuente pone la dirección como identificador, y al registro no va. */
    private fun String.corto() = if ("://" in this) "(dirección)" else this

    companion object {
        /** Otros que se prueban como mucho si los puestos no valen. */
        const val OTROS_MAXIMOS = 3

        /** Los ya leídos están en [carpeta], y los demás se bajan a ella. */
        fun conCliente(cliente: ClienteSubtitulos, carpeta: File, registrar: (String) -> Unit = {}) = Acompasador(
            { s ->
                (s.fichero?.takeIf { File(it).isFile } ?: SubtitulosDeFuera.bajar(cliente, s, carpeta))
                    ?.let { ruta -> withContext(Dispatchers.IO) { runCatching { File(ruta).readText(Charsets.UTF_8) }.getOrNull() } }
            },
            registrar,
        )
    }
}
