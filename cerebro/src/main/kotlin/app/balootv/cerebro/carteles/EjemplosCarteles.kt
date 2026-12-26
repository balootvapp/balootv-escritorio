package app.balootv.cerebro.carteles

import app.balootv.cerebro.nota.EstadoMdblist
import app.balootv.cerebro.nota.Premio
import app.balootv.cerebro.nota.TextosMdblist
import app.balootv.cerebro.nota.WebNota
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
        if (caso == EjemploCartel.A_MEDIAS) Avance(.4f, "T2 · E4".takeIf { serie }) else null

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
    const val TITULO = "Carteles"
    const val N_ESTILO = "Estilo"
    const val N_TAMANO = "Tamaño de los carteles"
    const val N_LETRA = "Tamaño de letra"
    const val N_DATOS = "Datos del cartel"
    const val N_CARTEL = "Cartel"
    const val N_GENERO = "Género"
    const val N_ANO = "Año"
    const val N_MARCAS = "Marcas"
    const val N_PLATAFORMA = "Logo de la plataforma"
    const val N_PROGRESO = "Progreso"
    const val N_MI_LISTA = "En Mi lista"
    const val N_VISTO = "Ya visto"
    const val N_RESTABLECER = "Restablecer"
    const val RESTABLECIDOS = "Carteles restablecidos"
    const val N_NOTAS = "Notas"
    const val N_ETIQUETAS = "Etiquetas"
    const val N_DISENOS = "Tus diseños"
    const val N_RETOCAR = "Retocar el estilo"
    const val N_MAS_WEBS = "Añadir más webs"
    const val N_MDBLIST = "Clave de MDBList"
    const val N_QUE_NOTA = "Qué nota se ve"
    const val N_CADA_WEB = "Nota de cada web"
    const val N_SITIO = "Sitio"
    const val N_FORMA = "Forma"
    const val N_ESCALA = "Escala"
    const val N_TUS_WEBS = "Tus webs"
    const val SI_CABE = "Si cabe"
    const val N_NOVEDADES = "Novedades"
    const val N_PREMIOS = "Premios"
    const val N_FONDO = "Fondo del texto"
    const val N_TIPO_LETRA = "Letra"
    const val N_GENERO_NOTA_ANO = "Género, nota y año"
    const val N_ACABADO = "Acabado"
    const val N_RESTABLECER_ESTILO = "Restablecer el estilo"
    const val ESTILO_RESTABLECIDO = "Estilo restablecido"
    const val N_SIN_GUARDAR = "Sin guardar"
    const val CON_CAMBIOS = "Con cambios"
    const val N_GUARDAR_CAMBIOS = "Guardar los cambios"
    const val CAMBIOS_GUARDADOS = "Cambios guardados"
    const val N_CAMBIAR_NOMBRE = "Cambiar el nombre"
    const val N_BORRAR = "Borrar este diseño"
    const val BORRADO = "Diseño borrado"
    const val N_GUARDAR_NUEVO = "Guardar como nuevo"
    const val GUARDADO = "Diseño guardado"
    const val GUARDAR = "Guardar"
    const val PISTA_CLAVE = "Tu clave de MDBList"
    const val COMPROBANDO = "Comprobando la clave…"
    const val CLAVE_GUARDADA = "Clave guardada"
    const val N_QUITAR_CLAVE = "Quitar la clave"
    const val CLAVE_QUITADA = "Clave quitada"

    fun confirmar(que: String, tactil: Boolean): String = "${if (tactil) "Toca" else "Pulsa"} otra vez para $que"

    fun nombreColor(o: OpcionesCarteles): String = if (o.estilo == EstiloCartel.ENTRADA) "Color de la entrada" else "Color de las pestañas"

    fun nombreFondo(o: OpcionesCarteles, f: FondoCartel): String = if (f == FondoCartel.DEL_ESTILO) "El de ${o.estilo.nombre}" else f.nombre

    fun ahoraSeLlama(nombre: String): String = "Ahora se llama «$nombre»."

    fun huecosDeDisenos(g: CartelesGuardados): String = "${g.disenos.size} de ${CartelesGuardados.MAXIMO}"

    /** Lo que se lee a la derecha de la fila de la clave de MDBList. */
    fun valorMdblist(e: EstadoMdblist): String = when (e) {
        EstadoMdblist.SIN_CLAVE -> "Clave gratuita"
        EstadoMdblist.FUNCIONA -> "Funcionando"
        EstadoMdblist.AGOTADA -> "Agotada por hoy"
        EstadoMdblist.CLAVE_MALA -> "Clave no válida"
    }

    /** Un diseño guardado en un aparato táctil: lo mismo que [diseno], con «Toca». */
    fun diseno(d: DisenoCartel, g: CartelesGuardados, tactil: Boolean): String = diseno(d, g).let { if (tactil) it.replace("Pulsa", "Toca") else it }

    fun confirmarRestablecer(tactil: Boolean): String = "${if (tactil) "Toca" else "Pulsa"} otra vez para restablecer"

    const val CARTELES = "Cómo se ven los carteles en toda la app."
    const val TAMANO = "Más grandes se ven mejor, pero caben menos en cada fila. «Seguir viendo» crece igual."
    const val LETRA = "Para el género, el año y las notas, en todos los estilos. Si una línea no cabe, se ajusta o el género aparece abreviado."
    const val GENERO = "Va debajo del título. Abreviado acorta los largos, como Sci-Fi o Docu."
    const val ANO = "Va debajo del título. En una serie empezada se muestra tu episodio."
    const val NOTAS = "Qué notas se ven, dónde y de qué webs."
    const val ESCALA = "La de cada web, como 8,2 en IMDb o 86% en Rotten Tomatoes, o todas sobre 10 para compararlas."
    const val ETIQUETAS = "Los avisos de la parte superior del cartel."
    const val NOVEDADES = "Lo que se puede ver en casa desde hace ${ReglaEtiquetas.DIAS_NOVEDAD} días o menos, también una temporada nueva. Baja un poco las marcas de arriba para dejarle sitio."
    const val PREMIOS = "Las ganadoras de un Óscar o un Emmy. Si el título lleva otra etiqueta, se muestra esa."
    const val POR_SALIR = "Lo que aún no se puede ver en casa, como un estreno en cines. Va en gris y sin notas."
    const val MAS_WEBS = "Crea una cuenta gratuita en ${TextosMdblist.WEB} y copia tu clave en Preferences › API. Con ella llegan las notas de Rotten Tomatoes, Metacritic, Trakt y Letterboxd."
    const val CLAVE = "Con ella llegan las notas de Rotten Tomatoes, Metacritic, Trakt y Letterboxd. Está cifrada en este dispositivo."
    const val CAMBIAR_CLAVE = "Sustituye la clave de MDBList guardada en este dispositivo."
    const val QUITAR_CLAVE = "Quedan IMDb y TMDB. Las webs que tenías elegidas vuelven si añades otra clave."

    fun nota(n: NotaEnCartel): String = when (n) {
        NotaEnCartel.NINGUNA -> "Los carteles, sin notas."
        NotaEnCartel.IMDB -> "La nota de IMDb. Si no la tiene, se muestra la de TMDB o ninguna."
        NotaEnCartel.MEDIA -> "Una sola nota sobre 10, con la media de las webs que elijas. La calcula BalooTV."
        NotaEnCartel.CADA -> "Una nota por web, con su logotipo. Si a un título le falta alguna, no se sustituye por otra."
    }

    fun sitioNotas(s: SitioNota): String =
        if (s == SitioNota.COLUMNA) "En columna. Lo ya visto y Mi lista pasan a la izquierda, bajo la plataforma." else "En fila, debajo del título."

    fun formaNotas(o: OpcionesCarteles): String = "Caben ${o.maximoNotas} por cartel." + if (sinCrecer(o)) " Con ${if (o.maximoNotas > 4) "cuatro o más" else "cuatro"}, su letra no puede crecer." else ""

    /** Con cuatro notas abajo en píldoras o en pestaña la fila ya va llena. */
    private fun sinCrecer(o: OpcionesCarteles) =
        o.aspecto.nota == NotaEnCartel.CADA && o.sitioNota == SitioNota.ABAJO && o.estilo != EstiloCartel.ENTRADA && (o.formaNotas == FormaNotas.PILDORAS || o.formaNotas == FormaNotas.PESTANA)

    fun letra(o: OpcionesCarteles): String = if (sinCrecer(o)) "$LETRA Con cuatro notas abajo, la de las notas no puede crecer." else LETRA

    /** Con el foco en una de «Tus webs». */
    fun web(o: OpcionesCarteles, w: WebNota, conClave: Boolean): String = when {
        w.conClave && !conClave -> "Llega con tu clave gratuita de MDBList, en «Añadir más webs»."
        o.aspecto.nota == NotaEnCartel.MEDIA -> "Cuenta para la media."
        o.aspecto.nota == NotaEnCartel.CADA -> "Caben ${o.maximoNotas} por cartel. Aparecen las primeras de la lista que tenga cada título."
        else -> "Se usa con la media de tus webs o con la nota de cada una."
    }

    /** Cómo va la clave, si algo falla. */
    fun estadoMdblist(e: EstadoMdblist): String? = when (e) {
        EstadoMdblist.AGOTADA -> "Las consultas de hoy a MDBList se han agotado. Las notas que faltan llegan mañana."
        EstadoMdblist.CLAVE_MALA -> "MDBList no reconoce tu clave. Cámbiala para seguir viendo todas las notas."
        else -> null
    }
    const val MARCAS = "El logo de la plataforma, el progreso, Mi lista y lo ya visto."
    const val PLATAFORMA = "La plataforma donde está disponible, arriba a la izquierda."
    const val POR_DONDE_VAS = "Una barra en la parte inferior con lo que llevas visto. En el estilo Entrada son los puntos de la línea."
    const val MI_LISTA = "Un marcador en lo que has guardado. En lo ya visto solo aparece la marca de visto."
    const val VISTO = "Cómo se distingue lo que ya has visto."
    const val RESTABLECER = "Vuelve a los carteles por defecto. Tus diseños guardados se conservan."
    const val DISENOS = "Guarda los carteles con un nombre y cambia de unos a otros."
    const val RETOCAR = "El fondo, la letra, la forma y el color del estilo elegido. Cada estilo recuerda sus cambios."
    const val NOMBRE = "Hasta ${CartelesGuardados.LARGO_NOMBRE} letras. Por ejemplo, Cine de noche."
    const val SIN_GUARDAR = "Los carteles que tenías antes de cambiar de diseño."
    const val GUARDAR_CAMBIOS = "Sustituye lo guardado por lo que ves ahora."
    const val BORRAR = "Se quita de tus diseños. Los carteles no cambian."
    const val GUARDAR_NUEVO = "Guarda los carteles como están ahora. Su tamaño va aparte y no cambia con el diseño."
    const val FONDO = "El degradado de la parte inferior, para que el texto se lea bien."
    const val TIPO_LETRA = "La del género, el año y la nota que va con ellos."
    const val ACABADO = "El color y el relieve de la forma elegida."

    fun forma(o: OpcionesCarteles): String =
        if (ReglaCarteles.formas(o).size < FormaCartel.entries.size) "Con las notas abajo no caben la pestaña ni la barra."
        else "Cómo van el género, la nota y el año."

    fun color(o: OpcionesCarteles): String =
        if (o.estilo == EstiloCartel.ENTRADA) "El de la parte inferior de la entrada." else "El de todo lo que va en una pestaña."

    fun restablecerEstilo(o: OpcionesCarteles): String = "Deja ${o.estilo.nombre} con sus valores por defecto, también los datos del cartel."

    /** Lo que se lee con el foco en un diseño guardado. */
    fun diseno(d: DisenoCartel, g: CartelesGuardados): String = when {
        d.id != g.activo -> "${d.opciones.resumenEstilo}. Pulsa para usarlo."
        g.conCambios -> "Tiene cambios sin guardar. Pulsa para deshacerlos."
        else -> "${d.opciones.resumenEstilo}. Es el que está en uso."
    }

    fun cartel(o: OpcionesCarteles): String =
        if (o.arte == ArteCartel.ORIGINAL && o.escrito) "El original ya incluye el título y los datos añadidos pueden taparlo. Con logotipo no ocurre."
        else "El original incluye el título en la imagen. Con logotipo, la imagen va sin texto y el título en la parte inferior."
}
