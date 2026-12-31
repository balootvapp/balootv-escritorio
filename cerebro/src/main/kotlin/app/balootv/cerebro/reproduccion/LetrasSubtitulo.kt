package app.balootv.cerebro.reproduccion

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset

/**
 * El texto de un subtítulo bajado, con sus tildes. Las fuentes dicen a veces una codificación que no es, o mandan un fichero que ya
 * se guardó mal («SÃ\u00AD» donde ponía «Sí»). Manda lo que hay en los bytes. Si se entienden como UTF-8 lo son, también con
 * algún byte suelto malo. Si no, son de los antiguos de Windows, salvo que empiecen por la marca de UTF-16. Y si al deshacer ese cambio sale
 * otra vez UTF-8, es que estaba hecho dos veces. Es la regla de Samsung y LG (`letras-subtitulos.ts`, b807552).
 */
object LetrasSubtitulo {
    private val ANTIGUA: Charset = Charset.forName("windows-1252")

    fun de(bytes: ByteArray): String {
        if (bytes.size >= 2) {
            val marca = (bytes[0].toInt() and 0xFF shl 8) or (bytes[1].toInt() and 0xFF)
            if (marca == 0xFFFE) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            if (marca == 0xFEFF) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        val texto = (utf8(bytes) ?: casiUtf8(bytes) ?: String(bytes, ANTIGUA)).removePrefix("\uFEFF")
        return deshecho(texto) ?: texto
    }

    private fun utf8(bytes: ByteArray): String? = try {
        Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
    } catch (_: CharacterCodingException) {
        null
    }

    /**
     * Lo mismo con algún byte malo, como una línea pegada de otro fichero o el final cortado, que salen como «\uFFFD». Null si las letras
     * de fuera del inglés que se entienden no son más que lo que no, porque entonces no era UTF-8.
     */
    private fun casiUtf8(bytes: ByteArray): String? {
        val texto = String(bytes, Charsets.UTF_8)
        val mal = texto.count { it == '\uFFFD' }
        val bien = texto.count { it != '\uFFFD' && it.code >= 0x80 }
        return texto.takeIf { bien > mal }
    }

    /** Con una sola letra bien puesta, sus bytes sueltos no son UTF-8 y se queda como está. */
    private fun deshecho(texto: String): String? {
        if (texto.none { it == 'Ã' || it == 'Â' || it == 'â' }) return null
        val bytes = ByteArray(texto.length)
        texto.forEachIndexed { i, c ->
            bytes[i] = when {
                c.code <= 0xFF -> c.code.toByte()
                // «€», «™» o las comillas curvas, que en la antigua ocupan los sitios que en latín 1 no se usan.
                else -> c.toString().toByteArray(ANTIGUA).single().takeIf { it != '?'.code.toByte() } ?: return null
            }
        }
        return utf8(bytes)
    }
}
