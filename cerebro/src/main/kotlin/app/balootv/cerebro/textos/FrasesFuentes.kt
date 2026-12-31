package app.balootv.cerebro.textos

import app.balootv.cerebro.fuentes.AvisoFuente
import app.balootv.cerebro.fuentes.Cabecera
import app.balootv.cerebro.fuentes.CalidadAutomatica
import app.balootv.cerebro.fuentes.MostrarServicio
import app.balootv.cerebro.fuentes.Razon
import app.balootv.cerebro.fuentes.Tipo

/** Las fuentes, los servicios y la lista de enlaces. */
open class FrasesFuentes {
    /** El tipo de copia en llano; sin dato, nada. */
    open fun tipo(t: Tipo): String? = when (t) {
        Tipo.REMUX -> "Remux"
        Tipo.BLURAY -> "Blu-ray"
        Tipo.WEBDL -> "WEB"
        Tipo.MICRO, Tipo.RIP -> "Ligera"
        Tipo.HDTV -> "Grabado de TV"
        Tipo.DESCONOCIDO -> null
    }
    /** Encima de la lista cuando nada está en el idioma que se busca: [aviso] dice cuál. */
    open fun debajoLoDemas(aviso: String): String = "$aviso. Debajo tienes lo demás, por si quieres probar."
    /** Lo que hace una fuente con varios servicios: con cuáles funciona. */
    open fun fuenteCon(servicios: String): String = "Fuente · $servicios"
    /** La de subtítulos que trae la app, sin decir de quién es. */
    open val deSerie: String get() = "Fuente de serie"
    open fun claveCorta(minimo: Int): String = "Las claves tienen al menos $minimo caracteres: cópiala entera."
    open fun seGuardaAqui(donde: String): String = "$donde Se guarda cifrada en este dispositivo."
    open fun seGuardaEnPc(donde: String): String = "$donde Se guarda cifrada en este PC (solo tu usuario de Windows puede leerla)."
    open val queSon: String
        get() = "BalooTV no trae contenido. Tus fuentes son las direcciones de las que saca las opciones para ver cada título, y las pones tú."
    open val luego: String get() = "Si ahora no las tienes a mano, pulsa Siguiente y añádelas cuando quieras en Ajustes, en Fuentes."
    open fun sinClave(ayuda: String): String = "Sin clave. $ayuda"
    open val comprobandoLaClave: String get() = "Comprobando la clave…"
    open fun claveFunciona(servicio: String): String = "$servicio · La clave funciona."
    open fun caducada(servicio: String, web: String): String = "La suscripción de $servicio ha caducado: renuévala en $web."
    open fun claveMala(servicio: String): String = "Clave no válida: $servicio no la acepta. Revisa que esté entera."
    open val claveSinComprobar: String get() = "No se ha podido comprobar la clave (sin conexión)."
    open fun claveRechazada(servicio: String): String = "Clave no válida: $servicio no la acepta. Cópiala entera."
    open fun sinSuscripcion(servicio: String): String = "Esa cuenta de $servicio no tiene la suscripción activa."
    open val claveSinComprobarMiraLaConexion: String get() = "No se ha podido comprobar la clave. Mira la conexión y vuelve a intentarlo."
    open fun cuantas(n: Int): String = when (n) {
        0 -> "Sin fuentes todavía. Sin ellas no hay nada que reproducir."
        1 -> "1 fuente"
        else -> "$n fuentes"
    }
    open val estadoSinClave: String get() = "Sin clave"
    open val estadoFuncionando: String get() = "Funcionando"
    open val estadoCaducada: String get() = "Caducada"
    open val estadoClaveMala: String get() = "Clave no válida"
    open val estadoSinConexion: String get() = "Sin conexión: no se ha podido comprobar"
    open fun ayudaCaducada(web: String): String = "La suscripción ha caducado: renuévala en $web."
    open fun ayudaClaveMala(servicio: String): String = "$servicio no la acepta. Revisa que esté entera."
    /** Los servicios en su orden: «TorBox, luego Premiumize y luego Real-Debrid». */
    open fun orden(servicios: List<String>): String = when (servicios.size) {
        0 -> "Sin servicio: no se puede reproducir ni descargar."
        1 -> servicios.single()
        else -> servicios.first() + ", luego " + servicios.drop(1).joinToString(" y luego ")
    }
    open val ayudaOrden: String get() = "Si el primero no tiene un título en caché o falla, BalooTV prueba con el siguiente."
    open fun ningunaVale(n: Int): String =
        "Ninguna vale para tus servicios: ${if (n == 1) "la que tienes es" else "las $n que tienes son"} de otro servicio."
    open fun deOtroSinUsar(n: Int): String = if (n == 1) "1 de otro servicio, sin usar" else "$n de otro servicio, sin usar"
    open fun lineaMala(linea: Int): String = "La línea $linea no parece una dirección: no se usará."
    open fun lineasMalas(lineas: List<Int>): String = "Las líneas ${lineas.dropLast(1).joinToString(", ")} y ${lineas.last()} no parecen direcciones: no se usarán."
    open fun paraOtroServicio(marcador: String, servicio: String): String =
        "Las que llevan $marcador son para $servicio: no se usarán mientras no lo añadas en Servicios."
    open fun faltaLaClaveDe(marcador: String, servicio: String): String =
        "Las que llevan $marcador no funcionarán hasta que pongas la clave de $servicio."
    /** [motivo] es null si no se sabe. */
    open fun sinPreguntar(motivo: String?): String = "No se pudo preguntar a las fuentes (${motivo ?: Frases.errores.sinConexionCorto})."
    open val ayudaAnadir: String get() = "Pega la dirección de una fuente, o varias, una por línea. Donde va la clave de tu servicio escribe {torbox}: BalooTV pone la del servicio que uses. Si la configuras en su web con tu servicio, pega la dirección que te dé, sin vincularlo."
    open fun numerada(n: Int): String = "Fuente $n"
    open val noPareceDireccion: String get() = "No parece una dirección · sin usar"
    open val fuente: String get() = "Fuente"
    open fun sinUsarPide(servicio: String): String = "Sin usar · pide $servicio"
    open val noHaceFalta: String get() = "No hace falta si la dirección de tus fuentes ya incluye tu servicio."
    open val ejemploDireccion: String get() = "https://…/manifest.json"
    open val ejemploFuente: String get() = "Mi fuente"
    open val ejemploOtraFuente: String get() = "Otra fuente"
    open val recomendado: String get() = "Recomendado"
    open fun aviso(v: AvisoFuente): String = when (v) {
        AvisoFuente.SUENA_AHORA -> "Suena ahora"
        AvisoFuente.PREPARAR -> "Hay que prepararla"
        AvisoFuente.DUDOSA -> "¿Castellano?"
        AvisoFuente.POR_CONFIRMAR -> "Idioma por confirmar"
        AvisoFuente.DOLBY_VISION -> "Puede fallar aquí"
    }
    open fun cabecera(v: Cabecera): String = when (v) {
        Cabecera.CUATRO_K -> "4K"
        Cabecera.MIL_OCHENTA -> "1080p"
        Cabecera.MENOS -> "Menos de 1080p"
        Cabecera.SIN_PREPARAR -> "Sin preparar"
        Cabecera.EN_DUDA -> "En duda"
        Cabecera.CASTELLANO -> "Castellano"
        Cabecera.OTROS_IDIOMAS -> "Otros idiomas"
        Cabecera.VERSION_ORIGINAL -> "Versión original"
    }
    open fun razon(v: Razon): String = when (v) {
        Razon.PESO -> "Más ligera"
        Razon.DOLBY_VISION -> "Este dispositivo no reproduce Dolby Vision"
        Razon.CUATRO_K -> "Este dispositivo no reproduce 4K"
        Razon.SONIDO -> "Mejor sonido"
        Razon.COPIA -> "Mejor copia"
        Razon.REMUX -> "Remux"
        Razon.COMPRESION -> "Menos comprimido"
        Razon.GRUPO -> "La misma del capítulo anterior"
        Razon.TITULO -> "Las otras no dicen bien el título"
    }
    open val noEsEsteTitulo: String get() = "No es este título"
    open val cambiarNombre: String get() = "Cambiar nombre"
    open fun volverA(nombre: String): String = "Volver a «$nombre»"
    open fun calidad(v: CalidadAutomatica): String = when (v) {
        CalidadAutomatica.EQUILIBRADA -> "Equilibrada"
        CalidadAutomatica.MAXIMA -> "Máxima"
    }
    open fun ayudaCalidad(v: CalidadAutomatica): String = when (v) {
        CalidadAutomatica.EQUILIBRADA -> "Buena calidad sin copias enormes"
        CalidadAutomatica.MAXIMA -> "La mejor calidad que admite este dispositivo. Necesita una buena conexión"
    }
    open val comoMostrar: String get() = "Cómo mostrar los enlaces"
    open val servicio: String get() = "Servicio"
    open val nombreDelArchivo: String get() = "Nombre del archivo"
    open val siempreSeMuestran: String get() = "La calidad, el tipo, el tamaño, el idioma y si está preparado se muestran siempre."
    open fun mostrarServicio(v: MostrarServicio): String = when (v) {
        MostrarServicio.SI_VARIOS -> "Solo con varios"
        MostrarServicio.SIEMPRE -> "Siempre"
        MostrarServicio.NUNCA -> "Nunca"
    }
    open val vieneConBalooTV: String get() = "Viene con BalooTV"
    open fun anadidaDeSubtitulos(nombre: String): String = "Añadida como fuente de subtítulos: $nombre"
    open fun noDaSubtitulos(nombre: String): String = "$nombre no da subtítulos"
    open fun sinConfigurar(nombre: String): String = "$nombre está sin configurar: configúrala primero en su página y pega la dirección que te da"
    open val noEsDireccionWeb: String get() = "No es una dirección web (tiene que empezar por https://)"
    open val noRespondeComprueba: String get() = "No responde: comprueba la dirección o prueba más tarde"
    open val noEsFuenteValida: String get() = "No parece una fuente válida (no tiene manifiesto)"
    open val yaLaTenias: String get() = "Ya la tenías"
    open fun esDeEnlaces(nombre: String): String = "$nombre es una fuente de enlaces: añádela en Ajustes, Fuentes"
    open fun unicaDeSubtitulos(nombre: String): String = "$nombre es tu única fuente de subtítulos: añade otra antes de quitarla"
    open val faltaClave: String get() = "Falta la clave de tu servicio"
    open val faltaClaveTexto: String get() = "Tus fuentes la necesitan para buscar y reproducir. Escríbela en Ajustes, en Servicios."
    open val faltanFuentes: String get() = "Faltan tus fuentes"
    open val faltanFuentesTexto: String get() = "BalooTV no trae contenido, reproduce lo que tú añades. Pega las direcciones de tus fuentes en Ajustes, en Fuentes."
    open val faltanLasDos: String get() = "Faltan tu servicio y tus fuentes"
    open val faltanLasDosTexto: String get() = "Para reproducir o descargar hacen falta la clave de tu servicio y tus fuentes. Se ponen en Ajustes en un momento."
    open val deOtroServicio: String get() = "Tus fuentes son de otro servicio"
    open val deOtroServicioTexto: String get() = "Las fuentes que tienes llevan la clave de un servicio que no tienes puesto. Añádelo o cambia de fuentes en Ajustes."
    open val estadoComprobando: String get() = "Comprobando…"
    open fun pegaOtraClave(servicio: String, primero: String): String = "Pega tu clave de $servicio: irá detrás de $primero. El orden se cambia en Ajustes."
    open fun claveDe(servicio: String): String = "Clave de $servicio"
    open fun comprobandoClaveDe(servicio: String): String = "Comprobando la clave con $servicio…"
    open val guardarLaClave: String get() = "Guardar la clave"
    open val quitarla: String get() = "Quitarla"
    open fun cambiaElNombre(maximo: Int): String = "Solo cambia cómo se ve en las listas, en los enlaces y en los subtítulos. Hasta $maximo caracteres."
    open fun explicaServicios(ayuda: String): String = "Pon la clave de tu servicio para poder reproducir y descargar; si tienes varios, se prueban en orden. $ayuda"
    open fun sinClaveEn(servicio: String): String = "$servicio · Sin clave"
    open val sinClavePegala: String get() = "Sin clave. Pégala para usarlo."
    open fun quitarServicio(servicio: String): String = "Quitar $servicio"
    open val otraVezParaQuitarlo: String get() = "Toca otra vez para quitarlo"
    open val ningunaTiene: String get() = "Ninguna de tus fuentes tiene este título."
    open val preguntandoATusFuentes: String get() = "Preguntando a tus fuentes…"
}
