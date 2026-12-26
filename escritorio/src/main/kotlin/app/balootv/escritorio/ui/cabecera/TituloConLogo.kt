package app.balootv.escritorio.ui.cabecera

import app.balootv.cerebro.cabecera.ReglaHueco
import app.balootv.cerebro.cabecera.SucesoLogo
import app.balootv.cerebro.cabecera.HuecoTitulo
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.withTimeoutOrNull

/** Los logotipos ya mirados para la escena oscura (los pone `Programa`). */
val LocalImagenesDeLogo = staticCompositionLocalOf<ImagenesDeLogoSkia?> { null }

/** La precarga de los logotipos de los carteles de al lado (la pone `Programa`). */
val LocalPrecargaLogos = staticCompositionLocalOf<PrecargaLogos?> { null }

/**
 * El sitio del título: su logotipo, ya en memoria, o su nombre ([nombre]). Con [HuecoTitulo.Vacio] deja el sitio sin
 * nada, para que no se vea primero el nombre y luego el logotipo. Si la memoria ha soltado la imagen, el nombre.
 */
@Composable
fun TituloConLogo(hueco: HuecoTitulo, descripcion: String, alto: Dp, ancho: Dp, vacio: Dp, nombre: @Composable () -> Unit) {
    when (hueco) {
        HuecoTitulo.Vacio -> Spacer(Modifier.height(vacio))
        HuecoTitulo.Texto -> nombre()
        is HuecoTitulo.Logotipo -> {
            val imagen = LocalImagenesDeLogo.current?.imagen(hueco.url)
            if (imagen == null) nombre()
            else Image(imagen, descripcion, Modifier.heightIn(max = alto).widthIn(max = ancho), alignment = Alignment.BottomStart, contentScale = ContentScale.Fit)
        }
    }
}

/**
 * Lo que toca en el sitio del título de la ficha, con el mismo trato que en la cabecera: el logotipo de [url] tal cual o
 * en blanco si es oscuro, y el nombre si no se leería, si no llega en el plazo ([ReglaHueco.GRACIA_MS]) o si no tiene
 * ([url] null y [sabido]: ya se sabe que no lo trae). Mientras se sabe, el sitio vacío.
 */
@Composable
fun huecoDeFicha(url: String?, sabido: Boolean): HuecoTitulo {
    val imagenes = LocalImagenesDeLogo.current
    if (url == null) return if (sabido) HuecoTitulo.Texto else HuecoTitulo.Vacio
    if (imagenes == null) return HuecoTitulo.Texto
    var hueco by remember(url) {
        mutableStateOf(
            when {
                imagenes.enMemoria(url) -> HuecoTitulo.Logotipo(url)
                imagenes.ilegible(url) -> HuecoTitulo.Texto
                else -> HuecoTitulo.Vacio
            },
        )
    }
    if (hueco == HuecoTitulo.Vacio) LaunchedEffect(url) {
        val lista = withTimeoutOrNull(ReglaHueco.GRACIA_MS) { imagenes.cargar(url) } == true && imagenes.enMemoria(url)
        hueco = ReglaHueco.tras(hueco, if (lista) SucesoLogo.ImagenLista(url) else SucesoLogo.Fallo)
    }
    return hueco
}
