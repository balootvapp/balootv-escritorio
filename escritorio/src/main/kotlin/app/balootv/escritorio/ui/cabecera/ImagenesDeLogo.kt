package app.balootv.escritorio.ui.cabecera

import app.balootv.cerebro.cabecera.TratoLogo
import app.balootv.cerebro.cabecera.ImagenesDeLogo
import app.balootv.cerebro.cabecera.LogoSabido
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import app.balootv.cerebro.carteles.ContenidoCartel
import app.balootv.cerebro.carteles.FichasCarteles
import app.balootv.escritorio.carteles.muestraDeLogo
import app.balootv.escritorio.modelo.Tarjeta
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.ColorFilter
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Surface
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * Los logotipos ya listos para pintar sobre la escena oscura: se bajan con el cargador de siempre, se mira una muestra
 * de sus píxeles con Skia ([TratoLogo]) y se guardan tal cual o pintados en blanco. Los que no se leerían no se guardan:
 * en su sitio sale el nombre. Los últimos [TOPE] en memoria; el disco es el del cargador.
 */
class ImagenesDeLogoSkia(
    private val cargador: () -> ImageLoader,
    private val contexto: PlatformContext = PlatformContext.INSTANCE,
    private val ambito: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : ImagenesDeLogo {
    private val enCurso = ConcurrentHashMap<String, Deferred<Boolean>>()

    private val memoria = Collections.synchronizedMap(object : LinkedHashMap<String, ImageBitmap>(TOPE, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?) = size > TOPE
    })

    /** Los que no se leerían, los últimos [TOPE_ILEGIBLES]. No va a disco: tras reiniciar se miran otra vez al traerlos. */
    private val ilegibles = Collections.synchronizedMap(object : LinkedHashMap<String, Unit>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Unit>?) = size > TOPE_ILEGIBLES
    })

    /** La imagen lista para pintar, si está en memoria. */
    fun imagen(url: String): ImageBitmap? = memoria[url]

    override fun enMemoria(url: String): Boolean = memoria.containsKey(url)

    override fun ilegible(url: String): Boolean = ilegibles.containsKey(url)

    override suspend fun cargar(url: String): Boolean = enCurso.computeIfAbsent(url) {
        ambito.async(start = CoroutineStart.LAZY) {
            try {
                val r = cargador().execute(ImageRequest.Builder(contexto).data(url).build()) as? SuccessResult ?: return@async false
                val bits = r.image.toBitmap()
                val logo = Image.makeFromBitmap(bits)
                when (TratoLogo.de(muestraDeLogo(logo))) {
                    TratoLogo.NOMBRE -> ilegibles[url] = Unit
                    TratoLogo.EN_BLANCO -> memoria[url] = enBlanco(bits)
                    TratoLogo.TAL_CUAL -> memoria[url] = logo.toComposeImageBitmap()
                }
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            } finally {
                enCurso.remove(url)
            }
        }
    }.await()

    private companion object {
        const val TOPE = 120
        const val TOPE_ILEGIBLES = 1_000

        /** La misma silueta, toda en blanco. */
        fun enBlanco(b: Bitmap): ImageBitmap {
            val lienzo = Surface.makeRasterN32Premul(b.width, b.height)
            Paint().use { p ->
                p.colorFilter = ColorFilter.makeBlend(0xFFFFFFFF.toInt(), BlendMode.SRC_IN)
                lienzo.canvas.drawImage(Image.makeFromBitmap(b), 0f, 0f, p)
            }
            return lienzo.makeImageSnapshot().toComposeImageBitmap()
        }
    }
}

/**
 * La dirección del logotipo de un título que no la trae (los del catálogo y de Buscar): sale de la ficha de su cartel,
 * la misma que usan los carteles con estilo, pedida una vez a TMDB y guardada días.
 */
class LogosDeFichas(private val fichasDeAhora: () -> FichasCarteles?) : LogosDeTitulo {
    private val fichas: FichasCarteles? get() = fichasDeAhora()

    private fun tipo(t: Tarjeta) = if (t.serie) "series" else "movie"

    private fun de(conImagenes: Boolean, logo: String?): LogoSabido = when {
        logo != null -> LogoSabido.Con(ContenidoCartel.direccion(logo, TAMANO))
        conImagenes -> LogoSabido.Sin
        else -> LogoSabido.NoSeSabe
    }

    override fun sabido(t: Tarjeta): LogoSabido =
        fichas?.sabida(t.id, t.imdb, tipo(t))?.let { de(it.conImagenes, it.logo) } ?: if (fichas == null) LogoSabido.Sin else LogoSabido.NoSeSabe

    override suspend fun de(t: Tarjeta): LogoSabido {
        val f = fichas ?: return LogoSabido.Sin
        val ficha = runCatching { f.ficha(t.id, t.imdb, tipo(t)) }.getOrNull() ?: return LogoSabido.NoSeSabe
        // Una ficha sin imágenes miradas no va a tenerlas por pedirla otra vez.
        return de(true, ficha.logo)
    }

    private companion object {
        /** El de los logotipos del Inicio y de la ficha: la misma imagen vale para todos. */
        const val TAMANO = "w500"
    }
}
