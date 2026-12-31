package app.balootv.cerebro.carteles

import app.balootv.cerebro.catalogo.NotasCarteles
import app.balootv.cerebro.nota.Premio
import app.balootv.cerebro.nota.WebNota
import app.balootv.cerebro.textos.Escrito
import java.time.LocalDate
import kotlin.math.roundToInt

/* Como en la app de Android TV. */

/** Por dónde va un título a medias: de 0 a 1 y, en una serie, el episodio («T2 · E4»). */
data class Avance(val fraccion: Float, val escrito: Escrito? = null) {
    constructor(fraccion: Float, episodio: String) : this(fraccion, Escrito.fijo(episodio))

    val episodio: String? get() = escrito?.texto
}

/**
 * Una nota con sitio propio: lo que se lee, cuánto es de lo más que puede ser, de 0 a 1 (lo que se llena su anillo), y de
 * qué web, para su logotipo; null, con la estrella (una nota sola).
 */
data class NotaAparte(val texto: String, val parte: Float, val web: WebNota? = null)

/**
 * Lo que va pintado dentro de un cartel, ya decidido: qué imagen, qué letras y en qué estilo. Es también la clave con la
 * que se guarda la imagen compuesta: dos carteles iguales son el mismo dibujo.
 */
data class ContenidoCartel(
    val estilo: EstiloCartel,
    /** Dirección de la imagen de fondo; null, sin imagen (un gris con el nombre). */
    val imagen: String?,
    /** El título va aparte, con su logotipo o escrito; false: ya viene impreso en la imagen. */
    val conTitulo: Boolean,
    val logo: String?,
    val nombre: String,
    val genero: String?,
    /** El año o, en una serie a medias, el episodio. */
    val ano: String?,
    val nota: String?,
    val letra: LetraCartel,
    val gris: Boolean = false,
    /** Solo en la Entrada: cuántos puntos de los [PUNTOS] van llenos; 0, ninguno. */
    val puntos: Int = 0,
    val look: LookCartel = OpcionesCarteles(estilo, estilo.deSerie).look,
    /** Las notas que van fuera de la línea ([LookCartel.sitioNota] y [LookCartel.formaNotas]). */
    val aparte: List<NotaAparte> = emptyList(),
    /** Cuántas podría llevar: la letra se mide para todas, y así va igual en los carteles a los que les falta alguna. */
    val huecos: Int = aparte.size,
    val etiqueta: EtiquetaCartel? = null,
    /** Con las novedades o los premios activados, lo de las esquinas de arriba va más abajo, lleve etiqueta o no. */
    val bajan: Boolean = false,
    /** Lo que dice la etiqueta en vez de su nombre: el día, en «Episodios de esta semana». Con él no hay [etiqueta], que un cartel lleva una sola. */
    val rotulo: String? = null,
) {
    /** Si hay línea debajo del título. */
    val conLinea: Boolean get() = genero != null || ano != null || nota != null

    /** El género abreviado, si tiene forma corta: para cuando no cabe entero. */
    val generoCorto: String? get() = GenerosCartel.texto(genero, GeneroEnCartel.ABREVIADO).takeIf { it != genero }

    val escrito: Boolean get() = conLinea || aparte.isNotEmpty()

    val clave: String
        get() = "cartel:" + listOf(estilo.name, imagen, conTitulo, logo, nombre, genero, ano, nota, letra.name, gris, puntos, look, aparte, huecos, etiqueta, bajan, rotulo).joinToString("|")

    companion object {
        /** Los puntos de la línea por donde se corta la Entrada. */
        const val PUNTOS = 17

        private const val IMAGENES = "https://image.tmdb.org/t/p"

        /**
         * [cartel]: la imagen de siempre (dirección entera). [notaImdb]: si falta, la de TMDB sin decirlo; si tampoco,
         * ninguna. Sin cartel sin letras se queda el original, y entonces el título no se repite salvo en la Entrada,
         * que lo lleva siempre en el resguardo. Con la nota de cada web, a ninguna la sustituye otra.
         * [webs]: las de «Tus webs», de 0 a 100. [conClave]: hay clave de MDBList.
         */
        fun de(
            nombre: String,
            serie: Boolean,
            cartel: String?,
            ficha: FichaCartel,
            notaImdb: Float?,
            avance: Avance?,
            visto: Boolean,
            o: OpcionesCarteles,
            webs: Map<WebNota, Float> = emptyMap(),
            conClave: Boolean = false,
            hoy: LocalDate = LocalDate.now(),
            premio: Premio? = null,
            /** El tamaño de TMDB del cartel sin letras: el de las listas, o uno mayor para el cartel grande de Ajustes. */
            tamanoImagen: String = "w342",
            /** Ver [ContenidoCartel.rotulo]. Manda sobre Novedad, Temporada nueva, Próximamente y los premios, y sale con cualquier opción. */
            rotulo: String? = null,
        ): ContenidoCartel {
            val entrada = o.estilo == EstiloCartel.ENTRADA
            val limpio = ficha.limpio?.takeIf { o.arte == ArteCartel.LOGOTIPO }
            val conTitulo = entrada || limpio != null || cartel == null
            val etiqueta = if (o.conEtiquetas && rotulo == null) ReglaEtiquetas.de(ficha, o, hoy, premio) else null
            // Lo que aún no se puede ver va en gris y sin notas.
            val porSalir = etiqueta == EtiquetaCartel.PROXIMAMENTE
            val enUso = o.websEnUso(conClave)
            val nota = when (o.aspecto.nota) {
                NotaEnCartel.NINGUNA, NotaEnCartel.CADA -> null
                NotaEnCartel.IMDB -> notaImdb ?: ficha.nota
                NotaEnCartel.MEDIA -> enUso.mapNotNull(webs::get).takeIf { it.isNotEmpty() }?.average()?.toFloat()?.div(10)
                    ?: ficha.nota.takeIf { enUso == listOf(WebNota.IMDB) }
            }.takeUnless { porSalir }
            val sobre10 = o.escala == EscalaNotas.SOBRE_10
            val aparte = when {
                !o.notaAparte || porSalir -> emptyList()
                o.aspecto.nota == NotaEnCartel.CADA -> enUso.mapNotNull { w -> webs[w]?.let { NotaAparte(w.texto(it, sobre10), (it / 100).coerceIn(0f, 1f), w) } }.take(o.maximoNotas)
                else -> listOfNotNull(nota?.let { NotaAparte(NotasCarteles.texto(it), ((it * 10).roundToInt() / 100f).coerceIn(0f, 1f)) })
            }
            // Con el título pintado en el propio cartel, las notas de abajo empujarían el género y el año encima de él.
            val sinSitio = !conTitulo && aparte.isNotEmpty() && o.aspecto.nota == NotaEnCartel.CADA &&
                o.aspecto.sitioNotas == SitioNota.ABAJO && o.aspecto.formaNotas != FormaNotas.PESTANA
            return ContenidoCartel(
                estilo = o.estilo,
                imagen = limpio?.let { direccion(it, tamanoImagen) } ?: cartel,
                conTitulo = conTitulo,
                logo = ficha.logo?.takeIf { conTitulo }?.let { direccion(it, "w300") },
                nombre = nombre.takeIf { conTitulo }.orEmpty(),
                genero = if (sinSitio) null else GenerosCartel.texto(ficha.genero, o.aspecto.genero),
                ano = if (!o.aspecto.ano || sinSitio) null else avance?.episodio?.takeIf { serie } ?: ficha.ano,
                nota = nota?.takeUnless { o.notaAparte }?.let(NotasCarteles::texto),
                letra = o.letra,
                gris = porSalir || visto && o.visto == VistoEnCartel.GRIS,
                puntos = if (entrada && o.porDondeVas && avance != null) (avance.fraccion * PUNTOS).roundToInt().coerceIn(1, PUNTOS) else 0,
                look = o.look,
                aparte = aparte,
                huecos = if (o.aspecto.nota == NotaEnCartel.CADA) maxOf(aparte.size, minOf(enUso.size, o.maximoNotas)) else aparte.size,
                etiqueta = etiqueta,
                // Con rótulo, también en ese cartel: si no, la plataforma y las marcas lo pisan.
                bajan = o.bajan || rotulo != null,
                rotulo = rotulo,
            )
        }

        /** Una ruta de TMDB con su tamaño; lo que ya es una dirección entera se deja. Los logotipos en SVG los da TMDB también en PNG. */
        fun direccion(ruta: String, tamano: String): String =
            if (ruta.startsWith("/")) "$IMAGENES/$tamano${ruta.removeSuffix(".svg").let { if (it != ruta) "$it.png" else ruta }}" else ruta
    }
}
