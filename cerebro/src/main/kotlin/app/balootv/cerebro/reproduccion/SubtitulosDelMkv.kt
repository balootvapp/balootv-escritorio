package app.balootv.cerebro.reproduccion

import kotlin.math.max
import kotlin.math.min

/** Una pista de subtítulos de un MKV, con la hora a la que empieza cada línea (ms), si el índice las apunta. */
class PistaDelMkv(val idioma: String?, val nombre: String?, val deImagen: Boolean, val horas: DoubleArray)

/**
 * Cuándo habla cada pista de subtítulos de un MKV, sin leer el vídeo: las pistas están al principio del fichero y las horas en su índice,
 * que suele ir al final. Bastan dos o tres peticiones de un trozo. Como en Samsung y LG (`cabecera-mkv.ts` e `indice-mkv.ts` de
 * `balootv-web`) y en Android TV (`SubtitulosDelMkv.kt`). Lo que no se entienda, no sea un MKV o venga de un servidor que no da trozos sale como null, y se sigue como si no se
 * hubiera preguntado.
 */
object SubtitulosDelMkv {
    /** Pide [cuantos] bytes desde [desde]. Menos de los pedidos, que el fichero se acaba; null, no se ha podido. */
    fun interface Lector {
        suspend fun leer(desde: Long, cuantos: Int): ByteArray?
    }

    private const val CABECERA = 12
    private const val TROZO = 65_536
    private const val TROZO_INDICE = 262_144
    /** Con subtítulos de imagen o con estilos, las pistas llevan sus datos dentro. */
    private const val MAXIMO_PISTAS = 2_097_152
    /** En una película con cuarenta pistas pasa poco de 0,9 MB. */
    private const val MAXIMO_INDICE = 4_194_304
    private const val MAXIMAS_PETICIONES = 10
    private const val MAXIMO_ELEMENTOS = 100

    private const val EBML = 0x1a45dfa3L
    private const val SEGMENTO = 0x18538067L
    private const val POSICIONES = 0x114d9b74L
    private const val INDICE = 0x1c53bb6bL
    private const val DATOS = 0x1549a966L
    private const val PISTAS = 0x1654ae6bL
    private const val BLOQUES = 0x1f43b675L
    /** Los elementos principales: uno que no dice cuánto ocupa llega hasta el siguiente de estos. */
    private val PRINCIPALES = setOf(POSICIONES, INDICE, DATOS, PISTAS, BLOQUES, 0x1043a770L, 0x1254c367L, 0x1941a469L)

    private class NoSeEntiende : Exception()

    private class Elemento(val id: Long, val desde: Int, val tamano: Long?)

    /** Un elemento traído entero: su contenido va de [desde] a [hasta] dentro de [b]. */
    private class Entero(val b: ByteArray, val desde: Int, val hasta: Int)

    private class Pista(val numero: Long, val idioma: String?, val nombre: String?, val codec: String)

    private fun largoDe(byte: Int): Int = (1..8).firstOrNull { byte and (0x100 shr it) != 0 } ?: 0

    private fun ByteArray.u(i: Int) = this[i].toInt() and 0xff

    private fun elemento(b: ByteArray, p: Int, hasta: Int = b.size): Elemento? {
        val fin = min(hasta, b.size)
        if (p !in 0 until fin) return null
        val largoId = largoDe(b.u(p))
        if (largoId !in 1..4 || p + largoId >= fin) return null
        var id = 0L
        for (i in 0 until largoId) id = id * 256 + b.u(p + i)
        val q = p + largoId
        val largo = largoDe(b.u(q))
        if (largo == 0 || q + largo > fin) return null
        val mascara = 0xff shr largo
        var tamano = (b.u(q) and mascara).toLong()
        var todoUnos = tamano == mascara.toLong()
        for (i in 1 until largo) {
            if (b.u(q + i) != 0xff) todoUnos = false
            tamano = tamano * 256 + b.u(q + i)
        }
        return Elemento(id, q + largo, tamano.takeUnless { todoUnos })
    }

    /** Pasa por los elementos de dentro. Si alguno está cortado o no se entiende, nada de lo leído vale. */
    private inline fun recorrer(b: ByteArray, desde: Int, hasta: Int, visita: (id: Long, desde: Int, hasta: Int) -> Unit) {
        if (hasta > b.size) throw NoSeEntiende()
        var p = desde
        while (p < hasta) {
            val e = elemento(b, p, hasta) ?: throw NoSeEntiende()
            val fin = e.desde + (e.tamano ?: throw NoSeEntiende())
            if (fin > hasta) throw NoSeEntiende()
            p = fin.toInt()
            visita(e.id, e.desde, p)
        }
    }

    private fun numero(b: ByteArray, desde: Int, hasta: Int): Long {
        if (hasta - desde > 8) throw NoSeEntiende()
        var n = 0L
        for (i in desde until hasta) n = n * 256 + b.u(i)
        return if (n < 0) throw NoSeEntiende() else n
    }

    private fun texto(b: ByteArray, desde: Int, hasta: Int): String? =
        String(b, desde, hasta - desde, Charsets.UTF_8).substringBefore('\u0000').trim().ifEmpty { null }

    /** El fichero, a trozos: lo último pedido se guarda, para no repetirlo. */
    private class Trozos(private val lector: Lector) {
        private var desdeAqui = 0L
        private var aqui = ByteArray(0)
        private var peticiones = 0
        /** Dónde acaba el fichero, cuando se sabe. */
        private var final = Long.MAX_VALUE

        /** Los bytes ya traídos desde [desde]. */
        private fun hay(desde: Long): Int = if (desde < desdeAqui || desde >= desdeAqui + aqui.size) 0 else (desdeAqui + aqui.size - desde).toInt()

        fun seAcaba(desde: Long, cuantos: Int) = desde + cuantos >= final

        /** Lo que hay desde ahí; si no llega a [minimo], se piden [deseado]. */
        suspend fun leer(desde: Long, minimo: Int, deseado: Int): ByteArray {
            val van = hay(desde)
            if (van < minimo && !(van > 0 && seAcaba(desde, van))) {
                if (peticiones++ >= MAXIMAS_PETICIONES) throw NoSeEntiende()
                val cuantos = max(minimo, deseado)
                val nuevo = lector.leer(desde, cuantos)?.takeIf { it.isNotEmpty() } ?: throw NoSeEntiende()
                if (nuevo.size < cuantos) final = desde + nuevo.size
                aqui = nuevo
                desdeAqui = desde
            }
            return if (desde == desdeAqui) aqui else aqui.copyOfRange((desde - desdeAqui).toInt(), aqui.size)
        }
    }

    /** Dónde acaba un elemento que no dice cuánto ocupa: en el siguiente principal o en el final del fichero. */
    private fun finSinTamano(b: ByteArray, desde: Int, seAcaba: Boolean): Int? {
        var p = desde
        while (true) {
            val e = elemento(b, p) ?: return p.takeIf { seAcaba && it == b.size }
            if (e.id in PRINCIPALES) return p
            val fin = e.desde + (e.tamano ?: return null)
            if (fin > b.size) return null
            p = fin.toInt()
        }
    }

    private suspend fun traer(t: Trozos, posicion: Long, id: Long, maximo: Int, trozo: Int): Entero {
        var b = t.leer(posicion, CABECERA, trozo)
        val e = elemento(b, 0)?.takeIf { it.id == id } ?: throw NoSeEntiende()
        if (e.tamano != null) {
            if (e.tamano > maximo) throw NoSeEntiende()
            val hasta = e.desde + e.tamano.toInt()
            b = t.leer(posicion, hasta, hasta)
            return if (b.size < hasta) throw NoSeEntiende() else Entero(b, e.desde, hasta)
        }
        while (true) {
            val seAcaba = t.seAcaba(posicion, b.size)
            finSinTamano(b, e.desde, seAcaba)?.let { return Entero(b, e.desde, it) }
            if (seAcaba || b.size >= maximo) throw NoSeEntiende()
            val mas = min(maximo, max(b.size, trozo) * 2)
            b = t.leer(posicion, mas, mas)
        }
    }

    /** Las pistas de subtítulos con las horas de cada una; null si no se han podido leer. Vacía, no lleva ninguna. */
    suspend fun leer(lector: Lector): List<PistaDelMkv>? = try {
        leerlas(Trozos(lector))
    } catch (_: NoSeEntiende) {
        null
    }

    private suspend fun leerlas(t: Trozos): List<PistaDelMkv>? {
        val principio = t.leer(0, CABECERA, TROZO)
        val ebml = elemento(principio, 0)?.takeIf { it.id == EBML && it.tamano != null } ?: return null
        val finEbml = ebml.desde + ebml.tamano!!
        if (finEbml > principio.size) return null
        val segmento = elemento(principio, finEbml.toInt())?.takeIf { it.id == SEGMENTO } ?: return null
        val base = segmento.desde.toLong()

        val sitios = HashMap<Long, Long>()
        var pistas: List<Pista>? = null
        var escalaNs: Long? = null
        var p = base
        // Primero lo que va seguido desde el principio; al empezar el vídeo, se va derecho adonde diga la lista de posiciones.
        for (i in 0 until MAXIMO_ELEMENTOS) {
            if (pistas != null && escalaNs != null && INDICE in sitios) break
            val b = t.leer(p, CABECERA, TROZO)
            val e = elemento(b, 0) ?: break
            when (e.id) {
                POSICIONES -> traer(t, p, POSICIONES, MAXIMO_PISTAS, TROZO).let { x ->
                    apuntar(x, base, sitios)
                    p += x.hasta
                }
                DATOS -> traer(t, p, DATOS, MAXIMO_PISTAS, TROZO).let { x ->
                    escalaNs = escala(x)
                    p += x.hasta
                }
                PISTAS -> traer(t, p, PISTAS, MAXIMO_PISTAS, TROZO).let { x ->
                    pistas = pistasDe(x)
                    if (pistas.isNullOrEmpty()) return pistas?.let { emptyList() }
                    p += x.hasta
                }
                else -> {
                    if (e.id == INDICE) sitios[INDICE] = p
                    if (e.id == BLOQUES || e.tamano == null) break
                    p += e.desde + e.tamano
                }
            }
        }
        if (pistas == null) pistas = pistasDe(traer(t, sitios[PISTAS] ?: return null, PISTAS, MAXIMO_PISTAS, TROZO))
        if (escalaNs == null) escalaNs = sitios[DATOS]?.let { escala(traer(t, it, DATOS, MAXIMO_PISTAS, TROZO)) }
        val suyas = pistas.orEmpty()
        if (suyas.isEmpty()) return emptyList()
        // El índice puede estar apuntado en una segunda lista, al final del fichero.
        if (INDICE !in sitios) sitios[POSICIONES]?.let { apuntar(traer(t, it, POSICIONES, TROZO, 4_096), base, sitios) }
        val donde = sitios[INDICE] ?: return suyas.map { conHoras(it, emptyList(), 1) }
        // Con lo que viene detrás se sabe cuánto ocupa, y basta una petición.
        val detras = sitios.values.filter { it > donde }.minOrNull()
        val justo = detras?.minus(donde)?.takeIf { it <= MAXIMO_INDICE }?.toInt() ?: TROZO_INDICE
        val horas = horasDe(traer(t, donde, INDICE, MAXIMO_INDICE, justo), suyas.map { it.numero })
        return suyas.map { conHoras(it, horas.getValue(it.numero), escalaNs ?: ESCALA_NS) }
    }

    private const val ESCALA_NS = 1_000_000L

    private fun escala(e: Entero): Long {
        var n = ESCALA_NS
        recorrer(e.b, e.desde, e.hasta) { id, d, h -> if (id == 0x2ad7b1L) n = numero(e.b, d, h).takeIf { it > 0 } ?: ESCALA_NS }
        return n
    }

    private fun apuntar(e: Entero, base: Long, sitios: HashMap<Long, Long>) = recorrer(e.b, e.desde, e.hasta) { id, d, h ->
        if (id == 0x4dbbL) {
            var de: Long? = null
            var sitio: Long? = null
            recorrer(e.b, d, h) { x, y, z -> if (x == 0x53abL) de = numero(e.b, y, z) else if (x == 0x53acL) sitio = numero(e.b, y, z) }
            de?.let { cual -> sitio?.let { sitios.putIfAbsent(cual, base + it) } }
        }
    }

    private fun pistasDe(e: Entero): List<Pista> = buildList {
        recorrer(e.b, e.desde, e.hasta) { id, d, h ->
            if (id == 0xaeL) {
                var numero = -1L
                var tipo = -1L
                var codec = ""
                var nombre: String? = null
                var moderno: String? = null
                var antiguo: String? = null
                recorrer(e.b, d, h) { x, y, z ->
                    when (x) {
                        0xd7L -> numero = numero(e.b, y, z)
                        0x83L -> tipo = numero(e.b, y, z)
                        0x86L -> codec = texto(e.b, y, z).orEmpty().uppercase()
                        0x536eL -> nombre = texto(e.b, y, z)
                        0x22b59dL -> moderno = texto(e.b, y, z)
                        0x22b59cL -> antiguo = texto(e.b, y, z)
                    }
                }
                // Sin ningún idioma puesto, el formato manda darlo por inglés.
                if (tipo == SUBTITULOS) add(Pista(numero, moderno ?: antiguo ?: "eng", nombre, codec))
            }
        }
    }

    private const val SUBTITULOS = 17L

    /** Las horas de cada pista, en las unidades del fichero. */
    private fun horasDe(e: Entero, numeros: List<Long>): Map<Long, List<Long>> {
        val horas = numeros.associateWith { ArrayList<Long>() }
        recorrer(e.b, e.desde, e.hasta) { id, d, h ->
            if (id == 0xbbL) {
                var hora: Long? = null
                val suyas = ArrayList<Long>(2)
                recorrer(e.b, d, h) { x, y, z ->
                    if (x == 0xb3L) hora = numero(e.b, y, z)
                    else if (x == 0xb7L) recorrer(e.b, y, z) { de, f, g -> if (de == 0xf7L) suyas += numero(e.b, f, g) }
                }
                hora?.let { cuando -> suyas.forEach { horas[it]?.add(cuando) } }
            }
        }
        return horas
    }

    private fun conHoras(p: Pista, horas: List<Long>, escalaNs: Long): PistaDelMkv {
        val ms = horas.map { Math.round(it * (escalaNs / 1_000_000.0)).toDouble() }.distinct().sorted()
        val deImagen = p.codec.startsWith("S_HDMV/PGS") || p.codec.startsWith("S_VOBSUB") || p.codec.startsWith("S_DVBSUB") || p.codec.startsWith("S_IMAGE")
        // Las de DVD llevan dentro lo que duran, y el índice solo apunta cuándo aparecen.
        val aparecen = if (deImagen && !p.codec.startsWith("S_VOBSUB")) apariciones(ms) else ms
        return PistaDelMkv(p.idioma, p.nombre, deImagen, aparecen.toDoubleArray())
    }

    /** Lo que una línea está puesta, como poco y como mucho: fuera de aquí, lo más seguro es que sea el rato entre una y otra. */
    private const val PUESTA_MINIMO_MS = 400.0
    private const val PUESTA_MAXIMO_MS = 8_000.0

    /**
     * En las pistas de imagen el índice apunta cuándo aparece cada línea y también cuándo se quita, sin decir cuál es cuál. Lo normal es que
     * se turnen. Se reparten de la manera que menos raro deja: una línea que dura muy poco o demasiado (2), una que sale sin quitar la de antes
     * (1) o quitar lo que ya no estaba (3). Si el fichero solo apuntara cuándo aparecen, saldrían la mitad, y todas buenas.
     */
    internal fun apariciones(horas: List<Double>): List<Double> {
        var aparece = 0
        var seQuita = 1
        val siAparece = BooleanArray(horas.size)
        val siSeQuita = BooleanArray(horas.size)
        for (i in 1 until horas.size) {
            val pasa = horas[i] - horas[i - 1]
            val puesta = aparece + if (pasa < PUESTA_MINIMO_MS || pasa > PUESTA_MAXIMO_MS) 2 else 0
            siAparece[i] = puesta + 1 < seQuita
            siSeQuita[i] = puesta <= seQuita + 3
            aparece = min(puesta + 1, seQuita)
            seQuita = min(puesta, seQuita + 3)
        }
        val salida = ArrayList<Double>()
        var esta = aparece <= seQuita
        for (i in horas.indices.reversed()) {
            if (esta) salida += horas[i]
            if (i > 0) esta = if (esta) siAparece[i] else siSeQuita[i]
        }
        return salida.asReversed().toList()
    }
}
