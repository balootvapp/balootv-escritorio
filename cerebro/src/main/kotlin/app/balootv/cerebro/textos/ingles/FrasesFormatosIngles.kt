package app.balootv.cerebro.textos.ingles

import app.balootv.cerebro.textos.FrasesFormatos
import java.time.format.DateTimeFormatter
import java.util.Locale

open class FrasesFormatosIngles : FrasesFormatos() {
    override val local: Locale = Locale.US
    override val meses: List<String> = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    override val dias: List<String> = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
    /** «December 7». */
    override val diaYMesLargo: DateTimeFormatter by lazy { DateTimeFormatter.ofPattern("MMMM d", local) }
    override fun diaMes(dia: Int, mes: Int): String = "${meses[mes - 1]} $dia"
    override fun lista(nombres: List<String>): String = when (nombres.size) {
        0 -> ""
        1 -> nombres[0]
        2 -> "${nombres[0]} and ${nombres[1]}"
        else -> nombres.dropLast(1).joinToString(", ") + ", and " + nombres.last()
    }
    override fun codigoEpisodio(temporada: Int, episodio: Int): String = if (temporada > 0) "S$temporada E$episodio" else "Special $episodio"
    override fun diaMesDeEstreno(dia: Int, mes: Int): String = diaMes(dia, mes)
    override fun diaMesAnioDeEstreno(dia: Int, mes: Int, anio: Int): String = "${diaMes(dia, mes)}, $anio"
    override fun diaMesAnioEnCifras(dia: Int, mes: Int, anio: Int): String = "$mes/$dia/${(anio % 100).toString().padStart(2, '0')}"
    override val diasCortos:List<String> = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    override val mesesLargos: List<String> = listOf(
        "January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December",
    )
    override fun mesYAnio(mes: Int, anio: Int): String = "${mesesLargos[mes - 1]} $anio"
    override fun diaYMes(dia: Int, mes: Int): String = "${mesesLargos[mes - 1]} $dia"
    override fun duracion(minutos: Int): String = when {
        minutos < 60 -> "$minutos min"
        minutos % 60 == 0 -> "${minutos / 60} hr"
        else -> "${minutos / 60} hr ${minutos % 60} min"
    }
    override val menosDeUnMinuto: String get() = "less than 1 min"
    override fun queda(minutos: Int): String = if (minutos < 1) "Less than a minute left" else "${duracion(minutos)} left"
    override fun medidaYFin(medida: String, hora: String): String = "$medida · ends at $hora"
    override fun terminaALas(hora: String): String = "Ends at $hora"
    override fun enSegundos(n: Int): String = "$n sec"
    override fun haceMinutos(n: Long): String = if (n < 1) "a moment ago" else "$n min ago"
    override fun haceHoras(n: Long): String = "$n hr ago"
    override fun haceDias(n: Long): String = if (n == 1L) "1 day ago" else "$n days ago"
    override fun enDias(n: Long): String = if (n <= 1L) "tomorrow" else "in $n days"
    override fun enMeses(n: Long): String = if (n == 1L) "in 1 month" else "in $n months"
    override fun porcentaje(n: Int): String = "$n%"
    override val hoy: String get() = "Today"
    override val manana: String get() = "Tomorrow"
}
