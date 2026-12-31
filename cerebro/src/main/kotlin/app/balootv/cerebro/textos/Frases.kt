package app.balootv.cerebro.textos

import app.balootv.cerebro.idioma.IdiomaAplicacion
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.textos.ingles.CatalogoIngles
import app.balootv.cerebro.textos.latino.CatalogoLatino
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * La puerta a los textos que se ven, `Frases.zona.frase`. Los piden igual las pantallas, el motor, los `enum` y los avisos.
 *
 * El catálogo [enUso] es un flujo y no estado de Compose, que aquí no lo hay. Cada app lo envuelve en su raíz para que lo pintado
 * cambie al momento.
 *
 * Cómo se escribe una zona:
 * - La clase es `open` y sus miembros también. Otro idioma hereda y cambia solo lo suyo.
 * - Un texto fijo es `open val … : String get() = "…"`. Así no se carga nada al arrancar.
 * - Con datos, plurales o fechas es una función que devuelve la frase entera. Fuera del catálogo no se unen trozos que otro idioma
 *   ordenaría de otra forma.
 * - El texto de un `enum` es una función con un `when` que lo cubre entero, y el `enum` lo pide cada vez, sin guardárselo.
 * - Lo que se guarda y se enseña después va en [Escrito] o como dato.
 */
object Frases {
    private val castellano = Catalogo()

    /** Solo se crean si se usan. */
    private val latino: Catalogo by lazy { CatalogoLatino() }
    private val ingles: Catalogo by lazy { CatalogoIngles() }

    private val puesto = MutableStateFlow(castellano)
    val enUso: StateFlow<Catalogo> = puesto.asStateFlow()

    /** El que se usa en este hilo mientras se guarda una frase en los demás idiomas ([Escrito.guardar]). */
    private val prestado = ThreadLocal<Catalogo?>()

    private val ahora: Catalogo get() = prestado.get() ?: puesto.value

    /** El idioma de la aplicación en uso. */
    val idioma: IdiomaAplicacion get() = ahora.idioma

    val tamanos: FrasesTamanos get() = ahora.tamanos
    val formatos: FrasesFormatos get() = ahora.formatos
    val ficha: FrasesFicha get() = ahora.ficha
    val generos: FrasesGeneros get() = ahora.generos
    val inicio: FrasesInicio get() = ahora.inicio
    val catalogo: FrasesCatalogo get() = ahora.catalogo
    val navegacion: FrasesNavegacion get() = ahora.navegacion
    val buscar: FrasesBuscar get() = ahora.buscar
    val miLista: FrasesMiLista get() = ahora.miLista
    val historial: FrasesHistorial get() = ahora.historial
    val acciones: FrasesAcciones get() = ahora.acciones
    val fuentes: FrasesFuentes get() = ahora.fuentes
    val pistas: FrasesPistas get() = ahora.pistas
    val errores: FrasesErrores get() = ahora.errores
    val reproductor: FrasesReproductor get() = ahora.reproductor
    val carteles: FrasesCarteles get() = ahora.carteles
    val ajustes: FrasesAjustes get() = ahora.ajustes
    val cuentas: FrasesCuentas get() = ahora.cuentas
    val legales: FrasesLegales get() = ahora.legales
    val bienvenida: FrasesBienvenida get() = ahora.bienvenida
    val descargas: FrasesDescargas get() = ahora.descargas
    val almacenamiento: FrasesAlmacenamiento get() = ahora.almacenamiento
    val actualizador: FrasesActualizador get() = ahora.actualizador
    val novedades: FrasesNovedades get() = ahora.novedades
    val ventana: FrasesVentana get() = ahora.ventana

    /** Las de ver el contenido en [contenido]. [rodadaEnEspanol] solo cambia algo buscando latino. */
    fun contenido(contenido: IdiomaContenido, rodadaEnEspanol: Boolean = false): FrasesContenido = when (contenido) {
        IdiomaContenido.CASTELLANO -> ahora.contenidoCastellano
        IdiomaContenido.LATINO -> if (rodadaEnEspanol) ahora.contenidoEspanol else ahora.contenidoLatino
        IdiomaContenido.VERSION_ORIGINAL -> ahora.contenidoOriginal
    }

    fun fijar(idioma: IdiomaAplicacion) {
        puesto.value = de(idioma)
    }

    /** Lo que dice [frase] en [idioma], sin cambiar el que está en uso. */
    internal fun en(idioma: IdiomaAplicacion, frase: () -> String): String {
        val antes = prestado.get()
        prestado.set(de(idioma))
        return try {
            frase()
        } finally {
            if (antes == null) prestado.remove() else prestado.set(antes)
        }
    }

    private fun de(idioma: IdiomaAplicacion): Catalogo = when (idioma) {
        IdiomaAplicacion.CASTELLANO -> castellano
        IdiomaAplicacion.LATINO -> latino
        IdiomaAplicacion.INGLES -> ingles
    }
}
