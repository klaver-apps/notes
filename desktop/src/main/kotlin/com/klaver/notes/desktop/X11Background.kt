package com.klaver.notes.desktop

import java.awt.Color as AwtColor
import java.awt.Toolkit
import java.awt.Window as AwtWindow
import java.lang.reflect.Field

/**
 * The background of the X window of the main window, with which the X server fills the part gained
 * by a stretched or maximised window, before the Skia canvas covers it.
 *
 * Compose disables the erasing of the background by AWT on the window (`eraseBackgroundDisabled` of
 * its X11 peer): AWT then gives it no X background, and that part appears white. The background is
 * set here by the AWT method (`XWindow.xSetBackground`: `XSetWindowBackground`, colour converted
 * for the screen), the erasing staying disabled on the Java side.
 *
 * Never on the Skia canvas: the X server would paint this background again over the OpenGL
 * rendering at each exposure, and Skia, which only redraws when Compose asks, would leave the
 * window in the background colour (tried: black window at launch, sometimes for good).
 *
 * The package `sun.awt.X11` is opened to the app (`--add-opens`, as for the X11 class of the
 * windows); without it, or if AWT changes, the background stays the previous one.
 */
internal object X11Background {
    /**
     * Gives the X window of [window] [color] as its background (UI thread). Returns false if the
     * window has none yet (not shown yet) or outside X11.
     */
    fun apply(window: AwtWindow, color: AwtColor): Boolean {
        try {
            val toolkit = Toolkit.getDefaultToolkit()
            if (toolkit.javaClass.name != X_TOOLKIT) return false
            val windows =
                toolkit.javaClass.getDeclaredField("winMap").apply { isAccessible = true }.get(null)
                    as Map<*, *>
            // Copy read outside the AWT lock: a simultaneous change (rare) throws an exception,
            // and the background stays the previous one
            val peer =
                windows.values.toList().firstOrNull { it != null && targetOf(it) === window }
                    ?: return false
            val erase = eraseField(peer.javaClass) ?: return false
            val disabled = erase.getBoolean(peer)
            erase.setBoolean(peer, false)
            try {
                peer.javaClass
                    .getMethod("xSetBackground", AwtColor::class.java)
                    .apply { isAccessible = true }
                    .invoke(peer, color)
            } finally {
                erase.setBoolean(peer, disabled)
            }
            return true
        } catch (e: ReflectiveOperationException) {
            AppLog.info("Fond X11 de la fenêtre laissé à AWT (${e.javaClass.simpleName})")
        } catch (e: RuntimeException) {
            // InaccessibleObjectException: without --add-opens
            AppLog.info("Fond X11 de la fenêtre laissé à AWT (${e.javaClass.simpleName})")
        }
        return false
    }

    /** The AWT window of a window peer (`XFramePeer`); null for the other X windows. */
    private fun targetOf(peer: Any): Any? =
        if (peer.javaClass.name != FRAME_PEER) null
        else peer.javaClass.getMethod("getTarget").apply { isAccessible = true }.invoke(peer)

    /** `XCanvasPeer.eraseBackgroundDisabled` (which the peer of the window inherits). */
    private fun eraseField(type: Class<*>): Field? {
        var current: Class<*>? = type
        while (current != null) {
            if (current.name == CANVAS_PEER) {
                return current.getDeclaredField(ERASE_FIELD).apply { isAccessible = true }
            }
            current = current.superclass
        }
        return null
    }

    private const val X_TOOLKIT = "sun.awt.X11.XToolkit"
    private const val FRAME_PEER = "sun.awt.X11.XFramePeer"
    private const val CANVAS_PEER = "sun.awt.X11.XCanvasPeer"
    private const val ERASE_FIELD = "eraseBackgroundDisabled"
}
