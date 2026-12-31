package app.balootv.cerebro.carteles

import app.balootv.cerebro.nota.EstadoMdblist
import app.balootv.cerebro.nota.Premio
import app.balootv.cerebro.nota.TextosMdblist
import app.balootv.cerebro.nota.WebNota
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import java.time.LocalDate

/** Lo que enseña el cartel de ejemplo de Ajustes, según la fila enfocada. */
enum class EjemploCartel { SIN_EMPEZAR, LETRA, GENERO_LARGO, A_MEDIAS, VISTO, EN_MI_LISTA, NOVEDAD, PREMIO, POR_SALIR }

/* Como en la app de Android TV, sin su modelo de título. */

/** Un título de muestra con lo que su cartel puede llevar. [cartel]: su imagen de siempre. [plataforma]: la dirección de su logo. [nota]: la de IMDb (sin ella, vale la de TMDB de la [ficha], como en cualquier cartel). [webs]: las de «Tus webs». */
data class TituloDeEjemplo(
    val item: TituloCartel, val nombre: String, val cartel: String?, val ficha: FichaCartel, val nota: Float?, val plataforma: String?, val webs: Map<WebNota, Float> = emptyMap(),
    /** El que ha ganado de verdad; en el ejemplo solo sale con el foco en «Premios». */
    val premio: Premio? = null,
    /** Su fotograma apaisado, para la tarjeta de «Seguir viendo» del Inicio de ejemplo. */
    val fondo: String? = null,
) {
    val serie: Boolean get() = item.serie

    /** Si en él se nota cualquier opción: cartel original y con logotipo, género, año y nota. La plataforma suma, pero no se exige. */
    val sirve: Boolean
        get() = cartel != null && ficha.limpio != null && ficha.logo != null && ficha.genero != null && ficha.ano != null && (nota ?: ficha.nota) != null

    /** Si su género es de los cortos: con uno largo la línea llena el cartel y la letra ya no puede crecer. */
    val generoCorto: Boolean get() = ficha.genero != null && ficha.genero.length <= GENERO_CORTO

    /** Si su género cambia al abreviarlo. */
    val generoLargo: Boolean
        get() = ficha.genero != null && GenerosCartel.texto(ficha.genero, GeneroEnCartel.ABREVIADO) != ficha.genero

    /** Por dónde se enseña que va, si [caso] es un título a medias. */
    fun avance(caso: EjemploCartel): Avance? =
        if (caso == EjemploCartel.A_MEDIAS) Avance(.4f, Escrito { Frases.formatos.codigoEpisodio(2, 4) }.takeIf { serie }) else null

    /** Su ficha, como si acabara de salir o estuviera por salir si [caso] es una etiqueta; si no, sin fechas, para que no lleve ninguna. */
    fun fichaDe(caso: EjemploCartel, hoy: LocalDate = LocalDate.now()): FichaCartel {
        val dia = when (caso) { EjemploCartel.NOVEDAD -> hoy.minusDays(3); EjemploCartel.POR_SALIR -> hoy.plusDays(30); else -> null }?.toString()
        return ficha.copy(estreno = dia, enCasa = dia, temporadas = emptyList(), conFechas = true)
    }

    fun premioDe(caso: EjemploCartel): Premio? = premio.takeIf { caso == EjemploCartel.PREMIO }

    private companion object {
        const val GENERO_CORTO = 6
    }
}

/** Qué título enseña cada caso. El mismo en todos los que se pueda, para que al pasar de fila solo cambie lo que se toca. */
class EjemplosCarteles private constructor(
    private val principal: TituloDeEjemplo,
    private val otros: Map<EjemploCartel, TituloDeEjemplo>,
) {
    fun de(caso: EjemploCartel): TituloDeEjemplo = otros[caso] ?: principal

    companion object {
        /**
         * Los mejores de [titulos], que vienen en el orden de la muestra ([TitulosDeMuestra]). Mandan los que tienen plataforma, y
         * entre iguales, el primero. Null si no sirve ninguno: entonces la vista previa deja su hueco, nunca un título inventado.
         */
        fun elegir(titulos: List<TituloDeEjemplo>): EjemplosCarteles? {
            val buenos = titulos.filter { it.sirve }.sortedBy { it.plataforma == null }
            val principal = buenos.firstOrNull() ?: return null
            return EjemplosCarteles(
                principal,
                buildMap {
                    if (!principal.generoCorto) buenos.firstOrNull { it.generoCorto }?.let { put(EjemploCartel.LETRA, it) }
                    // «Abreviado» solo se nota con un género de los largos.
                    if (!principal.generoLargo) buenos.firstOrNull { it.generoLargo }?.let { put(EjemploCartel.GENERO_LARGO, it) }
                    // En una serie a medias, el año deja su sitio al episodio.
                    if (!principal.serie) buenos.firstOrNull { it.serie }?.let { put(EjemploCartel.A_MEDIAS, it) }
                    // Uno que lo haya ganado de verdad. Si no ha llegado ninguno, el caso sale sin etiqueta: no se le pone a quien no lo tiene.
                    if (principal.premio == null) buenos.firstOrNull { it.premio != null }?.let { put(EjemploCartel.PREMIO, it) }
                },
            )
        }
    }
}

/** Lo que se lee a la izquierda en la pantalla Carteles, según la fila enfocada. */
object TextosCarteles {
    /** Los nombres de las filas de la pantalla, iguales en todas las apps. */
    val TITULO: String get() = Frases.ajustes.carteles
    val N_ESTILO: String get() = Frases.ajustes.estilo
    val N_TAMANO: String get() = Frases.ajustes.tamanoDeLosCarteles
    val N_LETRA: String get() = Frases.ajustes.tamanoDeLetra
    val N_DATOS: String get() = Frases.ajustes.datosDelCartel
    val N_CARTEL: String get() = Frases.ajustes.cartel
    val N_GENERO: String get() = Frases.ajustes.genero
    val N_ANO: String get() = Frases.ajustes.ano
    val N_MARCAS: String get() = Frases.ajustes.marcas
    val N_PLATAFORMA: String get() = Frases.ajustes.logoDeLaPlataforma
    val N_PROGRESO: String get() = Frases.ajustes.progreso
    val N_MI_LISTA: String get() = Frases.ajustes.enMiLista
    val N_VISTO: String get() = Frases.ajustes.yaVisto
    val N_RESTABLECER: String get() = Frases.ajustes.restablecer
    val RESTABLECIDOS: String get() = Frases.ajustes.cartelesRestablecidos
    val N_NOTAS: String get() = Frases.ajustes.notas
    val N_ETIQUETAS: String get() = Frases.ajustes.etiquetas
    val N_DISENOS: String get() = Frases.ajustes.tusDisenos
    val N_RETOCAR: String get() = Frases.ajustes.retocarEstilo
    val N_MAS_WEBS: String get() = Frases.ajustes.anadirMasWebs
    val N_MDBLIST: String get() = Frases.ajustes.claveDeMdblist
    val N_QUE_NOTA: String get() = Frases.ajustes.queNota
    val N_CADA_WEB: String get() = Frases.ajustes.notaDeCadaWeb
    val N_SITIO: String get() = Frases.ajustes.sitio
    val N_FORMA: String get() = Frases.ajustes.forma
    val N_ESCALA: String get() = Frases.ajustes.escala
    val N_TUS_WEBS: String get() = Frases.ajustes.tusWebs
    val SI_CABE: String get() = Frases.ajustes.siCabe
    val N_NOVEDADES: String get() = Frases.ajustes.novedades
    val N_PREMIOS: String get() = Frases.ajustes.premios
    val N_FONDO: String get() = Frases.ajustes.fondoDelTexto
    val N_TIPO_LETRA: String get() = Frases.ajustes.tipoDeLetra
    val N_GENERO_NOTA_ANO: String get() = Frases.ajustes.generoNotaYAno
    val N_ACABADO: String get() = Frases.ajustes.acabado
    val N_RESTABLECER_ESTILO: String get() = Frases.ajustes.restablecerEstilo
    val ESTILO_RESTABLECIDO: String get() = Frases.ajustes.estiloRestablecido
    val N_SIN_GUARDAR: String get() = Frases.ajustes.sinGuardar
    val CON_CAMBIOS: String get() = Frases.ajustes.conCambios
    val N_GUARDAR_CAMBIOS: String get() = Frases.ajustes.guardarLosCambios
    val CAMBIOS_GUARDADOS: String get() = Frases.ajustes.cambiosGuardados
    val N_CAMBIAR_NOMBRE: String get() = Frases.ajustes.cambiarElNombre
    val N_BORRAR: String get() = Frases.ajustes.borrarDiseno
    val BORRADO: String get() = Frases.ajustes.disenoBorrado
    val N_GUARDAR_NUEVO: String get() = Frases.ajustes.guardarComoNuevo
    val GUARDADO: String get() = Frases.ajustes.disenoGuardado
    val GUARDAR: String get() = Frases.ajustes.guardar
    val PISTA_CLAVE: String get() = Frases.ajustes.tuClaveDeMdblist
    val COMPROBANDO: String get() = Frases.ajustes.comprobandoClave
    val CLAVE_GUARDADA: String get() = Frases.ajustes.claveGuardada
    val N_QUITAR_CLAVE: String get() = Frases.ajustes.quitarLaClave
    val CLAVE_QUITADA: String get() = Frases.ajustes.claveQuitada

    fun confirmarQuitarClave(tactil: Boolean): String = Frases.ajustes.otraVezParaQuitarla(tactil)
    fun confirmarBorrar(tactil: Boolean): String = Frases.ajustes.otraVezParaBorrarlo(tactil)

    fun nombreColor(o: OpcionesCarteles): String = if (o.estilo == EstiloCartel.ENTRADA) Frases.ajustes.colorDeLaEntrada else Frases.ajustes.colorDeLasPestanas

    fun nombreFondo(o: OpcionesCarteles, f: FondoCartel): String = if (f == FondoCartel.DEL_ESTILO) Frases.ajustes.elDe(o.estilo.nombre) else f.nombre

    fun ahoraSeLlama(nombre: String): String = Frases.ajustes.seLlama(nombre)

    fun huecosDeDisenos(g: CartelesGuardados): String = Frases.ajustes.huecos(g.disenos.size, CartelesGuardados.MAXIMO)

    /** Lo que se lee a la derecha de la fila de la clave de MDBList. */
    fun valorMdblist(e: EstadoMdblist): String = when (e) {
        EstadoMdblist.SIN_CLAVE -> Frases.ajustes.claveGratuita
        EstadoMdblist.FUNCIONA -> Frases.ajustes.funcionando
        EstadoMdblist.AGOTADA -> Frases.ajustes.agotadaPorHoy
        EstadoMdblist.CLAVE_MALA -> Frases.ajustes.claveNoValida
    }

    /** Un diseño guardado en un aparato táctil: lo mismo que [diseno], con «Toca». */
    fun diseno(d: DisenoCartel, g: CartelesGuardados, tactil: Boolean): String =
        if (tactil && d.id == g.activo && g.conCambios) Frases.carteles.disenoConCambiosTactil else diseno(d, g)

    fun confirmarRestablecer(tactil: Boolean): String = Frases.ajustes.otraVezParaRestablecer(tactil)

    val CARTELES: String get() = Frases.carteles.comoSeVen
    val TAMANO: String get() = Frases.carteles.tamano
    val LETRA: String get() = Frases.carteles.letra
    val GENERO: String get() = Frases.carteles.genero
    val ANO: String get() = Frases.carteles.ano
    val NOTAS: String get() = Frases.carteles.notas
    val ESCALA: String get() = Frases.carteles.explicaEscala
    val ETIQUETAS: String get() = Frases.carteles.etiquetas
    val NOVEDADES: String get() = Frases.carteles.novedades(ReglaEtiquetas.DIAS_NOVEDAD.toInt())
    val PREMIOS: String get() = Frases.carteles.premios
    val POR_SALIR: String get() = Frases.carteles.porSalir
    val MAS_WEBS: String get() = Frases.carteles.masWebs(TextosMdblist.WEB)
    val CLAVE: String get() = Frases.carteles.clave
    val CAMBIAR_CLAVE: String get() = Frases.carteles.cambiarClave
    val QUITAR_CLAVE: String get() = Frases.carteles.quitarClave

    fun nota(n: NotaEnCartel): String = when (n) {
        NotaEnCartel.NINGUNA -> Frases.carteles.explicaSinNotas
        NotaEnCartel.IMDB -> Frases.carteles.explicaImdb
        NotaEnCartel.MEDIA -> Frases.carteles.explicaMedia
        NotaEnCartel.CADA -> Frases.carteles.explicaCadaWeb
    }

    fun sitioNotas(s: SitioNota): String =
        if (s == SitioNota.COLUMNA) Frases.carteles.notasEnColumna else Frases.carteles.notasEnFila

    fun formaNotas(o: OpcionesCarteles): String = Frases.carteles.cabenPorCartel(o.maximoNotas, sinCrecer(o))

    /** Con cuatro notas abajo en píldoras o en pestaña la fila ya va llena. */
    private fun sinCrecer(o: OpcionesCarteles) =
        o.aspecto.nota == NotaEnCartel.CADA && o.sitioNota == SitioNota.ABAJO && o.estilo != EstiloCartel.ENTRADA && (o.formaNotas == FormaNotas.PILDORAS || o.formaNotas == FormaNotas.PESTANA)

    fun letra(o: OpcionesCarteles): String = if (sinCrecer(o)) Frases.carteles.letraSinCrecer() else LETRA

    /** Con el foco en una de «Tus webs». */
    fun web(o: OpcionesCarteles, w: WebNota, conClave: Boolean): String = when {
        w.conClave && !conClave -> Frases.carteles.webConClave
        o.aspecto.nota == NotaEnCartel.MEDIA -> Frases.carteles.webEnLaMedia
        o.aspecto.nota == NotaEnCartel.CADA -> Frases.carteles.webEnCadaUna(o.maximoNotas)
        else -> Frases.carteles.webSinUsar
    }

    /** Cómo va la clave, si algo falla. */
    fun estadoMdblist(e: EstadoMdblist): String? = when (e) {
        EstadoMdblist.AGOTADA -> Frases.carteles.consultasAgotadas
        EstadoMdblist.CLAVE_MALA -> Frases.carteles.claveMala
        else -> null
    }
    val MARCAS: String get() = Frases.carteles.marcas
    val PLATAFORMA: String get() = Frases.carteles.plataforma
    val POR_DONDE_VAS: String get() = Frases.carteles.porDondeVas
    val MI_LISTA: String get() = Frases.carteles.miLista
    val VISTO: String get() = Frases.carteles.visto
    val RESTABLECER: String get() = Frases.carteles.restablecer
    val DISENOS: String get() = Frases.carteles.disenos
    val RETOCAR: String get() = Frases.carteles.retocar
    val NOMBRE: String get() = Frases.carteles.nombre(CartelesGuardados.LARGO_NOMBRE)
    val SIN_GUARDAR: String get() = Frases.carteles.sinGuardar
    val GUARDAR_CAMBIOS: String get() = Frases.carteles.guardarCambios
    val BORRAR: String get() = Frases.carteles.borrar
    val GUARDAR_NUEVO: String get() = Frases.carteles.guardarNuevo
    val FONDO: String get() = Frases.carteles.fondo
    val TIPO_LETRA: String get() = Frases.carteles.tipoLetra
    val ACABADO: String get() = Frases.carteles.acabado

    fun forma(o: OpcionesCarteles): String =
        if (ReglaCarteles.formas(o).size < FormaCartel.entries.size) Frases.carteles.formaConNotasAbajo
        else Frases.carteles.formaDeLosDatos

    fun color(o: OpcionesCarteles): String =
        if (o.estilo == EstiloCartel.ENTRADA) Frases.carteles.colorDeLaEntrada else Frases.carteles.colorDeLasPestanas

    fun restablecerEstilo(o: OpcionesCarteles): String = Frases.carteles.restablecerEstilo(o.estilo.nombre)

    /** Lo que se lee con el foco en un diseño guardado. */
    fun diseno(d: DisenoCartel, g: CartelesGuardados): String = when {
        d.id != g.activo -> Frases.carteles.disenoPorUsar(d.opciones.resumenEstilo)
        g.conCambios -> Frases.carteles.disenoConCambios
        else -> Frases.carteles.disenoEnUso(d.opciones.resumenEstilo)
    }

    fun cartel(o: OpcionesCarteles): String =
        if (o.arte == ArteCartel.ORIGINAL && o.escrito) Frases.carteles.originalTapado
        else Frases.carteles.originalOLogotipo
}
