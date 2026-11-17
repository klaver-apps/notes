package com.klaver.notes.desktop

import java.awt.Color as AwtColor
import java.awt.Toolkit
import java.awt.Window as AwtWindow
import java.lang.reflect.Field

/**
 * Le fond de la fenêtre X de la fenêtre principale, dont le serveur X remplit la partie gagnée par
 * une fenêtre étirée ou agrandie, avant que le canevas de Skia ne la couvre.
 *
 * Compose désactive l'effacement du fond par AWT sur la fenêtre (`eraseBackgroundDisabled` de son
 * pair X11) : AWT ne lui donne alors aucun fond X, et cette partie apparaît en blanc. Le fond est
 * posé ici par la méthode d'AWT (`XWindow.xSetBackground` : `XSetWindowBackground`, couleur
 * convertie pour l'écran), l'effacement restant désactivé côté Java.
 *
 * Jamais sur le canevas de Skia : le serveur X repeindrait ce fond par-dessus le rendu OpenGL à
 * chaque exposition, et Skia, qui ne redessine qu'à la demande de Compose, laisserait la fenêtre de
 * la couleur du fond (essayé : fenêtre noire au lancement, parfois pour de bon).
 *
 * Le paquet `sun.awt.X11` est ouvert à l'app (`--add-opens`, comme pour la classe X11 des fenêtres)
 * ; sans lui, ou si AWT change, le fond reste celui d'avant.
 */
internal object X11Background {
    /**
     * Donne [color] pour fond à la fenêtre X de [window] (fil de l'interface). Renvoie false si la
     * fenêtre n'en a pas encore (pas encore affichée) ou hors de X11.
     */
    fun apply(window: AwtWindow, color: AwtColor): Boolean {
        try {
            val toolkit = Toolkit.getDefaultToolkit()
            if (toolkit.javaClass.name != X_TOOLKIT) return false
            val windows =
                toolkit.javaClass.getDeclaredField("winMap").apply { isAccessible = true }.get(null)
                    as Map<*, *>
            // Copie lue hors du verrou d'AWT : un changement simultané (rare) lève une exception,
            // et le fond reste celui d'avant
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
            // InaccessibleObjectException : sans --add-opens
            AppLog.info("Fond X11 de la fenêtre laissé à AWT (${e.javaClass.simpleName})")
        }
        return false
    }

    /** La fenêtre AWT d'un pair de fenêtre (`XFramePeer`) ; null pour les autres fenêtres X. */
    private fun targetOf(peer: Any): Any? =
        if (peer.javaClass.name != FRAME_PEER) null
        else peer.javaClass.getMethod("getTarget").apply { isAccessible = true }.invoke(peer)

    /** `XCanvasPeer.eraseBackgroundDisabled` (dont hérite le pair de la fenêtre). */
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
