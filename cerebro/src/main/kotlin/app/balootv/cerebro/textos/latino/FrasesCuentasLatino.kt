package app.balootv.cerebro.textos.latino

import app.balootv.cerebro.textos.FrasesCuentas

open class FrasesCuentasLatino : FrasesCuentas() {
    override fun cambiosDescartados(n: Int): String =
        if (n == 1) "Había 1 cambio sin subir de la cuenta anterior de Trakt y se descartó: no se escribe en esta."
        else "Había $n cambios sin subir de la cuenta anterior de Trakt y se descartaron: no se escriben en esta."
    override val traktRara: String get() = "Trakt respondió algo que no se entiende. Inténtalo otra vez."
    override val codigoUsado: String get() = "Ese código ya se usó. Pide otro."
    override val traktRechazada: String get() = "Rechazaste la vinculación en trakt.tv."
    override val simklSinVincularse: String get() = "No se pudo vincular SIMKL. Inténtalo otra vez."
    override fun haRespondidoConError(servicio: String, codigo: Int): String = "$servicio respondió con un error ($codigo)."
    override fun sinLeer(servicio: String): String = "No se pudo leer $servicio."
    override val sinLeerTuCuenta: String get() = "No se pudo leer tu cuenta."
    override val simklEnSuLimite: String get() = "SIMKL llegó a su límite de hoy. Mañana se pone al día solo."
    override fun noLaHaAdmitido(servicio: String): String = "$servicio no la admitió"
    override fun sinSubir(motivo: String): String = "No se pudo subir: $motivo"
    override fun haCerradoLaSesion(servicio: String): String = "$servicio cerró la sesión"
    override val sesionDeTrakt: String get() = "401: Trakt cerró la sesión"
    override fun limites(enMiLista: Int, listas: Int, notas: Int?): String = listOfNotNull(
        "$enMiLista en Mi lista",
        if (listas == 1) "1 lista" else "$listas listas",
        notas?.let { if (it == 1) "1 calificación" else "$it calificaciones" },
    ).joinToString(", ")
    override fun sesionCerrada(servicio: String): String = "$servicio cerró la sesión. Vuelve a vincular."
    override fun cambiosNoAdmitidos(servicio: String): String = "Cambios que $servicio no admitió"
    override val sinComprobarClave: String get() = "No se pudo verificar la clave. Vuelve a intentarlo."
    override val sinGuardarClave: String get() = "No se pudo guardar la clave. Vuelve a intentarlo."
    override val autorizaAllDebrid: String get() = "AllDebrid te mandó un correo para autorizar el acceso. Ábrelo, presiona el enlace y vuelve a probar."
    override val autorizaAllDebridArchivo: String get() = "AllDebrid no pudo abrir este archivo. Si te llegó un correo suyo para autorizar el acceso, ábrelo, presiona el enlace y vuelve a probar."
    override val avisoAllDebrid: String get() = "La primera vez que cada fuente use tu clave, AllDebrid te mandará un correo para autorizarla. Ábrelo y presiona el enlace."
    override val recordatorioAllDebrid: String get() = "Si una fuente falla, revisa tu correo. AllDebrid pide autorizar cada fuente la primera vez."
    override val simklHaCaducado: String get() = "La sesión de SIMKL caducó"
    override fun sinCodigoError(servicio: String, codigo: Int): String = "$servicio no dio un código (error $codigo)."
    override val simklSinCodigo: String get() = "SIMKL no dio un código. Inténtalo otra vez en un rato."
    override fun respondioConErrorAlVincular(servicio: String, codigo: Int): String = "$servicio respondió con un error ($codigo). Pide otro código."
    override val codigoCaducadoPideOtro: String get() = "El código caducó. Pide otro."
    override val simklSoloLectura: String get() = "SIMKL solo dio permiso para leer. Vincula otra vez y acepta todo."
    override val sinLeerQuitadas: String get() = "No se pudieron leer"
    override val usasSimkl: String get() = "Usas SIMKL. Vincular Trakt desvincula SIMKL en este dispositivo; lo guardado y lo visto aquí se quedan."
    override val usasTrakt: String get() = "Usas Trakt. Vincular SIMKL desvincula Trakt en este dispositivo; lo guardado y lo visto aquí se quedan."
    override val sinQuitadas: String get() = "Trakt no dio las series quitadas."
    override val explicaQuitadas: String get() = "No salen en Seguir viendo hasta que presiones «Devolver»."
    override fun nadaPendiente(servicio: String): String = "Nada pendiente: todo lo que hiciste está en $servicio."
    override fun explicaNoAdmitidos(servicio: String): String = "$servicio no admitió estos cambios tras varios intentos: puedes volver a probar o descartarlos."
    override val codigoCaducado: String get() = "El código caducó"
    override val sesionDeTuCuentaCerrada: String get() = "Se cerró la sesión de tu cuenta. Vuelve a vincular."
}
