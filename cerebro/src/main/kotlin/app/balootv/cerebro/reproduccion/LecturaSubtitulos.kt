package app.balootv.cerebro.reproduccion

import java.text.Normalizer

/** De qué lado del español es un subtítulo, por su texto. */
enum class Variante { CASTELLANO, LATINO, NO_SE_SABE }

/**
 * Lo que dice el texto de un subtítulo (regla común de subtítulos, puntos 1 y 2): la variante, si tiene pinta
 * de traducción automática y cuántas líneas trae (pocas: forzados o un trozo, no unos completos).
 */
data class Lectura(
    val variante: Variante,
    val automatica: Boolean,
    val lineas: Int,
    /** Palabras de cada lado encontradas (para la auditoría y las pruebas). */
    val castellanas: Int = 0,
    val latinas: Int = 0,
    /** Proporción de bloques de dos líneas cuya primera acaba en «de», «la», «que»… sin puntuación. */
    val cortesRaros: Double = 0.0,
    /** De los bloques cuya primera línea no cierra, en cuántos la segunda empieza en mayúscula. */
    val seguidasEnMayuscula: Double = 0.0,
    /** Órdenes sueltas en infinitivo («¡Esperar!», «Venir.») por cada mil líneas. */
    val ordenesEnInfinitivo: Double = 0.0,
) {
    /** Unos completos (no forzados ni un trozo): con [lineas] suficientes para una película o un episodio. */
    val completa: Boolean get() = lineas >= LecturaSubtitulos.LINEAS_COMPLETA
}

/**
 * Lee un subtítulo (SRT, VTT o ASS) y dice si es castellano, latino o no se sabe, y si parece traducción automática.
 * Lógica pura: no baja nada.
 *
 * Cómo decide (huecos de la regla común, decididos con una auditoría):
 * - Se lee el texto entero que llegue (un descargado entero; de una pista del vídeo, lo que se haya visto). Con menos
 *   de [LINEAS_MINIMAS] líneas no se decide nada.
 * - Variante: se cuentan palabras que solo usa un lado («vosotros», «vale», «joder», verbos en -áis/-éis frente a
 *   «playera», «computadora», «ahorita», «enojado»…). Con [PALABRAS_MINIMAS] o más de un lado y al menos el doble que
 *   del otro, se decide; si no, no se sabe.
 * - Automática: hacen falta dos señales a la vez, porque ninguna sola basta. La primera,
 *   que muchos bloques de dos líneas partan la frase tras «de», «la», «que»… ([UMBRAL_CORTES]): las traducciones
 *   automáticas conservan los cortes del original, pero muchos subtítulos de aficionado también lo hacen. La segunda,
 *   una de estas: que tras ese corte la línea siga en mayúscula ([UMBRAL_MAYUSCULA]), o que haya órdenes sueltas en
 *   infinitivo, que es como traduce una máquina «Wait!» o «Come.» ([UMBRAL_ORDENES] por mil líneas y al menos
 *   [ORDENES_MINIMAS]). Una traducción automática que no deje ninguna de las dos señales pasa por buena.
 */
object LecturaSubtitulos {
    const val LINEAS_MINIMAS = 40
    const val LINEAS_COMPLETA = 250
    const val PALABRAS_MINIMAS = 3
    const val UMBRAL_CORTES = 0.10
    const val UMBRAL_MAYUSCULA = 0.20
    const val UMBRAL_ORDENES = 1.8
    const val ORDENES_MINIMAS = 3
    const val BLOQUES_MINIMOS = 30

    // Sin tildes y en minúsculas (ver [normalizar]). Lo que solo dice España.
    private val CASTELLANO = Regex(
        """\b(vosotr[oa]s|vuestr[oa]s?|os (?:he|ha|has|hemos|habeis|han|lo|la|los|las|vais|vamos|dejo|digo|quiero|veo|espero|necesito|juro|prometo|odio)|""" +
            """(?!(?:dieci|veinti)?seis\b)\w{2,}(?:ais|eis)|vale(?=[.,!?…])|joder|hostias?|gilipollas|cabron(?:es)?|cono|chaval(?:a|es)?|guay|""" +
            """ordenador(?:es)?|coche(?:s)?|zumo|gafas|camiseta(?:s)?|conducir|aparcar|aparca|enfadad[oa]s?|enfadar|enfades|mola|currar|curro|""" +
            """majo|maja|coger|coges|cojo|apetece|bocadillo|chorrada|follar|polla|ostras|jolin|flipar|flipas|pringado|movil(?=[.,!?…]))\b""",
    )

    // Lo que solo dice América (y casi nunca un subtítulo de España).
    private val LATINO = Regex(
        """\b(ustedes (?:son|estan|tienen|saben|vienen|van|quieren|pueden|deben|dos)|computadora(?:s)?|celular(?:es)?|playera(?:s)?|ahorita|""" +
            """carro(?:s)?|manejar|maneja|manejando|enojad[oa]s?|enojar|enojes|apurate|apurense|rentar|estacionar|chamaco|chamarra|platicar|""" +
            """mesero|boleto(?:s)?|jugo|recamara|nomas|orale|chido|chingad[oa]|chingar|guey|wey|pinche|pendej[oa]s?|pibe|che|cuate|chavo|chava|""" +
            """padrisimo|aca|que onda|ya mero|alberca|regadera|banqueta|cajuela)\b""",
    )

    // Palabras tras las que un subtítulo hecho a mano casi nunca corta la línea.
    private val FUNCION = setOf(
        "a", "de", "del", "al", "que", "el", "la", "los", "las", "un", "una", "y", "en", "con", "por", "para", "lo",
        "se", "me", "te", "su", "sus", "mi", "tu", "o", "es",
    )

    // Palabras en -ar/-er/-ir que no son verbos y pueden ir solas en una línea.
    private val NO_VERBOS = setOf(
        "hogar", "lugar", "mar", "bar", "par", "altar", "azar", "collar", "pilar", "militar", "popular", "familiar",
        "similar", "particular", "singular", "regular", "solar", "polar", "titular", "auxiliar", "escolar", "nuclear",
        "dolar", "cancer", "mujer", "placer", "poder", "deber", "ser", "ayer", "taller", "alfiler", "caracter", "lider",
        "super", "amanecer", "atardecer", "ir", "senor", "sir", "emir", "elixir", "nadir", "tapir", "yogur", "joder",
    )
    private val ORDEN = Regex("""^-?\s*¡?(\p{Lu}\p{Ll}+(?:ar|er|ir))[!.]*$""")
    private val MAYUSCULA = Regex("""^[¿¡"'«]*\p{Lu}""")

    private val TIEMPO = Regex("""^\s*\d{1,2}:\d{2}[:.,]\d{2}.*-->""")
    private val NUMERO = Regex("""^\s*\d+\s*$""")
    private val ETIQUETA = Regex("""<[^>]+>|\{[^}]*\}""")
    private val DIBUJO = Regex("""\\p[1-9]""")
    private val VTT_APARTE = Regex("""^\s*(NOTE|STYLE|REGION)\b""")
    private val ASS = Regex("""^Dialogue:\s*(?:[^,]*,){9}(.*)$""")
    private val PALABRA = Regex("""[\p{L}]+""")
    private val PUNTUACION_FINAL = Regex("""[.,;:!?…\-—"»)\]]$""")

    /** Los bloques de texto (cada uno, sus líneas limpias), sin números, tiempos ni etiquetas. */
    fun bloques(texto: String): List<List<String>> {
        val sinBom = texto.removePrefix("﻿").replace("\r\n", "\n").replace('\r', '\n')
        if (sinBom.lineSequence().any { it.startsWith("Dialogue:") }) {
            // Los dibujos de ASS («{\p1}m 0 0 l …») no son texto.
            return sinBom.lineSequence().mapNotNull { ASS.find(it)?.groupValues?.get(1) }
                .filterNot { DIBUJO.containsMatchIn(it) }
                .map { l -> l.split("\\N", "\\n").map { limpiar(it) }.filter(String::isNotBlank) }
                .filter { it.isNotEmpty() }.toList()
        }
        // Los bloques NOTE, STYLE y REGION de VTT no son diálogo.
        return sinBom.split(Regex("""\n\s*\n""")).filterNot { VTT_APARTE.containsMatchIn(it) }.map { b ->
            b.lines().filterNot { TIEMPO.containsMatchIn(it) || NUMERO.matches(it) || it.trim() == "WEBVTT" }
                .map(::limpiar).filter(String::isNotBlank)
        }.filter { it.isNotEmpty() }
    }

    private fun limpiar(l: String) = l.replace(ETIQUETA, "").trim()

    fun leer(texto: String): Lectura = leerBloques(bloques(texto))

    /** Lo mismo con las líneas ya sacadas (lo que el reproductor ha ido enseñando de una pista del vídeo). */
    fun leerBloques(bloques: List<List<String>>): Lectura {
        val lineas = bloques.sumOf { it.size }
        val todo = normalizar(bloques.joinToString("\n") { it.joinToString(" ") })
        val c = CASTELLANO.findAll(todo).count()
        val l = LATINO.findAll(todo).count()
        val dobles = bloques.filter { it.size >= 2 }
        val raros = dobles.count { b ->
            val primera = b[0]
            !PUNTUACION_FINAL.containsMatchIn(primera) &&
                PALABRA.findAll(normalizar(primera)).lastOrNull()?.value in FUNCION
        }
        val cortes = if (dobles.isEmpty()) 0.0 else raros.toDouble() / dobles.size
        val abiertos = dobles.filterNot { PUNTUACION_FINAL.containsMatchIn(it[0]) }
        val mayusculas = if (abiertos.isEmpty()) 0.0 else abiertos.count { MAYUSCULA.containsMatchIn(it[1]) }.toDouble() / abiertos.size
        // Una orden sola cuenta si la palabra sale en minúscula en otra parte del texto (así no cuentan los nombres).
        val enMinuscula = bloques.flatten().flatMap { l -> PALABRA.findAll(l).map { it.value }.filter { it[0].isLowerCase() } }
            .map(::normalizar).toSet()
        val ordenes = bloques.flatten().count { linea ->
            val verbo = ORDEN.find(linea)?.groupValues?.get(1)?.let(::normalizar) ?: return@count false
            verbo !in NO_VERBOS && verbo in enMinuscula
        }
        val ordenesPorMil = if (lineas == 0) 0.0 else ordenes * 1000.0 / lineas
        val variante = when {
            lineas < LINEAS_MINIMAS -> Variante.NO_SE_SABE
            c >= PALABRAS_MINIMAS && c >= 2 * l -> Variante.CASTELLANO
            l >= PALABRAS_MINIMAS && l >= 2 * c -> Variante.LATINO
            else -> Variante.NO_SE_SABE
        }
        val automatica = dobles.size >= BLOQUES_MINIMOS && cortes >= UMBRAL_CORTES &&
            (mayusculas >= UMBRAL_MAYUSCULA || (ordenes >= ORDENES_MINIMAS && ordenesPorMil >= UMBRAL_ORDENES))
        return Lectura(variante, automatica, lineas, c, l, cortes, mayusculas, ordenesPorMil)
    }

    private fun normalizar(t: String): String =
        Normalizer.normalize(t.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
}
