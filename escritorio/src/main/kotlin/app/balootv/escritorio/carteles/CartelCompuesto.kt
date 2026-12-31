package app.balootv.escritorio.carteles

import app.balootv.cerebro.carteles.ContenidoCartel
import app.balootv.cerebro.carteles.FichasCarteles
import app.balootv.cerebro.carteles.LuzCartel
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.key.Keyer
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.request.SuccessResult
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image

/** Un cartel para componer a [ancho] píxeles; es lo que se le pide a Coil en vez de una dirección. */
data class CartelAPintar(val contenido: ContenidoCartel, val ancho: Int)

/**
 * Hace la imagen de un cartel con estilo: baja su imagen y su logotipo por la caché de siempre, lo pinta todo junto
 * ([PintorCartel]) y entrega una sola imagen, que Coil guarda en memoria como cualquier otra. Como en la tele.
 */
class CartelCompuesto(
    private val dato: CartelAPintar, private val opciones: Options, private val coil: ImageLoader, private val fichas: FichasCarteles?,
) : Fetcher {

    override suspend fun fetch(): FetchResult = coroutineScope {
        val c = dato.contenido
        val alto = dato.ancho * 3 / 2
        val imagen = c.imagen?.let { async { leer(it, dato.ancho, alto) } }
        val logo = c.logo?.let { async { runCatching { leer(it, dato.ancho, dato.ancho) }.getOrNull() } }
        val fondo = imagen?.await()
        val letras = logo?.await()
        val hecho = turno.withPermit {
            withContext(Dispatchers.Default) {
                val pintor = pintor()
                val luz = when {
                    fondo == null -> LuzCartel.SIN_IMAGEN
                    else -> fichas?.luz(c.imagen.orEmpty()) { pintor.luzDe(fondo) } ?: pintor.luzDe(fondo)
                }
                pintor.pintar(c, fondo, letras, luz, dato.ancho, alto)
            }
        }
        // Con el logotipo que no ha llegado sale el nombre escrito, pero no se guarda: la próxima vez se vuelve a probar.
        ImageFetchResult(hecho.asImage(shareable = c.logo == null || letras != null), isSampled = false, dataSource = DataSource.DISK)
    }

    /** Solo para componer: fuera de la caché de memoria, que guarda el cartel ya hecho. */
    private suspend fun leer(direccion: String, ancho: Int, alto: Int): Image {
        val r = coil.execute(ImageRequest.Builder(opciones.context).data(direccion).size(ancho, alto).memoryCachePolicy(CachePolicy.DISABLED).build())
        return when (r) {
            is SuccessResult -> Image.makeFromBitmap(r.image.toBitmap())
            is ErrorResult -> throw r.throwable
        }
    }

    /** [fichas]: donde se guarda la luz de cada imagen, para no calcularla dos veces. */
    class Factoria(private val fichas: () -> FichasCarteles?) : Fetcher.Factory<CartelAPintar> {
        override fun create(data: CartelAPintar, options: Options, imageLoader: ImageLoader): Fetcher =
            CartelCompuesto(data, options, imageLoader, fichas())
    }

    class Clave : Keyer<CartelAPintar> {
        override fun key(data: CartelAPintar, options: Options): String = "${data.contenido.clave}|${data.ancho}"
    }

    private companion object {
        /** Dos a la vez, como las decodificaciones: el resto de los núcleos, para la interfaz. */
        val turno = Semaphore(2)
        @Volatile private var hecho: PintorCartel? = null
        fun pintor(): PintorCartel = hecho ?: synchronized(this) { hecho ?: PintorCartel().also { hecho = it } }
    }
}
