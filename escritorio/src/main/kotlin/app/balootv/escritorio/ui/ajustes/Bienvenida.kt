package app.balootv.escritorio.ui.ajustes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.balootv.cerebro.idioma.IdiomaAplicacion
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.textos.Frases
import app.balootv.escritorio.ui.componentes.BotonCristal
import app.balootv.escritorio.ui.tema.Colores
import app.balootv.escritorio.ui.tema.Escala
import app.balootv.escritorio.ui.tema.cristal
import app.balootv.escritorio.ui.tema.estilo

/** Los pasos de la bienvenida, los del móvil: los dos idiomas, lo que hace falta para reproducir y, al final, Trakt o SIMKL (opcional). */
enum class PasoBienvenida {
    IDIOMA_APLICACION, CONTENIDO, SERVICIO, FUENTES, TRAKT;

    val titulo: String
        get() = when (this) {
            IDIOMA_APLICACION -> Frases.bienvenida.queIdioma
            CONTENIDO -> Frases.bienvenida.comoVer
            SERVICIO -> Frases.bienvenida.tuServicio
            FUENTES -> Frases.bienvenida.tusFuentes
            TRAKT -> Frases.bienvenida.cuentaSiQuieres
        }

    val texto: String
        get() = when (this) {
            IDIOMA_APLICACION -> Frases.bienvenida.explicaIdioma
            CONTENIDO -> Frases.bienvenida.explicaContenido
            SERVICIO -> Frases.bienvenida.explicaServicio(app.balootv.cerebro.addons.ServicioIncluido.EN_BIENVENIDA)
            FUENTES -> "${TextosFuentes.QUE_SON_FUENTES} ${TextosFuentes.FUENTES_LUEGO}"
            TRAKT -> Frases.ventana.explicaCuentas
        }
}

/** El primer arranque: cinco pasos en una tarjeta de cristal sobre la escena. Se puede saltar; vuelve desde Ajustes. */
@Composable
fun Bienvenida(e: EstadoAjustes, onTerminar: () -> Unit) {
    var paso by remember { mutableStateOf(PasoBienvenida.entries.first()) }
    val guardados by e.guardados.collectAsState()
    LaunchedEffect(Unit) { e.comprobarClave() }
    // El aviso de las fuentes es del paso en que se eligió el idioma.
    LaunchedEffect(paso) { e.olvidarAvisoIdioma() }
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Colores.TARJETA, Colores.ESCENA))),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(32.dp).widthIn(max = 640.dp).fillMaxWidth()
                .cristal(RoundedCornerShape(28.dp), Colores.CRISTAL_OPACO).verticalScroll(rememberScrollState()).padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(Frases.bienvenida.configura, style = estilo(Escala.PIE_1, FontWeight.SemiBold), color = Colores.TEXTO_3)
            Text(Frases.bienvenida.paso(paso.ordinal + 1, PasoBienvenida.entries.size), style = estilo(Escala.PIE_2, FontWeight.SemiBold), color = Colores.TEXTO_3)
            Text(paso.titulo, style = estilo(Escala.TITULO_2, FontWeight.Bold))
            Text(paso.texto, style = estilo(Escala.CUERPO), color = Colores.TEXTO_2)
            Spacer(Modifier.padding(2.dp))
            when (paso) {
                PasoBienvenida.IDIOMA_APLICACION -> OpcionesDeIdioma(
                    IdiomaAplicacion.entries.map(Frases.ajustes::nombreIdioma), guardados.idiomas().deLaAplicacion.ordinal,
                ) { e.idiomaAplicacion(IdiomaAplicacion.entries[it]) }
                PasoBienvenida.CONTENIDO -> {
                    OpcionesDeIdioma(
                        IdiomaContenido.entries.map(Frases.ajustes::nombreDelContenido), e.contenidoSenalado(guardados).ordinal,
                    ) { e.idiomaContenido(IdiomaContenido.entries[it]) }
                    AvisoIdioma(e)
                }
                PasoBienvenida.SERVICIO -> SeccionServicio(e)
                PasoBienvenida.FUENTES -> SeccionFuentes(e)
                PasoBienvenida.TRAKT -> {
                    Text("Trakt", style = estilo(Escala.TITULAR, FontWeight.Bold))
                    SeccionTrakt(e)
                    Text("SIMKL", Modifier.padding(top = 10.dp), style = estilo(Escala.TITULAR, FontWeight.Bold))
                    SeccionSimkl(e)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (paso.ordinal > 0) BotonCristal(Frases.ventana.atras, { paso = PasoBienvenida.entries[paso.ordinal - 1] }, icono = "arrow_back")
                Spacer(Modifier.weight(1f))
                if (paso != PasoBienvenida.TRAKT) BotonCristal(Frases.bienvenida.saltar, { e.aceptarContenidoSenalado(); e.terminarBienvenida(); onTerminar() })
                val ultimo = paso == PasoBienvenida.entries.last()
                BotonCristal(if (ultimo) Frases.bienvenida.empezar else Frases.bienvenida.siguiente, siguiente@{
                    // Mientras se comprueba una clave, «Siguiente» espera: al acabar, avanza solo si vale.
                    if (e.comprobando) return@siguiente
                    val pasar = { if (ultimo) { e.terminarBienvenida(); onTerminar() } else PasoBienvenida.entries.getOrNull(paso.ordinal + 1)?.let { paso = it } }
                    if (paso == PasoBienvenida.SERVICIO && e.claveEscritaVale) {
                        // Lo escrito sin guardar se guarda, como en el móvil; todos menos TorBox se comprueban
                        // antes: solo se pasa si la clave vale.
                        e.guardarClaveEscrita { if (it) pasar() }
                    } else {
                        // Lo pegado y aún sin añadir se añade al pasar.
                        if (paso == PasoBienvenida.FUENTES) e.anadirFuentes()
                        if (paso == PasoBienvenida.CONTENIDO) e.aceptarContenidoSenalado()
                        pasar()
                    }
                }, principal = true, icono = if (ultimo) "check" else "chevron_right")
            }
        }
    }
}
