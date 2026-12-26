package app.balootv.cerebro.ajustes

import app.balootv.cerebro.addons.PlantillaFuente
import app.balootv.cerebro.addons.ServicioIncluido
import app.balootv.cerebro.catalogo.ConfigCatalogo
import app.balootv.cerebro.catalogo.OpcionesCatalogo
import app.balootv.cerebro.catalogo.Portada
import app.balootv.cerebro.catalogo.TipoFila
import app.balootv.cerebro.servicio.EstadoServicio
import app.balootv.cerebro.servicio.Servicio
import app.balootv.cerebro.servicio.ServiciosEnUso
import java.time.LocalDate

/**
 * La lista principal de Ajustes, con los mismos nombres y el mismo orden en el móvil, la tablet, Windows y la tele
 * (regla común en `docs/ajustes-comunes.md` de la raíz: no se cambian en una app sola). Descargas y Almacenamiento
 * solo existen en el móvil y la tablet. Configuración avanzada, la penúltima, siempre a la vista.
 * Apariencia se quitó del móvil: todas las apps son solo oscuras.
 */
enum class SeccionAjustes(val titulo: String) {
    CUENTA("Cuenta"),
    SERVICIOS("Servicios"),
    FUENTES("Fuentes"),
    DESCARGAS("Descargas"),
    ALMACENAMIENTO("Almacenamiento"),
    CATALOGO("Catálogo"),
    CONFIGURACION_AVANZADA("Configuración avanzada"),
    ACERCA_DE("Acerca de"),
    ;

    companion object {
        val MOVIL: List<SeccionAjustes> = entries
        val DE_SOBREMESA: List<SeccionAjustes> = entries - DESCARGAS - ALMACENAMIENTO
    }
}

/** La cuenta vinculada para el resumen: [servicio] es «Trakt» o «SIMKL». */
data class CuentaVinculada(val servicio: String, val usuario: String, val caducada: Boolean = false)

/** Los resúmenes de cada fila de la lista principal, puros para probarlos en JVM. Nunca enseñan una clave ni una fuente. */
object ResumenAjustes {

    /** «Trakt · usuario», «SIMKL · usuario», «Sin cuenta» o «Vuelve a vincular Trakt» si caducó. */
    fun cuenta(cuenta: CuentaVinculada?): String = when {
        cuenta == null -> "Sin cuenta"
        cuenta.caducada -> "Vuelve a vincular ${cuenta.servicio}"
        cuenta.usuario.isBlank() -> cuenta.servicio
        else -> "${cuenta.servicio} · ${cuenta.usuario}"
    }

    /**
     * «TorBox, luego Premiumize · Funcionando» si todos van; si uno falla, ese con su estado; mientras se comprueban,
     * solo el orden. Con tres o más, «TorBox, luego Premiumize y 1 más». Sin ninguno, «Incluido en tus fuentes» si
     * alguna de las [fuentes] pegadas no pide servicio, y si no, «Sin vincular».
     */
    fun servicios(activos: ServiciosEnUso, estados: Map<Servicio, EstadoServicio>, fuentes: List<String> = emptyList()): String {
        val orden = activos.orden
        if (orden.isEmpty()) return if (ServicioIncluido.hay(fuentes)) ServicioIncluido.INCLUIDO else ServicioIncluido.SIN_VINCULAR
        orden.firstOrNull { estados[it] != null && estados[it] != EstadoServicio.Funciona }?.let { s ->
            return "${s.nombre} · ${estadoCorto(estados.getValue(s))}"
        }
        val nombres = when (orden.size) {
            1 -> orden.single().nombre
            2 -> "${orden[0].nombre}, luego ${orden[1].nombre}"
            else -> "${orden[0].nombre}, luego ${orden[1].nombre} y ${orden.size - 2} más"
        }
        return if (orden.all { estados[it] == EstadoServicio.Funciona }) "$nombres · Funcionando" else nombres
    }

    private fun estadoCorto(e: EstadoServicio): String = when (e) {
        EstadoServicio.Funciona -> "Funcionando"
        EstadoServicio.Caducada -> "Suscripción caducada"
        EstadoServicio.ClaveMala -> "Clave no válida"
        EstadoServicio.SinConexion -> "Sin conexión"
    }

    /**
     * «3 fuentes», «1 fuente», «Sin fuentes»; las que piden un servicio que no está se cuentan aparte («3 fuentes · 1
     * sin usar»). Sin ningún servicio se cuentan todas. Lo que no es una dirección no cuenta: no se usa.
     */
    fun fuentes(guardadas: List<String>, servicios: ServiciosEnUso): String {
        val plantillas = guardadas.filter { PlantillaFuente.pareceDireccion(it) }
        if (plantillas.isEmpty()) return "Sin fuentes"
        val usadas = if (!servicios.vinculado) plantillas.size else plantillas.count { p ->
            PlantillaFuente.pide(p) == null || servicios.orden.any { PlantillaFuente.valePara(p, it) }
        }
        val otras = plantillas.size - usadas
        return when {
            otras == 0 -> cuantas(usadas)
            usadas == 0 -> "Ninguna vale para tus servicios"
            else -> "${cuantas(usadas)} · $otras sin usar"
        }
    }

    private fun cuantas(n: Int) = if (n == 1) "1 fuente" else "$n fuentes"

    /** «1080p · solo con wifi», «La mejor · también con datos». */
    fun descargas(mejor: Boolean, soloWifi: Boolean): String =
        (if (mejor) "La mejor" else "1080p") + " · " + (if (soloWifi) "solo con wifi" else "también con datos")

    /** «8 filas en Películas · 6 en Series»: las que aparecen hoy con lo elegido en Ajustes › Catálogo. */
    fun catalogo(opciones: OpcionesCatalogo, hoy: LocalDate): String {
        val p = ConfigCatalogo.filas(Portada.PELICULAS, hoy, opciones).size
        val s = ConfigCatalogo.filas(Portada.SERIES, hoy, opciones).size
        return "${if (p == 1) "1 fila" else "$p filas"} en Películas · $s en Series"
    }

    fun acercaDe(version: String): String = "BalooTV $version"

    /**
     * «1 fuente de subtítulos»; con algo cambiado respecto a lo de fábrica, cuántos cambios («· 1 cambio», «· 3
     * cambios»), no cuáles: junto al título no caben. Los mismos textos que Android TV (`ResumenAjustes`).
     * Sin fuentes guardadas cuenta la de serie, que vuelve sola.
     */
    fun avanzada(v: ConfiguracionAvanzada.Valores): String {
        val n = v.fuentesSubtitulos.coerceAtLeast(1)
        val subtitulos = if (n == 1) "1 fuente de subtítulos" else "$n fuentes de subtítulos"
        return when (val c = v.cambios.size) {
            0 -> subtitulos
            1 -> "$subtitulos · 1 cambio"
            else -> "$subtitulos · $c cambios"
        }
    }

    /**
     * La fila «Quitadas de Seguir viendo» de Cuenta: solo con Trakt vinculada (SIMKL no las tiene) y alguna serie
     * quitada, o si no se han podido leer (para poder reintentar). [cuantas] null mientras se leen.
     */
    fun verQuitadas(traktVinculada: Boolean, cuantas: Int?, error: Boolean): Boolean =
        traktVinculada && (error || (cuantas ?: 0) > 0)

    /** La fila «Sin subir» de Cuenta: solo si hay algo que el servicio no ha admitido (Trakt o SIMKL). */
    fun verSinSubir(aparcadas: Int): Boolean = aparcadas > 0

    /** La explicación de «Sin subir», sin términos de la cola. */
    fun explicaSinSubir(servicio: String): String = "Cambios que $servicio no ha admitido"
}
