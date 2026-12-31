package app.balootv.escritorio.carteles

import app.balootv.escritorio.Aplicacion
import coil3.ComponentRegistry
import coil3.network.okhttp.OkHttpNetworkFetcherFactory

/**
 * Lo que sabe hacer el cargador de imágenes del programa: bajar por la conexión de siempre y componer un cartel con
 * estilo en una sola imagen ([CartelCompuesto]). Las fichas de los carteles se leen del disco la primera vez que se usan.
 */
fun ComponentRegistry.Builder.deBalooTV(app: Aplicacion) {
    add(OkHttpNetworkFetcherFactory(callFactory = { app.http }))
    add(CartelCompuesto.Clave())
    add(CartelCompuesto.Factoria { app.datosCarteles.fichas })
}
