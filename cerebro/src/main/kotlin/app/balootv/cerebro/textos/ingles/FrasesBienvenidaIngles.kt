package app.balootv.cerebro.textos.ingles

import app.balootv.cerebro.textos.FrasesBienvenida

open class FrasesBienvenidaIngles : FrasesBienvenida() {
    override val siYaIncluyeServicio: String get() = "If your sources’ address already includes your service, choose Next."
    override val siguiente: String get() = "Next"
    override val tuServicio: String get() = "Your service"
    override val tusFuentes: String get() = "Your sources"
    override val cuentaSiQuieres: String get() = "Trakt or SIMKL, if you want"
    override fun explicaServicio(ayuda: String): String = "BalooTV doesn’t come with content. It plays what you add. Choose your service and paste its key. $ayuda"
    override val explicaCuenta: String get() = "With Trakt or SIMKL, BalooTV knows what you’re watching and where you left off, and it keeps My list. They’re free, you use one at a time, and you can connect it later in Settings."
    override val configura: String get() = "Set up BalooTV"
    override fun paso(n: Int, total: Int): String = "Step $n of $total"
    override val saltar: String get() = "Skip"
    override val empezar: String get() = "Start"
    override val queIdioma: String get() = "Choose the app language"
    override val explicaIdioma: String get() = "Changes the text in BalooTV. You’ll choose the language for movies and TV shows in the next step. You can change both in Settings\u00A0›\u00A0Language."
    override val comoVer: String get() = "How do you want to watch?"
    override val explicaContenido: String get() = "Choose the language for audio, titles, and synopses. In original version, each title plays in its own language, with subtitles in the app language. You can change it in Settings\u00A0›\u00A0Language."
}
