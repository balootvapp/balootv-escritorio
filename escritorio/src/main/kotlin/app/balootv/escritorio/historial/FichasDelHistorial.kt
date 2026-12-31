package app.balootv.escritorio.historial

import app.balootv.cerebro.catalogo.TituloEspanol
import app.balootv.cerebro.idioma.RegionContenido
import app.balootv.cerebro.idioma.enUnaRegion
import app.balootv.escritorio.datos.FicheroJson
import app.balootv.escritorio.inicio.FuenteFichas
import app.balootv.escritorio.inicio.Titulo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import java.io.File
import java.time.Duration
import java.time.Instant

/** El nombre y las imágenes de un título en el idioma de una región, como los da TMDB. */
@Serializable
data class FichaGuardada(val nombre: String, val cartel: String? = null, val fondo: String? = null, val enMs: Long = 0)

/**
 * Los nombres y los carteles del historial, que pueden ser cientos: se piden a TMDB una vez y se guardan en este PC, un fichero por
 * región (`historial-titulos.json`). Hay que tenerlos todos, y no solo los que se ven, porque se busca por nombre.
 */
class FichasDelHistorial(carpeta: File, private val tmdb: FuenteFichas, private val ahora: () -> Instant = Instant::now) {
    private val ficheros = RegionContenido.TODAS.associateWith {
        FicheroJson(File(carpeta, it.fichero("historial-titulos.json")), MapSerializer(String.serializer(), FichaGuardada.serializer())) { emptyMap() }
    }

    suspend fun leer(region: RegionContenido): Map<String, FichaGuardada> = withContext(Dispatchers.IO) { ficheros.getValue(region).leer() }

    /** Pide las que falten de [titulos], por tandas y en su orden. [alLlegar] recibe todas las sabidas cada vez que llega una tanda. */
    suspend fun completar(titulos: List<Titulo>, region: RegionContenido, alLlegar: (Map<String, FichaGuardada>) -> Unit) = enUnaRegion(region) {
        val fichero = ficheros.getValue(region)
        val sabidas = leer(region)
        val faltan = titulos.filter { it.ids.tmdb != null && !reciente(sabidas[it.clave]) }
        for (tanda in faltan.chunked(TANDA)) {
            val llegadas = coroutineScope {
                tanda.map { t -> async { tmdb.ficha(t.tipo, t.ids.tmdb!!)?.takeUnless { it.incompleta }?.titulo?.let { t.clave to it } } }.awaitAll()
            }.filterNotNull().associate { (clave, f) -> clave to FichaGuardada(f.titulo, f.cartel, f.fondo, ahora().toEpochMilli()) }
            if (llegadas.isEmpty()) continue
            alLlegar(withContext(Dispatchers.IO) { fichero.cambiar { it + llegadas } })
        }
    }

    private fun reciente(f: FichaGuardada?) = f != null && Duration.between(Instant.ofEpochMilli(f.enMs), ahora()) < DURA

    companion object {
        private const val TANDA = 20
        private val DURA: Duration = Duration.ofDays(60)

        /** [t] con el nombre y las imágenes de su ficha; un nombre en japonés no sustituye al que había. */
        fun enSuIdioma(t: Titulo, f: FichaGuardada?): Titulo {
            if (f == null) return t
            val nombre = f.nombre.takeIf { it.isNotBlank() }?.let { TituloEspanol.elegir(it, t.titulo.ifBlank { null }) } ?: t.titulo
            return t.copy(titulo = nombre, cartel = f.cartel, fondo = f.fondo)
        }
    }
}
