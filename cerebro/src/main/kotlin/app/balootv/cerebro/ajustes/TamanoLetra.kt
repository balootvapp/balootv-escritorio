package app.balootv.cerebro.ajustes

/**
 * Ajustes › Catálogo › «Tamaño del texto»: la letra de los menús, Ajustes, la ficha y las listas de enlaces. Los
 * carteles tienen la suya, y la descripción también ([TamanoDescripcion]), que nunca va por debajo de esta. Regla de la
 * tele, sin Compose: cada app la aplica a su tipografía.
 */
enum class TamanoLetra(val nombre: String, val factor: Float) {
    NORMAL("Normal", 1f),
    GRANDE("Grande", 1.15f),
    MUY_GRANDE("Muy grande", 1.30f);

    companion object {
        const val TITULO = "Tamaño del texto"
        const val AYUDA = "Tamaño de la letra de los menús, Ajustes, la ficha y las listas de enlaces. Los carteles y la " +
            "descripción tienen su propio ajuste."

        /** Lo guardado; sin guardar (quien actualiza) o si no se entiende, Normal. */
        fun de(guardado: String?): TamanoLetra = entries.firstOrNull { it.name == guardado } ?: NORMAL
    }
}

/**
 * Ajustes › Catálogo › «Tamaño de la descripción»: la letra de la sinopsis en la ficha y, donde hay cabecera, en la de
 * Inicio, Películas y Series. Crece lo mismo que el texto de su tamaño ([factor]).
 */
enum class TamanoDescripcion(val nombre: String, val factor: Float) {
    NORMAL("Normal", 1f),
    GRANDE("Grande", 1.15f),
    MUY_GRANDE("Muy grande", 1.30f);

    companion object {
        const val TITULO = "Tamaño de la descripción"
        const val AYUDA = "Tamaño de la letra de la descripción en la ficha y en la parte superior de Inicio, Películas y Series."

        /** Donde no hay cabecera con descripción (el móvil y la tablet). */
        const val AYUDA_FICHA = "Tamaño de la letra de la descripción en la ficha."

        /** Lo guardado; sin guardar (quien actualiza) o si no se entiende, Normal. */
        fun de(guardado: String?): TamanoDescripcion = entries.firstOrNull { it.name == guardado } ?: NORMAL

        /** Las que se pueden elegir con el texto en [letra]: solo las que no quedan por debajo. */
        fun opciones(letra: TamanoLetra): List<TamanoDescripcion> = entries.filter { it.ordinal >= letra.ordinal }

        /** La explicación [base] y, si el texto quita opciones, por qué faltan. */
        fun ayuda(letra: TamanoLetra, base: String = AYUDA): String =
            if (letra == TamanoLetra.NORMAL) base else "$base Con el texto en ${letra.nombre}, no puede ser menor."

        /** La que se pinta: la [elegida] y, como poco, la que acompaña a «Tamaño del texto». Lo elegido no se toca. */
        fun pintada(elegida: TamanoDescripcion, letra: TamanoLetra): TamanoDescripcion = entries[maxOf(elegida.ordinal, letra.ordinal)]
    }
}

object EscalaLetra {
    /** Lo más que crece la letra entre este ajuste y la escala del sistema. */
    const val TOPE = 1.40f

    /**
     * [sp] con el aumento de [factor]. Hasta [textos] la letra crece entera; desde [titulos], la mitad, que un título
     * ya se lee bien. Entre los dos se reparte, para que ningún tamaño adelante a otro mayor.
     */
    fun escalar(sp: Float, factor: Float, textos: Float = 19f, titulos: Float = 24f): Float {
        if (factor == 1f) return sp
        val parte = 1f - 0.5f * ((sp - textos) / (titulos - textos)).coerceIn(0f, 1f)
        return sp * (1f + (factor - 1f) * parte)
    }

    /** El aumento de [tamano] que cabe con la escala del [sistema]. Normal nunca cambia nada. */
    fun factor(tamano: TamanoLetra, sistema: Float): Float =
        if (tamano == TamanoLetra.NORMAL) 1f else minOf(tamano.factor, TOPE / sistema.coerceAtLeast(1f)).coerceAtLeast(1f)

    /** El de la descripción [pintada], con el mismo tope. */
    fun factor(pintada: TamanoDescripcion, sistema: Float): Float = factor(TamanoLetra.entries[pintada.ordinal], sistema)
}

/** Dónde se abre el panel de un ajuste con varias opciones, pegado a su fila y sin mover la lista (de la tele). */
object Desplegables {
    /**
     * A qué altura va el panel de alto [alto] de la fila que ocupa de [arriba] a [abajo]: debajo si cabe en [pantalla]
     * dejando [margen]; si no, encima; y si no cabe en ninguno de los dos lados, donde haya más sitio, sin salirse.
     */
    fun lugar(arriba: Int, abajo: Int, alto: Int, pantalla: Int, separacion: Int, margen: Int): Int {
        val debajo = abajo + separacion
        val encima = arriba - separacion - alto
        return when {
            debajo + alto <= pantalla - margen -> debajo
            encima >= margen -> encima
            pantalla - abajo >= arriba -> (pantalla - margen - alto).coerceAtLeast(margen)
            else -> margen
        }
    }
}
