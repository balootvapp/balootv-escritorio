package app.balootv.escritorio.trakt

import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import app.balootv.escritorio.trakt.ClienteTrakt.Companion.q
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.time.Instant

sealed interface EstadoVinculacion {
    data object Inactiva : EstadoVinculacion

    /**
     * La cuenta espera que se escriba [codigo] en [url] antes de [caducaEn]; se le pregunta cada [intervaloS] segundos.
     * [abrir]: la dirección que abre el botón (la de SIMKL ya lleva el código).
     */
    data class Esperando(val codigo: String, val url: String, val caducaEn: Instant, val intervaloS: Int, val abrir: String = url) : EstadoVinculacion

    data class Vinculada(val usuario: String) : EstadoVinculacion

    data class Error(val escrito: Escrito) : EstadoVinculacion {
        constructor(mensaje: String) : this(Escrito.fijo(mensaje))

        val mensaje: String get() = escrito.texto
    }
}

/**
 * Vinculación por código de dispositivo, como la tele y el móvil: `oauth/device/code` con el `client_id`, y
 * `oauth/device/token` cada `interval` segundos con el secreto vacío. 400 es «aún no»; 429 suma 5 s al intervalo, con
 * tope de 60. Con el token, `users/settings` da el usuario y la sesión queda guardada (cifrada).
 */
class Vinculacion(
    private val cliente: ClienteTrakt,
    private val clientId: String,
    private val scope: CoroutineScope,
    private val ahora: () -> Instant = Instant::now,
    /** Lo que espera entre preguntas; en las pruebas, nada. */
    private val esperar: suspend (Long) -> Unit = { delay(it) },
    /** Una cuenta a la vez: al vincular Trakt se desvincula SIMKL en este PC. */
    private val alVincular: () -> Unit = {},
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val _estado = MutableStateFlow<EstadoVinculacion>(
        cliente.sesion.sesion.value?.takeUnless { it.caducada }?.let { EstadoVinculacion.Vinculada(it.usuario) } ?: EstadoVinculacion.Inactiva,
    )
    val estado: StateFlow<EstadoVinculacion> = _estado.asStateFlow()

    private var trabajo: Job? = null

    /** Pide un código nuevo y empieza a preguntar; si ya había una vinculación en marcha, la sustituye. */
    fun empezar(): Job {
        trabajo?.cancel()
        return scope.launch { vincular() }.also { trabajo = it }
    }

    fun cancelar() {
        trabajo?.cancel()
        trabajo = null
        _estado.value = cliente.sesion.sesion.value?.takeUnless { it.caducada }?.let { EstadoVinculacion.Vinculada(it.usuario) }
            ?: EstadoVinculacion.Inactiva
    }

    /** Solo en este PC: `oauth/revoke` exige secreto y la app de la tele no lo tiene. */
    fun desvincular() {
        trabajo?.cancel()
        trabajo = null
        cliente.sesion.borrar()
        _estado.value = EstadoVinculacion.Inactiva
    }

    private suspend fun vincular() {
        val r = cliente.post("oauth/device/code", """{"client_id":${q(clientId)}}""", conSesion = false) ?: return fallar(SIN_RED)
        val codigo = r.cuerpo?.takeIf { r.bien }?.let { runCatching { json.decodeFromString(TraktCodigoDispositivo.serializer(), it) }.getOrNull() }
            ?: return fallar(if (r.codigo == 429) DEMASIADOS_CODIGOS else Escrito { Frases.cuentas.sinCodigoError("Trakt", r.codigo) })
        var esperando = EstadoVinculacion.Esperando(codigo.userCode, codigo.verificationUrl, ahora().plusSeconds(codigo.expiresIn), codigo.interval)
        _estado.value = esperando
        val cuerpo = """{"code":${q(codigo.deviceCode)},"client_id":${q(clientId)},"client_secret":""}"""
        while (true) {
            esperar(esperando.intervaloS * 1_000L)
            if (!ahora().isBefore(esperando.caducaEn)) return fallar(MENSAJES.getValue(410))
            // Sin red un momento: se vuelve a preguntar en el siguiente intervalo.
            val t = cliente.post("oauth/device/token", cuerpo, conSesion = false) ?: continue
            when {
                t.bien -> {
                    val token = t.cuerpo?.let { runCatching { json.decodeFromString(TraktToken.serializer(), it) }.getOrNull() } ?: return fallar(RARA)
                    return terminar(token)
                }
                t.codigo == 400 -> Unit
                t.codigo == 429 -> {
                    esperando = esperando.copy(intervaloS = (esperando.intervaloS + 5).coerceAtMost(60))
                    _estado.value = esperando
                }
                else -> return fallar(MENSAJES[t.codigo] ?: Escrito { Frases.cuentas.respondioConErrorAlVincular("Trakt", t.codigo) })
            }
        }
    }

    private suspend fun terminar(token: TraktToken) {
        alVincular()
        // Empieza de cero: tras una sesión caducada se puede vincular otra cuenta.
        cliente.sesion.guardar(SesionTrakt(token.accessToken, token.refreshToken, token.createdAt + token.expiresIn, ""))
        val ajustes = cliente.get("users/settings")?.takeIf { it.bien }?.cuerpo
            ?.let { runCatching { json.decodeFromString(TraktAjustes.serializer(), it) }.getOrNull() }
        val usuario = ajustes?.user?.username.orEmpty()
        cliente.sesion.sesion.value?.let { cliente.sesion.guardar(it.copy(usuario = usuario)) }
        _estado.value = EstadoVinculacion.Vinculada(usuario)
    }

    private fun fallar(mensaje: Escrito) {
        _estado.value = EstadoVinculacion.Error(mensaje)
    }

    private companion object {
        val SIN_RED = Escrito { Frases.cuentas.sinConexionIntentalo("Trakt") }
        val RARA = Escrito { Frases.cuentas.traktRara }
        val DEMASIADOS_CODIGOS = Escrito { Frases.cuentas.traktDemasiadosCodigos }
        val MENSAJES = mapOf(
            404 to Escrito { Frases.cuentas.traktNoReconoce },
            409 to Escrito { Frases.cuentas.codigoUsado },
            410 to Escrito { Frases.cuentas.codigoCaducadoPideOtro },
            418 to Escrito { Frases.cuentas.traktRechazada },
        )
    }
}
