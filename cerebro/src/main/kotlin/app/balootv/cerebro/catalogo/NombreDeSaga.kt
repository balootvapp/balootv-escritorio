package app.balootv.cerebro.catalogo

import app.balootv.cerebro.textos.Frases

/** El nombre de una saga sin los espacios de más con los que a veces viene de TMDB; si no tiene, «La saga». Como en la app de Android TV. */
fun nombreDeSaga(deTmdb: String?): String =
    deTmdb?.trim()?.replace(ESPACIOS, " ")?.takeIf { it.isNotEmpty() } ?: Frases.ficha.laSaga

private val ESPACIOS = Regex("\\s+")
