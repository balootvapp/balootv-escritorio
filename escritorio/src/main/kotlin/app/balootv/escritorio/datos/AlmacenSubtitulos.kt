package app.balootv.escritorio.datos

import app.balootv.cerebro.reproduccion.FuenteSubtitulos
import app.balootv.cerebro.reproduccion.FuentesSubtitulos
import app.balootv.cerebro.reproduccion.QuitarSubtitulos
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Las fuentes de subtítulos, cifradas con DPAPI en [AlmacenCifrado] ([Secretos.SUBTITULOS]) como las de
 * enlaces: su dirección puede llevar la clave del usuario.
 *
 * Quien venía de la lista en claro de `ajustes.json` la conserva: al abrir se escribe lo cifrado y después se quita lo
 * claro; si no se puede escribir, se usa lo claro y se intenta otra vez la próxima vez (como `Cuenta.migrar`). Si lo
 * cifrado no se puede descifrar (otro usuario de Windows, fichero dañado), la de fábrica, y el fichero se queda como
 * está hasta que se añada o se quite una.
 */
class AlmacenSubtitulos(private val almacen: AlmacenCifrado, private val ajustes: Ajustes) {

    private val _lista = MutableStateFlow(cargar())
    val lista: StateFlow<List<FuenteSubtitulos>> = _lista.asStateFlow()

    /** Las de ahora (las lee el reproductor en cada búsqueda): nunca ninguna. */
    fun actuales(): List<FuenteSubtitulos> = _lista.value

    private fun cargar(): List<FuenteSubtitulos> {
        val clara = ajustes.valor.value.fuentesSubtitulos
        return when (val l = almacen.leer(Secretos.SUBTITULOS)) {
            is Lectura.Valor -> {
                // Lo claro que quedó de una migración que escribió lo cifrado pero no pudo borrarlo.
                if (clara != null) quitarClara()
                FuentesSubtitulos.leer(l.texto)
            }
            // Si aún queda lo claro (una migración a medias), vale lo claro: se conserva hasta que se escriba de nuevo.
            Lectura.Danado -> if (clara != null) ajustes.valor.value.fuentesSubtitulosEnClaro() else FuentesSubtitulos.DE_FABRICA
            Lectura.NoHay -> {
                if (clara == null) return FuentesSubtitulos.DE_FABRICA
                val lista = ajustes.valor.value.fuentesSubtitulosEnClaro()
                runCatching { almacen.guardar(Secretos.SUBTITULOS, FuentesSubtitulos.codificar(lista)) }
                    .onSuccess { quitarClara() }
                lista
            }
        }
    }

    private fun quitarClara() {
        runCatching { ajustes.cambiar { it.copy(fuentesSubtitulos = null) } }
    }

    /** Añade [nueva] al final; si ya estaba, nada. */
    fun anadir(nueva: FuenteSubtitulos) = poner(FuentesSubtitulos.anadir(_lista.value, nueva))

    /** Sube ([paso] -1) o baja (1) un puesto la de [direccion]; en un extremo, nada. */
    fun mover(direccion: String, paso: Int) = poner(FuentesSubtitulos.mover(_lista.value, direccion, paso))

    /** Pone lo [escrito] como nombre de la de [direccion]; vacío o igual que el suyo, vuelve al suyo. */
    fun nombrar(direccion: String, escrito: String) = poner(FuentesSubtitulos.nombrar(_lista.value, direccion, escrito))

    /** Quita la de [direccion]; la única no se quita (lo dice el resultado y no se escribe nada). */
    fun quitar(direccion: String): QuitarSubtitulos {
        val r = FuentesSubtitulos.quitar(_lista.value, direccion)
        if (r is QuitarSubtitulos.Hecho) poner(r.lista)
        return r
    }

    private fun poner(nueva: List<FuenteSubtitulos>) {
        if (nueva == _lista.value) return
        almacen.guardar(Secretos.SUBTITULOS, FuentesSubtitulos.codificar(nueva))
        _lista.value = nueva
        // Si la migración no pudo, lo claro sobra ya: lo cifrado manda.
        if (ajustes.valor.value.fuentesSubtitulos != null) quitarClara()
    }
}
