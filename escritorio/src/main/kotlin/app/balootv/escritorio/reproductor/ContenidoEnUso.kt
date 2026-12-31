package app.balootv.escritorio.reproductor

import app.balootv.cerebro.idioma.IdiomaAplicacion
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.idioma.IdiomasEnUso
import app.balootv.cerebro.reproduccion.IdiomasDelVideo

/** El idioma en que se busca lo que se ve, para todo lo que lo pide (el motor, la memoria de los enlaces y los textos). Se elige en Ajustes › Idioma. */
val CONTENIDO: IdiomaContenido get() = IdiomasEnUso.actual.contenido

/** El idioma en que está escrita la aplicación. En versión original, los subtítulos que se buscan son los suyos. */
val APLICACION: IdiomaAplicacion get() = IdiomasEnUso.actual.aplicacion

/** Los dos juntos, para lo que se abre ahora. El reproductor los fija al abrir y no los vuelve a mirar hasta el siguiente vídeo. */
fun idiomasEnUso(): IdiomasDelVideo = IdiomasEnUso.actual
