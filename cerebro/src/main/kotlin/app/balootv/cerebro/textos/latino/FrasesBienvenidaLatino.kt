package app.balootv.cerebro.textos.latino

import app.balootv.cerebro.textos.FrasesBienvenida

open class FrasesBienvenidaLatino : FrasesBienvenida() {
    override val siYaIncluyeServicio: String get() = "Si la dirección de tus fuentes ya incluye tu servicio, presiona Siguiente."
    override fun explicaServicio(ayuda: String): String = "BalooTV no trae contenido, reproduce lo que tú agregas. Elige tu servicio y pega su clave. $ayuda"
}
