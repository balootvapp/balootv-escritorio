package app.balootv.escritorio.ui.ajustes

import androidx.compose.foundation.background
import app.balootv.escritorio.ui.componentes.Pildora
import app.balootv.cerebro.catalogo.TipoFila
import app.balootv.cerebro.catalogo.OpcionesAvanzadas
import app.balootv.cerebro.catalogo.ConfigCatalogo
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.balootv.escritorio.Construccion
import app.balootv.escritorio.datos.Carpetas
import app.balootv.escritorio.trakt.EstadoVinculacion
import app.balootv.escritorio.ui.componentes.BotonCristal
import app.balootv.escritorio.ui.componentes.Icono
import app.balootv.escritorio.ui.componentes.Progreso
import app.balootv.escritorio.ui.tema.Colores
import app.balootv.escritorio.ui.tema.Escala
import app.balootv.escritorio.ui.tema.Medidas
import app.balootv.escritorio.ui.tema.cristal
import app.balootv.escritorio.ui.tema.estilo
import app.balootv.cerebro.servicio.EstadoServicio
import app.balootv.cerebro.servicio.Servicio

private val TARJETA = RoundedCornerShape(20.dp)

/** Ajustes en una sola pantalla: servicios, fuentes, Trakt, modo avanzado, actualización y acerca de. */
@Composable
fun PantallaAjustes(e: EstadoAjustes, barra: @Composable () -> Unit) {
    LaunchedEffect(Unit) { e.comprobarClave() }
    Column(Modifier.fillMaxSize()) {
        barra()
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = Medidas.MARGEN, end = Medidas.MARGEN, top = 28.dp, bottom = 56.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item { Text("Ajustes", style = estilo(Escala.TITULO_2, FontWeight.Bold)) }
            item { Tarjeta("Servicios") { SeccionServicios(e) } }
            item { Tarjeta("Fuentes") { SeccionFuentes(e) } }
            item { Tarjeta("Trakt") { SeccionTrakt(e) } }
            item { Tarjeta(OpcionesAvanzadas.TITULO) { SeccionAvanzado(e) } }
            item { Tarjeta("Actualización") { SeccionActualizacion(e) } }
            item { Tarjeta("Acerca de BalooTV") { AcercaDe(e) } }
        }
    }
}

@Composable
fun Tarjeta(titulo: String, contenido: @Composable () -> Unit) {
    Column(
        Modifier.widthIn(max = 760.dp).fillMaxWidth().cristal(TARJETA).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(titulo, style = estilo(Escala.TITULAR, FontWeight.Bold))
        contenido()
    }
}

@Composable
private fun Ayuda(texto: String) = Text(texto, style = estilo(Escala.PIE_1), color = Colores.TEXTO_3)

@Composable
private fun Estado(texto: String, bien: Boolean? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        when (bien) {
            true -> Icono("check_circle", 18.dp, Colores.TEXTO)
            false -> Icono("error", 18.dp, Colores.ERROR)
            null -> Unit
        }
        Text(texto, style = estilo(Escala.CUERPO, FontWeight.SemiBold), color = if (bien == false) Colores.ERROR else Colores.TEXTO)
    }
}

/** Un campo de texto de cristal. [secreto]: se escribe con puntos (la clave del servicio). */
@Composable
fun Campo(
    valor: String,
    onCambio: (String) -> Unit,
    sugerencia: String,
    modifier: Modifier = Modifier,
    secreto: Boolean = false,
    lineas: Int = 1,
) {
    Box(
        modifier.fillMaxWidth().heightIn(min = if (lineas > 1) (lineas * 22 + 24).dp else 0.dp)
            .background(Colores.TARJETA, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        if (valor.isEmpty()) Text(sugerencia, style = estilo(Escala.CUERPO), color = Colores.TEXTO_3)
        BasicTextField(
            valor, onCambio, Modifier.fillMaxWidth(),
            textStyle = estilo(Escala.CUERPO).copy(color = Colores.TEXTO),
            singleLine = lineas == 1,
            minLines = lineas,
            cursorBrush = SolidColor(Colores.TEXTO),
            visualTransformation = if (secreto) PasswordVisualTransformation() else VisualTransformation.None,
        )
    }
}

/**
 * La bienvenida: un servicio y su clave (todos para elegir, el estado y, para cambiarla, el campo). Sin clave, o al
 * elegir otro servicio, el campo sale ya abierto. Los demás servicios y el orden, en Ajustes ([SeccionServicios]). Lo
 * escrito vive en [EstadoAjustes] (la bienvenida lo guarda al pulsar «Siguiente»).
 */
@Composable
fun SeccionServicio(e: EstadoAjustes) {
    val servicios by e.cuenta.servicios.collectAsState()
    val guardado = servicios.primero?.servicio ?: app.balootv.cerebro.servicio.Servicio.TORBOX
    val elegido = e.servicioElegido
    val hay = servicios.vinculado
    val otro = elegido != guardado
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Servicio.entries.forEach { s ->
            BotonCristal(s.nombre, { e.elegir(s) }, principal = elegido == s, icono = if (elegido == s) "check" else null)
        }
    }
    if (otro && hay) {
        Estado("Pega tu clave de ${elegido.nombre}: irá detrás de ${guardado.nombre}. El orden se cambia en Ajustes.")
    } else {
        Estado(TextosFuentes.clave(hay, guardado, e.estadoServicio), bien = if (!hay) false else when (e.estadoServicio) {
            null, EstadoServicio.SinConexion -> null
            EstadoServicio.Funciona -> true
            else -> false
        })
    }
    if (!hay || e.cambiandoClave || otro) {
        Campo(e.nuevaClave, { e.escribirClave(it) }, "Clave de ${elegido.nombre}", secreto = true)
        Ayuda(TextosFuentes.ayudaClave(elegido))
        when {
            e.comprobando -> Text("Comprobando la clave con ${elegido.nombre}…", style = estilo(Escala.PIE_1), color = Colores.TEXTO_2)
            e.avisoClave != null -> Text(e.avisoClave!!, style = estilo(Escala.PIE_1), color = Colores.ERROR)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BotonCristal("Guardar la clave", { e.guardarClaveEscrita() }, principal = true, icono = "check")
            if (hay && (e.cambiandoClave || otro)) BotonCristal("Cancelar", { e.cancelarClave() })
        }
    } else {
        BotonCristal("Cambiar la clave", { e.cambiandoClave = true }, icono = "lock")
    }
}

/**
 * Ajustes › Servicios: el orden en una frase y todos los servicios, primero los puestos en su orden. Cada
 * uno con su estado y, según esté, pegar la clave, cambiarla, quitarlo o moverlo un puesto. Un campo abierto a la vez.
 */
@Composable
fun SeccionServicios(e: EstadoAjustes) {
    val servicios by e.cuenta.servicios.collectAsState()
    LaunchedEffect(servicios) { e.comprobarClave() }
    Estado(TextosFuentes.resumenServicios(servicios), bien = if (servicios.vinculado) null else false)
    if (servicios.activos.size > 1) Ayuda(TextosFuentes.AYUDA_ORDEN)
    val filas = servicios.orden + (app.balootv.cerebro.servicio.Servicio.entries - servicios.orden.toSet())
    filas.forEach { s ->
        val puesto = servicios.puesto(s)
        val activo = puesto != null
        Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(if (puesto != null) "${puesto + 1}.º · ${s.nombre}" else s.nombre, style = estilo(Escala.CUERPO, FontWeight.SemiBold))
                    val estado = e.estados[s]
                    Text(
                        TextosFuentes.estado(activo, estado), style = estilo(Escala.PIE_1),
                        color = when {
                            !activo -> Colores.TEXTO_3
                            estado == EstadoServicio.ClaveMala || estado == EstadoServicio.Caducada -> Colores.ERROR
                            else -> Colores.TEXTO_2
                        },
                    )
                    TextosFuentes.ayudaEstado(s, estado)?.takeIf { activo }?.let { Ayuda(it) }
                }
                if (activo && servicios.activos.size > 1) {
                    if (puesto != 0) BotonCristal(null, { e.mover(s, -1) }, icono = "expand_less")
                    if (puesto != servicios.activos.lastIndex) BotonCristal(null, { e.mover(s, 1) }, icono = "expand_more")
                }
            }
            if (e.abierto == s) {
                Campo(e.nuevaClave, { e.escribirClave(it) }, "Clave de ${s.nombre}", secreto = true)
                Ayuda(TextosFuentes.ayudaClave(s))
                when {
                    e.comprobando -> Text("Comprobando la clave con ${s.nombre}…", style = estilo(Escala.PIE_1), color = Colores.TEXTO_2)
                    e.avisoClave != null -> Text(e.avisoClave!!, style = estilo(Escala.PIE_1), color = Colores.ERROR)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BotonCristal("Guardar la clave", { e.guardarClaveEscrita() }, principal = true, icono = "check")
                    BotonCristal("Cancelar", { e.cancelarClave() })
                }
            } else if (activo) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BotonCristal("Cambiar la clave", { e.abrir(s) }, icono = "lock")
                    BotonCristal("Quitar", { e.quitar(s) }, icono = "close")
                }
            } else {
                BotonCristal("Pegar la clave", { e.abrir(s) }, icono = "lock")
            }
        }
    }
}

@Composable
fun SeccionFuentes(e: EstadoAjustes) {
    val fuentes by e.cuenta.fuentes.collectAsState()
    val servicio by e.cuenta.servicios.collectAsState()
    var cambiando by remember { mutableStateOf(false) }
    var texto by remember { mutableStateOf("") }
    Estado(TextosFuentes.resumen(fuentes, servicio), bien = TextosFuentes.enUso(fuentes, servicio) > 0)
    if (fuentes.isEmpty() || cambiando) {
        Campo(texto, { texto = it }, TextosFuentes.SUGERENCIA_FUENTES, lineas = 4)
        TextosFuentes.avisos(texto, servicio).forEach { Text(it, style = estilo(Escala.PIE_1), color = Colores.ERROR) }
        Ayuda(TextosFuentes.AYUDA_FUENTES)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BotonCristal("Guardar las fuentes", { e.guardarFuentes(texto); texto = ""; cambiando = false }, principal = true, icono = "check")
            if (cambiando) BotonCristal("Cancelar", { texto = ""; cambiando = false })
        }
    } else {
        // Las direcciones solo se enseñan al pedir cambiarlas: llevan datos de la cuenta.
        BotonCristal("Cambiar las fuentes", { texto = e.textoFuentes(); cambiando = true }, icono = "swap_horiz")
    }
}

@Composable
fun SeccionTrakt(e: EstadoAjustes) {
    val estado by e.vinculacion.estado.collectAsState()
    when (val s = estado) {
        EstadoVinculacion.Inactiva -> {
            Ayuda("Con Trakt, BalooTV sabe qué estás viendo y por dónde vas, guarda Mi lista y te da ideas. Es gratis. Es la misma cuenta que en la tele y el móvil.")
            BotonCristal("Vincular Trakt", { e.vinculacion.empezar() }, principal = true, icono = "sync")
        }
        is EstadoVinculacion.Esperando -> {
            Text("En el móvil o en otra pestaña, abre", style = estilo(Escala.CUERPO), color = Colores.TEXTO_2)
            Text(s.url, style = estilo(Escala.TITULAR, FontWeight.Bold))
            Text("y escribe este código:", style = estilo(Escala.CUERPO), color = Colores.TEXTO_2)
            Text(s.codigo, style = estilo(Escala.TITULO_1, FontWeight.Bold))
            Ayuda("BalooTV se da cuenta solo cuando lo hayas escrito.")
            BotonCristal("Cancelar", { e.vinculacion.cancelar() })
        }
        is EstadoVinculacion.Vinculada -> {
            Estado("Vinculado como ${s.usuario}.", bien = true)
            BotonCristal("Desvincular este PC", { e.vinculacion.desvincular() }, icono = "close")
        }
        is EstadoVinculacion.Error -> {
            Estado(s.mensaje, bien = false)
            BotonCristal("Volver a intentarlo", { e.vinculacion.empezar() }, principal = true, icono = "refresh")
        }
    }
}

@Composable
private fun SeccionActualizacion(e: EstadoAjustes) {
    when (val a = e.actualizacion) {
        EstadoActualizacion.Nada -> Ayuda("BalooTV mira al abrirse si hay una versión nueva. Tienes la ${Construccion.VERSION}.")
        EstadoActualizacion.Mirando -> Estado("Buscando…")
        EstadoActualizacion.AlDia -> Estado("Tienes la última versión (${Construccion.VERSION}).", bien = true)
        is EstadoActualizacion.Nueva -> {
            Estado("Hay una versión nueva: ${a.a.version}.")
            app.balootv.escritorio.actualizador.lineaDeNotas(a.a.notas)?.let { Ayuda(it) }
            BotonCristal("Actualizar ahora", { e.instalar(a.a) }, principal = true, icono = "sync",
                detalle = "Se baja y se abre el instalador; BalooTV se cierra")
        }
        is EstadoActualizacion.Bajando -> {
            Estado("Bajando la versión ${a.a.version}…")
            Progreso(a.fraccion, Modifier.widthIn(max = 420.dp).fillMaxWidth())
        }
        is EstadoActualizacion.Fallo -> Estado(a.causa, bien = false)
    }
    if (e.actualizacion !is EstadoActualizacion.Bajando && e.actualizacion !is EstadoActualizacion.Nueva) {
        BotonCristal("Buscar actualización", { e.buscarActualizacion() }, icono = "refresh")
    }
}

@Composable
private fun AcercaDe(e: EstadoAjustes) {
    Text("BalooTV ${Construccion.VERSION} para Windows" + if (Carpetas.esDesarrollo()) " (desarrollo)" else "", style = estilo(Escala.CUERPO, FontWeight.SemiBold))
    Ayuda("BalooTV no trae contenido: reproduce lo que tú conectas. Tus datos se quedan en este PC, en ${Carpetas.datos().absolutePath}.")
    Ayuda("Hecho con Compose Multiplatform y mpv (LGPL). Letra Inter (SIL OFL). Datos de TMDB, Trakt, AniList y Cinemeta.")
    Ayuda("Las filas de Anime salen de AniList (anilist.co), que no respalda ni certifica BalooTV.")
    BotonCristal("Ver la bienvenida otra vez", e::repetirBienvenida, icono = "lightbulb")
}

/** Dos píldoras para un sí o no ([no] y [si] son sus textos). */
@Composable
private fun SiNo(valor: Boolean, onCambio: (Boolean) -> Unit, no: String = "No", si: String = "Sí") {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pildora(no, !valor) { onCambio(false) }
        Pildora(si, valor) { onCambio(true) }
    }
}

/**
 * El modo avanzado: apagado, el catálogo de siempre. Encendido, ocultar las películas sin estreno digital y elegir
 * qué géneros tienen fila en Películas y en Series. Se guarda al tocar.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeccionAvanzado(e: EstadoAjustes) {
    val a by e.guardados.collectAsState()
    Ayuda(OpcionesAvanzadas.AYUDA)
    SiNo(a.modoAvanzado, e::modoAvanzado, no = "Apagado", si = "Encendido")
    if (!a.modoAvanzado) return
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(OpcionesAvanzadas.ESTRENO, style = estilo(Escala.CUERPO, FontWeight.SemiBold))
        Ayuda(OpcionesAvanzadas.AYUDA_ESTRENO)
        SiNo(a.soloEstrenoDigital, e::soloEstrenoDigital)
    }
    listOf(
        Triple(TipoFila.PELICULA, OpcionesAvanzadas.GENEROS_PELICULAS, a.generosPeliculas),
        Triple(TipoFila.SERIE, OpcionesAvanzadas.GENEROS_SERIES, a.generosSeries),
    ).forEach { (tipo, titulo, guardados) ->
        val elegidos = ConfigCatalogo.generosElegidos(tipo, guardados)
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(titulo, style = estilo(Escala.CUERPO, FontWeight.SemiBold))
            if (tipo == TipoFila.PELICULA) Ayuda(OpcionesAvanzadas.AYUDA_GENEROS)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ConfigCatalogo.generos(tipo).forEach { g ->
                    Pildora(OpcionesAvanzadas.nombre(g, tipo), g.clave in elegidos) { e.alternarGenero(tipo, g.clave) }
                }
            }
        }
    }
}
