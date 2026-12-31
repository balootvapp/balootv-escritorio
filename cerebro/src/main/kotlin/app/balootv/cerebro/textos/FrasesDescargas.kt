package app.balootv.cerebro.textos

/** Las descargas y su notificación. */
open class FrasesDescargas {
    open val descargas: String get() = "Descargas"
    open val descargada: String get() = "Descargada"
    open val preparando: String get() = "Preparando…"
    open val enCola: String get() = "En cola"
    open val sinDescargar: String get() = "No se pudo descargar"
    open val esperandoConexion: String get() = "Esperando conexión"
    /** «20 MB de 1,2 GB». */
    open fun llevaDe(bajado: String, total: String): String = "$bajado de $total"
    open fun enPausa(porcentaje: Int?): String = "En pausa" + porcentaje?.let { " · ${Frases.formatos.porcentaje(it)}" }.orEmpty()
    /** La cabecera de Descargas. [ocupado] es null si no hay nada bajado. */
    open fun espacio(ocupado: String?, libre: String): String =
        (if (ocupado == null) "No ocupan nada" else "Ocupan $ocupado") + " · Libres $libre"
    open fun faltan(tamano: String): String = "No cabe: faltan $tamano. Borra algo de Descargas"
    open fun aunNoEstaEn(servicio: String): String = "Aún no está en $servicio. Elige otro enlace"
    open val aunNoEstaEnTuServicio: String get() = "Aún no está en tu servicio. Elige otro enlace"
    open val explicaCanal: String get() = "Lo que se está descargando para ver sin conexión"
    open val preparandoLaDescarga: String get() = "Preparando la descarga"
    open fun terminada(que: String): String = "Descargada: $que"
    open val yaSePuedeVer: String get() = "Ya se puede ver sin conexión"
    open val pausar: String get() = "Pausar"
    open val cancelar: String get() = "Cancelar"
    /** Los del botón de descargar un episodio, [que], o una película. */
    open fun yaDescargado(que: String): String = "$que descargado: ver"
    open fun descargando(que: String): String = "Descargando $que"
    open fun seguirCon(que: String): String = "Seguir descargando $que"
    open fun reintentarCon(que: String): String = "No se pudo descargar $que: reintentar"
    open fun descargar(que: String): String = "Descargar $que"
    open val laPelicula: String get() = "la película"
    open fun noCabe(ocupa: String, quedan: String): String = "No cabe: ocupa $ocupa y quedan $quedan. Borra algo de Descargas"
    open fun noCabeLaMenor(alto: Int, ocupa: String, quedan: String): String = "No cabe: la menor en ${alto}p ocupa $ocupa y quedan $quedan. Borra algo de Descargas"
    open fun sobreLimite(alto: Int): String = "Solo hay más de ${alto}p. Elige «La mejor» en Ajustes para descargarla"
    open val sinConexionPruebaLuego: String get() = "Sin conexión. Prueba cuando vuelva."
    open val noHayMasEnlaces: String get() = "No hay más enlaces."
    open val vacio: String get() = "Lo que descargues desde la ficha (el botón Descargar) aparece aquí y se puede ver sin conexión."
    open val ver: String get() = "Ver"
    open val seguirDescargando: String get() = "Seguir descargando"
    open val cancelarYBorrar: String get() = "Cancelar y borrar"
    open fun en(servicio: String): String = "En $servicio"
    open fun aunNoEn(servicio: String): String = "Aún no está en $servicio"
    open val laTemporada: String get() = "Descargar la temporada"
}
