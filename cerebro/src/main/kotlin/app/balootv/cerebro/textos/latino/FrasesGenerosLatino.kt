package app.balootv.cerebro.textos.latino

import app.balootv.cerebro.textos.FrasesGeneros

open class FrasesGenerosLatino : FrasesGeneros() {
    override fun de(genero: String): String = when (genero) {
        "Suspense" -> "Suspenso"
        "Bélica" -> "Guerra"
        "Bélica y política" -> "Guerra y política"
        else -> genero
    }
    override fun abreviado(genero: String): String = if (genero == "Bélica y política") "Guerra" else super.abreviado(genero)
    override fun fila(clave: String, serie: Boolean): String = when (clave) {
        "belica" -> if (serie) "Guerra y política" else "Guerra"
        else -> super.fila(clave, serie)
    }
}
