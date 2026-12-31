package app.balootv.cerebro.carteles

import app.balootv.cerebro.textos.Frases

/* Como en la app de Android TV, sin su tarjeta ni su pantalla: cada app pinta la suya. */

/** Un cartel del Inicio de ejemplo, con el estado fijo que le toca ([caso]). */
data class CartelDeFila(val titulo: TituloDeEjemplo, val caso: EjemploCartel)

data class FilaDeMuestra(val clave: String, val titulo: String, val carteles: List<CartelDeFila>)

/** Una tarjeta de «Seguir viendo» del Inicio de ejemplo. [progreso]: de 0 a 1. [siguiente]: es el episodio que toca, sin empezar. */
data class SeguirDeMuestra(val titulo: TituloDeEjemplo, val detalle: String, val progreso: Float, val siguiente: Boolean = false)

/**
 * El Inicio de ejemplo de Ajustes › Catálogo › Carteles: «Seguir viendo» y tres filas, siempre con los mismos títulos
 * reales ([TitulosDeMuestra]) y en el mismo estado, para ver cómo quedan los carteles sin salir de Ajustes. No lee Mi
 * lista, lo visto ni el progreso de nadie.
 */
data class InicioDeMuestra(val seguir: List<SeguirDeMuestra>, val filas: List<FilaDeMuestra>) {
    val vacio: Boolean get() = seguir.isEmpty() && filas.isEmpty()

    companion object {
        /** Cuántas filas de carteles lleva con todos los títulos. */
        const val FILAS = 3

        /** Qué lleva cada uno para que cada opción se note: uno en Mi lista, una novedad y uno por salir. Los premiados, su premio. */
        private val CASOS: Map<TituloDeMuestra, EjemploCartel> = mapOf(
            TitulosDeMuestra.PARA_TI[2] to EjemploCartel.EN_MI_LISTA,
            TitulosDeMuestra.MAS_VISTO[1] to EjemploCartel.NOVEDAD,
            TitulosDeMuestra.MAS_VISTO[4] to EjemploCartel.POR_SALIR,
        )

        fun casoDe(t: TituloDeMuestra): EjemploCartel = CASOS[t] ?: if (t.premio != null) EjemploCartel.PREMIO else EjemploCartel.SIN_EMPEZAR

        /** Reparte los [titulos] que han llegado. Una fila sin títulos no sale, y a la que le falta alguno, sale más corta. */
        fun de(titulos: List<TituloDeEjemplo>): InicioDeMuestra {
            val porId = titulos.associateBy { it.item.id }
            fun fila(clave: String, nombre: String, lista: List<TituloDeMuestra>) =
                FilaDeMuestra(clave, nombre, lista.mapNotNull { t -> porId[t.id]?.let { CartelDeFila(it, casoDe(t)) } }).takeIf { it.carteles.isNotEmpty() }
            return InicioDeMuestra(
                TitulosDeMuestra.SEGUIR.mapIndexedNotNull { i, t -> porId[t.id]?.let { tarjeta(i, it) } },
                listOfNotNull(
                    fila("para-ti", TextosVistaPrevia.PARA_TI, TitulosDeMuestra.PARA_TI),
                    fila("mas-visto", TextosVistaPrevia.MAS_VISTO, TitulosDeMuestra.MAS_VISTO),
                    fila("imprescindibles", TextosVistaPrevia.IMPRESCINDIBLES, TitulosDeMuestra.IMPRESCINDIBLES),
                ),
            )
        }

        /** La primera, una película al 40 %; la segunda, una serie por el «T2 · E4»; la tercera, un episodio siguiente. */
        private fun tarjeta(puesto: Int, t: TituloDeEjemplo): SeguirDeMuestra = when (puesto) {
            0 -> SeguirDeMuestra(t, Frases.formatos.duracion(93), 0.4f)
            1 -> SeguirDeMuestra(t, "${Frases.formatos.codigoEpisodio(2, 4)} · ${Frases.formatos.duracion(12)}", 0.65f)
            else -> SeguirDeMuestra(t, Frases.formatos.codigoEpisodio(1, 6), 0f, siguiente = true)
        }
    }
}

/** Los textos de la vista previa de los carteles. */
object TextosVistaPrevia {
    val BOTON: String get() = Frases.carteles.verEnPantalla
    val TITULO: String get() = Frases.carteles.vistaPrevia
    val SIN_CONEXION: String get() = Frases.carteles.vistaSinConexion
    val SIN_CONEXION_INICIO: String get() = Frases.carteles.vistaSinConexionInicio
    val SEGUIR: String get() = Frases.carteles.seguirViendo
    val PARA_TI: String get() = Frases.carteles.paraTi
    val MAS_VISTO: String get() = Frases.carteles.masVisto
    val IMPRESCINDIBLES: String get() = Frases.inicio.imprescindibles
}
