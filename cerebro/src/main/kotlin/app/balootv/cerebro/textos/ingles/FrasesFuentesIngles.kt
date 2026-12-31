package app.balootv.cerebro.textos.ingles

import app.balootv.cerebro.fuentes.AvisoFuente
import app.balootv.cerebro.fuentes.Cabecera
import app.balootv.cerebro.fuentes.CalidadAutomatica
import app.balootv.cerebro.fuentes.MostrarServicio
import app.balootv.cerebro.fuentes.Razon
import app.balootv.cerebro.fuentes.Tipo
import app.balootv.cerebro.textos.Frases
import app.balootv.cerebro.textos.FrasesFuentes

open class FrasesFuentesIngles : FrasesFuentes() {
    override fun tipo(t: Tipo): String? = when (t) {
        Tipo.REMUX -> "Remux"
        Tipo.BLURAY -> "Blu-ray"
        Tipo.WEBDL -> "WEB"
        Tipo.MICRO, Tipo.RIP -> "Light"
        Tipo.HDTV -> "Recorded from TV"
        Tipo.DESCONOCIDO -> null
    }
    override fun debajoLoDemas(aviso: String): String = "$aviso. Everything else is below, in case you want to try it."
    override fun fuenteCon(servicios: String): String = "Source · $servicios"
    override val deSerie: String get() = "Included source"
    override fun claveCorta(minimo: Int): String = "Keys have at least $minimo characters. Copy all of it."
    override fun seGuardaAqui(donde: String): String = "$donde It’s stored encrypted on this device."
    override fun seGuardaEnPc(donde: String): String = "$donde It’s stored encrypted on this PC, and only your Windows user can read it."
    override val queSon: String
        get() = "BalooTV doesn’t come with content. Your sources are the addresses it gets the options for each title from, and you add them yourself."
    override val luego: String get() = "If you don’t have them handy, choose Next and add them whenever you want in Settings, under Sources."
    override fun sinClave(ayuda: String): String = "No key. $ayuda"
    override val comprobandoLaClave: String get() = "Checking the key…"
    override fun claveFunciona(servicio: String): String = "$servicio · The key works."
    override fun caducada(servicio: String, web: String): String = "Your $servicio subscription has expired. Renew it at $web."
    override fun claveMala(servicio: String): String = "Invalid key. $servicio doesn’t accept it. Make sure it’s complete."
    override val claveSinComprobar: String get() = "Couldn’t check the key (no connection)."
    override fun claveRechazada(servicio: String): String = "Invalid key. $servicio doesn’t accept it. Copy all of it."
    override fun sinSuscripcion(servicio: String): String = "That $servicio account doesn’t have an active subscription."
    override val claveSinComprobarMiraLaConexion: String get() = "Couldn’t check the key. Check your connection and try again."
    override fun cuantas(n: Int): String = when (n) {
        0 -> "No sources yet. Without them, there’s nothing to play."
        1 -> "1 source"
        else -> "$n sources"
    }
    override val estadoSinClave: String get() = "No key"
    override val estadoFuncionando: String get() = "Working"
    override val estadoCaducada: String get() = "Expired"
    override val estadoClaveMala: String get() = "Invalid key"
    override val estadoSinConexion: String get() = "No connection, couldn’t check it"
    override fun ayudaCaducada(web: String): String = "Your subscription has expired. Renew it at $web."
    override fun ayudaClaveMala(servicio: String): String = "$servicio doesn’t accept it. Make sure it’s complete."
    override fun orden(servicios: List<String>): String =
        if (servicios.isEmpty()) "No service. You can’t play or download." else servicios.joinToString(", then ")
    override val ayudaOrden: String get() = "If the first one doesn’t have a title ready or fails, BalooTV tries the next one."
    override fun ningunaVale(n: Int): String =
        if (n == 1) "None work with your services. The one you have is for another service."
        else "None work with your services. The $n you have are for another service."
    override fun deOtroSinUsar(n: Int): String = "$n for another service, not used"
    override fun lineaMala(linea: Int): String = "Line $linea doesn’t look like an address. It won’t be used."
    override fun lineasMalas(lineas: List<Int>): String = "Lines ${Frases.formatos.lista(lineas.map { it.toString() })} don’t look like addresses. They won’t be used."
    override fun paraOtroServicio(marcador: String, servicio: String): String =
        "The ones with $marcador are for $servicio. They won’t be used until you add it in Services."
    override fun faltaLaClaveDe(marcador: String, servicio: String): String =
        "The ones with $marcador won’t work until you add your $servicio key."
    override fun sinPreguntar(motivo: String?): String = "Couldn’t ask the sources (${motivo ?: Frases.errores.sinConexionCorto})."
    override val ayudaAnadir: String get() = "Paste the address of a source, or several, one per line. Where your service key goes, type {torbox} and BalooTV puts in the key of the service you use. If you set the source up on its website with your service, paste the address it gives you, without connecting the service here."
    override fun numerada(n: Int): String = "Source $n"
    override val noPareceDireccion: String get() = "Doesn’t look like an address · not used"
    override val fuente: String get() = "Source"
    override fun sinUsarPide(servicio: String): String = "Not used · needs $servicio"
    override val noHaceFalta: String get() = "Not needed if your sources’ address already includes your service."
    override val ejemploDireccion: String get() = "https://…/manifest.json"
    override val ejemploFuente: String get() = "My source"
    override val ejemploOtraFuente: String get() = "Another source"
    override val recomendado: String get() = "Recommended"
    override fun aviso(v: AvisoFuente): String = when (v) {
        AvisoFuente.SUENA_AHORA -> "Playing now"
        AvisoFuente.PREPARAR -> "Needs to be prepared"
        AvisoFuente.DUDOSA -> "Spanish (Spain)?"
        AvisoFuente.POR_CONFIRMAR -> "Language unconfirmed"
        AvisoFuente.DOLBY_VISION -> "May fail here"
    }
    override fun cabecera(v: Cabecera): String = when (v) {
        Cabecera.CUATRO_K -> "4K"
        Cabecera.MIL_OCHENTA -> "1080p"
        Cabecera.MENOS -> "Below 1080p"
        Cabecera.SIN_PREPARAR -> "Not ready yet"
        Cabecera.EN_DUDA -> "Unconfirmed"
        Cabecera.CASTELLANO -> "Spanish (Spain)"
        Cabecera.OTROS_IDIOMAS -> "Other languages"
        Cabecera.VERSION_ORIGINAL -> "Original version"
    }
    override fun razon(v: Razon): String = when (v) {
        Razon.PESO -> "Smaller file"
        Razon.DOLBY_VISION -> "This device can’t play Dolby Vision"
        Razon.CUATRO_K -> "This device can’t play 4K"
        Razon.SONIDO -> "Better sound"
        Razon.COPIA -> "Better copy"
        Razon.REMUX -> "Remux"
        Razon.COMPRESION -> "Less compressed"
        Razon.GRUPO -> "Same as the previous episode"
        Razon.TITULO -> "The others don’t name the title correctly"
    }
    override val noEsEsteTitulo: String get() = "Wrong title"
    override val cambiarNombre: String get() = "Rename"
    override fun volverA(nombre: String): String = "Back to “$nombre”"
    override fun calidad(v: CalidadAutomatica): String = when (v) {
        CalidadAutomatica.EQUILIBRADA -> "Balanced"
        CalidadAutomatica.MAXIMA -> "Maximum"
    }
    override fun ayudaCalidad(v: CalidadAutomatica): String = when (v) {
        CalidadAutomatica.EQUILIBRADA -> "Good quality without huge files"
        CalidadAutomatica.MAXIMA -> "The best quality this device supports. Needs a good connection"
    }
    override val comoMostrar: String get() = "How links are shown"
    override val servicio: String get() = "Service"
    override val nombreDelArchivo: String get() = "File name"
    override val siempreSeMuestran: String get() = "Quality, type, size, language, and whether it’s ready are always shown."
    override fun mostrarServicio(v: MostrarServicio): String = when (v) {
        MostrarServicio.SI_VARIOS -> "Only with several"
        MostrarServicio.SIEMPRE -> "Always"
        MostrarServicio.NUNCA -> "Never"
    }
    override val vieneConBalooTV: String get() = "Included with BalooTV"
    override fun anadidaDeSubtitulos(nombre: String): String = "Added as a subtitle source: $nombre"
    override fun noDaSubtitulos(nombre: String): String = "$nombre has no subtitles"
    override fun sinConfigurar(nombre: String): String = "$nombre isn’t set up. Set it up on its page first and paste the address it gives you"
    override val noEsDireccionWeb: String get() = "Not a web address (it must start with https://)"
    override val noRespondeComprueba: String get() = "Not responding. Check the address or try later"
    override val noEsFuenteValida: String get() = "Doesn’t look like a valid source (it has no manifest)"
    override val yaLaTenias: String get() = "You already had it"
    override fun esDeEnlaces(nombre: String): String = "$nombre is a link source. Add it in Settings, Sources"
    override fun unicaDeSubtitulos(nombre: String): String = "$nombre is your only subtitle source. Add another before removing it"
    override val faltaClave: String get() = "Your service key is missing"
    override val faltaClaveTexto: String get() = "Your sources need it to search and play. Enter it in Settings, under Services."
    override val faltanFuentes: String get() = "No sources yet"
    override val faltanFuentesTexto: String get() = "BalooTV doesn’t come with content. It plays what you add. Paste your sources’ addresses in Settings, under Sources."
    override val faltanLasDos: String get() = "Your service and your sources are missing"
    override val faltanLasDosTexto: String get() = "To play or download you need your service key and your sources. It only takes a moment in Settings."
    override val deOtroServicio: String get() = "Your sources are for another service"
    override val deOtroServicioTexto: String get() = "Your sources use the key of a service you haven’t added. Add it or change your sources in Settings."
    override val estadoComprobando: String get() = "Checking…"
    override fun pegaOtraClave(servicio: String, primero: String): String = "Paste your $servicio key. It will go after $primero. You can change the order in Settings."
    override fun claveDe(servicio: String): String = "$servicio key"
    override fun comprobandoClaveDe(servicio: String): String = "Checking the key with $servicio…"
    override val guardarLaClave: String get() = "Save the key"
    override val quitarla: String get() = "Remove it"
    override fun cambiaElNombre(maximo: Int): String = "It only changes how it appears in lists, links, and subtitles. Up to $maximo characters."
    override fun explicaServicios(ayuda: String): String = "Add your service key to play and download. If you have several, they’re tried in order. $ayuda"
    override fun sinClaveEn(servicio: String): String = "$servicio · No key"
    override val sinClavePegala: String get() = "No key. Paste it to use this service."
    override fun quitarServicio(servicio: String): String = "Remove $servicio"
    override val otraVezParaQuitarlo: String get() = "Tap again to remove it"
    override val ningunaTiene: String get() = "None of your sources have this title."
    override val preguntandoATusFuentes: String get() = "Asking your sources…"
}
