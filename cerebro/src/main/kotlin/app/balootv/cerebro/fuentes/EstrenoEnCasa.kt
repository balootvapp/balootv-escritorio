package app.balootv.cerebro.fuentes

import java.time.LocalDate

/** ¿Ha salido ya una película en casa (digital, físico o tele en algún país)? Misma lógica que la tele. */
object EstrenoEnCasa {
    /**
     * Las fichas de TMDB de muchas películas solo traen la fecha de cines (cine español sobre todo): sin ninguna fecha
     * de salida en casa, pasados [DIAS_CINES] días desde el estreno en cines se da por salida. Sin fechas, null.
     */
    const val DIAS_CINES = 120L
    const val DIAS_REEDICION = 730L

    /** Lo que se sigue contando como estreno reciente: el paso por cines y unas semanas más. */
    const val DIAS_RECIENTE = 180L

    /** Tipo de TMDB del pase en un festival. */
    private const val TIPO_FESTIVAL = 1

    /**
     * El primer estreno de una película: la primera fecha de cines, casa o tele. Un pase en un festival no cuenta, porque suele
     * ir meses por delante; tampoco [general], la fecha suelta de la ficha, que puede ser la de ese pase. Mandan si no hay otra
     * o si son de más de [DIAS_REEDICION] días antes: entonces lo que hay después es una reedición.
     * [fechas]: (tipo, día) de todos los países. Como en Android TV (d5cc04fe).
     */
    fun primero(fechas: List<Pair<Int, String>>, general: String?): String? {
        fun dia(texto: String?) = texto?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val normal = fechas.filter { it.first != TIPO_FESTIVAL }.mapNotNull { dia(it.second) }.minOrNull()
        val previo = (fechas.filter { it.first == TIPO_FESTIVAL }.map { it.second } + general).mapNotNull(::dia).minOrNull()
        if (normal == null || previo == null) return (normal ?: previo)?.toString()
        return (if (previo.plusDays(DIAS_REEDICION).isAfter(normal)) normal else previo).toString()
    }

    /** ¿Está por estrenar o se estrenó hace poco? [estreno]: lo que da [primero], o el día de la temporada. Sin fecha, no. */
    fun esReciente(estreno: String?, hoy: LocalDate): Boolean {
        val dia = estreno?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return false
        return dia.plusDays(DIAS_RECIENTE).isAfter(hoy)
    }

    fun yaSalio(casa: List<String>, cines: String?, hoy: LocalDate): Boolean? {
        val dias = casa.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (dias.any { !it.isAfter(hoy) }) return true
        val estreno = cines?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        // Con fecha de salida en casa y aún por llegar, no ha salido (una película con estreno digital posterior al de cines). Salvo que lleve
        // años en cines: entonces esa fecha es una reedición (un 4K nuevo de una película de 1980).
        if (dias.isNotEmpty()) return estreno != null && !estreno.plusDays(DIAS_REEDICION).isAfter(hoy)
        if (estreno == null) return null
        return !estreno.plusDays(DIAS_CINES).isAfter(hoy)
    }
}
