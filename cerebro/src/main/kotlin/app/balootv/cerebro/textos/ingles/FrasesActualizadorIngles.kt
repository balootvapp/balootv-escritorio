package app.balootv.cerebro.textos.ingles

import app.balootv.cerebro.textos.FrasesActualizador

open class FrasesActualizadorIngles : FrasesActualizador() {
    override fun descargando(version: String, porcentaje: Int?): String = if (porcentaje == null) "Downloading BalooTV $version" else "Downloading BalooTV $version · $porcentaje%"
    override val sinDescargar: String get() = "Couldn’t download the update. Try again."
    override val apkNoValida: String get() = "The downloaded file isn’t a valid APK."
    override val sinLeerInstalada: String get() = "Couldn’t read the installed app."
    override val noEsBalooTV: String get() = "The APK isn’t BalooTV."
    override val noEsMasNueva: String get() = "The APK isn’t newer than the installed one."
    override val otraFirma: String get() = "The APK isn’t signed by BalooTV."
    override val permisoInstalar: String get() = "To install it, BalooTV needs permission to install apps. The setting will open. Turn on “Allow from this source” and come back. The installation continues on its own."
    override fun disponible(version: String): String = "BalooTV $version is available"
    override val actualizar: String get() = "Update"
    override val puedesSeguir: String get() = "You can keep using the app. When it’s done, Android will ask you to confirm the installation."
    override val permisoNecesario: String get() = "Permission needed"
    override val abrirElAjuste: String get() = "Open the setting"
}
