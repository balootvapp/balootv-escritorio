package app.balootv.escritorio.ui.tema

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import app.balootv.cerebro.textos.Catalogo
import app.balootv.cerebro.textos.Frases

/** El catálogo de textos con el que está pintada la ventana. Los textos se piden a [Frases]; esto solo hace que se vuelvan a pedir. */
val LocalCatalogo = staticCompositionLocalOf<Catalogo> { Frases.enUso.value }

/**
 * La raíz de lo que se pinta en cada ventana. Al cambiar de idioma se vuelve a pintar entero [contenido], porque es un local estático,
 * sin perder por dónde iba cada pantalla.
 */
@Composable
fun EnElIdiomaEnUso(contenido: @Composable () -> Unit) {
    val catalogo by Frases.enUso.collectAsState()
    CompositionLocalProvider(LocalCatalogo provides catalogo, content = contenido)
}
