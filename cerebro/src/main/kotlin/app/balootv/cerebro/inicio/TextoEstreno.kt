package app.balootv.cerebro.inicio

import app.balootv.cerebro.textos.Frases
import java.time.Instant
import java.time.ZoneId

/** Cuándo sale un episodio que aún no se ha emitido, con las mismas palabras en «Seguir viendo» y en la ficha. */
object TextoEstreno {
    /** «Se estrena el 8 ene», con el año si es otro, u «Hoy». Null si ya se puede ver o no se sabe cuándo sale. */
    fun de(emision: Instant?, ahora: Instant, zona: ZoneId): String? {
        if (emision == null || !emision.isAfter(ahora)) return null
        val hoy = ahora.atZone(zona).toLocalDate()
        val dia = DiaDeEmision.de(emision, zona)
        if (dia <= hoy) return Frases.formatos.hoy
        val fecha = if (dia.year == hoy.year) Frases.formatos.diaMesDeEstreno(dia.dayOfMonth, dia.monthValue)
        else Frases.formatos.diaMesAnioDeEstreno(dia.dayOfMonth, dia.monthValue, dia.year)
        return Frases.inicio.seEstrenaEl(fecha)
    }
}
