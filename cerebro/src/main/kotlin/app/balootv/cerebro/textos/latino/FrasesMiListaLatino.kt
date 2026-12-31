package app.balootv.cerebro.textos.latino

import app.balootv.cerebro.textos.FrasesMiLista

open class FrasesMiListaLatino : FrasesMiLista() {
    override val apuntadaAhora: String get() = "Guardada en Mi lista"
    override val simklNoDeja: String get() = "SIMKL no deja guardar lo que ya viste o empezaste"
    override val nadaApuntado: String get() = "Aún no tienes nada guardado. Busca un título y presiona Apuntar en su ficha."
    override val aunNoHaSubido: String get() = "Aún no subió a tu cuenta."
}
