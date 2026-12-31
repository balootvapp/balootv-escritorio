package app.balootv.cerebro.reproduccion

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class VeredictoAlineacion {
    /** Van a compás como vienen. */
    CUADRA,
    /** Van a compás si se les aplica la corrección medida. */
    CORREGIBLE,
    /** Van por otro sitio, y no es seguro cuánto. */
    DESPLAZADO,
    /** Son de otro montaje o de otro vídeo. */
    NO_CUADRA,
    SIN_DATOS,
}

/** Cómo se llevan las horas de unos subtítulos al tiempo del vídeo: por [ritmo] y más [desplazamientoMs]. */
@Serializable
data class CorreccionSubtitulos(val ritmo: Double, val desplazamientoMs: Long) {
    /** La hora de los subtítulos que toca en la [posicionUs] del vídeo. */
    fun enSubtitulosUs(posicionUs: Long): Long = ((posicionUs - desplazamientoMs * 1000.0) / ritmo).toLong()
}

data class Alineacion(val ritmo: Double, val desplazamientoMs: Long, val encaje: Double, val veredicto: VeredictoAlineacion) {
    /** La que toca aplicar, sea segura o aproximada; null si van bien o no se sabe. */
    val correccion: CorreccionSubtitulos?
        get() = CorreccionSubtitulos(ritmo, desplazamientoMs).takeIf {
            (veredicto == VeredictoAlineacion.CORREGIBLE || veredicto == VeredictoAlineacion.DESPLAZADO) && (ritmo != 1.0 || desplazamientoMs != 0L)
        }

    val vaACompas: Boolean get() = veredicto == VeredictoAlineacion.CUADRA || veredicto == VeredictoAlineacion.CORREGIBLE
}

/** Unos subtítulos que van a compás. [casa]: hechos para la copia que suena. [horas]: cuándo empieza cada línea, en ms y en orden. */
class RelojSubtitulos(val casa: Boolean, val horas: DoubleArray)

enum class AlcanceSubtitulos { BIEN, CORTO, IMPOSIBLE, NO_SE_SABE }

/**
 * Si unos subtítulos van a compás con el vídeo, midiéndolos contra otros que sí van. No se miran las palabras, solo cuándo empieza
 * cada línea, que al traducir se mantiene. Es el de Android TV (`AlineacionSubtitulos.kt`, 02f2db69), que es una copia del de Samsung y LG.
 * Que todos dan lo mismo lo vigila `AlineacionSubtitulosTest` con lo que dice este último.
 *
 * Prueba los ritmos que salen de pasar un vídeo de unos fotogramas por segundo a otros y, con cada uno, busca el desplazamiento
 * que hace coincidir más líneas. Con pocas líneas alguna coincidencia sale por azar, así que cuantas menos hay mejor tienen que
 * casar para darlo por medido.
 */
object AlineacionSubtitulos {
    /** Dos líneas coinciden si empiezan a esta distancia o menos. */
    private const val TOLERANCIA_MS = 300.0
    /** Lo más que se busca a cada lado. */
    private const val MAXIMO_MS = 90_000.0
    /** Qué parte de las líneas ha de casar para fiarse de una corrección. */
    private const val ENCAJE_BUENO = 0.8
    /** Con esta parte ya no son de otro montaje, si casan igual de principio a fin: valen como vienen si no hay que moverlos. */
    private const val ENCAJE_SUELTO = 0.45
    /** Lo que ha de casar como poco el peor cuarto de los que casan bien: por debajo, una parte va por otro sitio. */
    private const val PEOR_CUARTO_BUENO = ENCAJE_BUENO * 0.8
    /** Y en los que casan sueltos, qué parte de lo que casa todo. */
    private const val CUARTO_SUELTO = 0.75
    /** Lo que un cuarto puede quedar por debajo sin que signifique nada, en desviaciones típicas. */
    private const val DESVIACIONES = 2.5
    /** Lo que se ensancha la tolerancia al mirar si son del mismo montaje con los tiempos puestos a mano. */
    private const val MANGA_ANCHA = 2.0
    /** Hasta aquí no se nota: no se corrige. */
    private const val DESPLAZAMIENTO_PEQUENO_MS = 300
    /** Las líneas que hacen falta para medir algo, para decir que no cuadran y para que la medida no dependa de unas pocas. */
    private const val LINEAS_PARA_MEDIR = 8
    private const val LINEAS_PARA_DESCARTAR = 40
    private const val LINEAS_DE_SOBRA = 100
    /** Un trozo que va por otro sitio que lo demás, y por más que esto, es un salto: el vídeo de uno de los dos tiene un corte. */
    private const val SALTO_MINIMO_MS = 1000.0
    /** Las líneas de cada trozo en el que se busca un salto, y qué parte del principio o del final puede ir a su aire. */
    private const val LINEAS_DE_TROZO = 60
    private const val ENCAJE_EN_TROZO = 0.55
    private const val PARTE_PERDONADA = 0.1
    /** En menos de este rato un ritmo distinto no se distingue de un desplazamiento; ni, en menos del otro, 24 fotogramas de 23,976. */
    private const val RATO_PARA_MEDIR_MS = 40_000.0
    private const val RATO_PARA_AFINAR_MS = 1_200_000.0
    /** Los ritmos que se prueban, y los que solo se distinguen con un buen rato. A igualdad gana el primero. */
    private val RITMOS = listOf(1.0, 25 / 23.976, 23.976 / 25)
    private val RITMOS_FINOS = listOf(25.0 / 24, 24.0 / 25, 24 / 23.976, 23.976 / 24)
    /** Un ritmo ha de ganar al de antes por esta parte para quitarle el sitio. */
    private const val VENTAJA_DE_RITMO = 1.1
    /** Si uno muy distinto se le acerca tanto, no se sabe cuál es. */
    private const val RITMO_DUDOSO = 0.7
    private const val CASILLA_MS = 100
    /** Los mejores desplazamientos de cada ritmo que se miran al detalle: con pocas líneas hay más empates. */
    private const val PICOS = 5
    private const val PICOS_DE_SOBRA = 2
    /** Solo se cuentan las líneas de un lado con alguna del otro a esta distancia: de lo demás no se sabe nada. */
    private const val CERCA_MS = 15_000.0
    /** Lo improbable que ha de ser que casen por azar. */
    private const val AZAR_MAXIMO = 0.005

    private val SIN_DATOS = Alineacion(1.0, 0, 0.0, VeredictoAlineacion.SIN_DATOS)

    private val ENTRE_SIGNOS = Regex("""\[[^\]]*]|\([^)]*\)""")
    private val LETRA = Regex("[a-zA-Z0-9\u00c0-\u024f]")

    /** Las horas, en ms, a las que empiezan las líneas que alguien dice (ni «[Música]» ni «♪♪»), en orden y sin repetir: lo que se compara. */
    fun horas(lineas: List<Pair<Long, String>>): DoubleArray = enOrden(
        lineas.filter { (_, texto) -> LETRA.containsMatchIn(ENTRE_SIGNOS.replace(texto.replace('\n', ' '), "")) }.map { it.first.toDouble() }.toDoubleArray(),
    )

    private fun enOrden(horas: DoubleArray): DoubleArray = horas.sortedArray().let { o -> o.filterIndexed { i, x -> i == 0 || x != o[i - 1] }.toDoubleArray() }

    /** Las de [a] que tienen alguna de [b] cerca. Las dos, en orden. */
    private fun conVecinas(a: DoubleArray, b: DoubleArray): DoubleArray {
        var j = 0
        return a.filter { x ->
            while (j < b.size && b[j] < x - CERCA_MS) j++
            j < b.size && b[j] <= x + CERCA_MS
        }.toDoubleArray()
    }

    private class Medida(
        val desplazamiento: Double,
        val encaje: Double,
        /** Las líneas que se han comparado. */
        val n: Int,
        /** Lo que habría que mover además para clavarlas. */
        val resto: Double,
        /** El encaje del peor cuarto. */
        val peorCuarto: Double,
        /** Lo que casaría en un sitio cualquiera. */
        val azar: Double,
        val nota: Double,
    )

    /** Cuánto se aleja del azar que casen [encaje] de [n] cuando por casualidad casaría la parte [p]. */
    private fun nota(n: Int, encaje: Double, p: Double): Double {
        if (encaje <= p) return 0.0
        val falla = if (encaje < 1) (1 - encaje) * ln((1 - encaje) / (1 - p)) else 0.0
        return n * (encaje * ln(encaje / p) + falla)
    }

    /** La nota que por casualidad casi nunca se alcanza, buscando en todos los sitios de tantos [ritmos]. */
    private fun notaBastante(ritmos: Int): Double = ln((ritmos * 2 * MAXIMO_MS) / TOLERANCIA_MS / AZAR_MAXIMO)

    /** Ningún cuarto casa mucho peor que el resto. Con pocas líneas en cada uno, que fallen unas cuantas juntas no dice nada. */
    private fun parejos(m: Medida, encaje: Double, minimo: Double): Boolean =
        m.peorCuarto >= min(minimo, encaje - DESVIACIONES * sqrt((encaje * (1 - encaje) * 4) / m.n))

    private fun medir(reloj: DoubleArray, horas: DoubleArray, desplazamiento: Double, tolerancia: Double, p: Double): Medida {
        val movidas = DoubleArray(horas.size) { horas[it] + desplazamiento }
        val a = conVecinas(reloj, movidas)
        val b = conVecinas(movidas, reloj)
        // Un idioma parte las frases en más líneas que otro: se cuentan las del que menos tiene.
        val delReloj = a.size <= b.size
        val pocas = if (delReloj) a else b
        val muchas = if (delReloj) b else a
        val n = pocas.size
        val restos = ArrayList<Double>(n)
        val cuartos = IntArray(4)
        var j = 0
        for (i in 0 until n) {
            val x = pocas[i]
            while (j + 1 < muchas.size && abs(muchas[j + 1] - x) <= abs(muchas[j] - x)) j++
            val d = muchas[j] - x
            if (abs(d) > tolerancia) continue
            restos += if (delReloj) -d else d
            cuartos[i * 4 / n]++
        }
        val encaje = if (n == 0) 0.0 else restos.size.toDouble() / n
        restos.sort()
        return Medida(
            desplazamiento, encaje, n,
            resto = restos.getOrNull(restos.size / 2) ?: 0.0,
            peorCuarto = if (n < 4) encaje else cuartos.min() * 4.0 / n,
            azar = p,
            nota = nota(n, encaje, p),
        )
    }

    private fun redondeo(x: Double): Long = floor(x + 0.5).toLong()

    /** El mejor desplazamiento para un ritmo ya aplicado; null si no hay nada que comparar. */
    private fun mejorDesplazamiento(reloj: DoubleArray, horas: DoubleArray): Medida? {
        val casillas = ceil((2 * MAXIMO_MS) / CASILLA_MS).toInt() + 1
        val cuenta = IntArray(casillas)
        var pares = 0
        var desde = 0
        for (r in reloj) {
            while (desde < horas.size && horas[desde] < r - MAXIMO_MS) desde++
            var j = desde
            while (j < horas.size && horas[j] <= r + MAXIMO_MS) {
                cuenta[redondeo((r - horas[j] + MAXIMO_MS) / CASILLA_MS).toInt()]++
                pares++
                j++
            }
        }
        if (pares == 0) return null
        val lado = redondeo(TOLERANCIA_MS / CASILLA_MS).toInt()
        val sumas = IntArray(casillas)
        var suma = 0
        for (i in -lado until casillas) {
            if (i + lado < casillas) suma += cuenta[i + lado]
            if (i - lado - 1 >= 0) suma -= cuenta[i - lado - 1]
            if (i >= 0) sumas[i] = suma
        }
        var mejor: Medida? = null
        val n = min(reloj.size, horas.size)
        repeat(if (n >= LINEAS_DE_SOBRA) PICOS_DE_SOBRA else PICOS) {
            var pico = 0
            for (i in 1 until casillas) if (sumas[i] > sumas[pico]) pico = i
            if (sumas[pico] <= 0) return mejor
            // Lo que casaría en un sitio cualquiera, según lo apretadas que van las líneas.
            val p = min(0.9, max(0.02, (pares * TOLERANCIA_MS) / MAXIMO_MS / n))
            val primera = medir(reloj, horas, pico * CASILLA_MS - MAXIMO_MS, TOLERANCIA_MS, p)
            val fina = medir(reloj, horas, primera.desplazamiento + primera.resto, TOLERANCIA_MS, p)
            val m = if (fina.nota >= primera.nota) fina else primera
            if (mejor.let { it == null || m.nota > it.nota }) mejor = m
            for (i in max(0, pico - lado)..min(casillas - 1, pico + lado)) sumas[i] = -1
        }
        return mejor
    }

    /** Mide unos subtítulos contra otros que van a compás. [reloj] y [candidato]: las horas a las que empiezan sus líneas. */
    fun alinear(reloj: DoubleArray, candidato: DoubleArray): Alineacion {
        val r = enOrden(reloj)
        val c = enOrden(candidato)
        if (min(r.size, c.size) < LINEAS_PARA_MEDIR) return SIN_DATOS
        val primera = r.first()
        val ultima = r.last()
        if (ultima - primera < RATO_PARA_MEDIR_MS) return SIN_DATOS
        var elegida: Medida? = null
        var ritmo = 1.0
        var suyas = c
        val notas = ArrayList<Pair<Double, Double>>()
        val ritmos = if (ultima - primera < RATO_PARA_AFINAR_MS) RITMOS else RITMOS + RITMOS_FINOS
        for (k in ritmos) {
            val hasta = elegida
            if (hasta != null && hasta.n >= LINEAS_DE_SOBRA && hasta.encaje >= ENCAJE_BUENO) break
            val aRitmo = c.map { it * k }.filter { it >= primera - MAXIMO_MS - CERCA_MS && it <= ultima + MAXIMO_MS + CERCA_MS }.toDoubleArray()
            val m = mejorDesplazamiento(r, aRitmo) ?: continue
            notas += k to m.nota
            if (hasta != null && m.nota <= hasta.nota * VENTAJA_DE_RITMO) continue
            elegida = m
            ritmo = k
            suyas = aRitmo
        }
        val mejor = elegida ?: return SIN_DATOS
        val desplazamientoMs = redondeo(mejor.desplazamiento)
        fun medido(v: VeredictoAlineacion, encaje: Double = mejor.encaje) = Alineacion(ritmo, desplazamientoMs, encaje, v)
        val enSuSitio = ritmo == 1.0 && abs(desplazamientoMs) <= DESPLAZAMIENTO_PEQUENO_MS
        val bastante = notaBastante(ritmos.size)
        val seguro = mejor.nota >= bastante
        val deSobra = mejor.n >= LINEAS_DE_SOBRA
        if (seguro && mejor.encaje >= ENCAJE_BUENO && parejos(mejor, ENCAJE_BUENO, PEOR_CUARTO_BUENO)) {
            if (deSobra && aSaltos(r, suyas, desplazamientoMs)) return medido(VeredictoAlineacion.NO_CUADRA)
            if (enSuSitio) return medido(VeredictoAlineacion.CUADRA)
            val dudoso = notas.any { (k, nota) -> abs(k - ritmo) > 0.01 && nota >= mejor.nota * RITMO_DUDOSO }
            return medido(if (dudoso) VeredictoAlineacion.SIN_DATOS else VeredictoAlineacion.CORREGIBLE)
        }
        if (mejor.n < LINEAS_PARA_DESCARTAR || mejor.encaje >= ENCAJE_BUENO && !seguro) return medido(VeredictoAlineacion.SIN_DATOS)
        // Con los tiempos puestos por otra persona cada línea baila algo más.
        val ancha = medir(r, suyas, mejor.desplazamiento, TOLERANCIA_MS * MANGA_ANCHA, min(0.9, mejor.azar * MANGA_ANCHA))
        if (ancha.nota >= bastante && ancha.encaje >= ENCAJE_BUENO && parejos(ancha, ENCAJE_BUENO, PEOR_CUARTO_BUENO)) {
            if (deSobra && aSaltos(r, suyas, desplazamientoMs)) return medido(VeredictoAlineacion.NO_CUADRA)
            return medido(if (enSuSitio) VeredictoAlineacion.CUADRA else VeredictoAlineacion.CORREGIBLE, ancha.encaje)
        }
        // Tiempos puestos a ojo: no los clavan, pero de principio a fin van por el mismo sitio. Lo que bailan no es un desplazamiento.
        val parejo = ritmo == 1.0 && mejor.encaje >= ENCAJE_SUELTO && parejos(mejor, mejor.encaje, mejor.encaje * CUARTO_SUELTO)
        if (seguro && parejo && !(deSobra && aSaltos(r, suyas, desplazamientoMs))) {
            return medido(if (abs(desplazamientoMs) <= TOLERANCIA_MS * MANGA_ANCHA) VeredictoAlineacion.CUADRA else VeredictoAlineacion.DESPLAZADO)
        }
        return medido(if (seguro && !deSobra) VeredictoAlineacion.SIN_DATOS else VeredictoAlineacion.NO_CUADRA)
    }

    /** Un trozo va por otro sitio que los demás: allí casa bien, mucho mejor de lo que daría el azar, y donde los otros no. */
    private fun vaAparte(trozo: DoubleArray, puestas: DoubleArray): Boolean {
        val r = enOrden(trozo)
        if (r.size < LINEAS_PARA_MEDIR) return false
        val desde = r.first() - MAXIMO_MS - CERCA_MS
        val hasta = r.last() + MAXIMO_MS + CERCA_MS
        val cerca = enOrden(puestas).filter { it in desde..hasta }.toDoubleArray()
        val m = mejorDesplazamiento(r, cerca) ?: return false
        // Si casi ninguna tenía con quién compararse, las demás son de una canción o de un rato que el otro no traduce.
        if (abs(m.desplazamiento) <= SALTO_MINIMO_MS || m.encaje < ENCAJE_EN_TROZO || m.n < r.size / 2.0) return false
        return m.nota - medir(r, cerca, 0.0, TOLERANCIA_MS, m.azar).nota >= notaBastante(1)
    }

    /**
     * Casan casi todas, pero el principio o el final va por otro sitio. Tras una escena de más ya nada vuelve al suyo, así que el
     * lado corto de un salto es siempre uno de los dos extremos.
     */
    private fun aSaltos(reloj: DoubleArray, horas: DoubleArray, desplazamientoMs: Long): Boolean {
        val puestas = DoubleArray(horas.size) { horas[it] + desplazamientoMs }
        val hasta = max(LINEAS_DE_TROZO, floor(reloj.size * PARTE_PERDONADA).toInt())
        fun trozo(desde: Int, fin: Int) = reloj.copyOfRange(desde.coerceIn(0, reloj.size), fin.coerceIn(0, reloj.size))
        return vaAparte(trozo(hasta - LINEAS_DE_TROZO, hasta), puestas) ||
            vaAparte(trozo(reloj.size - hasta, reloj.size - hasta + LINEAS_DE_TROZO), puestas)
    }

    /** Dos correcciones dejan las líneas en el mismo sitio, de la primera a la última. */
    private fun mismoSitio(a: Alineacion, b: Alineacion, horas: DoubleArray): Boolean {
        fun lejos(x: Double) = abs(x * (a.ritmo - b.ritmo) + a.desplazamientoMs - b.desplazamientoMs)
        return max(lejos(horas.firstOrNull() ?: 0.0), lejos(horas.lastOrNull() ?: 0.0)) <= TOLERANCIA_MS
    }

    /**
     * Lo mismo con varios relojes. Manda el de la misma copia. Los de otra pueden llevar otro montaje, y entonces descolocarían unos
     * que iban bien: basta que uno diga que cuadran como vienen, pero para moverlos han de decir dos el mismo sitio. Si lo dice uno
     * solo, se dejan como vienen y en duda. Se descartan si ninguno los da por buenos.
     */
    fun conRelojes(relojes: List<RelojSubtitulos>, candidato: DoubleArray): Alineacion {
        fun son(v: VeredictoAlineacion, de: List<Alineacion>) = de.firstOrNull { it.veredicto == v }
        val propias = relojes.filter { it.casa }.map { it to alinear(it.horas, candidato) }
        val propia = propias.firstOrNull { it.second.veredicto != VeredictoAlineacion.SIN_DATOS }
        if (propia != null && (propia.first.horas.size >= LINEAS_DE_SOBRA || propia.second.veredicto == VeredictoAlineacion.NO_CUADRA)) return propia.second
        val ajenas = relojes.filter { !it.casa }.map { alinear(it.horas, candidato) }
        val noCuadra = son(VeredictoAlineacion.NO_CUADRA, ajenas)
        if (propia != null) return noCuadra?.takeIf { ajenas.all { a -> a.veredicto == VeredictoAlineacion.NO_CUADRA } } ?: propia.second
        val deMejorAPeor = ajenas.sortedByDescending { it.encaje }
        son(VeredictoAlineacion.CUADRA, deMejorAPeor)?.let { return it }
        val movidas = deMejorAPeor.filter { it.veredicto == VeredictoAlineacion.CORREGIBLE || it.veredicto == VeredictoAlineacion.DESPLAZADO }
        val horas = enOrden(candidato)
        movidas.firstOrNull { m -> movidas.any { it !== m && mismoSitio(m, it, horas) } }?.let { return it }
        movidas.firstOrNull()?.let { return Alineacion(1.0, 0, it.encaje, VeredictoAlineacion.DESPLAZADO) }
        son(VeredictoAlineacion.SIN_DATOS, deMejorAPeor)?.let { return it }
        return if (relojes.isEmpty() || propias.isNotEmpty()) SIN_DATOS else noCuadra ?: SIN_DATOS
    }

    /** Lo que pueden pasarse del final del vídeo sin ser de otro. */
    private const val MARGEN_FINAL_MS = 15_000
    /** Si acaban antes de esta parte del vídeo, les falta un trozo: los créditos y un final sin palabras no son tanto. */
    private const val PARTE_MINIMA_DEL_VIDEO = 0.65

    /** Si unos con esas [horas] pueden ser de un vídeo que dura [duracionMs]. Las dos últimas líneas no cuentan: suelen ser la firma de quien los hizo. */
    fun alcance(horas: DoubleArray, duracionMs: Long, correccion: CorreccionSubtitulos? = null): AlcanceSubtitulos {
        if (horas.isEmpty() || duracionMs <= 0) return AlcanceSubtitulos.NO_SE_SABE
        val ultima = horas[max(0, horas.size - 3)]
        val fin = if (correccion == null) ultima else ultima * correccion.ritmo + correccion.desplazamientoMs
        return when {
            fin > duracionMs + MARGEN_FINAL_MS -> AlcanceSubtitulos.IMPOSIBLE
            fin < duracionMs * PARTE_MINIMA_DEL_VIDEO -> AlcanceSubtitulos.CORTO
            else -> AlcanceSubtitulos.BIEN
        }
    }
}
