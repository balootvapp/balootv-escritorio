package app.balootv.cerebro.carteles

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/* Como en la app de Android TV. */

/** Un diseño guardado con su nombre: todo lo de la pantalla Carteles, sin el tamaño (es del aparato) ni lo apuntado de los estilos que no lleva puestos. */
data class DisenoCartel(val id: String, val nombre: String, val opciones: OpcionesCarteles)

/**
 * Ajustes › Catálogo › Carteles entero: lo que se ve ahora ([actual]) y «Tus diseños». [activo]: el id del diseño puesto,
 * aunque después se le haya cambiado algo. [sueltas]: lo que había sin guardar al pasar a un diseño.
 */
data class CartelesGuardados(
    val actual: OpcionesCarteles = OpcionesCarteles.DE_FABRICA,
    val disenos: List<DisenoCartel> = emptyList(),
    val activo: String? = null,
    val sueltas: OpcionesCarteles? = null,
) {
    val puesto: DisenoCartel? get() = disenos.firstOrNull { it.id == activo }

    /** Si el diseño puesto ya no es como se guardó. */
    val conCambios: Boolean get() = puesto.let { it != null && it.opciones != actual.comoDiseno }

    val lleno: Boolean get() = disenos.size >= MAXIMO

    /** Lo que se lee en la fila «Tus diseños». */
    val resumen: String
        get() = puesto?.let { it.nombre + if (conCambios) ", con cambios" else "" } ?: when (disenos.size) {
            0 -> "Ninguno"
            1 -> "1 guardado"
            else -> "${disenos.size} guardados"
        }

    /** Por qué no se puede «Guardar como nuevo», o null si se puede. */
    val nuevoApagado: String? get() = if (lleno) "Máximo $MAXIMO" else if (puesto != null && !conCambios) "Ya guardado" else null

    /** Pasa a otro estilo: se deja el diseño que hubiera puesto. Elegir el estilo que ya está no cambia nada. */
    fun conEstilo(e: EstiloCartel): CartelesGuardados =
        if (e == actual.estilo) this else copy(actual = actual.con(e).copy(memoria = recordado - e), activo = null)

    /** Pone el diseño [id]. Si ya lo estaba y tenía cambios, los deshace (y quedan en «Sin guardar»). */
    fun usar(id: String): CartelesGuardados {
        val d = disenos.firstOrNull { it.id == id } ?: return this
        val memoria = if (id == activo) actual.memoria else recordado
        return copy(actual = d.opciones.copy(memoria = memoria, tamano = actual.tamano), activo = id, sueltas = porGuardar() ?: sueltas)
    }

    /** Vuelve a lo que había sin guardar. */
    fun usarSueltas(): CartelesGuardados = sueltas?.let { copy(actual = it.copy(memoria = recordado - it.estilo, tamano = actual.tamano), activo = null, sueltas = porGuardar()) } ?: this

    /** Guarda lo que se ve como un diseño más y lo deja puesto; no hace nada si no queda sitio o ya está guardado. */
    fun guardarNuevo(): CartelesGuardados {
        if (nuevoApagado != null) return this
        val id = "d" + ((disenos.mapNotNull { it.id.drop(1).toIntOrNull() }.maxOrNull() ?: 0) + 1)
        val n = generateSequence(1) { it + 1 }.first { n -> disenos.none { it.nombre == "$NOMBRE $n" } }
        return copy(
            actual = alDia,
            disenos = disenos + DisenoCartel(id, "$NOMBRE $n", actual.comoDiseno),
            activo = id,
            sueltas = sueltas?.takeIf { it != actual.comoDiseno },
        )
    }

    /** El diseño puesto pasa a ser como lo que se ve ahora. */
    fun guardarCambios(): CartelesGuardados = cambiarPuesto { it.copy(opciones = actual.comoDiseno) }.copy(actual = alDia)

    /** Cambia el nombre del diseño puesto. En blanco se queda como estaba. */
    fun renombrar(escrito: String): CartelesGuardados {
        val nombre = limpiar(escrito)
        return if (nombre.isEmpty()) this else cambiarPuesto { it.copy(nombre = nombre) }
    }

    /** Quita el diseño puesto; los carteles se quedan como están. */
    fun borrar(): CartelesGuardados = copy(disenos = disenos.filter { it.id != activo }, activo = null)

    /** «Restablecer»: los carteles por defecto. Los diseños guardados se quedan. */
    fun restablecer(): CartelesGuardados = CartelesGuardados(disenos = disenos)

    private fun cambiarPuesto(cambio: (DisenoCartel) -> DisenoCartel) =
        copy(disenos = disenos.map { if (it.id == activo) cambio(it) else it })

    /** Lo de ahora, si se perdería al cambiar: ni es lo de fábrica ni está en un diseño. */
    private fun porGuardar(): OpcionesCarteles? =
        actual.comoDiseno.takeIf { o -> o != OpcionesCarteles.DE_FABRICA && disenos.none { it.opciones == o } }

    /** Lo de ahora al guardarlo: lo que su estilo recordaba de antes ya no vale, o volvería un retoque quitado. */
    private val alDia: OpcionesCarteles get() = actual.copy(memoria = actual.memoria - actual.estilo)

    /**
     * Lo que recuerda cada estilo, con el que se deja. Un diseño puesto tal cual no pisa lo que su estilo ya recordaba: esos
     * cambios son de la persona, no del diseño.
     */
    private val recordado: Map<EstiloCartel, AspectoCartel>
        get() {
            val suyo = actual.memoria[actual.estilo]?.takeIf { puesto != null && !conCambios }
            return actual.memoria + (actual.estilo to (suyo ?: actual.aspecto))
        }

    /** Los diseños, aparte de lo que se ve ahora, que va en su sitio de siempre ([OpcionesCarteles.aJson]). */
    fun disenosAJson(): String = buildJsonObject {
        put("lista", buildJsonArray {
            disenos.forEach { d ->
                add(buildJsonObject {
                    put("id", d.id)
                    put("nombre", d.nombre)
                    put("carteles", d.opciones.aObjeto())
                })
            }
        })
        activo?.let { put("activo", it) }
        sueltas?.let { put("sueltas", it.aObjeto()) }
    }.toString()

    companion object {
        const val MAXIMO = 5
        const val LARGO_NOMBRE = 20
        private const val NOMBRE = "Personalizado"

        /** Lo escrito, sin saltos ni espacios de más y sin pasar de [LARGO_NOMBRE]. */
        fun limpiar(escrito: String): String {
            return recortar(escrito.replace(Regex("\\s+"), " ").trim()).trim()
        }

        /** Sin pasar de [LARGO_NOMBRE] y sin partir un emoji por la mitad. */
        fun recortar(t: String): String =
            t.take(if (t.length > LARGO_NOMBRE && t[LARGO_NOMBRE - 1].isHighSurrogate()) LARGO_NOMBRE - 1 else LARGO_NOMBRE)

        /** Lo guardado. Un diseño que no se entienda se salta, y lo que le falte a uno queda como viene su estilo. */
        fun de(carteles: String?, disenos: String?): CartelesGuardados {
            val actual = OpcionesCarteles.deJson(carteles)
            val o = disenos?.let(OpcionesCarteles::objetoDe) ?: return CartelesGuardados(actual)
            val lista = o.lista("lista").orEmpty().mapNotNull { e ->
                val d = e as? JsonObject ?: return@mapNotNull null
                val id = d.texto("id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val opciones = d.objeto("carteles") ?: return@mapNotNull null
                DisenoCartel(id, d.texto("nombre")?.takeIf { it.isNotBlank() } ?: NOMBRE, OpcionesCarteles.deObjeto(opciones).comoDiseno)
            }.distinctBy { it.id }
            return CartelesGuardados(
                actual, lista,
                activo = o.texto("activo")?.takeIf { a -> lista.any { it.id == a } },
                sueltas = o.objeto("sueltas")?.let(OpcionesCarteles::deObjeto)?.comoDiseno,
            )
        }
    }
}
