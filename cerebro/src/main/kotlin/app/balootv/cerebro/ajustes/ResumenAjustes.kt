package app.balootv.cerebro.ajustes

import app.balootv.cerebro.addons.PlantillaFuente
import app.balootv.cerebro.addons.ServicioIncluido
import app.balootv.cerebro.catalogo.ConfigCatalogo
import app.balootv.cerebro.idioma.RegionEnUso
import app.balootv.cerebro.catalogo.OpcionesCatalogo
import app.balootv.cerebro.catalogo.Portada
import app.balootv.cerebro.catalogo.TipoFila
import app.balootv.cerebro.reproduccion.IdiomasDelVideo
import app.balootv.cerebro.servicio.EstadoServicio
import app.balootv.cerebro.servicio.Servicio
import app.balootv.cerebro.servicio.ServiciosEnUso
import app.balootv.cerebro.textos.Frases
import java.time.LocalDate

/**
 * La lista principal de Ajustes, con los mismos nombres y el mismo orden en el móvil, la tablet, Windows y la tele
 * (regla común en `docs/ajustes-comunes.md` de la raíz: no se cambian en una app sola). Descargas y Almacenamiento
 * solo existen en el móvil y la tablet. Configuración avanzada, la penúltima, siempre a la vista.
 * Apariencia se quitó del móvil: todas las apps son solo oscuras.
 */
enum class SeccionAjustes {
    CUENTA,
    SERVICIOS,
    FUENTES,
    IDIOMA,
    DESCARGAS,
    ALMACENAMIENTO,
    CATALOGO,
    CONFIGURACION_AVANZADA,
    ACERCA_DE,
    ;

    val titulo: String get() = Frases.ajustes.seccion(this)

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
        cuenta == null -> Frases.ajustes.sinCuenta
        cuenta.caducada -> Frases.ajustes.vuelveAVincular(cuenta.servicio)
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
            2 -> Frases.ajustes.ordenServicios(orden[0].nombre, orden[1].nombre, 0)
            else -> Frases.ajustes.ordenServicios(orden[0].nombre, orden[1].nombre, orden.size - 2)
        }
        return if (orden.all { estados[it] == EstadoServicio.Funciona }) "$nombres · ${Frases.ajustes.funcionando}" else nombres
    }

    private fun estadoCorto(e: EstadoServicio): String = when (e) {
        EstadoServicio.Funciona -> Frases.ajustes.funcionando
        EstadoServicio.Caducada -> Frases.ajustes.suscripcionCaducada
        EstadoServicio.ClaveMala -> Frases.ajustes.claveNoValida
        EstadoServicio.SinConexion -> Frases.ajustes.sinConexion
    }

    /**
     * «3 fuentes», «1 fuente», «Sin fuentes»; las que piden un servicio que no está se cuentan aparte («3 fuentes · 1
     * sin usar»). Sin ningún servicio se cuentan todas. Lo que no es una dirección no cuenta: no se usa.
     */
    fun fuentes(guardadas: List<String>, servicios: ServiciosEnUso): String {
        val plantillas = guardadas.filter { PlantillaFuente.pareceDireccion(it) }
        if (plantillas.isEmpty()) return Frases.ajustes.sinFuentes
        val usadas = if (!servicios.vinculado) plantillas.size else plantillas.count { p ->
            PlantillaFuente.pide(p) == null || servicios.orden.any { PlantillaFuente.valePara(p, it) }
        }
        val otras = plantillas.size - usadas
        return when {
            otras == 0 -> cuantas(usadas)
            usadas == 0 -> Frases.ajustes.ningunaVale
            else -> Frases.ajustes.fuentesSinUsar(usadas, otras)
        }
    }

    private fun cuantas(n: Int) = Frases.ajustes.fuentes(n)

    /** «1080p · solo con wifi», «La mejor · también con datos». */
    fun descargas(mejor: Boolean, soloWifi: Boolean): String =
        Frases.ajustes.resumenDescargas(mejor, soloWifi)

    /** «8 filas en Películas · 6 en Series»: las que aparecen hoy con lo elegido en Ajustes › Catálogo. */
    fun catalogo(opciones: OpcionesCatalogo, hoy: LocalDate): String {
        val p = ConfigCatalogo.filas(Portada.PELICULAS, hoy, opciones, RegionEnUso.actual).size
        val s = ConfigCatalogo.filas(Portada.SERIES, hoy, opciones, RegionEnUso.actual).size
        return Frases.ajustes.filasPorPestana(p, s)
    }

    /** «Español (España)» si los dos son el mismo, o «Inglés · contenido en versión original». */
    fun idioma(idiomas: IdiomasDelVideo): String = Frases.ajustes.resumenIdioma(idiomas.aplicacion, idiomas.contenido)

    fun acercaDe(version: String): String = Frases.ajustes.version(version)

    /**
     * «1 fuente de subtítulos»; con algo cambiado respecto a lo de fábrica, cuántos cambios («· 1 cambio», «· 3
     * cambios»), no cuáles: junto al título no caben. Los mismos textos que Android TV (`ResumenAjustes`).
     * Sin fuentes guardadas cuenta la de serie, que vuelve sola.
     */
    fun avanzada(v: ConfiguracionAvanzada.Valores): String =
        Frases.ajustes.resumenAvanzada(v.fuentesSubtitulos.coerceAtLeast(1), v.cambios.size)

    /**
     * La fila «Quitadas de Seguir viendo» de Cuenta: solo con Trakt vinculada (SIMKL no las tiene) y alguna serie
     * quitada, o si no se han podido leer (para poder reintentar). [cuantas] null mientras se leen.
     */
    fun verQuitadas(traktVinculada: Boolean, cuantas: Int?, error: Boolean): Boolean =
        traktVinculada && (error || (cuantas ?: 0) > 0)

    /** La fila «Sin subir» de Cuenta: solo si hay algo que el servicio no ha admitido (Trakt o SIMKL). */
    fun verSinSubir(aparcadas: Int): Boolean = aparcadas > 0

    /** La explicación de «Sin subir», sin términos de la cola. */
    fun explicaSinSubir(servicio: String): String = Frases.cuentas.cambiosNoAdmitidos(servicio)
}
