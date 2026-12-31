package app.balootv.escritorio.ui.ajustes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.balootv.cerebro.carteles.AcabadoCartel
import app.balootv.cerebro.carteles.ArteCartel
import app.balootv.cerebro.carteles.AspectoCartel
import app.balootv.cerebro.carteles.CartelesGuardados
import app.balootv.cerebro.carteles.EjemploCartel
import app.balootv.cerebro.carteles.EscalaNotas
import app.balootv.cerebro.carteles.EstiloCartel
import app.balootv.cerebro.carteles.EtiquetaCartel
import app.balootv.cerebro.carteles.FondoCartel
import app.balootv.cerebro.carteles.FormaNotas
import app.balootv.cerebro.carteles.GeneroEnCartel
import app.balootv.cerebro.carteles.LetraCartel
import app.balootv.cerebro.carteles.NotaEnCartel
import app.balootv.cerebro.carteles.OpcionesCarteles
import app.balootv.cerebro.carteles.ReglaCarteles
import app.balootv.cerebro.carteles.SitioNota
import app.balootv.cerebro.carteles.TamanoCartel
import app.balootv.cerebro.carteles.TextosCarteles
import app.balootv.cerebro.carteles.TipoLetraCartel
import app.balootv.cerebro.carteles.VistoEnCartel
import app.balootv.cerebro.nota.EstadoMdblist
import app.balootv.cerebro.nota.WebNota
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import app.balootv.escritorio.ui.componentes.BotonCristal
import kotlinx.coroutines.delay

/** La página de «Carteles» que toca. */
@Composable
internal fun PaginaDeCarteles(e: EstadoAjustes, pagina: PaginaCarteles) = when (pagina) {
    PaginaCarteles.CARTELES -> SeccionCarteles(e)
    PaginaCarteles.DISENOS -> SeccionDisenos(e)
    PaginaCarteles.RETOCAR -> SeccionRetocar(e)
    PaginaCarteles.NOTAS -> SeccionNotas(e)
    PaginaCarteles.MDBLIST -> SeccionClaveMdblist(e)
    PaginaCarteles.ETIQUETAS -> SeccionEtiquetas(e)
}

/** Lo que cambia un ajuste de «Carteles» al elegir su opción número [Int]. */
private typealias Cambio = (CartelesGuardados, Int) -> CartelesGuardados

private fun opcion(cambio: (OpcionesCarteles, Int) -> OpcionesCarteles): Cambio = { g, i -> g.copy(actual = cambio(g.actual, i)) }

private fun aspecto(cambio: (AspectoCartel, Int) -> AspectoCartel): Cambio = opcion { o, i -> o.copy(aspecto = cambio(o.aspecto, i)) }

/**
 * Un ajuste de «Carteles» con varias opciones. Al pasar por la fila, el cartel grande enseña el título en que se nota
 * ([caso]); con el panel abierto, al pasar por cada opción se ve cómo quedaría antes de elegirla. Con [porque], en lugar
 * de lo elegido dice el motivo y no se abre ([ReglaCarteles]); lo elegido se conserva para cuando vuelva a poderse.
 */
@Composable
private fun FilaCartel(
    e: EstadoAjustes, g: CartelesGuardados, titulo: String, caso: EjemploCartel, opciones: List<String>, elegida: Int, ayuda: String,
    porque: String? = null, valor: String? = null, cambio: Cambio,
) {
    if (porque != null) {
        FilaAjuste(titulo, ayuda, null, valor = porque, onClick = null)
        return
    }
    FilaDesplegable(
        e, titulo, opciones, elegida, ayuda, valor = valor,
        onSenalar = { e.casoCartel = caso },
        onPrevia = { i -> e.casoCartel = caso; e.cartelesAPrueba = i?.let { cambio(g, it).actual } },
    ) { i -> e.casoCartel = caso; e.cambiarDisenos(null) { cambio(it, i) } }
}

/** Uno que se enciende o se apaga: el mismo desplegable, con «No» y «Sí». */
@Composable
private fun FilaCartelSiNo(e: EstadoAjustes, g: CartelesGuardados, titulo: String, caso: EjemploCartel, valor: Boolean, ayuda: String, cambio: (OpcionesCarteles, Boolean) -> OpcionesCarteles) =
    FilaCartel(e, g, titulo, caso, listOf(Frases.ventana.no, Frases.ventana.si), if (valor) 1 else 0, ayuda, cambio = opcion { o, i -> cambio(o, i == 1) })

/** Una fila que abre otra página, con su resumen a la derecha. Con [porque] está apagada y lo dice. */
@Composable
private fun FilaQueAbre(titulo: String, valor: String, ayuda: String, porque: String? = null, onClick: () -> Unit) =
    FilaAjuste(titulo, ayuda, "chevron_right".takeIf { porque == null }, valor = porque ?: valor, onClick = onClick.takeIf { porque == null })

/** Lo que se acaba de hacer («Diseño guardado»), debajo de lo que lo hizo. */
@Composable
private fun AvisoCarteles(e: EstadoAjustes) {
    e.avisoCarteles?.let { Box(Modifier.padding(horizontal = MARGEN_TEXTO)) { Estado(it.texto, bien = true) } }
}

/**
 * Ajustes › Catálogo › «Carteles»: el estilo, sus diseños y retoques, el tamaño de los carteles y de su letra, qué datos
 * llevan (con las notas y las etiquetas en su página) y sus marcas. Cada cosa se guarda al elegirla y se ve al momento
 * en el cartel grande de la izquierda y en todo el programa. «Restablecer» pide una segunda pulsación y no borra los
 * diseños guardados.
 */
@Composable
private fun SeccionCarteles(e: EstadoAjustes) {
    val a by e.guardados.collectAsState()
    val estado by e.estadoMdblist.collectAsState()
    val g = a.carteles()
    val o = g.actual
    Explicacion(Frases.ventana.comoSeVenLosCarteles)
    GrupoAjustes {
        FilaCartel(e, g, TextosCarteles.N_ESTILO, EjemploCartel.SIN_EMPEZAR, EstiloCartel.entries.map { it.nombre }, o.estilo.ordinal, o.estilo.descripcion, valor = o.resumenEstilo) { gg, i ->
            gg.conEstilo(EstiloCartel.entries[i])
        }
        FilaQueAbre(TextosCarteles.N_DISENOS, g.resumen, TextosCarteles.DISENOS) { e.irACarteles(PaginaCarteles.DISENOS) }
        FilaQueAbre(TextosCarteles.N_RETOCAR, o.resumenRetoques, TextosCarteles.RETOCAR, ReglaCarteles.retocarApagado(o)) { e.irACarteles(PaginaCarteles.RETOCAR) }
        FilaCartel(e, g, TextosCarteles.N_TAMANO, EjemploCartel.SIN_EMPEZAR, TamanoCartel.entries.map { it.nombre }, o.tamano.ordinal, TextosCarteles.TAMANO, cambio = opcion { oo, i -> oo.copy(tamano = TamanoCartel.entries[i]) })
        FilaCartel(
            e, g, TextosCarteles.N_LETRA, EjemploCartel.LETRA, LetraCartel.entries.map { it.nombre }, o.letra.ordinal, TextosCarteles.letra(o),
            porque = ReglaCarteles.letraApagada(o), cambio = opcion { oo, i -> oo.copy(letra = LetraCartel.entries[i]) },
        )
    }
    GrupoAjustes(TextosCarteles.N_DATOS) {
        FilaCartel(
            e, g, TextosCarteles.N_CARTEL, EjemploCartel.SIN_EMPEZAR, ArteCartel.entries.map { it.nombre }, o.arte.ordinal, TextosCarteles.cartel(o),
            porque = ReglaCarteles.cartelApagado(o), cambio = aspecto { s, i -> s.copy(arte = ArteCartel.entries[i]) },
        )
        // Con un género largo, para que se vea qué hace «Abreviado».
        FilaCartel(e, g, TextosCarteles.N_GENERO, EjemploCartel.GENERO_LARGO, GeneroEnCartel.entries.map { it.nombre }, o.aspecto.genero.ordinal, TextosCarteles.GENERO, cambio = aspecto { s, i -> s.copy(genero = GeneroEnCartel.entries[i]) })
        FilaCartelSiNo(e, g, TextosCarteles.N_ANO, EjemploCartel.SIN_EMPEZAR, o.aspecto.ano, TextosCarteles.ANO) { oo, si -> oo.copy(aspecto = oo.aspecto.copy(ano = si)) }
        FilaQueAbre(TextosCarteles.N_NOTAS, o.resumenNotas(estado != EstadoMdblist.SIN_CLAVE), TextosCarteles.NOTAS) { e.irACarteles(PaginaCarteles.NOTAS) }
        FilaQueAbre(TextosCarteles.N_ETIQUETAS, o.resumenEtiquetas, TextosCarteles.ETIQUETAS) { e.irACarteles(PaginaCarteles.ETIQUETAS) }
    }
    GrupoAjustes(TextosCarteles.N_MARCAS) {
        FilaCartelSiNo(e, g, TextosCarteles.N_PLATAFORMA, EjemploCartel.SIN_EMPEZAR, o.plataforma, TextosCarteles.PLATAFORMA) { oo, si -> oo.copy(plataforma = si) }
        FilaCartelSiNo(e, g, TextosCarteles.N_PROGRESO, EjemploCartel.A_MEDIAS, o.porDondeVas, TextosCarteles.POR_DONDE_VAS) { oo, si -> oo.copy(porDondeVas = si) }
        FilaCartelSiNo(e, g, TextosCarteles.N_MI_LISTA, EjemploCartel.EN_MI_LISTA, o.enMiLista, TextosCarteles.MI_LISTA) { oo, si -> oo.copy(enMiLista = si) }
        FilaCartel(e, g, TextosCarteles.N_VISTO, EjemploCartel.VISTO, VistoEnCartel.entries.map { it.nombre }, o.visto.ordinal, TextosCarteles.VISTO, cambio = opcion { oo, i -> oo.copy(visto = VistoEnCartel.entries[i]) })
    }
    Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        DosPulsaciones(TextosCarteles.N_RESTABLECER, TextosCarteles.confirmarRestablecer(tactil = false), "refresh") { e.restablecerCarteles() }
        e.avisoCarteles?.let { Estado(it.texto, bien = true) } ?: Ayuda(TextosCarteles.RESTABLECER)
    }
}

/** «Carteles» › «Notas»: qué nota se ve, cómo va la de cada web, «Tus webs» y la clave de MDBList que trae las demás. */
@Composable
private fun SeccionNotas(e: EstadoAjustes) {
    val a by e.guardados.collectAsState()
    val estado by e.estadoMdblist.collectAsState()
    val g = a.carteles()
    val o = g.actual
    val conClave = estado != EstadoMdblist.SIN_CLAVE
    val caso = EjemploCartel.SIN_EMPEZAR
    Explicacion(TextosCarteles.NOTAS)
    GrupoAjustes {
        FilaCartel(e, g, TextosCarteles.N_QUE_NOTA, caso, NotaEnCartel.entries.map { it.nombre }, o.aspecto.nota.ordinal, TextosCarteles.nota(o.aspecto.nota), cambio = aspecto { s, i -> s.copy(nota = NotaEnCartel.entries[i]) })
    }
    GrupoAjustes(TextosCarteles.N_CADA_WEB) {
        FilaCartel(
            e, g, TextosCarteles.N_SITIO, caso, SitioNota.ELEGIBLES.map { it.nombre }, SitioNota.ELEGIBLES.indexOf(o.aspecto.sitioNotas), TextosCarteles.sitioNotas(o.aspecto.sitioNotas),
            porque = ReglaCarteles.sitioApagado(o), cambio = aspecto { s, i -> s.copy(sitioNotas = SitioNota.ELEGIBLES[i]) },
        )
        val formas = FormaNotas.de(o.aspecto.sitioNotas)
        FilaCartel(
            e, g, TextosCarteles.N_FORMA, caso, formas.map { it.nombre }, formas.indexOf(o.formaNotas), TextosCarteles.formaNotas(o),
            porque = ReglaCarteles.formaNotasApagada(o), cambio = aspecto { s, i -> s.copy(formaNotas = formas[i]) },
        )
        FilaCartel(
            e, g, TextosCarteles.N_ESCALA, caso, EscalaNotas.entries.map { it.nombre }, o.escala.ordinal, TextosCarteles.ESCALA,
            porque = ReglaCarteles.sitioApagado(o), cambio = opcion { oo, i -> oo.copy(escala = EscalaNotas.entries[i]) },
        )
    }
    GrupoAjustes(TextosCarteles.N_TUS_WEBS) {
        val enUso = o.websEnUso(conClave)
        WebNota.entries.forEach { w ->
            val porque = ReglaCarteles.webApagada(o, w, conClave)
            val ayuda = TextosCarteles.web(o, w, conClave)
            if (porque != null) {
                // Sin clave, la explicación diría lo mismo que el motivo: basta con él.
                FilaAjuste(w.nombre, ayuda.takeIf { porque != ReglaCarteles.SIN_CLAVE }, null, valor = porque, onClick = null)
            } else {
                val siCabe = o.aspecto.nota == NotaEnCartel.CADA && enUso.indexOf(w) >= o.maximoNotas
                FilaCartelSiNo(e, g, w.nombre, caso, w in o.webs, if (siCabe) "${TextosCarteles.SI_CABE} · $ayuda" else ayuda) { oo, si ->
                    oo.copy(webs = if (si) oo.webs + w else oo.webs - w)
                }
            }
        }
        FilaAjuste(
            if (conClave) TextosCarteles.N_MDBLIST else TextosCarteles.N_MAS_WEBS,
            TextosCarteles.estadoMdblist(estado) ?: (if (conClave) Frases.ventana.claveDeMdblist else TextosCarteles.MAS_WEBS),
            "chevron_right", valor = TextosCarteles.valorMdblist(estado),
        ) { e.irACarteles(PaginaCarteles.MDBLIST) }
    }
}

/**
 * «Notas» › la clave gratuita de MDBList: se escribe o se pega, se comprueba antes de guardarla y se guarda cifrada. Nunca
 * se enseña. Quitarla pide una segunda pulsación.
 */
@Composable
private fun SeccionClaveMdblist(e: EstadoAjustes) {
    val estado by e.estadoMdblist.collectAsState()
    val conClave = estado != EstadoMdblist.SIN_CLAVE
    Explicacion(if (conClave) Frases.ventana.claveDeMdblist else TextosCarteles.MAS_WEBS)
    TextosCarteles.estadoMdblist(estado)?.let { Box(Modifier.padding(horizontal = MARGEN_TEXTO)) { Estado(it, bien = false) } }
    GrupoAjustes {
        BloqueAjustes {
            Campo(e.claveMdblist, { e.claveMdblist = it.trim(); e.motivoMdblist = null }, TextosCarteles.PISTA_CLAVE, secreto = true)
            if (conClave) Ayuda(Frases.ventana.cambiarClaveDeMdblist)
            e.motivoMdblist?.let { Estado(it.texto, bien = false) }
            BotonCristal(
                if (e.comprobandoMdblist) TextosCarteles.COMPROBANDO else TextosCarteles.GUARDAR, { e.guardarClaveMdblist() },
                principal = e.claveMdblist.isNotBlank() && !e.comprobandoMdblist, icono = "check",
            )
        }
    }
    AvisoCarteles(e)
    if (conClave) {
        Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            DosPulsaciones(TextosCarteles.N_QUITAR_CLAVE, TextosCarteles.confirmarQuitarClave(tactil = false), "close") { e.quitarClaveMdblist() }
            Ayuda(TextosCarteles.QUITAR_CLAVE)
        }
    }
}

/** «Carteles» › «Etiquetas»: los avisos de arriba del cartel. Al pasar por una, el cartel grande enseña un título que la lleva. */
@Composable
private fun SeccionEtiquetas(e: EstadoAjustes) {
    val a by e.guardados.collectAsState()
    val g = a.carteles()
    val o = g.actual
    Explicacion(TextosCarteles.ETIQUETAS)
    GrupoAjustes {
        FilaCartelSiNo(e, g, TextosCarteles.N_NOVEDADES, EjemploCartel.NOVEDAD, o.novedades, TextosCarteles.NOVEDADES) { oo, si -> oo.copy(novedades = si) }
        FilaCartelSiNo(e, g, TextosCarteles.N_PREMIOS, EjemploCartel.PREMIO, o.premios, TextosCarteles.PREMIOS) { oo, si -> oo.copy(premios = si) }
        FilaCartelSiNo(e, g, EtiquetaCartel.PROXIMAMENTE.nombre, EjemploCartel.POR_SALIR, o.proximamente, TextosCarteles.POR_SALIR) { oo, si -> oo.copy(proximamente = si) }
    }
}

/** «Carteles» › «Retocar el estilo»: el fondo, la letra, la forma, el acabado y el color del estilo puesto, y la vuelta a como viene. */
@Composable
private fun SeccionRetocar(e: EstadoAjustes) {
    val a by e.guardados.collectAsState()
    val g = a.carteles()
    val o = g.actual
    val caso = EjemploCartel.SIN_EMPEZAR
    Explicacion(TextosCarteles.RETOCAR)
    GrupoAjustes {
        FilaCartel(
            e, g, TextosCarteles.N_FONDO, caso, FondoCartel.entries.map { TextosCarteles.nombreFondo(o, it) }, o.aspecto.fondo.ordinal, TextosCarteles.FONDO,
            porque = ReglaCarteles.fondoApagado(o), cambio = aspecto { s, i -> s.copy(fondo = FondoCartel.entries[i]) },
        )
        FilaCartel(
            e, g, TextosCarteles.N_TIPO_LETRA, caso, TipoLetraCartel.entries.map { it.nombre }, o.aspecto.letra.ordinal, TextosCarteles.TIPO_LETRA,
            porque = ReglaCarteles.tipoLetraApagado(o), cambio = aspecto { s, i -> s.copy(letra = TipoLetraCartel.entries[i]) },
        )
    }
    GrupoAjustes(TextosCarteles.N_GENERO_NOTA_ANO) {
        val formas = ReglaCarteles.formas(o)
        FilaCartel(
            e, g, TextosCarteles.N_FORMA, caso, formas.map { it.nombre }, formas.indexOf(o.forma), TextosCarteles.forma(o),
            porque = ReglaCarteles.formaApagada(o), cambio = aspecto { s, i -> s.copy(forma = formas[i]) },
        )
        val acabados = AcabadoCartel.de(o.forma)
        val acabado = o.acabado ?: o.aspecto.acabado
        FilaCartel(
            e, g, TextosCarteles.N_ACABADO, caso, acabados.map { it.nombre }, acabados.indexOf(acabado), TextosCarteles.ACABADO,
            porque = ReglaCarteles.acabadoApagado(o), cambio = aspecto { s, i -> s.copy(acabado = acabados[i]) },
        )
        val colores = ReglaCarteles.colores(o)
        FilaCartel(
            e, g, TextosCarteles.nombreColor(o), caso, colores.map { it.nombre }, colores.indexOf(o.aspecto.color), TextosCarteles.color(o),
            porque = ReglaCarteles.colorApagado(o), cambio = aspecto { s, i -> s.copy(color = colores[i]) },
        )
    }
    Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (o.retocado) BotonCristal(TextosCarteles.N_RESTABLECER_ESTILO, { e.cambiarDisenos(Escrito { TextosCarteles.ESTILO_RESTABLECIDO }) { it.copy(actual = it.actual.conEstiloDeSerie()) } }, icono = "refresh")
        e.avisoCarteles?.let { Estado(it.texto, bien = true) } ?: Ayuda(TextosCarteles.restablecerEstilo(o))
    }
}

/**
 * «Carteles» › «Tus diseños»: hasta cinco, con nombre. Pulsar uno lo pone (y lo que había sin guardar queda en «Sin
 * guardar», para volver); el puesto se puede guardar con sus cambios, cambiar de nombre o borrar, que pide una segunda
 * pulsación.
 */
@Composable
private fun SeccionDisenos(e: EstadoAjustes) {
    val a by e.guardados.collectAsState()
    val g = a.carteles()
    Explicacion(TextosCarteles.DISENOS)
    if (g.disenos.isNotEmpty() || g.sueltas != null) {
        GrupoAjustes {
            g.disenos.forEach { d ->
                val puesto = d.id == g.activo
                FilaAjuste(
                    d.nombre, TextosCarteles.diseno(d, g), "check".takeIf { puesto && !g.conCambios },
                    valor = TextosCarteles.CON_CAMBIOS.takeIf { puesto && g.conCambios }, marcada = puesto,
                    onSenalar = { e.cartelesAPrueba = if (puesto) null else g.usar(d.id).actual },
                    alDejar = { e.cartelesAPrueba = null },
                ) { e.cartelesAPrueba = null; e.cambiarDisenos(null) { it.usar(d.id) } }
            }
            if (g.sueltas != null) {
                FilaAjuste(TextosCarteles.N_SIN_GUARDAR, TextosCarteles.SIN_GUARDAR, null, onSenalar = { e.cartelesAPrueba = g.usarSueltas().actual }, alDejar = { e.cartelesAPrueba = null }) {
                    e.cartelesAPrueba = null; e.cambiarDisenos(null) { it.usarSueltas() }
                }
            }
        }
    }
    g.puesto?.let { d ->
        GrupoAjustes(d.nombre) {
            val quieto = { e.cartelesAPrueba = null }
            if (g.conCambios) {
                FilaAjuste(TextosCarteles.N_GUARDAR_CAMBIOS, TextosCarteles.GUARDAR_CAMBIOS, "check", onSenalar = quieto) { e.cambiarDisenos(Escrito { TextosCarteles.CAMBIOS_GUARDADOS }) { it.guardarCambios() } }
            }
            val escrito = e.nombreDeDiseno
            FilaAjuste(TextosCarteles.N_CAMBIAR_NOMBRE, TextosCarteles.ahoraSeLlama(d.nombre), "edit", marcada = escrito != null, onSenalar = quieto) {
                e.nombreDeDiseno = if (escrito == null) d.nombre else null
            }
            if (escrito != null) {
                BloqueAjustes {
                    Campo(escrito, { e.nombreDeDiseno = CartelesGuardados.recortar(it.replace("\n", " ")) }, d.nombre)
                    Ayuda(TextosCarteles.NOMBRE)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BotonCristal(TextosCarteles.GUARDAR, { if (escrito.isNotBlank()) e.cambiarDisenos(null) { it.renombrar(escrito) } }, principal = escrito.isNotBlank(), icono = "check")
                        BotonCristal(Frases.navegacion.cancelar, { e.nombreDeDiseno = null })
                    }
                }
            }
            FilaDosPulsaciones(TextosCarteles.N_BORRAR, TextosCarteles.confirmarBorrar(tactil = false), TextosCarteles.BORRAR, quieto) { e.cambiarDisenos(Escrito { TextosCarteles.BORRADO }) { it.borrar() } }
        }
    }
    GrupoAjustes {
        val porque = g.nuevoApagado
        FilaAjuste(
            TextosCarteles.N_GUARDAR_NUEVO, TextosCarteles.GUARDAR_NUEVO, "bookmark_add".takeIf { porque == null }, valor = porque ?: TextosCarteles.huecosDeDisenos(g),
            onSenalar = { e.cartelesAPrueba = null },
            onClick = if (porque == null) ({ e.cambiarDisenos(Escrito { TextosCarteles.GUARDADO }) { it.guardarNuevo() } }) else null,
        )
    }
    AvisoCarteles(e)
}

/** Una fila que pide una segunda pulsación en 3 s antes de hacer algo que no se deshace (borrar un diseño). */
@Composable
private fun FilaDosPulsaciones(titulo: String, confirmar: String, ayuda: String, onSenalar: () -> Unit, onHacer: () -> Unit) {
    var pidiendo by remember { mutableStateOf(false) }
    LaunchedEffect(pidiendo) {
        if (pidiendo) {
            delay(3_000)
            pidiendo = false
        }
    }
    FilaAjuste(if (pidiendo) confirmar else titulo, ayuda, "close", marcada = pidiendo, onSenalar = onSenalar) { if (pidiendo) { pidiendo = false; onHacer() } else pidiendo = true }
}
