package app.balootv.escritorio.ui.componentes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.balootv.cerebro.carteles.ContenidoCartel
import app.balootv.cerebro.carteles.EjemploCartel
import app.balootv.cerebro.carteles.EstiloCartel
import app.balootv.cerebro.carteles.EtiquetaCartel
import app.balootv.cerebro.carteles.OpcionesCarteles
import app.balootv.cerebro.carteles.TituloDeEjemplo
import app.balootv.cerebro.carteles.VistoEnCartel
import app.balootv.cerebro.textos.Frases
import app.balootv.escritorio.carteles.CartelAPintar
import app.balootv.escritorio.carteles.LocalCarteles
import app.balootv.escritorio.modelo.InsigniaPlataforma
import app.balootv.escritorio.ui.tema.LocalCatalogo
import app.balootv.escritorio.ui.tema.Colores
import app.balootv.escritorio.ui.tema.Medidas
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.crossfade

/**
 * Un cartel de la vista previa de Ajustes › Catálogo › «Carteles»: el título real [titulo] pintado como dice [o], en el
 * estado de [caso] (a medias, visto, en Mi lista, novedad…). Lo que lleva escrito ya se sabe, así que sale de una vez
 * y, al cambiar una opción, pasa de una imagen a otra sin volver al hueco. Sin [titulo] (aún no ha llegado, o no hay
 * conexión ni nada guardado) queda su hueco. [grande]: el de la izquierda de la pantalla, con la imagen a más
 * resolución. No se pulsa: no abre nada.
 */
@Composable
fun CartelDeEjemplo(
    titulo: TituloDeEjemplo?, caso: EjemploCartel, o: OpcionesCarteles, ancho: Dp, modifier: Modifier = Modifier, grande: Boolean = false,
) {
    val forma = RoundedCornerShape(if (grande) 14.dp else 8.dp)
    var entrada by remember { mutableStateOf(false) }
    Box(
        modifier.width(ancho).height(ancho * 1.5f).clip(forma)
            // La Entrada tiene dos muescas por las que se ve lo de detrás.
            .background(if (entrada) Color.Transparent else Colores.TARJETA)
            .then(if (titulo != null) Modifier.semantics { contentDescription = Frases.carteles.deEjemplo(titulo.nombre) } else Modifier),
    ) {
        if (titulo == null) return@Box
        val conClave = LocalCarteles.current.datos.conClave()
        val visto = caso == EjemploCartel.VISTO
        val avance = remember(titulo, caso) { titulo.avance(caso) }
        val tamano = if (grande) IMAGEN_GRANDE else IMAGEN_NORMAL
        val base = remember(titulo.cartel, tamano) { titulo.cartel?.replace("/$IMAGEN_NORMAL/", "/$tamano/") }
        val compuesto = remember(titulo, caso, o, conClave, tamano, LocalCatalogo.current) {
            if (o.talCual) null
            else ContenidoCartel.de(
                titulo.nombre, titulo.serie, base, titulo.fichaDe(caso), titulo.nota, avance, visto, o, titulo.webs, conClave,
                premio = titulo.premioDe(caso), tamanoImagen = tamano,
            )
        }
        // Sin su imagen (sin red y sin haberla bajado nunca), el cartel de siempre y no un hueco.
        var fallido by remember(compuesto) { mutableStateOf(false) }
        val contenido = compuesto.takeUnless { fallido }
        var pintado by remember { mutableStateOf(false) }
        entrada = contenido?.estilo == EstiloCartel.ENTRADA && pintado
        val anchoPx = with(LocalDensity.current) { ancho.roundToPx() }
        val anterior = remember { arrayOfNulls<MemoryCache.Key>(1) }
        if (contenido != null) {
            val contexto = LocalPlatformContext.current
            val peticion = remember(contenido, anchoPx) {
                ImageRequest.Builder(contexto).data(CartelAPintar(contenido, anchoPx)).crossfade(150).placeholderMemoryCacheKey(anterior[0]).build()
            }
            AsyncImage(
                model = peticion, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                onSuccess = { anterior[0] = it.result.memoryCacheKey; pintado = true },
                onError = { fallido = true },
            )
        } else if (base != null) {
            AsyncImage(
                base, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                colorFilter = if (visto && o.visto == VistoEnCartel.GRIS) FiltroGris else null,
            )
        }
        if (contenido == null || pintado) {
            MarcasDelCartel(
                // Las marcas están hechas para el cartel Normal de las filas: en uno mayor crecen en proporción.
                o = o, e = ancho / Medidas.ANCHO_CARTEL,
                logo = titulo.plataforma?.takeIf { o.plataforma }?.let { InsigniaPlataforma("", it) },
                vista = visto && o.visto == VistoEnCartel.MARCA,
                enLista = caso == EjemploCartel.EN_MI_LISTA && o.enMiLista,
                avance = avance.takeIf { o.porDondeVas },
                porSalir = contenido?.etiqueta == EtiquetaCartel.PROXIMAMENTE, bajan = contenido?.bajan == true,
                aLaIzquierda = contenido != null && o.marcasALaIzquierda,
            )
        }
    }
}

private const val IMAGEN_NORMAL = "w342"
private const val IMAGEN_GRANDE = "w780"
