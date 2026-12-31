package app.balootv.cerebro.cabecera

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeoutOrNull

/* El logotipo del título en lugar de su nombre, como en la app de Android TV: la regla, la misma en Windows y en el móvil. */

/** Lo que se sabe del logotipo de un título sin pedir nada más. */
sealed interface LogoSabido {
    data class Con(val url: String) : LogoSabido
    data object Sin : LogoSabido
    data object NoSeSabe : LogoSabido
}

/** Lo que hay en el sitio del título. */
sealed interface HuecoTitulo {
    /** Nada todavía: se está mirando si tiene logotipo o trayéndolo. */
    data object Vacio : HuecoTitulo

    /** Su logotipo, con la imagen ya en memoria. */
    data class Logotipo(val url: String) : HuecoTitulo

    /** El nombre con la letra de la app: no tiene logotipo o no se ha podido saber a tiempo. */
    data object Texto : HuecoTitulo
}

/** Lo que puede pasar mientras un título sigue a la vista. */
sealed interface SucesoLogo {
    data class ImagenLista(val url: String) : SucesoLogo
    data object SinLogo : SucesoLogo

    /** Ha fallado la red o la imagen (también al pintarla). */
    data object Fallo : SucesoLogo
    data object GraciaAgotada : SucesoLogo
}

/**
 * Qué se enseña en el sitio del título: su logotipo o, si no lo tiene o no llega a tiempo, el nombre. El nombre nunca
 * sale antes que el logotipo, y si llega a salir se queda mientras ese título siga a la vista.
 */
object ReglaHueco {
    /** Lo que se espera al logotipo con el sitio vacío, desde que el título se enseña. */
    const val GRACIA_MS = 700L

    fun inicial(logo: LogoSabido, enMemoria: Boolean): HuecoTitulo = when (logo) {
        is LogoSabido.Con -> if (enMemoria) HuecoTitulo.Logotipo(logo.url) else HuecoTitulo.Vacio
        LogoSabido.Sin -> HuecoTitulo.Texto
        LogoSabido.NoSeSabe -> HuecoTitulo.Vacio
    }

    fun tras(actual: HuecoTitulo, suceso: SucesoLogo): HuecoTitulo = when (actual) {
        HuecoTitulo.Vacio -> if (suceso is SucesoLogo.ImagenLista) HuecoTitulo.Logotipo(suceso.url) else HuecoTitulo.Texto
        is HuecoTitulo.Logotipo -> if (suceso == SucesoLogo.Fallo) HuecoTitulo.Texto else actual
        HuecoTitulo.Texto -> actual
    }
}

/** Las imágenes de los logotipos. Aparte para probar sin el cargador lo que decide cuándo se enseñan. */
interface ImagenesDeLogo {
    /** Si se puede pintar ya. Solo mira la memoria. */
    fun enMemoria(url: String): Boolean

    /** La trae a la memoria. Falso si no se ha podido. Sigue aunque quien la pidió se vaya. */
    suspend fun cargar(url: String): Boolean

    /** Si al traerla se ha visto que no se leería sobre el fondo oscuro de ninguna manera: sale el nombre ([TratoLogo.NOMBRE]). */
    fun ilegible(url: String): Boolean
}

/**
 * El sitio del título de una ficha, de principio a fin: lo que toca al abrirla y, si empieza vacío, en qué acaba.
 * Nunca pasa del nombre al logotipo.
 */
object HuecoDeFicha {
    /** Lo que se sabe ya, sin pedir nada. Un logotipo que no se leería es como no tenerlo. */
    fun legible(sabido: LogoSabido, imagenes: ImagenesDeLogo): LogoSabido =
        if (sabido is LogoSabido.Con && imagenes.ilegible(sabido.url)) LogoSabido.Sin else sabido

    /** Lo que toca enseñar al momento con lo que se sabe. */
    fun inicial(sabido: LogoSabido, imagenes: ImagenesDeLogo): HuecoTitulo =
        legible(sabido, imagenes).let { ReglaHueco.inicial(it, it is LogoSabido.Con && imagenes.enMemoria(it.url)) }

    /**
     * Primero, lo que toca con lo [sabido]. Si es el sitio vacío, se busca el logotipo desde ya ([pedir] dice su dirección
     * si no se sabía; [LogoSabido.NoSeSabe] si no se ha podido) y se espera como mucho [graciaMs] contados desde que la
     * ficha se ve ([alVerse] vuelve entonces): si llega, el logotipo; si no, el nombre, que ya no se cambia. Agotar el plazo
     * no corta lo que se estaba trayendo: la próxima vez estará. Cuando su dirección ya se sabía, el plazo es
     * [graciaConLogoMs]: el logotipo existe seguro y lo normal es que esté en disco, así que vale esperarlo más.
     */
    fun flujo(
        sabido: LogoSabido,
        imagenes: ImagenesDeLogo,
        graciaMs: Long = ReglaHueco.GRACIA_MS,
        graciaConLogoMs: Long = graciaMs,
        alVerse: suspend () -> Unit = {},
        pedir: suspend () -> LogoSabido,
    ): Flow<HuecoTitulo> = flow {
        val logo = legible(sabido, imagenes)
        val primero = inicial(logo, imagenes)
        emit(primero)
        if (primero != HuecoTitulo.Vacio) return@flow
        coroutineScope {
            val traer = async { traer(logo, imagenes, pedir) }
            alVerse()
            val suceso = withTimeoutOrNull(if (logo is LogoSabido.Con) graciaConLogoMs else graciaMs) { traer.await() } ?: SucesoLogo.GraciaAgotada
            emit(ReglaHueco.tras(primero, suceso))
        }
    }

    /** Busca la dirección si falta y trae la imagen a la memoria. */
    suspend fun traer(sabido: LogoSabido, imagenes: ImagenesDeLogo, pedir: suspend () -> LogoSabido): SucesoLogo {
        val logo = try {
            sabido.takeIf { it != LogoSabido.NoSeSabe } ?: legible(pedir(), imagenes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LogoSabido.NoSeSabe
        }
        return when (logo) {
            is LogoSabido.Con -> when {
                !imagenes.enMemoria(logo.url) && !imagenes.cargar(logo.url) -> SucesoLogo.Fallo
                imagenes.ilegible(logo.url) -> SucesoLogo.SinLogo
                !imagenes.enMemoria(logo.url) -> SucesoLogo.Fallo
                else -> SucesoLogo.ImagenLista(logo.url)
            }
            LogoSabido.Sin -> SucesoLogo.SinLogo
            LogoSabido.NoSeSabe -> SucesoLogo.Fallo
        }
    }
}
