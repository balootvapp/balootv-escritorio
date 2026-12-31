package app.balootv.cerebro.textos.ingles

import app.balootv.cerebro.carteles.AcabadoCartel
import app.balootv.cerebro.carteles.ArteCartel
import app.balootv.cerebro.carteles.ColorDePestana
import app.balootv.cerebro.carteles.EscalaNotas
import app.balootv.cerebro.carteles.EstiloCartel
import app.balootv.cerebro.carteles.EtiquetaCartel
import app.balootv.cerebro.carteles.FondoCartel
import app.balootv.cerebro.carteles.FormaCartel
import app.balootv.cerebro.carteles.FormaNotas
import app.balootv.cerebro.carteles.GeneroEnCartel
import app.balootv.cerebro.carteles.LetraCartel
import app.balootv.cerebro.carteles.NotaEnCartel
import app.balootv.cerebro.carteles.SitioNota
import app.balootv.cerebro.carteles.TipoLetraCartel
import app.balootv.cerebro.carteles.VistoEnCartel
import app.balootv.cerebro.textos.FrasesCarteles

open class FrasesCartelesIngles : FrasesCarteles() {
    override fun diseno(nombre: String, conCambios: Boolean): String = if (conCambios) "$nombre, with changes" else nombre
    override fun guardados(n: Int): String = when (n) { 0 -> "None"; 1 -> "1 saved"; else -> "$n saved" }
    override fun maximo(n: Int): String = "Limit of $n"
    override val yaGuardado: String get() = "Already saved"
    override fun retoques(n: Int): String = when (n) { 0 -> "No changes"; 1 -> "1 change"; else -> "$n changes" }
    override fun marcasPuestas(n: Int, total: Int): String = when (n) { total -> "All"; 0 -> "None"; else -> "$n of $total" }
    override fun webs(n: Int): String = if (n == 1) "1 site" else "$n sites"
    override fun mediaDeWebs(n: Int): String = "Average of ${webs(n)}"
    override fun websYSitio(n: Int, sitio: String): String = "${webs(n)}, ${sitio.lowercase()}"
    override fun novedades(dias: Int): String = "Titles available to watch at home for $dias days or less, including new seasons. The badges at the top move down a little to make room."
    override fun masWebs(web: String): String = "Create a free account on $web and copy your key from Preferences › API. It brings in ratings from Rotten Tomatoes, Metacritic, Trakt, and Letterboxd."
    override fun nombre(largo: Int): String = "Up to $largo letters. For example, Movie night."
    override fun letraSinCrecer(): String = "$letra With four ratings at the bottom, their text can’t get larger."
    override fun cabenPorCartel(maximo: Int, sinCrecer: Boolean): String = "$maximo fit on each poster." +
        if (!sinCrecer) "" else if (maximo > 4) " With four or more, their text can’t get larger." else " With four, their text can’t get larger."
    override fun estiloModificado(estilo: String): String = "$estilo, customized"
    override val personalizado: String get() = "Custom"
    override val comoSeVen: String get() = "How posters look throughout the app."
    override val tamano: String get() = "Larger ones are easier to see, but fewer fit in each row. “Continue watching” grows the same way."
    override val letra: String get() = "For the genre, the year, and the ratings, in every style. If a line doesn’t fit, it adjusts or the genre is shortened."
    override val genero: String get() = "Goes below the title. Short trims long names, like Sci-fi or Doc."
    override val ano: String get() = "Goes below the title. For a show you’ve started, your episode appears instead."
    override val notas: String get() = "Which ratings appear, where, and from which sites."
    override val explicaEscala: String get() = "Each site’s own, like 8.2 on IMDb or 86% on Rotten Tomatoes, or all out of 10 to compare them."
    override val etiquetas: String get() = "The labels at the top of the poster."
    override val premios: String get() = "Oscar or Emmy winners. If the title has another label, that one appears instead."
    override val porSalir: String get() = "Titles you can’t watch at home yet, like a movie in theaters. Shown in gray, without ratings."
    override val clave: String get() = "It adds ratings from Rotten Tomatoes, Metacritic, Trakt, and Letterboxd. It’s encrypted on this device."
    override val cambiarClave: String get() = "Replaces the MDBList key saved on this device."
    override val quitarClave: String get() = "IMDb and TMDB stay. The sites you had chosen come back if you add another key."
    override val explicaSinNotas: String get() = "Posters without ratings."
    override val explicaImdb: String get() = "The IMDb rating. If there isn’t one, the TMDB rating or none is shown."
    override val explicaMedia: String get() = "A single rating out of 10, the average of the sites you choose. BalooTV works it out."
    override val explicaCadaWeb: String get() = "One rating per site, with its logo. If a title is missing one, it isn’t replaced with another."
    override val notasEnColumna: String get() = "In a column. The watched and My list badges move to the left, below the platform."
    override val notasEnFila: String get() = "In a row, below the title."
    override val webConClave: String get() = "Available with your free MDBList key, in “Add more sites”."
    override val webEnLaMedia: String get() = "Counts toward the average."
    override fun webEnCadaUna(maximo: Int): String = "$maximo fit on each poster. The first ones on the list that each title has are shown."
    override val webSinUsar: String get() = "Used with the average of your sites or with one rating per site."
    override val consultasAgotadas: String get() = "Today’s MDBList requests have run out. The missing ratings will arrive tomorrow."
    override val claveMala: String get() = "MDBList doesn’t recognize your key. Change it to keep seeing all the ratings."
    override val marcas: String get() = "The platform logo, progress, My list, and watched titles."
    override val plataforma: String get() = "The platform where it’s available, at the top left."
    override val porDondeVas: String get() = "A bar at the bottom showing how much you’ve watched. In the Ticket style, it’s the dots on the line."
    override val miLista: String get() = "A bookmark on what you’ve saved. Watched titles only show the watched badge."
    override val visto: String get() = "How titles you’ve watched stand out."
    override val restablecer: String get() = "Goes back to the default posters. Your saved designs are kept."
    override val disenos: String get() = "Save your posters with a name and switch between them."
    override val retocar: String get() = "The background, font, shape, and color of the chosen style. Each style remembers its changes."
    override val sinGuardar: String get() = "The posters you had before switching designs."
    override val guardarCambios: String get() = "Replaces the saved design with what you see now."
    override val borrar: String get() = "Removes it from your designs. Your posters don’t change."
    override val guardarNuevo: String get() = "Saves the posters as they are now. Their size is separate and doesn’t change with the design."
    override val fondo: String get() = "The gradient at the bottom that keeps the text readable."
    override val tipoLetra: String get() = "For the genre, the year, and the rating next to them."
    override val acabado: String get() = "The color and depth of the chosen shape."
    override val formaConNotasAbajo: String get() = "With ratings at the bottom, the tab and bar don’t fit."
    override val formaDeLosDatos: String get() = "How the genre, rating, and year appear."
    override val colorDeLaEntrada: String get() = "The color of the bottom of the ticket."
    override val colorDeLasPestanas: String get() = "The color of everything in a tab."
    override fun restablecerEstilo(estilo: String): String = "Returns $estilo to its defaults, including the poster info."
    override fun disenoPorUsar(resumen: String): String = "$resumen. Select to use it."
    override val disenoConCambios: String get() = "It has unsaved changes. Select to undo them."
    override fun disenoEnUso(resumen: String): String = "$resumen. Currently in use."
    override val originalTapado: String get() = "The original already includes the title, and the added info may cover it. That doesn’t happen with a logo."
    override val originalOLogotipo: String get() = "The original has the title in the image. With a logo, the image has no text and the title goes at the bottom."
    override fun etiqueta(v: EtiquetaCartel): String = when (v) {
        EtiquetaCartel.PROXIMAMENTE -> "Coming soon"
        EtiquetaCartel.NOVEDAD -> "New"
        EtiquetaCartel.TEMPORADA_NUEVA -> "New season"
        EtiquetaCartel.OSCAR -> "Oscar"
        EtiquetaCartel.EMMY -> "Emmy"
    }
    override val verEnPantalla: String get() = "View on screen"
    override val vistaPrevia: String get() = "Preview"
    override val vistaSinConexion: String get() = "No internet connection. The preview will appear when it’s back."
    override val vistaSinConexionInicio: String get() = "No internet connection. Come back when you’re online."
    override val seguirViendo: String get() = "Continue watching"
    override val paraTi: String get() = "For you"
    override val masVisto: String get() = "Most watched this week"
    override fun marcasDe(n: Int): String = "$n of 4"
    override val sinNotas: String get() = "None"
    override val eligeAlgunaWeb: String get() = "Choose a site"
    override val sinTexto: String get() = "No text"
    override val noEnEntrada: String get() = "Not in Ticket"
    override val conLogotipo: String get() = "With logo"
    override val soloConLogotipo: String get() = "Only with logo"
    override val noCambiaLaNota: String get() = "Rating not affected"
    override val enLaPestana: String get() = "In the tab"
    override val noTiene: String get() = "None"
    override val soloConPestanas: String get() = "Only with tabs"
    override val conCadaWeb: String get() = "With each site"
    override val anadeTuClave: String get() = "Add your MDBList key"
    override val sinUsar: String get() = "Not in use"
    override fun letraDe(v: LetraCartel): String = when (v) {
        LetraCartel.PEQUENA -> "Small"
        LetraCartel.NORMAL -> "Normal"
        LetraCartel.GRANDE -> "Large"
        LetraCartel.MUY_GRANDE -> "Extra large"
    }
    override fun arte(v: ArteCartel): String = when (v) {
        ArteCartel.ORIGINAL -> "Original"
        ArteCartel.LOGOTIPO -> "With logo"
    }
    override fun generoDe(v: GeneroEnCartel): String = when (v) {
        GeneroEnCartel.NO -> "Off"
        GeneroEnCartel.ENTERO -> "Full"
        GeneroEnCartel.ABREVIADO -> "Short"
    }
    override fun notaEnCartel(v: NotaEnCartel): String = when (v) {
        NotaEnCartel.NINGUNA -> "None"
        NotaEnCartel.IMDB -> "IMDb"
        NotaEnCartel.MEDIA -> "Average of your sites"
        NotaEnCartel.CADA -> "One per site"
    }
    override fun escalaDe(v: EscalaNotas): String = when (v) {
        EscalaNotas.DE_CADA_WEB -> "Each site’s own"
        EscalaNotas.SOBRE_10 -> "All out of 10"
    }
    override fun vistoDe(v: VistoEnCartel): String = when (v) {
        VistoEnCartel.MARCA -> "With a checkmark"
        VistoEnCartel.GRIS -> "Grayed out"
        VistoEnCartel.NO -> "Not marked"
    }
    override fun fondoDe(v: FondoCartel): String = when (v) {
        FondoCartel.DEL_ESTILO -> "Style default"
        FondoCartel.NATURAL -> "Natural"
        FondoCartel.COLOR -> "Poster color"
        FondoCartel.NEGRO -> "Black"
        FondoCartel.NINGUNO -> "None"
    }
    override fun tipoLetraDe(v: TipoLetraCartel): String = when (v) {
        TipoLetraCartel.NORMAL -> "Normal"
        TipoLetraCartel.ESTRECHA -> "Narrow"
        TipoLetraCartel.MARCADA -> "Bold"
    }
    override fun forma(v: FormaCartel): String = when (v) {
        FormaCartel.TEXTO -> "Text only"
        FormaCartel.PILDORA -> "Pill"
        FormaCartel.MARCO -> "Frame"
        FormaCartel.PESTANA -> "Tab"
        FormaCartel.BARRA -> "Bar"
    }
    override fun acabadoDe(v: AcabadoCartel): String = when (v) {
        AcabadoCartel.LIMPIO -> "Clean"
        AcabadoCartel.SOMBRA -> "Shadow"
        AcabadoCartel.SUAVE -> "Large and soft"
        AcabadoCartel.TENIDO -> "Tinted"
        AcabadoCartel.EDITORIAL -> "Editorial"
        AcabadoCartel.CREDITOS -> "Credits"
        AcabadoCartel.SEGUN_CARTEL -> "Match the poster"
        AcabadoCartel.EN_COLOR -> "In color"
        AcabadoCartel.TINTE -> "Tint"
        AcabadoCartel.BORDE -> "Outline"
        AcabadoCartel.CRISTAL -> "Glass"
        AcabadoCartel.DEGRADADO -> "Gradient"
    }
    override fun color(v: ColorDePestana): String = when (v) {
        ColorDePestana.DEL_CARTEL -> "Poster color"
        ColorDePestana.CREMA -> "Cream"
        ColorDePestana.CRISTAL -> "Glass"
        ColorDePestana.NEGRO -> "Black"
        ColorDePestana.DEGRADADO -> "Gradient"
    }
    override fun sitio(v: SitioNota): String = when (v) {
        SitioNota.LINEA -> "Inline"
        SitioNota.COLUMNA -> "On the right"
        SitioNota.ABAJO -> "At the bottom"
    }
    override fun formaDeNotas(v: FormaNotas): String = when (v) {
        FormaNotas.PILDORAS -> "Pills"
        FormaNotas.ANILLOS -> "Rings"
        FormaNotas.PESTANA -> "Tab"
        FormaNotas.BARRA -> "Bar"
        FormaNotas.GRIS -> "Gray"
        FormaNotas.ICONOS -> "Icons only"
    }
    override fun estilo(v: EstiloCartel): String = when (v) {
        EstiloCartel.CLASICO -> "Classic"
        EstiloCartel.ENTRADA -> "Ticket"
        EstiloCartel.ESENCIAL -> "Essential"
        EstiloCartel.VALORACIONES -> "Scores"
        EstiloCartel.RESPLANDOR -> "Glow"
        EstiloCartel.EDITORIAL -> "Editorial"
        EstiloCartel.NOTCH -> "Notch"
        EstiloCartel.NOIR -> "Noir"
        EstiloCartel.GLASS -> "Glass"
        EstiloCartel.RINGS -> "Rings"
    }
    override fun descripcion(v: EstiloCartel): String = when (v) {
        EstiloCartel.CLASICO -> "The original poster, with no added info."
        EstiloCartel.ENTRADA -> "A movie ticket in each poster’s color. The dotted line shows your progress."
        EstiloCartel.ESENCIAL -> "Genre and rating, below the title."
        EstiloCartel.VALORACIONES -> "Rating and year, on a label."
        EstiloCartel.RESPLANDOR -> "The poster’s color rises from the bottom."
        EstiloCartel.EDITORIAL -> "Magazine style, with bold capital letters."
        EstiloCartel.NOTCH -> "Light tabs attached to the edge, with ratings at the top right."
        EstiloCartel.NOIR -> "Like Notch, in black and with bold text."
        EstiloCartel.GLASS -> "Genre and rating on a glass panel, over the blurred poster."
        EstiloCartel.RINGS -> "Each rating inside a ring, below the title."
    }
    override val disenoConCambiosTactil: String get() = "It has unsaved changes. Tap to undo them."
    override fun nota(nota: String): String = "rating $nota"
    override fun deEjemplo(titulo: String): String = "Sample poster: $titulo"
}
