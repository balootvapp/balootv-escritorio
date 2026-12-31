package app.balootv.cerebro.textos.latino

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

open class FrasesCartelesLatino : FrasesCarteles() {
    override fun webs(n: Int): String = if (n == 1) "1 sitio" else "$n sitios"
    override fun mediaDeWebs(n: Int): String = "Promedio de ${webs(n)}"
    override fun novedades(dias: Int): String = "Lo que se puede ver en casa desde hace $dias días o menos, también una temporada nueva. Baja un poco las marcas de arriba para dejarle espacio."
    override fun masWebs(web: String): String = "Crea una cuenta gratuita en $web y copia tu clave en Preferences › API. Con ella llegan las calificaciones de Rotten Tomatoes, Metacritic, Trakt y Letterboxd."
    override fun letraSinCrecer(): String = "$letra Con cuatro calificaciones abajo, la de las calificaciones no puede crecer."
    override fun cabenPorCartel(maximo: Int, sinCrecer: Boolean): String = "Caben $maximo por póster." +
        if (!sinCrecer) "" else if (maximo > 4) " Con cuatro o más, su letra no puede crecer." else " Con cuatro, su letra no puede crecer."
    override val comoSeVen: String get() = "Cómo se ven los pósteres en toda la app."
    override val letra: String get() = "Para el género, el año y las calificaciones, en todos los estilos. Si una línea no cabe, se ajusta o el género aparece abreviado."
    override val notas: String get() = "Qué calificaciones se ven, dónde y de qué sitios."
    override val explicaEscala: String get() = "La de cada sitio, como 8.2 en IMDb o 86% en Rotten Tomatoes, o todas sobre 10 para compararlas."
    override val etiquetas: String get() = "Los avisos de la parte superior del póster."
    override val porSalir: String get() = "Lo que aún no se puede ver en casa, como un estreno en cines. Va en gris y sin calificaciones."
    override val clave: String get() = "Con ella llegan las calificaciones de Rotten Tomatoes, Metacritic, Trakt y Letterboxd. Está cifrada en este dispositivo."
    override val quitarClave: String get() = "Quedan IMDb y TMDB. Los sitios que tenías elegidos vuelven si agregas otra clave."
    override val explicaSinNotas: String get() = "Los pósteres, sin calificaciones."
    override val explicaImdb: String get() = "La calificación de IMDb. Si no la tiene, se muestra la de TMDB o ninguna."
    override val explicaMedia: String get() = "Una sola calificación sobre 10, con el promedio de los sitios que elijas. La calcula BalooTV."
    override val explicaCadaWeb: String get() = "Una calificación por sitio, con su logotipo. Si a un título le falta alguna, no se sustituye por otra."
    override val webConClave: String get() = "Llega con tu clave gratuita de MDBList, en «Agregar más sitios»."
    override val webEnLaMedia: String get() = "Cuenta para el promedio."
    override fun webEnCadaUna(maximo: Int): String = "Caben $maximo por póster. Aparecen los primeros de la lista que tenga cada título."
    override val webSinUsar: String get() = "Se usa con el promedio de tus sitios o con la calificación de cada uno."
    override val consultasAgotadas: String get() = "Las consultas de hoy a MDBList se agotaron. Las calificaciones que faltan llegan mañana."
    override val claveMala: String get() = "MDBList no reconoce tu clave. Cámbiala para seguir viendo todas las calificaciones."
    override val miLista: String get() = "Un marcador en lo que guardaste. En lo ya visto solo aparece la marca de visto."
    override val visto: String get() = "Cómo se distingue lo que ya viste."
    override val restablecer: String get() = "Vuelve a los pósteres predeterminados. Tus diseños guardados se conservan."
    override val disenos: String get() = "Guarda los pósteres con un nombre y cambia de unos a otros."
    override val sinGuardar: String get() = "Los pósteres que tenías antes de cambiar de diseño."
    override val borrar: String get() = "Se quita de tus diseños. Los pósteres no cambian."
    override val guardarNuevo: String get() = "Guarda los pósteres como están ahora. Su tamaño va aparte y no cambia con el diseño."
    override val tipoLetra: String get() = "La del género, el año y la calificación que va con ellos."
    override val formaConNotasAbajo: String get() = "Con las calificaciones abajo no caben la pestaña ni la barra."
    override val formaDeLosDatos: String get() = "Cómo van el género, la calificación y el año."
    override fun restablecerEstilo(estilo: String): String = "Deja $estilo con sus valores predeterminados, también los datos del póster."
    override fun disenoPorUsar(resumen: String): String = "$resumen. Presiona para usarlo."
    override val disenoConCambios: String get() = "Tiene cambios sin guardar. Presiona para deshacerlos."
    override val originalTapado: String get() = "El original ya incluye el título y los datos agregados pueden taparlo. Con logotipo no ocurre."
    override val eligeAlgunaWeb: String get() = "Elige algún sitio"
    override val noCambiaLaNota: String get() = "No cambia la calificación"
    override val conCadaWeb: String get() = "Con cada sitio"
    override val anadeTuClave: String get() = "Agrega tu clave de MDBList"
    override fun notaEnCartel(v: NotaEnCartel): String = when (v) {
        NotaEnCartel.MEDIA -> "El promedio de tus sitios"
        NotaEnCartel.CADA -> "La de cada sitio"
        else -> super.notaEnCartel(v)
    }
    override fun escalaDe(v: EscalaNotas): String = when (v) {
        EscalaNotas.DE_CADA_WEB -> "La de cada sitio"
        else -> super.escalaDe(v)
    }
    override fun fondoDe(v: FondoCartel): String = when (v) {
        FondoCartel.COLOR -> "Del color del póster"
        else -> super.fondoDe(v)
    }
    override fun acabadoDe(v: AcabadoCartel): String = when (v) {
        AcabadoCartel.SEGUN_CARTEL -> "Según el póster"
        else -> super.acabadoDe(v)
    }
    override fun color(v: ColorDePestana): String = when (v) {
        ColorDePestana.DEL_CARTEL -> "El del póster"
        else -> super.color(v)
    }
    override fun descripcion(v: EstiloCartel): String = when (v) {
        EstiloCartel.CLASICO -> "El póster original, sin datos agregados."
        EstiloCartel.ENTRADA -> "Una entrada de cine del color de cada póster. La línea de puntos muestra tu progreso."
        EstiloCartel.ESENCIAL -> "El género y la calificación, debajo del título."
        EstiloCartel.VALORACIONES -> "La calificación y el año, en una etiqueta."
        EstiloCartel.RESPLANDOR -> "El color del póster sube desde abajo."
        EstiloCartel.NOTCH -> "Pestañas claras unidas al borde, con las calificaciones arriba a la derecha."
        EstiloCartel.GLASS -> "El género y la calificación en una placa de cristal, sobre el póster difuminado."
        EstiloCartel.RINGS -> "Cada calificación dentro de un anillo, debajo del título."
        else -> super.descripcion(v)
    }
    override fun nota(nota: String): String = "calificación $nota"
    override fun deEjemplo(titulo: String): String = "Póster de ejemplo: $titulo"
}
