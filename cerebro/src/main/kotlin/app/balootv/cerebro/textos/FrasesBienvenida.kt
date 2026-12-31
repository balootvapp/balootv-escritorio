package app.balootv.cerebro.textos

/** Los primeros pasos. */
open class FrasesBienvenida {
    open val siYaIncluyeServicio: String get() = "Si la dirección de tus fuentes ya incluye tu servicio, pulsa Siguiente."
    open val siguiente: String get() = "Siguiente"
    open val tuServicio: String get() = "Tu servicio"
    open val tusFuentes: String get() = "Tus fuentes"
    open val cuentaSiQuieres: String get() = "Trakt o SIMKL, si quieres"
    open fun explicaServicio(ayuda: String): String = "BalooTV no trae contenido, reproduce lo que tú añades. Elige tu servicio y pega su clave. $ayuda"
    open val explicaCuenta: String get() = "Con Trakt o SIMKL, BalooTV sabe qué estás viendo y por dónde vas y guarda Mi lista. Son gratis, se usa uno a la vez y puedes vincularlo más tarde en Ajustes."
    open val configura: String get() = "Configura BalooTV"
    open fun paso(n: Int, total: Int): String = "Paso $n de $total"
    open val saltar: String get() = "Saltar"
    open val empezar: String get() = "Empezar"
    open val queIdioma: String get() = "¿En qué idioma quieres la aplicación?"
    open val explicaIdioma: String get() = "Cambia los textos de BalooTV. El idioma de las películas y las series se elige en el paso siguiente. Los dos se pueden cambiar en Ajustes\u00A0›\u00A0Idioma."
    open val comoVer: String get() = "¿Cómo quieres ver el contenido?"
    open val explicaContenido: String get() = "Elige el idioma del audio, los títulos y las sinopsis. En versión original, cada título suena en su idioma, con subtítulos en el de la aplicación. Se puede cambiar en Ajustes\u00A0›\u00A0Idioma."
}
