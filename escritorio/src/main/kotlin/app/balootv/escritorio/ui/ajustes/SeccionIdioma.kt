package app.balootv.escritorio.ui.ajustes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import app.balootv.cerebro.ajustes.TamanoLetra
import app.balootv.cerebro.idioma.IdiomaAplicacion
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.textos.Frases

/**
 * Ajustes › Idioma: el de la aplicación y el del contenido, cada uno por separado, con lo que cambia debajo. Se nota al momento. Si las
 * fuentes puestas pueden no tener ese audio, se dice debajo, una vez por idioma.
 */
@Composable
internal fun SeccionIdioma(e: EstadoAjustes) {
    val a by e.guardados.collectAsState()
    val idiomas = a.idiomas()
    val t = Frases.ajustes
    DisposableEffect(Unit) { onDispose(e::olvidarAvisoIdioma) }
    Explicacion(t.explicaIdioma)
    GrupoAjustes {
        val original = idiomas.delContenido == IdiomaContenido.VERSION_ORIGINAL
        // Con el texto en Muy grande, a la derecha solo cabe el nombre corto. Abierto, siempre van enteros.
        val enCorto = TamanoLetra.de(a.tamanoLetra) == TamanoLetra.MUY_GRANDE
        FilaDesplegable(
            e, t.idiomaDeLaAplicacion, IdiomaAplicacion.entries.map(t::nombreIdioma), idiomas.deLaAplicacion.ordinal,
            if (original) t.queCambiaLaAplicacionEnOriginal else t.queCambiaLaAplicacion,
            valor = t.idiomaEnCorto(idiomas.deLaAplicacion).takeIf { enCorto },
        ) { e.idiomaAplicacion(IdiomaAplicacion.entries[it]) }
        FilaDesplegable(
            e, t.comoVerElContenido, IdiomaContenido.entries.map(t::nombreDelContenido), idiomas.delContenido.ordinal, t.queCambiaElContenido,
            valor = t.contenidoEnCorto(idiomas.delContenido).takeIf { enCorto },
        ) { e.idiomaContenido(IdiomaContenido.entries[it]) }
    }
    AvisoIdioma(e)
}

@Composable
internal fun AvisoIdioma(e: EstadoAjustes) {
    e.avisoIdioma?.let { Box(Modifier.padding(horizontal = MARGEN_TEXTO)) { Estado(it.texto) } }
}

/** Las opciones de un paso de la bienvenida, todas a la vista, con la elegida marcada. */
@Composable
internal fun OpcionesDeIdioma(opciones: List<String>, elegida: Int, onElegir: (Int) -> Unit) {
    GrupoAjustes { opciones.forEachIndexed { i, texto -> Opcion(texto, i == elegida, null) { onElegir(i) } } }
}
