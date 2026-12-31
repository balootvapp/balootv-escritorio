package app.balootv.cerebro.textos.ingles

import app.balootv.cerebro.textos.FrasesMiLista

open class FrasesMiListaIngles : FrasesMiLista() {
    override val sinSubir: String get() = "not uploaded to your account"
    override val sinRed: String get() = "No connection. When you’re back online, your list will be here."
    override val vistaCorto: String get() = "watched"
    override val apuntadaAhora: String get() = "Saved to My list"
    override val simklNoDeja: String get() = "SIMKL doesn’t let you save what you’ve already watched or started"
    override val enTuListaCorto: String get() = "in your list"
    override val vinculaEnAjustes: String get() = "Connect Trakt or SIMKL in Settings to have your list here, the same on all your devices."
    override val nadaApuntado: String get() = "You haven’t saved anything yet. Find a title and tap Save in its details."
    override val vistasHacePoco: String get() = "Recently watched"
    override val aunNoHaSubido: String get() = "Not uploaded to your account yet."
}
