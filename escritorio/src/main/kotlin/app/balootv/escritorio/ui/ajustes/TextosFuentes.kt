package app.balootv.escritorio.ui.ajustes

import app.balootv.cerebro.servicio.AutorizacionAllDebrid
import app.balootv.cerebro.addons.FuentesPegadas
import app.balootv.cerebro.addons.PlantillaFuente
import app.balootv.cerebro.addons.ServicioIncluido
import app.balootv.cerebro.servicio.EstadoServicio
import app.balootv.cerebro.servicio.Servicio
import app.balootv.cerebro.servicio.ServiciosEnUso
import app.balootv.cerebro.textos.Frases

/** Los textos del servicio, su clave y las fuentes (Ajustes y bienvenida), los del móvil. */
object TextosFuentes {

    /** Lo más corto que se deja guardar: las claves de todos los servicios son más largas. */
    const val LARGO_MINIMO = 12

    fun ayudaClave(servicio: Servicio): String =
        Frases.fuentes.seGuardaEnPc(servicio.dondeClave) +
            (if (servicio == Servicio.ALLDEBRID) " " + AutorizacionAllDebrid.AL_GUARDAR else "")

    /** Qué son las fuentes, para quien empieza (Ajustes › Fuentes y la bienvenida): la app no trae ninguna. */
    val QUE_SON_FUENTES: String get() = Frases.fuentes.queSon

    /** En la bienvenida, tras [QUE_SON_FUENTES]: el paso se puede saltar y dónde se añaden luego. */
    val FUENTES_LUEGO: String get() = Frases.fuentes.luego

    const val SUGERENCIA_FUENTES = "https://…/manifest.json"

    /** Cómo está la clave del servicio, sin enseñarla nunca. */
    fun clave(hay: Boolean, servicio: Servicio, estado: EstadoServicio?): String = when {
        !hay -> Frases.fuentes.sinClave(ServicioIncluido.NO_HACE_FALTA)
        estado == null -> Frases.fuentes.comprobandoLaClave
        estado == EstadoServicio.Funciona -> Frases.fuentes.claveFunciona(servicio.nombre)
        estado == EstadoServicio.Caducada -> Frases.fuentes.caducada(servicio.nombre, servicio.web)
        estado == EstadoServicio.ClaveMala -> Frases.fuentes.claveMala(servicio.nombre)
        else -> Frases.fuentes.claveSinComprobar
    }

    /** Por qué no se ha guardado una clave nueva tras comprobarla; null si vale. */
    fun rechazo(servicio: Servicio, estado: EstadoServicio): String? = when (estado) {
        EstadoServicio.Funciona -> null
        EstadoServicio.ClaveMala -> Frases.fuentes.claveRechazada(servicio.nombre)
        EstadoServicio.Caducada -> Frases.fuentes.sinSuscripcion(servicio.nombre)
        EstadoServicio.SinConexion -> Frases.fuentes.claveSinComprobarMiraLaConexion
    }

    /** «Sin fuentes…», «1 fuente», «3 fuentes». */
    fun resumen(cuantas: Int): String = Frases.fuentes.cuantas(cuantas)

    /** El estado de un servicio en Ajustes › Servicios, en una palabra o dos (nunca la clave). */
    fun estado(activo: Boolean, estado: EstadoServicio?): String = when {
        !activo -> Frases.fuentes.estadoSinClave
        estado == null -> Frases.fuentes.estadoComprobando
        estado == EstadoServicio.Funciona -> Frases.fuentes.estadoFuncionando
        estado == EstadoServicio.Caducada -> Frases.fuentes.estadoCaducada
        estado == EstadoServicio.ClaveMala -> Frases.fuentes.estadoClaveMala
        else -> Frases.fuentes.estadoSinConexion
    }

    /** Qué hacer con un servicio que no va; null si va (o si aún no se sabe). */
    fun ayudaEstado(servicio: Servicio, estado: EstadoServicio?): String? = when (estado) {
        EstadoServicio.Caducada -> Frases.fuentes.ayudaCaducada(servicio.web)
        EstadoServicio.ClaveMala -> Frases.fuentes.ayudaClaveMala(servicio.nombre)
        EstadoServicio.Funciona -> AutorizacionAllDebrid.RECORDATORIO.takeIf { servicio == Servicio.ALLDEBRID }
        else -> null
    }

    /** «Sin servicio…», «TorBox», «TorBox, luego Premiumize», «TorBox, luego Premiumize y luego Real-Debrid» (y así con cuatro). */
    fun resumenServicios(servicios: ServiciosEnUso): String = Frases.fuentes.orden(servicios.orden.map { it.nombre })

    val AYUDA_ORDEN: String get() = Frases.fuentes.ayudaOrden

    /**
     * Las de [plantillas] que valen con [servicios]: las direcciones que no llevan clave o valen para alguno activo. Lo
     * que no es una dirección no se usa.
     */
    fun enUso(plantillas: List<String>, servicios: ServiciosEnUso): Int =
        plantillas.count { PlantillaFuente.pareceDireccion(it) && vale(it, servicios) }

    private fun vale(p: String, servicios: ServiciosEnUso) =
        PlantillaFuente.pide(p) == null || servicios.orden.any { PlantillaFuente.valePara(p, it) }

    /**
     * Cuántas fuentes se usan con [servicios]; las que piden un servicio que no está y no se saben adaptar a ninguno
     * de los puestos se cuentan aparte. Sin ningún servicio, se cuentan todas. Las líneas que no son una dirección no
     * cuentan: no se usan (lo dice [avisos]).
     */
    fun resumen(guardadas: List<String>, servicios: ServiciosEnUso): String {
        val plantillas = guardadas.filter { PlantillaFuente.pareceDireccion(it) }
        if (!servicios.vinculado) return resumen(plantillas.size)
        val usadas = enUso(plantillas, servicios)
        val otras = plantillas.size - usadas
        return when {
            otras == 0 -> resumen(usadas)
            usadas == 0 -> Frases.fuentes.ningunaVale(otras)
            else -> "${resumen(usadas)} · ${Frases.fuentes.deOtroSinUsar(otras)}"
        }
    }

    /**
     * Lo que conviene saber de un texto pegado antes de guardarlo: las líneas de las que no sale ninguna dirección (por su
     * número) y las que piden un servicio que no está puesto y no se saben adaptar a los que sí.
     */
    fun avisos(texto: String, servicios: ServiciosEnUso): List<String> = buildList {
        val malas = FuentesPegadas.lineasSinDireccion(texto)
        when (malas.size) {
            0 -> Unit
            1 -> add(Frases.fuentes.lineaMala(malas.single()))
            else -> add(Frases.fuentes.lineasMalas(malas))
        }
        val sinUsar = FuentesPegadas.direcciones(texto).filter { !vale(it, servicios) }.mapNotNull { PlantillaFuente.pide(it) }.toSet()
        sinUsar.sortedBy { it.ordinal }.forEach { s ->
            add(
                if (servicios.vinculado) Frases.fuentes.paraOtroServicio(s.marcador, s.nombre)
                else Frases.fuentes.faltaLaClaveDe(s.marcador, s.nombre),
            )
        }
    }
}
