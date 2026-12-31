package app.balootv.escritorio.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import app.balootv.cerebro.catalogo.Portada
import app.balootv.cerebro.textos.Frases
import app.balootv.escritorio.actualizador.Actualizacion
import app.balootv.cerebro.novedades.LISTA_COMPLETA
import app.balootv.cerebro.novedades.lineasDeNotas
import app.balootv.escritorio.ui.ajustes.Bienvenida
import app.balootv.escritorio.ui.ajustes.PantallaAjustes
import app.balootv.escritorio.ui.componentes.BotonCristal
import app.balootv.escritorio.ui.componentes.Icono
import app.balootv.escritorio.ui.tema.Escala
import app.balootv.escritorio.ui.tema.cristal
import app.balootv.escritorio.ui.tema.estilo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import app.balootv.escritorio.inicio.EnTuLista
import app.balootv.escritorio.ui.componentes.LocalEnTuLista
import androidx.compose.ui.Alignment
import app.balootv.escritorio.ui.componentes.FilaConFoco
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.balootv.escritorio.ui.tema.Colores

/**
 * El programa entero: la pantalla de arriba de la pila. Esc vuelve atrás; las flechas mueven el foco como el mando de
 * la tele (las que no se queda antes un campo de texto).
 */
@Composable
fun Programa(e: Estados) {
    val nav = e.navegacion
    val foco = LocalFocusManager.current
    val barra: @Composable () -> Unit = { BarraPestanas(nav.pila.first(), nav::ir) }
    val guardados by e.app.ajustes.valor.collectAsState()
    LaunchedEffect(Unit) { e.ajustes.buscarActualizacion(alAbrir = true); e.ajustes.mirarNovedades() }
    if (!guardados.bienvenidaHecha) {
        Bienvenida(e.ajustes) { nav.ir(Destino.EnPestana(Pestana.INICIO)); e.inicio.refrescar() }
        return
    }
    Box(
        Modifier.fillMaxSize().background(Colores.ESCENA)
            .onPreviewKeyEvent {
                if (it.type == KeyEventType.KeyDown && it.key == Key.Escape) {
                    e.ajustes.cerrarNovedades() || e.menu.cerrar() || (nav.actual == Destino.Ajustes && e.ajustes.atrasEnCarteles()) || FilaConFoco.alPrincipio?.invoke() == true || nav.atras()
                } else false
            }
            .onKeyEvent {
                if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                val dir = when (it.key) {
                    Key.DirectionLeft -> FocusDirection.Left
                    Key.DirectionRight -> FocusDirection.Right
                    Key.DirectionUp -> FocusDirection.Up
                    Key.DirectionDown -> FocusDirection.Down
                    else -> return@onKeyEvent false
                }
                foco.moveFocus(dir)
            },
    ) {
        // Lo que hay en Mi lista, para la marca de los carteles: se cruza aquí una vez por cambio, no por cartel.
        val miLista = e.app.miLista
        val apuntados by miLista.titulos.collectAsState()
        val listas by miLista.cambiosListas.collectAsState()
        val conCuenta = miLista.conCuenta
        val enTuLista = remember(apuntados, listas, conCuenta) { EnTuLista.claves(conCuenta, apuntados, miLista.listas) }
        val vistos by e.app.vistosCartel.claves.collectAsState()
        // Otra pantalla cierra el menú de un cartel que se quedara abierto.
        LaunchedEffect(nav.actual) { e.menu.cerrar() }
        androidx.compose.runtime.DisposableEffect(e.menu, foco) {
            e.menu.pasarFoco = { enLista ->
                if (enLista) { if (!foco.moveFocus(FocusDirection.Down)) foco.moveFocus(FocusDirection.Up) }
                else if (!foco.moveFocus(FocusDirection.Right)) foco.moveFocus(FocusDirection.Left)
            }
            onDispose { e.menu.pasarFoco = null }
        }
        val abrirMenu = remember(e.menu) { app.balootv.escritorio.ui.componentes.AbrirMenu { t, enSeguir, donde, volver, fila, enEstrenos -> e.menu.abrir(t, enSeguir, donde, volver, fila, enEstrenos) } }
        // Al volver de una ficha, la pestaña sigue donde estaba: sus listas se guardan mientras dure la visita.
        val guardadas = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
        val raiz = nav.claveDeRaiz
        val claves = remember { HashSet<String>() }
        androidx.compose.runtime.DisposableEffect(raiz) {
            onDispose {
                claves.filter { it.startsWith("$raiz:") }.forEach { guardadas.removeState(it) }
                claves.removeAll { it.startsWith("$raiz:") }
            }
        }
        // Los carteles de todo el programa: lo elegido en Ajustes, de dónde sale lo que llevan escrito y lo que va a medias.
        val opcionesCarteles = remember(guardados.carteles, guardados.notaEnCarteles) { guardados.carteles().actual }
        val seguir = e.inicio.seguir
        val avances = remember(seguir) { app.balootv.escritorio.carteles.avancesDe(seguir.map { it.en }) }
        val carteles = remember(opcionesCarteles, avances) { app.balootv.escritorio.carteles.CartelesEnUso(opcionesCarteles, e.app.datosCarteles, avances) }
        val region by app.balootv.cerebro.idioma.RegionEnUso.flujo.collectAsState()
        Crossfade(nav.actual, animationSpec = tween(180)) { d ->
            androidx.compose.runtime.CompositionLocalProvider(
                app.balootv.escritorio.ui.componentes.LocalLogos provides e.app.logos,
                app.balootv.escritorio.ui.componentes.LocalRegion provides region,
                app.balootv.escritorio.carteles.LocalCarteles provides carteles,
                app.balootv.escritorio.ui.cabecera.LocalImagenesDeLogo provides e.app.imagenesDeLogo,
                app.balootv.escritorio.ui.cabecera.LocalPrecargaLogos provides e.app.precargaLogos,
                LocalEnTuLista provides enTuLista,
                app.balootv.escritorio.ui.componentes.LocalVistos provides vistos,
                app.balootv.escritorio.ui.componentes.LocalMenuCartel provides abrirMenu,
            ) {
            // La clave es la de la visita en que se abrió: la raíz que se va al cambiar de pestaña no hereda la de la nueva.
            // Con el destino: Ajustes abierto encima de una ficha no pisa lo guardado de la pestaña de debajo.
            val clave = remember { "${nav.claveDeRaiz}:$d".also { claves += it } }
            if (d is Destino.Ficha || d is Destino.Persona) Pantalla(e, d, barra) else guardadas.SaveableStateProvider(clave) { Pantalla(e, d, barra) }
            }
        }
        // «Ver en pantalla», de Ajustes › Carteles: un Inicio de ejemplo pintado con lo que se está eligiendo, a ventana entera.
        if (e.ajustes.verEnPantalla && nav.actual == Destino.Ajustes) {
            val aPrueba = e.ajustes.cartelesAPrueba ?: opcionesCarteles
            val deEjemplo = remember(aPrueba) { app.balootv.escritorio.carteles.CartelesEnUso(aPrueba, e.app.datosCarteles, emptyMap()) }
            androidx.compose.runtime.CompositionLocalProvider(
                app.balootv.escritorio.ui.componentes.LocalLogos provides e.app.logos,
                app.balootv.escritorio.ui.componentes.LocalRegion provides region,
                app.balootv.escritorio.carteles.LocalCarteles provides deEjemplo,
            ) { app.balootv.escritorio.ui.ajustes.InicioDeEjemplo(e.ajustes.muestraCarteles.collectAsState().value, aPrueba) { e.ajustes.verEnPantalla = false } }
        }
        MenuCartel(e.menu) { t, enSeguir -> nav.ir(fichaDe(t, enSeguir)) }
        e.menu.aviso?.let { texto ->
            LaunchedEffect(texto) { kotlinx.coroutines.delay(6_000); e.menu.quitarAviso() }
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp).widthIn(max = 720.dp)
                    .cristal(RoundedCornerShape(20.dp), Colores.CRISTAL_OPACO).padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icono("info", 20.dp)
                Text(texto.texto, style = estilo(Escala.CUERPO), modifier = Modifier.weight(1f, fill = false))
            }
        }
        if (e.ajustes.novedades.isNotEmpty()) PantallaNovedades(e.ajustes.novedades, e.ajustes.pasoNovedades, { e.ajustes.pasoNovedades = it }, e.ajustes::cerrarNovedades, e.ajustes.novedadesDe ?: app.balootv.escritorio.Construccion.VERSION)
        else e.ajustes.aviso?.let { a -> AvisoActualizacion(a, { e.ajustes.instalar(a); e.ajustes.elegirSeccion(app.balootv.cerebro.ajustes.SeccionAjustes.ACERCA_DE); nav.ir(Destino.Ajustes) }, e.ajustes::aplazar, Modifier.align(Alignment.BottomCenter)) }
    }
}

/** La pantalla de [d]. */
@Composable
private fun Pantalla(e: Estados, d: Destino, barra: @Composable () -> Unit) {
    val nav = e.navegacion
    when (d) {
        is Destino.EnPestana -> when (d.pestana) {
            Pestana.INICIO -> PantallaInicio(e.inicio, barra, nav::ir) { s -> nav.ir(fichaDe(s)) }
            Pestana.PELICULAS -> PantallaPortada(e.portadas.getValue(Portada.PELICULAS), barra, nav::ir)
            Pestana.SERIES -> PantallaPortada(e.portadas.getValue(Portada.SERIES), barra, nav::ir)
            Pestana.ANIME -> PantallaPortada(e.portadas.getValue(Portada.ANIME), barra, nav::ir)
            Pestana.MI_LISTA -> {
                // Solo Trakt guarda cada vez que se vio algo, con su fecha.
                val sesion by e.app.sesionTrakt.sesion.collectAsState()
                PantallaMiLista(e.miLista, barra, nav::ir, onHistorial = { e.historial.desdeElPrincipio(); nav.ir(Destino.Historial) }.takeIf { sesion != null })
            }
        }
        Destino.Historial -> app.balootv.escritorio.ui.historial.PantallaHistorial(e)
        Destino.Buscar -> PantallaBuscar(e.buscar, barra, nav::ir)
        Destino.Ajustes -> PantallaAjustes(e.ajustes, barra)
        is Destino.Ficha -> app.balootv.escritorio.ui.ficha.PantallaFicha(e, d)
        is Destino.Persona -> app.balootv.escritorio.ui.ficha.PantallaPersona(e, d)
    }
}

/** «Ir a la ficha» del menú de un cartel: la ficha sin reproducir; si es de Seguir viendo, en su episodio. */
private fun fichaDe(t: app.balootv.escritorio.modelo.Tarjeta, enSeguir: app.balootv.escritorio.inicio.EnSeguir?) = Destino.Ficha(
    t, episodio = enSeguir?.temporada?.let { tt -> enSeguir.episodio?.let { app.balootv.escritorio.inicio.EpisodioFicha(tt, it) } },
)

/** Seguir viendo abre la ficha y reproduce en seguida lo que estaba a medias (al cerrar el vídeo, se queda en la ficha). */
private fun fichaDe(s: TarjetaSeguir) = Destino.Ficha(
    app.balootv.escritorio.modelo.Tarjeta(s.en.id, s.en.serie, s.en.nombre, cartel = s.cartel, fondo = s.fondo, detalle = s.en.detalle, imdb = s.en.imdb),
    episodio = s.en.temporada?.let { t -> s.en.episodio?.let { app.balootv.escritorio.inicio.EpisodioFicha(t, it) } },
    reproducir = true,
)

/** El aviso de versión nueva al abrir: «Actualizar» o «Ahora no» (tres días para esa versión). */
@Composable
private fun AvisoActualizacion(a: Actualizacion, onActualizar: () -> Unit, onAhoraNo: () -> Unit, modifier: Modifier) {
    Row(
        modifier.padding(bottom = 28.dp).widthIn(max = 860.dp).cristal(RoundedCornerShape(20.dp), Colores.CRISTAL_OPACO)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icono("sync", 22.dp)
        Column(Modifier.weight(1f, fill = false)) {
            Text(Frases.actualizador.disponible(a.version), style = estilo(Escala.CUERPO, FontWeight.Bold))
            val lineas = lineasDeNotas(a.notas)
            lineas.forEach { Text(if (lineas.size > 1) "· $it" else it, style = estilo(Escala.PIE_1), color = Colores.TEXTO_2, maxLines = 2) }
            if (lineas.isNotEmpty()) Text(LISTA_COMPLETA, Modifier.padding(top = 2.dp), style = estilo(Escala.PIE_1), color = Colores.TEXTO_3)
        }
        BotonCristal(Frases.reproductor.ahoraNo, onAhoraNo)
        BotonCristal(Frases.actualizador.actualizar, onActualizar, principal = true)
    }
}

/** La ventana del programa, para que el reproductor se abra encima con su tamaño. */
val LocalVentana = androidx.compose.runtime.staticCompositionLocalOf<java.awt.Window?> { null }
