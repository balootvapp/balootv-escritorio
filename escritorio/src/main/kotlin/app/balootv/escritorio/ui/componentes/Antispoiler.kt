package app.balootv.escritorio.ui.componentes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
 * difuminada. Visto o empezado, [url] tal cual.
 */
@Composable
fun imagenSinVer(url: String?, sinVer: Boolean): Any? {
    val contexto: PlatformContext = LocalPlatformContext.current
    return remember(url, sinVer) {
        if (url == null || !sinVer) url else ImageRequest.Builder(contexto).data(url).transformations(Antispoiler).build()
    }
}

/** Tres pasadas de caja con un radio proporcional al ancho: se adivina la escena, no lo que pasa. */
object Antispoiler : Transformation() {
    override val cacheKey: String = "sin-ver-3x"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = input.width
        val h = input.height
        if (w <= 0 || h <= 0) return input
        val info = ImageInfo.makeN32Premul(w, h)
        val px = input.readPixels(info, w * 4, 0, 0) ?: return input
        difuminar(px, w, h, radio(w))
        return Bitmap().apply {
            allocPixels(info)
            installPixels(info, px, w * 4)
        }
    }

    /** El radio para una imagen de [ancho] píxeles: una vigésima parte, y al menos 4. */
    fun radio(ancho: Int): Int = maxOf(4, ancho / 20)

    /**
     * Difumina en el sitio [px] (4 bytes por píxel, en cualquier orden de canales: cada canal va aparte) con [pasadas]
     * de caja separables, que juntas se parecen a una gaussiana. Lógica pura: se prueba sin imagen.
     */
    fun difuminar(px: ByteArray, w: Int, h: Int, radio: Int, pasadas: Int = 3) {
        val tmp = ByteArray(px.size)
        repeat(pasadas) {
            pasada(px, tmp, w, h, radio, horizontal = true)
            pasada(tmp, px, w, h, radio, horizontal = false)
        }
    }

    private fun pasada(origen: ByteArray, destino: ByteArray, w: Int, h: Int, radio: Int, horizontal: Boolean) {
        val largo = if (horizontal) w else h
        val lineas = if (horizontal) h else w
        val suma = IntArray(4)
        for (l in 0 until lineas) {
            fun i(pos: Int) = 4 * (if (horizontal) l * w + pos else pos * w + l)
            // Ventana deslizante: se suma el que entra y se resta el que sale (los bordes se repiten).
            suma.fill(0)
            for (k in -radio..radio) {
                val j = i(k.coerceIn(0, largo - 1))
                for (c in 0..3) suma[c] += origen[j + c].toInt() and 0xFF
            }
            val n = 2 * radio + 1
            for (pos in 0 until largo) {
                val d = i(pos)
                for (c in 0..3) destino[d + c] = ((suma[c] + n / 2) / n).toByte()
                val sale = i((pos - radio).coerceIn(0, largo - 1))
                val entra = i((pos + radio + 1).coerceIn(0, largo - 1))
                for (c in 0..3) suma[c] += (origen[entra + c].toInt() and 0xFF) - (origen[sale + c].toInt() and 0xFF)
            }
        }
    }
}
