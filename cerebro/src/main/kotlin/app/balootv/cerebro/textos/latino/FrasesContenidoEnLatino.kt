package app.balootv.cerebro.textos.latino

import app.balootv.cerebro.textos.FrasesContenido
import app.balootv.cerebro.textos.FrasesContenidoEspanol
import app.balootv.cerebro.textos.FrasesContenidoLatino
import app.balootv.cerebro.textos.FrasesContenidoOriginal

// Con la aplicación en español latino, según cómo se quiera ver el contenido. Allí también se llama «castellano» al de España.

private fun pistaDeFuentes(falta: String) = "Si te pasa con muchos títulos, puede que te falte $falta. Se agregan en Ajustes, en Fuentes."
private fun hayPeroSinConfirmar(idioma: String) =
    "Hay $idioma, pero el nombre de estos enlaces no confirma que sean este título. Revisa el título y el año antes de elegir uno."

private fun ordenDeSubtitulos(idioma: String) =
    "Se consultan en este orden. Entre dos subtítulos de la misma calidad se elige el de más arriba; el $idioma y el que coincide con el video van siempre primero."

/** Ver en castellano. */
open class FrasesContenidoCastellanoLatino : FrasesContenido() {
    override val aunSinSalir: String get() = "Aún está en cines, no salió en casa."
    override val noEncontrado: String get() = "No se encontró en castellano"
    override fun pista(falta: String): String = pistaDeFuentes(falta)
    override val sinConfirmar: String get() = hayPeroSinConfirmar(nombre)
    override val ordenSubtitulos: String get() = ordenDeSubtitulos("castellano de España")
}

/** Ver en español latino. */
open class FrasesContenidoLatinoLatino : FrasesContenidoLatino() {
    override val aunSinSalir: String get() = "Aún está en cines, no salió en casa."
    override val noEncontrado: String get() = "No se encontró en español latino"
    override fun pista(falta: String): String = pistaDeFuentes(falta)
    override val sinConfirmar: String get() = hayPeroSinConfirmar(nombre)
    override val ordenSubtitulos: String get() = ordenDeSubtitulos("español latino")
}

/** Ver en español latino algo que se rodó en español. */
open class FrasesContenidoEspanolLatino : FrasesContenidoEspanol() {
    override val aunSinSalir: String get() = "Aún está en cines, no salió en casa."
    override val noEncontrado: String get() = "No se encontró en español"
    override fun pista(falta: String): String = pistaDeFuentes(falta)
    override val sinConfirmar: String get() = hayPeroSinConfirmar(nombre)
    override val ordenSubtitulos: String get() = ordenDeSubtitulos("español latino")
}

/** Ver en versión original. */
open class FrasesContenidoOriginalLatino : FrasesContenidoOriginal() {
    override val aunSinSalir: String get() = "Aún está en cines, no salió en casa."
    override val noEncontrado: String get() = "No se encontró en versión original"
    override fun pista(falta: String): String = pistaDeFuentes(falta)
    override val sinConfirmar: String get() = hayPeroSinConfirmar(nombre)
    override val ordenSubtitulos: String get() = ordenDeSubtitulos("español latino")
    override val animeConSubtitulos: String get() = "Con subtítulos en español"
}
