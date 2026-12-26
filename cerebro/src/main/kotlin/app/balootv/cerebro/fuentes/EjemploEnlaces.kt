package app.balootv.cerebro.fuentes

import app.balootv.cerebro.addons.Enlace
import app.balootv.cerebro.servicio.Servicio

/**
 * Las dos filas de ejemplo de la vista previa de «Cómo mostrar los enlaces»: datos inventados (ni títulos ni fuentes
 * reales), redactados con la misma regla que la lista de verdad ([ListasFuentes.fila]). [varios]: si hay más de un
 * servicio activo, para «Solo con varios».
 * Como en la app de Android TV (`EjemploEnlaces.kt`).
 */
object EjemploEnlaces {

    const val FUENTE_1 = "Mi fuente"
    const val FUENTE_2 = "Otra fuente"

    fun filas(vista: VistaEnlaces, varios: Boolean): List<FilaFuente> = listOf(
        ejemplo(
            FUENTE_1, Servicio.TORBOX, Calidad(2160, Hdr.DV, null, Audio.DTS, Tipo.REMUX, 58_400_000_000, false), "Castellano DTS 5.1",
            "Pelicula.De.Ejemplo.2026.2160p.UHD.Remux.DV.Castellano.DTS-HD.Ingles.Atmos.mkv",
        ),
        ejemplo(
            FUENTE_2, Servicio.ALLDEBRID, Calidad(1080, Hdr.SDR, null, Audio.AC3, Tipo.WEBDL, 6_200_000_000, false), "Castellano AC3 5.1",
            "Pelicula de ejemplo (2026) 1080p WEB-DL Castellano AC3 5.1.mkv",
        ),
    ).map { ListasFuentes.fila(it, variosServicios = varios, conResolucion = true, vista = vista) }

    private fun ejemplo(fuente: String, servicio: Servicio, calidad: Calidad, sonido: String, fichero: String): Puntuado {
        val enlace = Enlace(addon = fuente, filename = fichero, servicio = servicio)
        val candidato = Candidato(
            // El sonido se lee del texto; lo demás sale de la calidad escrita aquí.
            texto = sonido, addon = fuente, enCache = true, bytes = calidad.bytes, infoHash = null, bingeGroup = null,
            enlace = enlace, servicio = servicio,
        )
        return Puntuado(candidato, Idioma.CASTELLANO_SEGURO, calidad, puntos = 0, linea = "")
    }
}
