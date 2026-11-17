package com.klaver.notes.desktop

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState

/**
 * Taille, position et état (agrandie ou non) de la dernière fenêtre principale, pour que la
 * suivante, rouverte depuis la barre système ou la barre des tâches, s'ouvre au même endroit et à
 * la même taille. Gardé en mémoire d'une fenêtre à l'autre, tant que l'app tourne.
 */
class WindowGeometry {
    private var size: DpSize? = null
    private var position: WindowPosition? = null
    private var maximized = false

    /** L'état d'une nouvelle fenêtre : celui de la précédente, sinon [default] au centre. */
    fun newState(default: DpSize): WindowState =
        WindowState(
            placement = if (maximized) WindowPlacement.Maximized else WindowPlacement.Floating,
            position = position ?: WindowPosition.PlatformDefault,
            size = size ?: default,
        )

    /** Retient l'état de la fenêtre qui se ferme (ou qui bouge). */
    fun record(state: WindowState) {
        maximized = state.placement == WindowPlacement.Maximized
        // Agrandie ou réduite, la taille et la position ne sont pas celles de la fenêtre normale
        if (state.placement != WindowPlacement.Floating || state.isMinimized) return
        size = state.size
        val at = state.position
        if (at.isSpecified) position = at
    }

    /** Retient l'état d'une fenêtre de Swing (Wayland : le compositeur place la fenêtre). */
    fun record(size: DpSize?, maximized: Boolean) {
        this.maximized = maximized
        if (size != null) this.size = size
    }
}
