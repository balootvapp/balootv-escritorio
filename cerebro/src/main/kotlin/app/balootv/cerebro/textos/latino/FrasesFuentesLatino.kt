package app.balootv.cerebro.textos.latino

import app.balootv.cerebro.fuentes.AudioDelAnime
import app.balootv.cerebro.fuentes.AvisoFuente
import app.balootv.cerebro.fuentes.Cabecera
import app.balootv.cerebro.fuentes.CalidadAutomatica
import app.balootv.cerebro.fuentes.MostrarServicio
import app.balootv.cerebro.fuentes.Razon
import app.balootv.cerebro.textos.FrasesFuentes

open class FrasesFuentesLatino : FrasesFuentes() {
    override val luego: String get() = "Si ahora no las tienes a mano, presiona Siguiente y agrégalas cuando quieras en Ajustes, en Fuentes."
    override val comprobandoLaClave: String get() = "Verificando la clave…"
    override fun caducada(servicio: String, web: String): String = "La suscripción de $servicio caducó: renuévala en $web."
    override val claveSinComprobar: String get() = "No se pudo verificar la clave (sin conexión)."
    override val claveSinComprobarMiraLaConexion: String get() = "No se pudo verificar la clave. Revisa la conexión y vuelve a intentarlo."
    override val estadoSinConexion: String get() = "Sin conexión: no se pudo verificar"
    override fun ayudaCaducada(web: String): String = "La suscripción caducó: renuévala en $web."
    override fun ningunaVale(n: Int): String =
        "Ninguna sirve para tus servicios: ${if (n == 1) "la que tienes es" else "las $n que tienes son"} de otro servicio."
    override fun paraOtroServicio(marcador: String, servicio: String): String =
        "Las que llevan $marcador son para $servicio: no se usarán mientras no lo agregues en Servicios."
    override val ayudaAnadir: String get() = "Pega la dirección de una fuente, o varias, una por línea. Donde va la clave de tu servicio escribe {torbox}: BalooTV pone la del servicio que uses. Si la configuras en su sitio web con tu servicio, pega la dirección que te dé, sin vincularlo."
    override fun anadidaDeSubtitulos(nombre: String): String = "Agregada como fuente de subtítulos: $nombre"
    override val noRespondeComprueba: String get() = "No responde: revisa la dirección o prueba más tarde"
    override fun esDeEnlaces(nombre: String): String = "$nombre es una fuente de enlaces: agrégala en Ajustes, Fuentes"
    override fun unicaDeSubtitulos(nombre: String): String = "$nombre es tu única fuente de subtítulos: agrega otra antes de quitarla"
    override val faltanFuentesTexto: String get() = "BalooTV no trae contenido, reproduce lo que tú agregas. Pega las direcciones de tus fuentes en Ajustes, en Fuentes."
    override val faltanLasDosTexto: String get() = "Para reproducir o descargar hacen falta la clave de tu servicio y tus fuentes. Se agregan en Ajustes en un momento."
    override val deOtroServicioTexto: String get() = "Las fuentes que tienes llevan la clave de un servicio que no tienes puesto. Agrégalo o cambia de fuentes en Ajustes."
    override val estadoComprobando: String get() = "Verificando…"
    override fun comprobandoClaveDe(servicio: String): String = "Verificando la clave con $servicio…"
}
