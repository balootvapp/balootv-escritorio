package app.balootv.cerebro.textos

import java.time.format.DateTimeFormatter
import java.util.Locale

/** Cómo se escriben las fechas, las duraciones, los números y los nombres de los idiomas. */
open class FrasesFormatos {
    /** Con él se escriben los decimales, los nombres de los idiomas y las mayúsculas, sea cual sea el idioma del sistema. */
    open val local: Locale = Locale("es", "ES")
    // A mano y no con DateTimeFormatter: según el sistema, los meses cortos llevan punto («oct.») o no.
    open val meses: List<String> = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")
    /** De lunes a domingo. */
    open val dias: List<String> = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")
    /** «7 de diciembre». */
    open val diaYMesLargo: DateTimeFormatter by lazy { DateTimeFormatter.ofPattern("d 'de' MMMM", local) }
    open fun diaMes(dia: Int, mes: Int): String = "$dia ${meses[mes - 1]}"
    /** Con un decimal. */
    open fun decimal(n: Float): String = String.format(local, "%.1f", n)
    open fun gigas(n: Double): String = String.format(local, "%.1f GB", n)
    /** Segundos con dos decimales: «0,25 s». */
    open fun segundos(n: Double): String = String.format(local, "%.2f s", n)
    /** El nombre de un idioma por su código («ko», «Coreano»), con mayúscula; tal cual si no se conoce. */
    open fun idioma(codigo: String): String = Locale.forLanguageTag(codigo).getDisplayLanguage(local).replaceFirstChar { it.titlecase(local) }
    /** «TorBox», «TorBox y AllDebrid», «TorBox, Premiumize y AllDebrid». */
    open fun lista(nombres: List<String>): String = when (nombres.size) {
        0 -> ""
        1 -> nombres[0]
        else -> nombres.dropLast(1).joinToString(", ") + " y " + nombres.last()
    }
    /** «T2 · E4», o «Especial 3», que no es de ninguna temporada. */
    open fun codigoEpisodio(temporada: Int, episodio: Int): String = if (temporada > 0) "T$temporada · E$episodio" else "Especial $episodio"
    /** El día de estreno de un episodio en la ficha, «6 sept». */
    open fun diaMesDeEstreno(dia: Int, mes: Int): String = if (mes == 9) "$dia sept" else diaMes(dia, mes)
    /** «6 sept 2026». */
    open fun diaMesAnioDeEstreno(dia: Int, mes: Int, anio: Int): String = "${diaMesDeEstreno(dia, mes)} $anio"
    /** La misma fecha donde no cabe con letras, «6/9/26». */
    open fun diaMesAnioEnCifras(dia: Int, mes: Int, anio: Int): String = "$dia/$mes/${(anio % 100).toString().padStart(2, '0')}"
    /** De lunes a domingo, en tres letras. */
    open val diasCortos: List<String> = listOf("lun", "mar", "mié", "jue", "vie", "sáb", "dom")
    open val mesesLargos: List<String> = listOf(
        "enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre",
    )
    /** «Octubre de 2026», para encabezar un mes. */
    open fun mesYAnio(mes: Int, anio: Int): String = "${mesesLargos[mes - 1].replaceFirstChar { it.titlecase(local) }} de $anio"
    /** «14 de marzo». */
    open fun diaYMes(dia: Int, mes: Int): String = "$dia de ${mesesLargos[mes - 1]}"
    /** «45 min», «1 h 5 min» y, con la hora justa, «2 h». */
    open fun duracion(minutos: Int): String = when {
        minutos < 60 -> "$minutos min"
        minutos % 60 == 0 -> "${minutos / 60} h"
        else -> "${minutos / 60} h ${minutos % 60} min"
    }
    open val menosDeUnMinuto: String get() = "menos de 1 min"
    /** «Quedan 34 min», «Queda 1 min» y, con 0, «Queda menos de un minuto». */
    open fun queda(minutos: Int): String = when {
        minutos < 1 -> "Queda menos de un minuto"
        minutos == 1 -> "Queda 1 min"
        else -> "Quedan ${duracion(minutos)}"
    }
    /** Lo que dura o queda y la hora a la que termina. */
    open fun medidaYFin(medida: String, hora: String): String = "$medida · termina a las $hora"
    open fun terminaALas(hora: String): String = "Termina a las $hora"
    open fun enSegundos(n: Int): String = "$n s"
    /** Cuánto hace de algo. */
    open fun haceMinutos(n: Long): String = if (n < 1) "hace un momento" else "hace $n min"
    open fun haceHoras(n: Long): String = "hace $n h"
    open fun haceDias(n: Long): String = if (n == 1L) "hace 1 día" else "hace $n días"
    /** Cuánto falta para un estreno. */
    open fun enDias(n: Long): String = if (n <= 1L) "mañana" else "en $n días"
    open fun enMeses(n: Long): String = if (n == 1L) "en 1 mes" else "en $n meses"
    /** Lo que ocupa algo, sin redondear hacia arriba y sin decir 0 MB de lo que no llega a uno. */
    open fun tamano(bytes: Long): String = when {
        bytes >= 1_073_741_824L -> gigas(bytes / 1_073_741_824.0)
        bytes >= 1_048_576L -> "${bytes / 1_048_576L} MB"
        bytes <= 0 -> "0 KB"
        else -> "${(bytes / 1_024L).coerceAtLeast(1)} KB"
    }
    open fun porcentaje(n: Int): String = "$n %"
    open fun minutos(n: Int): String = "$n min"
    open val hoy: String get() = "Hoy"
    open val manana: String get() = "Mañana"
}
