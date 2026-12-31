package app.balootv.cerebro.reproduccion

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlin.math.abs

/**
 * La última fuente de los saltos del anime, TheIntroDB (otra web, no es IntroDB). Solo se le pregunta cuando ni AniSkip ni
 * IntroDB dan nada, que pasa sobre todo en series antiguas (Slam Dunk, Captain Tsubasa). Es pública y sin clave para
 * aplicaciones gratuitas que la llaman desde el aparato de cada uno, y sus condiciones solo dejan guardar la respuesta
 * mientras dura la sesión: en memoria. Lógica pura, igual que en Android TV; la red la pone [SaltosAnime.deTheIntroDb].
 */
object ReglaTheIntroDb {

    /**
     * Lo más que puede separarse la duración que declara el dato de la del vídeo. Medido en Android TV contra AniSkip en
     * 199 episodios: hasta 5 s, 11 de cada 12 intros coinciden; de 10 a 20 s ya falla más de una de cada tres.
     */
    const val TOLERANCIA_MS = 5_000L

    /** Un opening dura cerca de 90 s. Fuera de aquí es un rótulo suelto o un resumen con la intro dentro. */
    private val INTRO_MS = 20_000L..150_000L
    private val RESUMEN_MS = 20_000L..300_000L

    /** Lo que contesta, con un error 500, cuando su lista de episodios no tiene ese número. */
    private const val SIN_EPISODIO = "Failed to resolve episode mapping"

    /**
     * La petición: con la duración real, para que elija la versión que más se parece, con la duración de esa versión en la
     * respuesta (`details`) y sin mezclar los datos que no la declaran (`merge_unknown=false`).
     */
    fun ruta(imdb: String, temporada: Int, episodio: Int, duracionMs: Long): String =
        "/v4/media?imdb_id=$imdb&season=$temporada&episode=$episodio&duration_ms=$duracionMs&details=true&merge_unknown=false"

    /** ¿Es un «no lo tengo» (se puede recordar) y no un fallo pasajero? */
    fun noLoTiene(codigo: Int, cuerpo: String): Boolean = codigo == 404 || (codigo == 500 && SIN_EPISODIO in cuerpo)

    /** Si [saltos] da algo que ofrecer con un vídeo de [duracionMs]. */
    fun sirve(saltos: Saltos, duracionMs: Long): Boolean {
        val creditos = Avance.creditosValidos(duracionMs, saltos)
        fun vale(t: Tramo?) = t != null && t.desdeMs < duracionMs && (creditos == null || t.desdeMs < creditos.desdeMs)
        return creditos != null || vale(saltos.intro) || vale(saltos.resumen)
    }

    /**
     * Los tramos que valen para un vídeo de [duracionMs]. Si la versión no declara su duración o no cuadra, ninguno. Un
     * tramo tiene que caer entero en el vídeo; de cada tipo, el primero que valga. Null si no se entiende.
     */
    fun tramos(cuerpo: String, duracionMs: Long): Saltos? {
        val raiz = runCatching { Json.parseToJsonElement(cuerpo) }.getOrNull() as? JsonObject ?: return null
        val declarada = raiz.entero("group_duration_ms") ?: return Saltos()
        if (declarada <= 0 || abs(declarada - duracionMs) > TOLERANCIA_MS) return Saltos()
        // En los créditos hay entradas con el opening dentro (0–89 s): se busca la que cumple la regla común.
        val creditos = raiz.tramos("credits", duracionMs).firstOrNull { Avance.creditosValidos(duracionMs, Saltos(creditos = it)) != null }
        fun antes(t: Tramo) = creditos == null || t.desdeMs < creditos.desdeMs
        val intro = raiz.tramos("intro", duracionMs).firstOrNull { it.hastaMs - it.desdeMs in INTRO_MS }
        val resumen = raiz.tramos("recap", duracionMs).firstOrNull { r ->
            r.hastaMs - r.desdeMs in RESUMEN_MS && (intro == null || r.desdeMs >= intro.hastaMs || intro.desdeMs >= r.hastaMs)
        }
        return Saltos(intro = intro?.takeIf(::antes), resumen = resumen?.takeIf(::antes), creditos = creditos)
    }

    /** Los tramos de un tipo. Sin inicio, desde el principio; sin fin, hasta el final. */
    private fun JsonObject.tramos(tipo: String, duracionMs: Long): List<Tramo> =
        (get(tipo) as? JsonArray).orEmpty().mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val desde = o.entero("start_ms") ?: 0L
            // El final puede pasarse lo que se admite de diferencia entre las dos duraciones, y se recorta.
            val hasta = (o.entero("end_ms") ?: duracionMs).takeIf { it <= duracionMs + TOLERANCIA_MS } ?: return@mapNotNull null
            if (desde < 0 || hasta <= desde || desde >= duracionMs) null else Tramo(desde, hasta.coerceAtMost(duracionMs))
        }

    private fun JsonObject.entero(campo: String): Long? =
        (get(campo) as? JsonPrimitive)?.takeUnless { it.isString }?.doubleOrNull?.takeIf { it.isFinite() }?.toLong()
}
