package app.balootv.escritorio.ui.ajustes

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.balootv.cerebro.ajustes.CreditosBalooTV
import app.balootv.cerebro.fuentes.AudioDelAnime
import app.balootv.cerebro.fuentes.CalidadAutomatica
import app.balootv.cerebro.fuentes.EjemploEnlaces
import app.balootv.cerebro.fuentes.MostrarServicio
import app.balootv.cerebro.fuentes.VistaEnlaces
import app.balootv.cerebro.textos.Frases
import app.balootv.escritorio.ui.componentes.EjemploDeFuentes
import app.balootv.cerebro.addons.FuentesPegadas
import app.balootv.cerebro.addons.ServicioIncluido
import app.balootv.cerebro.ajustes.ConfiguracionAvanzada
import app.balootv.cerebro.fuentes.NombresPropios
import app.balootv.cerebro.ajustes.CuentaVinculada
import app.balootv.cerebro.reproduccion.FuentesSubtitulos
import app.balootv.cerebro.reproduccion.IdiomasDelVideo
import app.balootv.cerebro.ajustes.ResumenAjustes
import app.balootv.cerebro.ajustes.SeccionAjustes
import app.balootv.cerebro.ajustes.TamanoDescripcion
import app.balootv.cerebro.ajustes.TamanoLetra
import app.balootv.cerebro.carteles.TextosCarteles
import app.balootv.cerebro.nota.EstadoMdblist
import app.balootv.cerebro.catalogo.ConfigCatalogo
import app.balootv.cerebro.idioma.RegionEnUso
import app.balootv.cerebro.catalogo.OpcionesAvanzadas
import app.balootv.cerebro.catalogo.Portada
import app.balootv.cerebro.catalogo.Temas
import app.balootv.cerebro.catalogo.TextosFilas
import java.time.LocalDate
import app.balootv.cerebro.catalogo.TipoFila
import app.balootv.cerebro.servicio.EstadoServicio
import app.balootv.cerebro.servicio.Servicio
import app.balootv.escritorio.Construccion
import app.balootv.escritorio.datos.Carpetas
import app.balootv.escritorio.trakt.EstadoVinculacion
import app.balootv.escritorio.ui.componentes.BotonCristal
import app.balootv.escritorio.ui.componentes.BotonIcono
import app.balootv.escritorio.ui.componentes.Icono
import app.balootv.escritorio.ui.componentes.Pildora
import app.balootv.escritorio.ui.componentes.Progreso
import app.balootv.escritorio.ui.componentes.pulsable
import app.balootv.escritorio.ui.componentes.resaltado
import app.balootv.escritorio.ui.tema.Colores
import app.balootv.escritorio.ui.tema.Escala
import app.balootv.escritorio.ui.tema.Medidas
import app.balootv.escritorio.ui.tema.cristal
import app.balootv.escritorio.ui.tema.estilo
import kotlinx.coroutines.delay

private val TARJETA = RoundedCornerShape(20.dp)
private val FILA = RoundedCornerShape(12.dp)

/** El repositorio público del programa de Windows. */
private const val CODIGO = "https://github.com/balootvapp/balootv-escritorio"

/**
 * Ajustes en dos paneles: a la izquierda la lista, con lo que hay puesto en cada sección; a la derecha
 * la sección elegida, como mucho de 760 de ancho. Al abrir el programa, la primera (Cuenta). Cada sección va por
 * grupos ([GrupoAjustes]) y los ajustes con varias opciones son desplegables ([FilaDesplegable]), como en la tele.
 */
@Composable
fun PantallaAjustes(e: EstadoAjustes, barra: @Composable () -> Unit) {
    LaunchedEffect(Unit) { e.comprobarClave() }
    Column(Modifier.fillMaxSize()) {
        barra()
        Row(
            Modifier.fillMaxSize().padding(start = Medidas.MARGEN, end = Medidas.MARGEN, top = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            // En «Carteles», el sitio de la lista es para el cartel grande, que cambia con cada opción.
            if (e.seccion == SeccionAjustes.CATALOGO && e.carteles) VistaPreviaCarteles(e, Modifier.fillMaxHeight().padding(bottom = 28.dp))
            else Column(Modifier.width(340.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(bottom = 56.dp)) {
                Text(Frases.navegacion.ajustes, Modifier.padding(bottom = 18.dp), style = estilo(Escala.TITULO_2, FontWeight.Bold))
                ListaAjustes(e)
            }
            // Cada sección con su propio desplazamiento: al cambiar de sección se empieza arriba.
            key(e.seccion, e.creditos, e.paginaCarteles, e.enSinSeguir) {
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = 58.dp, bottom = 56.dp)) {
                    // Cada grupo trae su recuadro; el nombre de la sección y las explicaciones van sueltos.
                    Column(
                        Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) { Detalle(e) }
                }
            }
        }
    }
}

/** La lista de la izquierda: icono, nombre y lo que hay puesto; la elegida, marcada. */
@Composable
private fun ListaAjustes(e: EstadoAjustes) {
    val servicios by e.cuenta.servicios.collectAsState()
    val fuentes by e.cuenta.fuentes.collectAsState()
    val trakt by e.vinculacion.estado.collectAsState()
    val simkl by e.vinculacionSimkl.estado.collectAsState()
    val guardados by e.guardados.collectAsState()
    val subtitulos by e.fuentesSubtitulos.collectAsState()
    val cuenta = (trakt as? EstadoVinculacion.Vinculada)?.let { CuentaVinculada("Trakt", it.usuario) }
        ?: (simkl as? EstadoVinculacion.Vinculada)?.let { CuentaVinculada("SIMKL", it.usuario) }
        // Trakt caducado vuelve a Inactiva y no se distingue; SIMKL caducado llega como este error.
        ?: CuentaVinculada("SIMKL", "", caducada = true).takeIf {
            (simkl as? EstadoVinculacion.Error)?.mensaje == app.balootv.escritorio.simkl.VinculacionSimkl.CADUCADA
        }
    Column(Modifier.fillMaxWidth().cristal(TARJETA).padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        SeccionAjustes.DE_SOBREMESA.forEach { s ->
            val resumen = when (s) {
                SeccionAjustes.CUENTA -> ResumenAjustes.cuenta(cuenta)
                SeccionAjustes.SERVICIOS -> ResumenAjustes.servicios(servicios, e.estados, fuentes)
                SeccionAjustes.FUENTES -> ResumenAjustes.fuentes(fuentes, servicios)
                SeccionAjustes.IDIOMA -> ResumenAjustes.idioma(IdiomasDelVideo(guardados.idiomas().delContenido, guardados.idiomas().deLaAplicacion))
                SeccionAjustes.CATALOGO -> ResumenAjustes.catalogo(guardados.opcionesCatalogo(), LocalDate.now())
                SeccionAjustes.CONFIGURACION_AVANZADA -> ResumenAjustes.avanzada(e.valoresAvanzada(guardados, subtitulos.size))
                SeccionAjustes.ACERCA_DE -> ResumenAjustes.acercaDe(Construccion.VERSION)
                SeccionAjustes.DESCARGAS, SeccionAjustes.ALMACENAMIENTO -> ""
            }
            FilaSeccion(s.titulo, resumen, icono(s), elegida = e.seccion == s) { e.elegirSeccion(s) }
        }
    }
}

private fun icono(s: SeccionAjustes): String = when (s) {
    SeccionAjustes.CUENTA -> "account_circle"
    SeccionAjustes.SERVICIOS -> "cloud"
    SeccionAjustes.FUENTES -> "extension"
    SeccionAjustes.IDIOMA -> "language"
    SeccionAjustes.DESCARGAS -> "download"
    SeccionAjustes.ALMACENAMIENTO -> "hard_drive"
    SeccionAjustes.CATALOGO -> "video_library"
    SeccionAjustes.CONFIGURACION_AVANZADA -> "tune"
    SeccionAjustes.ACERCA_DE -> "info"
}

/** Una fila de la lista: blanca al pasar el ratón o con el foco, en cristal claro si es la elegida. */
@Composable
private fun FilaSeccion(titulo: String, resumen: String, icono: String, elegida: Boolean, onClick: () -> Unit) {
    val i = remember { MutableInteractionSource() }
    val luz = resaltado(i)
    val fondo by animateColorAsState(
        when {
            luz -> Color.White
            elegida -> Colores.ELEGIDO
            else -> Color.Transparent
        },
        tween(120),
    )
    val tinta = if (luz) Color.Black else Color.White
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).background(fondo, FILA).pulsable(i, onClick)
            .semantics { role = Role.Tab; selected = elegida }.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icono(icono, 22.dp, tinta)
        Column(Modifier.weight(1f)) {
            Text(titulo, style = estilo(Escala.CUERPO, FontWeight.Bold), color = tinta, maxLines = 1)
            if (resumen.isNotEmpty()) {
                Text(resumen, style = estilo(Escala.PIE_1), color = tinta.copy(alpha = 0.65f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** La sección elegida, con su título y, en «Créditos y licencias», la flecha para volver a Acerca de. */
@Composable
private fun ColumnScope.Detalle(e: EstadoAjustes) {
    if (e.seccion == SeccionAjustes.ACERCA_DE && e.creditos) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BotonIcono("arrow_back", { e.creditos = false }, tamano = 36.dp, descripcion = Frases.ajustes.volverA(SeccionAjustes.ACERCA_DE.titulo))
            Text(Frases.ajustes.creditosYLicencias, style = estilo(Escala.TITULAR, FontWeight.Bold))
        }
        GrupoAjustes { BloqueAjustes { Creditos() } }
        return
    }
    val filasDe = e.filasDe
    if (e.seccion == SeccionAjustes.CATALOGO && filasDe != null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BotonIcono("arrow_back", { e.abrirFilas(null) }, tamano = 36.dp, descripcion = Frases.ajustes.volverA(SeccionAjustes.CATALOGO.titulo))
            Text(TextosFilas.titulo(filasDe), style = estilo(Escala.TITULAR, FontWeight.Bold))
        }
        SeccionFilas(e, filasDe)
        return
    }
    if (e.seccion == SeccionAjustes.CATALOGO && e.enSinSeguir) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BotonIcono("arrow_back", { e.abrirSinSeguir(false) }, tamano = 36.dp, descripcion = Frases.ajustes.volverA(SeccionAjustes.CATALOGO.titulo))
            Text(Frases.ajustes.seriesQueNoSigues, style = estilo(Escala.TITULAR, FontWeight.Bold))
        }
        SeccionSinSeguir(e)
        return
    }
    if (e.seccion == SeccionAjustes.CATALOGO && e.carteles) {
        val pagina = e.paginaCarteles ?: return
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BotonIcono("arrow_back", { e.atrasEnCarteles() }, tamano = 36.dp, descripcion = Frases.ajustes.volverA(pagina.vuelveA?.titulo ?: SeccionAjustes.CATALOGO.titulo))
            Text(if (pagina == PaginaCarteles.MDBLIST && e.estadoMdblist.collectAsState().value == EstadoMdblist.SIN_CLAVE) TextosCarteles.N_MAS_WEBS else pagina.titulo, style = estilo(Escala.TITULAR, FontWeight.Bold))
        }
        PaginaDeCarteles(e, pagina)
        return
    }
    if (e.seccion == SeccionAjustes.CONFIGURACION_AVANZADA && e.subtitulos) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BotonIcono("arrow_back", { e.subtitulos = false; e.avisoSubtitulos = null }, tamano = 36.dp, descripcion = Frases.ajustes.volverA(SeccionAjustes.CONFIGURACION_AVANZADA.titulo))
            Text(ConfiguracionAvanzada.FUENTES_SUBTITULOS, style = estilo(Escala.TITULAR, FontWeight.Bold))
        }
        SeccionFuentesSubtitulos(e)
        return
    }
    Text(e.seccion.titulo, Modifier.padding(start = MARGEN_TEXTO), style = estilo(Escala.TITULAR, FontWeight.Bold))
    when (e.seccion) {
        SeccionAjustes.CUENTA -> SeccionCuentas(e)
        SeccionAjustes.SERVICIOS -> SeccionServicios(e)
        SeccionAjustes.FUENTES -> {
            Explicacion(TextosFuentes.QUE_SON_FUENTES)
            SeccionFuentes(e, enGrupos = true)
            SeccionVistaEnlaces(e)
        }
        SeccionAjustes.IDIOMA -> SeccionIdioma(e)
        SeccionAjustes.CATALOGO -> SeccionCatalogo(e)
        SeccionAjustes.CONFIGURACION_AVANZADA -> SeccionAvanzada(e)
        SeccionAjustes.ACERCA_DE -> AcercaDe(e)
        SeccionAjustes.DESCARGAS, SeccionAjustes.ALMACENAMIENTO -> Unit
    }
}

@Composable
internal fun Ayuda(texto: String) = Text(texto, style = estilo(Escala.PIE_1), color = Colores.TEXTO_3)

/** Una explicación suelta, fuera de los recuadros, alineada con el texto de las filas. */
@Composable
internal fun Explicacion(texto: String) =
    Text(texto, Modifier.padding(horizontal = MARGEN_TEXTO), style = estilo(Escala.PIE_1), color = Colores.TEXTO_3)

/** Lo que el texto de una fila queda metido respecto al borde del recuadro. */
internal val MARGEN_TEXTO = 22.dp

@Composable
private fun Subtitulo(texto: String, modifier: Modifier = Modifier) =
    Text(texto, modifier, style = estilo(Escala.CUERPO, FontWeight.Bold), color = Colores.TEXTO_2)

@Composable
internal fun Estado(texto: String, bien: Boolean? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        when (bien) {
            true -> Icono("check_circle", 18.dp, Colores.TEXTO)
            false -> Icono("error", 18.dp, Colores.ERROR)
            null -> Unit
        }
        Text(texto, style = estilo(Escala.CUERPO, FontWeight.SemiBold), color = if (bien == false) Colores.ERROR else Colores.TEXTO)
    }
}

/**
 * Un botón que pide confirmación: la primera pulsación cambia su texto a [confirmar] durante tres segundos y solo la
 * segunda hace [onHacer] (quitar un servicio, desvincular).
 */
@Composable
internal fun DosPulsaciones(texto: String, confirmar: String, icono: String, onHacer: () -> Unit) {
    var pidiendo by remember { mutableStateOf(false) }
    LaunchedEffect(pidiendo) {
        if (pidiendo) { delay(3000); pidiendo = false }
    }
    BotonCristal(if (pidiendo) confirmar else texto, { if (pidiendo) { pidiendo = false; onHacer() } else pidiendo = true },
        icono = icono, principal = pidiendo)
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
    val guardado = servicios.primero?.servicio ?: Servicio.TORBOX
    val elegido = e.servicioElegido
    val hay = servicios.vinculado
    val otro = elegido != guardado
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Servicio.entries.forEach { s ->
            BotonCristal(s.nombre, { e.elegir(s) }, principal = elegido == s, icono = if (elegido == s) "check" else null)
        }
    }
    if (otro && hay) {
        Estado(Frases.fuentes.pegaOtraClave(elegido.nombre, guardado.nombre))
    } else {
        Estado(TextosFuentes.clave(hay, guardado, e.estadoServicio), bien = if (!hay) false else when (e.estadoServicio) {
            null, EstadoServicio.SinConexion -> null
            EstadoServicio.Funciona -> true
            else -> false
        })
    }
    if (!hay || e.cambiandoClave || otro) {
        CampoClave(e, elegido)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BotonCristal(Frases.fuentes.guardarLaClave, { e.guardarClaveEscrita() }, principal = true, icono = "check")
            if (hay && (e.cambiandoClave || otro)) BotonCristal(Frases.navegacion.cancelar, { e.cancelarClave() })
        }
    } else {
        BotonCristal(Frases.ajustes.cambiarLaClave, { e.cambiandoClave = true }, icono = "lock")
    }
}

/** El campo de la clave de [s] con su ayuda, y «Comprobando…» o por qué no se guardó. */
@Composable
private fun CampoClave(e: EstadoAjustes, s: Servicio) {
    Campo(e.nuevaClave, { e.escribirClave(it) }, Frases.fuentes.claveDe(s.nombre), secreto = true)
    Ayuda(TextosFuentes.ayudaClave(s))
    when {
        e.comprobando -> Text(Frases.fuentes.comprobandoClaveDe(s.nombre), style = estilo(Escala.PIE_1), color = Colores.TEXTO_2)
        e.avisoClave != null -> Text(e.avisoClave!!.texto, style = estilo(Escala.PIE_1), color = Colores.ERROR)
    }
}

/**
 * Ajustes › Servicios: una fila por servicio, primero los puestos en su orden, con su puesto y cómo está; los que no
 * tienen clave, en una línea. Al pulsar una se abren sus acciones: pegar o cambiar la clave, subir, bajar y quitar
 * (con dos pulsaciones). Una abierta a la vez.
 */
@Composable
private fun SeccionServicios(e: EstadoAjustes) {
    val servicios by e.cuenta.servicios.collectAsState()
    LaunchedEffect(servicios) { e.comprobarClave() }
    var abierta by remember { mutableStateOf<Servicio?>(null) }
    Explicacion(if (servicios.activos.size > 1) TextosFuentes.AYUDA_ORDEN else Frases.ventana.ponLaClave(ServicioIncluido.NO_HACE_FALTA))
    val filas = servicios.orden + (Servicio.entries - servicios.orden.toSet())
    GrupoAjustes {
        filas.forEach { s -> Column {
            val puesto = servicios.puesto(s)
            val estado = e.estados[s]
            val mal = puesto != null && (estado == EstadoServicio.ClaveMala || estado == EstadoServicio.Caducada)
            val titulo = if (puesto != null) Frases.ajustes.puestoYEstado(puesto + 1, s.nombre) else Frases.fuentes.sinClaveEn(s.nombre)
            // La clave que se está pegando abre su fila aunque se haya pedido desde fuera (la prueba de pantallas).
            val desplegada = (e.abierto ?: abierta) == s
            FilaServicio(titulo, if (puesto != null) TextosFuentes.estado(true, estado) else null, mal, desplegada) {
                if (desplegada) { abierta = null; e.cancelarClave() } else {
                    abierta = s
                    if (puesto == null) e.abrir(s) else e.cancelarClave()
                }
            }
            if (desplegada) {
                Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AccionesServicio(e, s, puesto, servicios.activos.size) { abierta = null }
                }
            }
        } }
    }
}

@Composable
private fun FilaServicio(titulo: String, estado: String?, mal: Boolean, abierta: Boolean, onClick: () -> Unit) {
    val i = remember { MutableInteractionSource() }
    val luz = resaltado(i)
    val tinta = if (luz) Color.Black else Color.White
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .background(if (luz) Color.White else if (abierta) Color.White.copy(alpha = 0.10f) else Color.Transparent, FILA)
            .pulsable(i, onClick).padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(titulo, style = estilo(Escala.CUERPO, FontWeight.SemiBold), color = if (estado == null && !luz) Colores.TEXTO_2 else tinta)
            estado?.let {
                Text(it, style = estilo(Escala.PIE_1), color = if (mal && !luz) Colores.ERROR else tinta.copy(alpha = 0.65f))
            }
        }
        Icono(if (abierta) "expand_less" else "expand_more", 20.dp, tinta.copy(alpha = 0.7f))
    }
}

@Composable
private fun AccionesServicio(e: EstadoAjustes, s: Servicio, puesto: Int?, activos: Int, onCerrar: () -> Unit) {
    if (e.abierto == s) {
        CampoClave(e, s)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BotonCristal(Frases.fuentes.guardarLaClave, { e.guardarClaveEscrita { ok -> if (ok) onCerrar() } }, principal = true, icono = "check")
            BotonCristal(Frases.navegacion.cancelar, { e.cancelarClave(); if (puesto == null) onCerrar() })
        }
        return
    }
    if (puesto == null) return
    TextosFuentes.ayudaEstado(s, e.estados[s])?.let { Ayuda(it) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BotonCristal(Frases.ajustes.cambiarLaClave, { e.abrir(s) }, icono = "lock")
        if (activos > 1 && puesto > 0) BotonCristal(Frases.ajustes.subir, { e.mover(s, -1) }, icono = "expand_less")
        if (activos > 1 && puesto < activos - 1) BotonCristal(Frases.ajustes.bajar, { e.mover(s, 1) }, icono = "expand_more")
        DosPulsaciones(Frases.fuentes.quitarServicio(s.nombre), Frases.ajustes.otraVezParaQuitarlo(tactil = false), "close") { e.quitar(s); onCerrar() }
    }
}

/**
 * Ajustes › Fuentes y el paso de la bienvenida: una fila por dirección pegada (nunca la dirección, que lleva datos de
 * la cuenta), con su nombre y para qué servicios vale; al abrirla, «Cambiar nombre» y «Quitar» en dos pulsaciones, que
 * la quita entera. Debajo, el campo para pegar una o varias. Lo escrito vive en [EstadoAjustes]: no se pierde al
 * cambiar de sección.
 */
@Composable
fun SeccionFuentes(e: EstadoAjustes, /** En Ajustes: la lista y el añadir, cada uno en su grupo. */ enGrupos: Boolean = false) {
    val fuentes by e.cuenta.fuentes.collectAsState()
    val nombres by e.cuenta.nombres.collectAsState()
    val servicio by e.cuenta.servicios.collectAsState()
    val filas = FuentesPegadas.filas(fuentes, servicio, nombres)
    val lista: @Composable () -> Unit = {
        filas.forEach { f ->
            key(f.plantilla) {
                Column {
                    val abierta = e.fuenteAbierta == f.plantilla
                    FilaServicio(f.nombre, f.papel, mal = !f.enUso, abierta = abierta) { e.abrirFuente(if (abierta) null else f.plantilla) }
                    if (abierta) {
                        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            CambiarNombre(e, f.nombre, f.nombreOriginal, { e.nombrarFuente(f.plantilla, it, f.nombreOriginal) }) {
                                DosPulsaciones(FuentesPegadas.QUITAR, Frases.ajustes.otraVezParaQuitarla(tactil = false), "close") { e.quitarFuente(f.plantilla) }
                            }
                        }
                    }
                }
            }
        }
    }
    val anadir: @Composable () -> Unit = {
        Campo(e.fuentesNuevas, { e.fuentesNuevas = it }, TextosFuentes.SUGERENCIA_FUENTES, lineas = 3)
        TextosFuentes.avisos(e.fuentesNuevas, servicio).forEach { Text(it, style = estilo(Escala.PIE_1), color = Colores.ERROR) }
        Ayuda(FuentesPegadas.AYUDA_ANADIR)
        BotonCristal(FuentesPegadas.ANADIR, { e.anadirFuentes() }, principal = true, icono = "check")
    }
    if (enGrupos) {
        if (filas.isEmpty()) GrupoAjustes { BloqueAjustes { Estado(TextosFuentes.resumen(0), bien = false) } } else GrupoAjustes(filas = lista)
        GrupoAjustes(FuentesPegadas.ANADIR) { BloqueAjustes { anadir() } }
        return
    }
    if (filas.isEmpty()) Estado(TextosFuentes.resumen(0), bien = false)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { lista() }
    Subtitulo(FuentesPegadas.ANADIR, Modifier.padding(top = 12.dp))
    anadir()
}

/**
 * Lo que se puede hacer con una fuente abierta: «Cambiar nombre» y, al lado, [otras] (quitar, subir, bajar). Al cambiar
 * el nombre sale el campo con el de ahora; el botón dice «Guardar» o, vacío o con el nombre de la fuente, «Volver a
 * «original»». Lo escrito vive en [EstadoAjustes] (una fuente abierta a la vez).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CambiarNombre(e: EstadoAjustes, nombre: String, original: String, onGuardar: (String) -> Unit, otras: @Composable () -> Unit) {
    val escrito = e.nombreNuevo
    if (escrito == null) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BotonCristal(NombresPropios.CAMBIAR, { e.nombreNuevo = nombre }, icono = "edit")
            otras()
        }
        return
    }
    Campo(escrito, { e.nombreNuevo = it.replace("\n", " ").take(NombresPropios.MAXIMO) }, original)
    Ayuda(Frases.fuentes.cambiaElNombre(NombresPropios.MAXIMO))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BotonCristal(NombresPropios.boton(escrito, original), { onGuardar(escrito); e.nombreNuevo = null }, principal = true, icono = "check")
        BotonCristal(Frases.navegacion.cancelar, { e.nombreNuevo = null })
    }
}

/**
 * Ajustes › Fuentes › «Cómo mostrar los enlaces»: dos enlaces de ejemplo que cambian al tocar las opciones, y qué dice
 * cada fila de la lista de enlaces. Se guarda al tocar.
 */
@Composable
private fun SeccionVistaEnlaces(e: EstadoAjustes) {
    val a by e.guardados.collectAsState()
    val servicios by e.cuenta.servicios.collectAsState()
    val vista = a.vistaEnlaces()
    GrupoAjustes(VistaEnlaces.TITULO) {
        BloqueAjustes { EjemploDeFuentes(EjemploEnlaces.filas(vista, varios = servicios.orden.size > 1)) }
        FilaSiNo(e, VistaEnlaces.FUENTE, vista.fuente) { e.vistaEnlaces(vista.copy(fuente = it)) }
        FilaDesplegable(e, VistaEnlaces.SERVICIO, MostrarServicio.entries.map { it.nombre }, vista.servicio.ordinal) {
            e.vistaEnlaces(vista.copy(servicio = MostrarServicio.entries[it]))
        }
        FilaSiNo(e, VistaEnlaces.FICHERO, vista.fichero) { e.vistaEnlaces(vista.copy(fichero = it)) }
    }
    Explicacion(VistaEnlaces.NOTA)
}

/** Un ajuste que se enciende o se apaga: el mismo desplegable, con «No» y «Sí». */
@Composable
private fun FilaSiNo(e: EstadoAjustes, titulo: String, valor: Boolean, ayuda: String? = null, onCambio: (Boolean) -> Unit) =
    FilaDesplegable(e, titulo, listOf(Frases.ventana.no, Frases.ventana.si), if (valor) 1 else 0, ayuda) { onCambio(it == 1) }

/**
 * Ajustes › Configuración avanzada: lo que no hace falta tocar para ver, en los grupos y el orden de la
 * regla común con la tele y el móvil. Los nombres de cada ajuste son los de siempre; solo cambian de sitio. Se guarda
 * al tocar, en el mismo `ajustes.json`.
 */
@Composable
private fun SeccionAvanzada(e: EstadoAjustes) {
    val a by e.guardados.collectAsState()
    val subtitulos by e.fuentesSubtitulos.collectAsState()
    val contenido = a.idiomas().delContenido
    Explicacion(ConfiguracionAvanzada.EXPLICACION)
    GrupoAjustes(ConfiguracionAvanzada.Grupo.SUBTITULOS.titulo) {
        FilaEnlace(
            ConfiguracionAvanzada.FUENTES_SUBTITULOS, ConfiguracionAvanzada.resumenFuentesSubtitulos(subtitulos), "chevron_right",
        ) { e.subtitulos = true; e.avisoSubtitulos = null }
    }
    // Cómo elige sola la fuente (regla común con la tele): los mismos nombres y textos en las tres apps. Debajo del
    // nombre, qué hace la opción elegida.
    GrupoAjustes(ConfiguracionAvanzada.Grupo.REPRODUCCION.titulo) {
        FilaDesplegable(
            e, ConfiguracionAvanzada.AL_PULSAR, ConfiguracionAvanzada.OPCIONES_AL_PULSAR, if (a.preguntarSiempre) 1 else 0,
            ConfiguracionAvanzada.ayudaAlPulsar(contenido),
        ) { e.preguntarSiempre(it == 1) }
        val calidad = CalidadAutomatica.de(a.calidadAutomatica)
        FilaDesplegable(e, CalidadAutomatica.TITULO, CalidadAutomatica.entries.map { it.nombre }, calidad.ordinal, calidad.ayuda) {
            e.calidadAutomatica(CalidadAutomatica.entries[it])
        }
        val audioAnime = AudioDelAnime.de(a.audioAnime)
        if (AudioDelAnime.seOfrece(contenido)) FilaDesplegable(
            e, AudioDelAnime.TITULO, AudioDelAnime.entries.map { it.nombre(contenido) }, audioAnime.ordinal, audioAnime.ayuda(contenido),
        ) { e.audioAnime(AudioDelAnime.entries[it]) }
        FilaSiNo(
            e, ConfiguracionAvanzada.SIGUIENTE_AUTOMATICO, a.siguienteAutomatico,
            ConfiguracionAvanzada.ayudaSiguienteAutomatico(tactil = false), e::siguienteAutomatico,
        )
    }
    GrupoAjustes(ConfiguracionAvanzada.Grupo.CATALOGO.titulo) {
        FilaSiNo(e, OpcionesAvanzadas.ESTRENO, a.soloEstrenoDigital, OpcionesAvanzadas.AYUDA_ESTRENO, e::soloEstrenoDigital)
        FilaSiNo(e, OpcionesAvanzadas.OCULTAR_VISTOS, a.ocultarVistos, OpcionesAvanzadas.AYUDA_OCULTAR_VISTOS, e::ocultarVistos)
        FilaSiNo(e, OpcionesAvanzadas.DIFUMINAR_SIN_VER, a.difuminarSinVer, OpcionesAvanzadas.AYUDA_DIFUMINAR_SIN_VER, e::difuminarSinVer)
    }
    GrupoAjustes(ConfiguracionAvanzada.Grupo.MANTENIMIENTO.titulo) {
        FilaEnlace(ConfiguracionAvanzada.REPETIR_PASOS, ConfiguracionAvanzada.AYUDA_REPETIR_PASOS, "lightbulb", e::repetirBienvenida)
        FilaEnlace(ConfiguracionAvanzada.RESTABLECER_DESCARTADOS, ConfiguracionAvanzada.ayudaRestablecerDescartados(contenido), "refresh", e::restablecerDescartados)
    }
    e.avisoDescartados?.let { Text(it.texto, Modifier.padding(horizontal = MARGEN_TEXTO), style = estilo(Escala.CUERPO), color = Colores.TEXTO_2) }
    GrupoAjustes(ConfiguracionAvanzada.Grupo.COPIA.titulo) {
        FilaEnlace(ConfiguracionAvanzada.GUARDAR_COPIA, ConfiguracionAvanzada.AYUDA_GUARDAR_COPIA, "download", e::guardarCopia)
        FilaEnlace(ConfiguracionAvanzada.CARGAR_COPIA, ConfiguracionAvanzada.AYUDA_CARGAR_COPIA, "chevron_right", e::cargarCopia)
    }
    e.avisoCopia?.let { Text(it.texto, Modifier.padding(horizontal = MARGEN_TEXTO), style = estilo(Escala.CUERPO), color = Colores.TEXTO_2) }
}

/**
 * Configuración avanzada › Fuentes de subtítulos: qué es (sin nombrar ningún proveedor), las instaladas con «Quitar» en
 * dos pulsaciones (la única no se quita y se dice por qué) y el campo para pegar una dirección.
 */
@Composable
private fun SeccionFuentesSubtitulos(e: EstadoAjustes) {
    val subtitulos by e.fuentesSubtitulos.collectAsState()
    var texto by remember { mutableStateOf("") }
    val anadir = { if (texto.isNotBlank()) e.anadirSubtitulos(texto) { texto = "" } }
    Explicacion(ConfiguracionAvanzada.EXPLICACION_SUBTITULOS)
    GrupoAjustes {
        subtitulos.forEachIndexed { puesto, f ->
            key(f.direccion) { Column {
                val abierta = e.fuenteAbierta == f.direccion
                FilaServicio(f.visible, FuentesSubtitulos.detalle(f), mal = false, abierta = abierta) {
                    e.avisoSubtitulos = null
                    e.abrirFuente(if (abierta) null else f.direccion)
                }
                if (abierta) {
                    Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CambiarNombre(e, f.visible, f.nombre, { e.nombrarSubtitulos(f.direccion, it) }) {
                            // La primera no sube ni la última baja.
                            if (puesto > 0) BotonCristal(FuentesSubtitulos.SUBIR, { e.moverSubtitulos(f.direccion, -1) }, icono = "expand_less")
                            if (puesto < subtitulos.lastIndex) BotonCristal(FuentesSubtitulos.BAJAR, { e.moverSubtitulos(f.direccion, 1) }, icono = "expand_more")
                            DosPulsaciones(Frases.ajustes.quitar, Frases.ajustes.otraVezParaQuitarla(tactil = false), "close") { e.quitarSubtitulos(f.direccion) }
                        }
                    }
                }
            } }
        }
    }
    FuentesSubtitulos.textoOrden(subtitulos, app.balootv.escritorio.reproductor.CONTENIDO)?.let { Explicacion(it) }
    e.avisoSubtitulos?.takeIf { e.avisoDeQuitar }?.let { Box(Modifier.padding(horizontal = MARGEN_TEXTO)) { Estado(it.texto, bien = false) } }
    GrupoAjustes(ConfiguracionAvanzada.ANADIR) {
        BloqueAjustes {
            Campo(texto, { texto = it.trim(); e.avisoSubtitulos = null }, ConfiguracionAvanzada.SUGERENCIA)
            Ayuda(ConfiguracionAvanzada.AVISO_CAMPO)
            BotonCristal(
                if (e.comprobandoSubtitulos) ConfiguracionAvanzada.COMPROBANDO else ConfiguracionAvanzada.ANADIR,
                { if (!e.comprobandoSubtitulos) anadir() }, principal = true, icono = "check",
            )
            e.avisoSubtitulos?.takeIf { !e.avisoDeQuitar }?.let { Estado(it.texto, bien = e.subtitulosAnadida) }
        }
    }
}

/** Ajustes › Cuenta: Trakt y SIMKL, una a la vez; la vinculada, primero. */
@Composable
private fun SeccionCuentas(e: EstadoAjustes) {
    val simkl by e.vinculacionSimkl.estado.collectAsState()
    Explicacion(Frases.cuentas.explica)
    val simklPrimero = simkl is EstadoVinculacion.Vinculada
    val trakt: @Composable () -> Unit = {
        GrupoAjustes("Trakt") { BloqueAjustes { SeccionTrakt(e, conAyuda = false) } }
    }
    val otra: @Composable () -> Unit = {
        GrupoAjustes("SIMKL") { BloqueAjustes { SeccionSimkl(e, conAyuda = false) } }
    }
    if (simklPrimero) { otra(); trakt() } else { trakt(); otra() }
}

/** Trakt, en la bienvenida y en Ajustes › Cuenta; [conAyuda]: con su frase de qué es (en Ajustes la dice la sección). */
@Composable
fun SeccionTrakt(e: EstadoAjustes, conAyuda: Boolean = true) {
    val estado by e.vinculacion.estado.collectAsState()
    val otra by e.vinculacionSimkl.estado.collectAsState()
    SeccionCuenta(
        "Trakt", estado, otraVinculada = otra is EstadoVinculacion.Vinculada, otra = "SIMKL",
        Frases.ventana.explicaTrakt
            .takeIf { conAyuda },
        e.vinculacion::empezar, e.vinculacion::cancelar, e.vinculacion::desvincular,
    )
}

@Composable
fun SeccionSimkl(e: EstadoAjustes, conAyuda: Boolean = true) {
    val estado by e.vinculacionSimkl.estado.collectAsState()
    val otra by e.vinculacion.estado.collectAsState()
    if (!e.vinculacionSimkl.disponible) return Ayuda(app.balootv.escritorio.simkl.VinculacionSimkl.NO_DISPONIBLE)
    SeccionCuenta(
        "SIMKL", estado, otraVinculada = otra is EstadoVinculacion.Vinculada, otra = "Trakt",
        Frases.ventana.explicaSimkl
            .takeIf { conAyuda },
        { e.vinculacionSimkl.empezar() }, e.vinculacionSimkl::cancelar, e.vinculacionSimkl::desvincular,
    )
}

/** Vincular una cuenta con un código (Trakt o SIMKL). Una a la vez: si [otraVinculada], avisa de que se desvincula. */
@Composable
private fun SeccionCuenta(
    nombre: String,
    estado: EstadoVinculacion,
    otraVinculada: Boolean,
    otra: String,
    ayuda: String?,
    empezar: () -> Unit,
    cancelar: () -> Unit,
    desvincular: () -> Unit,
) {
    when (estado) {
        EstadoVinculacion.Inactiva -> {
            ayuda?.let { Ayuda(it) }
            if (otraVinculada) Ayuda(Frases.ventana.unaCuentaALaVez(nombre, otra))
            BotonCristal(Frases.cuentas.vincular(nombre), empezar, principal = !otraVinculada, icono = "sync")
        }
        is EstadoVinculacion.Esperando -> {
            Text(Frases.ventana.abreEnElMovil, style = estilo(Escala.CUERPO), color = Colores.TEXTO_2)
            Text(estado.url, style = estilo(Escala.TITULAR, FontWeight.Bold))
            Text(Frases.ventana.escribeEsteCodigo, style = estilo(Escala.CUERPO), color = Colores.TEXTO_2)
            Text(estado.codigo, style = estilo(Escala.TITULO_1, FontWeight.Bold))
            Ayuda(Frases.ventana.seDaCuentaSolo)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BotonCristal(Frases.ventana.abrirElNavegador, { abrirWeb(estado.abrir) }, principal = true, icono = "chevron_right")
                BotonCristal(Frases.navegacion.cancelar, cancelar)
            }
        }
        is EstadoVinculacion.Vinculada -> {
            Estado(Frases.ventana.vinculadoComo(estado.usuario.takeIf { it.isNotBlank() }), bien = true)
            DosPulsaciones(Frases.ventana.desvincularEstePc, Frases.ventana.otraVezParaDesvincular, "close", desvincular)
            Ayuda(Frases.ventana.soloEnEstePc(nombre))
        }
        is EstadoVinculacion.Error -> {
            Estado(estado.mensaje, bien = false)
            BotonCristal(Frases.ventana.otraVez, empezar, principal = true, icono = "refresh")
        }
    }
}

/** Abre [url] en el navegador del sistema; solo direcciones web. */
private fun abrirWeb(url: String) {
    if (!url.startsWith("https://") && !url.startsWith("http://")) return
    runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(url)) }
}

/**
 * Ajustes › Catálogo: los tamaños de letra, «Carteles» con el estilo puesto y, debajo, las filas de Películas y de
 * Series con cuántas aparecen hoy. «Ocultar películas sin estreno digital» está en Configuración avanzada.
 */
@Composable
private fun SeccionCatalogo(e: EstadoAjustes) {
    val a by e.guardados.collectAsState()
    GrupoAjustes {
        val letra = TamanoLetra.de(a.tamanoLetra)
        FilaDesplegable(e, TamanoLetra.TITULO, TamanoLetra.entries.map { it.nombre }, letra.ordinal, TamanoLetra.AYUDA) {
            e.tamanoLetra(TamanoLetra.entries[it])
        }
        // Solo los que no quedan por debajo del texto; lo elegido se conserva para cuando el texto vuelva a Normal.
        val tamanos = TamanoDescripcion.opciones(letra)
        val pintada = TamanoDescripcion.pintada(TamanoDescripcion.de(a.tamanoDescripcion), letra)
        FilaDesplegable(e, TamanoDescripcion.TITULO, tamanos.map { it.nombre }, tamanos.indexOf(pintada), TamanoDescripcion.ayuda(letra)) {
            e.tamanoDescripcion(tamanos[it])
        }
    }
    GrupoAjustes {
        FilaAjuste(TextosCarteles.TITULO, TextosCarteles.CARTELES, "chevron_right", valor = a.carteles().actual.resumenEstilo) { e.abrirCarteles(true) }
    }
    GrupoAjustes {
        val hoy = LocalDate.now()
        val opciones = a.opcionesCatalogo()
        for (portada in listOf(Portada.PELICULAS, Portada.SERIES)) {
            FilaAjuste(
                TextosFilas.titulo(portada), null, "chevron_right", valor = TextosFilas.cuantas(ConfigCatalogo.filas(portada, hoy, opciones, RegionEnUso.actual).size),
            ) { e.abrirFilas(portada) }
        }
        val sinSeguir by e.sinSeguir.collectAsState()
        if (sinSeguir.isNotEmpty()) {
            FilaAjuste(Frases.ajustes.seriesQueNoSigues, null, "chevron_right", valor = Frases.ajustes.series(sinSeguir.size)) { e.abrirSinSeguir(true) }
        }
    }
}

/** Ajustes › Catálogo › «Series que no sigues»: pulsar una la vuelve a seguir. Sin ninguna, se vuelve a Catálogo. */
@Composable
private fun SeccionSinSeguir(e: EstadoAjustes) {
    val series by e.sinSeguir.collectAsState()
    LaunchedEffect(series.isEmpty()) { if (series.isEmpty()) { delay(ESPERA_SIN_NINGUNA_MS); e.abrirSinSeguir(false) } }
    Explicacion(Frases.ajustes.seriesQueNoSiguesTexto)
    if (series.isNotEmpty()) GrupoAjustes {
        series.forEach { s ->
            key(s.tmdb) { FilaAjuste(e.nombreDe(s), null, null, valor = Frases.acciones.volverASeguir) { e.volverASeguir(s) } }
        }
    }
    e.avisoSinSeguir?.let { (aviso, bien) -> Estado(aviso.texto, bien) }
}

/** Lo que se queda a la vista que la última se vuelve a seguir. */
private const val ESPERA_SIN_NINGUNA_MS = 1_500L

/**
 * Ajustes › Catálogo › «Filas de Películas» o «Filas de Series»: todas las filas de la pestaña en su orden. Pulsar una
 * la muestra o la oculta y los botones de su derecha la suben o la bajan. Debajo, las temáticas, que al encenderse
 * pasan a la lista de arriba, y «Restablecer», en dos pulsaciones. Se guarda al pulsar.
 */
@Composable
private fun SeccionFilas(e: EstadoAjustes, portada: Portada) {
    val a by e.guardados.collectAsState()
    val hoy = remember { LocalDate.now() }
    val todas = ConfigCatalogo.todas(portada, RegionEnUso.actual)
    val elegidas = a.filas(portada)
    val filas = elegidas.paraOrdenar(todas, hoy, e.recienApagadas)
    val aLaVista = filas.map { it.id }
    Explicacion(TextosFilas.ayuda(tactil = false))
    GrupoAjustes {
        filas.forEachIndexed { i, f ->
            key(f.id) {
                FilaQueSeOrdena(
                    f.titulo, elegidas.visible(f), primera = i == 0, ultima = i == filas.lastIndex,
                    onAlternar = { e.alternarFila(portada, f.id, enLista = true) }, onMover = { e.moverFila(portada, f.id, it, aLaVista) },
                )
            }
        }
    }
    e.avisoFilas?.texto?.takeIf { it != TextosFilas.RESTABLECIDAS }?.let { Estado(it) }
    GrupoAjustes(TextosFilas.TEMATICAS) {
        todas.filter { it.tematica }.forEach { f ->
            key(f.id) { FilaTematica(f.titulo, Temas.fechas(f), elegidas.visible(f)) { e.alternarFila(portada, f.id, enLista = false) } }
        }
    }
    Explicacion(TextosFilas.tematicas(tactil = false))
    Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        DosPulsaciones(TextosFilas.RESTABLECER, TextosFilas.confirmar(tactil = false), "refresh") { e.restablecerFilas(portada) }
        if (e.avisoFilas?.texto == TextosFilas.RESTABLECIDAS) Estado(TextosFilas.RESTABLECIDAS, bien = true) else Ayuda(TextosFilas.AYUDA_RESTABLECER)
    }
}

/**
 * Una fila de la lista que se ordena: pulsarla la muestra o la oculta y los botones de su derecha la suben o la bajan
 * ([onMover], con -1 o 1). Oculta, va atenuada entera, con sus botones, y se sigue pudiendo pulsar y mover.
 */
@Composable
fun FilaQueSeOrdena(titulo: String, visible: Boolean, primera: Boolean, ultima: Boolean, onAlternar: () -> Unit, onMover: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        FilaAjuste(titulo, null, if (visible) "check" else null, Modifier.weight(1f), valor = if (visible) null else OCULTA, encendida = visible, onClick = onAlternar)
        val tinta = if (visible) Color.White else Color.White.copy(alpha = ALFA_APAGADA)
        // En los bordes el botón no está, pero su hueco sí: las filas no cambian de ancho.
        if (!primera) BotonIcono("expand_less", { onMover(-1) }, tamano = 40.dp, descripcion = "${TextosFilas.SUBIR} $titulo", tinta = tinta)
        else Spacer(Modifier.size(40.dp))
        if (!ultima) BotonIcono("expand_more", { onMover(1) }, tamano = 40.dp, descripcion = "${TextosFilas.BAJAR} $titulo", tinta = tinta)
        else Spacer(Modifier.size(40.dp))
    }
}

/** Una fila temática, con sus fechas debajo: pulsarla la enciende o la apaga. */
@Composable
fun FilaTematica(titulo: String, fechas: String?, visible: Boolean, onAlternar: () -> Unit) =
    FilaAjuste(titulo, fechas, if (visible) "check" else null, valor = if (visible) null else OCULTA, onClick = onAlternar)

/** Lo que dice a la derecha una fila que no se ve. */
private val OCULTA: String get() = Frases.ventana.oculta

@Composable
private fun SeccionActualizacion(e: EstadoAjustes) {
    when (val a = e.actualizacion) {
        EstadoActualizacion.Nada -> Unit
        EstadoActualizacion.Mirando -> Estado(Frases.ventana.buscandoVersion)
        EstadoActualizacion.AlDia -> Estado(Frases.ventana.alDia(Construccion.VERSION), bien = true)
        is EstadoActualizacion.Nueva -> {
            Estado(Frases.ventana.hayVersion(a.a.version))
            app.balootv.cerebro.novedades.lineasDeNotas(a.a.notas).forEach { Ayuda(it) }
            BotonCristal(Frases.ventana.actualizarAhora, { e.instalar(a.a) }, principal = true, icono = "sync",
                detalle = Frases.ventana.actualizarAhoraDetalle)
        }
        is EstadoActualizacion.Bajando -> {
            Estado(Frases.ventana.descargandoVersion(a.a.version))
            Progreso(a.fraccion, Modifier.widthIn(max = 420.dp).fillMaxWidth())
        }
        is EstadoActualizacion.Fallo -> Estado(a.causa.texto, bien = false)
    }
    if (e.actualizacion !is EstadoActualizacion.Bajando && e.actualizacion !is EstadoActualizacion.Nueva) {
        BotonCristal(Frases.ventana.buscarActualizacion, { e.buscarActualizacion() }, icono = "refresh")
    }
}

/** Ajustes › Acerca de: la versión, la actualización, el código y los créditos («Repetir los primeros pasos», en la avanzada). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AcercaDe(e: EstadoAjustes) {
    GrupoAjustes {
        BloqueAjustes {
            Text(Frases.ventana.paraWindows(Construccion.VERSION, Carpetas.esDesarrollo()), style = estilo(Escala.CUERPO, FontWeight.SemiBold))
            Ayuda(Frases.ventana.tusDatos(Carpetas.datos().absolutePath))
            SeccionActualizacion(e)
        }
    }
    GrupoAjustes {
        FilaEnlace(Frases.ajustes.verElCodigo, CODIGO.removePrefix("https://"), "chevron_right") { abrirWeb(CODIGO) }
        FilaEnlace(Frases.ajustes.creditosYLicencias, null, "chevron_right") { e.creditos = true }
    }
}

@Composable
private fun FilaEnlace(titulo: String, detalle: String?, icono: String, onClick: () -> Unit) {
    val i = remember { MutableInteractionSource() }
    val luz = resaltado(i)
    val tinta = if (luz) Color.Black else Color.White
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).background(if (luz) Color.White else Color.Transparent, FILA)
            .pulsable(i, onClick).semantics { role = Role.Button }.padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(titulo, style = estilo(Escala.CUERPO, FontWeight.SemiBold), color = tinta)
            detalle?.let { Text(it, style = estilo(Escala.PIE_1), color = tinta.copy(alpha = 0.65f)) }
        }
        Icono(icono, 20.dp, tinta.copy(alpha = 0.7f))
    }
}

/** «Créditos y licencias»: la licencia y los avisos, los mismos que en el móvil, y lo propio de Windows. */
@Composable
private fun Creditos() {
    Text(CreditosBalooTV.LICENCIA, style = estilo(Escala.CUERPO, FontWeight.SemiBold))
    CreditosBalooTV.CREDITOS.forEach { Text(it, style = estilo(Escala.PIE_1), color = Colores.TEXTO_2) }
    Ayuda(Frases.ventana.hechoCon)
}
