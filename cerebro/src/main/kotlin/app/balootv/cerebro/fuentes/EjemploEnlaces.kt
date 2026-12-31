package app.balootv.cerebro.fuentes

import app.balootv.cerebro.addons.Enlace
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.idioma.IdiomasEnUso
import app.balootv.cerebro.servicio.Servicio
import app.balootv.cerebro.textos.Frases

/**
 * Las dos filas de ejemplo de la vista previa de «Cómo mostrar los enlaces»: datos inventados (ni títulos ni fuentes
 * reales), redactados con la misma regla que la lista de verdad ([ListasFuentes.fila]). [varios]: si hay más de un
 * servicio activo, para «Solo con varios». El audio es el que se busca, el del idioma del contenido.
 * Como en la app de Android TV (`EjemploEnlaces.kt`).
 */
object EjemploEnlaces {

    val FUENTE_1: String get() = Frases.fuentes.ejemploFuente
    val FUENTE_2: String get() = Frases.fuentes.ejemploOtraFuente

    fun filas(vista: VistaEnlaces, varios: Boolean): List<FilaFuente> {
        val idiomas = IdiomasEnUso.actual
        val contenido = idiomas.contenido
        val confirmado = ReglasContenido.de(contenido, idiomas.aplicacion).confirmado
        return listOf(
            ejemplo(
                confirmado, contenido, FUENTE_1, Servicio.TORBOX, Calidad(2160, Hdr.DV, null, Audio.DTS, Tipo.REMUX, 58_400_000_000, false), "DTS 5.1",
                "Pelicula.De.Ejemplo.2026.2160p.UHD.Remux.DV.${dicho(contenido, "HEVC")}.DTS-HD.Ingles.Atmos.mkv",
            ),
            ejemplo(
                confirmado, contenido, FUENTE_2, Servicio.ALLDEBRID, Calidad(1080, Hdr.SDR, null, Audio.AC3, Tipo.WEBDL, 6_200_000_000, false), "AC3 5.1",
                "Pelicula de ejemplo (2026) 1080p WEB-DL ${dicho(contenido, "H264")} AC3 5.1.mkv",
            ),
        ).map { ListasFuentes.fila(it, variosServicios = varios, conResolucion = true, vista = vista) }
    }

    /** El audio en el nombre de un archivo, que no cambia con el idioma de la aplicación. El original no se dice, y en su sitio va el [codec]. */
    internal fun dicho(contenido: IdiomaContenido, codec: String): String = when (contenido) {
        IdiomaContenido.CASTELLANO -> "Castellano"
        IdiomaContenido.LATINO -> "Latino"
        IdiomaContenido.VERSION_ORIGINAL -> codec
    }

    private fun ejemplo(
        idioma: Idioma, contenido: IdiomaContenido, fuente: String, servicio: Servicio, calidad: Calidad, sonido: String, fichero: String,
    ): Puntuado {
        val enlace = Enlace(addon = fuente, filename = fichero, servicio = servicio)
        val candidato = Candidato(
            // El sonido se lee del texto; lo demás sale de la calidad escrita aquí.
            texto = "${dicho(contenido, "")} $sonido".trim(), addon = fuente, enCache = true, bytes = calidad.bytes, infoHash = null, bingeGroup = null,
            enlace = enlace, servicio = servicio,
        )
        return Puntuado(candidato, idioma, calidad, puntos = 0, contenido = contenido)
    }
}
