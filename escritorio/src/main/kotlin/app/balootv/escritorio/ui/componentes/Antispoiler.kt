package app.balootv.escritorio.ui.componentes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.balootv.cerebro.imagen.Difuminado
import coil3.PlatformContext
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.transformations
import coil3.size.Size
import coil3.transform.Transformation
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ImageInfo

/**
 * La imagen de un episodio que aún no se ha visto ni empezado, difuminada para que no destripe nada (como
 * la tele). Se difumina al decodificarla, fuera del hilo de la interfaz y una sola vez: Coil guarda en memoria la ya
 * difuminada. Visto o empezado, o con el ajuste apagado ([Antispoiler.activo]), [url] tal cual.
 */
@Composable
fun imagenSinVer(url: String?, sinVer: Boolean): Any? {
    val contexto: PlatformContext = LocalPlatformContext.current
    val difuminar = sinVer && Antispoiler.activo
    return remember(url, difuminar) {
        if (url == null || !difuminar) url else ImageRequest.Builder(contexto).data(url).transformations(Antispoiler).build()
    }
}

/** Tres pasadas de caja con un radio proporcional al ancho: se adivina la escena, no lo que pasa. */
object Antispoiler : Transformation() {
    /**
     * Ajustes › Configuración avanzada › «Difuminar los episodios sin ver», al día con lo guardado (lo pone el
     * programa al arrancar y al cambiarlo). Encendido de fábrica.
     */
    var activo by mutableStateOf(true)

    override val cacheKey: String = "sin-ver-3x"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = input.width
        val h = input.height
        if (w <= 0 || h <= 0) return input
        val info = ImageInfo.makeN32Premul(w, h)
        val px = input.readPixels(info, w * 4, 0, 0) ?: return input
        Difuminado.difuminar(px, w, h, Difuminado.radio(w))
        return Bitmap().apply {
            allocPixels(info)
            installPixels(info, px, w * 4)
        }
    }
}
