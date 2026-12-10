package com.klaver.notes.desktop

import java.awt.Toolkit
import java.awt.Window as AwtWindow

/**
 * Closing a maximised window under X11 without flickering.
 *
 * AWT always removes a window (unmap) before destroying it, even through `removeNotify()`. KWin
 * then gives its normal size back to a maximised window that is removed (`_NET_WM_STATE` emptied,
 * `ConfigureNotify` at the previous size), and this shows during the closing animation: the window
 * seems to unmaximise before it disappears. Made transparent just before (`_NET_WM_WINDOW_OPACITY`,
 * through the X11 peer of AWT, which `Frame.setOpacity` refuses to a decorated window), it
 * disappears at once, without animation.
 *
 * The package `sun.awt.X11` is opened to the app (`--add-opens`, as for the X11 class of the
 * windows); without it, or if AWT changes, the window closes as before.
 */
internal object X11Close {
    /** Makes [window] transparent; to call on the UI thread just before it closes. */
    fun makeTransparent(window: AwtWindow) {
        try {
            val toolkit = Toolkit.getDefaultToolkit()
            if (toolkit.javaClass.name != X_TOOLKIT) return
            val peer = peerOf(toolkit.javaClass, window) ?: return
            peer.javaClass
                .getMethod("setOpacity", Float::class.javaPrimitiveType)
                .apply { isAccessible = true }
                .invoke(peer, 0f)
        } catch (e: ReflectiveOperationException) {
            AppLog.info("Fenêtre fermée sans transparence (${e.javaClass.simpleName})")
        } catch (e: RuntimeException) {
            // InaccessibleObjectException: without --add-opens
            AppLog.info("Fenêtre fermée sans transparence (${e.javaClass.simpleName})")
        }
    }

    /** The X11 peer (`XWindowPeer`) of [window], among the X windows `XToolkit` knows. */
    private fun peerOf(toolkit: Class<*>, window: AwtWindow): Any? {
        val windows =
            toolkit.getDeclaredField("winMap").apply { isAccessible = true }.get(null) as Map<*, *>
        // Copy read outside the AWT lock: a simultaneous change (rare) throws an exception,
        // and the window closes as before
        return windows.values.toList().firstOrNull { peer ->
            peer != null &&
                peer.javaClass.name in PEER_CLASSES &&
                peer.javaClass.getMethod("getTarget").apply { isAccessible = true }.invoke(peer) ===
                    window
        }
    }

    private const val X_TOOLKIT = "sun.awt.X11.XToolkit"
    private val PEER_CLASSES = setOf("sun.awt.X11.XFramePeer", "sun.awt.X11.XWindowPeer")
}
