package app.balootv.cerebro.carteles

// Como en la app de Android TV.

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/*
 * BalooTV: las proporciones de los carteles con estilo, en un solo sitio y en el lienzo de [PlanoCartel]. El título manda,
 * los datos van debajo y el aire entre los dos crece con la letra. El cartel se compone en una sola imagen, así que son
 * las mismas en los tres tamaños de cartel: solo dependen del estilo y de la letra elegida.
 */

/** Cada texto con tamaño propio, con el suyo en Pequeña, Normal, Grande y Muy grande. */
enum class DatoCartel(private vararg val tamanos: Float) {
    /** La línea sin nada detrás: Esencial, Rings, Con sombra y Teñido. */
    SUELTO(30f, 38f, 44f, 50f),
    /** Resplandor. */
    SUAVE(33f, 42f, 47f, 52f),
    /** En píldora, marco, pestaña o barra. */
    PLACA(34f, 40f, 45f, 50f),
    EDITORIAL(30f, 38f, 44f, 50f),
    CREDITOS(23f, 28f, 32f, 36f),
    GENERO_ENTRADA(26f, 32f, 35f, 38f),
    NOTA_ENTRADA(60f, 68f, 74f, 80f),
    /** Las notas de la pestaña de la derecha. */
    COLUMNA(23f, 32f, 37f, 41f),
    COLUMNA_SOLA(27f, 38f, 44f, 48f);

    fun de(letra: LetraCartel): Float = tamanos[letra.ordinal]
}

object ProporcionCartel {
    /** Del borde de abajo a la línea base del texto o a la base de la placa; lo pegado al borde sigue pegado. */
    const val MARGEN = 30f

    /** Entre la línea y las notas de abajo, que son del mismo grupo. */
    const val ENTRE_DATOS = 16f

    /** Del borde de abajo al título cuando no hay nada debajo. */
    const val TITULO_SOLO = 80f

    /** Lo más ancho que puede ser la línea de abajo, con su placa, antes de encogerse. */
    const val ANCHO_LINEA = 430f

    /** Lo que baja la tinta por debajo de la línea base en una letra con rabo, en partes del cuerpo. */
    private const val RABO = .21f
    private const val CON_RABO = "gjpqyçQJ,;ĝş"

    /** Lo más que se encoge una línea antes de abreviar el género. */
    private const val ENCOGE = .85f

    /** Lo más alto que puede ser el título en el resguardo de la Entrada: su sitio es el mismo en toda la fila. */
    const val TITULO_ENTRADA = 110f

    /** Con columna a la derecha, donde acaba como mucho y lo que deja libre encima del título. */
    private const val COLUMNA_HASTA = 480f
    private const val SITIO_TITULO = 170f

    /** De la tinta del título a la tinta de lo siguiente, sean letras, placa, raya o anillo. */
    fun aire(dato: Float): Float = max(20f, .6f * dato)

    /** Alto de las mayúsculas, en partes del cuerpo. */
    fun mayusculas(letra: LetraPlano): Float = when (letra) {
        LetraPlano.INTER -> .727f
        LetraPlano.OSWALD -> .81f
        LetraPlano.ESTRECHA -> .711f
    }

    /** Lo que baja la tinta de [linea], escrita a tamaño [fs], por debajo de su línea base. */
    fun rabo(linea: String, fs: Float): Float = if (linea.any { it in CON_RABO }) RABO * fs else 0f

    /**
     * Ancho y alto de un logotipo de [proporcion] (ancho entre alto): todos pesan parecido a la vista, con 420 de ancho y
     * 150 de alto como mucho.
     */
    fun logo(proporcion: Float): Pair<Float, Float> {
        val h = min(min(150f, sqrt(36_000f / proporcion)), 420f / proporcion)
        return h * proporcion to h
    }

    /** Hasta dónde puede bajar la columna de notas, con el título apoyado en [baseTitulo]: igual en toda la fila. */
    fun finColumna(baseTitulo: Float): Float = min(COLUMNA_HASTA, baseTitulo - SITIO_TITULO)

    /** Cómo queda una línea: con el género [abreviado] o no, y cuánto se encoge. */
    data class Ajuste(val abreviado: Boolean, val escala: Float)

    /**
     * Cómo cabe una línea en [maximo]: encoge un poco; si no basta, abrevia el género y vuelve al tamaño entero; y si
     * tampoco, encoge lo que haga falta. Nunca se corta. [corto] solo se mide si hace falta; null: el género no tiene forma corta.
     */
    fun ajustar(maximo: Float, entero: Float, corto: () -> Float?): Ajuste {
        val k = min(1f, maximo / entero)
        if (k >= ENCOGE) return Ajuste(false, k)
        return corto()?.let { Ajuste(true, min(1f, maximo / it)) } ?: Ajuste(false, k)
    }

    /** El nombre ya repartido: su tamaño, sus líneas y el paso de una a otra. */
    data class Nombre(val tamano: Float, val lineas: List<String>, val paso: Float) {
        /** De las mayúsculas de la primera línea a la línea base de la última. */
        val alto: Float get() = mayusculas(LetraPlano.INTER) * tamano + (lineas.size - 1).coerceAtLeast(0) * paso
        val rabo: Float get() = lineas.lastOrNull()?.let { rabo(it, tamano) } ?: 0f
    }

    private val NOMBRE = listOf(62f to 2, 56f to 3, 50f to 4)
    /** Con columna de notas, tres líneas de 56 llegarían hasta ella. */
    private val NOMBRE_CON_COLUMNA = listOf(62f to 2, 50f to 3)
    private val NOMBRE_ENTRADA = listOf(46f to 2, 40f to 2, 34f to 3)

    /** El nombre escrito, cuando no hay logotipo. */
    fun nombre(texto: String, conColumna: Boolean, m: Medidor): Nombre =
        repartir(texto, ANCHO_NOMBRE, if (conColumna) NOMBRE_CON_COLUMNA else NOMBRE, 1.12f, 30f, m)

    /** El del resguardo de la Entrada, en [ancho]. */
    fun nombreEntrada(texto: String, ancho: Float, m: Medidor): Nombre = repartir(texto, ancho, NOMBRE_ENTRADA, 1.06f, 22f, m)

    private const val ANCHO_NOMBRE = 430f
    const val PESO_NOMBRE = 800
    const val ESPACIADO_NOMBRE = -.01f

    /** El mismo medidor, pero cada trozo del nombre se mide una sola vez a cada tamaño: al repartirlo se repiten muchos. */
    private fun Medidor.conMemoria(): (Float) -> (String) -> Float {
        val sabidos = HashMap<Pair<String, Float>, Float>()
        return { fs -> { t -> sabidos.getOrPut(t to fs) { ancho(t, fs, PESO_NOMBRE, LetraPlano.INTER, ESPACIADO_NOMBRE) } } }
    }

    /**
     * Reparte [texto] en líneas de [ancho]: el primer tamaño de [tamanos] en el que cabe en sus líneas. Si no cabe en
     * ninguno, puntos suspensivos en la última; y solo baja del último tamaño, hasta [minimo], por una palabra que no cabe.
     */
    private fun repartir(texto: String, ancho: Float, tamanos: List<Pair<Float, Int>>, interlineado: Float, minimo: Float, m: Medidor): Nombre {
        val palabras = texto.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (palabras.isEmpty()) return Nombre(tamanos.last().first, emptyList(), 0f)
        val medidas = m.conMemoria()
        for ((fs, tope) in tamanos) {
            val mide = medidas(fs)
            val l = llenar(palabras) { mide(it) <= ancho }
            if (l.size <= tope && l.all { mide(it) <= ancho }) return Nombre(fs, equilibrar(palabras, l.size, mide), fs * interlineado)
        }
        val (menor, tope) = tamanos.last()
        val fs = (menor * min(1f, ancho / palabras.maxOf(medidas(menor)) * .999f)).coerceIn(minimo, menor)
        val mide = medidas(fs)
        val l = llenar(palabras) { mide(it) <= ancho }
        if (l.size <= tope && l.all { mide(it) <= ancho }) return Nombre(fs, equilibrar(palabras, l.size, mide), fs * interlineado)
        val cortadas = l.take(tope).mapIndexed { i, s ->
            if (!(i == tope - 1 && l.size > tope) && mide(s) <= ancho) s
            else {
                var t = s
                while (t.isNotEmpty() && mide("$t…") > ancho) t = t.dropLast(1)
                t.trimEnd(' ', ',', '.', ':', ';', '-', '–') + "…"
            }
        }
        return Nombre(fs, cortadas, fs * interlineado)
    }

    /** Las palabras en las menos líneas posibles. */
    private fun llenar(palabras: List<String>, cabe: (String) -> Boolean): List<String> {
        val l = ArrayList<String>()
        for (p in palabras) {
            val junto = l.lastOrNull()?.let { "$it $p" }
            if (junto != null && cabe(junto)) l[l.size - 1] = junto else l += p
        }
        return l
    }

    /** Las mismas palabras en [n] líneas, con la más larga lo más corta posible y, a igualdad, lo más parejas. */
    internal fun equilibrar(palabras: List<String>, n: Int, mide: (String) -> Float): List<String> {
        if (n <= 1) return listOf(palabras.joinToString(" "))
        var mejor: List<String> = emptyList()
        var maxMejor = Float.MAX_VALUE
        var sumaMejor = Float.MAX_VALUE
        fun prueba(desde: Int, hechas: List<String>, mayor: Float, suma: Float) {
            if (mayor > maxMejor + .01f) return
            if (hechas.size == n - 1) {
                val s = palabras.subList(desde, palabras.size).joinToString(" ")
                val w = mide(s)
                val x = max(mayor, w)
                val total = suma + w * w
                if (x < maxMejor - .01f || x <= maxMejor + .01f && total < sumaMejor) { mejor = hechas + s; maxMejor = x; sumaMejor = total }
                return
            }
            for (fin in desde + 1..palabras.size - (n - 1 - hechas.size)) {
                val s = palabras.subList(desde, fin).joinToString(" ")
                val w = mide(s)
                prueba(fin, hechas + s, max(mayor, w), suma + w * w)
            }
        }
        prueba(0, emptyList(), 0f, 0f)
        return mejor
    }
}
