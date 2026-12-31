package app.balootv.cerebro.textos

import app.balootv.cerebro.fuentes.Tipo
import app.balootv.cerebro.idioma.IdiomaAplicacion
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.reproduccion.DescarteSubtitulos

/** Lo que describe una pista o un enlace concreto: su idioma, su sonido y el tipo de copia. */
open class FrasesPistas {
    /** El tipo de copia, corto, para su insignia: la resolución ya va en la suya. */
    open fun tipoCorto(t: Tipo): String? = when (t) {
        Tipo.MICRO -> "Micro"
        Tipo.REMUX -> "Remux"
        Tipo.WEBDL -> "WEB"
        Tipo.BLURAY -> "Blu-ray"
        Tipo.RIP -> "Rip"
        Tipo.HDTV -> "HDTV"
        Tipo.DESCONOCIDO -> null
    }
    open val japonesYCastellano: String get() = "Japonés y castellano"
    open val japonesYLatino: String get() = "Japonés y latino"
    open val otrosIdiomas: String get() = "Otros idiomas"
    /** «Español», «Español 2»… El primero va sin número. */
    open fun numerado(nombre: String, n: Int): String = if (n <= 1) nombre else "$nombre $n"
    /** Una pista sin idioma conocido, que va con el nombre que le da el archivo. */
    open fun nombreNumerado(nombre: String, n: Int): String = "$nombre · $n"
    /**
     * En qué idioma van los subtítulos: el del contenido o, en versión original, el de la [aplicacion]. Donde valen los de España y los
     * latinos se dice «español».
     */
    open fun subtitulosEn(contenido: IdiomaContenido, aplicacion: IdiomaAplicacion): String = when {
        contenido == IdiomaContenido.LATINO -> "español"
        contenido == IdiomaContenido.CASTELLANO || aplicacion == IdiomaAplicacion.CASTELLANO -> "castellano"
        aplicacion == IdiomaAplicacion.INGLES -> "inglés"
        else -> "español"
    }
    // Lo que sigue lleva ese [idioma] ya escrito.
    open fun forzadosEn(idioma: String): String = "Forzados en $idioma"
    open fun noHaySubtitulosEn(idioma: String): String = "No hay subtítulos en $idioma"
    open fun noHaySubtitulosCompletosEn(idioma: String): String = "No hay subtítulos completos en $idioma"
    open fun enlaceSinSubtitulosEn(idioma: String): String = "Este enlace no trae subtítulos en $idioma y no se han encontrado descargados que lo sean."
    open fun japonesConSubtitulos(idioma: String): String = "Japonés · subtítulos en $idioma"
    /** Bajo «Ver en versión original»: [original] es el nombre de su idioma, o null si no se sabe. */
    open fun originalConSubtitulos(original: String?, idioma: String): String = if (original != null) "$original · subtítulos en $idioma" else "Subtítulos en $idioma"
    open val japones: String get() = "Japonés"
    open val espanol: String get() = "Español"
    open val idiomaPorConfirmar: String get() = "Idioma por confirmar"
    open val versionOriginal: String get() = "Versión original"
    open val latino: String get() = "Latino"
    open val castellano: String get() = "Castellano"
    open val forzadosEnCastellano: String get() = "Forzados en castellano"
    open val delVideo: String get() = "Vídeo"
    open val descargado: String get() = "Descargado"
    /** Unos subtítulos en el idioma en que se leen, traducidos por una máquina. */
    open val traduccionAutomatica: String get() = "Traducción automática"

    /** Se han hallado, pero no vale ninguno. [pero], de [noValen] o [sinPoderLeer]. «Español», porque aún no se sabe cuál. */
    open fun hayPeroNoValen(n: Int, enIngles: Boolean, pero: String): String = "Hay $n en ${if (enIngles) "inglés" else "español"}, pero $pero"

    /** Lo que sigue a «Hay 8 en español, pero…» cuando no vale ninguno. [todos]: se han mirado todos, o solo algunos. */
    open fun noValen(d: DescarteSubtitulos, uno: Boolean, todos: Boolean): String {
        val verbo = if (d == DescarteSubtitulos.INCOMPLETOS) (if (uno) "está" else "están") else (if (uno) "es" else "son")
        val como = when (d) {
            DescarteSubtitulos.LATINOS -> if (uno) "latino" else "latinos"
            DescarteSubtitulos.AUTOMATICOS -> if (uno) "automático" else "automáticos"
            DescarteSubtitulos.INCOMPLETOS -> if (uno) "incompleto" else "incompletos"
            DescarteSubtitulos.LATINOS_AUTOMATICOS -> "latinos o automáticos"
            DescarteSubtitulos.LATINOS_INCOMPLETOS -> "latinos o incompletos"
            DescarteSubtitulos.AUTOMATICOS_INCOMPLETOS -> "automáticos o incompletos"
            DescarteSubtitulos.TODO -> "latinos, automáticos o incompletos"
        }
        return if (todos) "$verbo $como" else "${mirados(uno)} $verbo $como"
    }
    open fun mirados(uno: Boolean): String = if (uno) "el único que se ha podido mirar" else "los que se han podido mirar"
    open fun sinPoderLeer(uno: Boolean): String = if (uno) "no se ha podido leer" else "no se han podido leer"

    open fun sinNombre(puesto: Int): String = "Pista $puesto"
    open val estereo: String get() = "estéreo"
    open fun canales(n: Int): String = "$n canales"
    open val mono: String get() = "mono"
}
