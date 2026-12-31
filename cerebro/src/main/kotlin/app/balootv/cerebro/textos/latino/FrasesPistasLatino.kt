package app.balootv.cerebro.textos.latino

import app.balootv.cerebro.textos.FrasesPistas

open class FrasesPistasLatino : FrasesPistas() {
    override fun enlaceSinSubtitulosEn(idioma: String): String = "Este enlace no trae subtítulos en $idioma y no se encontraron descargados que lo sean."
    override val delVideo: String get() = "Video"
    override fun mirados(uno: Boolean): String = if (uno) "el único que se pudo revisar" else "los que se pudieron revisar"
    override fun sinPoderLeer(uno: Boolean): String = if (uno) "no se pudo leer" else "no se pudieron leer"
}
