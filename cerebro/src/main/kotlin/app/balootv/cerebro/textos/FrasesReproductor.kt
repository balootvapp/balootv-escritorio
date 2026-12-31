package app.balootv.cerebro.textos

import app.balootv.cerebro.reproduccion.AjusteImagen

/** El reproductor. */
open class FrasesReproductor {
    /** Tras descartar un enlace sin otro al que saltar. */
    open fun eligeOtro(aviso: String): String = "$aviso. Elige otro"
    /** [error] es null si no se sabe. */
    open fun noSirveElVideo(servicio: String, error: Int?): String = "$servicio no sirve el vídeo" + error?.let { " (error $it)" }.orEmpty() + "."
    /** Lo que mueve cada toque de «Adelantar» y «Retrasar». */
    open fun antes(cuanto: String): String = "$cuanto antes"
    open fun despues(cuanto: String): String = "$cuanto después"
    open val enlaceDescartado: String get() = "Enlace descartado"
    open val imagenTitulo: String get() = "Imagen"
    open fun imagen(v: AjusteImagen): String = when (v) {
        AjusteImagen.AJUSTAR -> "Ajustar"
        AjusteImagen.RELLENAR -> "Rellenar"
        AjusteImagen.ESTIRAR -> "Estirar"
    }
    open fun explicaImagen(v: AjusteImagen): String = when (v) {
        AjusteImagen.AJUSTAR -> "La imagen entera, con bandas"
        AjusteImagen.RELLENAR -> "Sin bandas, recorta los bordes"
        AjusteImagen.ESTIRAR -> "Sin bandas, deforma la imagen"
    }
    open val saltarIntro: String get() = "Saltar intro"
    open val saltarResumen: String get() = "Saltar resumen"
    open val saltarCreditos: String get() = "Saltar créditos"
    open val sincronizarSubtitulos: String get() = "Sincronizar subtítulos"
    open val adelantar: String get() = "Adelantar"
    open val retrasar: String get() = "Retrasar"
    open val ayudaSincronizar: String get() = "Si salen tarde, adelántalos; si salen antes de tiempo, retrásalos."
    open val sinAjustar: String get() = "Sin ajustar"
    open fun adelantados(cuanto: String): String = "Adelantados $cuanto"
    open fun retrasados(cuanto: String): String = "Retrasados $cuanto"
    /** Uno de fuera elegido a mano que no llega; el vídeo sigue sin él. */
    open val subtitulosSinBajar: String get() = "No se han podido descargar estos subtítulos"
    /** Ninguna fuente de subtítulos ha contestado, así que no se sabe si los hay. */
    open val subtitulosSinPreguntar: String get() = "No se ha podido preguntar por los subtítulos"
    /** Los de fuera han llegado cuando el reproductor de Android ya no deja añadirlos. */
    open val subtitulosTarde: String get() = "Han llegado con el vídeo ya empezado. Sal y vuelve a entrar para verlos."
    /** El vídeo ya suena y aún se están leyendo los de fuera. */
    open val buscandoSubtitulos: String get() = "Buscando subtítulos…"
    /** Los botones de los lados de la pausa en Android, para quien usa un lector de pantalla. */
    open val atrasarDiez: String get() = "Atrasar 10 segundos"
    open val adelantarDiez: String get() = "Adelantar 10 segundos"
    open val verOtrosIdiomas: String get() = "Ver otros idiomas"
    open val ocultarOtrosIdiomas: String get() = "Ocultar otros idiomas"
    open val ahoraNo: String get() = "Ahora no"
    open val sinImagenDescarga: String get() = "Este dispositivo no puede reproducir el vídeo de esta descarga."
    open val sinImagenEligeOtro: String get() = "Este dispositivo no puede reproducir el vídeo. Elige otro enlace."
    open val sinImagenNiOtro: String get() = "Este dispositivo no puede reproducir el vídeo. No hay otro enlace para este título."
    open val audio: String get() = "Audio"
    open val pellizca: String get() = "También puedes pellizcar la imagen: abre los dedos para rellenar y ciérralos para ajustar."
    open val sinListaDeFuentes: String get() = "No se ha podido traer la lista de fuentes. Sigue sonando la que elegiste."
    open val buscandoFuentes: String get() = "Buscando las fuentes de este título…"
    open val sinOtrasFuentes: String get() = "No hay otras fuentes para este título."
    open val brillo: String get() = "Brillo"
    open val volumen: String get() = "Volumen"
    open val desbloquear: String get() = "Desbloquear la pantalla"
    open val pausa: String get() = "Pausa"
    open val bloquear: String get() = "Bloquear la pantalla"
    open val seguirAsi: String get() = "Seguir así"
    open val siguienteEpisodio: String get() = "Siguiente episodio"
    open val siguesViendo: String get() = "¿Sigues viendo?"
    open fun seDetieneEn(segundos: Int): String = "se detiene en $segundos s"
    open val seguirViendo: String get() = "Seguir viendo"
    open val salir: String get() = "Salir"
    open val preparandoVideo: String get() = "Preparando el vídeo…"
    open val irAFuentes: String get() = "Ir a Fuentes"
    open fun aunNoEstaEn(servicio: String): String = "Este enlace aún no está en $servicio. Elige otro en «Cambiar enlace»."
    open val sinDolbyVision: String get() = "Este dispositivo no reproduce el Dolby Vision de este enlace"
    open val enlaceNoArranca: String get() = "Este enlace no arranca"
    open val noArrancaEligeOtro: String get() = "Este enlace no arranca. Elige otro en «Cambiar enlace»."
    open val noArrancaNiHayOtro: String get() = "Este enlace no arranca y no hay otro para este título."
    open val archivoIlegible: String get() = "El archivo no se puede leer"
    open fun conexionCortada(servicio: String): String = "Se ha cortado la conexión con $servicio."
    open val sinArchivoDescargado: String get() = "No se encuentra el archivo descargado."
    open val archivoDanado: String get() = "El archivo de este enlace está dañado o no se puede leer."
    open val sinSonidoDelMovil: String get() = "No se pudo abrir el sonido del móvil."
    open fun sinReproducir(error: String): String = "No se pudo reproducir ($error)."
    open val sinSubtitulos: String get() = "Sin subtítulos"
    open val episodios: String get() = "Episodios"
}
