package app.balootv.escritorio.ventana

import com.sun.jna.Native
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import java.awt.Frame
import java.awt.Rectangle
import java.util.WeakHashMap

/**
 * La pantalla completa de una ventana «sin bordes»: sin marco y del tamaño exacto de la pantalla en la que está, como
 * hacen mpv, los navegadores y la mayoría de reproductores. No se usa la exclusiva de Java
 * (`GraphicsDevice.fullScreenWindow`, que es también la de `WindowPlacement.Fullscreen` de Compose): cambia de modo la
 * pantalla y hace parpadear algunos monitores al entrar y salir, y minimiza la ventana si se hace clic en otro monitor.
 *
 * En Windows quita al marco la barra de título y el borde (los estilos de Win32) y lo estira al monitor; al salir le
 * devuelve sus estilos, su sitio y, si lo estaba, el maximizado. Fuera de Windows, la de Java de siempre.
 * Una por ventana: [de].
 */
class SinBordes private constructor(private val marco: Frame) {
    /** Si está ahora en pantalla completa. */
    var activa = false
        private set

    /** Cómo estaba antes de entrar (para guardarlo al cerrar el programa en pantalla completa). */
    var maximizadaAntes = false
        private set
    var limitesAntes: Rectangle? = null
        private set

    private var estiloAntes = 0
    private var rectAntes: WinDef.RECT? = null

    fun alternar() = poner(!activa)

    fun poner(si: Boolean) {
        if (si == activa) return
        val hwnd = hwnd()
        if (hwnd == null) {
            marco.graphicsConfiguration.device.fullScreenWindow = if (si) marco else null
            activa = si
            return
        }
        val u = User32.INSTANCE
        if (si) {
            maximizadaAntes = marco.extendedState and Frame.MAXIMIZED_BOTH != 0
            limitesAntes = marco.bounds
            // Primero se le quita el maximizado (sin él, Windows le volvería a poner el tamaño de antes al moverla) y
            // se apunta el tamaño normal, al que vuelve; luego fuera marco y al tamaño del monitor donde está.
            if (maximizadaAntes) u.SendMessage(hwnd, WinUser.WM_SYSCOMMAND, WinDef.WPARAM(SC_RESTORE), WinDef.LPARAM(0))
            rectAntes = WinDef.RECT().also { u.GetWindowRect(hwnd, it) }
            estiloAntes = u.GetWindowLong(hwnd, WinUser.GWL_STYLE)
            u.SetWindowLong(hwnd, WinUser.GWL_STYLE, sinMarco(estiloAntes))
            val info = WinUser.MONITORINFO()
            u.GetMonitorInfo(u.MonitorFromWindow(hwnd, WinUser.MONITOR_DEFAULTTONEAREST), info)
            val m = info.rcMonitor
            u.SetWindowPos(hwnd, null, m.left, m.top, m.right - m.left, m.bottom - m.top, COLOCAR)
        } else {
            u.SetWindowLong(hwnd, WinUser.GWL_STYLE, estiloAntes)
            rectAntes?.let { r -> u.SetWindowPos(hwnd, null, r.left, r.top, r.right - r.left, r.bottom - r.top, COLOCAR) }
            if (maximizadaAntes) u.SendMessage(hwnd, WinUser.WM_SYSCOMMAND, WinDef.WPARAM(SC_MAXIMIZE), WinDef.LPARAM(0))
        }
        activa = si
        marco.validate()
    }

    private fun hwnd(): WinDef.HWND? {
        if (!WINDOWS || !marco.isDisplayable) return null
        return runCatching { Native.getWindowPointer(marco)?.let { WinDef.HWND(it) } }.getOrNull()
    }

    companion object {
        private val WINDOWS = System.getProperty("os.name").orEmpty().startsWith("Windows")
        private val TODAS = WeakHashMap<Frame, SinBordes>()

        private const val SC_RESTORE = 0xF120L
        private const val SC_MAXIMIZE = 0xF030L
        private const val WS_CAPTION = 0x00C00000
        private const val WS_THICKFRAME = 0x00040000
        private const val SWP_NOOWNERZORDER = 0x0200
        private const val COLOCAR = WinUser.SWP_NOZORDER or SWP_NOOWNERZORDER or WinUser.SWP_FRAMECHANGED

        /** La de [marco] (siempre la misma para la misma ventana). */
        @Synchronized fun de(marco: Frame): SinBordes = TODAS.getOrPut(marco) { SinBordes(marco) }

        /** Suelta la de [marco] al cerrarla: guarda el marco, así que el mapa débil sola no la soltaría nunca. */
        @Synchronized fun olvidar(marco: Frame) { TODAS.remove(marco) }

        /** Si [marco] está en pantalla completa ahora. */
        @Synchronized fun activa(marco: Frame?): Boolean = marco != null && TODAS[marco]?.activa == true

        /** El estilo de Win32 sin barra de título ni borde para cambiar el tamaño. */
        internal fun sinMarco(estilo: Int): Int = estilo and (WS_CAPTION or WS_THICKFRAME).inv()
    }
}
