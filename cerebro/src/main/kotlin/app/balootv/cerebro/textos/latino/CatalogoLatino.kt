package app.balootv.cerebro.textos.latino

import app.balootv.cerebro.idioma.IdiomaAplicacion
import app.balootv.cerebro.textos.Catalogo
import app.balootv.cerebro.textos.FrasesAcciones
import app.balootv.cerebro.textos.FrasesActualizador
import app.balootv.cerebro.textos.FrasesAjustes
import app.balootv.cerebro.textos.FrasesAlmacenamiento
import app.balootv.cerebro.textos.FrasesBienvenida
import app.balootv.cerebro.textos.FrasesBuscar
import app.balootv.cerebro.textos.FrasesCarteles
import app.balootv.cerebro.textos.FrasesCatalogo
import app.balootv.cerebro.textos.FrasesContenido
import app.balootv.cerebro.textos.FrasesCuentas
import app.balootv.cerebro.textos.FrasesErrores
import app.balootv.cerebro.textos.FrasesFicha
import app.balootv.cerebro.textos.FrasesFormatos
import app.balootv.cerebro.textos.FrasesFuentes
import app.balootv.cerebro.textos.FrasesGeneros
import app.balootv.cerebro.textos.FrasesHistorial
import app.balootv.cerebro.textos.FrasesInicio
import app.balootv.cerebro.textos.FrasesLegales
import app.balootv.cerebro.textos.FrasesMiLista
import app.balootv.cerebro.textos.FrasesNovedades
import app.balootv.cerebro.textos.FrasesPistas
import app.balootv.cerebro.textos.FrasesReproductor
import app.balootv.cerebro.textos.FrasesVentana

/**
 * Los textos en español latino, neutros y de ningún país (`docs/voz.md` de Android TV). Cada zona hereda de la castellana y cambia
 * solo lo que allí se dice distinto; la que no tiene nada distinto se queda con la castellana.
 */
open class CatalogoLatino : Catalogo() {
    override val idioma: IdiomaAplicacion get() = IdiomaAplicacion.LATINO

    override val formatos: FrasesFormatos = FrasesFormatosLatino()
    override val ficha: FrasesFicha = FrasesFichaLatino()
    override val generos: FrasesGeneros = FrasesGenerosLatino()
    override val inicio: FrasesInicio = FrasesInicioLatino()
    override val catalogo: FrasesCatalogo = FrasesCatalogoLatino()
    override val buscar: FrasesBuscar = FrasesBuscarLatino()
    override val miLista: FrasesMiLista = FrasesMiListaLatino()
    override val historial: FrasesHistorial = FrasesHistorialLatino()
    override val acciones: FrasesAcciones = FrasesAccionesLatino()
    override val fuentes: FrasesFuentes = FrasesFuentesLatino()
    override val pistas: FrasesPistas = FrasesPistasLatino()
    override val errores: FrasesErrores = FrasesErroresLatino()
    override val reproductor: FrasesReproductor = FrasesReproductorLatino()
    override val carteles: FrasesCarteles = FrasesCartelesLatino()
    override val ajustes: FrasesAjustes = FrasesAjustesLatino()
    override val cuentas: FrasesCuentas = FrasesCuentasLatino()
    override val legales: FrasesLegales = FrasesLegalesLatino()
    override val bienvenida: FrasesBienvenida = FrasesBienvenidaLatino()
    override val almacenamiento: FrasesAlmacenamiento = FrasesAlmacenamientoLatino()
    override val actualizador: FrasesActualizador = FrasesActualizadorLatino()
    override val novedades: FrasesNovedades = FrasesNovedadesLatino()
    override val ventana: FrasesVentana = FrasesVentanaLatino()
    override val contenidoCastellano: FrasesContenido = FrasesContenidoCastellanoLatino()
    override val contenidoLatino: FrasesContenido = FrasesContenidoLatinoLatino()
    override val contenidoEspanol: FrasesContenido = FrasesContenidoEspanolLatino()
    override val contenidoOriginal: FrasesContenido = FrasesContenidoOriginalLatino()
}
