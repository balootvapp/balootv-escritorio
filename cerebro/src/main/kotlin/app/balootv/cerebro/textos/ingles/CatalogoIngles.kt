package app.balootv.cerebro.textos.ingles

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
import app.balootv.cerebro.textos.FrasesDescargas
import app.balootv.cerebro.textos.FrasesErrores
import app.balootv.cerebro.textos.FrasesFicha
import app.balootv.cerebro.textos.FrasesFormatos
import app.balootv.cerebro.textos.FrasesFuentes
import app.balootv.cerebro.textos.FrasesGeneros
import app.balootv.cerebro.textos.FrasesHistorial
import app.balootv.cerebro.textos.FrasesInicio
import app.balootv.cerebro.textos.FrasesLegales
import app.balootv.cerebro.textos.FrasesMiLista
import app.balootv.cerebro.textos.FrasesNavegacion
import app.balootv.cerebro.textos.FrasesNovedades
import app.balootv.cerebro.textos.FrasesPistas
import app.balootv.cerebro.textos.FrasesReproductor
import app.balootv.cerebro.textos.FrasesTamanos
import app.balootv.cerebro.textos.FrasesVentana

/** Los textos en inglés, el de Estados Unidos (`docs/voz.md` de Android TV). Cambia la castellana entera, porque lo que falte sale en castellano. */
open class CatalogoIngles : Catalogo() {
    override val idioma: IdiomaAplicacion get() = IdiomaAplicacion.INGLES

    override val tamanos: FrasesTamanos = FrasesTamanosIngles()
    override val formatos: FrasesFormatos = FrasesFormatosIngles()
    override val ficha: FrasesFicha = FrasesFichaIngles()
    override val generos: FrasesGeneros = FrasesGenerosIngles()
    override val inicio: FrasesInicio = FrasesInicioIngles()
    override val catalogo: FrasesCatalogo = FrasesCatalogoIngles()
    override val navegacion: FrasesNavegacion = FrasesNavegacionIngles()
    override val buscar: FrasesBuscar = FrasesBuscarIngles()
    override val miLista: FrasesMiLista = FrasesMiListaIngles()
    override val historial: FrasesHistorial = FrasesHistorialIngles()
    override val acciones: FrasesAcciones = FrasesAccionesIngles()
    override val fuentes: FrasesFuentes = FrasesFuentesIngles()
    override val pistas: FrasesPistas = FrasesPistasIngles()
    override val errores: FrasesErrores = FrasesErroresIngles()
    override val reproductor: FrasesReproductor = FrasesReproductorIngles()
    override val carteles: FrasesCarteles = FrasesCartelesIngles()
    override val ajustes: FrasesAjustes = FrasesAjustesIngles()
    override val cuentas: FrasesCuentas = FrasesCuentasIngles()
    override val legales: FrasesLegales = FrasesLegalesIngles()
    override val bienvenida: FrasesBienvenida = FrasesBienvenidaIngles()
    override val descargas: FrasesDescargas = FrasesDescargasIngles()
    override val almacenamiento: FrasesAlmacenamiento = FrasesAlmacenamientoIngles()
    override val actualizador: FrasesActualizador = FrasesActualizadorIngles()
    override val novedades: FrasesNovedades = FrasesNovedadesIngles()
    override val ventana: FrasesVentana = FrasesVentanaIngles()
    override val contenidoCastellano: FrasesContenido = FrasesContenidoCastellanoIngles()
    override val contenidoLatino: FrasesContenido = FrasesContenidoLatinoIngles()
    override val contenidoEspanol: FrasesContenido = FrasesContenidoEspanolIngles()
    override val contenidoOriginal: FrasesContenido = FrasesContenidoOriginalIngles()
}
