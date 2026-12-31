package app.balootv.cerebro.textos

import app.balootv.cerebro.idioma.IdiomaAplicacion

/** Todos los textos que se ven en un idioma, por zonas. Este es el castellano. Se usa por medio de [Frases]. */
open class Catalogo {
    open val idioma: IdiomaAplicacion get() = IdiomaAplicacion.CASTELLANO

    open val tamanos: FrasesTamanos = FrasesTamanos()
    open val formatos: FrasesFormatos = FrasesFormatos()
    open val ficha: FrasesFicha = FrasesFicha()
    open val generos: FrasesGeneros = FrasesGeneros()
    open val inicio: FrasesInicio = FrasesInicio()
    open val catalogo: FrasesCatalogo = FrasesCatalogo()
    open val navegacion: FrasesNavegacion = FrasesNavegacion()
    open val buscar: FrasesBuscar = FrasesBuscar()
    open val miLista: FrasesMiLista = FrasesMiLista()
    open val historial: FrasesHistorial = FrasesHistorial()
    open val acciones: FrasesAcciones = FrasesAcciones()
    open val fuentes: FrasesFuentes = FrasesFuentes()
    open val pistas: FrasesPistas = FrasesPistas()
    open val errores: FrasesErrores = FrasesErrores()
    open val reproductor: FrasesReproductor = FrasesReproductor()
    open val carteles: FrasesCarteles = FrasesCarteles()
    open val ajustes: FrasesAjustes = FrasesAjustes()
    open val cuentas: FrasesCuentas = FrasesCuentas()
    open val legales: FrasesLegales = FrasesLegales()
    open val bienvenida: FrasesBienvenida = FrasesBienvenida()
    open val descargas: FrasesDescargas = FrasesDescargas()
    open val almacenamiento: FrasesAlmacenamiento = FrasesAlmacenamiento()
    open val actualizador: FrasesActualizador = FrasesActualizador()
    open val novedades: FrasesNovedades = FrasesNovedades()
    open val ventana: FrasesVentana = FrasesVentana()

    // Lo que depende además de cómo se quiere ver el contenido.
    open val contenidoCastellano: FrasesContenido = FrasesContenido()
    open val contenidoLatino: FrasesContenido = FrasesContenidoLatino()
    open val contenidoEspanol: FrasesContenido = FrasesContenidoEspanol()
    open val contenidoOriginal: FrasesContenido = FrasesContenidoOriginal()
}
