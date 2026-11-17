package com.klaver.notes.desktop

import java.awt.Toolkit
import java.awt.Window as AwtWindow

/**
 * Fermeture d'une fenêtre agrandie sous X11 sans clignotement.
 *
 * AWT retire toujours une fenêtre (unmap) avant de la détruire, même par `removeNotify()`. KWin
 * rend alors sa taille normale à une fenêtre agrandie qu'on lui retire (`_NET_WM_STATE` vidé,
 * `ConfigureNotify` à la taille d'avant), et cela se voit pendant l'animation de fermeture : la
 * fenêtre semble se désagrandir avant de disparaître. Rendue transparente juste avant
 * (`_NET_WM_WINDOW_OPACITY`, par le pair X11 d'AWT, que `Frame.setOpacity` refuse à une fenêtre
 * décorée), elle disparaît d'un coup, sans animation.
 *
 * Le paquet `sun.awt.X11` est ouvert à l'app (`--add-opens`, comme pour la classe X11 des fenêtres)
 * ; sans lui, ou si AWT change, la fenêtre se ferme comme avant.
 */
internal object X11Close {
    /** Rend [window] transparente, à appeler sur le fil de l'interface juste avant sa fermeture. */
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
            // InaccessibleObjectException : sans --add-opens
            AppLog.info("Fenêtre fermée sans transparence (${e.javaClass.simpleName})")
        }
    }

    /** Le pair X11 (`XWindowPeer`) de [window], parmi les fenêtres X que connaît `XToolkit`. */
    private fun peerOf(toolkit: Class<*>, window: AwtWindow): Any? {
        val windows =
            toolkit.getDeclaredField("winMap").apply { isAccessible = true }.get(null) as Map<*, *>
        // Copie lue hors du verrou d'AWT : un changement simultané (rare) lève une exception,
        // et la fenêtre se ferme comme avant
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
